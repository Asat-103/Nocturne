package com.pocketgrimoire.v2.nativeapp

import android.graphics.*
import android.view.*
import android.widget.*

/** All settings sliders share the same deferred commit transaction; drag preview never remounts a page. */
internal object SettingSliderCommit {
    fun bind(slider:SeekBar, initial:Int, preview:(SeekBar,Int,Boolean)->Unit, commit:(Int)->Unit,key:(Int)->Int={it}){
        var dragging=false
        var last=initial
        val save=Runnable{
            val chosen=slider.progress
            val mapped=key(chosen)
            if(mapped!=last){last=mapped;commit(chosen)}
        }
        slider.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onStartTrackingTouch(b:SeekBar){dragging=true;b.removeCallbacks(save)}
            override fun onProgressChanged(b:SeekBar,n:Int,user:Boolean){
                preview(b,n,user)
                if(!user)return
                b.removeCallbacks(save)
                if(!dragging)b.postDelayed(save,160)
            }
            override fun onStopTrackingTouch(b:SeekBar){dragging=false;b.removeCallbacks(save);save.run()}
        })
    }
}

/** Native stepped colour, material and concentric geometry controls with common commit behavior. */
internal object AppearanceSettings {
    private fun dp(h:MainActivity,n:Int)=h.dp(n.toFloat())
    @JvmStatic fun colours(h:MainActivity,target:LinearLayout)=colours(h,target,0)
    @JvmStatic fun colours(h:MainActivity,target:LinearLayout,usable:Int){
        val live=PaletteMock(h)
        target.addView(live,LinearLayout.LayoutParams(if(usable>=500)dp(h,360) else -1,dp(h,84)).apply{gravity=Gravity.CENTER_HORIZONTAL;topMargin=dp(h,8);bottomMargin=dp(h,12)})
        if(usable/maxOf(1f,h.uiScale())>=550){
            val pair=h.row().apply{tag="adaptive-colour-pair"}
            val left=h.vertical().apply{tag="accent-colour-bank";setPadding(0,0,dp(h,9),0)}
            val right=h.vertical().apply{tag="background-colour-bank";setPadding(dp(h,9),0,0,0)}
            h.sectionSubheading(left,"Accent colour");palette(h,left,false,live)
            h.sectionSubheading(right,"Background colour");palette(h,right,true,live)
            pair.addView(left,LinearLayout.LayoutParams(0,-2,1f));pair.addView(View(h).apply{setBackgroundColor(MainActivity.LINE)},LinearLayout.LayoutParams(dp(h,1),-1))
            pair.addView(right,LinearLayout.LayoutParams(0,-2,1f));h.add(target,pair,-1,-2,0)
        }else{
            h.sectionSubheading(target,"Accent colour");palette(h,target,false,live);h.actionDivider(target)
            h.sectionSubheading(target,"Background colour");palette(h,target,true,live)
        }
    }
    @JvmStatic fun palette(h:MainActivity,appearance:LinearLayout,background:Boolean,live:PaletteMock){
        val keys=if(background)AppearanceDesign.BACKGROUNDS else AppearanceDesign.ACCENTS
        val labels=if(background)AppearanceDesign.BACKGROUND_LABELS else AppearanceDesign.ACCENT_LABELS
        val initial=maxOf(0,keys.indexOf(if(background)h.data.backgroundPalette else h.data.accent))
        val cards=PaletteCards(h,background,initial);h.add(appearance,cards,-1,34,1)
        val slider=h.expressiveSlider().apply{max=keys.size-1;progress=initial;thumb=SliderStyle.thumb(h,cards.color(initial));thumbOffset=dp(h,8);contentDescription=(if(background)"Background" else "Accent")+" colour · "+labels[initial]}
        h.add(appearance,slider,-1,SettingsHub.touchDp(h),1)
        val label=h.text(labels[initial],14f,MainActivity.GOLD,true).apply{gravity=Gravity.CENTER};h.add(appearance,label,-1,28,4)
        SettingSliderCommit.bind(slider,initial,{b,i,user->
            if(user){cards.setSelectedIndex(i);live.setSelected(background,i);label.text=labels[i];b.thumb=SliderStyle.thumb(h,cards.color(i));b.thumbOffset=dp(h,8);b.contentDescription=(if(background)"Background" else "Accent")+" colour · "+labels[i]}
        },{chosen->
            if(background)h.data.backgroundPalette=keys[chosen]else h.data.accent=keys[chosen]
            h.data.save();h.applyTheme();h.refreshSettingsPage()
        })
    }
    @JvmStatic fun corners(h:MainActivity,target:LinearLayout){
        val initial=CornerStyles.KEYS.indexOf(CornerStyles.normalized(h.data.cornerStyle))
        val preview=CornerPreview(h,initial);h.add(target,preview,-1,96,6)
        val slider=h.expressiveSlider().apply{tag="corner-style-slider";max=CornerStyles.KEYS.size-1;progress=initial}
        val stops=CornerStops(h,slider,initial);val inset=stops.safeInset()
        slider.setPadding(maxOf(slider.paddingLeft,inset),0,maxOf(slider.paddingRight,inset),0)
        slider.contentDescription="Corner shape · "+CornerStyles.LABELS[initial];h.add(target,slider,-1,SettingsHub.touchDp(h),1);h.add(target,stops,-1,23,1)
        SettingSliderCommit.bind(slider,initial,{b,n,_->preview.select(n);b.contentDescription="Corner shape · "+CornerStyles.LABELS[n];stops.select(n)},{value->h.data.cornerStyle=CornerStyles.KEYS[value];h.refreshCornerAppearance()})
    }

