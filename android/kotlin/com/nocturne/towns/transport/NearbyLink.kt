package com.nocturne.towns.transport

import javax.net.ssl.*
import java.io.*
import java.net.*
import java.nio.charset.StandardCharsets
import java.security.*
import java.security.cert.*
import java.util.*
import java.util.concurrent.*
import java.util.concurrent.atomic.AtomicBoolean

/** Volatile, authenticated local-only game transport. No relay, replay or durable application queue. */
class NearbyLink private constructor() {
    fun interface SocketConnector { @Throws(IOException::class) fun create():Socket }
    interface TlsIdentity:AutoCloseable { fun context():SSLContext; fun pin():ByteArray; override fun close() }
    interface Listener { fun onPeer(peer:UUID,connected:Boolean){}; fun onFrame(authenticatedPeer:UUID,frame:ByteArray) }

    class Endpoint private constructor(private val addr:Inet4Address,private val prefix:Int) {
        fun address()=addr
        fun prefixLength()=prefix
        fun contains(other:InetAddress?):Boolean {
            if(other !is Inet4Address || !local(other))return false
            val a=addr.address;val b=other.address
            for(i in 0 until prefix){val mask=1 shl (7-i%8);if((a[i/8].toInt() and mask) != (b[i/8].toInt() and mask))return false}
            return true
        }
        override fun toString()="Local endpoint"
        companion object {
            @JvmStatic fun of(address:InetAddress?,prefix:Int):Endpoint {
                require(address is Inet4Address && local(address) && prefix in 8..32){"Local IPv4 network required"}
                return Endpoint(address,prefix)
            }
            private fun local(a:InetAddress)=!a.isAnyLocalAddress&&!a.isMulticastAddress&&(a.isSiteLocalAddress||a.isLinkLocalAddress||a.isLoopbackAddress)
        }
    }

    class RadioHint private constructor(private val mode:String,private val name:String,private val secret:String,private val modern:Boolean){
        fun kind()=mode;fun ssid()=name;fun passphrase()=secret;fun wpa3()=modern
        override fun toString()="Local radio hint ($mode)"
        companion object {
            @JvmStatic fun lan()=RadioHint("LAN","","",false)
            @JvmStatic fun wifi(kind:String?,ssid:String?,passphrase:String?,wpa3:Boolean):RadioHint{
                require(kind=="HOTSPOT"||kind=="WIFI_DIRECT"){"Unknown local radio mode"}
                require(ssid!=null&&ssid.toByteArray(StandardCharsets.UTF_8).size in 1..32&&passphrase!=null&&passphrase.toByteArray(StandardCharsets.UTF_8).size in 8..63&&!ssid.contains(0.toChar())&&!passphrase.contains(0.toChar())){"Invalid local Wi-Fi credentials"}
                return RadioHint(kind!!,ssid,passphrase,wpa3)
            }
        }
    }

