package com.nocturne.towns.transport

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.*
import java.util.*
import java.util.concurrent.*
import java.util.function.Consumer

/** Private one-time contact invitations. Core metadata, not message bodies, authenticates member routes. */
class SimplexTransport(ctx:Context):AutoCloseable {
    @JvmRecord data class Group(val id:Long,val name:String,val ownMemberId:String,val owner:Boolean)
    @JvmRecord data class Member(val groupId:Long,val localMemberId:Long,val memberId:String,val contactId:Long,val name:String,val role:String,val status:String)
    @JvmRecord data class Inbound(val localGroupId:Long,val memberId:String,val localContactId:Long,val peerName:String,val text:String,val itemId:Long,val group:Boolean,val incoming:Boolean,val timestampMillis:Long,val deliveryState:String)
    @JvmRecord data class Status(val state:String,val detail:String)
    private val context=ctx.applicationContext
    private val prefs=context.getSharedPreferences("towns-transport-bindings",Context.MODE_PRIVATE)
    private val ui=Handler(Looper.getMainLooper())
    private val io=Executors.newSingleThreadScheduledExecutor{Thread(it,"Nocturne-Towns-IO")}
    /** Direct packets may pass only queued ordinary work, never a membership/authority barrier. */
    class OrderedIo(private val executor:ScheduledExecutorService){
        private val lock=Any();private val waitingDirect=ArrayDeque<Runnable>();private var pendingBarriers=0
        private fun barrierJob(job:Runnable):Runnable{synchronized(lock){pendingBarriers++};return Runnable{try{job.run()}finally{barrierDone()}}}
        private fun barrierDone(){synchronized(lock){pendingBarriers--}}
        fun barrier(job:Runnable){val wrapped=barrierJob(job);try{executor.execute(wrapped)}catch(e:RejectedExecutionException){barrierDone();throw e}}
        fun scheduleBarrier(job:Runnable,delay:Long,unit:TimeUnit){val wrapped=barrierJob(job);try{executor.schedule(wrapped,delay,unit)}catch(e:RejectedExecutionException){barrierDone();throw e}}
        fun direct(job:Runnable){synchronized(lock){waitingDirect.addLast(job)};try{executor.execute{if(synchronized(lock){waitingDirect.remove(job)})job.run()}}catch(e:RejectedExecutionException){synchronized(lock){waitingDirect.remove(job)};throw e}}
        fun publicWork(job:Runnable){executor.execute{for(n in 0 until 4){val direct=synchronized(lock){if(pendingBarriers!=0)null else waitingDirect.pollFirst()}?:break;direct.run()};job.run()}}
    }
    private val ordered=OrderedIo(io);private val core=SimplexCore()
    @Volatile private var status=Status("idle","Not connected")
    @Volatile private var startupStage="consent";@Volatile private var startupCode="";@Volatile private var startupKind="";@Volatile private var startupDuration=0L
    @Volatile private var actionName="";@Volatile private var actionStage="";@Volatile private var actionCode="";@Volatile private var actionKind="";@Volatile private var relayHealth="";@Volatile private var actionDuration=0L
    private var actionBegan=0L;private var startupBegan=0L
    private fun beginAction(name:String){actionName=name;actionStage="validate";actionCode="";actionKind="";actionDuration=0;relayHealth="";actionBegan=System.nanoTime()}
    private fun actionStep(value:String){actionStage=value;actionDuration=maxOf(0,(System.nanoTime()-actionBegan)/1_000_000L)}
    private fun finishAction(){actionStep("ready")}
    private fun failAction(e:Throwable){
        actionDuration=maxOf(0,(System.nanoTime()-actionBegan)/1_000_000L)
        actionKind=when{actionStage=="relay-ready-retry"->"retry_prepared";e is IllegalArgumentException->"validation";else->failureKind(e)}
        val tag=if(actionStage in listOf("core","relay-probe","relay-select"))core.diagnosticCode()else "";actionCode="A-$actionName-$actionStage"+if(tag.isEmpty())"" else "-$tag"
    }
    fun diagnostics()="Towns startup: $startupStage\nCode: ${startupCode.ifEmpty{"none"}}\nCategory: ${startupKind.ifEmpty{"none"}}\nElapsed: $startupDuration ms\nABI: ${if(android.os.Process.is64Bit())"64-bit" else "32-bit"}\nAndroid API: ${android.os.Build.VERSION.SDK_INT}"+(if(actionName.isEmpty())"" else "\nTown action: $actionName\nAction stage: $actionStage\nAction code: ${actionCode.ifEmpty{"none"}}\nAction category: ${actionKind.ifEmpty{"none"}}\nAction elapsed: $actionDuration ms")+(if(relayHealth.isEmpty())"" else "\nRelay check: $relayHealth")
    private fun stage(value:String){startupStage=value;startupDuration=maxOf(0,(System.nanoTime()-startupBegan)/1_000_000L);emit("connecting",stageText(value))}
    private var statusListener=Consumer<Status>{};private var listener=Consumer<Inbound>{};private var change=Runnable{}
    private val known=HashMap<Long,Group>();private val roster=HashMap<Long,Map<String,Member>>()
    private val readyContacts=HashSet<Long>();private val enabledTownRoutes=HashSet<Long>();private val contactStates=HashMap<Long,String>();private val directWaiters=HashMap<String,CompletableFuture<Void>>()
    private var opened=false;private var closed=false
    fun onStatus(callback:Consumer<Status>){statusListener=callback;ui.post{callback.accept(status)}}
    fun onMessage(callback:Consumer<Inbound>){listener=callback}
    fun onGroupChanged(callback:Runnable){change=callback}
    fun status()=status
    private fun emit(state:String,detail:String){status=Status(state,detail);val snapshot=status;ui.post{statusListener.accept(snapshot)}}
    private fun changed(){ui.post(change)}
    private fun <T> call(task:()->T?)=callOrdered(task,0)
    private fun <T> publicCall(task:()->T?)=callOrdered(task,1)
    private fun <T> directCall(task:()->T?)=callOrdered(task,2)
    private fun <T> callOrdered(task:()->T?,kind:Int):CompletableFuture<T>{
        val f=CompletableFuture<T>();val run=Runnable{
            if(closed){f.completeExceptionally(IllegalStateException("Transport closed"));return@Runnable}
            try{f.complete(task())}catch(e:Throwable){f.completeExceptionally(e)}
        }
        try{when(kind){2->ordered.direct(run);1->ordered.publicWork(run);else->ordered.barrier(run)}}catch(e:RejectedExecutionException){f.completeExceptionally(e)};return f
    }
    fun connect(displayName:String?,consent:Boolean):CompletableFuture<Void> = call{
        startupBegan=System.nanoTime();startupCode="";startupKind="";startupDuration=0;startupStage="consent";core.onStage(::stage)
        if(!consent&&!prefs.getBoolean("acceptedTaurix",false))throw IllegalStateException("Relay consent is required")
        if(consent&&!prefs.edit().putBoolean("acceptedTaurix",true).commit())throw IllegalStateException("Could not persist consent")
        if(core.running()){refreshGroups();reconcilePending();changed();return@call null}
        emit("connecting","Starting encrypted Town chat")
        try{
            if(opened){core.close();opened=false}
            if(!opened){val name=if(displayName==null)"Storyteller" else trimUnicode(displayName).replace(Regex("\\s+"),"_").ifEmpty{"Storyteller"}.take(40);core.open(context,name);opened=true}
            core.configureAndStart(SMP,XFTP,true){event->try{ordered.barrier{handle(event)}}catch(_:RejectedExecutionException){}}
            stage("history");refreshGroups();reconcilePending();startupStage="ready";startupDuration=(System.nanoTime()-startupBegan)/1_000_000L;emit("ready","Private messaging ready; invitations require relay access");changed();null
        }catch(e:Throwable){
            startupDuration=maxOf(0,(System.nanoTime()-startupBegan)/1_000_000L);startupKind=failureKind(e);val tag=core.diagnosticCode();startupCode="T-$startupStage"+if(tag.isEmpty())"" else "-$tag"
            try{core.close()}catch(_:Throwable){};opened=false;emit("error",if(startupKind=="unsupported_device")"Private Towns needs ARM64 Android" else "Could not finish: ${stageText(startupStage)} ($startupCode)");throw IllegalStateException("Private messaging startup failed ($startupCode)")
        }
    }
    fun resume():CompletableFuture<Void> = if(!core.running())connect("Storyteller",false)else call{checkReady();refreshGroups();reconcilePending();changed();null}
    fun createTown(displayName:String?):CompletableFuture<Group> = call{
        checkReady();val original=displayName?.let(::trimUnicode).orEmpty();if(original.isEmpty()||original.length>80)throw IllegalArgumentException("Choose a Town name")
        val safe="Town"+UUID.randomUUID().toString().replace("-","").take(10)
        val r=core.expect("/_group ${userId()} incognito=off "+JSONObject().put("displayName",safe).put("fullName",original).put("groupPreferences",JSONObject().put("directMessages",JSONObject().put("enable","on"))),"groupCreated")
        val g=parseGroup(r.getJSONObject("groupInfo"));bindTown(g.id);known[g.id]=g;enabledTownRoutes.add(g.id);refreshMembers(g.id);changed();g
    }
    private fun userId()=core.expect("/user","activeUser").getJSONObject("user").getLong("userId")
    fun createJoinInvite(groupId:Long):CompletableFuture<String> = call{
        beginAction("invite");try{
            checkReady();val town=requireTown(groupId);if(!town.owner)throw IllegalStateException("Only the host can invite")
            actionStep("limit");purgeExpired();if(countPending("host.")>=MAX_PENDING)throw IllegalStateException("Too many outstanding invites; wait or create a new invitation later")
            actionStep("core");val r=try{core.privateInvite()}catch(refused:Exception){prepareAfterCoreRefusal(null);throw refused}
            actionStep("schema");val connection=r.getJSONObject("connection");val conn=connection.getLong("pccConnId");val agent=connection.getString("pccAgentConnId")
            val link=r.getJSONObject("connLinkInvitation").getString("connFullLink");actionStep("relay-link");if(!allowedInvite(link))throw IllegalStateException("Unexpected relay invitation")
            actionStep("persist");persist("host.$conn",JSONObject().put("group",groupId).put("agent",agent).put("expires",System.currentTimeMillis()+INVITE_TTL));finishAction();emit("ready","Private invitation created");"nocturne-town:$link"
        }catch(e:Exception){failAction(e);throw IllegalStateException("Private invitation failed ($actionCode)")}
    }
    fun joinInvite(content:String?):CompletableFuture<Void> = call{
        beginAction("join");try{
            checkReady();val invite=extractInvite(content);val link=if(invite.isEmpty())"" else invite.substring(14);if(!allowedInvite(link))throw IllegalArgumentException("Paste a one-time Nocturne Town invitation")
            actionStep("limit");purgeExpired();if(countPending("guest.")>=MAX_PENDING)throw IllegalStateException("Too many pending invitations")
            val route=inviteEndpoint(link)?:throw IllegalArgumentException("Unknown invitation relay")
            actionStep("relay-select");core.selectRelay(route);actionStep("core");val r=try{core.acceptInvite(link)}catch(refused:Exception){prepareAfterCoreRefusal(route);throw refused}
            actionStep("schema");if(r.optString("type")!="sentConfirmation")throw IllegalStateException("Only a private one-time invitation is accepted")
            val p=r.getJSONObject("connection");actionStep("persist");persist("guest.${p.getLong("pccConnId")}",JSONObject().put("agent",p.getString("pccAgentConnId")).put("expires",System.currentTimeMillis()+INVITE_TTL))
            finishAction();emit("joining","Waiting for the host");null
        }catch(e:Exception){failAction(e);throw IllegalStateException("Private join failed ($actionCode)")}
    }
    fun groups():CompletableFuture<List<Group>> = call{checkReady();refreshGroups();Collections.unmodifiableList(ArrayList(known.values))}
    fun members(groupId:Long):CompletableFuture<List<Member>> = call{checkReady();requireTown(groupId);refreshContacts();availableMembers(refreshMembers(groupId))}
    fun history(groupId:Long):CompletableFuture<List<Inbound>> = publicCall{
        checkReady();requireTown(groupId);val chat=core.history(groupId).getJSONObject("chat");val info=chat.getJSONObject("chatInfo");val items=chat.getJSONArray("chatItems");val out=ArrayList<Inbound>()
        for(i in 0 until items.length()){val item=parseItem(info,items.optJSONObject(i));if(item!=null&&item.group&&item.localGroupId==groupId)out.add(item)};Collections.unmodifiableList(out)
    }
    fun sendGroup(groupId:Long,text:String?):CompletableFuture<Void> = publicCall{checkReady();requireTown(groupId);validateText(text);core.sendPublicText(groupId,text!!);null}
    fun sendGroupTracked(gid:Long,text:String?):CompletableFuture<Long> = publicCall{
        checkReady();requireTown(gid);validateText(text);val items=core.sendPublicText(gid,text!!).optJSONArray("chatItems")
        if(items!=null)for(i in 0 until items.length()){val a=items.optJSONObject(i)?:continue;val item=parseItem(a.optJSONObject("chatInfo"),a.optJSONObject("chatItem"));if(item!=null&&item.group&&!item.incoming&&item.localGroupId==gid&&text==item.text)return@publicCall item.itemId};-1L
    }
    fun sendDirect(contactId:Long,text:String?):CompletableFuture<Void> = directCall{checkReady();validateText(text);if(contactId<=0||!knownContact(contactId))throw IllegalArgumentException("Unknown Town member");core.sendDirect(contactId,text!!);null}
    private fun checkReady(){if(!core.running())throw IllegalStateException("Connect first")}
    private fun requireTown(id:Long):Group{known[id]?.let{return it};refreshGroups();return known[id]?:throw IllegalArgumentException("Unknown Town")}
    private fun knownContact(contactId:Long)=readyContacts.contains(contactId)&&roster.values.any{members->members.values.any{it.contactId==contactId&&active(it.status)}}
    private fun availableMembers(xs:List<Member>):List<Member> = Collections.unmodifiableList(xs.map{if(readyContacts.contains(it.contactId))it else it.copy(contactId=-1)})
    private fun refreshContacts(){
        val cs=core.contacts().getJSONArray("contacts");readyContacts.clear();contactStates.clear()
        for(i in 0 until cs.length()){val c=cs.optJSONObject(i)?:continue;val state=c.optJSONObject("activeConn")?.optJSONObject("connStatus")?:continue;val cid=c.optLong("contactId",-1);if(cid<=0)continue;val kind=state.optString("type");contactStates[cid]=kind;if(kind=="ready")readyContacts.add(cid)}
    }
    fun ensureDirect(gid:Long,stable:String?):CompletableFuture<Void>{
        val out=CompletableFuture<Void>();try{ordered.barrier{
            val key="$gid:$stable";val existing=directWaiters[key]
            if(existing!=null){existing.whenComplete{_,e->if(e==null)out.complete(null)else out.completeExceptionally(e)};return@barrier}
            directWaiters[key]=out;out.whenComplete{_,_->try{ordered.barrier{directWaiters.remove(key,out)}}catch(_:RejectedExecutionException){}}
            prepareDirect(gid,stable,out,System.nanoTime()+TimeUnit.SECONDS.toNanos(35),true)
        }}catch(e:RejectedExecutionException){out.completeExceptionally(e)};return out
    }
    private fun prepareDirect(gid:Long,stable:String?,out:CompletableFuture<Void>,until:Long,initiate:Boolean){
        if(out.isDone)return
        try{
            checkReady();val town=requireTown(gid);if(stable==null||stable==town.ownMemberId)throw IllegalArgumentException("Private connection needs another member")
            refreshMembers(gid);refreshContacts();val m=roster[gid]?.get(stable);if(m==null||!active(m.status))throw IllegalStateException("Member is no longer active")
            if(m.contactId>0&&readyContacts.contains(m.contactId)){out.complete(null);changed();return};if(System.nanoTime()>=until)throw TimeoutException("Private connection not ready; ask this player to open Towns and retry")
            if(initiate){
                var cid=m.contactId
                if(cid<=0){try{
                    val r=core.createMemberContact(gid,m.localMemberId);val created=parseMember(r.optJSONObject("member"));cid=r.getJSONObject("contact").getLong("contactId")
                    if(created==null||created.groupId!=gid||stable!=created.memberId||!active(created.status))throw IllegalStateException("Unexpected member connection")
                    refreshMembers(gid);val verified=roster[gid]?.get(stable);if(verified==null||verified.contactId!=cid||!active(verified.status))throw IllegalStateException("Unverified private route");core.inviteMemberContact(cid)
                }catch(e:IllegalStateException){refreshMembers(gid);val now=roster[gid]?.get(stable);if(now==null||now.contactId<=0||!active(now.status))throw e}}
                else if(contactStates[cid]=="new")core.inviteMemberContact(cid)else if(contactStates[cid]=="prepared")core.acceptMemberContact(cid)
            };ordered.scheduleBarrier(Runnable{prepareDirect(gid,stable,out,until,false)},1400,TimeUnit.MILLISECONDS)
        }catch(e:Throwable){out.completeExceptionally(e)}
    }
    private fun acceptMemberInvitation(event:JSONObject){
        val gi=event.optJSONObject("groupInfo")?:return;val contact=event.optJSONObject("contact")?:return;val supplied=parseMember(event.optJSONObject("member"))?:return
        val gid=gi.optLong("groupId",-1);val cid=contact.optLong("contactId",-1)
        if(!bound(gid)||!known.containsKey(gid)||gid!=supplied.groupId||cid<=0||!active(supplied.status))return
        refreshMembers(gid);val m=roster[gid]?.get(supplied.memberId);if(m==null||m.localMemberId!=supplied.localMemberId||m.contactId!=cid||!active(m.status))return
        refreshContacts();if(contactStates[cid]=="prepared")core.acceptMemberContact(cid);refreshContacts();changed()
    }
    private fun prepareAfterCoreRefusal(inviteRoute:String?){
        val first=core.diagnosticCode();if(first.isEmpty()||!(first.contains("BROKER")||first.contains("SMP")))return
        val current=core.selectedRelay();val report=StringBuilder(relayLabel(current)+":"+first);relayHealth=report.toString();actionStep("relay-probe")
        val routes=LinkedHashSet<String?>();if(inviteRoute!=null)routes.add(inviteRoute)else{for(route in APPROVED)if(route!=current)routes.add(route);routes.add(current)}
        for(route in routes){
            if(System.nanoTime()-actionBegan>TimeUnit.SECONDS.toNanos(70))break
            if(route==null||!approvedSmp(route))continue
            val result=try{core.testRelay(route)}catch(e:Exception){core.diagnosticCode().ifEmpty{failureKind(e)}}
            report.append("; ").append(relayLabel(route)).append(":").append(result.ifEmpty{"ok"});relayHealth=report.toString()
            if(result.isEmpty()){actionStep("relay-select");core.selectRelay(route);actionStep("relay-ready-retry");throw IllegalStateException("Relay prepared; retry invitation")}
        };throw IllegalStateException("No approved relay passed the connection test")
    }
    private fun bindTown(g:Long){if(!prefs.edit().putBoolean("town.$g",true).commit())throw IllegalStateException("Town binding failed")}
    private fun bound(g:Long)=prefs.getBoolean("town.$g",false)
    private fun persist(key:String,value:JSONObject){if(!prefs.edit().putString(key,value.toString()).commit())throw IllegalStateException("Could not save invitation")}
    private fun pending(key:String):JSONObject?=try{prefs.getString(key,null)?.let{JSONObject(it).takeIf{p->p.optLong("expires")>=System.currentTimeMillis()}}}catch(_:Exception){null}
    private fun remove(key:String){prefs.edit().remove(key).commit()}
    private fun countPending(prefix:String)=prefs.all.keys.count{it.startsWith(prefix)&&pending(it)!=null}
    private fun purgeExpired(){for(key in prefs.all.keys)if((key.startsWith("host.")||key.startsWith("guest.")||key.startsWith("waiting.")||key.startsWith("join."))&&pending(key)==null)remove(key)}
    private fun refreshGroups(){
        val chats=core.chats().getJSONArray("chats");val found=HashMap<Long,Group>()
        for(i in 0 until chats.length()){
            val info=chats.optJSONObject(i)?.optJSONObject("chatInfo")?:continue;if(info.optString("type")!="group")continue
            val gi=info.optJSONObject("groupInfo")?:continue;val gid=gi.optLong("groupId",-1);val membership=gi.optJSONObject("membership")?:continue
            if(!bound(gid)){val join=pending("join.$gid");if(join!=null&&active(membership.optString("memberStatus"))){bindTown(gid);remove("join.$gid");remove("waiting.${join.optLong("contact",-1)}")}else continue}
            if(!active(membership.optString("memberStatus")))continue
            val group=parseGroup(gi);if(group.id>0){found[group.id]=group
                if(group.owner&&!enabledTownRoutes.contains(gid)){
                    val full=gi.optJSONObject("fullGroupPreferences");val profile=gi.optJSONObject("groupProfile");val dm=full?.optJSONObject("directMessages")?:profile?.optJSONObject("groupPreferences")?.optJSONObject("directMessages")
                    if(profile!=null&&(dm==null||dm.optString("enable")!="on"))core.enableDirectMessages(group.id,profile);enabledTownRoutes.add(gid)
                }
            }
        };known.clear();known.putAll(found);roster.keys.retainAll(known.keys);for(id in known.keys)refreshMembers(id);refreshContacts()
    }
    private fun refreshMembers(gid:Long):List<Member>{
        val group=core.listMembers(gid).getJSONObject("group");val gi=group.getJSONObject("groupInfo");val list=ArrayList<Member>()
        parseMember(gi.getJSONObject("membership"))?.let{list.add(it)};val ms=group.getJSONArray("members")
        for(i in 0 until ms.length()){val member=parseMember(ms.optJSONObject(i));if(member!=null&&list.none{it.memberId==member.memberId})list.add(member)}
        val map=HashMap<String,Member>();for(m in list)map[m.memberId]=m;roster[gid]=map;return Collections.unmodifiableList(list)
    }
    private fun reconcilePending(){
        purgeExpired();val chats=core.chats().getJSONArray("chats");refreshContacts()
        for(members in roster.values)for(m in members.values)if(active(m.status)&&m.contactId>0&&contactStates[m.contactId]=="prepared"){core.acceptMemberContact(m.contactId);contactStates[m.contactId]="accepting"}
        for(i in 0 until chats.length()){val info=chats.getJSONObject(i).optJSONObject("chatInfo");if(info!=null&&info.optString("type")=="direct")info.optJSONObject("contact")?.let(::matchContact)}
        // Recover invitations only when the owner is an already-approved private contact.
        for(i in 0 until chats.length()){
            val info=chats.getJSONObject(i).optJSONObject("chatInfo")?:continue;if(info.optString("type")!="group")continue
            val gi=info.optJSONObject("groupInfo")?:continue;val gid=gi.optLong("groupId",-1);val member=gi.optJSONObject("membership")
            if(gid<=0||bound(gid)||member==null||member.optString("memberStatus")!="invited"||member.optString("memberRole")!="member")continue
            try{val members=core.listMembers(gid).getJSONObject("group").getJSONArray("members");for(j in 0 until members.length()){val m=parseMember(members.optJSONObject(j));if(m!=null&&m.role=="owner"&&pending("waiting.${m.contactId}")!=null){requestJoin(gid,m.contactId);break}}}catch(_:Exception){}
        }
    }
    private fun matchContact(c:JSONObject){
        val conn=c.optJSONObject("activeConn")?:return;val id=conn.optLong("connId",-1);val contact=c.optLong("contactId",-1);if(id<=0||contact<=0)return
        val status=conn.optJSONObject("connStatus")?:return;if(status.optString("type")!="ready")return;val agent=conn.optString("agentConnId");if(agent.isEmpty())return
        val host=pending("host.$id")
        if(host!=null&&agent==host.optString("agent")){
            val group=host.getLong("group");val town=known[group];if(town!=null&&town.owner){
                val already=refreshMembers(group).any{it.contactId==contact&&it.status in listOf("invited","accepted","announced","connected","complete")};if(!already)core.inviteMember(group,contact);remove("host.$id");emit("ready","Invitation accepted; joining Town");changed()
            }
        }
        val guest=pending("guest.$id");if(guest!=null&&agent==guest.optString("agent")){persist("waiting.$contact",JSONObject().put("expires",guest.getLong("expires")));remove("guest.$id")}
    }
    private fun requestJoin(gid:Long,contact:Long){val wait=pending("waiting.$contact")?:return;persist("join.$gid",JSONObject().put("contact",contact).put("expires",wait.getLong("expires")));core.join(gid);emit("joining","Joining Town");changed()}
    private fun handle(event:JSONObject){
        try{
            when(val type=event.optString("type")){
                "contactConnected","contactSndReady"->{event.optJSONObject("contact")?.let(::matchContact);refreshGroups();changed()}
                "newMemberContactReceivedInv"->acceptMemberInvitation(event)
                "newMemberContactSentInv","memberContactAccepted","contactDisabled","contactDeleted"->{refreshGroups();changed()}
                "nocturneReceiverStopped"->{emit("error","Chat connection stopped. Reopen or retry.");changed()}
                "chatItemsStatusesUpdated"->{val items=event.optJSONArray("chatItems")?:return;for(i in 0 until items.length()){val a=items.optJSONObject(i)?:continue;val item=parseItem(a.optJSONObject("chatInfo"),a.optJSONObject("chatItem"));if(item!=null&&item.group&&!item.incoming&&bound(item.localGroupId)&&!item.text.startsWith("NOCTURNE1:")){changed();break}}}
                "receivedGroupInvitation"->{
                    val c=event.optJSONObject("contact")?:return;val gi=event.optJSONObject("groupInfo")?:return;val contact=c.optLong("contactId",-1)
                    if(pending("waiting.$contact")==null){matchContact(c);if(pending("waiting.$contact")==null)return}
                    if(event.optString("fromMemberRole")!="owner"||event.optString("memberRole")!="member")return;requestJoin(gi.getLong("groupId"),contact)
                }
                "userJoinedGroup","joinedGroupMember","connectedToGroupMember","groupUpdated","memberRole","deletedMember","leftMember","deletedMemberUser","groupDeleted"->{refreshGroups();if(type=="userJoinedGroup")emit("ready","Joined Town");changed()}
                "hostDisconnected"->emit("reconnecting","Relay connection lost; messages may arrive later")
                "hostConnected"->emit("ready","Relay connected")
                "newChatItems"->{
                    val items=event.optJSONArray("chatItems")?:return
                    for(i in 0 until items.length()){
                        val a=items.optJSONObject(i)?:continue;val item=parseItem(a.optJSONObject("chatInfo"),a.optJSONObject("chatItem"))?:continue;if(!item.incoming)continue
                        if(item.group){
                            if(!bound(item.localGroupId))continue
                            var m=roster[item.localGroupId];if(m==null||!m.containsKey(item.memberId)){try{refreshMembers(item.localGroupId)}catch(_:Exception){};m=roster[item.localGroupId]}
                            val member=m?.get(item.memberId);if(member==null||!active(member.status))continue
                        }else if(!knownContact(item.localContactId))continue
                        ui.post{listener.accept(item)}
                    }
                }
            }
        }catch(_:Exception){emit("error","Town update unavailable")}
    }
    override fun close(){try{ordered.barrier{closed=true;for(f in directWaiters.values)f.completeExceptionally(IllegalStateException("Transport closed"));directWaiters.clear();core.close();emit("idle","Disconnected")}}catch(_:RejectedExecutionException){};io.shutdown()}
    companion object {
        const val OPERATOR="Taurix IT"
        const val OPERATOR_PAGE="https://docs.taurix.net/hc/taurix-it/articles/1755865136-taurix-it-simple_x-chat-servers"
        const val SMP="smp://JBPzhoYceX_5Whpk5udGO8arTdXNDF2vi0SD0yQQWfI=@smpproxy.taurix.net:443"
        const val SMP_DIRECT="smp://JBPzhoYceX_5Whpk5udGO8arTdXNDF2vi0SD0yQQWfI=@smp2.taurix.net:5223"
        const val SMP_ONE="smp://KO7hwMqeal3RmpOmt_1xGRwWh723vbDMmuyYxC6tfKM=@smp1.taurix.net:5223"
        const val XFTP="xftp://seO_TPX3VDMsJiY81ksribA1RViIWh5YFTxzf29ZSxA=@xftp1.taurix.net:1443"
        private val APPROVED=listOf(SMP,SMP_DIRECT,SMP_ONE);private const val INVITE_TTL=60*60_000L;private const val MAX_PENDING=16
        private fun stageText(value:String)=when(value){
            "abi"->"Checking device compatibility";"native"->"Starting private message engine";"key"->"Opening device-protected encryption key";"migration"->"Opening encrypted message storage";"profile"->"Preparing private profile";"storage-paths"->"Preparing encrypted message directories";"storage-encryption"->"Verifying encrypted local files";"relay-config","relay-read","relay-write"->"Configuring independent relay";"relay-readback","relay-final-readback"->"Checking approved relay settings";"network-guard"->"Preparing private network safely";"engine-bootstrap"->"Preparing encrypted chat engine offline";"engine-bootstrap-stop"->"Finalizing safe network setup";"network-release"->"Enabling approved private relay";"network-config"->"Configuring network";"engine-start"->"Starting encrypted chat";"history"->"Loading saved towns";else->"Preparing private messaging"
        }
        private fun failureKind(e:Throwable):String{var x=e;for(i in 0 until 5){x=x.cause?:break};return when(x){is UnsupportedOperationException->"unsupported_device";is UnsatisfiedLinkError,is NoClassDefFoundError,is ExceptionInInitializerError->"native_load";is NoSuchMethodError,is NoSuchFieldError->"android_api";is java.security.GeneralSecurityException,is SecurityException->"device_security";is JSONException->"core_schema";is java.io.IOException->"storage_io";is TimeoutException->"timeout";is IllegalStateException->"core_refused";else->"startup_failure"}}
        private fun trimUnicode(text:String):String{var start=0;var end=text.length;while(start<end){val cp=text.codePointAt(start);if(!Character.isWhitespace(cp))break;start+=Character.charCount(cp)};while(end>start){val cp=text.codePointBefore(end);if(!Character.isWhitespace(cp))break;end-=Character.charCount(cp)};return text.substring(start,end)}
        private fun active(status:String)=status in listOf("creator","complete","connected")
        private fun validateText(text:String?){if(text==null||trimUnicode(text).isEmpty()||text.toByteArray(Charsets.UTF_8).size>4096)throw IllegalArgumentException("Message too long or empty")}
        @JvmStatic fun extractInvite(raw:String?):String{
            if(raw==null||raw.length>16384)return "";var found=""
            for(token in raw.trim{it<=' '}.split(Regex("\\s+"))){try{
                var candidate=token.dropWhile{it=='<'||it=='('}.dropLastWhile{it=='>'||it==')'||it=='.'}
                if(candidate.startsWith("nocturne://join?")){val uri=android.net.Uri.parse(candidate);if(uri.scheme!="nocturne"||uri.host!="join")continue;candidate=uri.getQueryParameter("invite")?:continue}
                if(candidate.startsWith("nocturne-town:"))candidate=candidate.substring(14);if(!allowedInvite(candidate))continue
                val next="nocturne-town:$candidate";if(found.isNotEmpty()&&found!=next)return "";found=next
            }catch(_:Exception){}};return found
        }
        private fun decoded(link:String):String{var d=link;for(i in 0..3){val next=android.net.Uri.decode(d);if(next==d)break;d=next};return d}
        @JvmStatic fun allowedInvite(link:String?):Boolean{
            if(link==null||link.length>4096||Regex(".*\\s.*").matches(link))return false
            if(!link.startsWith("simplex:/")&&!link.startsWith("https://smpproxy.taurix.net/")&&!link.startsWith("https://smp2.taurix.net/")&&!link.startsWith("https://simplex.chat/"))return false
            if(!link.contains("invitation")&&!link.contains("/i#"))return false
            val d=decoded(link);val pos=d.indexOf("smp://");return pos>=0&&pos==d.lastIndexOf("smp://")&&sameApprovedRelay(d,pos,SMP)
        }
        @JvmStatic fun approvedSmp(address:String?)=address in APPROVED
        @JvmStatic fun sameApprovedRelay(decoded:String,pos:Int,configured:String?)=approvedSmp(configured)&&APPROVED.any{decoded.startsWith("$it/",pos)}
        private fun relayLabel(address:String?)=when(address){SMP->"smp2-443";SMP_DIRECT->"smp2-5223";else->"smp1-5223"}
        private fun inviteEndpoint(link:String):String?{val d=decoded(link);val pos=d.indexOf("smp://");return if(pos>=0&&pos==d.lastIndexOf("smp://"))APPROVED.firstOrNull{d.startsWith("$it/",pos)}else null}
        @JvmStatic @Throws(JSONException::class) fun parseGroup(gi:JSONObject):Group{
            val membership=gi.getJSONObject("membership");val profile=gi.getJSONObject("groupProfile");var title=profile.optString("fullName",profile.optString("displayName","Town"));if(trimUnicode(title).isEmpty())title=profile.optString("displayName","Town")
            return Group(gi.getLong("groupId"),title,membership.getString("memberId"),membership.optString("memberRole")=="owner")
        }
        @JvmStatic fun parseMember(m:JSONObject?):Member?{
            if(m==null)return null;val g=m.optLong("groupId",-1);val id=m.optLong("groupMemberId",-1);val stable=m.optString("memberId");if(g<=0||id<=0||stable.isEmpty())return null
            return Member(g,id,stable,m.optLong("memberContactId",-1),m.optString("localDisplayName","Player"),m.optString("memberRole"),if(m.optBoolean("blockedByAdmin"))"blocked" else m.optString("memberStatus"))
        }
        /** Only genuine typed text messages with actual direction and authenticated member records. */
        @JvmStatic fun parseItem(info:JSONObject?,item:JSONObject?):Inbound?{
            if(info==null||item==null)return null;val d=item.optJSONObject("chatDir")?:return null;val meta=item.optJSONObject("meta")?:return null;val content=item.optJSONObject("content")?:return null
            val direction=d.optString("type");val kind=content.optString("type");val incoming=direction=="groupRcv"||direction=="directRcv";val outgoing=direction=="groupSnd"||direction=="directSnd";if(!incoming&&!outgoing)return null
            if(kind!=(if(incoming)"rcvMsgContent" else "sndMsgContent"))return null
            val msg=content.optJSONObject("msgContent")?:return null;if(msg.optString("type")!="text")return null;val text=msg.optString("text");if(trimUnicode(text).isEmpty()||text.toByteArray(Charsets.UTF_8).size>4096)return null
            val itemId=meta.optLong("itemId",-1);if(itemId<=0)return null
            if(info.optString("type")=="group"&&direction.startsWith("group")){
                val group=info.optJSONObject("groupInfo")?:return null;val gid=group.optLong("groupId",-1);val m=parseMember(if(incoming)d.optJSONObject("groupMember")else group.optJSONObject("membership"));if(gid<=0||m==null||m.groupId!=gid)return null
                return Inbound(gid,m.memberId,m.contactId,m.name,text,itemId,true,incoming,timestamp(meta),delivery(meta,incoming))
            }
            if(info.optString("type")=="direct"&&direction.startsWith("direct")){
                val c=info.optJSONObject("contact")?:return null;val id=c.optLong("contactId",-1);if(id<=0)return null
                return Inbound(-1,"",id,c.optString("localDisplayName","Player"),text,itemId,false,incoming,timestamp(meta),delivery(meta,incoming))
            };return null
        }
        private fun timestamp(meta:JSONObject):Long{for(field in arrayOf("itemTs","createdAt"))try{return java.time.Instant.parse(meta.optString(field)).toEpochMilli()}catch(_:Exception){};return 0}
        private fun delivery(meta:JSONObject,incoming:Boolean):String{if(incoming)return "received";val kind=meta.optJSONObject("itemStatus")?.optString("type")?:meta.optString("itemStatus");return when{kind.lowercase(Locale.ROOT).contains("error")->"failed";kind=="sndNew"->"pending";else->"sent"}}
    }
}
