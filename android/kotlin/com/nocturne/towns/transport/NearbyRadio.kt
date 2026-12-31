package com.nocturne.towns.transport

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.*
import android.net.wifi.*
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.Closeable
import java.io.IOException
import java.net.*
import java.nio.charset.StandardCharsets
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.SocketFactory

/** Native local radio lifecycle. Main Looper callbacks, generation-fenced consent,
 * exact selected-network sockets, no process-wide network binding. */
class NearbyRadio internal constructor(ctx:Context,private val interfaceProbe:InterfaceProbe):AutoCloseable {
    enum class Mode { LAN,HOTSPOT }
    interface Callback {
        fun onReady(link:Link)
        fun onFailure(code:String,message:String)
        fun onStatus(message:String){}
        fun onLost(message:String){}
    }
    internal fun interface InterfaceProbe { fun snapshot():List<NearbyRadioPolicy.Candidate> }

    class Hint(@JvmField val mode:Mode,address:String?,ssid:String?,passphrase:String?,wpa3:Boolean){
        @JvmField val address:String=NearbyRadioPolicy.numericPrivate(address).hostAddress!!
        @JvmField val ssid:String
        @JvmField val passphrase:String
        @JvmField val wpa3:Boolean
        init {
            if(mode==Mode.LAN){
                require(ssid.isNullOrEmpty()&&passphrase.isNullOrEmpty()&&!wpa3){"LAN hint cannot include Wi-Fi credentials"}
                this.ssid="";this.passphrase="";this.wpa3=false
            }else{
                require(!ssid.isNullOrEmpty()&&ssid.toByteArray(StandardCharsets.UTF_8).size<=32&&!ssid.contains(0.toChar())){"Invalid nearby network"}
                require(passphrase!=null&&passphrase.length in 8..63&&passphrase.matches(Regex("[ -~]{8,63}"))){"Invalid nearby network credential"}
                this.ssid=ssid;this.passphrase=passphrase;this.wpa3=wpa3
            }
        }
        override fun toString()="Nearby game invitation"
        companion object{
            @JvmStatic fun lan(host:InetAddress)=Hint(Mode.LAN,host.hostAddress,"","",false)
        }
    }

