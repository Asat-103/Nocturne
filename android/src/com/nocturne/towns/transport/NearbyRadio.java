package com.nocturne.towns.transport;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSpecifier;
import android.net.wifi.SoftApConfiguration;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.SocketFactory;

/**
 * Native local-radio lifecycle, intentionally separate from encrypted game protocol.
 * All callbacks are on the main Looper. Calls from other threads are marshalled.
 * Retain across Activity pause / OS consent. Call close on explicit leave/session end/destroy.
 * NEVER bind the process to a network. LAN/guest sockets use selected Network and exact source IP;
 * LOHS host listens only on the actual newly-created private interface.
 */
public final class NearbyRadio implements AutoCloseable {
    public enum Mode { LAN, HOTSPOT }

    public interface Callback {
        void onReady(Link link);
        void onFailure(String code,String message);
        default void onStatus(String message) {}
        default void onLost(String message) {}
    }

    /** Put only into the short-lived in-app invitation QR alongside authenticated TLS invitation.
     * Do not log/persist/show passphrase to players or send to public relay/chat. */
    public static final class Hint {
        public final Mode mode;
        public final String address,ssid,passphrase;
        public final boolean wpa3;
        public Hint(Mode mode,String address,String ssid,String passphrase,boolean wpa3) {
            this.mode=Objects.requireNonNull(mode,"mode");
            this.address=NearbyRadioPolicy.numericPrivate(address).getHostAddress();
            if(mode==Mode.LAN){
                if(ssid!=null&&!ssid.isEmpty()||passphrase!=null&&!passphrase.isEmpty()||wpa3)throw new IllegalArgumentException("LAN hint cannot include Wi-Fi credentials");
                this.ssid="";this.passphrase="";this.wpa3=false;
            }else{
                if(ssid==null||ssid.isEmpty()||ssid.getBytes(StandardCharsets.UTF_8).length>32||ssid.indexOf('\0')>=0)throw new IllegalArgumentException("Invalid nearby network");
                if(passphrase==null||passphrase.length()<8||passphrase.length()>63||!passphrase.matches("[ -~]{8,63}"))throw new IllegalArgumentException("Invalid nearby network credential");
                this.ssid=ssid;this.passphrase=passphrase;this.wpa3=wpa3;
            }
        }
        public static Hint lan(InetAddress host){return new Hint(Mode.LAN,host.getHostAddress(),"","",false);}
        @Override public String toString(){return "Nearby game invitation";} // never reveal credentials
    }

