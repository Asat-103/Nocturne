package com.pocketgrimoire.v2.nativeapp

import android.animation.*
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.*
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.*
import java.util.Locale
import java.util.Random
import java.util.WeakHashMap

/** Activity-local native design components. All consumers use the same theme, shape and motion policies. */
internal class NativeChrome(private val h: MainActivity) {
    private fun dp(n:Float)=h.dp(n)
    private fun dp(n:Int)=h.dp(n.toFloat())
    private val density get()=h.resources.displayMetrics.density
    private val data get()=h.data

    fun fitMeasuredHeading(v:TextView,nominalSp:Float):View.OnLayoutChangeListener{
        v.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);v.setSingleLine(true);v.ellipsize=null
        val nominal=nominalSp*density*h.uiScale()
        val resize=Runnable{
            val room=v.width-v.paddingLeft-v.paddingRight
            if(room>0){
                val paint=TextPaint(v.paint).apply{textSize=nominal};val ink=paint.measureText(v.text.toString())
                val wanted=minOf(nominal,nominal*maxOf(1,room-2)/maxOf(1f,ink))
                if(kotlin.math.abs(v.textSize-wanted)>.1f)v.setTextSize(TypedValue.COMPLEX_UNIT_PX,wanted)
            }
        }
        val listener=View.OnLayoutChangeListener{_,_,_,_,_,_,_,_,_->resize.run()}
        v.addOnLayoutChangeListener(listener);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,nominal);v.post(resize);return listener
    }
    fun fitLine(v:TextView,min:Float,max:Float){v.setSingleLine(true);fit(v,min,max)}
    fun fitTwoLines(v:TextView,min:Float,max:Float){v.maxLines=2;fit(v,min,max)}
    private fun fit(v:TextView,min:Float,max:Float){
        v.ellipsize=TextUtils.TruncateAt.END
        val low=maxOf(1,Math.round(minOf(min,max)*density*h.uiScale()))
        v.setAutoSizeTextTypeUniformWithConfiguration(low,maxOf(low+1,Math.round(max*density*h.uiScale())),maxOf(1,Math.round(density*.5f)),TypedValue.COMPLEX_UNIT_PX)
    }
    fun applyTheme(){
        h.lastGameNotification=0
        if(data!=null)h.titleFont=AppTypography.secondary(h,data.secondaryFont)
        val light=data.theme=="light";val midnight=data.theme=="midnight"
        if(light){
            MainActivity.BG=0xfff4efe4.toInt();MainActivity.SURFACE=0xffede6d8.toInt();MainActivity.PANEL=0xfff9f5ec.toInt();MainActivity.RAISED=0xffe5ddce.toInt();MainActivity.TEXT=0xff2c2530.toInt();MainActivity.MUTED=0xff5e5262.toInt();MainActivity.LINE=0xffb9adbb.toInt();MainActivity.BLUE=0xff194e91.toInt();MainActivity.TEAL=0xff116a64.toInt();MainActivity.RED=0xffa83143.toInt();MainActivity.DEMON=0xffa30e2a.toInt()
        }else if(midnight){
            MainActivity.BG=0xff000000.toInt();MainActivity.SURFACE=0xff000000.toInt();MainActivity.PANEL=0xff000000.toInt();MainActivity.RAISED=0xff000000.toInt();MainActivity.TEXT=0xfff5f5f5.toInt();MainActivity.MUTED=0xffaaaaaa.toInt();MainActivity.LINE=0xff424242.toInt();MainActivity.BLUE=0xff78b8ff.toInt();MainActivity.TEAL=0xff5de3cd.toInt();MainActivity.RED=0xffff8d8d.toInt();MainActivity.DEMON=0xffff6b83.toInt()
        }else{
            MainActivity.BG=0xff120e19.toInt();MainActivity.SURFACE=0xff1e1728.toInt();MainActivity.PANEL=0xff292033.toInt();MainActivity.RAISED=0xff3a2b48.toInt();MainActivity.TEXT=0xfff5f0fa.toInt();MainActivity.MUTED=0xffb8aacb.toInt();MainActivity.LINE=0xff695576.toInt();MainActivity.BLUE=0xff60a5fa.toInt();MainActivity.TEAL=0xff2dd4bf.toInt();MainActivity.RED=0xfff87171.toInt();MainActivity.DEMON=0xffef4444.toInt()
        }
        val backdrop=AppearanceDesign.backgroundRoles(data.theme,data.backgroundPalette)
        MainActivity.BG=backdrop[0];MainActivity.SURFACE=backdrop[1];MainActivity.PANEL=backdrop[2];MainActivity.RAISED=backdrop[3];MainActivity.LINE=backdrop[4]
        MainActivity.TEXT=AppearanceDesign.ensureContrast(MainActivity.TEXT,MainActivity.PANEL,4.7)
        MainActivity.MUTED=AppearanceDesign.ensureContrast(MainActivity.MUTED,MainActivity.RAISED,4.5)
        MainActivity.GOLD=AppearanceDesign.accentFor(h,data.accent,data.theme,data.backgroundPalette)
        MainActivity.GOLD2=blend(MainActivity.GOLD,if(light)Color.BLACK else MainActivity.BG,.16f)
        MainActivity.ON_ACCENT=AppearanceDesign.onAccent(MainActivity.GOLD)
        h.window.statusBarColor=MainActivity.BG;h.window.navigationBarColor=MainActivity.BG
        h.window.decorView.systemUiVisibility=if(light)View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
    }
    companion object {
        @JvmStatic fun blend(from:Int,to:Int,t:Float)=Color.rgb(Math.round(Color.red(from)*(1-t)+Color.red(to)*t),Math.round(Color.green(from)*(1-t)+Color.green(to)*t),Math.round(Color.blue(from)*(1-t)+Color.blue(to)*t))
    }

    fun color(dark:Int,light:Int)=if(data.theme=="light")light else dark
    private fun grained(shade:Int)=data!=null&&Color.alpha(shade)>=96
    private fun pureBlackBackground(a:Int,b:Int,radius:Float,border:Int)=data!=null&&data.theme=="midnight"&&a==Color.BLACK&&b==Color.BLACK&&radius==0f&&border==0
    private fun brightSurface(color:Int)=(Color.red(color)*3+Color.green(color)*6+Color.blue(color))/10>147
    private var darkMaterialGrain:BitmapShader?=null
    private var lightMaterialGrain:BitmapShader?=null
    private var darkParchment:BitmapShader?=null
    private var lightParchment:BitmapShader?=null
    fun surfaceAlpha(original:Int)=AppearanceDesign.alpha(original,if(data==null)AppearanceDesign.DEFAULT_INTENSITY else data.textureIntensity)
    fun materialGrain(tone:Int)=settingsTextureShader(if(data==null)AppearanceDesign.DEFAULT_TEXTURE else data.surfaceTexture,tone)
    fun settingsTextureShader(type:String?,tone:Int):BitmapShader?{
        val material=AppearanceDesign.texture(type)
        val bright=brightSurface(tone)
        if(material=="paper")return authenticParchment(bright)
        if(material!="grain")return AppearanceDesign.shader(type,tone,density)
        if(bright)lightMaterialGrain?.let{return it}else darkMaterialGrain?.let{return it}
        val n=192;val lightPixels=IntArray(n*n);val darkPixels=IntArray(n*n);val random=Random(0x4e6f637475726e65L)
        val broad=Array(12){FloatArray(12)}
        for(y in 0 until 12)for(x in 0 until 12)broad[y][x]=random.nextFloat()*2-1
        val original=data.image("token/character-token-noise.webp")
        val ow=original?.width?:1;val oh=original?.height?:1
        for(j in 0 until n)for(i in 0 until n){
            val gx=i/16f;val gy=j/16f;val bx=gx.toInt();val by=gy.toInt();var fx=gx-bx;var fy=gy-by
            fx=fx*fx*(3-2*fx);fy=fy*fy*(3-2*fy)
            val a=broad[by][bx]*(1-fx)+broad[by][(bx+1)%12]*fx
            val b=broad[(by+1)%12][bx]*(1-fx)+broad[(by+1)%12][(bx+1)%12]*fx
            val cloud=a*(1-fy)+b*fy;val detail=random.nextFloat()*2-1f
            val stock=if(original==null)0f else (Color.red(original.getPixel(i%ow,j%oh))-241)/13f
            val pigment=maxOf(-1f,minOf(1f,cloud*.20f+detail*.64f+stock*.27f));val k=j*n+i
            val la=Math.round(4+kotlin.math.abs(pigment)*(if(pigment<0)36 else 25));val da=Math.round(3+kotlin.math.abs(pigment)*(if(pigment<0)27 else 36))
            lightPixels[k]=(la shl 24) or if(pigment<0)0x1c150e else 0xffffff
            darkPixels[k]=(da shl 24) or if(pigment<0)0x000000 else 0xd2c9b9
        }
        val light=Bitmap.createBitmap(lightPixels,n,n,Bitmap.Config.ARGB_8888)
        val dark=Bitmap.createBitmap(darkPixels,n,n,Bitmap.Config.ARGB_8888)
        val ls=BitmapShader(light,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);val ds=BitmapShader(dark,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)
        val sample=maxOf(.75f,density*.80f);val matrix=Matrix().apply{setScale(sample,sample)}
        ls.setLocalMatrix(matrix);ds.setLocalMatrix(matrix);lightMaterialGrain=ls;darkMaterialGrain=ds
        return if(bright)ls else ds
    }
    /**
     * Real token stock's fine fibre grain, not the decorative/stained token face.
     * Remove uneven local exposure and use a deliberately low-contrast range:
     * maximum strength remains similar to the old parchment at 7%.
     * Mirrored tiles are seamless without adding synthetic noise or new assets.
     */
    private fun authenticParchment(bright:Boolean):BitmapShader?{
        if(bright)lightParchment?.let{return it}else darkParchment?.let{return it}
        val source=data.image("token/character-token-noise.webp")?:return null
        val width=source.width;val height=source.height
        if(width<5||height<5)return null
        val pixels=IntArray(width*height)
        source.getPixels(pixels,0,width,0,0,width,height)
        val lum=FloatArray(pixels.size){i->
            val pixel=pixels[i]
            (Color.red(pixel)*3+Color.green(pixel)*6+Color.blue(pixel))/10f
        }
        fun mirror(i:Int,n:Int):Int=when{ i<0->-i; i>=n->2*n-2-i;else->i }
        val relief=FloatArray(pixels.size)
        var absolute=0f
        for(y in 0 until height)for(x in 0 until width){
            var local=0f
            for(dy in -2..2)for(dx in -2..2)local+=lum[mirror(y+dy,height)*width+mirror(x+dx,width)]
            val i=y*width+x;val r=lum[i]-local/25f
            relief[i]=r;absolute+=kotlin.math.abs(r)
        }
        val normal=(absolute/relief.size*2.5f).coerceAtLeast(10f)
        for(i in pixels.indices){
            val r=(relief[i]/normal).coerceIn(-1f,1f)
            val cap=if(bright){if(r>=0f)21 else 6}else{if(r>=0f)6 else 24}
            val alpha=Math.round(kotlin.math.abs(r)*cap)
            pixels[i]=(alpha shl 24) or if(r>=0f)0xffffff else 0
        }
        val bitmap=Bitmap.createBitmap(pixels,width,height,Bitmap.Config.ARGB_8888)
        val shader=BitmapShader(bitmap,Shader.TileMode.MIRROR,Shader.TileMode.MIRROR)
        val scale=maxOf(.80f,density*.95f)
        shader.setLocalMatrix(Matrix().apply{setScale(scale,scale)})
        if(bright)lightParchment=shader else darkParchment=shader
        return shader
    }
    /** Retains the Java-compatible subclass bridge only for legacy named construction sites. */
    open class Material(private val chrome:NativeChrome,a:Int,b:Int,r:Float):CornerSurface(GradientDrawable.Orientation.TL_BR,intArrayOf(a,b)){
        @JvmField val tone=blend(a,b,.5f)
        @JvmField val radius=chrome.dp(r).toFloat()
        @JvmField val texturePaint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        @JvmField val box=RectF()
        private val shape=Path()
        override fun draw(c:Canvas){
            super.draw(c)
            val grain=chrome.materialGrain(tone)?:return;box.set(bounds);if(box.isEmpty)return
            texturePaint.shader=grain;texturePaint.alpha=chrome.surfaceAlpha(alpha)
            val inset=maxOf(0,chrome.dp(1)).toFloat();box.inset(inset,inset)
            val radii=cornerRadii
            if(radii!=null&&radii.size==8){
                for(i in radii.indices)radii[i]=maxOf(0f,radii[i]-inset)
                shape.rewind();shape.addRoundRect(box,radii,Path.Direction.CW);c.drawPath(shape,texturePaint)
            }else{
                val effective=CornerStyles.cap(maxOf(0f,cornerRadius-inset),box.width(),box.height());c.drawRoundRect(box,effective,effective,texturePaint)
            }
            texturePaint.shader=null
        }
    }
    fun corner(radius:Float)=CornerStyles.cardRadius(if(data==null)"rounded" else data.cornerStyle,radius)
    fun innerRadius(outer:Float,inset:Float)=CornerMath.nominalInner(outer,inset,corner(1f))
    fun innerCornerRadii(outer:FloatArray?,left:Float,top:Float,right:Float,bottom:Float)=CornerMath.insetRadii(outer,left,top,right,bottom,corner(1f),dp(100)/100f)
    fun bg(color:Int,border:Int,nominal:Float):GradientDrawable{
        val radius=corner(nominal)
        val d=if(grained(color)&&!pureBlackBackground(color,color,nominal,border))Material(this,color,color,radius)else CornerSurface()
        d.setColor(color);d.cornerRadius=dp(radius).toFloat();if(border!=0)d.setStroke(dp(1),border);return d
    }
    fun gradient(a:Int,b:Int,nominal:Float,border:Int):GradientDrawable{
        val radius=corner(nominal)
        val d=if((grained(a)||grained(b))&&!pureBlackBackground(a,b,nominal,border))Material(this,a,b,radius)else CornerSurface(GradientDrawable.Orientation.TL_BR,intArrayOf(a,b))
        d.cornerRadius=dp(radius).toFloat();if(border!=0)d.setStroke(dp(1),border);return d
    }
    private fun buttonRadius(nominal:Float)=CornerStyles.nominalButtonRadius(if(data==null)"rounded" else data.cornerStyle,nominal)
    fun tactileButton():Drawable=gradient(MainActivity.GOLD,MainActivity.GOLD2,buttonRadius(11f),0)
    private val gestureGrainPaint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun textureRound(canvas:Canvas,box:RectF,radius:Float,tone:Int){
        if(box.isEmpty||data==null)return
        val shader=materialGrain(tone)?:return
        if(surfaceAlpha(255)==0)return
        gestureGrainPaint.shader=shader;gestureGrainPaint.alpha=surfaceAlpha(255);canvas.drawRoundRect(box,radius,radius,gestureGrainPaint);gestureGrainPaint.shader=null
    }
    private val surfaceTargets=WeakHashMap<View,Drawable>()
    fun transitionSurface(view:View,next:Drawable?){
        val target=next?:ColorDrawable(Color.TRANSPARENT)
        val before=if(view.background is TransitionDrawable&&surfaceTargets.containsKey(view))surfaceTargets[view]else view.background
        surfaceTargets.remove(view)
        if(data==null||data.reduceMotion||before==null||!view.isAttachedToWindow){view.background=next;return}
        before.alpha=255;target.alpha=255
        val transition=TransitionDrawable(arrayOf(before,target)).apply{isCrossFadeEnabled=next==null||next is ColorDrawable&&Color.alpha(next.color)==0}
        surfaceTargets[view]=target;view.background=transition;transition.startTransition(155)
        view.postDelayed({if(surfaceTargets[view]===target)surfaceTargets.remove(view);if(view.background===transition){target.alpha=255;view.background=next}},160)
    }
    fun pressFeedback(view:View){
        if(data==null||data.reduceMotion||!ValueAnimator.areAnimatorsEnabled()){view.stateListAnimator=null;view.scaleX=1f;view.scaleY=1f;view.translationZ=0f;view.setOnHoverListener(null);return}
        val states=StateListAnimator()
        fun feedback(scale:Float,z:Float,duration:Long):AnimatorSet=AnimatorSet().apply{
            playTogether(ObjectAnimator.ofFloat(view,"scaleX",scale),ObjectAnimator.ofFloat(view,"scaleY",scale),ObjectAnimator.ofFloat(view,"translationZ",z));this.duration=duration
        }
        val down=feedback(.965f,dp(1).toFloat(),85).apply{interpolator=PathInterpolator(.22f,.1f,.3f,1f)}
        // A restrained spatial settle; never bounce color, opacity, or layout.
        val up=AnimatorSet().apply{
            val sx=ObjectAnimator.ofFloat(view,"scaleX",1f).apply{duration=190;interpolator=OvershootInterpolator(.65f)}
            val sy=ObjectAnimator.ofFloat(view,"scaleY",1f).apply{duration=190;interpolator=OvershootInterpolator(.65f)}
            val z=ObjectAnimator.ofFloat(view,"translationZ",0f).apply{duration=155;interpolator=DecelerateInterpolator()}
            playTogether(sx,sy,z)
        }
        states.addState(intArrayOf(android.R.attr.state_enabled,android.R.attr.state_pressed),down);states.addState(intArrayOf(),up);view.stateListAnimator=states
        view.setOnHoverListener(HoverSheen())
    }
    private inner class HoverSheen:View.OnHoverListener{
        private var sheen:Drawable?=null
        private var hover:ValueAnimator?=null
        private fun clear(v:View){hover?.cancel();hover=null;sheen?.let{v.overlay.remove(it)};sheen=null}
        override fun onHover(v:View,e:MotionEvent):Boolean{
            if(e.actionMasked==MotionEvent.ACTION_HOVER_EXIT){clear(v);return false}
            if(e.actionMasked!=MotionEvent.ACTION_HOVER_ENTER||data.reduceMotion||v.width<=0||v.height<=0)return false
            clear(v)
            var progress=0f
            val effect=object:Drawable(){
                val brush=Paint(Paint.ANTI_ALIAS_FLAG)
                override fun draw(c:Canvas){val b=bounds;val span=b.width()+b.height().toFloat();val x=b.left-span*.4f+span*1.8f*progress
                    brush.shader=LinearGradient(x-b.width()*.35f,b.top.toFloat(),x+b.width()*.35f,b.bottom.toFloat(),intArrayOf(0,(MainActivity.GOLD and 0xffffff) or 0x24000000,0),null,Shader.TileMode.CLAMP)
                    val r=dp(corner(10f)).toFloat();c.drawRoundRect(RectF(b),r,r,brush)}
                override fun setAlpha(a:Int){brush.alpha=a}
                override fun setColorFilter(f:ColorFilter?){brush.colorFilter=f}
                override fun getOpacity()=PixelFormat.TRANSLUCENT
            }
            effect.setBounds(0,0,v.width,v.height);sheen=effect;v.overlay.add(effect)
            hover=ValueAnimator.ofFloat(0f,1f).apply{duration=430;addUpdateListener{progress=it.animatedValue as Float;effect.invalidateSelf()};addListener(object:AnimatorListenerAdapter(){override fun onAnimationEnd(a:Animator){v.overlay.remove(effect);if(sheen===effect){sheen=null;hover=null}}});start()};return false
        }
    }
    fun text(s:String?,size:Float,color:Int,gothic:Boolean):TextView=TextView(h).apply{
        text=s;setTextSize(TypedValue.COMPLEX_UNIT_PX,size*density*h.uiScale());setTextColor(color);includeFontPadding=false;typeface=if(gothic)h.titleFont else AppTypography.body(h,data.bodyFont)
    }
    fun actionSurface(face:Int,line:Int,radius:Float,ink:Int)=actionSurfaceShape(face,line,buttonRadius(radius),ink)
    fun innerActionSurface(face:Int,line:Int,outer:Float,inset:Float,ink:Int)=CornerSurface.concentric(actionSurfaceShape(face,line,innerRadius(outer,inset),ink))
    private fun actionSurfaceShape(face:Int,line:Int,radius:Float,ink:Int):Drawable{
        val content=if(face==Color.TRANSPARENT)null else bg(face,line,radius)
        val mask=CornerSurface().apply{setColor(Color.WHITE);cornerRadius=dp(corner(radius)).toFloat()}
        return RippleDrawable(ColorStateList.valueOf((ink and 0xffffff) or 0x24000000),content,mask)
    }
    fun pill(s:String?,filled:Boolean,action:Runnable):TextView=pillRaw(UiLabels.display(s),filled,action).also{if(s!=null&&it.contentDescription?.toString()==UiLabels.display(s))it.contentDescription=s}
    fun pillRaw(s:String?,filled:Boolean,action:Runnable):TextView{
        val key=s?.trim()?.lowercase(Locale.ROOT)?:""
        val quiet=!filled&&(key=="cancel"||key=="back"||key=="done"||key=="discard"||key=="close")
        val danger=!filled&&(key=="delete"||key=="end without saving"||key.startsWith("remove player")||key.startsWith("clear "))
        val ink=when{filled->MainActivity.ON_ACCENT;danger->MainActivity.RED;quiet->MainActivity.GOLD;else->MainActivity.TEXT}
        val t=text(s,14f,ink,false).apply{gravity=Gravity.CENTER;typeface=if(filled)AppTypography.bold(h,data.bodyFont) else AppTypography.body(h,data.bodyFont);setPadding(dp(10),dp(6),dp(10),dp(6));minHeight=maxOf(dp(48),h.touchSize())}
        t.background=when{filled->RippleDrawable(ColorStateList.valueOf((MainActivity.ON_ACCENT and 0xffffff) or 0x2c000000),tactileButton(),null);quiet->actionSurface(Color.TRANSPARENT,0,10f,ink);danger->actionSurface(MainActivity.SURFACE,MainActivity.RED,10f,ink);else->actionSurface(MainActivity.RAISED,0,10f,ink)}
        t.isClickable=true;t.isFocusable=true;IconGlyph.buttonIcon(s)?.let{IconGlyph.apply(t,it,ink,18,true)}
        t.setOnClickListener{h.haptic();action.run()};pressFeedback(t);return t
    }
    fun icon(s:String,label:String,action:Runnable):TextView{
        val t=pill(s,false,action).apply{contentDescription=label;setPadding(0,0,0,0)}
        val key=label.lowercase(Locale.US)
        val glyph=when{key.contains("settings")->"settings";key.contains("home")->"home";key.contains("close")->"x";key.contains("remove")||key.contains("delete")->"trash-2";key.contains("add")->"plus";key.contains("filter")->"sliders-horizontal";key.contains("undo")->"undo-2";key.contains("redo")->"redo-2";key.contains("share")->"share-2";key.contains("previous")->"chevron-left";key.contains("next")->"chevron-right";key.contains("move")->"arrow-up-right";s=="−"->"minus";s=="+"||s=="＋"->"plus";else->null}
        if(glyph!=null)IconGlyph.apply(t,glyph,MainActivity.TEXT,22,false)else t.setTextSize(TypedValue.COMPLEX_UNIT_PX,19*density*h.uiScale());return t
    }
    fun vectorButton(glyph:String,label:String,on:Runnable):TextView=pill("",false,on).apply{contentDescription=label;setPadding(dp(5),0,dp(5),0);IconGlyph.apply(this,glyph,MainActivity.TEXT,22,false);background=actionSurface(MainActivity.RAISED,0,13f,MainActivity.TEXT)}
    fun bareIcon(glyph:String,label:String,on:Runnable):TextView=vectorButton(glyph,label,on).apply{background=actionSurface(Color.TRANSPARENT,0,13f,MainActivity.TEXT)}
}
