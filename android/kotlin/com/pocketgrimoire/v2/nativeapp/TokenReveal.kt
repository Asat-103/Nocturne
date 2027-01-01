package com.pocketgrimoire.v2.nativeapp

import android.content.res.Configuration
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Player-facing renderer. Only a single explicitly selected Role crosses this
 * boundary; a Player's private actual-role metadata never reaches a TokenView. */
internal object TokenReveal {
    private fun px(h:MainActivity,n:Int):Int=h.dp(n.toFloat())
    private const val IVORY = 0xfff4e4bc.toInt()
    @JvmStatic fun singleTokenTarget(xdpi: Float, ydpi: Float, density: Float, w: Int, ht: Int): Int {
        val good = xdpi.isFinite() && ydpi.isFinite() && xdpi in 110f..680f && ydpi in 110f..680f &&
            abs(xdpi-ydpi) <= max(xdpi,ydpi)*.18f
        val dpi = if (good) (xdpi+ydpi)*.5f else max(1f,density)*160f
        val physical = Math.round(45f/25.4f*dpi/.89f)
        val target = max(Math.round(112*density),physical)
        return max(1,min(target,min((w*.89f).toInt(),(ht*.68f).toInt())))
    }
    @JvmStatic fun infoRows(heightDp: Int, landscape: Boolean): Int =
        if (landscape) when { heightDp<=400 -> 2; heightDp<=510 -> 3; else -> 4 }
        else if (heightDp>=520) 5 else max(2,min(4,(heightDp-150)/50))

