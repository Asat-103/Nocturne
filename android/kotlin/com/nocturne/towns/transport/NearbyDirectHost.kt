package com.nocturne.towns.transport

import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.p2p.*
import android.os.*
import java.net.InetAddress
import java.security.SecureRandom
import java.util.Locale

/** Temporary Wi-Fi Direct owner; only remove the exact randomly-created group, never an existing group. */
internal class NearbyDirectHost(ctx:Context,private val handler:Handler,private val probe:Probe,private val cb:Callback):AutoCloseable {
    interface Callback { fun ready(c:NearbyRadioPolicy.Candidate,ssid:String,pass:String);fun failed(code:String,message:String);fun lost(message:String) }
    fun interface Probe { fun snapshot():List<NearbyRadioPolicy.Candidate> }
    private val context=ctx.applicationContext
    private val manager=context.getSystemService(Context.WIFI_P2P_SERVICE) as WifiP2pManager?
    private val ssid:String;private val pass:String
    private var channel:WifiP2pManager.Channel?=null
    private var closing=false;private var submitted=false;private var ready=false;private var failed=false
    private var groupPollPending=false;private var infoPollPending=false;private var cleanupInFlight=false
    private var deadline=0L;private var cleanupDeadline=0L;private var iface="";private var address:InetAddress?=null;private var prefix=0
    init {
        val bytes=ByteArray(18);SecureRandom().nextBytes(bytes)
        val hex=bytes.joinToString(""){String.format(Locale.ROOT,"%02x",it.toInt() and 255)}
        ssid="DIRECT-NT-Nocturne-"+hex.substring(0,8);pass=hex.substring(8,32);bytes.fill(0)
    }
    fun start(){
        val service=manager?:run{fail("DIRECT_UNSUPPORTED","This phone does not support the alternative temporary network.");return}
        deadline=SystemClock.elapsedRealtime()+START_MS
        try{
            channel=service.initialize(context,Looper.getMainLooper()){
                if(!closing){if(ready){cb.lost("The alternative temporary network ended.");close()}else fail("DIRECT_CHANNEL_LOST","Android ended the alternative temporary network.")}
            }
            val c=channel?:run{fail("DIRECT_UNAVAILABLE","Android could not open the alternative temporary network.");return}
            service.requestGroupInfo(c){group->
                if(!closing){if(group!=null)fail("DIRECT_BUSY","Another Wi-Fi Direct connection is already active. Disconnect it before trying again.")else create()}
            }
            handler.postDelayed({if(!closing&&!ready)fail("DIRECT_TIMEOUT","Android did not finish creating the alternative temporary network.")},START_MS.toLong())
        }catch(_:SecurityException){fail("DIRECT_PERMISSION","Nearby Wi-Fi permission is needed for the alternative temporary network.")}
        catch(_:RuntimeException){fail("DIRECT_UNAVAILABLE","Android could not open the alternative temporary network.")}
    }
    private fun create(){
        if(closing)return
        try{
            val config=WifiP2pConfig.Builder().setNetworkName(ssid).setPassphrase(pass).enablePersistentMode(false).build();submitted=true
            manager!!.createGroup(channel?:return,config,object:WifiP2pManager.ActionListener{
                override fun onSuccess(){if(closing)cleanupGroup()else poll()}
                override fun onFailure(code:Int){if(closing){cleanupGroup();return};fail("DIRECT_FAILED_$code",when(code){WifiP2pManager.BUSY->"Android Wi-Fi Direct is busy. Disconnect other nearby connections and retry.";WifiP2pManager.P2P_UNSUPPORTED->"This phone cannot create an alternative temporary network.";else->"Android could not create the alternative temporary network."})}
            })
        }catch(_:SecurityException){fail("DIRECT_PERMISSION","Nearby Wi-Fi permission is needed for the alternative temporary network.")}
        catch(_:RuntimeException){fail("DIRECT_UNAVAILABLE","Android could not create the alternative temporary network.")}
    }
    private fun ours(group:WifiP2pGroup?)=group!=null&&group.isGroupOwner&&ssid==group.networkName&&pass==group.passphrase&&!group.`interface`.isNullOrEmpty()
    private fun poll(){
        if(closing||ready||groupPollPending||infoPollPending)return
        if(SystemClock.elapsedRealtime()>=deadline){fail("DIRECT_ADDRESS_TIMEOUT","The alternative network started but Android did not expose its local address.");return}
        try{
            groupPollPending=true;manager!!.requestGroupInfo(channel){group->
                groupPollPending=false;if(closing||ready)return@requestGroupInfo
                if(group==null){again();return@requestGroupInfo}
                if(!ours(group)){fail("DIRECT_GROUP_MISMATCH","Android returned a different Wi-Fi Direct group. No game was opened.");return@requestGroupInfo}
                val actualIface=group.`interface`
                try{
                    infoPollPending=true;manager.requestConnectionInfo(channel){info->
                        infoPollPending=false;if(closing||ready)return@requestConnectionInfo
                        if(info==null||!info.groupFormed||!info.isGroupOwner||info.groupOwnerAddress==null){again();return@requestConnectionInfo}
                        var exact:NearbyRadioPolicy.Candidate?=null
                        try{
                            for(c in probe.snapshot())if(c.iface==actualIface&&c.address==info.groupOwnerAddress&&NearbyRadioPolicy.usable(c.address,c.prefix)){
                                if(exact!=null){fail("DIRECT_ADDRESS_AMBIGUOUS","Android reported overlapping addresses for the temporary network.");return@requestConnectionInfo};exact=c
                            }
                        }catch(_:RuntimeException){fail("DIRECT_ADDRESS_UNAVAILABLE","Android did not expose the alternative network interface.");return@requestConnectionInfo}
                        val candidate=exact?:run{again();return@requestConnectionInfo}
                        iface=actualIface;address=candidate.address;prefix=candidate.prefix;ready=true;cb.ready(candidate,ssid,pass);monitor()
                    }
                }catch(_:RuntimeException){infoPollPending=false;fail("DIRECT_ADDRESS_UNAVAILABLE","Android did not provide a local Wi-Fi Direct address.")}
            }
        }catch(_:RuntimeException){groupPollPending=false;fail("DIRECT_UNAVAILABLE","Android did not provide Wi-Fi Direct group information.")}
    }
    private fun again(){handler.postDelayed(::poll,POLL_MS.toLong())}
    private fun monitor(){handler.postDelayed({
        if(!closing&&ready){
            val exists=try{probe.snapshot().any{it.iface==iface&&it.address==address&&it.prefix==prefix}}catch(_:RuntimeException){false}
            if(!exists){cb.lost("The alternative temporary network is no longer available.");close()}else monitor()
        }
    },1000)}
    private fun fail(code:String,message:String){if(failed||closing)return;failed=true;cb.failed(code,message);close()}
    override fun close(){
        if(closing)return;closing=true;ready=false
        if(channel==null)return
        if(!submitted){closeChannel();return}
        // Group creation can succeed asynchronously after cancellation. Only remove our exact one-use credentials.
        cleanupDeadline=SystemClock.elapsedRealtime()+START_MS;cleanupGroup()
    }
    private fun cleanupGroup(){
        if(channel==null||cleanupInFlight)return
        if(SystemClock.elapsedRealtime()>=cleanupDeadline){closeChannel();return}
        try{
            cleanupInFlight=true;manager!!.requestGroupInfo(channel){g->
                cleanupInFlight=false;if(channel==null)return@requestGroupInfo
                if(ours(g)){
                    try{manager.removeGroup(channel,object:WifiP2pManager.ActionListener{override fun onSuccess(){closeChannel()};override fun onFailure(code:Int){handler.postDelayed(::cleanupGroup,500)}})}catch(_:RuntimeException){closeChannel()}
                }else if(g!=null)closeChannel() else handler.postDelayed(::cleanupGroup,500)
            }
            handler.postDelayed({if(channel!=null&&SystemClock.elapsedRealtime()>=cleanupDeadline)closeChannel()},START_MS.toLong())
        }catch(_:RuntimeException){cleanupInFlight=false;closeChannel()}
    }
    private fun closeChannel(){val c=channel;channel=null;if(c!=null)try{c.close()}catch(_:RuntimeException){}}
    companion object {
        const val START_MS=18000;const val POLL_MS=350
        @JvmStatic fun supported(ctx:Context)=Build.VERSION.SDK_INT>=29&&ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)&&ctx.applicationContext.getSystemService(Context.WIFI_P2P_SERVICE) is WifiP2pManager
    }
}
