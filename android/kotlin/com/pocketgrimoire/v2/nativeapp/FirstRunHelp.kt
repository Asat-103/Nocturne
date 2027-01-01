package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import kotlin.math.max
import kotlin.math.min

/** Three-stage optional preferences setup. All changes stay in a draft until Done. */
internal object FirstRunHelp {
    private const val PREFS="nocturne_first_game_help"
    private const val KNOWN="known_install"
    private const val INTRO="intro_seen"
    private const val ACTIVE="guide_active"
    @JvmStatic fun prefs(h:MainActivity):SharedPreferences=h.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
    @JvmStatic fun onLaunch(h:MainActivity,priorState:Boolean){
        ContextHints.install(h)
        val p=prefs(h)
        if(!p.getBoolean(KNOWN,false)){
            val e=p.edit().putBoolean(KNOWN,true)
            if(priorState)e.putBoolean(INTRO,true)
            e.commit()
        }
        p.edit().putBoolean(ACTIVE,false).apply()
        if(p.getBoolean(INTRO,false)||h.root==null)return
        Handler(Looper.getMainLooper()).postDelayed({
            if(!prefs(h).getBoolean(INTRO,false)&&!h.isFinishing&&!h.isDestroyed&&
                h.screen=="home"&&h.currentHomeTab==0&&!h.hasActiveSheet()&&!h.data.hasActiveSession()){
                prefs(h).edit().putBoolean(INTRO,true).commit()
                show(h)
            }
        },if(h.data.reduceMotion)120L else 440L)
    }
    @JvmStatic fun guiding(h:MainActivity)=false
    @JvmStatic fun seen(h:MainActivity,id:String)=prefs(h).getBoolean("seen_"+id,false)
    @JvmStatic fun replay(h:MainActivity){
        prefs(h).edit().putBoolean(KNOWN,true).putBoolean(INTRO,true).putBoolean(ACTIVE,false).commit()
        show(h)
    }
    @JvmStatic fun hintsEnabled(h:MainActivity)=ContextHints.enabled(h)
    @JvmStatic fun setHintsEnabled(h:MainActivity,enabled:Boolean)=ContextHints.setEnabled(h,enabled)
    @JvmStatic fun reset(h:MainActivity){
        h.getSharedPreferences("nocturne_ui_hints",Context.MODE_PRIVATE).edit().remove("pull_used").remove("wiki_pin_seen").apply()
        ContextHints.reset(h)
        h.toast("Interface hints reset.")
    }
    @JvmStatic fun setupStep(h:MainActivity,step:Int){ContextHints.refresh(h)}
    @JvmStatic fun bagReady(h:MainActivity){ContextHints.refresh(h)}
    @JvmStatic fun boardReady(h:MainActivity){ContextHints.refresh(h)}

