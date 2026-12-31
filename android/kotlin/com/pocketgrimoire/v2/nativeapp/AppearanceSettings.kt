package com.pocketgrimoire.v2.nativeapp

import android.graphics.*
import android.os.Bundle
import android.view.*
import android.view.accessibility.AccessibilityNodeInfo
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
        val live=PaletteMock(h);h.add(target,live,-1,84,12)
        if(usable/maxOf(1f,h.uiScale())>=600){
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
            val style=CornerStyles.KEYS[index];val w=width.toFloat();val ht=height.toFloat();val gap=h.dp(7f).toFloat();val split=w*.60f
            sampleText(c,"Preview",w*.5f,h.dp(10f).toFloat(),MainActivity.MUTED,10f)
            val outer=RectF(h.dp(2f).toFloat(),h.dp(22f).toFloat(),split-gap,ht-dp(h,2))
            val outerActual=CornerStyles.cap(CornerStyles.cardRadius(style,h.dp(16f).toFloat()),outer.width(),outer.height())
            shape(c,outer,outerActual,MainActivity.PANEL,MainActivity.LINE)
            val inset=RectF(outer).apply{inset(gap,gap)};val inner=maxOf(0f,outerActual-gap);shape(c,inset,inner,MainActivity.RAISED,MainActivity.LINE)
            sampleText(c,"Nested",inset.centerX(),inset.centerY(),MainActivity.MUTED,11f)
            val standalone=RectF(split+gap,h.dp(31f).toFloat(),w-dp(h,2),ht-dp(h,12))
            val standaloneRadius=CornerStyles.previewButtonRadius(style,h.dp(11f).toFloat(),standalone.width(),standalone.height());shape(c,standalone,standaloneRadius,MainActivity.PANEL,MainActivity.LINE)
            sampleText(c,"Standalone",standalone.centerX(),standalone.centerY(),MainActivity.MUTED,10f)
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
    @JvmStatic fun surface(h:MainActivity,appearance:LinearLayout,usable:Int){
        val tiles=arrayOfNulls<MaterialTile>(AppearanceDesign.TEXTURES.size)
        val refresh=Runnable{tiles.forEach{it?.update()}}
        val cols=if(usable/maxOf(1f,h.uiScale())>=520)4 else 2
        for(i in tiles.indices step cols){
            val row=h.row()
            for(j in i until minOf(i+cols,tiles.size)){
                val tile=MaterialTile(h,AppearanceDesign.TEXTURES[j],AppearanceDesign.TEXTURE_LABELS[j],refresh);tiles[j]=tile
                row.addView(tile,LinearLayout.LayoutParams(0,dp(h,if(cols==4)100 else 120),1f).apply{if(j>i)leftMargin=dp(h,8)})
            }
            h.add(appearance,row,-1,-2,8)
        }
        h.add(appearance,h.text("Tap to select. Slide left or right to adjust texture.",12f,MainActivity.MUTED,false),-1,-2,0);tiles.forEach{it?.update()}
    }
    internal class MaterialTile(@JvmField val h:MainActivity,@JvmField val type:String,@JvmField val name:String,@JvmField val refresh:Runnable):View(h){
        @JvmField val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        @JvmField var startX=0f;@JvmField var startY=0f;@JvmField var dragging=false;@JvmField var verticalGesture=false;@JvmField var startIntensity=0
        @JvmField val config=ViewConfiguration.get(h)
        init{isFocusable=true;isClickable=true}
        fun smooth()=type=="none"
        fun selected()=type==h.data.surfaceTexture
        fun update(){isSelected=selected();contentDescription=name+(if(smooth())" texture" else " texture intensity ${h.data.materialIntensity(type)}%")+(if(selected())", selected" else "");invalidate()}
        fun apply(n:Int){val changed=!selected();h.data.selectMaterial(type);h.data.setMaterialIntensity(type,n);refresh.run();h.repaintSettingsMaterials(changed)}
        override fun performClick():Boolean{super.performClick();h.data.selectMaterial(type);h.data.save();refresh.run();h.repaintSettingsMaterials(true);h.haptic();return true}
        override fun onTouchEvent(e:MotionEvent):Boolean{
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{startX=e.x;startY=e.y;startIntensity=h.data.materialIntensity(type);dragging=false;verticalGesture=false;return true}
                MotionEvent.ACTION_MOVE->{val dx=e.x-startX;val dy=e.y-startY
                    if(!dragging&&!verticalGesture&&maxOf(kotlin.math.abs(dx),kotlin.math.abs(dy))>config.scaledTouchSlop){
                        if(kotlin.math.abs(dy)>=kotlin.math.abs(dx)||smooth())verticalGesture=true else{dragging=true;parent.requestDisallowInterceptTouchEvent(true)}
                    }
                    if(dragging){val direction=if(layoutDirection==LAYOUT_DIRECTION_RTL)-1f else 1f;apply(Math.round(startIntensity+direction*dx*100f/maxOf(1,width-dp(h,10))))};return true
                }
                MotionEvent.ACTION_UP->{parent.requestDisallowInterceptTouchEvent(false);if(dragging){h.data.save();dragging=false;return true};if(verticalGesture)return true;return performClick()}
                MotionEvent.ACTION_CANCEL->{parent.requestDisallowInterceptTouchEvent(false);if(dragging)h.data.save();dragging=false;return true}
                else->return true
            }
        }
        override fun onInitializeAccessibilityNodeInfo(info:AccessibilityNodeInfo){
            super.onInitializeAccessibilityNodeInfo(info);info.isSelected=selected()
            if(!smooth()){info.className="android.widget.SeekBar";info.rangeInfo=AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,0f,100f,h.data.materialIntensity(type).toFloat());info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);info.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)}
        }
        override fun performAccessibilityAction(action:Int,args:Bundle?):Boolean{
            if(!smooth()){
                var n=h.data.materialIntensity(type)
                when(action){AccessibilityNodeInfo.ACTION_SCROLL_FORWARD->n+=10;AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD->n-=10;AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id->if(args!=null)n=Math.round(args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,n.toFloat()))else return super.performAccessibilityAction(action,args);else->return super.performAccessibilityAction(action,args)}
                apply(n);h.data.save();return true
            }
            return super.performAccessibilityAction(action,args)
        }
        override fun onDraw(c:Canvas){
            val w=width.toFloat();val ht=height.toFloat();val pad=dp(h,5).toFloat();val r=CornerStyles.cap(h.cornerPixels(dp(h,14).toFloat()),w,ht)
            val box=RectF(0f,0f,w,ht);p.shader=null;p.style=Paint.Style.FILL;p.color=if(selected())MainActivity.PANEL else MainActivity.SURFACE;c.drawRoundRect(box,r,r,p)
            p.color=if(selected())MainActivity.GOLD else MainActivity.LINE;p.style=Paint.Style.STROKE;p.strokeWidth=dp(h,if(selected())2 else 1).toFloat();c.drawRoundRect(RectF(pad/3,pad/3,w-pad/3,ht-pad/3),maxOf(0f,r-pad/3),maxOf(0f,r-pad/3),p);p.style=Paint.Style.FILL
            val swatch=RectF(pad,pad,w-pad,ht-dp(h,35));val ir=CornerStyles.cap(maxOf(0f,r-pad),swatch.width(),swatch.height());p.color=MainActivity.RAISED;c.drawRoundRect(swatch,ir,ir,p)
            val material=h.settingsTextureShader(type,MainActivity.RAISED);val intensity=h.data.materialIntensity(type)
            if(material!=null&&!smooth()){
                p.shader=material;p.alpha=AppearanceDesign.alpha(255,intensity);c.drawRoundRect(swatch,ir,ir,p);p.shader=null;p.alpha=255
                val clip=Path().apply{addRoundRect(swatch,ir,ir,Path.Direction.CW)};c.save();c.clipPath(clip);val rtl=layoutDirection==LAYOUT_DIRECTION_RTL
                val fillX=if(rtl)swatch.right-swatch.width()*intensity/100f else swatch.left+swatch.width()*intensity/100f;p.color=(MainActivity.GOLD and 0xffffff) or 0x30000000
                c.drawRect(if(rtl)fillX else swatch.left,swatch.top,if(rtl)swatch.right else fillX,swatch.bottom,p);p.color=MainActivity.GOLD;p.strokeWidth=dp(h,2).toFloat();c.drawLine(fillX,swatch.top,fillX,swatch.bottom,p);c.restore()
            }
            p.typeface=AppTypography.bold(h,h.data.bodyFont);p.textAlign=Paint.Align.CENTER;p.textSize=dp(h,13).toFloat();p.color=if(selected())MainActivity.GOLD else MainActivity.TEXT;c.drawText(name,w/2,ht-dp(h,19),p)
            if(!smooth()){p.typeface=AppTypography.body(h,h.data.bodyFont);p.textSize=dp(h,11).toFloat();p.color=MainActivity.MUTED;c.drawText("$intensity%",w/2,ht-dp(h,6),p)}
        }
    }
}