    internal class CornerStops(@JvmField val h:MainActivity,@JvmField val slider:SeekBar,initial:Int):View(h){
        @JvmField val p=Paint(Paint.ANTI_ALIAS_FLAG)
        @JvmField var selected=initial
        init{tag="corner-style-stops";importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO;p.typeface=AppTypography.body(h,h.data.bodyFont);p.textSize=h.dp(11f).toFloat();p.textAlign=Paint.Align.CENTER}
        fun safeInset():Int{var max=0f;for(label in CornerStyles.LABELS)max=maxOf(max,p.measureText(label));return maxOf(dp(h,12),Math.ceil((max*.5f+dp(h,2)).toDouble()).toInt())}
        fun position(i:Int):Float{
            val thumbWidth=slider.thumb?.intrinsicWidth?:0
            val offset=slider.thumbOffset
            val extent=slider.width-slider.paddingLeft-slider.paddingRight-thumbWidth+2*offset
            val step=if(slider.layoutDirection==LAYOUT_DIRECTION_RTL)1-i/slider.max.toFloat()else i/slider.max.toFloat()
            return slider.paddingLeft-offset+thumbWidth*.5f+Math.round(maxOf(0,extent)*step)
        }
        fun select(i:Int){selected=i;invalidate()}
        override fun onDraw(c:Canvas){val y=height*.5f-(p.ascent()+p.descent())*.5f;for(i in CornerStyles.LABELS.indices){p.color=if(i==selected)MainActivity.GOLD else MainActivity.MUTED;c.drawText(CornerStyles.LABELS[i],position(i),y,p)}}
    }
    internal class CornerPreview(@JvmField val h:MainActivity,initial:Int):View(h){
        @JvmField var index=initial
        @JvmField val p=Paint(Paint.ANTI_ALIAS_FLAG)
        init{tag="corner-shape-preview";isClickable=false;isFocusable=false;contentDescription="Corner shape preview · "+CornerStyles.LABELS[index]}
        fun select(n:Int){index=n.coerceIn(0,CornerStyles.KEYS.lastIndex);contentDescription="Corner shape preview · "+CornerStyles.LABELS[index];invalidate()}
        fun shape(c:Canvas,box:RectF,radius:Float,tone:Int,line:Int){
            val r=CornerStyles.cap(radius,box.width(),box.height())
            p.style=Paint.Style.FILL;p.color=tone;c.drawRoundRect(box,r,r,p);h.textureRound(c,box,r,tone)
            if(line!=0){p.color=line;p.style=Paint.Style.STROKE;p.strokeWidth=h.dp(1f).toFloat();c.drawRoundRect(box,r,r,p);p.style=Paint.Style.FILL}
        }
        fun sampleText(c:Canvas,text:String,x:Float,y:Float,color:Int,size:Float){p.color=color;p.typeface=AppTypography.body(h,h.data.bodyFont);p.textSize=h.dp(size).toFloat();p.textAlign=Paint.Align.CENTER;c.drawText(text,x,y-(p.ascent()+p.descent())*.5f,p)}
        override fun onDraw(c:Canvas){
            val style=CornerStyles.KEYS[index];val w=width.toFloat();val ht=height.toFloat();val gap=h.dp(7f).toFloat();val insetX=maxOf(h.dp(2f).toFloat(),w*.13f)
            sampleText(c,"Preview",w*.5f,h.dp(10f).toFloat(),MainActivity.MUTED,10f)
            val outer=RectF(insetX,h.dp(22f).toFloat(),w-insetX,ht-dp(h,2))
            val outerActual=CornerStyles.cap(CornerStyles.cardRadius(style,h.dp(16f).toFloat()),outer.width(),outer.height())
            shape(c,outer,outerActual,MainActivity.PANEL,MainActivity.LINE)
            val inset=RectF(outer).apply{inset(gap,gap)};val inner=maxOf(0f,outerActual-gap);shape(c,inset,inner,MainActivity.RAISED,MainActivity.LINE)
        }
    }
    internal class PaletteCards(@JvmField val h:MainActivity,@JvmField val bg:Boolean,selected:Int):View(h){
        @JvmField val p=Paint(Paint.ANTI_ALIAS_FLAG)
        @JvmField var selected=selected
        init{importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
        fun count()=if(bg)AppearanceDesign.BACKGROUNDS.size else AppearanceDesign.ACCENTS.size
        fun color(i:Int)=if(bg)AppearanceDesign.backgroundRoles(h.data.theme,AppearanceDesign.BACKGROUNDS[i])[3]else AppearanceDesign.accentFor(h,AppearanceDesign.ACCENTS[i],h.data.theme,h.data.backgroundPalette)
        fun setSelected(i:Int){setSelectedIndex(i)}
        fun setSelectedIndex(i:Int){selected=i;invalidate()}
        override fun onDraw(c:Canvas){
            val inset=dp(h,12).toFloat();val space=(width-2*inset)/maxOf(1,count()-1);val half=minOf(dp(h,10).toFloat(),space*.39f);val cy=height*.5f
            for(i in 0 until count()){
                val x=inset+space*(if(layoutDirection==LAYOUT_DIRECTION_RTL)count()-1-i else i)
                val r=RectF(x-half,cy-dp(h,11),x+half,cy+dp(h,11));val radius=dp(h,5).toFloat()
                p.style=Paint.Style.FILL;p.color=color(i);c.drawRoundRect(r,radius,radius,p)
                p.style=Paint.Style.STROKE;p.strokeWidth=dp(h,if(i==selected)2 else 1).toFloat();p.color=if(i==selected)MainActivity.TEXT else MainActivity.LINE;c.drawRoundRect(r,radius,radius,p)
                if(i==selected){p.color=AppearanceDesign.onAccent(color(i));p.strokeCap=Paint.Cap.ROUND;p.strokeWidth=h.dp(1.5f).toFloat();c.drawLine(x-dp(h,4),cy,x-dp(h,1),cy+dp(h,3),p);c.drawLine(x-dp(h,1),cy+dp(h,3),x+dp(h,4),cy-dp(h,3),p)}
                p.style=Paint.Style.FILL;if(i!=selected){p.color=MainActivity.MUTED;c.drawCircle(x,(height-dp(h,2)).toFloat(),maxOf(1,dp(h,1)).toFloat(),p)}
            }
        }
    }
    internal class PaletteMock(@JvmField val h:MainActivity):View(h){
        @JvmField var background=maxOf(0,AppearanceDesign.BACKGROUNDS.indexOf(h.data.backgroundPalette))
        @JvmField var accentIndex=maxOf(0,AppearanceDesign.ACCENTS.indexOf(h.data.accent))
        @JvmField val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        init{contentDescription="Live colour preview"}
        fun setSelected(bg:Boolean,i:Int){if(bg)background=i else accentIndex=i;invalidate()}
        override fun onDraw(c:Canvas){
            val backdrop=AppearanceDesign.BACKGROUNDS[background];val accent=AppearanceDesign.ACCENTS[accentIndex];val roles=AppearanceDesign.backgroundRoles(h.data.theme,backdrop);val gold=AppearanceDesign.accentFor(h,accent,h.data.theme,backdrop);val light=h.data.theme=="light";val pad=dp(h,6).toFloat()
            val base=RectF(0f,0f,width.toFloat(),height.toFloat());val outer=CornerStyles.cap(h.cornerPixels(dp(h,14).toFloat()),base.width(),base.height());val r=CornerStyles.cap(maxOf(0f,outer-pad),base.width()-2*pad,base.height()-2*pad)
            p.color=roles[0];c.drawRoundRect(base,outer,outer,p);h.textureRound(c,base,outer,roles[0])
            val panel=RectF(pad,pad,width-pad,height-pad);p.color=roles[2];c.drawRoundRect(panel,r,r,p);h.textureRound(c,panel,r,roles[2])
            p.color=gold;c.drawRoundRect(RectF(pad*2,pad*2,width*.26f,height-pad*2),maxOf(0f,r-pad),maxOf(0f,r-pad),p)
            p.typeface=AppTypography.secondary(h,h.data.secondaryFont);p.color=if(light)0xff2c2530.toInt()else 0xfff5f0fa.toInt();p.textSize=dp(h,15).toFloat();c.drawText("Nocturne",width*.32f,height*.45f,p)
            p.strokeCap=Paint.Cap.ROUND;p.strokeWidth=dp(h,3).toFloat();p.color=roles[4];c.drawLine(width*.32f,height*.70f,width*.86f,height*.70f,p);p.color=gold;c.drawLine(width*.32f,height*.70f,width*.57f,height*.70f,p)
        }
    }
    @JvmStatic fun surface(h:MainActivity,appearance:LinearLayout)=surface(h,appearance,h.resources.configuration.screenWidthDp)
    @JvmStatic fun surface(h:MainActivity,appearance:LinearLayout,usable:Int)=surface(h,appearance,usable,false)
    @JvmStatic fun surface(h:MainActivity,appearance:LinearLayout,usable:Int,paired:Boolean){
        val preview=MaterialPreview(h)
        h.add(appearance,preview,-1,if(paired)84 else 108,7)
        val label=h.text("",12f,MainActivity.GOLD,true).apply{gravity=Gravity.CENTER;tag="surface-texture-intensity-label"}
        val slider=h.expressiveSlider().apply{tag="surface-texture-slider";max=100}
        h.add(appearance,slider,-1,SettingsHub.touchDp(h),4);h.add(appearance,label,-1,-2,4)
        val buttons=ArrayList<TextView>()
        var changing=false;var dragging=false
        val save=Runnable{h.data.save()}
        fun render(){
            val type=h.data.surfaceTexture;val intensity=h.data.materialIntensity(type)
            changing=true;slider.progress=intensity;slider.isEnabled=type!="none";slider.alpha=if(type=="none") .45f else 1f;changing=false
            label.text=if(type=="none")"Smooth: no texture" else "Texture intensity: $intensity%"
            slider.contentDescription=if(type=="none")"Texture intensity unavailable for Smooth" else "Texture intensity $intensity percent"
            buttons.forEachIndexed{i,v->
                val selected=AppearanceDesign.TEXTURES[i]==type;v.isSelected=selected
                v.contentDescription=AppearanceDesign.TEXTURE_LABELS[i]+" texture"+if(selected)", selected" else ""
                v.background=h.bg(if(selected)MainActivity.RAISED else MainActivity.SURFACE,if(selected)MainActivity.GOLD else MainActivity.LINE,12f)
                v.setTextColor(if(selected)MainActivity.GOLD else MainActivity.TEXT)
            };preview.invalidate()
        }
        slider.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
            override fun onStartTrackingTouch(b:SeekBar){dragging=true;b.removeCallbacks(save)}
            override fun onProgressChanged(b:SeekBar,n:Int,user:Boolean){
                if(!user||changing||h.data.surfaceTexture=="none")return
                val type=h.data.surfaceTexture;h.data.setMaterialIntensity(type,n)
                label.text="Texture intensity: ${h.data.materialIntensity(type)}%"
                b.contentDescription="Texture intensity ${h.data.materialIntensity(type)} percent"
                preview.invalidate();h.repaintSettingsMaterials(false);b.removeCallbacks(save)
                if(!dragging)b.postDelayed(save,160)
            }
            override fun onStopTrackingTouch(b:SeekBar){dragging=false;b.removeCallbacks(save);save.run()}
        })
        val cols=if(usable/maxOf(1f,h.uiScale())>=248)4 else 2
        for(i in AppearanceDesign.TEXTURES.indices step cols){
            val row=h.row()
            for(j in i until minOf(i+cols,AppearanceDesign.TEXTURES.size)){
                val type=AppearanceDesign.TEXTURES[j]
                val button=h.pill(AppearanceDesign.TEXTURE_LABELS[j],false,Runnable{
                    slider.removeCallbacks(save);h.data.selectMaterial(type);h.data.save();render();h.repaintSettingsMaterials(true)
                }).apply{tag="surface-texture:$type";setPadding(dp(h,3),0,dp(h,3),0);h.fitLine(this,9f,12f)}
                buttons.add(button);row.addView(button,LinearLayout.LayoutParams(0,h.touchSize(),1f).apply{if(j>i)leftMargin=dp(h,5)})
            }
            h.add(appearance,row,-1,-2,7)
        }
        render()
    }
    internal class MaterialPreview(private val h:MainActivity):View(h){
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        init{tag="surface-texture-preview";importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
        override fun onDraw(c:Canvas){
            val margin=dp(h,1).toFloat();val box=RectF(margin,margin,width-margin,height-margin)
            val radius=CornerStyles.cap(h.cornerPixels(dp(h,15).toFloat()),box.width(),box.height())
            val tone=MainActivity.RAISED;paint.shader=null;paint.color=tone;paint.style=Paint.Style.FILL;c.drawRoundRect(box,radius,radius,paint)
            val shader=h.settingsTextureShader(h.data.surfaceTexture,tone)
            if(shader!=null){paint.shader=shader;paint.alpha=AppearanceDesign.alpha(255,h.data.materialIntensity(h.data.surfaceTexture));c.drawRoundRect(box,radius,radius,paint);paint.shader=null;paint.alpha=255}
            paint.color=MainActivity.LINE;paint.strokeWidth=dp(h,1).toFloat();paint.style=Paint.Style.STROKE;c.drawRoundRect(box,radius,radius,paint);paint.style=Paint.Style.FILL
            paint.color=MainActivity.GOLD;paint.typeface=AppTypography.secondary(h,h.data.secondaryFont);paint.textSize=dp(h,17).toFloat()
            paint.textAlign=Paint.Align.CENTER;c.drawText("Surface preview",width*.5f,height*.5f-(paint.ascent()+paint.descent())*.5f,paint)
        }
    }
}
