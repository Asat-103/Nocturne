package com.pocketgrimoire.v2.nativeapp

import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.MotionEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewParent
import android.widget.*
import java.util.Locale
import java.util.function.BiConsumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** Shared public role reference. Only explicit contextual actions can change game/draft state. */
internal object CharacterPanel {
    @JvmStatic fun show(h: MainActivity, role: GrimoireData.Role?) = show(h,role,null,null)
    @JvmStatic fun show(h: MainActivity, role: GrimoireData.Role?, actionLabel: String?, action: Runnable?) =
        show(h,role,actionLabel,action,null,null)
    @JvmStatic fun show(h: MainActivity, role: GrimoireData.Role?, actionLabel: String?, action: Runnable?,
                        changed: Runnable?, extras: BiConsumer<LinearLayout, ImageView>?) =
        show(h,role,actionLabel,action,changed,extras,null)
    @JvmStatic fun show(h: MainActivity, role: GrimoireData.Role?, actionLabel: String?, action: Runnable?,
                        changed: Runnable?, extras: BiConsumer<LinearLayout, ImageView>?, closed: Runnable?) {
        showUnified(h,role,actionLabel,action,changed,extras,closed,true)
    }
    private fun showUnified(h:MainActivity,role:GrimoireData.Role?,actionLabel:String?,action:Runnable?,
                            changed:Runnable?,extras:BiConsumer<LinearLayout,ImageView>?,closed:Runnable?,wiki:Boolean) {
        if(role==null)return
        h.openCharacterReference(720) { l ->
            if (closed != null) l.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) { closed.run() }
            })
            val surface = addPage(h,l,6)
            val page=surface.page
            render(h,role,page,surface.tabs,changed,extras,wiki=wiki,actionLabel=actionLabel)
            attachAction(h,l,actionLabel,action,Runnable(h::dismissUserSheet))
        }
    }
    @JvmStatic fun showInWindow(h: MainActivity,role: GrimoireData.Role?, actionLabel: String?,action: Runnable?) =
        showInWindow(h,role,actionLabel,action,true)
    @JvmStatic fun showInWindow(h: MainActivity,role: GrimoireData.Role?, actionLabel: String?,action: Runnable?,wiki: Boolean) {
        showUnified(h,role,actionLabel,action,null,null,null,wiki)
    }
    @JvmStatic fun renderInline(h: MainActivity,role: GrimoireData.Role?,container: LinearLayout,actionLabel: String?,
                                action: Runnable?,changed: Runnable?,extras: BiConsumer<LinearLayout,ImageView>?) {
        if(role==null)return
        val surface=addPage(h,container,9)
        val page=surface.page
        render(h,role,page,surface.tabs,changed,extras,true,actionLabel=actionLabel)
        if(action!=null && actionLabel!=null){
            val footer=h.row().apply { gravity=Gravity.END or Gravity.CENTER_VERTICAL }
            val buttonBox=h.vertical()
            val available=AdaptiveCataloguePane.width(container,h,h.dp(240))
            footer.addView(buttonBox,LinearLayout.LayoutParams(minOf(h.dp(220),maxOf(h.dp(48),available-h.dp(8))),-2))
            attachAction(h,buttonBox,actionLabel,action,Runnable {})
            h.add(container,footer,-1,-2,3)
        }
    }
    private data class ReferenceSurface(val page:LinearLayout,val tabs:LinearLayout)
    private fun addPage(h: MainActivity, container: LinearLayout, bottom: Int): ReferenceSurface {
        val tabs=h.vertical().apply{setPadding(h.dp(3),h.dp(3),h.dp(3),h.dp(3))}
        container.addView(tabs,LinearLayout.LayoutParams(-1,-2))
        val scroll=ScrollView(h).apply { clipToPadding=false; isVerticalScrollBarEnabled=false }
        val page=h.vertical().apply { setPadding(h.dp(3),0,h.dp(3),h.dp(bottom)) }
        scroll.addView(page,FrameLayout.LayoutParams(-1,-2))
        container.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        return ReferenceSurface(page,tabs)
    }
    private fun attachWiki(h: MainActivity,page: LinearLayout,role: GrimoireData.Role,actionLabel: String?,inline: Boolean=false):View? {
        val official=h.data.official[role.id] ?: return null
        if(actionLabel?.lowercase(Locale.ROOT)?.contains("wiki")==true)return null
        val button=h.pill("Open in Wiki",false){WikiUi.open(h,official.name)}
        IconGlyph.apply(button,"book-open",TEXT,19,true)
        h.add(page,button,if(inline||AdaptiveCataloguePane.tablet(h))minOf(h.dp(220),AdaptiveCataloguePane.width(page,h,h.dp(260))) else -1,48,10)
        return button
    }
    private fun attachAction(h: MainActivity,container: LinearLayout,label: String?,action: Runnable?,close: Runnable) {
        if(action==null||label.isNullOrEmpty())return
        val button=h.pill(label,true){close.run();action.run()}
        val glyph=when{label.startsWith("Remove")->"minus";label.startsWith("Read")->"book-open";else->"plus"}
        IconGlyph.apply(button,glyph,ON_ACCENT,19,true)
        if(AdaptiveCataloguePane.tablet(h)){val wrap=h.row().apply{gravity=Gravity.END};wrap.addView(button,LinearLayout.LayoutParams(minOf(h.dp(220),AdaptiveCataloguePane.width(container,h,h.dp(260))),ScriptTools.touch(h)));h.add(container,wrap,-1,-2,6)}else h.add(container,button,-1,52,8)
    }
    private fun render(h: MainActivity,role: GrimoireData.Role,page: LinearLayout,tabsHost:LinearLayout,changed: Runnable?,
                       extras: BiConsumer<LinearLayout,ImageView>?,inline: Boolean=false,wiki:Boolean=true,actionLabel:String?=null) {
        val official=h.data.official.containsKey(role.id)
        val overview=h.vertical();val tokenPage=h.vertical();val almanac=h.vertical()
        val overviewFlavour=h.vertical();val almanacFlavour=h.vertical();val almanacIndex=h.vertical()
        val almanacDetails=h.vertical();val almanacArticle=h.vertical()
        val favouritePainters=ArrayList<Runnable>()
        val facts=CharacterReferenceFacts.build(h.data,role)
        var openAlmanac: Runnable?=null
        val labels=if(official)arrayOf("Overview","Almanac","Token")else arrayOf("Overview","Token")
        val pages=if(official)arrayOf(overview,almanac,tokenPage)else arrayOf(overview,tokenPage)
        var selected=0
        var wikiButton:View?=null
        val tokenIndex=pages.lastIndex
        var generation=0
        val offsets=IntArray(labels.size)
        val tabs=AnimatedSegments(h,labels,null,0){index ->
            val scroll=page.parent as? ScrollView
            if(scroll!=null)offsets[selected]=scroll.scrollY
            selected=index
            val ticket=++generation
            for(i in labels.indices) pages[i].visibility=if(i==index)View.VISIBLE else View.GONE
            if(official&&index==1)openAlmanac?.run()
            wikiButton?.visibility=if(index==tokenIndex)View.GONE else View.VISIBLE
            if(index==tokenIndex&&tokenPage.childCount==0) addToken(h,role,tokenPage,facts.reminders,inline)
            if(scroll!=null){
                // Let the new visible page measure before restoring its own scroll offset.
                scroll.post{if(ticket==generation&&scroll.isAttachedToWindow)scroll.scrollTo(0,offsets[index])}
            }
            if(!inline)h.refitCharacterSheet(tabsHost)
        }
        if(AdaptiveCataloguePane.tablet(h)){val width=AdaptiveCataloguePane.width(tabsHost,h,h.dp(360));tabsHost.addView(tabs,LinearLayout.LayoutParams(minOf(width,h.dp(360)),ScriptTools.touch(h)).apply{gravity=Gravity.CENTER_HORIZONTAL;topMargin=h.dp(2)})}else h.add(tabsHost,tabs,-1,52,2)
        for(i in labels.indices){pages[i].visibility=if(i==0)View.VISIBLE else View.GONE;h.add(page,pages[i],-1,-2,4)}
        renderReference(h,role,facts,overview,overview,changed,extras,inline,overviewFlavour,false,favouritePainters)
        // The Wiki link remains available on reference tabs, but does not consume
        // the dedicated tactile token surface.
        if(wiki)wikiButton=attachWiki(h,page,role,actionLabel,inline)
        if(official){
            val quick=View(h).apply{visibility=View.GONE}
            val showArticle=OfficialAlmanacs.bind(h,role,almanacArticle,overviewFlavour,almanacFlavour,almanacIndex,quick)
            openAlmanac=Runnable {
                if(almanac.childCount==0){
                    renderReference(h,role,facts,almanac,almanacDetails,changed,extras,inline,almanacFlavour,true,favouritePainters)
                    h.add(almanac,almanacIndex,-1,-2,6)
                    h.add(almanac,almanacArticle,-1,-2,3)
                }
                showArticle.run()
            }
        }
    }
    private fun addToken(h:MainActivity,role:GrimoireData.Role,page:LinearLayout,reminders:Map<String,Int>,inline:Boolean){
        val token=GrimoireBoard.TokenView(h,h.data,role,if(role.evil())"evil" else "good",false,false,0)
        token.contentDescription=role.name+". "+role.ability
        token.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
        val square=FrameLayout(h).apply { tag="character-token-hit";clipChildren=false;clipToPadding=false }
        square.addView(token,FrameLayout.LayoutParams(-1,-1))
        // The hit plate never tilts: coordinates stay stable even when the visual
        // token rotates under the fingertip.
        tactileToken(h,token,square)
        val details=h.vertical()
        val short=h.resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE&&h.resources.configuration.screenHeightDp<500
        h.add(details,h.text(role.ability,if(short)14 else 15,TEXT,false).apply{
            gravity=Gravity.CENTER;setPadding(h.dp(8),h.dp(2),h.dp(8),h.dp(3))
        },-1,-2,0)
        if(reminders.isNotEmpty())compactTokenReminders(h,details,role,reminders,short)
        page.addView(TokenFitLayout(h,square,details,inline),LinearLayout.LayoutParams(-1,-2))
    }

    /** Measure the text and reminder tiles before sizing the hero. Reserve actual
     * surrounding chrome, rather than using a fixed fraction of screen height.
     * Tablet/landscape displays can place the reference alongside the token.
     * Very small sheets or exceptional reminder lists retain normal fallback scroll. */
    private class TokenFitLayout(val h:MainActivity,val square:View,val details:View,val inline:Boolean):ViewGroup(h){
        private var horizontal=false
        private val gap get()=h.dp(7)
        init{
            tag="character-token-fit"
            clipChildren=false;clipToPadding=false
            addView(square,LayoutParams(-2,-2));addView(details,LayoutParams(-1,-2))
        }
        private fun exact(n:Int)=MeasureSpec.makeMeasureSpec(maxOf(0,n),MeasureSpec.EXACTLY)
        private fun natural(v:View,width:Int){v.measure(exact(width),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED))}
        private fun availableHeight():Int{
            var overhead=0
            var child:View=this
            while(true){
                val parent=child.parent as? ViewGroup ?: break
                if(parent !is ScrollView&&parent !is LinearLayout)break
                val margins=child.layoutParams as? MarginLayoutParams
                overhead+=parent.paddingTop+parent.paddingBottom+(margins?.topMargin?:0)+(margins?.bottomMargin?:0)
                if(parent is ScrollView&&(inline||h.adaptiveGrim()&&h.docked())&&parent.height>0)
                    return maxOf(0,parent.height-overhead-h.dp(3))
                if(parent is LinearLayout&&parent.orientation==LinearLayout.VERTICAL){
                    for(i in 0 until parent.childCount){
                        val sibling=parent.getChildAt(i)
                        if(sibling===child||sibling.visibility==View.GONE)continue
                        val lp=sibling.layoutParams as? MarginLayoutParams
                        overhead+=maxOf(sibling.measuredHeight,maxOf(0,lp?.height?:0))+(lp?.topMargin?:0)+(lp?.bottomMargin?:0)
                    }
                }
                child=parent
            }
            val cap=if(inline)h.resources.displayMetrics.heightPixels-h.dp(140)
                else minOf(h.dp(720),h.maxSheetHeight(h.docked()))
            // Allow for the sheet to complete its first measurement or resize
            // animation; avoid chasing its current intermediate height.
            return maxOf(0,cap-overhead-h.dp(9))
        }
        override fun onMeasure(widthSpec:Int,heightSpec:Int){
            val w=if(MeasureSpec.getMode(widthSpec)==MeasureSpec.UNSPECIFIED)h.dp(320)else MeasureSpec.getSize(widthSpec)
            val budget=availableHeight()
            horizontal=w>=h.dp(520)||(w>=h.dp(340)&&h.resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE&&h.resources.configuration.screenHeightDp<500)
            val minSide=minOf(w,h.dp(if(horizontal)88 else 112))
            val maxSide=minOf(w,h.dp(360))
            val side=if(horizontal){
                val left=minOf(maxSide,maxOf(minSide,(w*.42f).toInt()))
                minOf(left,maxOf(minSide,budget))
            }else{
                natural(details,w)
                minOf(maxSide,maxOf(minSide,budget-details.measuredHeight-gap))
            }
            square.measure(exact(side),exact(side))
            natural(details,if(horizontal)maxOf(1,w-side-gap)else w)
            setMeasuredDimension(w,if(horizontal)maxOf(side,details.measuredHeight)else side+gap+details.measuredHeight)
        }
        override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
            val side=square.measuredWidth
            if(horizontal){
                val y=maxOf(0,(height-side)/2)
                square.layout(0,y,side,y+side)
                val dy=maxOf(0,(height-details.measuredHeight)/2)
                details.layout(side+gap,dy,width,dy+details.measuredHeight)
            }else{
                val x=(width-side)/2
                square.layout(x,0,x+side,side)
                details.layout(0,side+gap,width,side+gap+details.measuredHeight)
            }
        }
    }

    private fun compactTokenReminders(h:MainActivity,host:LinearLayout,role:GrimoireData.Role,reminders:Map<String,Int>,short:Boolean){
        val card=h.vertical().apply{
            tag="character-section:Reminder tokens";background=h.bg(SURFACE,LINE,12)
            setPadding(h.dp(7),h.dp(if(short)3 else 5),h.dp(7),h.dp(if(short)4 else 6))
        }
        val title=h.text("Reminder Tokens",13,GOLD,true).apply{gravity=Gravity.CENTER;includeFontPadding=false}
        h.add(card,title,-1,-2,0)
        val grid=TokenReminderGrid(h)
        reminders.forEach{(label,count)->
            val tile=h.vertical().apply{gravity=Gravity.CENTER_HORIZONTAL}
            val ref=GrimoireData.Reminder(label,role.id,0xffd9c89b.toInt())
            val chip=GrimoireBoard.Chip(h,h.data,ref,-1,-1,role).apply{
                isFocusable=false;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;tag="character-reminder-art"
            }
            val hit=FrameLayout(h).apply{clipChildren=false;clipToPadding=false}
            hit.addView(chip,FrameLayout.LayoutParams(-1,-1));tactileToken(h,chip,hit)
            val side=if(short)44 else 54
            tile.addView(hit,h.lp(side,side).apply{gravity=Gravity.CENTER_HORIZONTAL})
            h.add(tile,h.text(label+if(count>1)" x"+count else "",12,TEXT,false).apply{
                gravity=Gravity.CENTER;isSingleLine=false;maxLines=Int.MAX_VALUE;includeFontPadding=false
            },-1,-2,2)
            grid.addView(tile,ViewGroup.LayoutParams(-2,-2))
        }
        h.add(card,grid,-1,-2,4);h.add(host,card,-1,-2,5)
    }

    /** Wrap based on the measured width, including split/tablet inspectors. */
    private class TokenReminderGrid(val h:MainActivity):ViewGroup(h){
        private var cols=1
        private var tileWidth=1
        private val rowHeights=ArrayList<Int>()
        private val gap get()=h.dp(3)
        override fun onMeasure(widthSpec:Int,heightSpec:Int){
            val w=MeasureSpec.getSize(widthSpec)
            cols=minOf(childCount.coerceAtLeast(1),maxOf(1,minOf(5,w/maxOf(1,h.dp(74)))))
            tileWidth=maxOf(1,(w-(cols-1)*gap)/cols)
            rowHeights.clear()
            for(i in 0 until childCount){
                val v=getChildAt(i)
                v.measure(MeasureSpec.makeMeasureSpec(tileWidth,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED))
                val row=i/cols
                if(row==rowHeights.size)rowHeights.add(0)
                rowHeights[row]=maxOf(rowHeights[row],v.measuredHeight)
            }
            setMeasuredDimension(w,rowHeights.sum()+maxOf(0,rowHeights.size-1)*gap)
        }
        override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
            var y=0
            rowHeights.forEachIndexed{row,rowHeight->
                val count=minOf(cols,childCount-row*cols)
                var x=(width-(count*tileWidth+(count-1)*gap))/2
                for(i in 0 until count){
                    val v=getChildAt(row*cols+i);v.layout(x,y,x+tileWidth,y+v.measuredHeight);x+=tileWidth+gap
                }
                y+=rowHeight+gap
            }
        }
    }

    /** Local fingertip response, never a gameplay action. A gesture beginning
     * inside the stable hit plate is owned until UP/CANCEL, even in a scrollable
     * sheet. Drags started elsewhere can still scroll the reference normally. */
    private fun tactileToken(h:MainActivity,token:View,hit:View=token){
        token.cameraDistance=h.resources.displayMetrics.density*6000f
        var gestureParent:ViewParent?=null
        var activePointer=-1
        fun release(){
            gestureParent?.requestDisallowInterceptTouchEvent(false)
            gestureParent=null;activePointer=-1
        }
        fun rest(animate:Boolean){
            token.animate().cancel()
            if(animate)token.animate().rotationX(0f).rotationY(0f).scaleX(1f).scaleY(1f).setDuration(190)
                .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
            else{token.rotationX=0f;token.rotationY=0f;token.scaleX=1f;token.scaleY=1f}
        }
        fun tilt(event:MotionEvent,index:Int,first:Boolean){
            val x=(event.getX(index)/maxOf(1,hit.width)-.5f).coerceIn(-.5f,.5f)
            val y=(event.getY(index)/maxOf(1,hit.height)-.5f).coerceIn(-.5f,.5f)
            token.animate().cancel()
            if(first)token.animate().rotationX(-y*18f).rotationY(x*18f).scaleX(.975f).scaleY(.975f).setDuration(85).start()
            else{token.rotationX=-y*18f;token.rotationY=x*18f;token.scaleX=.975f;token.scaleY=.975f}
        }
        hit.setOnTouchListener{_,e->
            if(h.data.reduceMotion){release();rest(false);return@setOnTouchListener false}
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{
                    release();gestureParent=hit.parent;activePointer=e.getPointerId(0)
                    gestureParent?.requestDisallowInterceptTouchEvent(true);tilt(e,0,true);true
                }
                MotionEvent.ACTION_MOVE->{
                    val index=e.findPointerIndex(activePointer)
                    if(index>=0)tilt(e,index,false)
                    true
                }
                MotionEvent.ACTION_POINTER_UP->{
                    if(e.getPointerId(e.actionIndex)==activePointer){
                        val next=if(e.actionIndex==0)1 else 0
                        if(next<e.pointerCount){activePointer=e.getPointerId(next);tilt(e,next,false)}
                    }
                    true
                }
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{release();rest(true);true}
                else->true
            }
        }
        hit.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View)=Unit
            override fun onViewDetachedFromWindow(v:View){release();rest(false)}
        })
    }
    private fun renderReference(h:MainActivity,role:GrimoireData.Role,facts:CharacterReferenceFacts,page:LinearLayout,details:LinearLayout,
                                changed:Runnable?,extras:BiConsumer<LinearLayout,ImageView>?,inline:Boolean,flavour:LinearLayout,editorial:Boolean,
                                favouritePainters:MutableList<Runnable>){
        val hero=FrameLayout(h).apply {background=h.bg(SURFACE,LINE,14)}
        val estimated=h.sheetWidthEstimateDp()
        val compact=estimated<340
        val config=h.resources.configuration
        val inlineHorizontal=(inline&&AdaptiveCataloguePane.width(page,h,h.dp(440))>=h.dp(320))||(!inline&&estimated>=520)
        val shortLandscape=inlineHorizontal||(config.orientation==Configuration.ORIENTATION_LANDSCAPE&&config.screenHeightDp<500)
        val editorialShort=editorial&&config.screenHeightDp<500
        val referenceWidth=AdaptiveCataloguePane.width(page,h,h.dp(estimated))
        val editorialWide=editorial&&!editorialShort&&referenceWidth>=h.dp(520)
        val editorialHorizontal=editorial&&(editorialShort||referenceWidth>=h.dp(220))
        val size=when {
            editorial -> when{editorialShort||compact->44;editorialWide->56;else->52}
            inlineHorizontal -> if(AdaptiveCataloguePane.width(page,h,h.dp(440))>=h.dp(490))104 else 76
            shortLandscape -> Math.round(82/h.uiScale()).coerceIn(52,96)
            else -> (estimated-(if(compact)136 else 104)).coerceIn(104,156)
        }
        val edge=h.dp(size)
        val art=ImageView(h).apply{scaleType=ImageView.ScaleType.FIT_CENTER;contentDescription=role.name+" character icon";tag="character-panel-hero"}
        bindArt(h,role,art,edge)
        if(!shortLandscape&&!editorial)hero.addView(art,FrameLayout.LayoutParams(edge,edge,Gravity.CENTER))
        val favorite=h.vectorButton("material:favorite_border","",Runnable{})
        val touch=maxOf(h.dp(48),Math.round(48*h.resources.displayMetrics.density))
        val fp=FrameLayout.LayoutParams(touch,touch,Gravity.TOP or Gravity.RIGHT).apply{topMargin=h.dp(5);rightMargin=h.dp(5)}
        if(!editorial)hero.addView(favorite,fp)
        if(!shortLandscape&&!editorial)hero.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ ->
            val shift=maxOf(0,art.right+h.dp(4)-favorite.left).toFloat()
            art.translationX=-minOf(shift,maxOf(0,art.left-h.dp(4)).toFloat())
        }
        val paint=Runnable{
            val selected=FavoriteRoles.contains(h,role.id)
            favorite.isSelected=selected
            favorite.contentDescription=(if(selected)"Remove " else "Add ")+role.name+(if(selected)" from favourites" else " to favourites")
            IconGlyph.apply(favorite,if(selected)"material:favorite" else "material:favorite_border",if(selected)GOLD else TEXT,24,false)
            favorite.background=h.bg(if(selected)RAISED else PANEL,if(selected)GOLD else LINE,10)
        }
        favouritePainters.add(paint);paint.run()
        favorite.setOnClickListener{
            val selected=FavoriteRoles.contains(h,role.id)
            if(FavoriteRoles.set(h,role.id,!selected)){favouritePainters.forEach{it.run()};h.haptic();changed?.run()}else h.toast("Could not update favourites")
        }
        val team=facts.team;val edition=facts.edition
        val title=h.titleRaw(role.name,if(editorial){if(editorialShort||compact)19 else 21}else if(inlineHorizontal)22 else if(shortLandscape)21 else 24)
        title.setTextColor(teamColor(role));TravellerInk.name(title,role,role.name)
        if(!editorial&&shortLandscape&&!role.name.contains(" ")){
            title.isSingleLine=true;title.ellipsize=TextUtils.TruncateAt.END
            val originalSize=title.textSize
            title.addOnLayoutChangeListener{_,l,_,r,_,_,_,_,_->
                val width=r-l-title.compoundPaddingLeft-title.compoundPaddingRight-h.dp(2)
                if(width>0){val titlePaint=Paint(title.paint).apply{textSize=originalSize}
                    val fit=maxOf(originalSize*.60f,minOf(originalSize,originalSize*width/maxOf(1f,titlePaint.measureText(role.name))))
                    if(kotlin.math.abs(title.textSize-fit)>.15f)title.setTextSize(TypedValue.COMPLEX_UNIT_PX,fit)
                }
            }
        }
        val meta=h.text(team+"  ·  "+edition,if(shortLandscape)12 else 13,MUTED,false)
        val abilityText=h.text(role.ability,if(editorial)15 else if(inlineHorizontal)16 else if(shortLandscape)14 else 16,TEXT,false)
        if(editorial){
            hero.tag="character-almanac-lead";hero.background=h.bg(SURFACE,LINE,17)
            val lead=h.vertical().apply{setPadding(h.dp(8),h.dp(6),h.dp(8),h.dp(7))}
            
            val identity=(if(editorialHorizontal)h.row()else h.vertical()).apply{gravity=Gravity.CENTER_VERTICAL or Gravity.CENTER_HORIZONTAL}
            val artPlate=FrameLayout(h).apply{background=h.bg(PANEL,LINE,12);setPadding(h.dp(3),h.dp(3),h.dp(3),h.dp(3))}
            artPlate.addView(art,FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));identity.addView(artPlate,h.lp(size+6,size+6))
            val words=h.vertical();title.gravity=if(editorialHorizontal)Gravity.START else Gravity.CENTER
            title.maxLines=2
            title.ellipsize=TextUtils.TruncateAt.END
            val preferred=title.textSize
            title.addOnLayoutChangeListener{_,l,_,r,_,_,_,_,_->
                val available=r-l-title.compoundPaddingLeft-title.compoundPaddingRight-h.dp(1)
                if(available>0){
                    val measure=Paint(title.paint).apply{textSize=preferred}.measureText(role.name)
                    val oneLine=preferred*available/maxOf(1f,measure)
                    // Fit a single line only for modest shrink; otherwise preserve readability over two lines.
                    val fit=if(oneLine>=preferred*.86f)minOf(preferred,oneLine)else preferred
                    if(kotlin.math.abs(title.textSize-fit)>.15f)title.setTextSize(TypedValue.COMPLEX_UNIT_PX,fit)
                }
            }
            h.add(words,title,-1,-2,3)
            val compactMeta=h.text(team+" · "+edition,12,MUTED,false).apply{gravity=if(editorialHorizontal)Gravity.START else Gravity.CENTER};h.add(words,compactMeta,-1,-2,0)
            val wp=if(editorialHorizontal)LinearLayout.LayoutParams(0,-2,1f)else LinearLayout.LayoutParams(-1,-2)
            if(editorialHorizontal)wp.leftMargin=h.dp(7)else wp.topMargin=h.dp(5)
            identity.addView(words,wp)
            if(CornerStyles.normalized(h.data.cornerStyle)=="pill"){
                abilityText.setPadding(h.dp(8),h.dp(2),h.dp(8),h.dp(9))
            }else abilityText.setPadding(h.dp(4),0,h.dp(4),h.dp(3))
            if(editorialWide){val abilityColumn=h.vertical();val column=LinearLayout.LayoutParams(0,-2,1.25f).apply{leftMargin=h.dp(8)}
                identity.addView(abilityColumn,column);h.add(abilityColumn,abilityText,-1,-2,0)}
            identity.addView(favorite,h.lp(48,48).apply{if(editorialHorizontal)leftMargin=h.dp(3)else topMargin=h.dp(3)})
            h.add(lead,identity,-1,-2,0)
            if(!editorialWide)h.add(lead,abilityText,-1,-2,6)
            hero.addView(lead,FrameLayout.LayoutParams(-1,-2));h.add(page,hero,-1,-2,5)
            return
        }else if(shortLandscape){
            val heroRow=h.row().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(h.dp(9),h.dp(7),touch+h.dp(12),h.dp(7))}
            heroRow.addView(art,LinearLayout.LayoutParams(edge,edge))
            val words=h.vertical();title.gravity=Gravity.START;meta.gravity=Gravity.START
            h.add(words,title,-1,-2,2);h.add(words,meta,-1,-2,4);h.add(words,abilityText,-1,-2,0)
            heroRow.addView(words,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(10)})
            hero.addView(heroRow,0,FrameLayout.LayoutParams(-1,-2));h.add(page,hero,-1,-2,6)
        }else{
            h.add(page,hero,-1,size+16,3);title.gravity=Gravity.CENTER;h.add(page,title,-1,-2,6);meta.gravity=Gravity.CENTER;h.add(page,meta,-1,-2,8)
            val ability=h.card();h.add(ability,abilityText,-1,-2,0);h.add(page,ability,-1,-2,4)
        }
        if(!facts.homebrew)h.add(page,flavour,-1,-2,if(editorial)10 else 0)
        facts.setup?.let{section(h,details,"Setup adjustment","triangle-alert",it)}
        if((editorial||inlineHorizontal)&&AdaptiveCataloguePane.width(details,h,h.dp(440))>=h.dp(500)&&facts.firstNight!=null&&facts.otherNight!=null){
            val nights=h.row().apply{gravity=Gravity.TOP};val left=h.vertical();val right=h.vertical()
            nights.addView(left,LinearLayout.LayoutParams(0,-2,1f));nights.addView(right,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(10)})
            section(h,left,"First night","moon-star",facts.firstNight!!);section(h,right,"Other nights","moon",facts.otherNight!!);h.add(details,nights,-1,-2,0)
        }else{
            facts.firstNight?.let{section(h,details,"First night","moon-star",it)}
            facts.otherNight?.let{section(h,details,"Other nights","moon",it)}
        }
        if(facts.reminders.isNotEmpty())reminderSection(h,details,role,size,facts.reminders)
        if(facts.jinxes.isNotEmpty())jinxSection(h,details,facts.jinxes,facts.imported)
        if(facts.homebrew)provenance(h,details,role,facts.imported[role.id])
        extras?.accept(details,art)
    }
    private fun provenance(h:MainActivity,details:LinearLayout,role:GrimoireData.Role,entry:HomebrewCatalog.Entry?){
        val credit=entry?.creator()?:role.raw.optString("creator")
        val icon=entry?.iconCredit()?:role.raw.optString("icon_credit")
        val source=if(entry!=null){if(entry.verifiedWiki())entry.sourceUrl()else ""}else role.raw.optString("source_url")
        val provenance=sectionCard(h,details,"Homebrew · unofficial","info")
        if(credit.isNotEmpty())h.add(provenance,h.text((if(entry?.verifiedWiki()==true)"Creator: " else "Creator (provided): ")+credit,13,MUTED,false),-1,-2,4)
        else if(entry!=null&&entry.sourceNamespace().isNotEmpty())h.add(provenance,h.text("Wiki page: "+entry.sourceNamespace(),13,MUTED,false),-1,-2,4)
        if(icon.isNotEmpty())h.add(provenance,h.text("Icon: "+icon,13,MUTED,false),-1,-2,4)
        if(source.isNotEmpty()&&entry?.verifiedWiki()==true){
            val button=h.pill("Open Wiki source",false){h.openSite(source)}
            IconGlyph.apply(button,"external-link",TEXT,18,true);h.add(provenance,button,-1,48,5)
        }else h.add(provenance,h.text("Imported definition · source not verified",13,MUTED,false),-1,-2,4)
    }
    @JvmStatic fun bindArt(h:MainActivity,role:GrimoireData.Role,art:ImageView,edge:Int){
        val bitmap=h.data.roleArtAt(role,if(role.evil())"evil" else "good",edge)
        if(bitmap==null)art.setImageDrawable(IconGlyph.drawable(h,"user-round",teamColor(role),maxOf(32,edge/2)))else art.setImageBitmap(bitmap)
        (art.drawable as? BitmapDrawable)?.let{it.isFilterBitmap=true;it.setAntiAlias(true)}
        ArtworkDesaturation.apply(art,h.data.grayscaleIcons)
        if(bitmap==null)RoleArtwork.watch(art,h.data,role)else RoleArtwork.unbind(art)
    }
    private fun teamColor(role:GrimoireData.Role)=CharacterViewer.teamColor(role)
    private fun sectionCard(h:MainActivity,page:LinearLayout,label:String,glyph:String):LinearLayout {
        val card=h.vertical().apply{setPadding(h.dp(11),h.dp(10),h.dp(11),h.dp(10));background=h.bg(SURFACE,LINE,12);tag="character-section:"+label}
        val header=h.row().apply{gravity=Gravity.CENTER_VERTICAL}
        val icon=ImageView(h).apply{scaleType=ImageView.ScaleType.CENTER_INSIDE;setImageDrawable(IconGlyph.drawable(h,glyph,GOLD,21));importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
        header.addView(icon,h.lp(26,26));val heading=h.text(label,15,GOLD,true).apply{gravity=Gravity.CENTER_VERTICAL;includeFontPadding=false}
        header.addView(heading,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(6)})
        h.add(card,header,-1,-2,7);divide(h,card,7);h.add(page,card,-1,-2,10)
        return card
    }
    private fun divide(h:MainActivity,host:LinearLayout,margin:Int){h.add(host,View(h).apply{setBackgroundColor(LINE)},-1,1,margin)}
    private fun section(h:MainActivity,page:LinearLayout,label:String,glyph:String,text:String){
        val card=sectionCard(h,page,label,glyph)
        val copy=h.text(text,14,TEXT,false).apply{maxLines=Int.MAX_VALUE;isSingleLine=false}
        h.add(card,copy,-1,-2,0)
    }
    private fun reminderSection(h:MainActivity,page:LinearLayout,role:GrimoireData.Role,heroSize:Int,labels:Map<String,Int>,tactile:Boolean=false){
        if(labels.isEmpty())return
        val card=sectionCard(h,page,"Reminder tokens","circle-dot")
        val estimate=h.sheetWidthEstimateDp()
        val wide=AdaptiveCataloguePane.width(page,h,h.dp(320))>=h.dp(500)
        val cols=(if(wide)AdaptiveCataloguePane.width(page,h,h.dp(500))/h.dp(112)else (estimate-64)/104).coerceIn(2,if(wide)5 else 4)
        val chipSize=Math.round(heroSize*(25.5f/44.5f)).coerceIn(48,72)
        val names=labels.keys.toList();val rows=(names.size+cols-1)/cols;val base=names.size/rows;val extra=names.size%rows;val maxRow=base+if(extra>0)1 else 0
        var i=0
        for(line in 0 until rows){
            val rowCount=base+if(line<extra)1 else 0
            val row=h.row().apply{gravity=Gravity.TOP or Gravity.CENTER_HORIZONTAL}
            val spacer=(maxRow-rowCount)/2f
            if(spacer>0&&!wide)row.addView(View(h),LinearLayout.LayoutParams(0,1,spacer))
            for(j in 0 until rowCount){
                val tile=h.vertical().apply{gravity=Gravity.CENTER_HORIZONTAL}
                val tp=if(wide)LinearLayout.LayoutParams(h.dp(100),-2)else LinearLayout.LayoutParams(0,-2,1f)
                if(j>0)tp.leftMargin=h.dp(5)
                row.addView(tile,tp)
                val label=names[i++]
                val ref=GrimoireData.Reminder(label,role.id,0xffd9c89b.toInt())
                val chip=GrimoireBoard.Chip(h,h.data,ref,-1,-1,role).apply{
                    isFocusable=false;isClickable=false;isLongClickable=false;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;tag="character-reminder-art"}
                if(tactile)tactileToken(h,chip)
                tile.addView(chip,h.lp(chipSize,chipSize).apply{gravity=Gravity.CENTER_HORIZONTAL})
                val count=labels.getValue(label)
                val caption=h.text(label+if(count>1)" ×"+count else "",12,TEXT,false).apply{gravity=Gravity.CENTER;isSingleLine=false;maxLines=Int.MAX_VALUE;includeFontPadding=false}
                h.add(tile,caption,-1,-2,5)
            }
            if(spacer>0&&!wide)row.addView(View(h),LinearLayout.LayoutParams(0,1,spacer))
            h.add(card,row,-1,-2,if(line+1<rows)6 else 0)
        }
    }
    private fun jinxSection(h:MainActivity,page:LinearLayout,lines:Collection<CharacterReferenceFacts.Jinx>,imported:Map<String,HomebrewCatalog.Entry>){
        val card=sectionCard(h,page,"Jinxes","sparkles")
        lines.forEachIndexed{index,entry->
            if(index>0)divide(h,card,7)
            val target=h.data.official[entry.id]?:imported[entry.id]?.role()
            val name=target?.name?:entry.id
            val row=h.row().apply{gravity=Gravity.TOP;minimumHeight=maxOf(h.dp(54),Math.round(48*h.resources.displayMetrics.density))}
            val icon=ImageView(h).apply{scaleType=ImageView.ScaleType.FIT_CENTER;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;tag="character-jinx-art"}
            if(target!=null)bindArt(h,target,icon,h.dp(48))else icon.setImageDrawable(IconGlyph.drawable(h,"circle-help",MUTED,30))
            row.addView(icon,h.lp(48,48))
            val copy=h.vertical()
            val title=h.text(name,15,if(target==null)GOLD else teamColor(target),false).apply{typeface=AppTypography.bold(h,h.data.bodyFont);isSingleLine=false}
            target?.let{TravellerInk.name(title,it,name)}
            h.add(copy,title,-1,-2,3)
            val reason=h.text(entry.reason,14,TEXT,false).apply{isSingleLine=false;maxLines=Int.MAX_VALUE}
            h.add(copy,reason,-1,-2,0)
            row.addView(copy,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(8)})
            if(target!=null){row.contentDescription="Read "+name+" character; Jinx: "+entry.reason;row.isFocusable=true;row.isClickable=true;row.setOnClickListener{showInWindow(h,target,null,null)};h.pressFeedback(row)}
            h.add(card,row,-1,-2,7)
        }
    }
}

// Preserve Java's exact widening conversion when calling shared density/typography helpers.
private fun MainActivity.dp(value:Int)=dp(value.toFloat())
private fun MainActivity.text(value:String,size:Int,color:Int,bold:Boolean)=text(value,size.toFloat(),color,bold)
private fun MainActivity.title(value:String,size:Int)=title(value,size.toFloat())
private fun MainActivity.bg(fill:Int,stroke:Int,corner:Int)=bg(fill,stroke,corner.toFloat())
