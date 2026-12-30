package com.nocturne.towns.transport;

import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Volatile, authenticated, local-only game transport. Standard JSSE TLS, one-use
 * physically delivered invitation capabilities, exact local socket binding.
 * No SimpleX, Internet endpoint, automatic replay, or durable application queue.
 */
public final class NearbyLink {
 private NearbyLink(){}
 public static final String QR_PREFIX="nocturne-local:v1:";
 private static final int MAGIC=0x4e4c4731,VERSION=1,TOKEN=32,MAX_PEERS=20,MAX_FRAME=65536,MAX_QUEUE=64,HELLO_TIMEOUT=8000;
 private static final long INVITE_LIFETIME=TimeUnit.MINUTES.toNanos(3);
 private static final SecureRandom RANDOM=new SecureRandom();

 public interface SocketConnector { Socket create() throws IOException; }
 public interface TlsIdentity extends AutoCloseable { SSLContext context(); byte[] pin(); @Override void close(); }
 public interface Listener {
  default void onPeer(UUID peer,boolean connected){}
  void onFrame(UUID authenticatedPeer,byte[] frame);
 }

 /** Exact IPv4 address and prefix from the selected local interface. Loopback is
  * permitted only as a local address (also supports desktop test fixtures). */
 public static final class Endpoint {
  private final Inet4Address address;private final int prefix;
  private Endpoint(Inet4Address address,int prefix){this.address=address;this.prefix=prefix;}
  public static Endpoint of(InetAddress address,int prefix){
   if(!(address instanceof Inet4Address)||!local(address)||prefix<8||prefix>32)throw new IllegalArgumentException("Local IPv4 network required");
   return new Endpoint((Inet4Address)address,prefix);
  }
  public Inet4Address address(){return address;}public int prefixLength(){return prefix;}
  public boolean contains(InetAddress other){if(!(other instanceof Inet4Address)||!local(other))return false;byte[] a=address.getAddress(),b=other.getAddress();for(int i=0;i<prefix;i++){int mask=1<<(7-i%8);if((a[i/8]&mask)!=(b[i/8]&mask))return false;}return true;}
  private static boolean local(InetAddress a){return !a.isAnyLocalAddress()&&!a.isMulticastAddress()&&(a.isSiteLocalAddress()||a.isLinkLocalAddress()||a.isLoopbackAddress());}
  @Override public String toString(){return "Local endpoint";}
 }

 /** Optional radio hints in a physical QR only; never log or persist credentials. */
 public static final class RadioHint {
  private final String kind,ssid,passphrase;private final boolean wpa3;
  private RadioHint(String kind,String ssid,String passphrase,boolean wpa3){this.kind=kind;this.ssid=ssid;this.passphrase=passphrase;this.wpa3=wpa3;}
  public static RadioHint lan(){return new RadioHint("LAN","","",false);}
  public static RadioHint wifi(String kind,String ssid,String passphrase,boolean wpa3){
   if(!"HOTSPOT".equals(kind)&&!"WIFI_DIRECT".equals(kind))throw new IllegalArgumentException("Unknown local radio mode");
   if(ssid==null||ssid.getBytes(StandardCharsets.UTF_8).length<1||ssid.getBytes(StandardCharsets.UTF_8).length>32||passphrase==null||passphrase.getBytes(StandardCharsets.UTF_8).length<8||passphrase.getBytes(StandardCharsets.UTF_8).length>63||ssid.indexOf('\0')>=0||passphrase.indexOf('\0')>=0)throw new IllegalArgumentException("Invalid local Wi-Fi credentials");
   return new RadioHint(kind,ssid,passphrase,wpa3);
  }
  public String kind(){return kind;}public String ssid(){return ssid;}public String passphrase(){return passphrase;}public boolean wpa3(){return wpa3;}
  @Override public String toString(){return "Local radio hint ("+kind+")";}
 }