    public static final class Link {
        public final InetAddress localAddress;
        public final InetAddress peerAddress; // null for host
        public final int prefixLength;
        public final Network network; // null only on LOHS host
        public final Hint hint;
        public final SocketFactory socketFactory;
        private final AtomicBoolean valid=new AtomicBoolean(true);
        private final Set<java.io.Closeable> sockets=Collections.newSetFromMap(new IdentityHashMap<>());
        private Link(NearbyRadioPolicy.Candidate c, InetAddress peer, Hint hint) {
            localAddress=c.address;prefixLength=c.prefix;network=(Network)c.network;peerAddress=peer;this.hint=hint;
            socketFactory=new SocketFactory() {
                @Override public Socket createSocket() throws IOException { return openSocket(); }
                @Override public Socket createSocket(String host,int port)throws IOException{return connect(NearbyRadioPolicy.numericPrivate(host),port,null,0);}
                @Override public Socket createSocket(InetAddress host,int port)throws IOException{return connect(host,port,null,0);}
                @Override public Socket createSocket(String host,int port,InetAddress local,int localPort)throws IOException{return connect(NearbyRadioPolicy.numericPrivate(host),port,local,localPort);}
                @Override public Socket createSocket(InetAddress host,int port,InetAddress local,int localPort)throws IOException{return connect(host,port,local,localPort);}
                private Socket connect(InetAddress address,int port,InetAddress local,int localPort)throws IOException {
                    if(peerAddress==null||!peerAddress.equals(address)||!NearbyRadioPolicy.sameSubnet(localAddress,prefixLength,address)||localPort!=0||local!=null&&!localAddress.equals(local))throw new IOException("Only authenticated invitation endpoint may be connected");
                    Socket s=openSocket();try{s.connect(new InetSocketAddress(address,port),10000);return s;}catch(IOException|RuntimeException e){try{s.close();}catch(IOException ignored){}throw e;}
                }
            };
        }
        /** Creates unconnected, link-bound socket. TLS protocol must still validate QR destination. */
        public Socket openSocket() throws IOException {
            if(!valid.get())throw new IOException("Nearby link closed");
            Socket socket=network==null?new Socket():network.getSocketFactory().createSocket();
            try {socket.bind(new InetSocketAddress(localAddress,0));remember(socket);return socket;}
            catch(IOException|RuntimeException e){try{socket.close();}catch(IOException ignored){}throw e;}
        }
        public ServerSocket openServerSocket(int port) throws IOException {
            if(!valid.get()||peerAddress!=null)throw new IOException("Only the nearby host can listen");
            ServerSocket socket=new ServerSocket();
            try{socket.bind(new InetSocketAddress(localAddress,port));remember(socket);return socket;}
            catch(IOException|RuntimeException e){try{socket.close();}catch(IOException ignored){}throw e;}
        }
        private synchronized void remember(java.io.Closeable s) throws IOException {
            if(!valid.get()){s.close();throw new IOException("Nearby link closed");}
            sockets.add(s);
        }
        private synchronized void invalidate(){
            valid.set(false);
            for(java.io.Closeable s:sockets)try{s.close();}catch(IOException ignored){}
            sockets.clear();
        }
    }

    private static final int HOTSPOT_START_MS=15000, HOST_IP_MS=8000, GUEST_TIMEOUT_MS=45000, MONITOR_MS=1000;
    private final Context app;
    private final WifiManager wifi;
    private final ConnectivityManager connectivity;
    private final Handler handler=new Handler(Looper.getMainLooper());
    interface InterfaceProbe { List<NearbyRadioPolicy.Candidate> snapshot(); }
    private final InterfaceProbe interfaceProbe;
    private long generation;
    private Callback callbacks;
    private WifiManager.LocalOnlyHotspotReservation reservation;
    private NearbyDirectHost directHost;
    private String temporaryPrimaryCode="",temporaryPrimaryMessage="";
    private ConnectivityManager.NetworkCallback request;
    private Link link;
    private boolean autoFallback;
    private boolean hotspotHost;
    private boolean pendingHotspot; // if close occurs during start, release stale reservation upon onStarted
    private String selectedIface="";
    private int missedMonitors;

    public NearbyRadio(Context ctx){this(ctx,NearbyRadio::rawInterfaces);}
    NearbyRadio(Context ctx, InterfaceProbe probe){
        interfaceProbe=Objects.requireNonNull(probe);
        app=Objects.requireNonNull(ctx).getApplicationContext();
        wifi=(WifiManager)app.getSystemService(Context.WIFI_SERVICE);
        connectivity=(ConnectivityManager)app.getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    public static String[] requiredPermissions(Mode mode){
        if(mode==Mode.LAN)return new String[0];
        if(Build.VERSION.SDK_INT>=33)return new String[]{"android.permission.NEARBY_WIFI_DEVICES"};
        if(Build.VERSION.SDK_INT>=31)return new String[]{Manifest.permission.ACCESS_FINE_LOCATION,"android.permission.ACCESS_COARSE_LOCATION"};
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }
    public static boolean hasPermissions(Context context, Mode mode){for(String p:requiredPermissions(mode))if(context.checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)return false;return true;}
    public static boolean supports(Context context,Mode mode){
        PackageManager pm=context.getPackageManager();
        if(mode==Mode.HOTSPOT)return Build.VERSION.SDK_INT>=26&&pm.hasSystemFeature(PackageManager.FEATURE_WIFI)&&context.getApplicationContext().getSystemService(Context.WIFI_SERVICE)!=null;
        return context.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE)!=null;
    }
    public static boolean supportsJoiningHotspot(Context c){return Build.VERSION.SDK_INT>=29&&supports(c,Mode.HOTSPOT);}

