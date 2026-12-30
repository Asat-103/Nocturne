package com.nocturne.towns.transport;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.wifi.p2p.WifiP2pConfig;
import android.net.wifi.p2p.WifiP2pGroup;
import android.net.wifi.p2p.WifiP2pInfo;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.net.InetAddress;
import java.security.SecureRandom;
import java.util.List;
import java.util.Objects;

/**
 * Temporary Wi-Fi Direct group owner for legacy Wi-Fi/browser guests (Android public APIs).
 * Exact requested one-use SSID/credential, actual group interface/owner address, no guessed IP,
 * no global network binding and no removal of a pre-existing or mismatched group.
 */
final class NearbyDirectHost implements AutoCloseable {
    static final int START_MS=18000, POLL_MS=350;
    interface Callback {
        void ready(NearbyRadioPolicy.Candidate c,String ssid,String pass);
        void failed(String code,String message);
        void lost(String message);
    }
    interface Probe { List<NearbyRadioPolicy.Candidate> snapshot(); }
    private final WifiP2pManager manager;
    private final Context context;
    private final Handler handler;
    private final Probe probe;
    private final Callback cb;
    private final String ssid,pass;
    private WifiP2pManager.Channel channel;
    private boolean closing,submitted,ready,failed,groupPollPending,infoPollPending;
    private long deadline,cleanupDeadline;
    private String iface="";
    private InetAddress address;
    private int prefix;