 /** Bounded binary QR. The capability is one-use, short-lived and retained only in RAM. */
 public static final class Invite implements AutoCloseable {
  private final Endpoint endpoint;private final int port;private final UUID session,hostPeer;private final byte[] pin,token;private final RadioHint radio;private boolean closed;
  private Invite(Endpoint endpoint,int port,UUID session,UUID hostPeer,byte[] pin,byte[] token,RadioHint radio){if(port<1||port>65535||pin.length!=TOKEN||token.length!=TOKEN)throw new IllegalArgumentException("Invalid local invitation");this.endpoint=endpoint;this.port=port;this.session=session;this.hostPeer=hostPeer;this.pin=pin.clone();this.token=token.clone();this.radio=Objects.requireNonNull(radio);}
  public Endpoint endpoint(){return endpoint;}public int port(){return port;}public UUID sessionId(){return session;}public UUID hostPeerId(){return hostPeer;}public RadioHint radioHint(){return radio;}
  private synchronized byte[] capability(){if(closed)throw new IllegalStateException("Invitation closed");return token.clone();}
  public synchronized String encode(){
   if(closed)throw new IllegalStateException("Invitation closed");
   try{ByteArrayOutputStream bytes=new ByteArrayOutputStream(200);DataOutputStream d=new DataOutputStream(bytes);d.writeInt(MAGIC);d.writeByte(VERSION);d.write(endpoint.address().getAddress());d.writeByte(endpoint.prefixLength());d.writeShort(port);uuid(d,session);uuid(d,hostPeer);d.write(pin);d.write(token);d.writeByte("LAN".equals(radio.kind())?0:"HOTSPOT".equals(radio.kind())?1:2);if(!"LAN".equals(radio.kind())){d.writeUTF(radio.ssid());d.writeUTF(radio.passphrase());d.writeBoolean(radio.wpa3());}d.flush();return QR_PREFIX+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());}catch(IOException impossible){throw new IllegalStateException("Local invitation encoding failed");}
  }
  public static Invite decode(String text){
   if(text==null||text.length()>1024||!text.startsWith(QR_PREFIX)||!text.substring(QR_PREFIX.length()).matches("[A-Za-z0-9_-]+"))throw new IllegalArgumentException("Invalid local invitation");
   byte[] raw=null,secret=null;
   try{raw=Base64.getUrlDecoder().decode(text.substring(QR_PREFIX.length()));DataInputStream d=new DataInputStream(new ByteArrayInputStream(raw));if(d.readInt()!=MAGIC||d.readUnsignedByte()!=VERSION)throw new IOException();byte[] address=new byte[4];d.readFully(address);Endpoint ep=Endpoint.of(InetAddress.getByAddress(address),d.readUnsignedByte());int port=d.readUnsignedShort();UUID session=uuid(d),host=uuid(d);byte[] pin=new byte[TOKEN];secret=new byte[TOKEN];d.readFully(pin);d.readFully(secret);int mode=d.readUnsignedByte();RadioHint hint;if(mode==0)hint=RadioHint.lan();else if(mode==1||mode==2)hint=RadioHint.wifi(mode==1?"HOTSPOT":"WIFI_DIRECT",d.readUTF(),d.readUTF(),d.readBoolean());else throw new IOException();if(d.available()!=0)throw new IOException();return new Invite(ep,port,session,host,pin,secret,hint);
   }catch(Exception e){throw new IllegalArgumentException("Invalid local invitation");}finally{wipe(raw);wipe(secret);}
  }
  @Override public synchronized void close(){if(!closed){closed=true;wipe(token);}}
  @Override public String toString(){return "Local invitation (redacted)";}
 }

 public static byte[] pinCertificate(X509Certificate cert){return sha(cert.getPublicKey().getEncoded());}
 private static byte[] randomToken(){byte[] b=new byte[TOKEN];RANDOM.nextBytes(b);return b;}
 private static byte[] sha(byte[] b){try{return MessageDigest.getInstance("SHA-256").digest(b);}catch(NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable");}}
 private static String tokenKey(byte[] b){return Base64.getUrlEncoder().withoutPadding().encodeToString(sha(b));}
 private static void wipe(byte[] b){if(b!=null)Arrays.fill(b,(byte)0);}
 private static void uuid(DataOutputStream d,UUID id)throws IOException{d.writeLong(id.getMostSignificantBits());d.writeLong(id.getLeastSignificantBits());}
 private static UUID uuid(DataInputStream d)throws IOException{return new UUID(d.readLong(),d.readLong());}
 private static void header(DataOutputStream d)throws IOException{d.writeInt(MAGIC);d.writeByte(VERSION);}
 private static void checkHeader(DataInputStream d)throws IOException{if(d.readInt()!=MAGIC||d.readUnsignedByte()!=VERSION)throw new IOException("Invalid game link");}
 private static <T> CompletableFuture<T> failed(String message){CompletableFuture<T> f=new CompletableFuture<>();f.completeExceptionally(new IOException(message));return f;}
 private static void closeSocket(Socket s){try{s.close();}catch(IOException ignored){}}
 private static Thread thread(String name,Runnable job){Thread t=new Thread(job,name);t.setDaemon(true);return t;}
 private static void tls(SSLSocket s,boolean client)throws IOException{
  s.setUseClientMode(client);if(!client)s.setNeedClientAuth(false);
  List<String> supported=Arrays.asList(s.getSupportedProtocols());ArrayList<String> protocols=new ArrayList<>();for(String v:new String[]{"TLSv1.3","TLSv1.2"})if(supported.contains(v))protocols.add(v);
  List<String> available=Arrays.asList(s.getSupportedCipherSuites());ArrayList<String> suites=new ArrayList<>();for(String v:new String[]{"TLS_AES_128_GCM_SHA256","TLS_AES_256_GCM_SHA384","TLS_CHACHA20_POLY1305_SHA256","TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256","TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384","TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256"})if(available.contains(v))suites.add(v);
  if(protocols.isEmpty()||suites.isEmpty())throw new IOException("Secure TLS unavailable");
  s.setEnabledProtocols(protocols.toArray(new String[0]));s.setEnabledCipherSuites(suites.toArray(new String[0]));s.setTcpNoDelay(true);s.setSoTimeout(HELLO_TIMEOUT);
 }
 private static SSLContext pinned(byte[] pin)throws GeneralSecurityException{
  X509TrustManager trust=new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] chain,String auth)throws CertificateException{throw new CertificateException("Unexpected client certificate");}
   public void checkServerTrusted(X509Certificate[] chain,String auth)throws CertificateException{if(chain==null||chain.length<1||!MessageDigest.isEqual(pin,pinCertificate(chain[0])))throw new CertificateException("Host identity mismatch");chain[0].checkValidity();}
  };
  SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(null,new TrustManager[]{trust},RANDOM);return ctx;
 }

 private static final class Packet {
  final byte[] body;final CompletableFuture<Void> flushed=new CompletableFuture<>();
  Packet(byte[] body){this.body=body.clone();}
 }
 private interface FrameHandler{void frame(byte[] data)throws Exception;}
 private interface CloseHandler{void closed(Link link);}
 private static final class Link implements AutoCloseable {
  final SSLSocket socket;final DataInputStream in;final DataOutputStream out;final long epoch;final FrameHandler handler;final CloseHandler onClose;
  final Object queueLock=new Object();final ArrayDeque<Packet> urgent=new ArrayDeque<>(),publicQueue=new ArrayDeque<>();final AtomicBoolean closed=new AtomicBoolean();long sent,received;
  Link(SSLSocket socket,DataInputStream in,DataOutputStream out,long epoch,FrameHandler handler,CloseHandler closeHandler){this.socket=socket;this.in=in;this.out=out;this.epoch=epoch;this.handler=handler;this.onClose=closeHandler;}
  void start()throws IOException{socket.setSoTimeout(0);thread("Nearby-link-reader",this::read).start();thread("Nearby-link-writer",this::write).start();}
  boolean alive(){return !closed.get();}
  CompletableFuture<Void> send(byte[] body,boolean privateLane){
   if(body==null||body.length==0||body.length>MAX_FRAME)return failed("Invalid game frame");
   synchronized(queueLock){if(closed.get())return failed("Nearby peer disconnected");if(urgent.size()+publicQueue.size()>=MAX_QUEUE)return failed("Nearby peer queue full");Packet p=new Packet(body);(privateLane?urgent:publicQueue).addLast(p);queueLock.notifyAll();return p.flushed;}
  }
  void read(){try{while(!closed.get()){long e=in.readLong(),seq=in.readLong();int length=in.readInt();if(e!=epoch||seq!=received+1||seq<=0||length<=0||length>MAX_FRAME)throw new IOException("Invalid game sequence");byte[] data=new byte[length];in.readFully(data);received=seq;handler.frame(data);}}catch(Exception ignored){}finally{close();}}
  void write(){Packet p=null;int urgentRun=0;try{while(!closed.get()){
   synchronized(queueLock){while(!closed.get()&&urgent.isEmpty()&&publicQueue.isEmpty())queueLock.wait();if(closed.get())break;if(!urgent.isEmpty()&&(urgentRun<8||publicQueue.isEmpty())){p=urgent.removeFirst();urgentRun++;}else{p=publicQueue.removeFirst();urgentRun=0;}}
   long seq=++sent;if(seq<=0)throw new IOException("Game sequence exhausted");out.writeLong(epoch);out.writeLong(seq);out.writeInt(p.body.length);out.write(p.body);out.flush();p.flushed.complete(null);wipe(p.body);p=null;
  }}catch(Exception e){if(p!=null){p.flushed.completeExceptionally(new IOException("Nearby send failed"));wipe(p.body);}}finally{close();}}
  @Override public void close(){if(!closed.compareAndSet(false,true))return;closeSocket(socket);synchronized(queueLock){IOException e=new IOException("Nearby link closed");for(Packet p:urgent){p.flushed.completeExceptionally(e);wipe(p.body);}for(Packet p:publicQueue){p.flushed.completeExceptionally(e);wipe(p.body);}urgent.clear();publicQueue.clear();queueLock.notifyAll();}try{onClose.closed(this);}catch(RuntimeException ignored){}}
 }

 private static final class Ticket{final UUID peer;final long expires;Ticket(UUID peer,long expires){this.peer=peer;this.expires=expires;}}
 private static final class Peer{final UUID id;long epoch;byte[] resumeDigest;Link link;boolean announced;Peer(UUID id){this.id=id;}}

 public static final class Host implements AutoCloseable {
  private final Endpoint endpoint;private final TlsIdentity identity;private final ServerSocket server;private final Listener listener;private final byte[] certPin;
  private final UUID session=UUID.randomUUID(),hostPeer=UUID.randomUUID();private final Object state=new Object();private final Map<String,Ticket> tickets=new HashMap<>();private final Map<UUID,Peer> peers=new HashMap<>();
  private final Set<Socket> authenticating=ConcurrentHashMap.newKeySet();private final AtomicBoolean closed=new AtomicBoolean();
  private final ThreadPoolExecutor auth=new ThreadPoolExecutor(4,4,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(24),r->thread("Nearby-auth",r));
  private Host(Endpoint ep,ServerSocket bound,TlsIdentity identity,Listener listener)throws IOException{this.endpoint=Objects.requireNonNull(ep);this.identity=Objects.requireNonNull(identity);this.listener=Objects.requireNonNull(listener);this.certPin=identity.pin().clone();if(certPin.length!=TOKEN||!bound.isBound()||bound.isClosed()||!ep.address().equals(bound.getInetAddress())||bound.getLocalPort()<1)throw new IOException("Local server must bind exact local address");this.server=bound;thread("Nearby-listener",this::accept).start();}
  public static Host start(Endpoint endpoint,TlsIdentity identity,Listener listener)throws IOException{ServerSocket s=new ServerSocket();try{s.bind(new InetSocketAddress(endpoint.address(),0),32);return start(endpoint,s,identity,listener);}catch(Exception e){try{s.close();}catch(IOException ignored){}identity.close();if(e instanceof IOException)throw (IOException)e;throw new IOException("Local host failed");}}
  public static Host start(Endpoint endpoint,ServerSocket bound,TlsIdentity identity,Listener listener)throws IOException{try{return new Host(endpoint,bound,identity,listener);}catch(Exception e){try{bound.close();}catch(IOException ignored){}identity.close();if(e instanceof IOException)throw (IOException)e;throw new IOException("Local host failed");}}
  public Endpoint endpoint(){return endpoint;}public int port(){return server.getLocalPort();}public UUID sessionId(){return session;}public UUID hostPeerId(){return hostPeer;}
  private void purge(){long now=System.nanoTime();tickets.values().removeIf(t->now-t.expires>=0);}
  public Invite invite(RadioHint hint){return inviteFor(UUID.randomUUID(),hint);}
  public Invite inviteFor(UUID assignedPeer,RadioHint hint){Objects.requireNonNull(assignedPeer);Objects.requireNonNull(hint);byte[] token=randomToken();try{synchronized(state){if(closed.get())throw new IllegalStateException("Local host closed");purge();if(assignedPeer.equals(hostPeer)||peers.containsKey(assignedPeer)||tickets.values().stream().anyMatch(t->t.peer.equals(assignedPeer))||peers.size()+tickets.size()>=MAX_PEERS)throw new IllegalStateException("Peer invitation unavailable");tickets.put(tokenKey(token),new Ticket(assignedPeer,System.nanoTime()+INVITE_LIFETIME));return new Invite(endpoint,port(),session,hostPeer,certPin,token,hint);}}finally{wipe(token);}}
  public Set<UUID> connectedPeers(){synchronized(state){Set<UUID> out=new HashSet<>();for(Peer p:peers.values())if(p.announced&&p.link!=null&&p.link.alive())out.add(p.id);return Collections.unmodifiableSet(out);}}
  public CompletableFuture<Void> sendPrivate(UUID peer,byte[] frame){synchronized(state){Peer p=peers.get(peer);return p!=null&&p.announced&&p.link!=null?p.link.send(frame,true):failed("Nearby peer unavailable");}}
  public CompletableFuture<Void> broadcastPublic(byte[] frame){if(frame==null||frame.length==0||frame.length>MAX_FRAME)return failed("Invalid game frame");ArrayList<CompletableFuture<Void>> sends=new ArrayList<>();synchronized(state){for(Peer p:peers.values())if(p.announced&&p.link!=null)sends.add(p.link.send(frame,false));}return CompletableFuture.allOf(sends.toArray(new CompletableFuture[0]));}
  public void revokePeer(UUID peer){Peer p;synchronized(state){tickets.values().removeIf(t->t.peer.equals(peer));p=peers.remove(peer);if(p!=null)wipe(p.resumeDigest);}if(p!=null){if(p.link!=null)p.link.close();if(p.announced)notifyPeer(peer,false);}}
  private void notifyPeer(UUID peer,boolean up){try{listener.onPeer(peer,up);}catch(RuntimeException ignored){}}
  private void accept(){while(!closed.get())try{Socket raw=server.accept();if(!endpoint.contains(raw.getInetAddress())){closeSocket(raw);continue;}authenticating.add(raw);try{auth.execute(()->authenticate(raw));}catch(RejectedExecutionException e){authenticating.remove(raw);closeSocket(raw);}}catch(IOException e){if(!closed.get())close();}}
  private void authenticate(Socket raw){
   SSLSocket socket=null;Link link=null;byte[] cap=null,newResume=null;Peer peer=null;Link replaced=null;
   try{
    socket=(SSLSocket)identity.context().getSocketFactory().createSocket(raw,raw.getInetAddress().getHostAddress(),raw.getPort(),true);tls(socket,false);socket.startHandshake();
    DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));DataOutputStream out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));checkHeader(in);if(!session.equals(uuid(in)))throw new IOException("Invalid local session");int mode=in.readUnsignedByte();UUID resumePeer=mode==2?uuid(in):null;if(mode!=1&&mode!=2)throw new IOException("Invalid local credential");cap=new byte[TOKEN];in.readFully(cap);newResume=randomToken();final SSLSocket accepted=socket;
    synchronized(state){
     if(closed.get())throw new IOException("Host closed");
     if(mode==1){purge();Ticket t=tickets.remove(tokenKey(cap));if(t==null||peers.containsKey(t.peer))throw new IOException("Invitation unavailable");peer=new Peer(t.peer);peers.put(peer.id,peer);}
     else{peer=peers.get(resumePeer);if(peer==null||peer.resumeDigest==null||!MessageDigest.isEqual(peer.resumeDigest,sha(cap)))throw new IOException("Resume unavailable");}
     wipe(peer.resumeDigest);peer.resumeDigest=sha(newResume);long next=++peer.epoch;if(next<=0)throw new IOException("Local epoch exhausted");final Peer authenticated=peer;replaced=peer.link;peer.announced=false;
     link=new Link(accepted,in,out,next,data->{synchronized(state){if(peers.get(authenticated.id)!=authenticated||authenticated.link==null||authenticated.link.epoch!=next||!authenticated.announced)throw new IOException("Stale local peer");listener.onFrame(authenticated.id,data);}},gone->detach(authenticated,gone));peer.link=link;
    }
    if(replaced!=null)replaced.close();
    header(out);uuid(out,session);uuid(out,hostPeer);uuid(out,peer.id);out.writeLong(link.epoch);out.write(newResume);out.flush();
    synchronized(state){if(closed.get()||peer.link!=link)throw new IOException("Local peer replaced");peer.announced=true;}
    notifyPeer(peer.id,true);link.start();link=null;socket=null;
   }catch(Exception ignored){if(link!=null)link.close();if(socket!=null)closeSocket(socket);else closeSocket(raw);}finally{wipe(cap);wipe(newResume);authenticating.remove(raw);}
  }
  private void detach(Peer peer,Link link){boolean notify=false;synchronized(state){if(peers.get(peer.id)==peer&&peer.link==link){peer.link=null;notify=peer.announced;peer.announced=false;}}if(notify)notifyPeer(peer.id,false);}
  @Override public void close(){if(!closed.compareAndSet(false,true))return;try{server.close();}catch(IOException ignored){}for(Socket s:authenticating)closeSocket(s);auth.shutdownNow();List<Peer> all;synchronized(state){tickets.clear();all=new ArrayList<>(peers.values());peers.clear();for(Peer p:all)wipe(p.resumeDigest);}for(Peer p:all){if(p.link!=null)p.link.close();if(p.announced)notifyPeer(p.id,false);}identity.close();}
 }

 public static final class Client implements AutoCloseable {
  private final Endpoint endpoint;private final int port;private final UUID session,hostPeer;private final byte[] pin;private final Listener listener;private UUID peer;private byte[] resume;private Link link;private boolean closed;private long lastEpoch;
  private Client(Invite invite,Listener listener){endpoint=invite.endpoint;port=invite.port;session=invite.session;hostPeer=invite.hostPeer;pin=invite.pin.clone();this.listener=Objects.requireNonNull(listener);}
  public static Client connect(Invite invite,SocketConnector connector,Listener listener)throws Exception{Client c=new Client(Objects.requireNonNull(invite),listener);byte[] cap=invite.capability();try{c.open(connector,1,cap);return c;}catch(Exception e){c.close();throw e;}finally{wipe(cap);}}
  public UUID sessionId(){return session;}public UUID hostPeerId(){return hostPeer;}public synchronized UUID peerId(){return peer;}
  public synchronized boolean connected(){return !closed&&link!=null&&link.alive();}
  public synchronized CompletableFuture<Void> send(byte[] frame){return connected()?link.send(frame,true):failed("Nearby host disconnected");}
  public synchronized void reconnect(SocketConnector connector)throws Exception{if(closed||resume==null||peer==null)throw new IOException("Local resume unavailable");if(connected())throw new IOException("Already connected");byte[] cap=resume.clone();try{open(connector,2,cap);}finally{wipe(cap);}}
  private synchronized void open(SocketConnector connector,int mode,byte[] cap)throws Exception{
   Socket raw=Objects.requireNonNull(connector).create();SSLSocket socket=null;byte[] nextResume=null;Link fresh=null;
   try{
    if(raw.isConnected())throw new IOException("Expected local unconnected socket");raw.connect(new InetSocketAddress(endpoint.address(),port),HELLO_TIMEOUT);if(!endpoint.address().equals(raw.getInetAddress())||!endpoint.contains(raw.getLocalAddress()))throw new IOException("Local route mismatch");
    socket=(SSLSocket)pinned(pin).getSocketFactory().createSocket(raw,endpoint.address().getHostAddress(),port,true);tls(socket,true);socket.startHandshake();
    DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));DataOutputStream out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));header(out);uuid(out,session);out.writeByte(mode);if(mode==2)uuid(out,peer);out.write(cap);out.flush();checkHeader(in);if(!session.equals(uuid(in))||!hostPeer.equals(uuid(in)))throw new IOException("Local host session mismatch");UUID assigned=uuid(in);if(assigned.equals(hostPeer)||(mode==2&&!assigned.equals(peer)))throw new IOException("Local peer identity mismatch");long epoch=in.readLong();if(epoch<=lastEpoch)throw new IOException("Local epoch mismatch");nextResume=new byte[TOKEN];in.readFully(nextResume);
    peer=assigned;lastEpoch=epoch;wipe(resume);resume=nextResume;nextResume=null;
    fresh=new Link(socket,in,out,epoch,data->{synchronized(Client.this){if(link==null||link.epoch!=epoch||closed)throw new IOException("Stale local host");listener.onFrame(hostPeer,data);}},this::detach);link=fresh;notifyPeer(true);fresh.start();socket=null;fresh=null;
   }catch(Exception e){if(fresh!=null)fresh.close();if(socket!=null)closeSocket(socket);else closeSocket(raw);throw e;}finally{wipe(nextResume);}
  }
  private void notifyPeer(boolean up){try{listener.onPeer(hostPeer,up);}catch(RuntimeException ignored){}}
  private void detach(Link gone){boolean notify;synchronized(this){notify=link==gone; if(notify)link=null;}if(notify)notifyPeer(false);}
  public void disconnect(){Link old;synchronized(this){old=link;link=null;}if(old!=null){old.close();notifyPeer(false);}}
  @Override public void close(){Link old;synchronized(this){if(closed)return;closed=true;wipe(resume);resume=null;old=link;link=null;}if(old!=null){old.close();notifyPeer(false);}}
 }
}
