package com.pocketgrimoire.v2.nativeapp

import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.nocturne.session.Session
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.BG
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/**
 * The Android native Home page. Geometry is intentionally the V8.5.17 reference:
 * one collapsible wordmark on compact screens, a separate desk/library on wide
 * screens. This migration does not redesign familiar controls.
 */
internal class GameDesk(private val h: MainActivity,private val geometry: AdaptiveWindow) {
    private val session=with(h.data) {
        Session(hasActiveSession(),drawActive,players.size,alive(),day,phase=="night",
            archives.length(),canArchiveCurrent(),recoveryBlocked(),h.townUi?.linked()==true)
    }

    fun mount(bounds:FrameLayout.LayoutParams) {
        if(h.adaptiveHomeDesk(geometry)) wide(bounds) else if(geometry.workspace()&&geometry.separatingHinge()==null) portraitTablet(bounds) else compact(bounds)
    }
    private fun releaseBadge():TextView=with(h){
        val name=try{packageManager.getPackageInfo(packageName,0).versionName.orEmpty()}catch(_:Exception){""}
        val stage=when{ name.contains("beta",true)->"Beta";name.contains("alpha",true)||name.isEmpty()->"Alpha";else->"" }
        text(stage,10f,GOLD,false).apply{tag="release-stage-chip";gravity=Gravity.CENTER;includeFontPadding=false;setPadding(dp(7f),0,dp(7f),0);background=bg(PANEL,GOLD,7f);visibility=if(stage.isEmpty())View.GONE else View.VISIBLE;contentDescription="$stage release"}
    }
    private fun addAction(parent:LinearLayout,v:View,width:Int,heightDp:Int,margin:Int,physical:Boolean) = with(h) {
        parent.addView(v,lp(width,heightDp).apply {
            this.height=if(physical)maxOf(touchSize(),Math.round(heightDp*resources.displayMetrics.density)) else maxOf(touchSize(),dp(heightDp.toFloat()))
            bottomMargin=dp(margin.toFloat())
        })
    }