    static boolean supported(Context ctx) {
        return Build.VERSION.SDK_INT>=29 &&
            ctx.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT) &&
            ctx.getApplicationContext().getSystemService(Context.WIFI_P2P_SERVICE) instanceof WifiP2pManager;
    }
    NearbyDirectHost(Context ctx,Handler h,Probe p,Callback callback) {
        context=ctx.getApplicationContext();
        manager=(WifiP2pManager)context.getSystemService(Context.WIFI_P2P_SERVICE);
        handler=h;probe=p;cb=callback;
        SecureRandom random=new SecureRandom();byte[] bytes=new byte[18];random.nextBytes(bytes);
        // Android requires DIRECT-xy prefix. Only unambiguous ASCII Wi-Fi QR characters.
        StringBuilder hex=new StringBuilder();for(byte b:bytes)hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        ssid="DIRECT-NT-Nocturne-"+hex.substring(0,8);pass=hex.substring(8,32);
        java.util.Arrays.fill(bytes,(byte)0);
    }
    void start() {
        if(manager==null){fail("DIRECT_UNSUPPORTED","This phone does not support the alternative temporary network.");return;}
        deadline=SystemClock.elapsedRealtime()+START_MS;
        try {
            channel=manager.initialize(context,Looper.getMainLooper(),()->{
                if(closing)return;
                if(ready){cb.lost("The alternative temporary network ended.");close();}
                else fail("DIRECT_CHANNEL_LOST","Android ended the alternative temporary network.");
            });
            if(channel==null){fail("DIRECT_UNAVAILABLE","Android could not open the alternative temporary network.");return;}
            manager.requestGroupInfo(channel,group->{
                if(closing)return;
                if(group!=null){fail("DIRECT_BUSY","Another Wi-Fi Direct connection is already active. Disconnect it before trying again.");return;}
                create();
            });
            handler.postDelayed(()->{if(!closing&&!ready)fail("DIRECT_TIMEOUT","Android did not finish creating the alternative temporary network.");},START_MS);
        }catch(SecurityException e){fail("DIRECT_PERMISSION","Nearby Wi-Fi permission is needed for the alternative temporary network.");}
        catch(RuntimeException e){fail("DIRECT_UNAVAILABLE","Android could not open the alternative temporary network.");}
    }
    private void create(){
        if(closing)return;
        try{
            WifiP2pConfig config=new WifiP2pConfig.Builder().setNetworkName(ssid).setPassphrase(pass).enablePersistentMode(false).build();
            submitted=true;
            manager.createGroup(channel,config,new WifiP2pManager.ActionListener(){
                public void onSuccess(){if(closing){cleanupGroup();return;}poll();}
                public void onFailure(int code){if(closing){cleanupGroup();return;}fail("DIRECT_FAILED_"+code,code==WifiP2pManager.BUSY?"Android Wi-Fi Direct is busy. Disconnect other nearby connections and retry.":code==WifiP2pManager.P2P_UNSUPPORTED?"This phone cannot create an alternative temporary network.":"Android could not create the alternative temporary network.");}
            });
        }catch(SecurityException e){fail("DIRECT_PERMISSION","Nearby Wi-Fi permission is needed for the alternative temporary network.");}
        catch(RuntimeException e){fail("DIRECT_UNAVAILABLE","Android could not create the alternative temporary network.");}
    }
    private boolean ours(WifiP2pGroup group){
        return group!=null&&group.isGroupOwner()&&ssid.equals(group.getNetworkName())&&pass.equals(group.getPassphrase())&&group.getInterface()!=null&&!group.getInterface().isEmpty();
    }
    private void poll(){
        if(closing||ready||groupPollPending||infoPollPending)return;
        if(SystemClock.elapsedRealtime()>=deadline){fail("DIRECT_ADDRESS_TIMEOUT","The alternative network started but Android did not expose its local address.");return;}
        try{
            groupPollPending=true;manager.requestGroupInfo(channel,group->{
                groupPollPending=false;if(closing||ready)return;
                if(group==null){again();return;}
                if(!ours(group)){fail("DIRECT_GROUP_MISMATCH","Android returned a different Wi-Fi Direct group. No game was opened.");return;}
                final String actualIface=group.getInterface();
                try{
                    infoPollPending=true;manager.requestConnectionInfo(channel,info->{
                        infoPollPending=false;if(closing||ready)return;
                        if(info==null||!info.groupFormed||!info.isGroupOwner||info.groupOwnerAddress==null){again();return;}
                        NearbyRadioPolicy.Candidate exact=null;
                        try{
                            for(NearbyRadioPolicy.Candidate c:probe.snapshot())if(c.iface.equals(actualIface)&&c.address.equals(info.groupOwnerAddress)&&NearbyRadioPolicy.usable(c.address,c.prefix)){
                                if(exact!=null){fail("DIRECT_ADDRESS_AMBIGUOUS","Android reported overlapping addresses for the temporary network.");return;}exact=c;
                            }
                        }catch(RuntimeException e){fail("DIRECT_ADDRESS_UNAVAILABLE","Android did not expose the alternative network interface.");return;}
                        if(exact==null){again();return;}
                        iface=actualIface;address=exact.address;prefix=exact.prefix;ready=true;cb.ready(exact,ssid,pass);monitor();
                    });
                }catch(RuntimeException e){infoPollPending=false;fail("DIRECT_ADDRESS_UNAVAILABLE","Android did not provide a local Wi-Fi Direct address.");}
            });
        }catch(RuntimeException e){groupPollPending=false;fail("DIRECT_UNAVAILABLE","Android did not provide Wi-Fi Direct group information.");}
    }
    private void again(){handler.postDelayed(this::poll,POLL_MS);}
    private void monitor(){
        handler.postDelayed(()->{
            if(closing||!ready)return;
            boolean exists=false;
            try{for(NearbyRadioPolicy.Candidate c:probe.snapshot())if(c.iface.equals(iface)&&c.address.equals(address)&&c.prefix==prefix){exists=true;break;}}catch(RuntimeException ignored){}
            if(!exists){cb.lost("The alternative temporary network is no longer available.");close();return;}
            monitor();
        },1000);
    }
    private void fail(String code,String message){if(failed||closing)return;failed=true;cb.failed(code,message);close();}
    @Override public void close(){
        if(closing)return;closing=true;ready=false;
        if(channel==null)return;
        if(!submitted){closeChannel();return;}
        // Group creation may succeed asynchronously even after user cancels.
        // Poll briefly and remove ONLY the exact random group we submitted.
        cleanupDeadline=SystemClock.elapsedRealtime()+START_MS;
        cleanupGroup();
    }
    private boolean cleanupInFlight;
    private void cleanupGroup(){
        if(channel==null||cleanupInFlight)return;
        if(SystemClock.elapsedRealtime()>=cleanupDeadline){closeChannel();return;}
        try{
            cleanupInFlight=true;
            manager.requestGroupInfo(channel,g->{
                cleanupInFlight=false;if(channel==null)return;
                if(ours(g)){
                    try{manager.removeGroup(channel,new WifiP2pManager.ActionListener(){public void onSuccess(){closeChannel();}public void onFailure(int code){handler.postDelayed(NearbyDirectHost.this::cleanupGroup,500);}});}
                    catch(RuntimeException e){closeChannel();}
                }else if(g!=null){closeChannel();}
                else handler.postDelayed(this::cleanupGroup,500);
            });
            // Ensure bounded release even if Android never invokes the callback.
            handler.postDelayed(()->{if(channel!=null&&SystemClock.elapsedRealtime()>=cleanupDeadline)closeChannel();},START_MS);
        }catch(RuntimeException e){cleanupInFlight=false;closeChannel();}
    }
    private void closeChannel(){WifiP2pManager.Channel c=channel;channel=null;if(c!=null)try{c.close();}catch(RuntimeException ignored){}}
}