    class Invite private constructor(private val ep:Endpoint,private val portNumber:Int,private val session:UUID,private val hostPeer:UUID,pinBytes:ByteArray,tokenBytes:ByteArray,private val radio:RadioHint):AutoCloseable{
        private val pin=pinBytes.clone();private val token=tokenBytes.clone();private var closed=false
        init { require(portNumber in 1..65535&&pinBytes.size==TOKEN&&tokenBytes.size==TOKEN){"Invalid local invitation"} }
        fun endpoint()=ep;fun port()=portNumber;fun sessionId()=session;fun hostPeerId()=hostPeer;fun radioHint()=radio
        @JvmSynthetic internal fun certificatePin()=pin.clone()
        @Synchronized @JvmSynthetic internal fun capability():ByteArray {check(!closed){"Invitation closed"};return token.clone()}
        @Synchronized fun encode():String {
            check(!closed){"Invitation closed"}
            try{
                val bytes=ByteArrayOutputStream(200);val d=DataOutputStream(bytes)
                header(d);d.write(ep.address().address);d.writeByte(ep.prefixLength());d.writeShort(portNumber);uuid(d,session);uuid(d,hostPeer);d.write(pin);d.write(token)
                d.writeByte(when(radio.kind()){ "LAN"->0;"HOTSPOT"->1;else->2 })
                if(radio.kind()!="LAN"){d.writeUTF(radio.ssid());d.writeUTF(radio.passphrase());d.writeBoolean(radio.wpa3())}
                d.flush();return QR_PREFIX+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray())
            }catch(e:IOException){throw IllegalStateException("Local invitation encoding failed")}
        }
        @Synchronized override fun close(){if(!closed){closed=true;wipe(token)}}
        override fun toString()="Local invitation (redacted)"
        companion object{
            @JvmSynthetic internal fun issue(ep:Endpoint,port:Int,session:UUID,host:UUID,pin:ByteArray,token:ByteArray,hint:RadioHint)=Invite(ep,port,session,host,pin,token,hint)
            @JvmStatic fun decode(text:String?):Invite{
                require(text!=null&&text.length<=1024&&text.startsWith(QR_PREFIX)&&text.substring(QR_PREFIX.length).matches(Regex("[A-Za-z0-9_-]+"))){"Invalid local invitation"}
                var raw:ByteArray?=null;var secret:ByteArray?=null
                try{
                    raw=Base64.getUrlDecoder().decode(text.substring(QR_PREFIX.length))
                    val d=DataInputStream(ByteArrayInputStream(raw));checkHeader(d);val addr=ByteArray(4);d.readFully(addr)
                    val ep=Endpoint.of(InetAddress.getByAddress(addr),d.readUnsignedByte());val port=d.readUnsignedShort()
                    val session=uuid(d);val host=uuid(d);val pin=ByteArray(TOKEN);secret=ByteArray(TOKEN);d.readFully(pin);d.readFully(secret)
                    val mode=d.readUnsignedByte()
                    val hint=when(mode){0->RadioHint.lan();1,2->RadioHint.wifi(if(mode==1)"HOTSPOT" else "WIFI_DIRECT",d.readUTF(),d.readUTF(),d.readBoolean());else->throw IOException()}
                    if(d.available()!=0)throw IOException()
                    return Invite(ep,port,session,host,pin,secret,hint)
                }catch(e:Exception){throw IllegalArgumentException("Invalid local invitation")}finally{wipe(raw);wipe(secret)}
            }
        }
    }

    private class Packet(body:ByteArray){val body=body.clone();val flushed=CompletableFuture<Void?>()}
    private fun interface FrameHandler{fun frame(data:ByteArray)}
    private fun interface CloseHandler{fun closed(link:Link)}
    private class Link(private val socket:SSLSocket,private val input:DataInputStream,private val output:DataOutputStream,val epoch:Long,private val handler:FrameHandler,private val onClose:CloseHandler):AutoCloseable{
        private val queueLock=java.lang.Object();private val urgent=ArrayDeque<Packet>();private val publicQueue=ArrayDeque<Packet>()
        private val closed=AtomicBoolean();private var sent=0L;private var received=0L
        fun start(){socket.soTimeout=0;thread("Nearby-link-reader",::read).start();thread("Nearby-link-writer",::write).start()}
        fun alive()=!closed.get()
        fun send(body:ByteArray?,privateLane:Boolean):CompletableFuture<Void?>{
            if(body==null||body.isEmpty()||body.size>MAX_FRAME)return failed("Invalid game frame")
            synchronized(queueLock){
                if(closed.get())return failed("Nearby peer disconnected")
                if(urgent.size+publicQueue.size>=MAX_QUEUE)return failed("Nearby peer queue full")
                val p=Packet(body);(if(privateLane)urgent else publicQueue).addLast(p);queueLock.notifyAll();return p.flushed
            }
        }
        private fun read(){
            try{while(!closed.get()){
                val e=input.readLong();val seq=input.readLong();val length=input.readInt()
                if(e!=epoch||seq!=received+1||seq<=0||length<=0||length>MAX_FRAME)throw IOException("Invalid game sequence")
                val data=ByteArray(length);input.readFully(data);received=seq;handler.frame(data)
            }}catch(e:Exception){}finally{close()}
        }
        private fun write(){
            var pending:Packet?=null;var urgentRun=0
            try{while(!closed.get()){
                val p=synchronized(queueLock){
                    while(!closed.get()&&urgent.isEmpty()&&publicQueue.isEmpty())queueLock.wait()
                    if(closed.get())null else if(urgent.isNotEmpty()&&(urgentRun<8||publicQueue.isEmpty())){urgentRun++;urgent.removeFirst()}else{urgentRun=0;publicQueue.removeFirst()}
                }?:break
                pending=p;val seq=++sent;if(seq<=0)throw IOException("Game sequence exhausted")
                output.writeLong(epoch);output.writeLong(seq);output.writeInt(p.body.size);output.write(p.body);output.flush();p.flushed.complete(null);wipe(p.body);pending=null
            }}catch(e:Exception){pending?.let{it.flushed.completeExceptionally(IOException("Nearby send failed"));wipe(it.body)}}finally{close()}
        }
        override fun close(){
            if(!closed.compareAndSet(false,true))return
            closeSocket(socket)
            synchronized(queueLock){
                val e=IOException("Nearby link closed")
                for(p in urgent){p.flushed.completeExceptionally(e);wipe(p.body)}
                for(p in publicQueue){p.flushed.completeExceptionally(e);wipe(p.body)}
                urgent.clear();publicQueue.clear();queueLock.notifyAll()
            }
            try{onClose.closed(this)}catch(e:RuntimeException){}
        }
    }

    private class Ticket(val peer:UUID,val expires:Long)
    private class Peer(val id:UUID){var epoch=0L;var resumeDigest:ByteArray?=null;var link:Link?=null;var announced=false}

    class Host private constructor(private val ep:Endpoint,private val server:ServerSocket,private val identity:TlsIdentity,private val listener:Listener):AutoCloseable{
        private val certPin=identity.pin().clone();private val session=UUID.randomUUID();private val hostPeer=UUID.randomUUID()
        private val state=Any();private val tickets=HashMap<String,Ticket>();private val peers=HashMap<UUID,Peer>()
        private val authenticating=ConcurrentHashMap.newKeySet<Socket>();private val closed=AtomicBoolean()
        private val auth=ThreadPoolExecutor(4,4,0,TimeUnit.SECONDS,ArrayBlockingQueue(24)){r->thread("Nearby-auth",r)}
        init{
            if(certPin.size!=TOKEN||!server.isBound||server.isClosed||ep.address()!=server.inetAddress||server.localPort<1)throw IOException("Local server must bind exact local address")
            thread("Nearby-listener",::accept).start()
        }
        fun endpoint()=ep;fun port()=server.localPort;fun sessionId()=session;fun hostPeerId()=hostPeer
        private fun purge(){val now=System.nanoTime();tickets.values.removeIf{now-it.expires>=0}}
        fun invite(hint:RadioHint)=inviteFor(UUID.randomUUID(),hint)
        fun inviteFor(assignedPeer:UUID,hint:RadioHint):Invite{
            val token=randomToken()
            try{synchronized(state){
                check(!closed.get()){"Local host closed"};purge()
                check(assignedPeer!=hostPeer&&!peers.containsKey(assignedPeer)&&tickets.values.none{it.peer==assignedPeer}&&peers.size+tickets.size<MAX_PEERS){"Peer invitation unavailable"}
                tickets[tokenKey(token)]=Ticket(assignedPeer,System.nanoTime()+INVITE_LIFETIME)
                return Invite.issue(ep,port(),session,hostPeer,certPin,token,hint)
            }}finally{wipe(token)}
        }
        fun connectedPeers():Set<UUID> = synchronized(state){Collections.unmodifiableSet(peers.values.filter{it.announced&&it.link?.alive()==true}.mapTo(HashSet()){it.id})}
        fun sendPrivate(peer:UUID,frame:ByteArray?):CompletableFuture<Void?> = synchronized(state){peers[peer]?.takeIf{it.announced}?.link?.send(frame,true)?:failed("Nearby peer unavailable")}
        fun broadcastPublic(frame:ByteArray?):CompletableFuture<Void?>{
            if(frame==null||frame.isEmpty()||frame.size>MAX_FRAME)return failed("Invalid game frame")
            val sends=synchronized(state){peers.values.filter{it.announced}.mapNotNull{it.link?.send(frame,false)}}
            return CompletableFuture.allOf(*sends.toTypedArray())
        }
        fun revokePeer(peer:UUID){
            val p=synchronized(state){tickets.values.removeIf{it.peer==peer};peers.remove(peer)?.also{wipe(it.resumeDigest)}}
            if(p!=null){p.link?.close();if(p.announced)notifyPeer(peer,false)}
        }
        private fun notifyPeer(peer:UUID,up:Boolean){try{listener.onPeer(peer,up)}catch(e:RuntimeException){}}
        private fun accept(){
            while(!closed.get())try{
                val raw=server.accept()
                if(!ep.contains(raw.inetAddress)){closeSocket(raw);continue}
                authenticating.add(raw)
                try{auth.execute{authenticate(raw)}}catch(e:RejectedExecutionException){authenticating.remove(raw);closeSocket(raw)}
            }catch(e:IOException){if(!closed.get())close()}
        }
        private fun authenticate(raw:Socket){
            var socket:SSLSocket?=null;var pending:Link?=null;var cap:ByteArray?=null;var newResume:ByteArray?=null
            try{
                val accepted=identity.context().socketFactory.createSocket(raw,raw.inetAddress.hostAddress,raw.port,true) as SSLSocket
                socket=accepted;tls(accepted,false);accepted.startHandshake()
                val input=DataInputStream(BufferedInputStream(accepted.inputStream));val output=DataOutputStream(BufferedOutputStream(accepted.outputStream))
                checkHeader(input);if(session!=uuid(input))throw IOException("Invalid local session")
                val mode=input.readUnsignedByte();val resumePeer=if(mode==2)uuid(input)else null
                if(mode!=1&&mode!=2)throw IOException("Invalid local credential")
                val credential=ByteArray(TOKEN);cap=credential;input.readFully(credential)
                val resumeToken=randomToken();newResume=resumeToken
                val (peer,link,replaced)=synchronized(state){
                    if(closed.get())throw IOException("Host closed")
                    val p=if(mode==1){
                        purge();val t=tickets.remove(tokenKey(credential))?:throw IOException("Invitation unavailable")
                        if(peers.containsKey(t.peer))throw IOException("Invitation unavailable")
                        Peer(t.peer).also{peers[it.id]=it}
                    }else{
                        val existing=peers[resumePeer]?:throw IOException("Resume unavailable")
                        val digest=existing.resumeDigest?:throw IOException("Resume unavailable")
                        if(!MessageDigest.isEqual(digest,sha(credential)))throw IOException("Resume unavailable")
                        existing
                    }
                    wipe(p.resumeDigest);p.resumeDigest=sha(resumeToken);val next=++p.epoch
                    if(next<=0)throw IOException("Local epoch exhausted")
                    val replaced=p.link;p.announced=false
                    val fresh=Link(accepted,input,output,next,{data->
                        synchronized(state){
                            if(peers[p.id]!==p||p.link?.epoch!=next||!p.announced)throw IOException("Stale local peer")
                            listener.onFrame(p.id,data)
                        }
                    },{gone->detach(p,gone)})
                    p.link=fresh;pending=fresh;Triple(p,fresh,replaced)
                }
                replaced?.close()
                header(output);uuid(output,session);uuid(output,hostPeer);uuid(output,peer.id);output.writeLong(link.epoch);output.write(resumeToken);output.flush()
                synchronized(state){if(closed.get()||peer.link!==link)throw IOException("Local peer replaced");peer.announced=true}
                notifyPeer(peer.id,true);link.start();pending=null;socket=null
            }catch(e:Exception){pending?.close();closeSocket(socket?:raw)}
            finally{wipe(cap);wipe(newResume);authenticating.remove(raw)}
        }
        private fun detach(peer:Peer,link:Link){
            val notify=synchronized(state){
                if(peers[peer.id]===peer&&peer.link===link){peer.link=null;val announced=peer.announced;peer.announced=false;announced}else false
            }
            if(notify)notifyPeer(peer.id,false)
        }
        override fun close(){
            if(!closed.compareAndSet(false,true))return
            try{server.close()}catch(e:IOException){}
            for(s in authenticating)closeSocket(s);auth.shutdownNow()
            val all=synchronized(state){tickets.clear();val copy=ArrayList(peers.values);peers.clear();for(p in copy)wipe(p.resumeDigest);copy}
            for(p in all){p.link?.close();if(p.announced)notifyPeer(p.id,false)}
            identity.close()
        }
        companion object{
            @JvmStatic @Throws(IOException::class) fun start(endpoint:Endpoint,identity:TlsIdentity,listener:Listener):Host{
                val s=ServerSocket()
                try{s.bind(InetSocketAddress(endpoint.address(),0),32);return start(endpoint,s,identity,listener)}
                catch(e:Exception){try{s.close()}catch(ignored:IOException){};identity.close();if(e is IOException)throw e;throw IOException("Local host failed")}
            }
            @JvmStatic @Throws(IOException::class) fun start(endpoint:Endpoint,bound:ServerSocket,identity:TlsIdentity,listener:Listener):Host{
                try{return Host(endpoint,bound,identity,listener)}
                catch(e:Exception){try{bound.close()}catch(ignored:IOException){};identity.close();if(e is IOException)throw e;throw IOException("Local host failed")}
            }
        }
    }

    class Client private constructor(invite:Invite,private val listener:Listener):AutoCloseable{
        private val endpoint=invite.endpoint();private val port=invite.port();private val session=invite.sessionId();private val hostPeer=invite.hostPeerId();private val pin=invite.certificatePin()
        private var peer:UUID?=null;private var resume:ByteArray?=null;private var link:Link?=null;private var closed=false;private var lastEpoch=0L
        fun sessionId()=session;fun hostPeerId()=hostPeer
        @Synchronized fun peerId():UUID?=peer
        @Synchronized fun connected()=!closed&&link?.alive()==true
        @Synchronized fun send(frame:ByteArray?):CompletableFuture<Void?> = if(connected())link!!.send(frame,true)else failed("Nearby host disconnected")
        @Synchronized @Throws(Exception::class) fun reconnect(connector:SocketConnector){
            val stored=resume
            if(closed||stored==null||peer==null)throw IOException("Local resume unavailable")
            if(connected())throw IOException("Already connected")
            val cap=stored.clone();try{open(connector,2,cap)}finally{wipe(cap)}
        }
        @Synchronized private fun open(connector:SocketConnector,mode:Int,cap:ByteArray){
            val raw=connector.create();var socket:SSLSocket?=null;var nextResume:ByteArray?=null;var pending:Link?=null
            try{
                if(raw.isConnected)throw IOException("Expected local unconnected socket")
                raw.connect(InetSocketAddress(endpoint.address(),port),HELLO_TIMEOUT)
                if(endpoint.address()!=raw.inetAddress||!endpoint.contains(raw.localAddress))throw IOException("Local route mismatch")
                val secured=pinned(pin).socketFactory.createSocket(raw,endpoint.address().hostAddress,port,true) as SSLSocket
                socket=secured;tls(secured,true);secured.startHandshake()
                val input=DataInputStream(BufferedInputStream(secured.inputStream));val output=DataOutputStream(BufferedOutputStream(secured.outputStream))
                header(output);uuid(output,session);output.writeByte(mode);if(mode==2)uuid(output,peer!!);output.write(cap);output.flush()
                checkHeader(input);if(session!=uuid(input)||hostPeer!=uuid(input))throw IOException("Local host session mismatch")
                val assigned=uuid(input);if(assigned==hostPeer||(mode==2&&assigned!=peer))throw IOException("Local peer identity mismatch")
                val epoch=input.readLong();if(epoch<=lastEpoch)throw IOException("Local epoch mismatch")
                val freshResume=ByteArray(TOKEN);nextResume=freshResume;input.readFully(freshResume)
                peer=assigned;lastEpoch=epoch;wipe(resume);resume=freshResume;nextResume=null
                val fresh=Link(secured,input,output,epoch,{data->
                    synchronized(this){if(link?.epoch!=epoch||closed)throw IOException("Stale local host");listener.onFrame(hostPeer,data)}
                },::detach)
                pending=fresh;link=fresh;notifyPeer(true);fresh.start();socket=null;pending=null
            }catch(e:Exception){pending?.close();closeSocket(socket?:raw);throw e}finally{wipe(nextResume)}
        }
        private fun notifyPeer(up:Boolean){try{listener.onPeer(hostPeer,up)}catch(e:RuntimeException){}}
        private fun detach(gone:Link){val notify=synchronized(this){if(link===gone){link=null;true}else false};if(notify)notifyPeer(false)}
        fun disconnect(){val old=synchronized(this){val old=link;link=null;old};if(old!=null){old.close();notifyPeer(false)}}
        override fun close(){val old=synchronized(this){if(closed)return;closed=true;wipe(resume);resume=null;val old=link;link=null;old};if(old!=null){old.close();notifyPeer(false)}}
        companion object {
            @JvmStatic @Throws(Exception::class) fun connect(invite:Invite,connector:SocketConnector,listener:Listener):Client{
                val c=Client(invite,listener);val cap=invite.capability()
                try{c.open(connector,1,cap);return c}catch(e:Exception){c.close();throw e}finally{wipe(cap)}
            }
        }
    }

    companion object{
        const val QR_PREFIX="nocturne-local:v1:"
        private const val MAGIC=0x4e4c4731
        private const val VERSION=1
        private const val TOKEN=32
        private const val MAX_PEERS=20
        private const val MAX_FRAME=65536
        private const val MAX_QUEUE=64
        private const val HELLO_TIMEOUT=8000
        private val INVITE_LIFETIME=TimeUnit.MINUTES.toNanos(3)
        private val RANDOM=SecureRandom()
        @JvmStatic fun pinCertificate(cert:X509Certificate)=sha(cert.publicKey.encoded)
        private fun randomToken()=ByteArray(TOKEN).also{RANDOM.nextBytes(it)}
        private fun sha(bytes:ByteArray):ByteArray=try{MessageDigest.getInstance("SHA-256").digest(bytes)}catch(e:NoSuchAlgorithmException){throw IllegalStateException("SHA-256 unavailable")}
        private fun tokenKey(bytes:ByteArray)=Base64.getUrlEncoder().withoutPadding().encodeToString(sha(bytes))
        private fun wipe(bytes:ByteArray?){bytes?.fill(0)}
        private fun uuid(out:DataOutputStream,id:UUID){out.writeLong(id.mostSignificantBits);out.writeLong(id.leastSignificantBits)}
        private fun uuid(input:DataInputStream)=UUID(input.readLong(),input.readLong())
        private fun header(out:DataOutputStream){out.writeInt(MAGIC);out.writeByte(VERSION)}
        private fun checkHeader(input:DataInputStream){if(input.readInt()!=MAGIC||input.readUnsignedByte()!=VERSION)throw IOException("Invalid game link")}
        private fun <T> failed(message:String)=CompletableFuture<T>().also{it.completeExceptionally(IOException(message))}
        private fun closeSocket(socket:Socket){try{socket.close()}catch(e:IOException){}}
        private fun thread(name:String,job:Runnable)=Thread(job,name).also{it.isDaemon=true}
        private fun tls(s:SSLSocket,client:Boolean){
            s.useClientMode=client;if(!client)s.needClientAuth=false
            val protocols=listOf("TLSv1.3","TLSv1.2").filter{s.supportedProtocols.contains(it)}
            val suites=listOf("TLS_AES_128_GCM_SHA256","TLS_AES_256_GCM_SHA384","TLS_CHACHA20_POLY1305_SHA256","TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256","TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384","TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256").filter{s.supportedCipherSuites.contains(it)}
            if(protocols.isEmpty()||suites.isEmpty())throw IOException("Secure TLS unavailable")
            s.enabledProtocols=protocols.toTypedArray();s.enabledCipherSuites=suites.toTypedArray();s.tcpNoDelay=true;s.soTimeout=HELLO_TIMEOUT
        }
        private fun pinned(pin:ByteArray):SSLContext{
            val trust=object:X509TrustManager{
                override fun getAcceptedIssuers()=emptyArray<X509Certificate>()
                override fun checkClientTrusted(chain:Array<out X509Certificate>?,auth:String?){throw CertificateException("Unexpected client certificate")}
                override fun checkServerTrusted(chain:Array<out X509Certificate>?,auth:String?){
                    if(chain.isNullOrEmpty()||!MessageDigest.isEqual(pin,pinCertificate(chain[0])))throw CertificateException("Host identity mismatch")
                    chain[0].checkValidity()
                }
            }
            return SSLContext.getInstance("TLS").also{it.init(null,arrayOf<TrustManager>(trust),RANDOM)}
        }
    }
}