    private fun compact(bounds:FrameLayout.LayoutParams)=with(h) {
        val shell=vertical().apply {
            setPadding(0,0,0,0);clipChildren=false;clipToPadding=false
        }
        (root ?: return@with).addView(shell,bounds)
        val shortScreen=resources.configuration.screenHeightDp<500
        val heroHeight=dp(if(shortScreen)104f else 142f)
        val header=FrameLayout(h).apply {
            tag="stationary-home-header";clipChildren=false;clipToPadding=false;elevation=dp(3f).toFloat()
        }
        val headerPlate=ColorDrawable(BG).apply{alpha=0}
        header.background=headerPlate
        add(shell,header,-1,64,2)
        val word=NocturneWordmark(h).apply {
            tag="home-wordmark"
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        header.addView(word,FrameLayout.LayoutParams(-1,heroHeight,Gravity.TOP or Gravity.START).apply{
            setMargins(dp(14f),0,dp(14f),0)
        })
        val settings=sharedSettingsButton()
        val control=maxOf(dp(48f),touchSize())
        header.addView(settings,FrameLayout.LayoutParams(control,control,Gravity.END or Gravity.CENTER_VERTICAL).apply{rightMargin=dp(14f)})
        settings.elevation=dp(4f).toFloat()
        val stage=releaseBadge();val stageW=dp(46f);val stageH=dp(19f)
        header.addView(stage,FrameLayout.LayoutParams(stageW,stageH,Gravity.TOP or Gravity.LEFT));stage.elevation=dp(4f).toFloat()

        val base=vertical().apply{setPadding(dp(14f),dp(4f),dp(14f),dp(16f))}
        val homeScroll=HeroScrollView(h,Math.round(maxOf(dp(56f).toFloat(),heroHeight*.82f))).apply {
            isVerticalScrollBarEnabled=false
            overScrollMode=View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(base,FrameLayout.LayoutParams(-1,-2))
            isFillViewport=false;clipChildren=true;clipToPadding=true
        }
        shell.addView(homeScroll,LinearLayout.LayoutParams(-1,0,1f))
        val heroSlot=View(h).apply{importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
        base.addView(heroSlot,LinearLayout.LayoutParams(-1,heroHeight+stageH+dp(5f)))
        val subtitle=text("An Unofficial Grimoire App",13f,MUTED,false).apply{gravity=Gravity.CENTER}
        add(base,subtitle,-1,-2,18)
        if(session.active) add(base,homeResumeCard(),-1,84,10)
        val primary=pill(if(session.active)"Start New" else "New game",true){startSetup()}
        addAction(base,primary,-1,56,13,false)
        sectionLine(base,"Scripts","book-open",7);renderHomeScripts(base)

        // Exactly one drawing surface moves and scales, rather than crossfading a
        // second wordmark or shrinking the surrounding page.
        val update=Runnable {
            if(word.width!=0&&heroSlot.height!=0) {
                val y=maxOf(0,homeScroll.scrollY).toFloat()
                val finish=maxOf(dp(56f).toFloat(),heroHeight*.82f)
                var f=(y/finish).coerceIn(0f,1f)
                if(data.reduceMotion)f=if(f<.5f)0f else 1f
                val available=maxOf(dp(96f),header.width-settings.width-stageW-dp(43f)).toFloat()
                val ink=maxOf(1f,word.inkWidth())
                val finalScale=minOf(.62f,available/ink,dp(31f)/maxOf(1f,word.inkHeight())).coerceAtLeast(.15f)
                val scale=1+(finalScale-1)*f
                val heroY=(homeScroll.top+heroSlot.top-header.top).toFloat()
                val targetY=(header.height-heroHeight)*.5f
                headerPlate.alpha=Math.round(255*minOf(1f,f*1.65f))
                val targetX=-(word.width-ink)*.5f*finalScale
                word.pivotX=0f;word.pivotY=heroHeight*.5f
                word.scaleX=scale;word.scaleY=scale
                word.translationX=targetX*f
                word.translationY=heroY+(targetY-heroY)*f
                val fullX=(header.width-stageW)*.5f
                val compactX=(word.left+finalScale*ink+dp(9f)).coerceAtMost((header.width-settings.width-stageW-dp(17f)).toFloat())
                val fullY=heroY+maxOf(0f,(heroHeight+word.inkHeight())*.5f)+dp(3f)
                stage.translationX=fullX+(compactX-fullX)*f
                stage.translationY=fullY+((header.height-stageH)*.5f-fullY)*f
            }
        }
        homeScroll.setOnScrollChangeListener{_,_,_,_,_->update.run()}
        homeScroll.viewTreeObserver.addOnPreDrawListener{update.run();true}
        header.post(update)
        Unit
    }

    /** Portrait tablets get a compact game station across the top, followed
     * by a real full-width script library. No thin phone-like split columns
     * and no wasted full-height stationary card. */
    private fun portraitTablet(bounds:FrameLayout.LayoutParams)=with(h) {
        val shell=vertical().apply{tag="portrait-home-workspace"}
        (root ?: return@with).addView(shell,bounds)
        val header=row().apply{
            tag="stationary-home-header";setPadding(dp(18f),dp(6f),dp(18f),dp(6f));gravity=Gravity.CENTER_VERTICAL
        }
        val word=NocturneWordmark(h).apply{tag="home-wordmark"}
        val brand=vertical().apply{gravity=Gravity.CENTER_HORIZONTAL};brand.addView(word,LinearLayout.LayoutParams(-1,dp(76f)));brand.addView(releaseBadge(),LinearLayout.LayoutParams(-2,dp(19f)))
        header.addView(brand,LinearLayout.LayoutParams(0,-2,1f))
        val settings=sharedSettingsButton()
        val size=maxOf(dp(48f),touchSize())
        header.addView(settings,LinearLayout.LayoutParams(size,size).apply{leftMargin=dp(12f)})
        shell.gravity=Gravity.CENTER_HORIZONTAL
        shell.addView(header,LinearLayout.LayoutParams(minOf(geometry.contentWidthPx(),Math.round(680*geometry.density)),maxOf(dp(108f),touchSize()+dp(12f))))
        val base=vertical().apply{setPadding(dp(20f),dp(8f),dp(20f),dp(20f))}
        val library=scroll(base).apply{tag="portrait-home-script-library";isFillViewport=false;isVerticalScrollBarEnabled=false}
        shell.addView(library,LinearLayout.LayoutParams(minOf(geometry.contentWidthPx(),Math.round(680*geometry.density)),0,1f))
        val station=vertical().apply{tag="portrait-home-game-actions";setPadding(dp(10f),dp(10f),dp(10f),dp(10f));background=bg(PANEL,LINE,18f)}
        if(session.active)addAction(station,homeResumeCard(),-1,84,7,false)
        val operations=row()
        val primary=pill(if(session.active)"Start New" else "New game",true){startSetup()}
        IconGlyph.apply(primary,"plus",ON_ACCENT,18,true)
        operations.addView(primary,LinearLayout.LayoutParams(-1,maxOf(dp(54f),touchSize())))
        station.addView(operations,LinearLayout.LayoutParams(-1,-2))
        add(base,station,-1,-2,14)
        sectionLine(base,"Scripts","book-open",7);renderHomeScripts(base)
        Unit
    }

    private fun wide(bounds:FrameLayout.LayoutParams)=with(h) {
        val w=geometry
        val tiny=w.heightDp<480
        val quietDesk=!tiny && homeScriptKeys().size<=3
        val desk=row().apply{tag="adaptive-home-workspace";gravity=Gravity.TOP}
        (root ?: return@with).addView(desk,bounds)
        val stationShell=vertical().apply {
            tag="adaptive-home-station"
            setPadding(dp(12f),if(AdaptiveHeaderChrome.flatRail(w))AdaptiveHeaderChrome.controlTop(h,w)else dp(12f),dp(4f),dp(12f))
        }
        desk.addView(stationShell,LinearLayout.LayoutParams(adaptiveHomeLeftPx(w),-1))
        val station=vertical().apply{
            setPadding(dp(4f),0,dp(4f),dp(4f))
            if(quietDesk)gravity=Gravity.CENTER_VERTICAL
        }
        val header=row().apply{tag="adaptive-home-header";gravity=Gravity.CENTER_VERTICAL;setPadding(dp(4f),0,dp(4f),0)}
        val label=text("Storyteller",13f,MUTED,false)
        header.addView(label,LinearLayout.LayoutParams(0,-1,1f))
        val buttonSize=maxOf(touchSize(),dp(48f))
        header.addView(sharedSettingsButton(),LinearLayout.LayoutParams(buttonSize,buttonSize))
        addAction(stationShell,header,-1,48,12,tiny)
        stationShell.addView(scroll(station).apply{isVerticalScrollBarEnabled=false;isFillViewport=quietDesk},LinearLayout.LayoutParams(-1,0,1f))
        val brand=vertical().apply{
            tag="adaptive-home-brand"
            gravity=Gravity.CENTER;setPadding(dp(10f),dp(12f),dp(10f),dp(12f))
        }
        val mark=NocturneWordmark(h).apply{tag="home-wordmark"}
        add(brand,mark,-1,if(tiny)48 else 72,3)
        brand.addView(releaseBadge(),LinearLayout.LayoutParams(-2,dp(19f)).apply{gravity=Gravity.CENTER_HORIZONTAL;bottomMargin=dp(6f)})
        val subtitle=text("An Unofficial Grimoire App",12f,MUTED,false).apply{gravity=Gravity.CENTER}
        fitMeasuredHeading(subtitle,12f);subtitle.setHorizontallyScrolling(false)
        if(!tiny)add(brand,subtitle,-1,-2,0)
        add(station,brand,-1,-2,12)

        val operations=vertical().apply{
            tag="adaptive-home-game-actions"
            setPadding(dp(10f),dp(10f),dp(10f),dp(10f));background=bg(PANEL,LINE,20f)
        }
        add(station,operations,-1,-2,18)
        if(session.active)addAction(operations,homeResumeCard(),-1,84,8,tiny)
        val primary=pill(if(session.active)"Start New" else "New game",true){startSetup()}
        IconGlyph.apply(primary,"plus",ON_ACCENT,18,true)
        fitMeasuredHeading(primary,13f);primary.setHorizontallyScrolling(false)
        addAction(operations,primary,-1,52,0,tiny)
        val hinge=w.separatingHinge()
        desk.addView(View(h),LinearLayout.LayoutParams(if(hinge!=null)w.hingeGapPx() else dp(16f),-1))
        val library=FrameLayout(h).apply{tag="adaptive-home-library"}
        desk.addView(library,LinearLayout.LayoutParams(0,-1,1f))
        val grid=vertical().apply{
            setPadding(dp(if(tiny)8f else 16f),dp(if(quietDesk)16f else 62f),dp(if(tiny)8f else 16f),dp(20f))
            if(quietDesk)gravity=Gravity.CENTER_VERTICAL
        }
        val list=scroll(grid).apply{isVerticalScrollBarEnabled=false;isFillViewport=quietDesk}
        val pane=adaptiveHomeScriptPaneWidth(w)
        library.addView(list,FrameLayout.LayoutParams(pane,-1,Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        sectionLine(grid,"Scripts","book-open",7);renderHomeScripts(grid)
        Unit
    }
}