    class Link internal constructor(c:NearbyRadioPolicy.Candidate,@JvmField val peerAddress:InetAddress?,@JvmField val hint:Hint){
        @JvmField val localAddress:InetAddress=requireNotNull(c.address)
        @JvmField val prefixLength=c.prefix
        @JvmField val network:Network?=c.network as Network?
        private val valid=AtomicBoolean(true)
        private val sockets=Collections.newSetFromMap(IdentityHashMap<Closeable,Boolean>())
        @JvmField val socketFactory:SocketFactory=object:SocketFactory(){
            @Throws(IOException::class) override fun createSocket():Socket=openSocket()
            @Throws(IOException::class) override fun createSocket(host:String,port:Int)=connect(NearbyRadioPolicy.numericPrivate(host),port,null,0)
            @Throws(IOException::class) override fun createSocket(host:InetAddress,port:Int)=connect(host,port,null,0)
            @Throws(IOException::class) override fun createSocket(host:String,port:Int,local:InetAddress?,localPort:Int)=connect(NearbyRadioPolicy.numericPrivate(host),port,local,localPort)
            @Throws(IOException::class) override fun createSocket(host:InetAddress,port:Int,local:InetAddress?,localPort:Int)=connect(host,port,local,localPort)
            private fun connect(address:InetAddress,port:Int,local:InetAddress?,localPort:Int):Socket{
                if(peerAddress==null||peerAddress!=address||!NearbyRadioPolicy.sameSubnet(localAddress,prefixLength,address)||localPort!=0||(local!=null&&localAddress!=local))throw IOException("Only authenticated invitation endpoint may be connected")
                val s=openSocket()
                try{s.connect(InetSocketAddress(address,port),10000);return s}
                catch(e:IOException){try{s.close()}catch(ignored:IOException){};throw e}
                catch(e:RuntimeException){try{s.close()}catch(ignored:IOException){};throw e}
            }
        }
        @Throws(IOException::class) fun openSocket():Socket{
            if(!valid.get())throw IOException("Nearby link closed")
            val socket=network?.socketFactory?.createSocket()?:Socket()
            try{socket.bind(InetSocketAddress(localAddress,0));remember(socket);return socket}
            catch(e:IOException){try{socket.close()}catch(ignored:IOException){};throw e}
            catch(e:RuntimeException){try{socket.close()}catch(ignored:IOException){};throw e}
        }
        @Throws(IOException::class) fun openServerSocket(port:Int):ServerSocket{
            if(!valid.get()||peerAddress!=null)throw IOException("Only the nearby host can listen")
            val socket=ServerSocket()
            try{socket.bind(InetSocketAddress(localAddress,port));remember(socket);return socket}
            catch(e:IOException){try{socket.close()}catch(ignored:IOException){};throw e}
            catch(e:RuntimeException){try{socket.close()}catch(ignored:IOException){};throw e}
        }
        @Synchronized private fun remember(s:Closeable){
            if(!valid.get()){s.close();throw IOException("Nearby link closed")};sockets.add(s)
        }
        @Synchronized @JvmSynthetic internal fun invalidate(){
            valid.set(false)
            for(s in sockets)try{s.close()}catch(ignored:IOException){}
            sockets.clear()
        }
    }
    private val app=ctx.applicationContext
    private val wifi=app.getSystemService(Context.WIFI_SERVICE) as WifiManager?
    private val connectivity=app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager?
    private val handler=Handler(Looper.getMainLooper())
    private var generation=0L
    private var callbacks:Callback?=null
    private var reservation:WifiManager.LocalOnlyHotspotReservation?=null
    private var directHost:NearbyDirectHost?=null
    private var temporaryPrimaryCode=""
    private var temporaryPrimaryMessage=""
    private var request:ConnectivityManager.NetworkCallback?=null
    private var link:Link?=null
    private var autoFallback=false
    private var hotspotHost=false
    private var pendingHotspot=false
    private var selectedIface=""
    private var missedMonitors=0
    constructor(ctx:Context):this(ctx,InterfaceProbe(::rawInterfaces))

