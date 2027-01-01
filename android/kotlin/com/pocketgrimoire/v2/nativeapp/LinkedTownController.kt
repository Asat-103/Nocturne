package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.LinearLayout
import com.nocturne.towns.*
import com.nocturne.towns.TownProtocol.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.TimeoutException
import java.util.function.Consumer

/**
 * The Storyteller-only bridge to the existing Grimoire. Public sync always
 * uses the role-free projection; only explicit private synchronization and
 * normal bag publication access authority-only role material.
 */
internal abstract class LinkedTownController(h:MainActivity):NearbyTownController(h) {
    private val linkPrefs=h.getSharedPreferences("towns-grim-link",Context.MODE_PRIVATE)
    @JvmField protected var linkedTown:UUID?=null
    @JvmField protected var linkedGame:UUID?=null
    @JvmField protected var linkedPractice=false
    @JvmField protected var suppressGrimSync=false
    private val syncHandler=Handler(Looper.getMainLooper())
    private var pendingGrimSync:Runnable?=null
    @JvmField protected var syncing=false
    @JvmField protected var phasePending=false
    private var phaseSending=false
    private var requestedPhaseGame:UUID?=null
    private var phaseTarget:String?=null
    private var phaseAfter:Runnable?=null

    init{
        try{
            linkedTown=UUID.fromString(linkPrefs.getString("town",""));linkedGame=UUID.fromString(linkPrefs.getString("game",""))
            linkedStage=Stage.valueOf(linkPrefs.getString("stage","LOCKED")!!);linkedPractice=linkPrefs.getBoolean("practice",false);linkedNearby=linkPrefs.getBoolean("nearby",false)
        }catch(_:RuntimeException){linkedTown=null;linkedGame=null;linkedStage=null}
    }

    protected abstract fun isST(g:GameView):Boolean
    protected abstract fun script(ref:ScriptRef):JSONArray?
    protected abstract fun game():GameView
    protected abstract fun endGame(g:GameView)
    protected abstract fun failureMessage(code:Code):String