    /** Confirm actual Wi-Fi/Ethernet first; this avoids a competing hotspot on an already usable
     * shared network. If there is no usable LAN, create a temporary local-only network.
     * The explicit HOTSPOT mode remains available for guests not sharing the host LAN. */
    public boolean hasSharedLan(){return findLan(null)!=null;}
    public void hostAuto(Callback cb){run(()->{
        long token=begin(cb,true);
        if(startLan(token,null))return;
        startHotspot(token);
    });}
    public void host(Mode mode,Callback cb){run(()->startHost(mode,cb,false));}
    public void join(Hint hint,Callback cb){run(()->startJoin(hint,cb));}
    @Override public void close(){run(()->{generation++;cleanup();callbacks=null;});}

    private void run(Runnable r){if(Looper.myLooper()==handler.getLooper())r.run();else handler.post(r);}
    private long begin(Callback cb,boolean fallback){
        generation++;cleanup();callbacks=Objects.requireNonNull(cb);autoFallback=fallback;missedMonitors=0;return generation;
    }
    private boolean current(long token){return generation==token&&callbacks!=null;}
    private void status(long token,String msg){if(current(token))callbacks.onStatus(msg);}
    private void ready(long token,NearbyRadioPolicy.Candidate c,InetAddress peer,Hint hint){
        if(!current(token)||link!=null)return;
        selectedIface=c.iface;link=new Link(c,peer,hint);autoFallback=false;Callback cb=callbacks;cb.onReady(link);if(current(token)&&directHost==null)monitor(token);
    }

    private void failure(long token,String code,String message){
        if(!current(token))return;
        Callback cb=callbacks;
        if(link==null&&hotspotHost&&directHost==null&&code.startsWith("HOTSPOT_")&&!code.equals("HOTSPOT_FAILED_4")&&NearbyDirectHost.supported(app)){
            // LOHS on this device could not provide a usable network. A public Android Wi-Fi Direct
            // group owner can admit ordinary Wi-Fi clients without a player app or a router.
            // Release this app's reservation first; do not change the existing LAN or global route.
            boolean fallback=autoFallback;generation++;cleanup();callbacks=cb;autoFallback=fallback;long next=generation;
            temporaryPrimaryCode=code;temporaryPrimaryMessage=message;
            status(next,"Trying an alternative temporary network…");
            directHost=new NearbyDirectHost(app,handler,interfaceProbe::snapshot,new NearbyDirectHost.Callback(){
                public void ready(NearbyRadioPolicy.Candidate c,String ssid,String pass){
                    if(!current(next))return;
                    try{NearbyRadio.this.ready(next,c,null,new Hint(Mode.HOTSPOT,c.address.getHostAddress(),ssid,pass,false));}
                    catch(RuntimeException e){failure(next,"DIRECT_CONFIGURATION","The alternative network did not provide a usable Wi-Fi credential.");}
                }
                public void failed(String c,String m){if(current(next))failure(next,c,m);}
                public void lost(String m){if(current(next))NearbyRadio.this.lost(next,m);}
            });
            directHost.start();return;
        }
        if(!temporaryPrimaryCode.isEmpty()&&code.startsWith("DIRECT_")){
            code=temporaryPrimaryCode+" / "+code;
            message=temporaryPrimaryMessage+" "+message;
        }
        if(autoFallback&&link==null){
            generation++;cleanup();callbacks=cb;autoFallback=false;long next=generation;
            status(next,"Temporary network unavailable. Looking for shared Wi-Fi…");
            if(startLan(next,null))return;
            // Closing a local-only hotspot may allow Android's former LAN to reconnect.
            // Give the OS two short, bounded retries; no global network manipulation.
            retryLanFallback(next,cb,code,message,2);return;
        }
        boolean wasReady=link!=null;generation++;cleanup();callbacks=null;
        if(wasReady)cb.onLost(message);else cb.onFailure(code,message);
    }
    private void retryLanFallback(long token,Callback cb,String code,String message,int remaining) {
        handler.postDelayed(()->{
            if(!current(token)||link!=null)return;
            if(startLan(token,null))return;
            if(remaining>1){retryLanFallback(token,cb,code,message,remaining-1);return;}
            generation++;cleanup();callbacks=null;cb.onFailure(code,message+" No shared local Wi-Fi is available.");
        },1000);
    }
    private void lost(long token,String message){failure(token,"LINK_LOST",message);}

