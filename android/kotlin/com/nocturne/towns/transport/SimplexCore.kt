package com.nocturne.towns.transport

import android.content.Context
import chat.simplex.common.platform.CoreKt
import org.json.*
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.util.Locale
import java.util.concurrent.*
import java.util.function.Consumer

/** Pinned SimpleX JNI bridge. Commands stay on the owning IO executor; receive has its own worker. */
internal class SimplexCore {
    private var leased=false
    @Volatile private var stage="native";@Volatile private var detailCode=""
    private var stages=Consumer<String>{}
    private var ctrl=0L;private var user=0L
    private var inviteSmp:String?=null;private var selectedSmp:String?=null;private var selectedXftp:String?=null
    @Volatile private var listening=false
    private var receiver:Thread?=null;private var bootstrapGuard:ServerSocket?=null;private var guardedEngineStarted=false
    private fun step(code:String){stage=code;detailCode="";stages.accept(code)}
    fun diagnosticStage()=stage
    fun diagnosticCode()=detailCode
    fun onStage(cb:Consumer<String>){stages=cb}
    @Throws(Exception::class) fun open(c:Context,display:String):JSONObject {
        step("abi");if(!android.os.Process.is64Bit()||"arm64-v8a" !in android.os.Build.SUPPORTED_ABIS)throw UnsupportedOperationException("Towns needs an ARM64 Android device")
        step("native");if(!STORE_LEASE.tryAcquire(10,TimeUnit.SECONDS))throw TimeoutException("Previous private messaging session is still closing")
        leased=true;initHs();if(ctrl!=0L)throw IllegalStateException("Already open")
        step("key");val key=EncryptedKey.get(c)
        step("migration");val result=CoreKt.chatMigrateInit(c.getFileStreamPath("towns").absolutePath,key,"yesUp")
        val migration=JSONObject(result[0] as String)
        if(migration.optString("type")!="ok"){detailCode=safeTag(migration.optString("type"));throw IllegalStateException("Encrypted store migration refused")}
        ctrl=result[1] as Long;if(ctrl==0L)throw IllegalStateException("Missing controller")
        step("storage-paths");val home=File(c.filesDir,"towns-core");val paths=JSONObject()
        for((field,name) in listOf("appFilesFolder" to "files","appTempFolder" to "temp","appAssetsFolder" to "assets","appRemoteHostsFolder" to "remote")){
            val dir=File(home,name);if(!dir.isDirectory&&!dir.mkdirs())throw IOException("Could not create private core directory");paths.put(field,dir.absolutePath)
        }
        expect("/set file paths $paths","cmdOk")
        step("profile");var active=raw("/user")
        if(active.optString("type")!="activeUser"){
            detailCode=errorTag(active);if(detailCode!="noActiveUser")throw IllegalStateException("Active profile unavailable")
            val canonical=CoreKt.chatValidName(display).let{if(it.isNullOrEmpty())"Storyteller" else it}
            val profile=JSONObject().put("displayName",canonical).put("fullName","")
            active=expect("/_create user "+JSONObject().put("profile",profile).put("pastTimestamp",false).put("userChatRelay",false),"activeUser")
        }
        user=active.getJSONObject("user").getLong("userId");step("storage-encryption");expect("/_files_encrypt on","cmdOk")
        return JSONObject().put("encryptedStore",true).put("userId",user)
    }
    @Throws(Exception::class) fun raw(command:String):JSONObject{if(ctrl==0L)throw IllegalStateException("Controller closed");return parseResponse(CoreKt.chatSendCmdRetry(ctrl,command,0))}
    @Throws(Exception::class) fun expect(command:String,vararg types:String):JSONObject{
        detailCode="";val result=raw(command);if(result.optString("type") in types)return result;detailCode=errorTag(result);throw IllegalStateException("Core command refused")
    }
    private fun networkConfig()=expect("/network","networkConfig").optJSONObject("networkConfig")?:throw IllegalStateException("Network config unavailable")
    private fun setNetwork(config:JSONObject){expect("/_network $config","cmdOk")}
    private fun networkInfo(online:Boolean){expect("/_network info "+JSONObject().put("networkType",if(online)"other" else "none").put("online",online),"cmdOk")}
    private fun releaseGuard(){bootstrapGuard?.let{try{it.close()}catch(_:IOException){}};bootstrapGuard=null}
    private fun verifyRelays(check:JSONArray,smp:String?,xftp:String?){
        var smps=0;var xftps=0
        for(i in 0 until check.length()){
            val op=check.getJSONObject(i);val owner=op.optJSONObject("operator")
            if(owner!=null&&owner.optBoolean("enabled",true))throw IllegalStateException("Unexpected enabled relay operator")
            for(field in SERVER_FIELDS){
                val entries=op.optJSONArray(field)?:continue
                for(j in 0 until entries.length()){
                    val x=entries.getJSONObject(j);if(!x.optBoolean("enabled")||x.optBoolean("deleted"))continue
                    val value=x.optString("server");if(owner!=null||x.optBoolean("preset"))throw IllegalStateException("Unexpected enabled preset relay")
                    if(field=="smpServers"&&smp==value)smps++ else if(field=="xftpServers"&&xftp==value)xftps++ else throw IllegalStateException("Unexpected enabled relay")
                }
            }
            val relays=op.optJSONArray("chatRelays")
            if(relays!=null)for(j in 0 until relays.length()){val r=relays.optJSONObject(j);if(r!=null&&!r.optBoolean("deleted")&&r.optBoolean("enabled"))throw IllegalStateException("Unexpected enabled chat relay")}
        }
        if(smps!=1||xftps!=1)throw IllegalStateException("Custom relay confirmation failed")
    }
    @Throws(Exception::class) fun configureAndStart(smpAddress:String,xftp:String,approved:Boolean,events:Consumer<JSONObject>){
        step("network-guard");if(listening||bootstrapGuard!=null)throw IllegalStateException("Already started");if(!approved)throw IllegalArgumentException("Confirm independent relay permission")
        var smp=smpAddress;val smpUri=validate(smp,"smp");val xftpUri=validate(xftp,"xftp")
        // No accept or forwarding operation. Bootstrap cannot reach a preset relay under this guard.
        val socket=ServerSocket(0,8,InetAddress.getByAddress(byteArrayOf(127,0,0,1)));bootstrapGuard=socket
        val guard="127.0.0.1:${socket.localPort}"
        networkInfo(false);val config=networkConfig()
        val blocked=JSONObject(config.toString()).put("socksProxy",guard).put("socksMode","always").put("smpProxyMode","never").put("smpProxyFallback","prohibit").put("smpWebPortServers","off")
        setNetwork(blocked);val blockedRead=networkConfig()
        if(blockedRead.optString("socksProxy")!=guard||blockedRead.optString("socksMode")!="always"||blockedRead.optString("smpProxyMode")!="never"||blockedRead.optString("smpProxyFallback")!="prohibit"||blockedRead.optString("smpWebPortServers")!="off")throw IllegalStateException("Local network guard not confirmed")
        // Keep the foreground subscription mode; main=off permanently sets SMOnlyCreate in pinned Commands.hs.
        step("engine-bootstrap");guardedEngineStarted=true;expect("/_start main=on service_requests=off","chatStarted","chatRunning")
        step("relay-read");val operators=expect("/_servers $user","userServers").getJSONArray("userServers");rejectPreset(smpUri,operators);rejectPreset(xftpUri,operators)
        var local:JSONObject?=null
        for(i in 0 until operators.length()){
            val op=operators.getJSONObject(i);val owner=op.optJSONObject("operator");if(owner!=null)owner.put("enabled",false)else local=op
            for(field in SERVER_FIELDS){val servers=op.optJSONArray(field)?:continue
                for(j in 0 until servers.length()){
                    val record=servers.getJSONObject(j)
                    if(owner==null&&record.optBoolean("enabled")&&!record.optBoolean("deleted")){
                        val existing=record.optString("server")
                        if(field=="smpServers"&&SimplexTransport.approvedSmp(existing))smp=existing
                        else if(existing!=(if(field=="smpServers")smp else xftp))throw IllegalStateException("Existing profile uses a different relay; this diagnostic does not migrate connections")
                    };record.put("enabled",false)
                }
            }
            val relays=op.optJSONArray("chatRelays");if(relays!=null)for(j in 0 until relays.length())relays.optJSONObject(j)?.put("enabled",false)
        }
        val own=local?:JSONObject().put("chatRelays",JSONArray()).also{operators.put(it)}
        activateServer(own,"smpServers",smp);activateServer(own,"xftpServers",xftp);if(!own.has("chatRelays"))own.put("chatRelays",JSONArray())
        step("relay-write");expect("/_servers $user $operators","cmdOk")
        step("relay-readback");verifyRelays(expect("/_servers $user","userServers").getJSONArray("userServers"),smp,xftp)
        step("relay-final-readback");verifyRelays(expect("/_servers $user","userServers").getJSONArray("userServers"),smp,xftp)
        step("network-config");config.put("socksProxy",JSONObject.NULL).put("socksMode","always").put("smpProxyMode","never").put("smpProxyFallback","prohibit").put("smpWebPortServers","off")
        setNetwork(config);val finalRead=networkConfig()
        if(!finalRead.isNull("socksProxy")||finalRead.optString("smpProxyMode")!="never"||finalRead.optString("smpProxyFallback")!="prohibit"||finalRead.optString("smpWebPortServers")!="off")throw IllegalStateException("Final network setup not confirmed")
        step("network-release");networkInfo(true);guardedEngineStarted=false;releaseGuard();selectedSmp=smp;selectedXftp=xftp;inviteSmp=smp
        listening=true;receiver=Thread({while(listening){try{val msg=CoreKt.chatRecvMsgWait(ctrl,500000);if(!msg.isNullOrEmpty())events.accept(parseResponse(msg))}catch(_:Throwable){listening=false;events.accept(JSONObject(mapOf("type" to "nocturneReceiverStopped")))}}},"SimpleX-Receiver").also{it.start()}
    }
    fun selectedRelay()=selectedSmp
    @Throws(Exception::class) fun testRelay(address:String):String {
        requireNetwork();if(!SimplexTransport.approvedSmp(address))throw IllegalArgumentException("Relay is not approved")
        val r=expect("/_server test $user $address","serverTestResult");if(!r.has("testServer")||!r.has("user"))throw JSONException("Incomplete server test result")
        val failure=r.opt("testFailure");if(failure==null||failure===JSONObject.NULL)return "";if(failure !is JSONObject)return "unknown"
        val step=failure.optString("testStep","unknown");val error=failure.optJSONObject("testError");return safeTag(step)+"-"+if(error==null)"unknown" else nestedErrorTag(error,0)
    }
    /** Change only future queue placement. Existing queue addresses and identities are not rewritten. */
    @Throws(Exception::class) fun selectRelay(address:String){
        requireNetwork();if(!SimplexTransport.approvedSmp(address))throw IllegalArgumentException("Relay is not approved");if(address==selectedSmp)return
        val operators=expect("/_servers $user","userServers").getJSONArray("userServers");rejectPreset(validate(address,"smp"),operators);var local:JSONObject?=null
        for(i in 0 until operators.length()){
            val op=operators.getJSONObject(i);val owner=op.optJSONObject("operator");if(owner!=null)owner.put("enabled",false)else local=op
            val list=op.optJSONArray("smpServers")?:continue
            for(j in 0 until list.length()){val rec=list.getJSONObject(j);if(owner==null&&rec.optBoolean("enabled")&&!rec.optBoolean("deleted")&&!SimplexTransport.approvedSmp(rec.optString("server")))throw IllegalStateException("Unexpected enabled relay");rec.put("enabled",false)}
        }
        val own=local?:throw IllegalStateException("Missing independent relay configuration")
        activateServer(own,"smpServers",address);expect("/_servers $user $operators","cmdOk");verifyRelays(expect("/_servers $user","userServers").getJSONArray("userServers"),address,selectedXftp);selectedSmp=address;inviteSmp=address
    }
    private fun requireNetwork(){if(!listening)throw IllegalStateException("Explicit relay setup not completed")}
    @Throws(Exception::class) fun createGroup(title:String):JSONObject{requireNetwork();return expect("/_group $user incognito=off "+JSONObject().put("displayName",title).put("fullName",""),"groupCreated")}
    @Throws(Exception::class) fun privateInvite():JSONObject{requireNetwork();return expect("/_connect $user incognito=off","invitation")}
    @Throws(Exception::class) fun acceptInvite(link:String):JSONObject{
        requireNetwork();if(link.length>4096||Regex(".*\\s.*").matches(link))throw IllegalArgumentException("Invalid invite")
        var decoded=link;for(i in 0..3){val next=android.net.Uri.decode(decoded);if(next==decoded)break;decoded=next}
        val pos=decoded.indexOf("smp://");if(pos<0||pos!=decoded.lastIndexOf("smp://")||!SimplexTransport.sameApprovedRelay(decoded,pos,inviteSmp))throw IllegalArgumentException("Only a Nocturne private invite on the selected relay is allowed")
        return expect("/_connect $user incognito=off $link","sentConfirmation","sentInvitation")
    }
    @Throws(Exception::class) fun inviteMember(group:Long,contact:Long):JSONObject{requireNetwork();return expect("/_add #$group $contact member","sentGroupInvitation")}
    @Throws(Exception::class) fun join(group:Long):JSONObject{requireNetwork();return expect("/_join #$group","userAcceptedGroupSent")}
    @Throws(Exception::class) fun listMembers(group:Long)=expect("/_members #$group","groupMembers")
    @Throws(Exception::class) fun history(group:Long)=expect("/_get chat #$group count=500","apiChat")
    @Throws(Exception::class) fun createMemberContact(gid:Long,mid:Long):JSONObject{requireNetwork();return expect("/_create member contact #$gid $mid","newMemberContact")}
    @Throws(Exception::class) fun inviteMemberContact(cid:Long):JSONObject{requireNetwork();return expect("/_invite member contact @$cid json "+JSONObject().put("type","text").put("text","Nocturne private game connection"),"newMemberContactSentInv")}
    @Throws(Exception::class) fun acceptMemberContact(cid:Long):JSONObject{requireNetwork();return expect("/_accept member contact @$cid","memberContactAccepted")}
    @Throws(Exception::class) fun enableDirectMessages(gid:Long,profile:JSONObject){val prefs=profile.optJSONObject("groupPreferences")?:JSONObject().also{profile.put("groupPreferences",it)};prefs.put("directMessages",JSONObject().put("enable","on"));expect("/_group_profile #$gid $profile","groupUpdated")}
    @Throws(Exception::class) fun reconnect(){requireNetwork();raw("/reconnect")}
    @Throws(Exception::class) fun chats():JSONObject{val r=raw("/_get chats $user pcc=on");if(r.optString("type")=="apiChats")return r;return expect("/_get chats $user "+JSONObject().put("type","filters").put("favorite",false).put("unread",false),"apiChats")}
    @Throws(Exception::class) fun contacts()=expect("/_contacts $user","contactsList")
    @Throws(Exception::class) fun sendPublicText(group:Long,text:String)=sendText("#$group",text)
    @Throws(Exception::class) fun sendDirect(contact:Long,text:String)=sendText("@$contact",text)
    private fun sendText(dest:String,text:String):JSONObject{requireNetwork();if(text.length>4096)throw IllegalArgumentException("Message too long");val item=JSONObject().put("msgContent",JSONObject().put("type","text").put("text",text)).put("mentions",JSONObject());return expect("/_send $dest json "+JSONArray().put(item),"newChatItems")}
    fun running()=listening
    fun close(){
        listening=false;val thread=receiver;if(thread!=null)try{thread.join(1500)}catch(_:InterruptedException){Thread.currentThread().interrupt()};if(thread?.isAlive==true)return
        if(ctrl!=0L){
            try{val stopped=raw("/_stop");if(bootstrapGuard!=null&&guardedEngineStarted&&stopped.optString("type")!="chatStopped"&&errorTag(stopped)!="chatNotStarted")return;guardedEngineStarted=false}catch(_:Exception){if(bootstrapGuard!=null&&guardedEngineStarted)return}
            CoreKt.chatCloseStore(ctrl);ctrl=0
        }
        releaseGuard();if(leased){leased=false;STORE_LEASE.release()}
    }
    companion object {
        private var hs=false
        private val STORE_LEASE=Semaphore(1,true)
        private val FINGERPRINT=Regex("[A-Za-z0-9=_+-]{20,128}(?::[A-Za-z0-9_.~!$&()*+;=-]{1,128})?")
        private val SERVER_FIELDS=arrayOf("smpServers","xftpServers")
        @Synchronized private fun initHs(){if(!hs){CoreKt.initHS();hs=true}}
        private fun safeTag(v:String?)=if(v!=null&&Regex("[A-Za-z][A-Za-z0-9]{0,31}").matches(v))v else "unknown"
        private fun nestedErrorTag(obj:JSONObject?,depth:Int):String{
            if(obj==null||depth>3)return "unknown";val result=safeTag(obj.optString("type"))
            for(field in arrayOf("errorType","agentError","agentErr","brokerErr","smpErr","xftpErr","connErr","cmdErr","proxyErr","transportError")){
                val child=obj.opt(field);val tag=when(child){is JSONObject->nestedErrorTag(child,depth+1);is String->safeTag(child);else->"unknown"}
                if(tag!="unknown"&&tag!=result)return "$result-$tag"
            };return result
        }
        private fun errorTag(result:JSONObject):String{val error=result.optJSONObject("chatError");return if(error!=null)nestedErrorTag(error.optJSONObject("errorType")?:error,0)else safeTag(result.optString("type"))}
        /** JNI {result:CR}/{error:ChatError}; CLI historically wraps CR in resp. Never accept nonlocal response as success. */
        @JvmStatic @Throws(JSONException::class) fun parseResponse(data:String):JSONObject{
            var obj=JSONObject(data);obj.optJSONObject("resp")?.let{obj=it}
            if(obj.has("remoteHostId")&&!obj.isNull("remoteHostId"))return JSONObject().put("type","chatCmdError").put("chatError",JSONObject().put("type","unexpectedRemoteHost"))
            val result=obj.optJSONObject("result");val error=obj.optJSONObject("error")
            if(error!=null)return JSONObject().put("type","chatCmdError").put("chatError",error)
            if(result!=null)return result
            if(obj.has("result")||obj.has("error"))return JSONObject().put("type","chatCmdError").put("chatError",JSONObject().put("type","invalidEnvelope"))
            return obj
        }
        private fun validate(s:String,protocol:String):URI{
            val u=URI.create(s);val fingerprint=u.rawUserInfo
            if(protocol!=u.scheme||u.host==null||fingerprint==null||!FINGERPRINT.matches(fingerprint)||u.port !in 1..65535||!u.rawPath.isNullOrEmpty()||u.rawQuery!=null||u.rawFragment!=null)throw IllegalArgumentException("Enter an explicitly fingerprinted $protocol relay including host and port")
            return u
        }
        private fun sameDomain(host:String,domain:String):Boolean{val a=host.lowercase(Locale.ROOT);val b=domain.lowercase(Locale.ROOT);return a==b||a.endsWith(".$b")}
        private fun rejectPreset(addr:URI,operators:JSONArray){
            val host=addr.host;for(domain in arrayOf("simplex.im","simplex.chat"))if(sameDomain(host,domain))throw IllegalArgumentException("Preset SimpleX relay is not permitted in this diagnostic")
            for(i in 0 until operators.length()){val operator=operators.getJSONObject(i).optJSONObject("operator")?:continue;val domains=operator.optJSONArray("serverDomains")?:continue;for(j in 0 until domains.length())if(sameDomain(host,domains.getString(j)))throw IllegalArgumentException("Preset operator relay is not permitted")}
        }
        private fun server(s:String)=JSONObject().put("server",s).put("preset",false).put("enabled",true).put("deleted",false).put("roles",JSONObject())
        private fun activateServer(local:JSONObject,field:String,address:String){
            val entries=local.optJSONArray(field)?:JSONArray().also{local.put(field,it)}
            for(i in 0 until entries.length()){val record=entries.getJSONObject(i);if(address==record.optString("server")){record.put("enabled",true).put("deleted",false);return}}
            entries.put(server(address))
        }
    }
}
