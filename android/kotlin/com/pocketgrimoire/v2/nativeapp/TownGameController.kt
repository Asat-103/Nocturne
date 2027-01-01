package com.pocketgrimoire.v2.nativeapp

import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.view.*
import android.widget.*
import com.nocturne.towns.*
import com.nocturne.towns.TownProtocol.*
import com.nocturne.towns.TownProtocol.Companion.standardSplit
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.function.Consumer

/** Local game pages, public script and seating, host admission and round
 * lifecycle. Draw secrets stay isolated in TownDrawController, and legacy
 * messaging remains an unmodified Java shell through explicit hooks. */
internal abstract class TownGameController(h:MainActivity):TownDrawController(h) {
    private val scriptCache=LinkedHashMap<String,JSONArray>()
    private var squareScroll:ScrollView?=null

    /** Keep stage state/authority independent from composition. A spacious portrait
     * layout gets a bounded reading column; a wide window places board/actions and
     * participant lists alongside one another, in a single scroll container. */
    private fun townWorkspaceWide():Boolean {
        val window=AdaptiveWindow.of(h)
        return window.contentWidthDp()>=700 && window.contentWidthDp()>window.heightDp
    }
    private fun composeTownWorkspace(body:LinearLayout) {
        val window=AdaptiveWindow.of(h)
        if(window.contentWidthDp()<560||body.childCount==0)return
        val cards=(0 until body.childCount).map{body.getChildAt(it)}
        body.removeAllViews();body.gravity=Gravity.CENTER_HORIZONTAL
        val wide=townWorkspaceWide()
        val width=minOf(window.contentWidthPx()-h.dp(32f),h.dp(if(wide)1160f else 620f))
        val surface=col();body.addView(surface,LinearLayout.LayoutParams(width,-2).apply{gravity=Gravity.CENTER_HORIZONTAL})
        val lane=h.row();lane.gravity=Gravity.TOP
        val main=col();val side=col();val hasBoard=cards.any{it is TownSquare}
        fun append(parent:LinearLayout,view:View){
            val previous=view.layoutParams as? LinearLayout.LayoutParams
            val params=if(view is TownSquare){
                val diameter=minOf(h.dp(560f),if(wide)((width-h.dp(16f))*0.56f).toInt() else width,h.dp(maxOf(260,window.heightDp-130).toFloat()))
                LinearLayout.LayoutParams(diameter,diameter).apply{gravity=Gravity.CENTER_HORIZONTAL;bottomMargin=h.dp(10f)}
            }else LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=previous?.bottomMargin?:h.dp(9f);topMargin=previous?.topMargin?:0}
            parent.addView(view,params)
        }
        for(card in cards){
            if(!wide||card.tag=="town-stage-hero")append(surface,card)
            else if(!hasBoard||card.tag!="town-stage-actions")append(if(card.tag=="town-participants")side else main,card)
        }
        if(wide){
            // The active game's primary controls stay beside the board, ahead of
            // member rows, instead of becoming buried below the full board.
            if(hasBoard){for(card in cards.filter{it.tag=="town-stage-actions"}){
                val params=LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=h.dp(9f)}
                side.addView(card,0,params)
            }}
            if(side.childCount==0){while(main.childCount>0){val child=main.getChildAt(0);main.removeViewAt(0);append(surface,child)}}
            else{
                lane.addView(main,LinearLayout.LayoutParams(0,-2,56f))
                lane.addView(side,LinearLayout.LayoutParams(0,-2,44f).apply{leftMargin=h.dp(16f)})
                surface.addView(lane,LinearLayout.LayoutParams(-1,-2))
            }
        }
    }
    protected abstract fun page():LinearLayout
    protected abstract fun top(page:LinearLayout,title:String,subtitle:String,back:Boolean,secondary:Runnable?,glyph:String,spoken:String)
    protected abstract fun push(page:View)
    protected abstract fun section(p:LinearLayout,title:String)
    protected abstract fun archiveCard(archive:ArchiveView):LinearLayout
    abstract fun goBack()
    protected abstract fun connectionCard()
    protected abstract fun savedSelection(town:UUID?):UUID?
    protected abstract fun rememberSelection(town:UUID?,game:UUID?)

    protected fun me():UUID=checkNotNull(client).peerId(checkNotNull(townId))
    final override fun isST(g:GameView):Boolean=g.storytellerId()==me()
    protected fun town():TownView=checkNotNull(client).snapshot(checkNotNull(townId))
    final override fun selected():Optional<GameView> {
        val current=client?:return Optional.empty();val target=townId?:return Optional.empty()
        val game=selectedGame;return if(game==null)current.snapshot(target).pinnedGame()else current.game(target,game)
    }
    final override fun game():GameView=selected().orElseThrow{IllegalStateException("No selected game")}
    protected fun selectGame(gameId:UUID?){
        if(gameId==null)return;val target=townId?:return;val sender=client?:return
        if(remoteDrawOverlay!=null)closeRemoteDraw(false);cancelDrawSecrets();resetDrawDismissal();selectedGame=gameId
        if(client===nearby)nearbyGame=gameId else rememberSelection(townId,gameId)
        sender.selectGame(target,gameId);squareSignature=""
    }
    protected fun restoreSelection(){
        val target=townId?:return;val saved=savedSelection(target);val current=client?:return;val games=current.liveGames(target)
        selectedGame=if(saved!=null&&games.any{saved==it.gameId()})saved else games.firstOrNull()?.gameId()
        selectedGame?.let{current.selectGame(target,it)}
    }
    private fun scripts():List<ScriptRef>{
        scriptCache.clear();val list=ArrayList<ScriptRef>()
        for((key,value)in h.homeScriptMap()){
            val json=value?:ScriptTools.officialScript(h.data,key)
            val name=GrimoireData.meta(json).optString("name",key);val roles=ScriptTools.roleLines(h.data,json)
            val n=roles.count{team(it.team)!=null&&team(it.team)!=Team.TRAVELLER};if(n==0)continue
            scriptCache[key]=json;val roster=roles.map{PublicCharacter(it.id,it.name,it.team,it.ability)}
            list.add(ScriptRef(key,name,if(n<=13)ScriptKind.TEENSYVILLE else ScriptKind.FULL,roster))
        };return list
    }
    fun supportsTownScript(ref:ScriptRef?):Boolean{
        if(ref==null||ref.roster().isEmpty()||ref.roster().size>120)return false
        val definition=scriptCache[ref.id()]?:return false
        try{
            val clean=h.data.normalizePublic(definition);val custom=HashMap<String,JSONObject>()
            for(i in 0 until clean.length()){
                val raw=clean.optJSONObject(i)?:continue;if(raw.optString("id")=="_meta")continue
                val id=raw.optString("id");val original=h.data.official[id]
                if(original!=null){
                    if(raw.has("image")&&!raw.isNull("image")&&java.lang.String.valueOf(raw.opt("image"))!=java.lang.String.valueOf(original.raw.opt("image")))return false
                }else custom[id]=raw
            }
            val seen=HashSet<String>()
            for(c in ref.roster()){
                if(c==null)return false
                val id=c.id()?:return false;val name=c.name()?:return false;val ability=c.ability()?:return false
                if(!PUBLIC_ID.matches(id)||!seen.add(id)||name.isBlank()||name.length>160||ability.length>2000||c.team() !in PUBLIC_TEAMS)return false
                val r=h.data.official[id]?:custom[id]?.let{GrimoireData.Role(it)}?:return false
                if(r.name!=name||r.team!=c.team()||r.ability!=ability)return false
            };return true
        }catch(_:RuntimeException){return false}
    }
    final override fun script(ref:ScriptRef):JSONArray?{if(!scriptCache.containsKey(ref.id()))scripts();return scriptCache[ref.id()]}
    // Retained original catalogue role-spec helper for the legacy local setup path.
    private fun roleSpecs(ref:ScriptRef):List<RoleSpec>{
        val list=ArrayList<RoleSpec>();ref.roster().forEach{r->val id=r.id()?:return@forEach;val name=r.name()?:return@forEach;val kind=r.team()?.let(::team)?:return@forEach;list.add(RoleSpec(id,name,kind))}
        if(list.isEmpty())script(ref)?.let{json->ScriptTools.roleLines(h.data,json).forEach{r->team(r.team)?.let{list.add(RoleSpec(r.id,r.name,it))}}}
        if(ref.kind()==ScriptKind.FULL)for(r in h.data.official.values)if(r.team=="traveller"&&list.none{it.id()==r.id})list.add(RoleSpec(r.id,r.name,Team.TRAVELLER))
        return list
    }
    protected fun showPublicScript(ref:ScriptRef){
        h.openBottom(ref.title()?:"Script reference",760){l->
            val body=col()
            for(r in ref.roster()){
                val id=r.id()?:continue;val name=r.name()?:continue;val ability=r.ability()?:continue
                val line=h.row();line.addView(roleArtForScript(ref,id,name,r.team()?.let(::team),45),h.lp(45,45));val copy=col()
                add(copy,label(name,14,MainActivity.GOLD),-2,3);add(copy,label(ability,12,MainActivity.TEXT),-2,4)
                line.addView(copy,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(8f)});add(body,line,-2,8)
            }
            if(ref.roster().isEmpty())note(body,"Public script reference unavailable for this older local game.")
            scroll(l,body);primary(l,action("Done","check",true,h::dismissUserSheet))
        }
    }
    /** Public script artwork only. This function accepts ScriptRef, never seat/role state. */
    private fun renderBrowserScriptLogo(ref:ScriptRef){
        publicScriptLogo=null;if(nearby !is BrowserGameHost)return
        var out:Bitmap?=null;var cropped:Bitmap?=null
        try{
            val side=720;val raster=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888);out=raster
            val logo=ScriptIdentity.logoForTheme(h,ref.title(),false)
            logo.measure(View.MeasureSpec.makeMeasureSpec(side,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(side,View.MeasureSpec.EXACTLY));logo.layout(0,0,side,side);logo.draw(Canvas(raster))
            val rgba=IntArray(side*side);raster.getPixels(rgba,0,side,0,0,side,side)
            var left=side;var top=side;var right=-1;var bottom=-1
            for(y in 0 until side)for(x in 0 until side)if(rgba[y*side+x] ushr 24!=0){left=minOf(left,x);top=minOf(top,y);right=maxOf(right,x);bottom=maxOf(bottom,y)}
            if(right<left||bottom<top)return
            val pad=maxOf(8,Math.round(minOf(right-left+1,bottom-top+1)*.06f));left=maxOf(0,left-pad);top=maxOf(0,top-pad);right=minOf(side-1,right+pad);bottom=minOf(side-1,bottom+pad)
            val image=Bitmap.createBitmap(raster,left,top,right-left+1,bottom-top+1);cropped=image
            val bytes=ByteArrayOutputStream();if(image.compress(Bitmap.CompressFormat.PNG,100,bytes)&&bytes.size()<2_000_000)publicScriptLogo=bytes.toByteArray()
        }catch(_:RuntimeException){/* Browser falls back to public title text. */}
        finally{if(cropped!=null&&cropped!==out)cropped.recycle();out?.recycle()}
    }
    private fun createGame(){
        val target=townId;val sender=client
        if(target==null||sender==null||sender!==nearby||!sender.canCreateGame(target)||linked()){h.toast("Finish the current Grimoire before starting another game.");return}
        val choices=scripts()
        h.openBottom("Start nearby game",650){l->
            val body=col();val title=h.edit("Game name","");title.filters=arrayOf(InputFilter.LengthFilter(120));add(body,title,53,12);section(body,"Choose script")
            if(choices.any{!supportsTownScript(it)})note(body,"Scripts with unsupported, incomplete, or modified official character definitions work in the local Grimoire only.")
            for(ref in choices){
                val supported=supportsTownScript(ref);val item=h.row();item.setPadding(h.dp(5f),h.dp(4f),h.dp(5f),h.dp(4f));item.background=h.bg(MainActivity.SURFACE,MainActivity.LINE,10f)
                item.addView(ScriptIdentity.header(h,ref.title()),LinearLayout.LayoutParams(0,h.dp(53f),1f))
                item.addView(label(if(supported){if(ref.kind()==ScriptKind.TEENSYVILLE)"5–7" else "Full"}else "Local only",12,MainActivity.MUTED),h.lp(if(supported)53 else 72,40))
                item.contentDescription=if(supported)"Choose ${ref.title()}" else "${ref.title()}, local Grimoire only"
                if(!supported){item.alpha=.62f;item.isEnabled=false}
                else item.setOnClickListener{safely(Runnable choose@{
                    if(!supportsTownScript(ref)){h.toast("This script is available in the local Grimoire only");return@choose}
                    var name=title.text.toString().trim{it.code<=32};if(name.isEmpty())name=ref.title()?:return@choose
                    if(commandPending||target!=townId)return@choose;prepareAndCreateTownGame(sender,target,name,ref)
                })}
                h.pressFeedback(item);add(body,item,59,7)
            };scroll(l,body)
        }
    }
    final override fun showSquare(){
        route=2;squareSignature="";val p=page();squarePage=p
        top(p,if(client is BrowserGameHost)town().name()else "Town square","",true,null,"users","Players")
        val body=col();squareBody=body;squareScroll=scroll(p,body);push(p);refreshSquare()
    }
    final override fun send(cmd:Command)=send(cmd,Runnable{})
    final override fun send(cmd:Command,then:Runnable){
        val target=townId?:return;val game=selectedGame?:return;val sender=client?:return
        if(commandPending||!currentLinkReady())return;commandPending=true
        complete(sender.submitAsync(target,cmd),Consumer{
            commandPending=false;if(target==townId&&game==selectedGame&&route==2){refreshSquare();then.run()}
        },Runnable{commandPending=false;if(target==townId&&game==selectedGame&&route==2)refreshSquare()})
    }
    private fun seatName(g:GameView,id:UUID):String=g.seats().firstOrNull{it.peerId()==id}?.displayName()?:"Player"
    final override fun ownSeat(g:GameView):SeatView?=g.seats().firstOrNull{it.peerId()==me()}
    final override fun refreshSquare(){
        val body=squareBody?:return;val scroll=squareScroll?:return;val target=townId?:return;val current=client?:return
        if(closingDraw)return
        val pinned=selected();val selectedId=selectedGame;val synchronizedGame=selectedId!=null&&currentLinkReady()&&current.isGameSynchronized(target,selectedId)
        val host=nearby as? BrowserGameHost;val guestHash=if(host!=null)Objects.hash(host.pendingGuests(),host.meetupMembers())else 0
        val w=AdaptiveWindow.of(h);val signature="${w.contentWidthDp()}:${w.heightDp}:$target:$selectedGame:$guestHash:${pinned.hashCode()}:$synchronizedGame:${currentLinkReady()}:$commandPending:${acknowledgedFingerprint()}:${selectedId!=null&&current.digitalRevealAvailable(target,selectedId)}"
        if(signature==squareSignature){if(remoteDrawOverlay!=null&&pinned.isPresent)updateRemoteDraw(pinned.get());return}
        squareSignature=signature;val y=scroll.scrollY;body.removeAllViews()
        try {
        if(current===nearby&&!nearbyLinkReady()){
            if(remoteDrawOverlay!=null)closeRemoteDraw(false);connectionCard()
            if(pinned.isPresent&&pinned.get().stage()==Stage.PLAYING)showSeats(pinned.get(),true);return
        }
        if(pinned.isEmpty){
            if(remoteDrawOverlay!=null)closeRemoteDraw(false)
            for(archive in current.gameHistory(target))if(archive.gameId()==selectedGame){
                add(body,archiveCard(archive),-2,9);if(current===nearby)addCompletedActions(body,current,target);return
            }
            val waiting=sectionCard();add(waiting,heading(if(nearbyHost&&current===nearby)"Start a nearby game" else "Waiting for game",17),-2,7)
            if(nearbyHost&&current===nearby){
                primary(waiting,action("Choose script","book-open",true,::createGame))
                if(current is BrowserGameHost){add(waiting,action("Invite players","scan-qr",false,::showNearbyQr),48,7);if(townWorkspaceWide()){val members=sectionCard();members.tag="town-participants";meetupMembers(members,current,null);pendingGuests(members,current,null);add(body,members,-2,9)}
                    else {meetupMembers(waiting,current,null);pendingGuests(waiting,current,null)}}
                add(waiting,View(h),7,0);primary(waiting,action("Close nearby table","x",false){h.confirm("Close the nearby table?"){closeNearbySession(true)}});add(body,waiting,-2,9);return
            }
            note(waiting,"The Storyteller must be nearby before this game can synchronize.")
            primary(waiting,action("Refresh","rotate-cw",false){(client as? RemoteTownClient)?.refreshAsync()?.exceptionally{null};squareSignature="";refreshSquare()});add(body,waiting,-2,9);return
        }
        val g=pinned.get();val st=isST(g)
        if(g.stage()!=Stage.DRAWING&&remoteDrawOverlay!=null&&!receivingPrivate&&secureOverlay==null)closeRemoteDraw(false)
        val hero=sectionCard();hero.tag="town-stage-hero";val titleRow=h.row();titleRow.addView(ScriptIdentity.header(h,g.script().title()),LinearLayout.LayoutParams(0,h.dp(49f),1f))
        h.appendControl(titleRow,h.vectorButton("file-text","Public script"){showPublicScript(g.script())},48,48,8);add(hero,titleRow,51,6)
        val stateRow=h.row();val name=heading(g.title(),16);h.fitLine(name,11f,16f);stateRow.addView(name,LinearLayout.LayoutParams(0,h.dp(33f),1f))
        val phase=label(when(g.stage()){Stage.PLAYING->(if(g.phase()==Phase.NIGHT)"Night " else "Day ")+g.cycle();Stage.LOCKED->"Setup";Stage.DRAWING->"Draw";else->"Joining"},11,MainActivity.GOLD)
        phase.gravity=Gravity.END or Gravity.CENTER_VERTICAL;h.fitLine(phase,9f,11f);stateRow.addView(phase,LinearLayout.LayoutParams(h.dp(88f),h.dp(33f)).apply{leftMargin=h.dp(8f)});add(hero,stateRow,35,0);add(body,hero,-2,9)
        if(!synchronizedGame){
            if(remoteDrawOverlay!=null&&g.stage()==Stage.DRAWING)updateRemoteDraw(g)
            val wait=sectionCard();add(wait,label("Waiting for Storyteller",14,MainActivity.GOLD),-2,4);note(wait,"Showing the last synchronized public state. Game actions are unavailable until the connection returns.");add(body,wait,-2,9)
            if(g.stage()==Stage.PLAYING)showSeats(g,true);return
        }
        when(g.stage()){Stage.JOINING->joining(g,st);Stage.LOCKED->preparing(g,st);Stage.DRAWING->drawing(g,st);else->playing(g,st)}
        } finally {composeTownWorkspace(body);scroll.post{squareScroll?.scrollTo(0,y)}}
    }
    private fun addCompletedActions(body:LinearLayout,current:TownClient,target:UUID){
        val options=sectionCard();val next=current.liveGames(target)
        if(!LOCAL_ONLY&&next.isNotEmpty()&&!nearbyHost)primary(options,action("Join next game","plus",true){selectGame(next[0].gameId());refreshSquare();val fresh=game();if(fresh.stage()==Stage.JOINING&&ownSeat(fresh)==null)send(JoinGame(fresh.gameId()))})
        else if(nearbyHost)primary(options,action("Start another game","plus",true){nearbyGame=null;selectedGame=null;createGame()})
        add(options,View(h),7,0)
        if(nearbyHost&&current is BrowserGameHost){add(options,action("Invite players","scan-qr",false,::showNearbyQr),48,4);meetupMembers(options,current,null);pendingGuests(options,current,null)}
        primary(options,action(if(nearbyHost)"Close town" else "Leave nearby table","x",false){if(LOCAL_ONLY&&nearbyHost)h.confirm("Has everyone seen the finished results? Closing ends the connection."){closeNearbySession(true)}else closeNearbySession(true)});add(body,options,-2,9)
    }
    private fun joining(g:GameView,st:Boolean){
        val c=sectionCard();add(c,heading("Players · ${g.seats().size}",17),-2,8)
        if(st){
            primary(c,action("Show join QR","scan-qr",true,::showNearbyQr));add(c,View(h),7,0)
            val valid=g.seats().size>=5&&g.seats().size<=(if(g.script().kind()==ScriptKind.TEENSYVILLE)7 else 20)
            val lock=action("Lock ${g.seats().size} players","check",true){send(LockGame(g.gameId(),g.revision(),g.seats().size))};lock.isEnabled=valid;lock.alpha=if(valid)1f else .42f;primary(c,lock)
            if(!valid)note(c,"At least five players must join before the count can lock.");add(c,View(h),7,0);add(c,action("Cancel game","x",false){cancelGame(g)},48,0)
        }else primary(c,action(if(ownSeat(g)==null)"Join game" else "Leave game",if(ownSeat(g)==null)"plus" else "x",ownSeat(g)==null){send(if(ownSeat(g)==null)JoinGame(g.gameId())else LeaveGame(g.gameId()))})
        val body=squareBody!!;add(body,c,-2,10)
        val browser=nearby as? BrowserGameHost;if(st&&browser!=null){val membership=sectionCard();membership.tag="town-participants";pendingGuests(membership,browser,g);meetupMembers(membership,browser,g);add(body,membership,-2,10)}
        val players=sectionCard();players.tag="town-participants";for(s in g.seats())add(players,seatLine(s,false),-2,4);if(g.seats().isEmpty())note(players,"Waiting for players to scan the nearby game QR.");add(body,players,-2,10)
    }
    private fun preparing(g:GameView,st:Boolean){
        val split=standardSplit(g.lockedCount(),g.script().kind());val c=sectionCard();add(c,heading("Locked · ${g.lockedCount()} players",17),-2,5);add(c,distribution(split),58,7)
        if(st){val target=townId?:return;val grim=client!!.storytellerSnapshot(target,g.gameId());primary(c,action(if(grim.selectedBag().isEmpty())"Prepare bag" else "Edit selected bag","book-open",true){openNormalGrim(g)});add(c,View(h),7,0);add(c,action("Arrange seating","users",false){editSeatOrder(game())},48,7);add(c,action("Cancel game","x",false){cancelGame(g)},48,0)}
        else note(c,"The Storyteller is preparing the concealed tokens.")
        add(squareBody!!,c,-2,10);showSeats(g,false)
    }
    /** The draft contains public peer IDs only. Submit one revision-checked
     * permutation; changing order must never redistribute roles or claims. */
    final override fun editSeatOrder(g:GameView){
        if(!isST(g)||g.stage() !in listOf(Stage.LOCKED,Stage.DRAWING)||!currentLinkReady()||commandPending)return
        val target=townId?:return;val gameId=g.gameId();val prior=g.seats().map{it.peerId()}
        val publicSeats=g.seats().associateBy{it.peerId()}
        var draft=prior.toList()
        h.openBottom("Arrange seating",760){panel->
            note(panel,"Drag players into clockwise order, beginning with seat 1 at the top. Token claims and roles stay with their players.")
            val numbers=HashMap<String,TextView>();val rows=HashMap<String,LinearLayout>()
            fun refreshNumbers(){for((i,id) in draft.withIndex()){
                val key=id.toString();numbers[key]?.text=(i+1).toString()
                rows[key]?.contentDescription="Seat ${i+1}, ${publicSeats.getValue(id).displayName()}"
            }}
            val reorder=ReorderLayout(h,1,56,true,Consumer{ids->draft=ids.map(UUID::fromString);refreshNumbers()})
            reorder.tag="town-seat-order-list"
            for((i,id) in prior.withIndex()){
                val member=publicSeats.getValue(id);val key=id.toString()
                val row=h.row();row.gravity=Gravity.CENTER_VERTICAL;row.setPadding(h.dp(9f),0,h.dp(5f),0);row.background=h.bg(MainActivity.SURFACE,MainActivity.LINE,10f)
                val index=heading((i+1).toString(),17);index.gravity=Gravity.CENTER;index.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;index.background=h.bg(MainActivity.RAISED,MainActivity.LINE,99f);row.addView(index,h.lp(35,35));numbers[key]=index
                val name=label(member.displayName(),14,MainActivity.TEXT);name.maxLines=2;name.ellipsize=android.text.TextUtils.TruncateAt.END;row.addView(name,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(10f)})
                val handle=h.vectorButton("grip-vertical","Hold to reorder ${member.displayName()}"){};row.addView(handle,h.lp(48,48));rows[key]=row
                reorder.addTile(key,row,handle,true)
            }
            refreshNumbers();panel.addView(h.scroll(col().apply{addView(reorder,LinearLayout.LayoutParams(-1,-2))}),LinearLayout.LayoutParams(-1,0,1f))
            val buttons=h.row();h.weighted(buttons,action("Cancel","x",false,h::dismissUserSheet),3)
            h.weighted(buttons,action("Save order","check",true) save@{
                if(target!=townId||gameId!=selectedGame||commandPending||!currentLinkReady()){h.toast("Wait for Town synchronization");return@save}
                val fresh=selected().orElse(null)
                if(fresh==null||!isST(fresh)||fresh.stage() !in listOf(Stage.LOCKED,Stage.DRAWING)||fresh.seats().map{it.peerId()}.toSet()!=prior.toSet()){
                    h.toast("Players or game changed. Reopen seating to review.");return@save
                }
                val current=fresh.seats().map{it.peerId()}
                if(draft==current){h.dismissUserSheet();return@save}
                send(ReorderSeats(gameId,fresh.revision(),draft.toList())){h.dismissUserSheet();h.toast("Seat order saved")}
            },3);add(panel,buttons,52,0)
        }
    }
    private fun distribution(d:Distribution):LinearLayout{
        val r=h.row();val n=intArrayOf(d.townsfolk(),d.outsiders(),d.minions(),d.demons());val labels=arrayOf("Townsfolk","Outsiders","Minions","Demons")
        for(i in 0..3){val box=col();box.gravity=Gravity.CENTER;val tone=if(i==0)MainActivity.BLUE else if(i==1)MainActivity.TEAL else MainActivity.RED
            val value=heading(n[i].toString(),21);value.setTextColor(tone);value.gravity=Gravity.CENTER;add(box,value,27,0)
            val lab=label(labels[i],10,MainActivity.MUTED);h.fitLine(lab,9f,10f);lab.gravity=Gravity.CENTER;add(box,lab,21,0);r.addView(box,LinearLayout.LayoutParams(0,-2,1f))}
        return r
    }
    private fun prepareAndCreateTownGame(sender:TownClient,target:UUID,name:String,ref:ScriptRef){
        commandPending=true;renderBrowserScriptLogo(ref);val generation=nearbyGeneration
        val submit=Consumer<Int>{missing->
            if(sender!==nearby||target!=townId||generation!=nearbyGeneration){commandPending=false;return@Consumer}
            complete(sender.submitAsync(target,CreateGame(name,ref)),Consumer{r->
                commandPending=false
                if(target==townId&&sender===nearby){if(r is Receipt&&r.gameId()!=null)selectGame(r.gameId())else restoreSelection();h.closeSheet();if(route==2&&pages.peekLast()===squarePage)refreshSquare()else showSquare();if(missing>0)h.toast("Some character artwork is unavailable offline; names still work.")}
            },Runnable{commandPending=false})
        }
        if(sender !is BrowserGameHost){submit.accept(0);return}
        val local=script(ref);val copy=try{local?.let{JSONArray(it.toString())}}catch(_:Exception){commandPending=false;h.toast("Unable to prepare this script");return}
        val official=HashSet(h.data.official.keys);val app=h.applicationContext
        CompletableFuture.supplyAsync{TownPublicRoleArt.collect(app,copy,official)}.thenCompose{first->
            if(first.unavailable()==0)CompletableFuture.completedFuture(first)
            else{val ready=CompletableFuture<Void>();Handler(Looper.getMainLooper()).postDelayed({ready.complete(null)},5000);RoleArtwork.prewarmScript(h.data,copy).whenComplete{_,_->ready.complete(null)};ready.thenApplyAsync{TownPublicRoleArt.collect(app,copy,official)}}
        }.whenComplete{art,error->h.runOnUiThread done@{
            if(sender!==nearby||target!=townId||generation!=nearbyGeneration){commandPending=false;return@done}
            if(error!=null||art==null){commandPending=false;h.toast("Unable to prepare saved character artwork. Try again.");return@done}
            try{sender.preparePublicRoleArt(ref,art.images());submit.accept(art.unavailable())}catch(_:RuntimeException){commandPending=false;h.toast("Unable to prepare saved character artwork.")}
        }}
    }
    private fun savedScriptRole(ref:ScriptRef,id:String):GrimoireData.Role?{
        h.data.official[id]?.let{return it};val saved=script(ref)?:return null
        for(i in 0 until saved.length()){val raw=saved.optJSONObject(i);if(raw!=null&&id==raw.optString("id"))return GrimoireData.Role(raw)};return null
    }
    private fun roleArtForScript(ref:ScriptRef,id:String,label:String,team:Team?,size:Int):View=roleArt(savedScriptRole(ref,id),label,team,size)
    protected fun roleArt(id:String,label:String,team:Team?,size:Int):View{
        var r=h.data.role(id);if(r==null&&selected().isPresent)r=savedScriptRole(selected().get().script(),id);return roleArt(r,label,team,size)
    }
    private fun roleArt(role:GrimoireData.Role?,label:String,team:Team?,size:Int):View{
        if(role!=null){val art=ImageView(h);art.setImageBitmap(h.data.roleArtAt(role,if(team==Team.DEMON||team==Team.MINION)"evil" else "good",h.dp(size.toFloat())))
            if(art.drawable==null)RoleArtwork.watch(art,h.data,role);art.scaleType=ImageView.ScaleType.FIT_CENTER;(art.drawable as? BitmapDrawable)?.isFilterBitmap=true;ArtworkDesaturation.apply(art,h.data.grayscaleIcons);art.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;return art}
        val placeholder=heading(label.substring(0,minOf(1,label.length)),22);placeholder.gravity=Gravity.CENTER;placeholder.background=h.bg(MainActivity.RAISED,MainActivity.LINE,12f);return placeholder
    }
    private fun cancelGame(g:GameView){
        val target=townId?:return;val gameId=g.gameId()
        h.confirm("Cancel this game? Earlier saved games are retained."){
            if(target==townId&&gameId==selectedGame){
                val fresh=client!!.game(target,gameId).orElseThrow()
                send(CancelGame(fresh.gameId(),fresh.revision())){
                    if(linked()&&linkedGame==fresh.gameId()){suppressGrimSync=true;clearLink();h.data.resetGame();h.data.save();suppressGrimSync=false}
                    if(client===nearby){nearbyGame=null;selectedGame=null;squareSignature="";refreshSquare()}else{goBack();refreshChat(false)}
                }
            }
        }
    }
    private fun refreshMeetup(){squareSignature="";refreshSquare()}
    private fun pendingGuests(parent:LinearLayout,browser:BrowserGameHost,game:GameView?){
        val requests=browser.pendingGuests();if(requests.isEmpty())return;section(parent,"Waiting · ${requests.size}")
        val playing=game!=null&&game.stage()==Stage.PLAYING
        for(req in requests){
            val row=h.row();val whoBlock=col();whoBlock.gravity=Gravity.CENTER_VERTICAL
            val who=label(req.name,14,MainActivity.TEXT);h.fitLine(who,10f,14f);add(whoBlock,who,-2,1)
            val pair=label(req.pair,13,MainActivity.GOLD);pair.setSingleLine(true);pair.contentDescription="Pairing code ${req.pair}";add(whoBlock,pair,-2,0);row.addView(whoBlock,LinearLayout.LayoutParams(0,-2,1f))
            h.appendControl(row,h.vectorButton("check","Approve ${req.name}"){if(playing)chooseTraveller(browser,game!!,req)else browser.approve(req.id).whenComplete{_,e->h.runOnUiThread{refreshMeetup();if(e!=null)h.toast("Approval unavailable")}}},48,48,6)
            h.appendControl(row,h.vectorButton("x","Decline ${req.name}"){browser.deny(req.id).whenComplete{_,_->h.runOnUiThread(::refreshMeetup)}},48,48,6);add(parent,row,48,4)
        }
    }
    private fun meetupMembers(parent:LinearLayout,browser:BrowserGameHost,game:GameView?){
        val members=browser.meetupMembers();section(parent,"Town members · ${members.size}")
        val travellers=if(game!=null&&game.stage()==Stage.PLAYING)browser.travellerInfo(game.gameId()).associateBy{it.peerId()}else emptyMap()
        for(member in members){
            if(member.owner())continue;val row=h.row();val traveller=travellers[member.peerId()]
            val who=label(member.displayName()+(if(traveller!=null)" · ${traveller.character().name()}" else ""),13,MainActivity.TEXT);h.fitLine(who,10f,13f);row.addView(who,LinearLayout.LayoutParams(0,h.dp(48f),1f))
            if(game==null||game.stage()==Stage.JOINING||traveller!=null){
                val late=traveller!=null
                h.appendControl(row,h.vectorButton("x",if(late)"Remove Traveller ${member.displayName()}" else "Remove member ${member.displayName()}"){
                    h.confirm(if(late)"Remove this Traveller from this game? They stay in the town." else "Remove this member from the town?") confirm@{
                        if(commandPending||syncing||phasePending){h.toast("Wait for Town synchronization");return@confirm}
                        commandPending=true;suppressGrimSync=true
                        val future=if(late)browser.removeTraveller(game!!.gameId(),member.peerId())else browser.removeGuest(member.peerId())
                        future.whenComplete{_,e->h.runOnUiThread{
                            commandPending=false
                            if(e==null&&late&&linked()&&linkedGame==game!!.gameId()){h.data.players.removeIf{member.peerId().toString()==it.uid};h.data.clearBoardHistory();h.data.save()}
                            suppressGrimSync=false;refreshMeetup();if(e!=null)h.toast("Could not remove player")else onGrimSaved()
                        }}
                    }
                },48,48,6)
            };add(parent,row,48,2)
        }
    }
    private fun chooseTraveller(browser:BrowserGameHost,game:GameView,req:BrowserGameHost.GuestRequest){
        if(commandPending||syncing||phasePending){h.toast("Wait for Town synchronization");return}
        if(game.seats().size>=20){h.toast("The game is full");return}
        h.openBottom("Traveller · ${req.name}",580){p->
            val list=col();var evil=false;h.switchRow(list,"Is evil (Storyteller only)",false){evil=it};section(list,"Choose a Traveller")
            for(role in h.data.official.values){
                if(!role.team.equals("traveller",ignoreCase=true))continue
                add(list,h.roleLine(role){
                    h.confirm("Approve ${req.name} as ${role.name}?") confirm@{
                        if(commandPending||syncing||phasePending)return@confirm
                        commandPending=true;suppressGrimSync=true;val alignment=evil;val publicRole=PublicCharacter(role.id,role.name,role.team,role.ability)
                        browser.approveTraveller(req.id,game.gameId(),publicRole,alignment).whenComplete{_,e->h.runOnUiThread{
                            commandPending=false
                            if(e==null&&linked()&&linkedGame==game.gameId()){
                                val now=townId?.let{browser.game(it,game.gameId()).orElse(null)}
                                if(now!=null){val existing=h.data.players.mapTo(HashSet()){it.uid}
                                    for(info in browser.travellerInfo(game.gameId()))if(!existing.contains(info.peerId().toString())){
                                        val roleId=info.character().id()?:continue;val player=GrimoireData.Player(seatName(now,info.peerId()),roleId,roleId,info.evil());player.uid=info.peerId().toString();h.data.players.add(player)
                                    };h.data.clearBoardHistory();h.data.save()}
                            }
                            suppressGrimSync=false;if(e==null){h.closeSheet();h.toast("Traveller approved");onGrimSaved()}else h.toast("Traveller approval unavailable");refreshMeetup()
                        }}
                    }
                },56,4)
            };scroll(p,list)
        }
    }
    private fun playing(g:GameView,st:Boolean){
        val board=TownSquare(h,g);val diameter=minOf(h.dp(420f),h.resources.displayMetrics.widthPixels-h.dp(36f));val bp=LinearLayout.LayoutParams(diameter,diameter).apply{gravity=Gravity.CENTER_HORIZONTAL;bottomMargin=h.dp(10f)}
        squareBody!!.addView(board,bp);board.post{val parent=board.parent as? LinearLayout;if(parent!=null&&board.layoutParams===bp){val available=parent.width-parent.paddingLeft-parent.paddingRight;if(available>0&&available<bp.width){bp.width=available;bp.height=available;board.layoutParams=bp}}}
        if(st){val controls=sectionCard();controls.tag="town-stage-actions";primary(controls,action("Open grimoire","book-open",true){openNormalGrim(g)});val browser=client as? BrowserGameHost;if(browser!=null){add(controls,action("Invite players","scan-qr",false,::showNearbyQr),48,7);if(townWorkspaceWide()){val members=sectionCard();members.tag="town-participants";pendingGuests(members,browser,g);meetupMembers(members,browser,g);add(squareBody!!,members,-2,9)}
            else{pendingGuests(controls,browser,g);meetupMembers(controls,browser,g)}};add(squareBody!!,controls,-2,9)}
        showSeats(g,true)
    }
    private fun seatLine(s:SeatView,showState:Boolean):LinearLayout{
        val row=h.row();row.gravity=Gravity.CENTER_VERTICAL;row.setPadding(h.dp(5f),h.dp(4f),h.dp(8f),h.dp(4f));row.minimumHeight=h.touchSize();row.background=h.bg(MainActivity.SURFACE,0,9f)
        val chip=heading(if(s.displayName().isEmpty())"?" else s.displayName().substring(0,1).uppercase(Locale.ROOT),17);chip.gravity=Gravity.CENTER;chip.background=h.bg(MainActivity.RAISED,if(showState){if(s.alive())MainActivity.TEAL else MainActivity.RED}else MainActivity.LINE,99f);row.addView(chip,h.lp(38,38))
        val name=label(s.displayName(),14,MainActivity.TEXT);name.setMaxLines(2);name.ellipsize=android.text.TextUtils.TruncateAt.END;name.gravity=Gravity.CENTER_VERTICAL;row.addView(name,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(8f)})
        if(showState){val alive=label(if(s.alive())"Alive" else if(s.deadVoteAvailable())"Dead · vote" else "Dead",11,if(s.alive())MainActivity.TEAL else MainActivity.MUTED);h.fitLine(alive,9f,11f);row.addView(alive,h.lp(89,38))};return row
    }
    final override fun showSeats(g:GameView,state:Boolean){
        if(g.seats().isEmpty())return
        val c=sectionCard();c.tag="town-participants";section(c,"Clockwise seats");for(s in g.seats())add(c,seatLine(s,state),-2,4);add(squareBody!!,c,-2,10)
    }
    final override fun endGame(g:GameView){
        val target=townId?:return;val gameId=g.gameId();val sender=client?:return
        h.openBottom("End this game",390){l->
            note(l,if(LOCAL_ONLY)"Choose the outcome. Your Grimoire is saved on this phone. Reveal roles only if you want players to see them." else "Choose the outcome. The game is saved on this phone and shared to the selected Town when messaging is available.")
            var publish=false;h.switchRow(l,"Reveal finished Grimoire",false){publish=it}
            for(w in Winner.values()){
                val name=when(w){Winner.GOOD->"Good wins";Winner.EVIL->"Evil wins";else->"End without a winner"}
                add(l,action(name,null,w!=Winner.OTHER){
                    h.confirm(if(publish)"End game and publish all role assignments to this town?" else "End game and keep role assignments private?") confirm@{
                        if(commandPending||syncing||phasePending){h.toast("Wait for Town synchronization");return@confirm}
                        commandPending=true;syncing=true
                        syncNext(publish,Runnable{
                            syncing=false;val now=sender.game(target,gameId).orElseThrow()
                            complete(sender.submitAsync(target,FinishGame(now.gameId(),now.revision(),w,publish)),Consumer finished@{
                                commandPending=false
                                if(sender===nearby&&!saveNearbyArchives(sender,target)){h.toast("Completed game saved in the nearby session. Local history could not update; keep this table open.");h.closeSheet();squareSignature="";refreshSquare();return@finished}
                                if(linked()&&linkedGame==now.gameId()){suppressGrimSync=true;clearLink();if(!h.data.endActiveGame(h.data.canSaveAndEnd()))h.data.resetGame();h.data.save();suppressGrimSync=false}
                                h.closeSheet()
                                if(sender===nearby&&LOCAL_ONLY){nearbyGame=gameId;client=nearby;townId=target;selectedGame=gameId;route=2;h.currentHomeTab=TAB;h.showHome()}
                                else if(sender===nearby){nearbyGame=null;client=remote;townId=nearbySocialTown;selectedGame=null;route=if(client!=null&&townId!=null)1 else 0;h.currentHomeTab=TAB;h.showHome()}
                                else{townId=target;selectedGame=null;rememberSelection(target,null);route=1;h.currentHomeTab=TAB;h.showHome();refreshChat(false)}
                            },Runnable{commandPending=false})
                        },Runnable{syncing=false;commandPending=false},0)
                    }
                },48,7)
            }
        }
    }
    /** Only the public GameView; no role data. */
    private class TownSquare(val h:MainActivity,val g:GameView):View(h){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        init{background=h.bg(MainActivity.SURFACE,MainActivity.LINE,16f);contentDescription="Town square, ${g.seats().size} clockwise seats, "+(if(g.phase()==Phase.NIGHT)"night " else "day ")+g.cycle()+". Full seat names listed below."}
        override fun onDraw(c:Canvas){
            val w=width.toFloat();val hh=height.toFloat();val cx=w/2;val cy=hh/2;val n=g.seats().size;if(n==0)return
            val sin=Math.sin(Math.PI/n).toFloat();val margin=h.dp(if(n>12)15f else 24f);val maximum=(sin*(minOf(w,hh)/2-margin)-h.dp(3f))/(1+sin)
            val r=maxOf(h.dp(8f).toFloat(),minOf(h.dp(27f).toFloat(),maximum));val rx=maxOf(r,w/2-r-margin);val ry=maxOf(r,hh/2-r-margin)
            p.color=MainActivity.BG;p.alpha=130;c.drawOval(RectF(cx-rx*.74f,cy-ry*.72f,cx+rx*.74f,cy+ry*.72f),p);p.alpha=255;p.style=Paint.Style.STROKE;p.strokeWidth=h.dp(1f).toFloat();p.color=MainActivity.LINE;c.drawOval(RectF(cx-rx,cy-ry,cx+rx,cy+ry),p);p.style=Paint.Style.FILL
            p.color=MainActivity.GOLD;p.typeface=h.titleFont;p.textAlign=Paint.Align.CENTER;p.textSize=h.dp(24f).toFloat();c.drawText(if(g.phase()==Phase.NIGHT)"Night" else "Day",cx,cy-h.dp(6f),p);p.textSize=h.dp(18f).toFloat();p.color=MainActivity.MUTED;c.drawText(g.cycle().toString(),cx,cy+h.dp(19f),p)
            for(i in 0 until n){
                val s=g.seats()[i];val a=-Math.PI/2+2*Math.PI*i/n;val x=cx+Math.cos(a).toFloat()*rx;val y=cy+Math.sin(a).toFloat()*ry
                p.style=Paint.Style.FILL;p.color=MainActivity.RAISED;c.drawCircle(x,y,r,p);p.style=Paint.Style.STROKE;p.strokeWidth=h.dp(1.5f).toFloat();p.color=if(s.alive())MainActivity.TEAL else MainActivity.RED;c.drawCircle(x,y,r,p);p.style=Paint.Style.FILL
                p.color=MainActivity.TEXT;p.typeface=Typeface.DEFAULT_BOLD;p.textSize=maxOf(h.dp(10f).toFloat(),r*.76f)
                val initial=if(n>11)(i+1).toString()else if(s.displayName().startsWith("Demo player "))s.displayName().substring("Demo player ".length)else if(s.displayName().isEmpty())"?" else s.displayName().substring(0,1).uppercase(Locale.ROOT)
                c.drawText(initial,x,y-(p.ascent()+p.descent())/2,p);if(s.deadVoteAvailable()){p.color=MainActivity.GOLD;c.drawCircle(x+r*.77f,y-r*.77f,h.dp(3f).toFloat(),p)}
                if(n>11)continue;p.typeface=Typeface.DEFAULT;p.color=MainActivity.TEXT;p.textSize=h.dp(if(n>8)10f else 11f).toFloat()
                var name=if(s.displayName().startsWith("Demo player "))s.displayName().replace("Demo player ","Player ")else s.displayName();val full=name
                while(name.length>1&&p.measureText(name)>maxOf(h.dp(31f).toFloat(),r*2.3f))name=name.substring(0,name.length-1)
                if(name!=full&&name.length>1)name=name.substring(0,name.length-1)+"…";c.drawText(name,x,y+r+h.dp(12f),p)
            }
        }
    }
    companion object{
        private val PUBLIC_ID=Regex("[A-Za-z0-9_:-]{1,120}")
        private val PUBLIC_TEAMS=setOf("townsfolk","outsider","minion","demon","traveller","fabled","loric")
    }
}
