package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.AssetManager
import android.graphics.*
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.*

/** Native compositor of historical public-domain artwork and CC0 fluid simulation.
 * No generated shapes, no network, no private game state. */
object GrimCoverArtwork {
    const val DEFAULT = "gothic"
    private val keys = arrayOf("kintsugi", "gothic", "smoke", "ritual")
    private val labels = arrayOf("Kintsugi", "Gothic", "Smoke", "Ritual")
    @JvmStatic fun valid(value: String?) = value in keys
    @JvmStatic fun normalized(value: String?): String = if (valid(value)) value!! else DEFAULT

    // The switched-out cover needn't run even if it remains attached during a slide.
    private fun canAnimate(host: MainActivity, view: View): Boolean {
        if (host.data == null || host.data.reduceMotion || !ValueAnimator.areAnimatorsEnabled() ||
            host.isFinishing || !view.isAttachedToWindow || !view.isShown ||
            view.windowVisibility != View.VISIBLE) return false
        // isShown also checks visible ancestors, but excludes detached/occluded animation targets.
        return view.alpha > .01f && view.width > 0 && view.height > 0
    }

    /** Phone face keeps the original text layout/padding and parent round clip. */
    class Face(private val host: MainActivity) : LinearLayout(host) {
        private val ink = Renderer(host)
        private var start = -1L
        init { orientation = VERTICAL; setWillNotDraw(false) }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val motion = canAnimate(host, this)
            val time = SystemClock.uptimeMillis()
            if (motion && start < 0L) start = time
            if (!motion) start = -1L
            val phase = if (motion) ((time - start) % 7200L) / 7200f else 0f
            ink.draw(canvas, width, height, (width + paddingLeft - paddingRight) / 2f,
                (height + paddingTop - paddingBottom) / 2f, host.data.coverLook, phase)
            if (motion) postInvalidateDelayed(40L)
        }
        override fun onDetachedFromWindow() { start = -1L; super.onDetachedFromWindow() }
        override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); if (isVisible) invalidate() else start = -1L }
    }

    /** Tablet art fills only the safe pane; settings previews are deliberately static. */
    class Layer(private val host: MainActivity, private val preview: String? = null) : View(host) {
        private val ink = Renderer(host)
        private val mark = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        private val bounds = Rect()
        private var start = -1L
        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            mark.typeface = ScriptIdentity.typeface(host)
            if (preview != null) setBackgroundColor(MainActivity.PANEL or 0xff000000.toInt())
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val motion = preview == null && canAnimate(host, this)
            val time = SystemClock.uptimeMillis()
            if (motion && start < 0) start = time
            if (!motion) start = -1L
            val phase = if (motion) ((time - start) % 7200L) / 7200f else 0f
            ink.draw(canvas, width, height, width / 2f, height / 2f, preview ?: host.data.coverLook, phase)
            if (preview != null) {
                mark.color = MainActivity.GOLD
                mark.textSize = 100f
                mark.getTextBounds("Nocturne", 0, 8, bounds)
                mark.textSize *= min(width * .64f / max(1, bounds.width()), height * .22f / max(1, bounds.height()))
                mark.getTextBounds("Nocturne", 0, 8, bounds)
                canvas.drawText("Nocturne", width / 2f - bounds.exactCenterX(), height / 2f - bounds.exactCenterY(), mark)
            }
            if (motion) postInvalidateDelayed(40L)
        }
        override fun onDetachedFromWindow() { start = -1L; super.onDetachedFromWindow() }
        override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); if (isVisible) invalidate() else start = -1L }
    }

    @JvmStatic fun addTablet(host: MainActivity, safe: FrameLayout) {
        safe.addView(Layer(host).apply { tag = "grim-cover-art" }, 0, FrameLayout.LayoutParams(-1,-1))
    }

    /** Flat 2×2 art picker with an in-place selection update, no route changes. */
    @JvmStatic fun addPicker(host: MainActivity, out: LinearLayout) {
        val card = host.card()
        host.sectionSubheading(card, "Grimoire cover")
        val buttons = ArrayList<LinearLayout>(4)
        val names = ArrayList<TextView>(4)
        fun update() {
            val selected = normalized(host.data.coverLook)
            for (i in buttons.indices) {
                val on = keys[i] == selected
                buttons[i].setBackground(host.bg(if (on) MainActivity.PANEL else MainActivity.SURFACE,
                    if (on) MainActivity.GOLD else MainActivity.LINE, 14f))
                buttons[i].isSelected = on
                buttons[i].contentDescription = labels[i] + if (on) " cover, selected" else " cover"
                names[i].setTextColor(if (on) MainActivity.GOLD else MainActivity.TEXT)
            }
        }
        for (line in 0..1) {
            val row = host.row()
            for (i in line * 2 until line * 2 + 2) {
                val button = host.vertical()
                button.setPadding(host.dp(5f), host.dp(5f), host.dp(5f), host.dp(4f))
                button.gravity = Gravity.CENTER_HORIZONTAL
                button.isFocusable = true
                button.isClickable = true
                val view = Layer(host, keys[i])
                view.background = host.bg(MainActivity.PANEL, 0, 9f)
                view.clipToOutline = true
                button.addView(view, LinearLayout.LayoutParams(-1, host.dp(87f)))
                val label = host.text(labels[i], 14f, MainActivity.TEXT, false)
                label.gravity = Gravity.CENTER
                button.addView(label, LinearLayout.LayoutParams(-1, host.dp(32f)))
                buttons += button; names += label
                button.setOnClickListener {
                    if (host.data.coverLook != keys[i]) {
                        host.haptic(); host.data.coverLook = keys[i]; host.data.save(); update()
                    }
                }
                host.pressFeedback(button)
                val cell = LinearLayout.LayoutParams(0, -2, 1f)
                if (i % 2 != 0) cell.leftMargin = host.dp(7f)
                row.addView(button, cell)
            }
            host.add(card, row, -1, -2, if (line == 0) 7 else 0)
        }
        update()
        host.add(out, card, -1, -2, 10)
    }

    // A single cache per actual asset manager; settings previews and active cover share
    // decoded images. The animation atlas stays compressed on disk and ~8.5 MiB resident.
    private val images = java.util.WeakHashMap<AssetManager, MutableMap<String, Bitmap?>>()
    private fun image(assets:AssetManager, name:String):Bitmap? = synchronized(images) {
        val cache=images.getOrPut(assets){HashMap()}
        if(cache.containsKey(name))return@synchronized cache[name]
        val bitmap=try{assets.open("cover-art/"+name).use{BitmapFactory.decodeStream(it)}}catch(_:Exception){null}
        cache[name]=bitmap
        bitmap
    }

    /** Asset-only rendering. Crop, opacity, tint and compositing are the only
     * transformations. All visual material is sampled from verified art. */
    class Renderer(context:Context) {
        private val assets=context.assets
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val area=RectF()
        private val source=Rect()
        private val matrix=Matrix()
        private var base=0
        private var accent=0
        private var light=false
        private var fade:RadialGradient?=null
        private var fadeW=-1
        private var fadeH=-1
        private var fadeX=Float.NaN
        private var fadeY=Float.NaN
        private var fadeColor=0
        private var sweepImage:Bitmap?=null
        private var sweepShader:BitmapShader?=null
        private var previousTint=0
        private var accentFilter:ColorFilter?=null
        private var smokeFilter:ColorFilter?=null
        private var smokeFilterColor=0
        private var smokeFilterLight=false
        private fun tint():ColorFilter? {
            if(previousTint!=accent||accentFilter==null){
                previousTint=accent
                accentFilter=PorterDuffColorFilter(accent,PorterDuff.Mode.SRC_IN)
            }
            return accentFilter
        }
        // Aspect-preserving fit or fill, never arbitrary image stretching.
        private fun destination(b:Bitmap,w:Int,h:Int,cx:Float,cy:Float,fill:Boolean,scale:Float=1f){
            val sx=w.toFloat()/max(1,b.width)
            val sy=h.toFloat()/max(1,b.height)
            val m=(if(fill)max(sx,sy) else min(sx,sy))*scale
            val bw=b.width*m*.5f;val bh=b.height*m*.5f
            area.set(cx-bw,cy-bh,cx+bw,cy+bh)
        }
        private fun draw(c:Canvas,b:Bitmap,alpha:Int,filter:ColorFilter?){
            paint.shader=null;paint.colorFilter=filter;paint.alpha=alpha.coerceIn(0,255)
            paint.style=Paint.Style.FILL;c.drawBitmap(b,null,area,paint)
            paint.colorFilter=null
        }
        private fun fadeTitle(c:Canvas,w:Int,h:Int,cx:Float,cy:Float){
            if(fadeW!=w||fadeH!=h||fadeX!=cx||fadeY!=cy||fadeColor!=base){
                fadeW=w;fadeH=h;fadeX=cx;fadeY=cy;fadeColor=base
                val rgb=base and 0x00ffffff
                fade=RadialGradient(cx,cy,min(w,h)*.44f,
                    intArrayOf((223 shl 24) or rgb,(180 shl 24) or rgb,rgb),
                    floatArrayOf(0f,.38f,1f),Shader.TileMode.CLAMP)
            }
            paint.shader=fade;paint.colorFilter=null;paint.alpha=255;paint.color=Color.WHITE
            c.drawRect(0f,0f,w.toFloat(),h.toFloat(),paint);paint.shader=null
        }
        private fun ceramic(c:Canvas,w:Int,h:Int,cx:Float,cy:Float,phase:Float){
            val grain=image(assets,"ceramic-grain.webp")?:return
            destination(grain,w,h,w/2f,h/2f,true)
            // Transparent tonal adaptation preserves real ceramic patina.
            draw(c,grain,if(light)42 else 61,null)
            val gold=image(assets,"ceramic-gold.webp")?:return
            destination(gold,w,h,w/2f,h/2f,true)
            draw(c,gold,if(light)122 else 145,tint())
            if(sweepImage!==gold){
                sweepImage=gold
                sweepShader=BitmapShader(gold,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP)
            }
            matrix.reset()
            matrix.setScale(area.width()/gold.width,area.height()/gold.height)
            matrix.postTranslate(area.left,area.top)
            sweepShader?.setLocalMatrix(matrix)
            // A traveling light exposure through the photographed gold, not a new drawn seam.
            // The sweep exits the board at both endpoints, eliminating the loop seam.
            val x=(phase*1.8f-.4f)*w
            val band=LinearGradient(x-w*.25f,0f,x+w*.25f,h*.5f,
                intArrayOf(Color.TRANSPARENT,0xccffffff.toInt(),Color.TRANSPARENT),
                floatArrayOf(0f,.5f,1f),Shader.TileMode.CLAMP)
            val mask=sweepShader
            if(mask!=null){
                val envelope=sin(phase*PI).toFloat().coerceIn(0f,1f)
                paint.shader=ComposeShader(mask,band,PorterDuff.Mode.DST_IN)
                paint.colorFilter=tint();paint.alpha=(140*envelope).roundToInt()
                c.drawRect(0f,0f,w.toFloat(),h.toFloat(),paint)
                paint.shader=null;paint.colorFilter=null
            }
            fadeTitle(c,w,h,cx,cy)
        }
        private fun gothic(c:Canvas,w:Int,h:Int,cx:Float,cy:Float,phase:Float){
            val book=image(assets,"gothic-metalwork.webp")?:return
            // An actual book face stays upright and proportionate on tablets/foldables.
            destination(book,w,h,cx,cy,false,.97f)
            val shimmer=(sin(phase*2f*PI).toFloat()*.5f+.5f)*15
            draw(c,book,(if(light)117 else 143)+shimmer.roundToInt(),tint())
            fadeTitle(c,w,h,cx,cy)
        }
        private fun ritual(c:Canvas,w:Int,h:Int,cx:Float,cy:Float,phase:Float){
            val seal=image(assets,"ritual-engraving.webp")?:return
            destination(seal,w,h,cx,cy,false,.88f)
            val pulse=(sin(phase*2f*PI).toFloat()*.5f+.5f)*24
            draw(c,seal,(if(light)125 else 150)+pulse.roundToInt(),tint())
            fadeTitle(c,w,h,cx,cy)
        }
        private fun smoke(c:Canvas,w:Int,h:Int,cx:Float,cy:Float,phase:Float){
            val atlas=image(assets,"smoke-atlas.webp")?:return
            val plumeH=min(h*.73f,w*1.18f)
            val plumeW=plumeH*128f/208f
            // The source emitter is at y=.88 of the filmed Houdini frame.
            val top=cy-plumeH*.88f+min(w,h)*.025f
            area.set(cx-plumeW*.5f,top,cx+plumeW*.5f,top+plumeH)
            val frame=phase.coerceIn(0f,.999999f)*74f
            val index=frame.toInt()
            val blend=frame-index
            val color=if(light) Color.rgb(
                (Color.red(accent)*.50f+34).toInt(),
                (Color.green(accent)*.50f+34).toInt(),
                (Color.blue(accent)*.50f+34).toInt())
                else Color.rgb(
                (Color.red(accent)*.36f+145).toInt().coerceAtMost(255),
                (Color.green(accent)*.36f+145).toInt().coerceAtMost(255),
                (Color.blue(accent)*.36f+145).toInt().coerceAtMost(255))
            if(smokeFilter==null||smokeFilterColor!=color||smokeFilterLight!=light){
                smokeFilterColor=color;smokeFilterLight=light
                smokeFilter=LightingColorFilter(color,if(light)0 else 0x222222)
            }
            fun frameAt(i:Int,alpha:Int){
                val n=i%74
                source.set(n%10*128,n/10*208,n%10*128+128,n/10*208+208)
                paint.shader=null;paint.colorFilter=smokeFilter;paint.alpha=alpha
                c.drawBitmap(atlas,source,area,paint)
            }
            // Interpolate neighboring *actual* captured frames, including the
            // baked crossfade seam. No geometric motion substitutes for smoke.
            frameAt(index,((1f-blend)*245).roundToInt())
            if(blend>.001f)frameAt(index+1,(blend*245).roundToInt())
            paint.colorFilter=null
        }
        fun draw(c:Canvas,w:Int,h:Int,cx:Float,cy:Float,style:String,phase:Float){
            if(w<2||h<2)return
            accent=MainActivity.GOLD or 0xff000000.toInt()
            base=MainActivity.PANEL or 0xff000000.toInt()
            light=Color.luminance(base)>.45f
            val saved=c.save()
            c.clipRect(0,0,w,h)
            when(normalized(style)){
                "kintsugi"->ceramic(c,w,h,cx,cy,phase)
                "smoke"->smoke(c,w,h,cx,cy,phase)
                "ritual"->ritual(c,w,h,cx,cy,phase)
                else->gothic(c,w,h,cx,cy,phase)
            }
            c.restoreToCount(saved)
        }
    }
}
