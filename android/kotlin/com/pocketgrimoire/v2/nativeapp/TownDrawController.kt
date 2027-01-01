package com.pocketgrimoire.v2.nativeapp

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.*
import android.view.animation.LinearInterpolator
import android.widget.*
import com.nocturne.towns.TownProtocol.*
import java.util.*
import java.util.function.Consumer

/**
 * Native numbered token tray and one-shot private reveal only. Actual authority
 * assignments never enter this controller; the targeted shown role is held in
 * ephemeral reveal/UI memory and disposed on timeout, close, route change,
 * background or invalid generation. No saved-state or public event path.
 */
internal abstract class TownDrawController(h:MainActivity):LinkedTownController(h) {
    @JvmField protected var squareBody:LinearLayout?=null
    private var claimedGame:UUID?=null
    private var preparedForGame:UUID?=null
    private val acknowledgedSlots=HashSet<UUID>()
    private var revealEpoch=0L
    private var remoteDrawTown:UUID?=null
    private var remoteDrawGame:UUID?=null
    private var drawDismissedGame:UUID?=null
    private var remoteDrawTitle:TextView?=null
    private var remoteDrawSubtitle:TextView?=null
    private var remoteDrawFooter:LinearLayout?=null
    private var remoteFooterSignature=""
    private var privateFlip:DrawFlipSurface?=null
    private var privateMotion:ValueAnimator?=null
    @JvmField protected var receivingPrivate=false
    @JvmField protected var closingDraw=false
    private val remoteTokenViews=LinkedHashMap<Int,MainActivity.ConcealedToken>()
    private val remoteDrawAccessibility=IdentityHashMap<View,Int>()
    private var securedBefore=false
    private val revealHandler=Handler(Looper.getMainLooper())
    private var revealTick:Runnable?=null
    private var revealDeadline=0L
    private var secureTitle:TextView?=null
    private val protectedAccessibility=IdentityHashMap<View,Int>()

    protected abstract fun selected():Optional<GameView>
    protected abstract fun send(cmd:Command,then:Runnable)
    protected abstract fun showSeats(g:GameView,state:Boolean)
    protected abstract fun editSeatOrder(g:GameView)
    protected abstract fun refreshChat(bottom:Boolean)
    protected fun resetDrawDismissal(){drawDismissedGame=null}
    protected fun acknowledgedFingerprint():Int=acknowledgedSlots.hashCode()

    final override fun cancelDrawSecrets(){
        revealEpoch++;preparedForGame=null;squareSignature="";receivingPrivate=false
        client?.clearVolatileReveal()
        val local=nearby;if(local!=null&&local!==client)local.clearVolatileReveal()
    }