    private fun tokenSize(h: MainActivity): Int {
        val m=h.resources.displayMetrics
        val pane=AdaptiveTransient.pane(AdaptiveWindow.of(h))
        return singleTokenTarget(m.xdpi,m.ydpi,m.density,pane.width(),pane.height())
    }
    private fun attachedTokenSize(h: MainActivity,count:Int,room:Int): Int {
        val available=max(px(h,72),room)
        if (count<=1) return min(available,tokenSize(h))
        val pair=max(1,(available-px(h,6))/2)
        return min(pair,min(tokenSize(h),px(h,if(h.landscape())166 else 218)))
    }
    private fun controls(h:MainActivity,toggle:Runnable?,infoVisible:Boolean,closeLabel:String,close:Runnable):LinearLayout {
        val row=h.row()
        row.gravity=Gravity.CENTER
        row.setPadding(px(h,4),px(h,3),px(h,4),px(h,3))
        val target=max(px(h,48),h.touchSize())
        if(toggle!=null){
            val info=h.vectorButton("info",if(infoVisible) "Hide character ability" else "Show character ability",toggle)
            info.background=h.bg(if(infoVisible)MainActivity.GOLD else MainActivity.RAISED,MainActivity.LINE,10f)
            if(infoVisible)IconGlyph.apply(info,"info",MainActivity.ON_ACCENT,24,false)
            row.addView(info,LinearLayout.LayoutParams(target,target))
        }
        val end=h.vectorButton("x",closeLabel,close)
        val lp=LinearLayout.LayoutParams(target,target)
        if(toggle!=null)lp.leftMargin=px(h,8)
        row.addView(end,lp)
        return row
    }
    private fun openPrivate(h: MainActivity, fill:(LinearLayout,Runnable)->Unit) {
        h.showPrivateOverlay { overlay,close ->
            overlay.background=h.gradFelt()
            overlay.setOnClickListener { close.run() }
            val base=h.vertical()
            base.setPadding(px(h,8),px(h,4),px(h,8),px(h,8))
            base.setOnClickListener { close.run() }
            val window=AdaptiveWindow.of(h)
            val pane=AdaptiveTransient.pane(window)
            if(pane==window.fullBounds())overlay.addView(base,FrameLayout.LayoutParams(-1,-1))
            else overlay.addView(base,FrameLayout.LayoutParams(pane.width(),pane.height(),Gravity.TOP or Gravity.LEFT).apply{leftMargin=pane.left;topMargin=pane.top})
            fill(base,close)
        }
    }
    private fun playerToken(h:MainActivity,d:GrimoireData,role:GrimoireData.Role):GrimoireBoard.TokenView =
        GrimoireBoard.TokenView(h,d,role,if(role.team=="traveller")"neutral" else if(role.evil())"evil" else "good",false,false,0).apply {
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
    @JvmStatic fun role(h:MainActivity,d:GrimoireData,role:GrimoireData.Role,closeLabel:String) {
        openPrivate(h){base,close -> renderRole(h,d,role,base,closeLabel,close)}
    }
    @JvmStatic fun showPlayer(h:MainActivity,d:GrimoireData,p:GrimoireData.Player?) {
        if (p!=null) d.displayRole(p)?.let { role(h,d,it,"Return to grimoire") }
    }
    private fun renderRole(h:MainActivity,d:GrimoireData,r:GrimoireData.Role,base:LinearLayout,closeLabel:String,close:Runnable) {
        base.gravity=Gravity.CENTER_HORIZONTAL
        val above=View(h)
        above.setOnClickListener { close.run() }
        base.addView(above,LinearLayout.LayoutParams(-1,0,1f))
        val size=tokenSize(h)
        val token=playerToken(h,d,r)
        token.contentDescription=r.name
        token.isClickable=true
        token.setOnClickListener {}
        token.setOnTouchListener { v,e ->
            if(e.actionMasked==MotionEvent.ACTION_UP){
                val dx=e.x-v.width/2f
                val dy=e.y-v.height/2f
                if(Math.hypot(dx.toDouble(),dy.toDouble())>min(v.width,v.height)*.445f){
                    close.run()
                    return@setOnTouchListener true
                }
            }
            false
        }
        base.addView(token,LinearLayout.LayoutParams(size,size).apply{gravity=Gravity.CENTER_HORIZONTAL})
        val bar=FrameLayout(h)
        h.add(base,bar,-1,-2,4)
        var expanded=false
        lateinit var update:()->Unit
        val toggle=Runnable{
            expanded=!expanded
            token.setAbilityExpanded(expanded)
            h.haptic()
            update()
        }
        update={
            bar.removeAllViews()
            bar.addView(controls(h,toggle,expanded,closeLabel,close),FrameLayout.LayoutParams(-1,-2))
        }
        update()
        val below=View(h)
        below.setOnClickListener { close.run() }
        base.addView(below,LinearLayout.LayoutParams(-1,0,1f))
        base.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ ->
            val ctl=bar.height+px(h,4)
            val space=max(0,base.height-base.paddingTop-base.paddingBottom-size-ctl)
            if(space>0){
                val desired=max(.5f,min(.89f,.5f+ctl/(2f*space)))
                val a=above.layoutParams as LinearLayout.LayoutParams
                val z=below.layoutParams as LinearLayout.LayoutParams
                if(abs(a.weight-desired)>.01f){a.weight=desired;z.weight=1f-desired;above.layoutParams=a;below.layoutParams=z}
            }
        }
    }
    @JvmStatic fun present(h:MainActivity,d:GrimoireData,front:String,back:String,ids:List<String>,customColor:Int)=
        present(h,d,front,back,ids,customColor,"auto","auto")
    @JvmStatic fun present(h:MainActivity,d:GrimoireData,front:String,back:String,ids:List<String>,customColor:Int,frontArtwork:String,backArtwork:String) {
        val roles=ids.mapNotNull { d.role(it) }
        if(front.isEmpty()&&back.isEmpty()&&roles.size==1){
            role(h,d,roles[0],"Return to grimoire")
            return
        }
        openPrivate(h){base,close ->
            val scroll=ScrollView(h)
            scroll.isFillViewport=true
            scroll.isVerticalScrollBarEnabled=false
            val panel=h.vertical()
            panel.gravity=Gravity.CENTER
            panel.setPadding(px(h,4),px(h,6),px(h,4),px(h,10))
            panel.setOnClickListener { close.run() }
            scroll.addView(panel,FrameLayout.LayoutParams(-1,-2))
            base.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
            var reverse=false
            var flipping=false
            var face:LinearLayout?=null
            var update:()->Unit={}
            val safe=AdaptiveTransient.pane(AdaptiveWindow.of(h))
            val available=max(1,safe.width()-px(h,32))
            val side=safe.width()>=px(h,500)&&safe.width()>safe.height()&&roles.isNotEmpty()&&(front.isNotEmpty()||back.isNotEmpty())
            val cardSide=if(side)min(px(h,300),(available*.44f).toInt()) else 0
            val composition=if(side)h.row() else panel
            if(side){
                composition.gravity=Gravity.CENTER
                composition.setOnClickListener { close.run() }
                h.add(panel,composition,-1,-2,0)
            }
            if(front.isNotEmpty()||back.isNotEmpty()){
                val only=roles.isEmpty()
                // Physical information cards use a 9:16 silhouette when shown alone.
                // Bound width against the available safe height so short landscape
                // views still leave generous access to flip/close controls.
                val cardW=if(side)cardSide else if(only)
                    max(px(h,100),minOf(safe.width()-px(h,26),px(h,320),((safe.height()-px(h,100))*9f/16f).toInt()))
                else max(px(h,100),min(safe.width()-px(h,26),px(h,410)))
                val horizontal=px(h,if(only)18 else 16)
                val top=px(h,if(only)12 else 18)
                val bottom=px(h,if(only)16 else 14)
                val artHeight=if(only)max(px(h,60),(cardW*.62f).toInt()) else px(h,if(side)104 else 100)
                val card=h.vertical()
                card.gravity=Gravity.CENTER
                card.tag="info-reveal-card"
                card.setPadding(horizontal,top,horizontal,bottom)
                card.isClickable=true
                face=card
                val art=InfoArtworkView(h);art.tag="info-reveal-artwork"
                card.addView(art,LinearLayout.LayoutParams(-1,artHeight).apply{bottomMargin=px(h,if(only)8 else 4)})
                val text=h.text("",20f,IVORY,false)
                text.gravity=Gravity.CENTER
                text.typeface=TokenStudio.infoTypeface(h)
                text.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                h.add(card,text,-1,-2,0)
                val bind:(String,String)->Unit={phrase,symbol ->
                    var tint=if(customColor!=0)customColor else TokenStudio.infoColor(phrase)
                    if(tint==0)tint=0xff403346.toInt()
                    card.background=TokenStudio.physicalCard(h,tint,false,phrase,true,"none",back.isNotEmpty())
                    val curated=InfoEngraving.normalizeChoice(symbol)
                    art.bind(phrase,curated);art.visibility=if(curated=="none")View.GONE else View.VISIBLE
                    card.contentDescription=InfoTextStyle.plain(phrase)
                    val sp=when{
                        phrase.length<=26->if(only)35 else 30
                        phrase.length<=48->if(only)30 else 26
                        phrase.length<=90->24
                        else->20
                    }
                    text.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(h,sp).toFloat())
                    text.text=TokenStudio.infoWords(h,phrase,TokenStudio.UPSTREAM_MESSAGES.contains(phrase))
                }
                var required=if(only)kotlin.math.ceil(cardW*16f/9f).toInt() else px(h,104)
                for((faceText,symbol) in arrayOf(front to frontArtwork,back to backArtwork))if(faceText.isNotEmpty()){
                    bind(faceText,symbol)
                    text.measure(View.MeasureSpec.makeMeasureSpec(max(1,cardW-horizontal*2),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
                    required=max(required,text.measuredHeight+top+bottom+if(InfoEngraving.normalizeChoice(symbol)=="none")0 else artHeight+px(h,if(only)8 else 4))
                }
                card.minimumHeight=required
                bind(front,frontArtwork)
                val cp=LinearLayout.LayoutParams(cardW,-2)
                cp.gravity=if(side)Gravity.CENTER_VERTICAL else Gravity.CENTER_HORIZONTAL
                if(side)cp.rightMargin=px(h,8) else cp.bottomMargin=px(h,if(roles.isEmpty())5 else 12)
                composition.addView(card,cp)
                update={bind(if(reverse)back else front,if(reverse)backArtwork else frontArtwork)}
            }
            val tokenHost=if(side)h.vertical() else panel
            if(side){
                tokenHost.gravity=Gravity.CENTER
                tokenHost.setOnClickListener { close.run() }
                composition.addView(tokenHost,LinearLayout.LayoutParams(0,-2,1f))
            }
            val size=attachedTokenSize(h,roles.size,if(side)available-cardSide-px(h,8) else available)
            for(i in roles.indices step 2){
                val row=h.row()
                row.gravity=Gravity.CENTER
                row.setOnClickListener { close.run() }
                for(j in i until min(roles.size,i+2)){
                    val r=roles[j]
                    val token=playerToken(h,d,r)
                    token.contentDescription=r.name+", show character"
                    token.setOnClickListener { h.haptic();role(h,d,r,"Return to information") }
                    val lp=LinearLayout.LayoutParams(size,size)
                    if(j>i)lp.leftMargin=px(h,6)
                    row.addView(token,lp)
                }
                h.add(tokenHost,row,-1,-2,5)
            }
            val flipFace=update
            val bar=h.row()
            bar.gravity=Gravity.CENTER
            if(back.isNotEmpty()){
                val flip=h.vectorButton("rotate-cw","Flip info token",Runnable{
                    if(flipping)return@Runnable
                    h.haptic()
                    val card=face
                    if(d.reduceMotion||card==null){reverse=!reverse;flipFace();return@Runnable}
                    flipping=true
                    card.animate().scaleX(.012f).setDuration(170).setInterpolator(AccelerateDecelerateInterpolator()).withEndAction{
                        if(!base.isAttachedToWindow){flipping=false;return@withEndAction}
                        reverse=!reverse
                        flipFace()
                        card.animate().scaleX(1f).setDuration(170).setInterpolator(AccelerateDecelerateInterpolator()).withEndAction{flipping=false}.start()
                    }.start()
                })
                bar.addView(flip,h.lp(48,48))
            }
            bar.addView(controls(h,null,false,"Return to grimoire",close),LinearLayout.LayoutParams(-2,-2))
            h.add(base,bar,-1,-2,0)
        }
    }
}