    fun hasSharedLan()=findLan(null)!=null
    fun hostAuto(cb:Callback)=dispatch{
        val token=begin(cb,true)
        if(!startLan(token,null))startHotspot(token)
    }
    fun host(mode:Mode,cb:Callback)=dispatch{startHost(mode,cb,false)}
    fun join(hint:Hint,cb:Callback)=dispatch{startJoin(hint,cb)}
    override fun close()=dispatch{generation++;cleanup();callbacks=null}
    private fun dispatch(r:Runnable){if(Looper.myLooper()==handler.looper)r.run()else handler.post(r)}
    private fun begin(cb:Callback,fallback:Boolean):Long{generation++;cleanup();callbacks=cb;autoFallback=fallback;missedMonitors=0;return generation}
    private fun current(token:Long)=generation==token&&callbacks!=null
    private fun status(token:Long,msg:String){if(current(token))callbacks?.onStatus(msg)}
    private fun ready(token:Long,c:NearbyRadioPolicy.Candidate,peer:InetAddress?,hint:Hint){
        if(!current(token)||link!=null)return
        selectedIface=c.iface;val fresh=Link(c,peer,hint);link=fresh;autoFallback=false;callbacks?.onReady(fresh)
        if(current(token)&&directHost==null)monitor(token)
    }
    private fun failure(token:Long,initialCode:String,initialMessage:String){
        if(!current(token))return
        val cb=callbacks!!;var code=initialCode;var message=initialMessage
        if(link==null&&hotspotHost&&directHost==null&&code.startsWith("HOTSPOT_")&&code!="HOTSPOT_FAILED_4"&&NearbyDirectHost.supported(app)){
            val fallback=autoFallback;generation++;cleanup();callbacks=cb;autoFallback=fallback;val next=generation
            temporaryPrimaryCode=code;temporaryPrimaryMessage=message
            status(next,"Trying an alternative temporary network…")
            directHost=NearbyDirectHost(app,handler,interfaceProbe::snapshot,object:NearbyDirectHost.Callback{
                override fun ready(c:NearbyRadioPolicy.Candidate,ssid:String,pass:String){
                    if(!current(next))return
                    try{this@NearbyRadio.ready(next,c,null,Hint(Mode.HOTSPOT,requireNotNull(c.address).hostAddress,ssid,pass,false))}
                    catch(e:RuntimeException){failure(next,"DIRECT_CONFIGURATION","The alternative network did not provide a usable Wi-Fi credential.")}
                }
                override fun failed(c:String,m:String){if(current(next))failure(next,c,m)}
                override fun lost(m:String){if(current(next))this@NearbyRadio.lost(next,m)}
            })
            directHost!!.start();return
        }
        if(temporaryPrimaryCode.isNotEmpty()&&code.startsWith("DIRECT_")){
            code="$temporaryPrimaryCode / $code";message="$temporaryPrimaryMessage $message"
        }
        if(autoFallback&&link==null){
            generation++;cleanup();callbacks=cb;autoFallback=false;val next=generation
            status(next,"Temporary network unavailable. Looking for shared Wi-Fi…")
            if(startLan(next,null))return
            retryLanFallback(next,cb,code,message,2);return
        }
        val wasReady=link!=null;generation++;cleanup();callbacks=null
        if(wasReady)cb.onLost(message)else cb.onFailure(code,message)
    }
    private fun retryLanFallback(token:Long,cb:Callback,code:String,message:String,remaining:Int){
        handler.postDelayed({
            if(!current(token)||link!=null)return@postDelayed
            if(startLan(token,null))return@postDelayed
            if(remaining>1){retryLanFallback(token,cb,code,message,remaining-1);return@postDelayed}
            generation++;cleanup();callbacks=null;cb.onFailure(code,"$message No shared local Wi-Fi is available.")
        },1000)
    }
    private fun lost(token:Long,message:String)=failure(token,"LINK_LOST",message)
    private fun locationReady():Boolean{
        if(Build.VERSION.SDK_INT>=33)return true
        val lm=app.getSystemService(Context.LOCATION_SERVICE) as LocationManager? ?:return true
        return try{if(Build.VERSION.SDK_INT>=28)lm.isLocationEnabled else lm.isProviderEnabled(LocationManager.GPS_PROVIDER)||lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)}catch(e:RuntimeException){false}
    }
    private fun startHost(mode:Mode,cb:Callback,fallback:Boolean){
        val token=begin(cb,fallback)
        if(mode==Mode.LAN){if(!startLan(token,null))failure(token,"NO_LOCAL_NETWORK","No shared Wi-Fi connection is available. Try a temporary network.");return}
        startHotspot(token)
    }
    private fun startHotspot(token:Long){
        if(!current(token))return
        if(!supports(app,Mode.HOTSPOT)){failure(token,"UNSUPPORTED","This device cannot create a nearby game network.");return}
        if(!hasPermissions(app,Mode.HOTSPOT)){failure(token,"PERMISSION_REQUIRED","Nearby Wi-Fi permission is needed.");return}
        if(!locationReady()){failure(token,"LOCATION_DISABLED","This Android version requires Location enabled for nearby Wi-Fi.");return}
        val baseline=HashSet<String>()
        try{for(c in interfaceProbe.snapshot())baseline.add(c.fingerprint())}
        catch(e:RuntimeException){failure(token,"HOTSPOT_ADDRESS_UNAVAILABLE","Android did not expose its nearby network interfaces.");return}
        hotspotHost=true;pendingHotspot=true;status(token,"Creating a temporary network…")
        try{
            wifi!!.startLocalOnlyHotspot(object:WifiManager.LocalOnlyHotspotCallback(){
                override fun onStarted(r:WifiManager.LocalOnlyHotspotReservation?){
                    if(!current(token)){if(r!=null)try{r.close()}catch(e:RuntimeException){};return}
                    if(!pendingHotspot){if(r!=null&&r!==reservation)try{r.close()}catch(e:RuntimeException){};return}
                    pendingHotspot=false
                    if(r==null){failure(token,"HOTSPOT_UNAVAILABLE","A nearby game network could not start.");return}
                    reservation=r
                    try{
                        val cfg=readHotspotConfig(r);status(token,"Temporary network created. Preparing the table…")
                        awaitHostIp(token,baseline,cfg,SystemClock.elapsedRealtime()+HOST_IP_MS)
                    }catch(e:RuntimeException){failure(token,"HOTSPOT_CONFIGURATION","This device did not provide a supported private nearby network.")}
                }
                override fun onStopped(){if(current(token)){if(link==null)failure(token,"HOTSPOT_STOPPED","Android stopped the temporary network during setup.")else lost(token,"The temporary network stopped.")}}
                override fun onFailed(reason:Int){
                    if(!current(token)||!pendingHotspot)return
                    pendingHotspot=false
                    val why=when(reason){
                        1->"Android could not find an available Wi-Fi channel."
                        2->"Android could not start its temporary hotspot."
                        3->"Android cannot start this hotspot while another Wi-Fi connection or hotspot is active."
                        4->"Android has disallowed hotspot creation on this phone."
                        else->"Android denied temporary hotspot creation."
                    }
                    failure(token,"HOTSPOT_FAILED_$reason",why)
                }
            },handler)
        }catch(e:SecurityException){failure(token,"PERMISSION_REQUIRED","Nearby Wi-Fi permission is needed.");return}
        catch(e:RuntimeException){failure(token,"HOTSPOT_UNAVAILABLE","The device could not start a nearby game network.");return}
        handler.postDelayed({if(current(token)&&pendingHotspot)failure(token,"HOTSPOT_TIMEOUT","Android did not report that the temporary hotspot started within 15 seconds.")},HOTSPOT_START_MS)
    }
    private class WifiHint(val ssid:String?,val pass:String?,val wpa3:Boolean)
    private fun awaitHostIp(token:Long,baseline:Set<String>,cfg:WifiHint,deadline:Long){
        if(!current(token)||reservation==null)return
        val managed=managedInterfaces()
        val c=try{if(managed!=null)NearbyRadioPolicy.chooseNewHotspot(interfaceProbe.snapshot(),baseline,managed)else null}
        catch(e:RuntimeException){failure(token,"HOTSPOT_ADDRESS_UNAVAILABLE","Android did not expose a usable nearby network interface.");return}
        if(c!=null){
            try{ready(token,c,null,Hint(Mode.HOTSPOT,requireNotNull(c.address).hostAddress,cfg.ssid,cfg.pass,cfg.wpa3))}
            catch(e:RuntimeException){failure(token,"HOTSPOT_CONFIGURATION","This device did not provide a supported private nearby network.")}
            return
        }
        if(SystemClock.elapsedRealtime()>=deadline){failure(token,"HOTSPOT_ADDRESS_UNAVAILABLE","The hotspot started, but Android did not expose a unique usable local address.");return}
        handler.postDelayed({awaitHostIp(token,baseline,cfg,deadline)},300)
    }
    private fun startJoin(hint:Hint,cb:Callback){
        val token=begin(cb,false);val peer=NearbyRadioPolicy.numericPrivate(hint.address)
        if(hint.mode==Mode.LAN){
            if(!startLan(token,peer))failure(token,"LOCAL_NETWORK_UNREACHABLE","This nearby game requires a shared local connection. Ask the Storyteller to retry creating the nearby game.")
            return
        }
        if(!supportsJoiningHotspot(app)){failure(token,"JOIN_UNSUPPORTED","This Android version cannot join a router-free nearby game automatically.");return}
        if(!hasPermissions(app,Mode.HOTSPOT)){failure(token,"PERMISSION_REQUIRED","Nearby Wi-Fi permission is needed.");return}
        if(!locationReady()){failure(token,"LOCATION_DISABLED","This Android version requires Location enabled for nearby Wi-Fi.");return}
        if(connectivity==null){failure(token,"NETWORK_UNAVAILABLE","This device cannot connect to the nearby game.");return}
        status(token,"Connecting to the nearby game. Confirm Android's connection request.")
        try{
            val builder=WifiNetworkSpecifier.Builder().setSsid(hint.ssid)
            if(hint.wpa3)builder.setWpa3Passphrase(hint.passphrase)else builder.setWpa2Passphrase(hint.passphrase)
            val wanted=NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(builder.build()).build()
            val callback=object:ConnectivityManager.NetworkCallback(){
                override fun onAvailable(n:Network){tryGuestReady(token,n,hint,peer)}
                override fun onLinkPropertiesChanged(n:Network,lp:LinkProperties){tryGuestReady(token,n,hint,peer)}
                override fun onCapabilitiesChanged(n:Network,nc:NetworkCapabilities){tryGuestReady(token,n,hint,peer)}
                override fun onUnavailable(){if(current(token))failure(token,"JOIN_UNAVAILABLE","Android did not approve or establish the nearby connection. Try joining again.")}
                override fun onLost(n:Network){if(current(token)&&link!=null&&n==link?.network)lost(token,"The nearby connection was lost.")}
            }
            request=callback
            connectivity.requestNetwork(wanted,callback,handler,GUEST_TIMEOUT_MS)
            handler.postDelayed({if(current(token)&&link==null)failure(token,"JOIN_TIMEOUT","The nearby connection did not become ready. Try joining again.")},GUEST_TIMEOUT_MS+1000L)
        }catch(e:SecurityException){failure(token,"PERMISSION_REQUIRED","Nearby Wi-Fi permission is needed.")}
        catch(e:RuntimeException){failure(token,"JOIN_UNAVAILABLE","The device could not request the nearby connection.")}
    }
    private fun tryGuestReady(token:Long,network:Network,hint:Hint,peer:InetAddress){
        if(!current(token)||link!=null)return
        val c=NearbyRadioPolicy.chooseLan(networkCandidates(network,true),peer)
        if(c!=null)ready(token,c,peer,hint)
    }
    private fun findLan(peer:InetAddress?):NearbyRadioPolicy.Candidate?{
        val connection=connectivity?:return null
        val all=ArrayList<NearbyRadioPolicy.Candidate>()
        try{val active=connection.activeNetwork;for(n in connection.allNetworks)all.addAll(networkCandidates(n,n==active))}
        catch(e:RuntimeException){return null}
        return NearbyRadioPolicy.chooseLan(all,peer)
    }
    private fun startLan(token:Long,peer:InetAddress?):Boolean{
        val c=findLan(peer)?:return false
        status(token,if(peer==null)"Using shared Wi-Fi. Preparing the table…" else "Connecting to the Storyteller over shared Wi-Fi…")
        ready(token,c,peer,Hint.lan(peer?:requireNotNull(c.address)));return true
    }
    private fun networkCandidates(n:Network?,active:Boolean):List<NearbyRadioPolicy.Candidate>{
        val a=ArrayList<NearbyRadioPolicy.Candidate>();if(connectivity==null||n==null)return a
        try{
            val cap=connectivity.getNetworkCapabilities(n);val props=connectivity.getLinkProperties(n)
            if(cap==null||props==null||cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)||cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)||(!cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)))return a
            for(address in props.linkAddresses)if(NearbyRadioPolicy.usable(address.address,address.prefixLength))a.add(NearbyRadioPolicy.Candidate(props.interfaceName,address.address,address.prefixLength,n,active,true))
        }catch(e:RuntimeException){}
        return a
    }
    private fun managedInterfaces():Set<String>?{
        val connection=connectivity?:return null;val a=HashSet<String>()
        try{for(n in connection.allNetworks){val name=connection.getLinkProperties(n)?.interfaceName;if(name!=null)a.add(name)}}
        catch(e:RuntimeException){return null}
        return a
    }
    private fun monitor(token:Long){
        handler.postDelayed({
            if(!current(token))return@postDelayed
            val live=link?:return@postDelayed
            val candidates=if(live.network!=null)networkCandidates(live.network,true)else if(hotspotHost&&reservation!=null)interfaceProbe.snapshot()else emptyList()
            val remains=candidates.any{live.localAddress==it.address&&live.prefixLength==it.prefix&&selectedIface==it.iface}
            missedMonitors=if(remains)0 else missedMonitors+1
            if(missedMonitors>=2)lost(token,"The nearby connection is no longer available.")else monitor(token)
        },MONITOR_MS)
    }
    private fun cleanup(){
        link?.invalidate();link=null
        val oldRequest=request
        if(oldRequest!=null&&connectivity!=null){try{connectivity.unregisterNetworkCallback(oldRequest)}catch(e:RuntimeException){};request=null}
        reservation?.let{try{it.close()}catch(e:RuntimeException){}};reservation=null
        directHost?.let{directHost=null;it.close()}
        hotspotHost=false;pendingHotspot=false;autoFallback=false;selectedIface="";missedMonitors=0;temporaryPrimaryCode="";temporaryPrimaryMessage=""
    }

    companion object{
        private const val HOTSPOT_START_MS=15000L
        private const val HOST_IP_MS=8000L
        private const val GUEST_TIMEOUT_MS=45000
        private const val MONITOR_MS=1000L
        @JvmStatic fun requiredPermissions(mode:Mode):Array<String>{
            return when{mode==Mode.LAN->emptyArray();Build.VERSION.SDK_INT>=33->arrayOf("android.permission.NEARBY_WIFI_DEVICES");Build.VERSION.SDK_INT>=31->arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,"android.permission.ACCESS_COARSE_LOCATION");else->arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)}
        }
        @JvmStatic fun hasPermissions(context:Context,mode:Mode)=requiredPermissions(mode).all{context.checkSelfPermission(it)==PackageManager.PERMISSION_GRANTED}
        @JvmStatic fun supports(context:Context,mode:Mode):Boolean{
            val pm=context.packageManager
            return if(mode==Mode.HOTSPOT)Build.VERSION.SDK_INT>=26&&pm.hasSystemFeature(PackageManager.FEATURE_WIFI)&&context.applicationContext.getSystemService(Context.WIFI_SERVICE)!=null else context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE)!=null
        }
        @JvmStatic fun supportsJoiningHotspot(c:Context)=Build.VERSION.SDK_INT>=29&&supports(c,Mode.HOTSPOT)
        @Suppress("DEPRECATION")
        private fun readHotspotConfig(r:WifiManager.LocalOnlyHotspotReservation):WifiHint{
            if(Build.VERSION.SDK_INT>=30){
                val c=r.softApConfiguration?:throw IllegalArgumentException()
                val type=c.securityType
                if(type!=SoftApConfiguration.SECURITY_TYPE_WPA2_PSK&&type!=SoftApConfiguration.SECURITY_TYPE_WPA3_SAE_TRANSITION&&type!=SoftApConfiguration.SECURITY_TYPE_WPA3_SAE)throw IllegalArgumentException()
                return WifiHint(c.ssid,c.passphrase,type==SoftApConfiguration.SECURITY_TYPE_WPA3_SAE)
            }
            val c=r.wifiConfiguration?:throw IllegalArgumentException()
            return WifiHint(unquote(c.SSID),unquote(c.preSharedKey),false)
        }
        private fun unquote(value:String?)=if(value!=null&&value.length>=2&&value.first()=='"'&&value.last()=='"')value.substring(1,value.length-1)else value
        private fun rawInterfaces():List<NearbyRadioPolicy.Candidate>{
            val list=ArrayList<NearbyRadioPolicy.Candidate>()
            try{
                val all=NetworkInterface.getNetworkInterfaces()?:return list
                while(all.hasMoreElements()){
                    val iface=all.nextElement()
                    try{
                        if(!iface.isUp||iface.isLoopback||iface.isPointToPoint)continue
                        for(a in iface.interfaceAddresses)if(NearbyRadioPolicy.usable(a.address,a.networkPrefixLength.toInt()))list.add(NearbyRadioPolicy.Candidate(iface.name,a.address,a.networkPrefixLength.toInt(),null,false,false))
                    }catch(e:SocketException){}catch(e:RuntimeException){}
                }
            }catch(e:SocketException){}catch(e:RuntimeException){}
            return list
        }
    }
}