    protected fun drawing(g:GameView,st:Boolean){
        val c=sectionCard();val drawn=g.lockedCount()-g.availableTokens().size
        add(c,heading("Draw tokens · $drawn/${g.lockedCount()}",17),-2,8)
        val own=ownSeat(g)
        if(st||own!=null){
            note(c,if(st)"Watch players draw in the shared token tray." else if(own!!.claimed())"Your draw is complete." else "Choose one concealed token in the shared tray.")
            primary(c,action("Open draw","book-open",true){drawDismissedGame=null;openRemoteDraw(g)})
        }else note(c,"You are not seated in this game.")
        add(squareBody!!,c,-2,10);showSeats(g,false)
        if((st||own!=null)&&g.gameId()!=drawDismissedGame)openRemoteDraw(g)
    }
    private fun openRemoteDraw(g:GameView){
        val root=h.root?:return
        if(townId!=remoteDrawTown||g.gameId()!=remoteDrawGame||remoteDrawOverlay==null){
            closeRemoteDraw(false);remoteDrawTown=townId;remoteDrawGame=g.gameId()
            val overlay=FrameLayout(h);remoteDrawOverlay=overlay;overlay.elevation=h.dp(24f).toFloat();overlay.isClickable=true;remoteDrawAccessibility.clear()
            for(i in 0 until root.childCount){val child=root.getChildAt(i);remoteDrawAccessibility[child]=child.importantForAccessibility;child.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS}
            root.addView(overlay,FrameLayout.LayoutParams(-1,-1))
            val body=h.drawScene(overlay);val top=h.row();top.gravity=Gravity.END;top.addView(h.grayscaleButton{},h.lp(48,48));add(body,top,48,3)
            val title=h.text("Draw your token",24f,0xfff5e8ce.toInt(),true);remoteDrawTitle=title;title.gravity=Gravity.CENTER;add(body,title,-2,14)
            val sub=h.text("",13f,0xffcfc7ba.toInt(),false);remoteDrawSubtitle=sub;sub.gravity=Gravity.CENTER;add(body,sub,-2,22)
            remoteTokenViews.clear();val tray=h.concealedDrawTray(g.lockedCount(),{true},{false},{source,number->pickRemoteToken(source,number)},remoteTokenViews,true);add(body,tray,-2,12)
            val footer=col();remoteDrawFooter=footer;add(body,footer,-2,0)
            if(!h.data.reduceMotion){overlay.alpha=.95f;overlay.animate().alpha(1f).setDuration(160).start()}
        };updateRemoteDraw(g)
    }
    final override fun closeRemoteDraw(user:Boolean){
        val overlay=remoteDrawOverlay?:return;if(closingDraw)return;closingDraw=true
        if(user)drawDismissedGame=remoteDrawGame
        remoteDrawOverlay=null;overlay.animate().cancel();(overlay.parent as? ViewGroup)?.removeView(overlay)
        remoteDrawAccessibility.forEach{(v,prior)->v.importantForAccessibility=prior};remoteDrawAccessibility.clear();remoteTokenViews.clear()
        remoteDrawTown=null;remoteDrawGame=null;remoteDrawTitle=null;remoteDrawSubtitle=null;remoteDrawFooter=null;remoteFooterSignature="";cancelDrawSecrets();closingDraw=false
    }
    protected fun updateRemoteDraw(g:GameView){
        if(remoteDrawOverlay==null||remoteDrawGame!=g.gameId())return
        val current=client?:return;val target=townId?:return;val title=remoteDrawTitle?:return;val sub=remoteDrawSubtitle?:return;val footer=remoteDrawFooter?:return
        val st=isST(g);val own=ownSeat(g)
        if(g.gameId()!=claimedGame){claimedGame=g.gameId();acknowledgedSlots.clear()}
        val mineComplete=own!=null&&(own.claimed()||acknowledgedSlots.isNotEmpty())
        val synced=currentLinkReady()&&current.isGameSynchronized(target,g.gameId());val secure=current.digitalRevealAvailable(target,g.gameId())
        val eligible=!st&&own!=null&&!mineComplete&&!commandPending&&synced&&secure&&foreground
        if(eligible&&!current.isVolatileRevealPrepared()&&g.gameId()!=preparedForGame){preparedForGame=g.gameId();current.prepareVolatileReveal()}
        val prepared=current.isVolatileRevealPrepared();val canPick=eligible&&prepared;val drawn=g.lockedCount()-g.availableTokens().size
        title.text=if(st){if(drawn==g.lockedCount())"Draw complete" else "Draw tokens"}else if(mineComplete)"Draw complete" else "Draw your token"
        sub.text="$drawn / ${g.lockedCount()} drawn"+if(synced)"" else " · waiting for Storyteller"
        for(slot in g.slots()){
            val token=remoteTokenViews[slot.number()]?:continue;val taken=slot.claimed()||acknowledgedSlots.contains(slot.tokenId())
            token.updateAvailability(!taken,canPick&&!taken);token.alpha=1f
            token.contentDescription="Token ${slot.number()}"+if(taken)" taken" else if(canPick)", choose concealed token" else if(eligible&&!prepared)", preparing private draw" else " available"
        }
        val footerKey="$st:$mineComplete:$synced:$secure:$commandPending:$eligible:$prepared:${g.availableTokens().isEmpty()}"
        if(footerKey==remoteFooterSignature)return
        remoteFooterSignature=footerKey;footer.removeAllViews()
        when{
            !synced->note(footer,"Waiting for the Storyteller. The last synchronized tokens are shown.")
            st->{
                val order=action("Arrange seating","users",false){editSeatOrder(game())}
                order.isEnabled=!commandPending;order.alpha=if(order.isEnabled)1f else .45f;primary(footer,order);add(footer,View(h),7,0)
                val all=g.availableTokens().isEmpty()
                val start=action("Start night one","moon-star",true){val fresh=game();send(StartGame(fresh.gameId(),fresh.revision())){closeRemoteDraw(false);openNormalGrim(game())}}
                start.isEnabled=all&&!commandPending;start.alpha=if(all&&!commandPending)1f else .45f;primary(footer,start);add(footer,View(h),7,0)
            }
            mineComplete->note(footer,"Wait for the Storyteller. Your role will not be shown again.")
            !secure->note(footer,"Nearby private token route is not ready. Ask the Storyteller to reconnect or deal in person.")
            commandPending->note(footer,"Claiming your token…")
            eligible&&!prepared->{
                note(footer,"Preparing private draw…")
                footer.postDelayed({
                    if(footer!==remoteDrawFooter||footerKey!=remoteFooterSignature||remoteDrawOverlay==null||client==null||client!!.isVolatileRevealPrepared()||!foreground||footer.findViewWithTag<View>("prepare-retry")!=null)return@postDelayed
                    val retry=action("Retry preparation","rotate-cw",false){preparedForGame=null;remoteFooterSignature="";updateRemoteDraw(game())};retry.tag="prepare-retry";primary(footer,retry)
                },3000)
            }
        }
        primary(footer,action("Return to town","chevron-left",false){closeRemoteDraw(true)})
    }
    private fun pickRemoteToken(source:View,number:Int){
        if(remoteDrawOverlay==null||commandPending||!foreground||!currentLinkReady())return
        val current=client?:return;val target=townId?:return;val g=game()
        if(!current.isVolatileRevealPrepared()||!current.digitalRevealAvailable(target,g.gameId())||!current.isGameSynchronized(target,g.gameId())){updateRemoteDraw(g);return}
        for(slot in g.slots())if(slot.number()==number&&!slot.claimed()){source.isEnabled=false;source.alpha=.72f;claim(g,slot.tokenId(),number,source);return}
    }
    private fun claim(g:GameView,id:UUID,number:Int,source:View){
        val sender=client?:return;val requestedTown=townId?:return
        if(commandPending||!foreground||!currentLinkReady()||!sender.isVolatileRevealPrepared()||!sender.digitalRevealAvailable(requestedTown,g.gameId())||!sender.isGameSynchronized(requestedTown,g.gameId())){updateRemoteDraw(g);return}
        preparedForGame=null;val tapped=SystemClock.elapsedRealtime();val epoch=revealEpoch
        val root=h.root?:return;val p=IntArray(2);val origin=IntArray(2);source.getLocationOnScreen(p);root.getLocationOnScreen(origin)
        val startX=p[0]-origin[0]+source.width/2f;val startY=p[1]-origin[1]+source.height/2f;val startSize=minOf(source.width,source.height).toFloat()
        val requestedGame=g.gameId();commandPending=true;receivingPrivate=true
        val request=sender.claimAsync(requestedTown,requestedGame,id);updateRemoteDraw(g)
        complete(request,Consumer{result->
            commandPending=false;val reveal=result.reveal().orElse(null);var idChars:CharArray?=null;var labelChars:CharArray?=null
            // Even an exception during public refresh must close the one-shot
            // receipt payload; no UI exception may leave it alive for replay.
            try{
                if(g.gameId()==result.receipt().gameId()&&requestedTown==townId&&requestedGame==selectedGame){claimedGame=g.gameId();acknowledgedSlots.add(result.receipt().tokenId())}
                if(requestedTown==townId&&requestedGame==selectedGame&&route==2){squareSignature="";refreshSquare();refreshChat(false)}
                if(reveal==null){h.toast("Your draw is recorded. Ask the Storyteller if the reveal was missed.");return@Consumer}
                val remaining=minOf(maxOf(0,tapped+EphemeralReveal.REVEAL_MILLIS-SystemClock.elapsedRealtime()),reveal.remainingMillis())
                if(remaining<=0||epoch!=revealEpoch||!foreground||requestedTown!=townId||requestedGame!=selectedGame||route!=2||remoteDrawOverlay==null){h.toast("Your draw is recorded. Ask the Storyteller for a private reminder.");return@Consumer}
                idChars=reveal.copyRoleId();labelChars=reveal.copyRoleLabel()
                val deadline=minOf(tapped+EphemeralReveal.REVEAL_MILLIS,SystemClock.elapsedRealtime()+reveal.remainingMillis())
                if(deadline>SystemClock.elapsedRealtime())showOneShot(String(idChars),String(labelChars),reveal.team(),g.script(),number,startX,startY,startSize,deadline)
            }finally{
                idChars?.fill('\u0000');labelChars?.fill('\u0000');reveal?.close();receivingPrivate=false
                if(secureOverlay==null){squareSignature="";refreshSquare()}
            }
        },Runnable{commandPending=false;receivingPrivate=false;if(requestedTown==townId&&requestedGame==selectedGame&&route==2){squareSignature="";refreshSquare()}})
    }
    private fun secureBase(title:String,oneShot:Boolean):LinearLayout?{
        val root=h.root?:return null
        if(secureOverlay!=null)closeSecure();securedBefore=h.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE!=0;h.applyPrivacyProtection()
        protectedAccessibility.clear()
        for(i in 0 until root.childCount){val v=root.getChildAt(i);protectedAccessibility[v]=v.importantForAccessibility;v.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS}
        val overlay=FrameLayout(h);overlay.background=if(oneShot)h.velvet()else h.gradFelt();overlay.isClickable=true;overlay.elevation=h.dp(32f).toFloat();root.addView(overlay,FrameLayout.LayoutParams(-1,-1));secureOverlay=overlay
        val p=col();p.setPadding(h.dp(12f),h.dp(8f),h.dp(12f),h.dp(12f));overlay.addView(p,FrameLayout.LayoutParams(-1,-1))
        val bar=h.row();val t=label(title,13,MainActivity.MUTED);secureTitle=t;h.fitLine(t,11f,13f);bar.addView(t,LinearLayout.LayoutParams(0,-2,1f));bar.addView(h.vectorButton("x",if(oneShot)"Dismiss role permanently" else "Close private view",::closeSecure),h.lp(48,48));add(p,bar,57,5);return p
    }
    private fun revealRole(id:String,name:String,team:Team,script:ScriptRef):GrimoireData.Role{
        h.data.official[id]?.let{return it}
        val character=script.roster().firstOrNull{it.id()==id}
        val raw=org.json.JSONObject();GrimoireData.put(raw,"id",id);GrimoireData.put(raw,"name",name)
        GrimoireData.put(raw,"team",character?.team()?:team.name.lowercase(Locale.ROOT));if(character!=null)GrimoireData.put(raw,"ability",character.ability())
        return GrimoireData.Role(raw)
    }
    private fun showOneShot(id:String,name:String,t:Team,script:ScriptRef,number:Int,startX:Float,startY:Float,startSize:Float,deadline:Long){
        val p=secureBase("One-time character reveal",true)?:return;revealDeadline=deadline;val role=revealRole(id,name,t,script);val stage=secureOverlay as FrameLayout
        val flip=DrawFlipSurface(h,number,role,startX,startY,startSize);privateFlip=flip;stage.addView(flip,0,FrameLayout.LayoutParams(-1,-1))
        val tokenSpacer=View(h);p.addView(tokenSpacer,LinearLayout.LayoutParams(-1,0,1f))
        val details=col();details.gravity=Gravity.CENTER_HORIZONTAL;details.setPadding(h.dp(12f),0,h.dp(12f),h.dp(6f))
        val title=h.titleRaw(role.name,24f);title.setTextColor(0xfff5e8ce.toInt());title.text=TravellerInk.text(role.name,role.team,false);title.gravity=Gravity.CENTER;add(details,title,-2,5)
        val ability=h.text(role.ability,15f,0xfff5e8ce.toInt(),false);ability.gravity=Gravity.CENTER;add(details,ability,-2,6)
        val below=h.scroll(details);below.isFillViewport=false;below.visibility=View.INVISIBLE;below.alpha=0f;below.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        p.addView(below,LinearLayout.LayoutParams(-1,maxOf(h.dp(96f),((h.root?.height?:0)*.24f).toInt())))
        p.addView(View(h),LinearLayout.LayoutParams(-1,0))
        val gap=p.getChildAt(p.childCount-1)
        val done=action("Hide now","check",true,::closeSecure);primary(p,done)
        p.setPadding(p.paddingLeft,p.paddingTop,p.paddingRight,h.dp(24f))
        val tick=object:Runnable{override fun run(){
            if(secureOverlay!==stage)return
            val left=revealDeadline-SystemClock.elapsedRealtime();if(left<=0){closeSecure();return}
            secureTitle?.text="One-time reveal · ${(left+999)/1000}s";revealHandler.postDelayed(this,minOf(100L,left))
        }};revealTick=tick;tick.run()
        stage.post{
            if(secureOverlay!==stage||SystemClock.elapsedRealtime()>=deadline)return@post
            val top=tokenSpacer.top.toFloat()
            val width=maxOf(1,p.width-p.paddingLeft-p.paddingRight)
            details.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
            val available=maxOf(1,stage.height-top.toInt()-done.height-p.paddingBottom-h.dp(16f))
            val roleH=minOf(details.measuredHeight,maxOf(1,available*45/100))
            below.layoutParams=LinearLayout.LayoutParams(-1,roleH)
            val tokenRegion=android.graphics.RectF(0f,top,stage.width.toFloat(),top+maxOf(1,available-roleH))
            flip.prepareRegion(tokenRegion)
            tokenSpacer.layoutParams=LinearLayout.LayoutParams(-1,maxOf(1,(flip.tokenBounds().bottom-top).toInt()+h.dp(4f)))
            gap.layoutParams=LinearLayout.LayoutParams(-1,0,1f)
            val finish=Runnable{
                if(secureOverlay===stage&&SystemClock.elapsedRealtime()<deadline){
                    flip.contentDescription="Revealed token $name";below.visibility=View.VISIBLE;below.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    if(h.data.reduceMotion)below.alpha=1f else below.animate().alpha(1f).setDuration(120).start();h.haptic()
                }
            }
            val duration=minOf(570L,maxOf(0,deadline-SystemClock.elapsedRealtime()-80))
            if(h.data.reduceMotion||duration<100){flip.progress=1f;flip.invalidate();finish.run();return@post}
            val motion=ValueAnimator.ofFloat(0f,1f);privateMotion=motion;motion.duration=duration;motion.interpolator=LinearInterpolator()
            motion.addUpdateListener{a->if(secureOverlay!==stage)a.cancel()else{flip.progress=a.animatedValue as Float;flip.invalidate()}}
            motion.addListener(object:AnimatorListenerAdapter(){var cancelled=false;override fun onAnimationCancel(a:Animator){cancelled=true};override fun onAnimationEnd(a:Animator){if(!cancelled)finish.run()}});motion.start()
        }
    }
    final override fun closeSecure(){
        val overlay=secureOverlay?:return
        privateMotion?.cancel();privateMotion=null;privateFlip?.disposeRasters();privateFlip=null;client?.clearVolatileReveal()
        revealTick?.let{revealHandler.removeCallbacks(it)};revealTick=null;revealDeadline=0;secureTitle=null;secureOverlay=null
        overlay.animate().cancel();(overlay as? ViewGroup)?.removeAllViews();(overlay.parent as? ViewGroup)?.removeView(overlay)
        protectedAccessibility.forEach{(v,prior)->v.importantForAccessibility=prior};protectedAccessibility.clear();h.applyPrivacyProtection()
        if(remoteDrawOverlay!=null)try{if(selected().map{it.stage()!=Stage.DRAWING}.orElse(true)){closeRemoteDraw(false);squareSignature="";refreshSquare()}}catch(_:RuntimeException){}
    }
}