    final override fun linked():Boolean=linkedTown!=null&&linkedGame!=null
    fun hasLiveSession():Boolean=linked()||nearby!=null||nearbyStarting||nearbyJoining||nearbyRadio!=null
    fun linkedPreparing():Boolean=linked()&&linkedStage==Stage.LOCKED
    fun linkedPlaying():Boolean=linked()&&linkedStage==Stage.PLAYING
    fun linkedControlReady():Boolean=linkedPlaying()&&linkedClientAvailable()
    fun linkedPhasePending():Boolean=phasePending
    fun publicPrompt():String {
        try{if(linkedControlReady())(linkedClient() as? BrowserGameHost)?.let{return it.publicPrompt(linkedGame)}}catch(_:RuntimeException){}
        return if(h.data.phase=="day")"OPEN_EYES" else "CLOSE_EYES"
    }
    fun nightSoundEnabled():Boolean=try{linkedControlReady()&&(linkedClient() as? BrowserGameHost)?.nightSoundEnabled(linkedGame)==true}catch(_:RuntimeException){false}
    fun setNightSound(value:Boolean){
        if(!linkedControlReady())return
        try{val browser=linkedClient() as? BrowserGameHost;if(browser!=null){browser.setNightSound(linkedGame,value);h.refreshTownControls()}else h.toast("Night audio is available for browser players only.")}
        catch(_:RuntimeException){h.toast("Town connection unavailable")}
    }
    fun setPublicPrompt(value:String,onChanged:Runnable?){
        if(!linkedControlReady()){h.toast("Town connection unavailable");return}
        if(phasePending){h.toast("Wait for the phase change");return}
        try{val browser=linkedClient() as? BrowserGameHost;if(browser!=null){browser.setPublicPrompt(linkedGame,value);h.refreshTownControls();onChanged?.run()}else h.toast("Public prompts are available for browser players only.")}
        catch(_:RuntimeException){h.toast("Could not send the public prompt")}
    }
    fun setLinkedPhase(target:String,onChanged:Runnable?){
        require(target=="night"||target=="day"){"Unknown phase"}
        if(!linkedControlReady()){h.toast("Town connection unavailable");return}
        if(phasePending)return // repeated taps cannot advance another cycle
        phasePending=true;requestedPhaseGame=linkedGame;phaseTarget=target;phaseAfter=onChanged;h.refreshTownControls();flushPhaseRequest()
    }
    private fun finishPhaseRequest(notify:Boolean){
        val done=phaseAfter;phasePending=false;phaseSending=false;requestedPhaseGame=null;phaseTarget=null;phaseAfter=null;h.refreshTownControls()
        if(notify)done?.run();if(linkedControlReady())onGrimSaved()
    }
    protected fun applyAuthorityPhase(g:GameView?){
        if(g==null||g.stage()!=Stage.PLAYING||g.gameId()!=linkedGame)return
        val phase=if(g.phase()==Phase.DAY)"day" else "night"
        if(phase==h.data.phase&&h.data.day==g.cycle())return
        val prior=suppressGrimSync;suppressGrimSync=true
        try{h.data.phase=phase;h.data.day=g.cycle();if(!h.data.save())h.toast("Town phase changed but local save needs retry.")}
        finally{suppressGrimSync=prior};h.refreshTownControls()
    }
    private fun flushPhaseRequest(){
        if(!phasePending||phaseSending||syncing)return
        if(!linkedControlReady()||requestedPhaseGame!=linkedGame){finishPhaseRequest(false);return}
        if(commandPending){finishPhaseRequest(false);h.toast("Wait for Town synchronization");return}
        val game=requestedPhaseGame ?: run { finishPhaseRequest(false); return };val targetTown=linkedTown ?: run { finishPhaseRequest(false); return };val c=linkedClient()
        try{
            val g=c.game(targetTown,game).orElseThrow()
            if(g.stage()!=Stage.PLAYING||g.storytellerId()!=c.peerId(targetTown)){finishPhaseRequest(false);return}
            val desired=if(phaseTarget=="day")Phase.DAY else Phase.NIGHT
            if(g.phase()==desired){applyAuthorityPhase(g);finishPhaseRequest(true);return}
            phaseSending=true;complete(c.submitAsync(targetTown,AdvancePhase(game,g.revision())),Consumer{
                if(phasePending&&game==linkedGame&&game==requestedPhaseGame){val now=c.game(targetTown,game).orElseThrow();applyAuthorityPhase(now);finishPhaseRequest(true)}
            },Runnable{if(phasePending&&game==requestedPhaseGame){try{c.game(targetTown,game).ifPresent(::applyAuthorityPhase)}catch(_:RuntimeException){};finishPhaseRequest(false)}})
        }catch(_:RuntimeException){finishPhaseRequest(false);h.toast("Town phase unavailable. Try again.")}
    }
    protected fun persistLink(){
        if(!linked()){linkPrefs.edit().clear().apply();return}
        linkPrefs.edit().putString("town",linkedTown.toString()).putString("game",linkedGame.toString()).putString("stage",linkedStage!!.name).putBoolean("practice",linkedPractice).putBoolean("nearby",linkedNearby).commit()
    }
    protected fun linkedClient():TownClient=(if(linkedNearby)nearby else null)?:throw IllegalStateException("Reconnect to the nearby game")
    protected fun linkedClientAvailable():Boolean=linkedNearby&&nearby!=null&&nearbyLinkReady()
    protected fun leaveInterruptedGame(){
        if(nearbyHost&&linked()){
            if(linkedStage==Stage.DRAWING){h.confirm("Some roles may already have been dealt. Close the connection and end this interrupted draw? Players must start a fresh game, not draw twice."){clearLink();h.data.resetGame();h.data.save();closeNearbySession(true);h.toast("Start a new game together when ready.")};return}
            h.confirm("Continue with the current Grimoire in person? This ends the live town connection."){clearLink();closeNearbySession(false);h.showBoard();if(h.data.players.isEmpty())h.showSetup(1)};return
        }
        h.confirm("Leave this nearby table?"){closeNearbySession(true)}
    }
    protected fun clearLink(){
        linkedTown=null;linkedGame=null;linkedStage=null;linkedNearby=false;phasePending=false;phaseSending=false;requestedPhaseGame=null;phaseTarget=null;phaseAfter=null;persistLink();h.refreshTownControls()
    }
    fun openLinkedTown(){
        if(!linked())return
        if(linkedNearby&&nearby!=null&&!nearbyLinkReady()){leaveInterruptedGame();return}
        if(!linkedNearby||nearby==null){
            if(linkedStage==Stage.DRAWING){h.confirm("The live table ended when Nocturne closed. The old QR cannot resume a partly completed draw. End it and start a fresh game together?"){clearLink();h.data.resetGame();h.data.save();h.closeSheet();h.showHome()};return}
            h.confirm("The live table ended when Nocturne closed. The old QR is no longer valid. Keep the current Grimoire and continue in person?"){clearLink();h.closeSheet();h.showBoard();if(h.data.players.isEmpty())h.showSetup(1)};return
        }
        val target=linkedTown ?: return;val game=linkedGame ?: return;val connection=nearby ?: return
        h.closeSheet();client=connection;townId=target;selectedGame=game;connection.selectGame(target,game);nearbyTown=target;nearbyGame=game;route=2;h.currentHomeTab=TAB;h.showHome()
    }
    private fun grimScript(ref:ScriptRef):JSONArray {
        script(ref)?.let{return it}
        val result=JSONArray();val meta=JSONObject()
        GrimoireData.put(meta,"id","_meta");GrimoireData.put(meta,"name",ref.title());GrimoireData.put(meta,"script_type",if(ref.kind()==ScriptKind.TEENSYVILLE)"Teensyville" else "Full");result.put(meta)
        for(c in ref.roster()){
            if(h.data.official.containsKey(c.id()))result.put(c.id())
            else{val o=JSONObject();GrimoireData.put(o,"id",c.id());GrimoireData.put(o,"name",c.name());GrimoireData.put(o,"team",c.team());GrimoireData.put(o,"ability",c.ability());result.put(o)}
        };return result
    }
    protected fun openNormalGrim(g:GameView){
        if(!isST(g))return
        if(linked()&&linkedGame!=g.gameId()){h.toast("End the current Town game first.");return}
        val open=Runnable{
            suppressGrimSync=true
            try{
                if(!linked()){
                    if(h.data.hasActiveSession()){if(!h.data.canSaveAndEnd()){h.toast("Save or end the current Grimoire first.");return@Runnable};h.data.endActiveGame(true)}
                    linkedTown=townId;linkedGame=g.gameId();linkedPractice=false;linkedNearby=client===nearby;linkedStage=g.stage();persistLink()
                    val script=grimScript(g.script());val official=ScriptTools.officialEdition(g.script().title())
                    if(official!=null&&ScriptTools.sameOfficial(h.data,script,official))h.data.selectEdition(official,false)else h.data.applyScript(script,false)
                    h.data.count=g.lockedCount();h.data.seats.clear();for(seat in g.seats())h.data.seats.add(seat.displayName());h.data.save()
                }
                linkedStage=g.stage();persistLink()
                // The Storyteller may have reordered locked seats while the setup was parked.
                if(g.stage()==Stage.LOCKED){h.data.seats.clear();for(seat in g.seats())h.data.seats.add(seat.displayName());h.data.save()}
                if(g.stage()==Stage.PLAYING){
                    if(h.data.players.isEmpty()){
                        // Only authority-authorized Storyteller can open this snapshot. No public rendering.
                        val target=townId ?: throw IllegalStateException("Town unavailable");val privateGrim=client!!.storytellerSnapshot(target,g.gameId());val known=privateGrim.assigned().associateBy{it.peerId()}
                        val players=ArrayList<GrimoireData.Player>()
                        for(seat in g.seats()){
                            val assigned=known[seat.peerId()]?:throw IllegalStateException("Missing private assignment")
                            val actual=assigned.role().id() ?: throw IllegalStateException("Missing role assignment");val shown=assigned.shownRole().id() ?: throw IllegalStateException("Missing shown assignment");val r=h.data.role(actual);var evil=r!=null&&r.evil()
                            val browser=client as? BrowserGameHost;if(browser!=null)for(info in browser.travellerInfo(g.gameId()))if(info.peerId()==seat.peerId())evil=info.evil()
                            val player=GrimoireData.Player(seat.displayName(),actual,shown,evil);player.uid=seat.peerId().toString();player.dead=!seat.alive();player.ghost=seat.deadVoteAvailable()
                            if(r!=null&&actual!=shown){val marker=GrimoireData.Reminder("Is the ${r.name}",actual,0xffd9c89b.toInt());marker.autoDisguise=true;player.reminders.add(marker)}
                            players.add(player)
                        }
                        h.data.players.addAll(players)
                        h.data.phase=if(g.phase()==Phase.DAY)"day" else "night";h.data.day=g.cycle();h.data.bag.clear();h.data.drawActive=false;h.data.save()
                    };applyAuthorityPhase(g)
                }
                h.closeSheet();h.showBoard();if(g.stage()==Stage.LOCKED)h.showSetup(1)
            }finally{suppressGrimSync=false}
            if(g.stage()==Stage.PLAYING)h.board?.post{onGrimSaved()}
        }
        if(!linked()&&h.data.hasActiveSession())h.confirm("Save the current Grimoire and open this Town game?",open)else open.run()
    }
    private fun roleSpec(id:String):RoleSpec{
        val r=h.data.role(id)?:throw IllegalArgumentException("Unknown role")
        val t=team(r.team)?:throw IllegalArgumentException("Unknown role");return RoleSpec(id,r.name,t)
    }
    fun publishNormalBag(){
        safely(Runnable action@{
            if(!linkedPreparing()||commandPending)return@action
            if(!linkedClientAvailable()){openLinkedTown();return@action}
            val target=linkedTown ?: return@action;val game=linkedGame ?: return@action;val c=linkedClient();val g=c.game(target,game).orElseThrow()
            if(!c.digitalRevealAvailable(target,game)){
                h.confirm("Not everyone’s nearby token route is ready. Continue with an ordinary in-person draw? This cancels the nearby game but keeps your selected bag.") cancel@{
                    if(commandPending||target!=linkedTown||game!=linkedGame)return@cancel
                    commandPending=true;val fresh=c.game(target,game).orElseThrow()
                    complete(c.submitAsync(target,CancelGame(fresh.gameId(),fresh.revision())),Consumer{commandPending=false;clearLink();closeNearbySession(false);h.closeSheet();h.showSetup(1)},Runnable{commandPending=false})
                };return@action
            }
            val selected=h.data.bag.map{id->BagEntry(roleSpec(id),roleSpec(h.data.disguises.getOrDefault(id,id)))}
            val reason=if(Arrays.equals(h.data.actual(),GrimoireData.split(h.data.count)))"" else "Storyteller approved setup adjustment"
            h.openBottom("Deal roles",270){panel->
                h.add(panel,h.pill("Draw randomly",true){publishSelected(c,g,selected,reason,null)},-1,52,8)
                h.add(panel,h.pill("Assign roles (Gardener)",false){gardenSeats(c,g,selected.toMutableList(),reason)},-1,52,8)
                h.add(panel,h.text("Players reveal their own token privately in either mode.",13f,MainActivity.MUTED,false),-1,-2,0)
            }
        })
    }
    /** Assign the already validated bag to the locked seat IDs. The guest UI is
     * unchanged; a concealed slot delivers that guest's assigned role. */
    private fun gardenSeats(c:TownClient,g:GameView,entries:MutableList<BagEntry>,reason:String){
        if(entries.any{it.actual()?.id()==null||it.actual()?.label()==null||it.actual()?.team()==null||it.shown()?.id()==null||it.shown()?.label()==null||it.shown()?.team()==null}){h.toast("Review the role assignments before publishing.");return}
        val seats=g.seats().map{it.peerId()};val names=g.seats().map{it.displayName()}
        h.openBottom("Assign roles",740){panel->
            val rows=h.vertical()
            // A single shared row renderer and the existing native choice panel.
            fun show(){rows.removeAllViews();for(i in entries.indices){
                val role=h.data.role(entries[i].actual()?.id() ?: continue)?:continue
                val row=h.seatRoleRow(role,names[i]){
                    h.chooseSheet("Swap role with",names.mapIndexed{j,name->"$name · ${requireNotNull(entries[j].actual()?.label())}"}.toTypedArray(),{j->
                        Collections.swap(entries,i,j);h.dismissUserSheet();show()
                    },{h.dismissUserSheet()})
                };h.add(rows,row,-1,60,5)
            }}
            show();panel.addView(h.scroll(rows),LinearLayout.LayoutParams(-1,0,1f))
            h.add(panel,h.pill("Publish assigned roles",true){
                val marionette=entries.indexOfFirst{it.actual()?.id()=="marionette"}
                if(marionette>=0&&listOf(entries[(marionette+entries.size-1)%entries.size],entries[(marionette+1)%entries.size]).none{it.actual()?.team()==Team.DEMON}){h.toast("Marionette must neighbour the Demon. Swap assignments.");return@pill}
                publishSelected(c,g,entries.toList(),reason,seats)
            },-1,52,0)
        }
    }
    private fun publishSelected(c:TownClient,original:GameView,selected:List<BagEntry>,reason:String,seats:List<UUID>?){
        if(commandPending||!linkedPreparing())return
        if(!linkedClientAvailable()||linkedClient()!==c){h.toast("Reconnect to the town before publishing.");return}
        val target=linkedTown ?: return;val game=linkedGame ?: return;val fresh=c.game(target,game).orElse(null)
        if(fresh==null||fresh.gameId()!=original.gameId()||fresh.revision()!=original.revision()||fresh.stage()!=Stage.LOCKED){h.toast("The town changed. Return to setup and review the bag.");return}
        commandPending=true
        val request=if(seats!=null)c.submitAsync(target,PublishGardenedBag(fresh.gameId(),fresh.revision(),seats,selected,reason))else
            c.submitAsync(target,SetPrivateBag(fresh.gameId(),fresh.revision(),selected,reason)).thenCompose{
                val next=c.game(target,game).orElseThrow();c.submitAsync(target,PublishBag(next.gameId(),next.revision()))
            }
        complete(request,Consumer{commandPending=false;linkedStage=Stage.DRAWING;persistLink();openLinkedTown()},Runnable{commandPending=false})
    }
    final override fun onGrimSaved(){
        if(!linked()||linkedStage!=Stage.PLAYING||suppressGrimSync||!linkedClientAvailable())return
        pendingGrimSync?.let{syncHandler.removeCallbacks(it)}
        val next=Runnable{pendingGrimSync=null;syncPublicNow()};pendingGrimSync=next;syncHandler.postDelayed(next,180)
    }
    protected fun cancelPendingGrimSync(){pendingGrimSync?.let{syncHandler.removeCallbacks(it)}}
    private fun projectionSeats(includePrivate:Boolean,g:GameView):List<TownGrimProjection.SeatState>{
        val seats=LinkedHashMap<UUID,TownGrimProjection.SeatState>();val points=ArrayList<TownSeatOrder.Point>();val previous=g.seats().map{it.peerId()};val n=h.data.players.size
        val board=h.board;val measured=if(board!=null&&board.isAttachedToWindow&&h.screen=="board")board.publicSeatCenters()else emptyArray<FloatArray>()
        for(i in 0 until n){
            val p=h.data.players[i];val id=UUID.fromString(p.uid)
            // Public sync never puts the actual role into its projection.
            seats[id]=TownGrimProjection.SeatState(id,p.name,p.dead,p.ghost,if(includePrivate)roleSpec(p.roleId)else null)
            val fallback=TownSeatOrder.defaultPoint(i,n,h.data.arrangeMode);var x=p.x.toDouble();var y=p.y.toDouble()
            if(measured.size==n&&measured[i]!=null&&measured[i].size>=2&&measured[i][0].isFinite()&&measured[i][1].isFinite()){x=measured[i][0].toDouble();y=measured[i][1].toDouble()}
            if(!x.isFinite()||!y.isFinite()){x=fallback[0];y=fallback[1]}
            points.add(TownSeatOrder.Point(id,x,y))
        }
        return TownSeatOrder.clockwise(points,previous).map{seats.getValue(it)}
    }
    // Authority-first phase prevents stale local undo/save/reconnect from reopening night.
    private fun nextPublic(g:GameView):Command?{
        applyAuthorityPhase(g)
        val browser=linkedClient() as? BrowserGameHost
        if(browser!=null)for(info in browser.travellerInfo(g.gameId()))for(p in h.data.players)if(info.peerId().toString()==p.uid){
            val r=h.data.role(p.roleId);if(r==null||r.team!="traveller")throw IllegalStateException("Traveller requires Traveller character")
            val evil=p.alignment=="evil";val role=PublicCharacter(r.id,r.name,r.team,r.ability)
            if(role!=info.character()||evil!=info.evil())return UpdateTraveller(g.gameId(),g.revision(),info.peerId(),role,evil)
        }
        val phase=g.phase() ?: return null;return TownGrimProjection.nextPublic(g,projectionSeats(false,g),phase,g.cycle())
    }
    fun isLinkedTraveller(p:GrimoireData.Player):Boolean{
        if(!linked())return false
        return (linkedClient() as? BrowserGameHost)?.travellerInfo(linkedGame)?.any{it.peerId().toString()==p.uid}==true
    }
    fun linkedRoleOptions(p:GrimoireData.Player):List<GrimoireData.Role>{
        if(!linked())return h.data.scriptRoles()
        return if(isLinkedTraveller(p))h.data.official.values.filter{it.team=="traveller"} else h.data.scriptRoles().filter{it.team!="traveller"}
    }
    fun maySwapLinked(a:GrimoireData.Player,b:GrimoireData.Player):Boolean=!linked()||isLinkedTraveller(a)==isLinkedTraveller(b)
    fun removeLinkedTraveller(player:GrimoireData.Player){
        val browser=if(isLinkedTraveller(player))linkedClient() as? BrowserGameHost else null
        if(browser==null){h.toast("Town seats are locked for this game");return}
        h.confirm("Remove this Traveller? They stay in the town.") confirm@{
            if(commandPending||syncing||phasePending){h.toast("Wait for Town synchronization");return@confirm}
            commandPending=true;suppressGrimSync=true
            browser.removeTraveller(linkedGame,UUID.fromString(player.uid)).whenComplete{_,e->h.runOnUiThread{
                commandPending=false
                if(e==null){h.data.players.removeIf{it.uid==player.uid};h.data.orphan.addAll(player.reminders);h.data.clearBoardHistory();h.data.save();h.closeSheet();h.showBoard()}
                suppressGrimSync=false;if(e!=null)h.toast("Could not remove Traveller")else onGrimSaved()
            }}
        }
    }
    private fun syncPublicNow(){
        if(!linkedControlReady()||suppressGrimSync||syncing)return
        if(phasePending){flushPhaseRequest();return};syncing=true
        val finished=Runnable{syncing=false;if(phasePending)flushPhaseRequest()};syncNext(false,finished,finished,0)
    }
    protected fun syncNext(includePrivate:Boolean,finished:Runnable,failed:Runnable,count:Int){
        if(count>100||!linked()||!linkedClientAvailable()){failed.run();return}
        try{
            val target=linkedTown ?: run { failed.run(); return };val game=linkedGame ?: run { failed.run(); return };val c=linkedClient();val g=c.game(target,game).orElseThrow()
            if(g.gameId()!=game||g.storytellerId()!=c.peerId(target)){failed.run();return}
            var cmd=nextPublic(g)
            if(cmd==null&&includePrivate){val grim=c.storytellerSnapshot(target,g.gameId());cmd=TownGrimProjection.nextPrivate(g,grim,projectionSeats(true,g))}
            if(cmd==null){finished.run();return}
            complete(c.submitAsync(target,cmd),Consumer{syncNext(includePrivate,finished,failed,count+1)},failed)
        }catch(_:Exception){failed.run();h.toast("Town state could not be synchronized.")}
    }
    fun endLinkedGame(){
        if(!linked())return
        if(!linkedClientAvailable()){openLinkedTown();return}
        val target=linkedTown ?: return;val gameId=linkedGame ?: return;val connection=linkedClient();client=connection;townId=target;selectedGame=gameId;connection.selectGame(target,gameId)
        val g=game();if(g.stage()!=Stage.PLAYING){h.toast("Return to Town to cancel this setup.");openLinkedTown();return};endGame(g)
    }
    protected fun <T> complete(future:CompletableFuture<T>,success:Consumer<T>,failure:Runnable?){
        future.whenComplete{value,error->h.runOnUiThread done@{
            if(h.isFinishing||h.isDestroyed){if(value is ClaimOutcome)value.reveal().ifPresent{it.close()};return@done}
            if(error!=null){
                var cause:Throwable=error;while(cause.cause!=null&&cause is CompletionException)cause=cause.cause!!
                when(cause){
                    is Failure->h.toast(failureMessage(cause.code()))
                    is TimeoutException->h.toast(if(cause.message?.contains("Reveal")==true)"Reveal window closed. If your slot was taken, ask the Storyteller privately." else "Waiting for the Storyteller. Try again after synchronization.")
                    else->h.toast("Town action unavailable. Check the connection and try again.")
                }
                failure?.run();return@done
            }
            try{success.accept(value)}catch(_:RuntimeException){failure?.run();h.toast("Town data is waiting to synchronize.")}
        }}
    }
    companion object{
        @JvmStatic protected fun team(role:String):Team?=when(role){
            "townsfolk"->Team.TOWNSFOLK;"outsider"->Team.OUTSIDER;"minion"->Team.MINION;"demon"->Team.DEMON;"traveller"->Team.TRAVELLER;else->null
        }
    }
}