    private class Draft(data:GrimoireData){
        var step=0
        var mode=data.theme
        var accent=data.accent
        var background=data.backgroundPalette
        var homebrew=data.homebrewDiscovery
        var towns=data.townsEnabled
        var privacy=data.privacyProtection
        val hidden=LinkedHashSet(data.hiddenHomeTabs)
        fun apply(h:MainActivity){
            h.data.theme=mode
            h.data.accent=accent
            h.data.backgroundPalette=background
            h.data.homebrewDiscovery=homebrew
            h.data.townsEnabled=towns||(h.townUi?.linked()==true)
            h.data.privacyProtection=privacy
            h.data.hiddenHomeTabs=ArrayList(hidden)
            h.data.save()
        }
    }
    private fun show(h:MainActivity){
        val draft=Draft(h.data)
        h.openBottom("Make Nocturne yours",620){parent->Wizard(h,draft,parent).mount()}
    }
    private class Wizard(val h:MainActivity,val draft:Draft,val parent:LinearLayout){
        val indicator=h.row().apply { gravity=Gravity.CENTER_VERTICAL;tag="onboarding-progress" }
        val scroll=h.scroll(h.vertical())
        val body=h.vertical()
        val footer=h.row().apply{gravity=Gravity.CENTER_VERTICAL}
        val target=max(h.touchSize(),h.dp(48f))
        var step:Int
            get()=draft.step
            set(value){draft.step=value}
        private fun usable():Int=min(Math.round(h.sheetWidthEstimateDp()*h.layoutScale()),AdaptiveWindow.of(h).contentWidthDp())
        private fun wide()=usable()/max(1f,h.uiScale())>=590
        fun mount(){
            scroll.removeAllViews()
            scroll.isVerticalScrollBarEnabled=false
            scroll.isFillViewport=false
            scroll.addView(body,android.widget.FrameLayout.LayoutParams(-1,-2))
            h.add(parent,indicator,-1,30,6)
            parent.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
            h.add(parent,footer,-1,SettingsHub.touchDp(h),0)
            showStep(step,false)
        }
        fun showStep(next:Int,animate:Boolean=true){
            val direction=if(next>=step)1 else -1
            step=next.coerceIn(0,2)
            indicator.removeAllViews()
            val progress=h.text((step+1).toString()+" of 3",12f,MainActivity.MUTED,false).apply{
                contentDescription="Onboarding, step "+(step+1)+" of 3";gravity=Gravity.CENTER_VERTICAL
            }
            indicator.addView(progress,LinearLayout.LayoutParams(0,-1,1f))
            repeat(3){i->
                val mark=View(h).apply{
                    background=h.bg(if(i<=step)MainActivity.GOLD else MainActivity.LINE,0,4f)
                    importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
                indicator.addView(mark,LinearLayout.LayoutParams(h.dp(if(i==step)28f else 18f),h.dp(5f)).apply{leftMargin=h.dp(5f)})
            }
            body.animate().cancel()
            body.translationX=0f;body.alpha=1f
            body.removeAllViews()
            body.tag="onboarding-step-$step"
            when(step){0->appearance();1->content();2->navigation()}
            scroll.scrollTo(0,0)
            footer.removeAllViews()
            val back=h.pill(if(step==0)"Skip" else "Back",false,Runnable{
                if(step>0)showStep(step-1) else {h.dismissUserSheet();ContextHints.refresh(h)}
            })
            if(step>0)IconGlyph.apply(back,"chevron-left",MainActivity.TEXT,17,true)
            h.fitLine(back,10f,13f)
            val nextButton=h.pill(if(step==2)"Done" else "Next",true,Runnable{
                if(step<2)showStep(step+1) else {
                    draft.apply(h)
                    h.closeSheet()
                    h.applyTheme()
                    h.applyPrivacyProtection()
                    h.showHome()
                    ContextHints.refresh(h)
                }
            })
            h.fitLine(nextButton,10f,13f)
            if(wide()){
                footer.addView(View(h),LinearLayout.LayoutParams(0,1,1f))
                footer.addView(back,LinearLayout.LayoutParams(h.dp(112f),target))
                footer.addView(nextButton,LinearLayout.LayoutParams(h.dp(168f),target).apply{leftMargin=h.dp(10f)})
            }else{
                footer.addView(back,LinearLayout.LayoutParams(0,target,1f))
                footer.addView(nextButton,LinearLayout.LayoutParams(0,target,2f).apply{leftMargin=h.dp(8f)})
            }
            if(animate&&!h.data.reduceMotion){
                body.translationX=direction*h.dp(26f).toFloat();body.alpha=.65f
                body.animate().translationX(0f).alpha(1f).setDuration(180).start()
            }
        }
        fun heading(title:String,subtitle:String){
            h.add(body,h.title(title,22f),-1,-2,7)
            h.add(body,h.text(subtitle,13f,MainActivity.MUTED,false),-1,-2,10)
        }
        fun appearance(){
            heading("Appearance","Choose the display mode and theme palette independently. Make it your own later in Settings.")
            val preview=Preview(h,draft)
            val presets=h.vertical()
            val modes=ThemePresets.modeControl(h,draft.mode){mode->draft.mode=mode;preview.invalidate();ThemePresets.refreshSamples(presets)}
            h.add(body,modes,-1,48,8)
            if(wide()){
                val row=h.row().apply{gravity=Gravity.CENTER_VERTICAL}
                row.addView(preview,LinearLayout.LayoutParams(0,h.dp(132f),1f))
                row.addView(presets,LinearLayout.LayoutParams(0,-2,2f).apply{leftMargin=h.dp(14f)})
                h.add(body,row,-1,-2,10)
            }else{
                h.add(body,preview,-1,80,11);h.add(body,presets,-1,-2,0)
            }
            ThemePresets.mount(h,presets,if(wide())(usable()*2/3)-14 else usable(),
                {draft.mode},{ThemePresets.index(draft.mode,draft.accent,draft.background)}){preset->
                draft.accent=preset.accent;draft.background=preset.background
                preview.invalidate()
            }
        }
        fun content(){
            heading("Content & privacy","Choose what Nocturne shows.")
            val community=h.card()
            h.sectionSubheading(community,"Homebrew")
            val hb=AnimatedSegments(h,arrayOf("Official only","Show homebrew"),null,if(draft.homebrew)1 else 0){i->draft.homebrew=i==1}
            h.add(community,hb,-1,SettingsHub.touchDp(h),6)
            h.add(community,h.text("Browse community characters and scripts. Imported scripts always work.",13f,MainActivity.MUTED,false),-1,-2,0)
            val privacy=h.card()
            h.sectionSubheading(privacy,"Privacy")
            SettingsHub.tactileToggle(h,privacy,"Protect screenshots & Recents",draft.privacy){draft.privacy=it}
            h.add(privacy,h.text("Optional hiding of game information in screenshots and recent-app previews.",13f,MainActivity.MUTED,false),-1,-2,0)
            if(wide()){
                val pair=h.row().apply{gravity=Gravity.TOP}
                pair.addView(community,LinearLayout.LayoutParams(0,-2,1f))
                pair.addView(privacy,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=h.dp(12f)})
                h.add(body,pair,-1,-2,10)
            }else{h.add(body,community,-1,-2,10);h.add(body,privacy,-1,-2,10)}
        }
        fun navigation(){
            heading("Navigation","Choose the tabs you want to see.")
            val ids=arrayOf("1","6","5","7")
            val labels=arrayOf("Scripts","Glossary","Town","Wiki")
            val cols=if(wide())4 else 2
            for(i in ids.indices step cols){
                val line=h.row()
                for(j in i until min(i+cols,ids.size)){
                    val id=ids[j];val label=labels[j]
                    val tile=h.pill(label,false,Runnable{})
                    fun paint(){
                        val on=if(id=="5")draft.towns else id !in draft.hidden
                        tile.isSelected=on;tile.text=label
                        IconGlyph.apply(tile,if(on)"check" else "plus",if(on)MainActivity.GOLD else MainActivity.MUTED,16,true)
                        tile.contentDescription=label+if(on)", visible" else ", hidden"
                        tile.background=h.bg(if(on)MainActivity.RAISED else MainActivity.SURFACE,if(on)MainActivity.GOLD else MainActivity.LINE,12f)
                    }
                    paint()
                    tile.setOnClickListener{
                        if(id=="5"){
                            if(h.townUi?.linked()==true)return@setOnClickListener
                            draft.towns=!draft.towns
                        }else if(!draft.hidden.remove(id))draft.hidden.add(id)
                        paint();h.haptic()
                    }
                    h.fitLine(tile,10f,13f)
                    line.addView(tile,LinearLayout.LayoutParams(0,target,1f).apply{if(j>i)leftMargin=h.dp(8f)})
                }
                h.add(body,line,-1,-2,8)
            }
            h.add(body,h.text("Home and Grimoire are always visible. Hold a Home script tile to customize it.",12f,MainActivity.MUTED,false),-1,-2,10)
        }
    }
    private class Preview(val h:MainActivity,val draft:Draft):View(h){
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        init{contentDescription="Live preview of selected mode and theme colour"}
        override fun onDraw(c:Canvas){
            val w=width.toFloat();val ht=height.toFloat();val inset=h.dp(7f).toFloat();val r=h.cornerPixels(h.dp(16f).toFloat())
            if(w<4*inset||ht<4*inset)return
            val roles=AppearanceDesign.backgroundRoles(draft.mode,draft.background)
            val gold=AppearanceDesign.accentFor(h,draft.accent,draft.mode,draft.background)
            p.color=roles[0];c.drawRoundRect(0f,0f,w,ht,r,r,p)
            p.color=roles[2];c.drawRoundRect(inset,inset,w-inset,ht-inset,max(0f,r-inset),max(0f,r-inset),p)
            p.color=gold;c.drawRoundRect(2*inset,2*inset,w*.28f,ht-2*inset,h.dp(7f).toFloat(),h.dp(7f).toFloat(),p)
            p.typeface=AppTypography.secondary(h,h.data.secondaryFont);p.textSize=h.dp(19f).toFloat();p.color=gold
            val ink=p.measureText("Nocturne"); if(ink>w*.60f)p.textSize*=w*.60f/ink
            c.drawText("Nocturne",w*.34f,ht*.43f,p)
            p.color=roles[4];p.strokeWidth=h.dp(3f).toFloat();p.strokeCap=Paint.Cap.ROUND
            c.drawLine(w*.34f,ht*.66f,w*.88f,ht*.66f,p)
            p.color=gold;c.drawLine(w*.34f,ht*.66f,w*.62f,ht*.66f,p)
        }
    }
}
