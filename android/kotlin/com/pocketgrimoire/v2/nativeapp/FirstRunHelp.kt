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
import android.widget.SeekBar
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
    @JvmStatic fun reset(h:MainActivity){
        h.getSharedPreferences("nocturne_ui_hints",Context.MODE_PRIVATE).edit().remove("pull_used").remove("wiki_pin_seen").apply()
        h.toast("Interface hints reset.")
    }
    @JvmStatic fun setupStep(h:MainActivity,step:Int){}
    @JvmStatic fun bagReady(h:MainActivity){}
    @JvmStatic fun boardReady(h:MainActivity){}

    private class Draft(data:GrimoireData){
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
            h.data.townsEnabled=towns||(h.townsUi?.linked()==true)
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
        var step=0
        fun mount(){
            scroll.removeAllViews()
            scroll.isVerticalScrollBarEnabled=false
            scroll.isFillViewport=false
            scroll.addView(body,android.widget.FrameLayout.LayoutParams(-1,-2))
            h.add(parent,indicator,-1,30,6)
            parent.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
            h.add(parent,footer,-1,SettingsHub.touchDp(h),0)
            showStep(0,false)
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
                if(step==0)h.dismissUserSheet() else showStep(step-1)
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
                }
            })
            h.fitLine(nextButton,10f,13f)
            footer.addView(back,LinearLayout.LayoutParams(0,target,1f))
            footer.addView(nextButton,LinearLayout.LayoutParams(0,target,2f).apply{leftMargin=h.dp(8f)})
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
            heading("Appearance","Choose a mode and colour. You can adjust them later.")
            val preview=Preview(h,draft)
            h.add(body,preview,-1,80,11)
            val strip=PaletteStrip(h,draft)
            val accent=h.expressiveSlider()
            h.sectionSubheading(body,"Mode")
            val modes=arrayOf("light","dark","midnight")
            val control=AnimatedSegments(h,arrayOf("Light","Dark","AMOLED"),null,max(0,modes.indexOf(draft.mode))){i->
                draft.mode=modes[i];preview.invalidate();strip.invalidate()
                accent.thumb=SliderStyle.thumb(h,AppearanceDesign.accentFor(h,draft.accent,draft.mode,draft.background))
            }
            h.add(body,control,-1,SettingsHub.touchDp(h),12)
            h.sectionSubheading(body,"Theme colour")
            val label=h.text(AppearanceDesign.ACCENT_LABELS[max(0,AppearanceDesign.ACCENTS.indexOf(draft.accent))],13f,MainActivity.MUTED,false).apply{gravity=Gravity.CENTER}
            h.add(body,strip,-1,23,0)
            accent.max=AppearanceDesign.ACCENTS.size-1
            accent.progress=max(0,AppearanceDesign.ACCENTS.indexOf(draft.accent))
            accent.contentDescription="Theme colour · "+label.text
            accent.thumb=SliderStyle.thumb(h,AppearanceDesign.accentFor(h,draft.accent,draft.mode,draft.background))
            h.add(body,accent,-1,SettingsHub.touchDp(h),0)
            h.add(body,label,-1,-2,7)
            accent.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onStartTrackingTouch(b:SeekBar){}
                override fun onStopTrackingTouch(b:SeekBar){}
                override fun onProgressChanged(b:SeekBar,i:Int,user:Boolean){
                    draft.accent=AppearanceDesign.ACCENTS[i]
                    label.text=AppearanceDesign.ACCENT_LABELS[i]
                    accent.contentDescription="Theme colour · "+label.text
                    accent.thumb=SliderStyle.thumb(h,AppearanceDesign.accentFor(h,draft.accent,draft.mode,draft.background))
                    preview.invalidate();strip.invalidate()
                }
            })
        }
        fun content(){
            heading("Content & privacy","Choose what Nocturne shows.")
            val community=h.card()
            h.sectionSubheading(community,"Homebrew")
            val hb=AnimatedSegments(h,arrayOf("Official only","Show homebrew"),null,if(draft.homebrew)1 else 0){i->draft.homebrew=i==1}
            h.add(community,hb,-1,SettingsHub.touchDp(h),6)
            h.add(community,h.text("Browse community characters and scripts. Imported scripts always work.",13f,MainActivity.MUTED,false),-1,-2,0)
            h.add(body,community,-1,-2,10)
            val privacy=h.card()
            h.sectionSubheading(privacy,"Privacy")
            SettingsHub.tactileToggle(h,privacy,"Protect screenshots & Recents",draft.privacy){draft.privacy=it}
            h.add(privacy,h.text("Optional hiding of game information in screenshots and recent-app previews.",13f,MainActivity.MUTED,false),-1,-2,0)
            h.add(body,privacy,-1,-2,10)
        }
        fun navigation(){
            heading("Navigation","Choose the tabs you want to see.")
            val ids=arrayOf("1","6","5","7")
            val labels=arrayOf("Scripts","Glossary","Towns","Wiki")
            val cols=2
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
                            if(h.townsUi?.linked()==true)return@setOnClickListener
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
    private class PaletteStrip(val h:MainActivity,val draft:Draft):View(h){
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        init{importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
        override fun onDraw(c:Canvas){
            val inset=h.dp(12f).toFloat();val step=(width-2*inset)/(AppearanceDesign.ACCENTS.size-1f);val cy=height*.5f
            AppearanceDesign.ACCENTS.forEachIndexed{i,key->
                val x=inset+i*step;val rad=min(h.dp(7f).toFloat(),step*.35f)
                p.style=Paint.Style.FILL;p.color=AppearanceDesign.accentFor(h,key,draft.mode,draft.background)
                c.drawCircle(x,cy,rad,p)
                if(key==draft.accent){
                    p.style=Paint.Style.STROKE;p.strokeWidth=h.dp(1.5f).toFloat();p.color=MainActivity.TEXT
                    c.drawCircle(x,cy,rad+h.dp(2f),p)
                }
            }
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
            c.drawText("Nocturne",w*.34f,ht*.43f,p)
            p.color=roles[4];p.strokeWidth=h.dp(3f).toFloat();p.strokeCap=Paint.Cap.ROUND
            c.drawLine(w*.34f,ht*.66f,w*.88f,ht*.66f,p)
            p.color=gold;c.drawLine(w*.34f,ht*.66f,w*.62f,ht*.66f,p)
        }
    }
}