    private boolean locationReady(){
        if(Build.VERSION.SDK_INT>=33)return true;
        LocationManager lm=(LocationManager)app.getSystemService(Context.LOCATION_SERVICE);
        if(lm==null)return true;
        try{
            if(Build.VERSION.SDK_INT>=28)return lm.isLocationEnabled();
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)||lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        }catch(RuntimeException ignored){return false;}
    }

    private void startHost(Mode mode,Callback cb,boolean fallback){
        long token=begin(cb,fallback);
        if(mode==Mode.LAN){if(!startLan(token,null))failure(token,"NO_LOCAL_NETWORK","No shared Wi-Fi connection is available. Try a temporary network.");return;}
        startHotspot(token);
    }
    private void startHotspot(long token){
        if(!current(token))return;
        if(!supports(app,Mode.HOTSPOT)){failure(token,"UNSUPPORTED","This device cannot create a nearby game network.");return;}
        if(!hasPermissions(app,Mode.HOTSPOT)){failure(token,"PERMISSION_REQUIRED","Nearby Wi-Fi permission is needed.");return;}
        if(!locationReady()){failure(token,"LOCATION_DISABLED","This Android version requires Location enabled for nearby Wi-Fi.");return;}
        // Never toggle Wi-Fi or mobile data, select a global default network, or remove another app's hotspot.
        final Set<String> baseline=new HashSet<>();
        try{for(NearbyRadioPolicy.Candidate c:interfaceProbe.snapshot())baseline.add(c.fingerprint());}
        catch(RuntimeException e){failure(token,"HOTSPOT_ADDRESS_UNAVAILABLE","Android did not expose its nearby network interfaces.");return;}
        hotspotHost=true;pendingHotspot=true;status(token,"Creating a temporary network…");
        try{
            wifi.startLocalOnlyHotspot(new WifiManager.LocalOnlyHotspotCallback(){
                @Override public void onStarted(WifiManager.LocalOnlyHotspotReservation r){
                    // Close any late reservation after cancel/fallback/Activity destruction.
                    if(!current(token)){if(r!=null)try{r.close();}catch(RuntimeException ignored){}return;}
                    if(!pendingHotspot){if(r!=null&&r!=reservation)try{r.close();}catch(RuntimeException ignored){}return;}
                    pendingHotspot=false;if(r==null){failure(token,"HOTSPOT_UNAVAILABLE","A nearby game network could not start.");return;}
                    reservation=r;
                    try{
                        WifiHint cfg=readHotspotConfig(r);
                        status(token,"Temporary network created. Preparing the table…");
                        awaitHostIp(token,baseline,cfg,android.os.SystemClock.elapsedRealtime()+HOST_IP_MS);
                    }catch(RuntimeException e){failure(token,"HOTSPOT_CONFIGURATION","This device did not provide a supported private nearby network.");}
                }
                @Override public void onStopped(){if(current(token)){if(link==null)failure(token,"HOTSPOT_STOPPED","Android stopped the temporary network during setup.");else lost(token,"The temporary network stopped.");}}
                @Override public void onFailed(int reason){
                    if(!current(token)||!pendingHotspot)return;
                    pendingHotspot=false;
                    // Android-defined failure code, without credentials or addresses.
                    String why=switch(reason){
                        case 1 -> "Android could not find an available Wi-Fi channel.";
                        case 2 -> "Android could not start its temporary hotspot.";
                        case 3 -> "Android cannot start this hotspot while another Wi-Fi connection or hotspot is active.";
                        case 4 -> "Android has disallowed hotspot creation on this phone.";
                        default -> "Android denied temporary hotspot creation.";
                    };
                    failure(token,"HOTSPOT_FAILED_"+reason,why);
                }
            },handler);
        }catch(SecurityException e){failure(token,"PERMISSION_REQUIRED","Nearby Wi-Fi permission is needed.");return;}
        catch(RuntimeException e){failure(token,"HOTSPOT_UNAVAILABLE","The device could not start a nearby game network.");return;}
        handler.postDelayed(()->{if(current(token)&&pendingHotspot)failure(token,"HOTSPOT_TIMEOUT","Android did not report that the temporary hotspot started within 15 seconds.");},HOTSPOT_START_MS);
    }

    private static final class WifiHint {
        final String ssid,pass;final boolean wpa3;
        WifiHint(String s,String p,boolean v){ssid=s;pass=p;wpa3=v;}
    }
    @SuppressWarnings("deprecation")
    private static WifiHint readHotspotConfig(WifiManager.LocalOnlyHotspotReservation r) {
        if(Build.VERSION.SDK_INT>=30){
            SoftApConfiguration c=r.getSoftApConfiguration();
            if(c==null)throw new IllegalArgumentException();
            int type=c.getSecurityType();
            if(type!=SoftApConfiguration.SECURITY_TYPE_WPA2_PSK&&type!=SoftApConfiguration.SECURITY_TYPE_WPA3_SAE_TRANSITION&&type!=SoftApConfiguration.SECURITY_TYPE_WPA3_SAE)throw new IllegalArgumentException();
            return new WifiHint(c.getSsid(),c.getPassphrase(),type==SoftApConfiguration.SECURITY_TYPE_WPA3_SAE);
        }
        WifiConfiguration c=r.getWifiConfiguration();
        if(c==null)throw new IllegalArgumentException(); // Android-provided LOHS config; Hint rejects missing/open credentials.
        return new WifiHint(unquote(c.SSID),unquote(c.preSharedKey),false);
    }
    private static String unquote(String value){return value!=null&&value.length()>=2&&value.charAt(0)=='"'&&value.charAt(value.length()-1)=='"'?value.substring(1,value.length()-1):value;}
    private void awaitHostIp(long token,Set<String> baseline,WifiHint cfg,long deadline){
        if(!current(token)||reservation==null)return;
        Set<String> managed=managedInterfaces();
        NearbyRadioPolicy.Candidate c=null;
        try{if(managed!=null)c=NearbyRadioPolicy.chooseNewHotspot(interfaceProbe.snapshot(),baseline,managed);}
        catch(RuntimeException e){failure(token,"HOTSPOT_ADDRESS_UNAVAILABLE","Android did not expose a usable nearby network interface.");return;}
        if(c!=null){
            try{ready(token,c,null,new Hint(Mode.HOTSPOT,c.address.getHostAddress(),cfg.ssid,cfg.pass,cfg.wpa3));}
            catch(RuntimeException e){failure(token,"HOTSPOT_CONFIGURATION","This device did not provide a supported private nearby network.");}
            return;
        }
        if(android.os.SystemClock.elapsedRealtime()>=deadline){failure(token,"HOTSPOT_ADDRESS_UNAVAILABLE","The hotspot started, but Android did not expose a unique usable local address.");return;}
        handler.postDelayed(()->awaitHostIp(token,baseline,cfg,deadline),300);
    }

    private void startJoin(Hint hint,Callback cb){
        Objects.requireNonNull(hint,"hint");long token=begin(cb,false);
        InetAddress peer=NearbyRadioPolicy.numericPrivate(hint.address);
        if(hint.mode==Mode.LAN){
            if(!startLan(token,peer))failure(token,"LOCAL_NETWORK_UNREACHABLE","This nearby game requires a shared local connection. Ask the Storyteller to retry creating the nearby game.");
            return;
        }
        // If this handset is already on the exact LAN subnet, still use the explicit QR network
        // request; never infer a different network solely from an overlapping private IP range.
        if(!supportsJoiningHotspot(app)){failure(token,"JOIN_UNSUPPORTED","This Android version cannot join a router-free nearby game automatically.");return;}
        if(!hasPermissions(app,Mode.HOTSPOT)){failure(token,"PERMISSION_REQUIRED","Nearby Wi-Fi permission is needed.");return;}
        if(!locationReady()){failure(token,"LOCATION_DISABLED","This Android version requires Location enabled for nearby Wi-Fi.");return;}
        if(connectivity==null){failure(token,"NETWORK_UNAVAILABLE","This device cannot connect to the nearby game.");return;}
        status(token,"Connecting to the nearby game. Confirm Android's connection request.");
        try{
            WifiNetworkSpecifier.Builder builder=new WifiNetworkSpecifier.Builder().setSsid(hint.ssid);
            if(hint.wpa3)builder.setWpa3Passphrase(hint.passphrase);else builder.setWpa2Passphrase(hint.passphrase);
            NetworkRequest wanted=new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).setNetworkSpecifier(builder.build()).build();
            request=new ConnectivityManager.NetworkCallback(){
                @Override public void onAvailable(Network n){tryGuestReady(token,n,hint,peer);}
                @Override public void onLinkPropertiesChanged(Network n, LinkProperties lp){tryGuestReady(token,n,hint,peer);}
                @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities nc){tryGuestReady(token,n,hint,peer);}
                @Override public void onUnavailable(){if(current(token))failure(token,"JOIN_UNAVAILABLE","Android did not approve or establish the nearby connection. Try joining again.");}
                @Override public void onLost(Network n){if(current(token)&&link!=null&&n.equals(link.network))lost(token,"The nearby connection was lost.");}
            };
            connectivity.requestNetwork(wanted,request,handler,GUEST_TIMEOUT_MS);
            handler.postDelayed(()->{if(current(token)&&link==null)failure(token,"JOIN_TIMEOUT","The nearby connection did not become ready. Try joining again.");},GUEST_TIMEOUT_MS+1000);
        }catch(SecurityException e){failure(token,"PERMISSION_REQUIRED","Nearby Wi-Fi permission is needed.");}
        catch(RuntimeException e){failure(token,"JOIN_UNAVAILABLE","The device could not request the nearby connection.");}
    }
    private void tryGuestReady(long token,Network network,Hint hint,InetAddress peer){
        if(!current(token)||link!=null)return;
        // ONLY the Network returned by the QR-specific request may be used.
        List<NearbyRadioPolicy.Candidate> candidates=networkCandidates(network,true);
        NearbyRadioPolicy.Candidate c=NearbyRadioPolicy.chooseLan(candidates,peer);
        if(c!=null)ready(token,c,peer,hint);
    }

    private NearbyRadioPolicy.Candidate findLan(InetAddress peer){
        if(connectivity==null)return null;
        final List<NearbyRadioPolicy.Candidate> all=new ArrayList<>();
        try{Network active=connectivity.getActiveNetwork();for(Network n:connectivity.getAllNetworks())all.addAll(networkCandidates(n,n.equals(active)));}
        catch(RuntimeException ignored){return null;}
        return NearbyRadioPolicy.chooseLan(all,peer);
    }
    private boolean startLan(long token,InetAddress peer){
        NearbyRadioPolicy.Candidate c=findLan(peer);
        if(c==null)return false;
        status(token,peer==null?"Using shared Wi-Fi. Preparing the table…":"Connecting to the Storyteller over shared Wi-Fi…");
        ready(token,c,peer,Hint.lan(peer==null?c.address:peer));return true;
    }
    private List<NearbyRadioPolicy.Candidate> networkCandidates(Network n,boolean active){
        final List<NearbyRadioPolicy.Candidate> a=new ArrayList<>();if(connectivity==null||n==null)return a;
        try{
            NetworkCapabilities cap=connectivity.getNetworkCapabilities(n);
            LinkProperties props=connectivity.getLinkProperties(n);
            if(cap==null||props==null||cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN)||cap.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)||!cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))return a;
            for(LinkAddress address:props.getLinkAddresses())if(NearbyRadioPolicy.usable(address.getAddress(),address.getPrefixLength()))a.add(new NearbyRadioPolicy.Candidate(props.getInterfaceName(),address.getAddress(),address.getPrefixLength(),n,active,true));
        }catch(RuntimeException ignored){}
        return a;
    }
    private Set<String> managedInterfaces(){
        final Set<String> a=new HashSet<>();if(connectivity==null)return null;
        try{for(Network n:connectivity.getAllNetworks()){LinkProperties lp=connectivity.getLinkProperties(n);if(lp!=null&&lp.getInterfaceName()!=null)a.add(lp.getInterfaceName());}}
        catch(RuntimeException ignored){return null;}
        return a;
    }
    private static List<NearbyRadioPolicy.Candidate> rawInterfaces(){
        final List<NearbyRadioPolicy.Candidate> list=new ArrayList<>();
        try{
            Enumeration<NetworkInterface> all=NetworkInterface.getNetworkInterfaces();
            if(all==null)return list;
            while(all.hasMoreElements()){
                NetworkInterface iface=all.nextElement();
                try{
                    if(!iface.isUp()||iface.isLoopback()||iface.isPointToPoint())continue;
                    for(InterfaceAddress a:iface.getInterfaceAddresses())if(NearbyRadioPolicy.usable(a.getAddress(),a.getNetworkPrefixLength()))list.add(new NearbyRadioPolicy.Candidate(iface.getName(),a.getAddress(),a.getNetworkPrefixLength(),null,false,false));
                }catch(SocketException|RuntimeException ignored){}
            }
        }catch(SocketException|RuntimeException ignored){}
        return list;
    }

    private void monitor(long token){
        handler.postDelayed(()->{
            if(!current(token)||link==null)return;
            boolean remains=false;
            if(link.network!=null){
                for(NearbyRadioPolicy.Candidate c:networkCandidates(link.network,true))if(link.localAddress.equals(c.address)&&link.prefixLength==c.prefix&&selectedIface.equals(c.iface)){remains=true;break;}
            }else if(hotspotHost&&reservation!=null){
                for(NearbyRadioPolicy.Candidate c:interfaceProbe.snapshot())if(link.localAddress.equals(c.address)&&link.prefixLength==c.prefix&&selectedIface.equals(c.iface)){remains=true;break;}
            }
            missedMonitors=remains?0:missedMonitors+1;
            if(missedMonitors>=2)lost(token,"The nearby connection is no longer available.");else monitor(token);
        },MONITOR_MS);
    }
    private void cleanup(){
        // generation invalidates all pending handler tasks, network/hotspot callbacks.
        if(link!=null){link.invalidate();link=null;}
        if(request!=null&&connectivity!=null){try{connectivity.unregisterNetworkCallback(request);}catch(RuntimeException ignored){}request=null;}
        if(reservation!=null){try{reservation.close();}catch(RuntimeException ignored){}reservation=null;}
        if(directHost!=null){NearbyDirectHost old=directHost;directHost=null;old.close();}
        hotspotHost=false;pendingHotspot=false;autoFallback=false;selectedIface="";missedMonitors=0;temporaryPrimaryCode="";temporaryPrimaryMessage="";
    }
}
