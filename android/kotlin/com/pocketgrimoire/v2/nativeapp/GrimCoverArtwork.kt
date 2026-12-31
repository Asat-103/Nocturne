package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.graphics.*
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.*

/** Hand-authored native ink; no bitmap assets, network, or private game state. */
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
        private val ink = Renderer()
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
        private val ink = Renderer()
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

    /** Geometry-only renderer shared by actual cover and previews. Width and alpha vary
     * with scale/contrast. Only the visible paint layer invalidates at 25Hz. */
    class Renderer {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        private val dynamic = Path()
        private val scratch = RectF()
        private val detail = Path()
        private val segment = Path()
        private val cracks = ArrayList<Path>()
        private val measures = ArrayList<PathMeasure>()
        private val facets = ArrayList<Path>()
        private val veins = ArrayList<Path>()
        private val veinMeasures = ArrayList<PathMeasure>()
        private val ornamentMeasure = PathMeasure()
        private var cachedW = -1
        private var cachedH = -1
        private var base = 0
        private var accent = 0
        private var unit = 1f
        private var light = false
        private var smokeW = -1
        private var smokeH = -1
        private var smokeY = Float.NaN
        private var smokeAccent = 0
        private val smokeShades = arrayOfNulls<LinearGradient>(7)
        private fun ink(alpha: Int, width: Float = 1.0f, color: Int = accent) {
            paint.shader = null
            paint.color = color
            paint.alpha = alpha.coerceIn(0,255)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = max(.6f, width * unit)
        }
        private fun solid(color: Int, alpha: Int) {
            paint.shader = null; paint.color = color; paint.alpha = alpha; paint.style = Paint.Style.FILL
        }
        private fun poly(w: Int,h: Int, closed: Boolean,vararg pts: Float): Path {
            val p=Path(); p.moveTo(pts[0]*w,pts[1]*h)
            // Canonical endpoints make matching shard edges share the same microscopic
            // fractures even when traced in the opposite direction.
            fun edge(ax:Float,ay:Float,bx:Float,by:Float) {
                // Shard facets meet the canvas edge cleanly; only interior shared seams fracture.
                if((ax==0f&&bx==0f)||(ax==1f&&bx==1f)||(ay==0f&&by==0f)||(ay==1f&&by==1f)){p.lineTo(bx*w,by*h);return}
                val x1=ax*w;val y1=ay*h;val x2=bx*w;val y2=by*h
                val dx=x2-x1;val dy=y2-y1;val len=hypot(dx,dy)
                if(len<2f){p.lineTo(x2,y2);return}
                val forward=ax<bx||(ax==bx&&ay<by)
                val xx=if(forward)ax else bx;val yy=if(forward)ay else by
                val ee=if(forward)bx else ax;val ff=if(forward)by else ay
                val seed=(xx*997f+yy*271f+ee*541f+ff*193f)
                val pieces=max(2,(len/min(w,h)*31f).roundToInt())
                val amplitude=min(min(w,h)*.0085f,len*.045f)
                val nx=-dy/len*(if(forward)1f else -1f)
                val ny=dx/len*(if(forward)1f else -1f)
                for(j in 1 until pieces){
                    val k=if(forward)j else pieces-j
                    val offset=(sin(seed+k*2.41f)*.76f+sin(seed*.47f+k*4.83f)*.24f)*amplitude
                    val t=j.toFloat()/pieces
                    p.lineTo(x1+dx*t+nx*offset,y1+dy*t+ny*offset)
                }
                p.lineTo(x2,y2)
            }
            for(i in 2 until pts.size step 2)edge(pts[i-2],pts[i-1],pts[i],pts[i+1])
            if(closed){edge(pts[pts.size-2],pts.last(),pts[0],pts[1]);p.close()}
            return p
        }
        private fun crackGeometry(w:Int,h:Int) {
            if(w==cachedW&&h==cachedH)return
            cachedW=w;cachedH=h;cracks.clear();measures.clear();facets.clear();veins.clear();veinMeasures.clear()
            // Large uneven shards and smaller secondary fractures. Network nodes are shared.
            cracks += poly(w,h,false, .01f,.19f,.16f,.23f,.30f,.13f,.43f,.17f,.55f,.00f)
            cracks += poly(w,h,false, .16f,.23f,.21f,.34f,.14f,.43f,.18f,.58f,.00f,.73f)
            cracks += poly(w,h,false, .14f,.43f,.06f,.39f,.00f,.43f)
            cracks += poly(w,h,false, .18f,.58f,.29f,.72f,.22f,.85f,.38f,1f)
            cracks += poly(w,h,false, .29f,.72f,.45f,.77f,.54f,.92f,.72f,1f)
            cracks += poly(w,h,false, .98f,.02f,.83f,.20f,.69f,.20f,.62f,.11f,.43f,.17f)
            cracks += poly(w,h,false, .83f,.20f,.90f,.34f,.81f,.43f,.87f,.61f,1f,.68f)
            cracks += poly(w,h,false, .81f,.43f,.96f,.47f,1f,.40f)
            cracks += poly(w,h,false, .87f,.61f,.72f,.74f,.79f,.85f,.72f,1f)
            cracks += poly(w,h,false, .72f,.74f,.63f,.70f,.45f,.77f)
            cracks += poly(w,h,false, .79f,.85f,.94f,.91f,1f,.88f)
            facets += poly(w,h,true,.0f,.19f,.16f,.23f,.30f,.13f,.43f,.17f,.55f,.0f,.0f,.0f)
            facets += poly(w,h,true,.0f,.43f,.06f,.39f,.14f,.43f,.18f,.58f,.0f,.73f)
            facets += poly(w,h,true,.18f,.58f,.29f,.72f,.22f,.85f,.38f,1f,.0f,1f,.0f,.73f)
            facets += poly(w,h,true,.43f,.17f,.62f,.11f,.69f,.20f,.83f,.20f,.98f,.02f,.55f,.0f)
            facets += poly(w,h,true,.83f,.20f,.90f,.34f,.81f,.43f,.96f,.47f,1f,.40f,1f,.0f,.98f,.02f)
            facets += poly(w,h,true,.87f,.61f,.72f,.74f,.79f,.85f,.94f,.91f,1f,.88f,1f,.68f)
            // Fine hairline fractures leave the primary joins, with narrowing tapered ends.
            veins += poly(w,h,false,.30f,.13f,.29f,.17f,.325f,.20f,.319f,.235f)
            veins += poly(w,h,false,.16f,.23f,.12f,.256f,.095f,.249f)
            veins += poly(w,h,false,.21f,.34f,.261f,.359f,.275f,.39f)
            veins += poly(w,h,false,.18f,.58f,.125f,.565f,.095f,.592f)
            veins += poly(w,h,false,.29f,.72f,.323f,.683f,.351f,.691f)
            veins += poly(w,h,false,.54f,.92f,.576f,.885f,.595f,.842f)
            veins += poly(w,h,false,.69f,.20f,.655f,.251f,.670f,.284f)
            veins += poly(w,h,false,.90f,.34f,.938f,.31f,.945f,.281f)
            veins += poly(w,h,false,.81f,.43f,.77f,.474f,.755f,.509f)
            veins += poly(w,h,false,.72f,.74f,.698f,.79f,.655f,.82f)
            veins += poly(w,h,false,.79f,.85f,.823f,.824f,.851f,.833f)
            for(p in cracks)measures += PathMeasure(p,false)
            for(p in veins)veinMeasures += PathMeasure(p,false)
        }
        private fun kintsugi(c:Canvas,w:Int,h:Int,phase:Float) {
            crackGeometry(w,h)
            for(i in facets.indices) {
                val tint=MainActivity.blend(base,accent,if(i%2==0) .10f else .05f)
                solid(tint,if(light) 95 else 120);c.drawPath(facets[i],paint)
            }
            for(i in cracks.indices) {
                // Glaze shadow, soft shoulder and slender lustrous metal seam.
                val p=cracks[i];ink(if(light) 18 else 27, 2.7f);c.drawPath(p,paint)
                ink(if(light) 140 else 155, if(i%3==0)1.1f else .75f);c.drawPath(p,paint)
                val m=measures[i];val len=m.length;if(len<1)continue
                // Metal thickens and thins naturally along repaired edges.
                val chunks=max(3,(len/(min(w,h)*.075f)).roundToInt())
                for(j in 0 until chunks){
                    val weight=.65f+.60f*(.5f+.5f*sin(i*3.12f+j*2.11f))
                    segment.reset();m.getSegment(len*j/chunks,len*(j+1)/chunks,segment,true)
                    ink(if(light)140 else 175,weight);c.drawPath(segment,paint)
                }
                ink(if(light)90 else 120,.32f,MainActivity.blend(accent,Color.WHITE,.45f));c.drawPath(p,paint)
                val head=phase*len + len*((i*.173f)%1f);val lead=head%len
                val tail=lead-len*.15f;segment.reset()
                m.getSegment(max(0f,tail),lead,segment,true)
                if(tail<0)m.getSegment(len+tail,len,segment,true)
                ink(28,3.6f);c.drawPath(segment,paint)
                ink(225,1.25f,MainActivity.blend(accent,Color.WHITE,.42f));c.drawPath(segment,paint)
            }
            for(i in veins.indices){
                val m=veinMeasures[i];val len=m.length
                for(j in 0..2){
                    segment.reset();m.getSegment(len*j/3f,len*(j+1)/3f,segment,true)
                    ink(100-j*24,.72f-j*.18f);c.drawPath(segment,paint)
                }
            }
        }
        private fun arch(c:Canvas,x:Float,y:Float,r:Float,alpha:Int) {
            val p=detail;p.reset()
            p.moveTo(x-r*.58f,y+r*.42f)
            p.cubicTo(x-r*.58f,y-r*.11f,x-r*.33f,y-r*.49f,x,y-r*.77f)
            p.cubicTo(x+r*.33f,y-r*.49f,x+r*.58f,y-r*.11f,x+r*.58f,y+r*.42f)
            ink(alpha,.95f);c.drawPath(p,paint)
        }
        private fun gothic(c:Canvas,w:Int,h:Int,cx:Float,cy:Float,phase:Float) {
            // Gothic tracery around a reserved quiet central cartouche.
            val r=min(w,h)*.47f
            val glimmer=(6f+4f*sin(phase*2*PI).toFloat()).toInt()
            for(side in 0..1) {
                val save=c.save()
                c.translate(cx,cy);if(side==1)c.rotate(180f)
                val dy=min(h*.43f,r*1.18f)
                arch(c,0f,-dy*.35f,r,if(light)55 else 66)
                arch(c,0f,-dy*.36f,r*.87f,if(light)36 else 42)
                for(sideSign in 0..1) {
                    val sign=if(sideSign==0) -1f else 1f
                    val x=sign*r*.68f
                    detail.reset()
                    detail.moveTo(x,-dy)
                    detail.cubicTo(x-sign*r*.32f,-dy*.82f,x+sign*r*.2f,-dy*.54f,x,-dy*.28f)
                    detail.cubicTo(x-sign*r*.27f,-dy*.55f,x-sign*r*.45f,-dy*.33f,x-sign*r*.23f,-dy*.20f)
                    ink(100,.72f);c.drawPath(detail,paint)
                    ornamentMeasure.setPath(detail,false)
                    segment.reset();ornamentMeasure.getSegment(ornamentMeasure.length*.12f,ornamentMeasure.length*.63f,segment,true)
                    ink(97,1.45f);c.drawPath(segment,paint)
                    // Thin interlaced curls at the leaf stems.
                    detail.reset();detail.moveTo(x-sign*r*.18f,-dy*.66f)
                    detail.cubicTo(x-sign*r*.43f,-dy*.50f,x-sign*r*.50f,-dy*.80f,x-sign*r*.32f,-dy*.83f)
                    detail.cubicTo(x-sign*r*.21f,-dy*.86f,x-sign*r*.20f,-dy*.75f,x-sign*r*.26f,-dy*.73f)
                    ink(78,.62f);c.drawPath(detail,paint)
                    for(n in 0..2){
                        val px=x-sign*r*(.12f+n*.17f)
                        val py=-dy*(.78f+n*.075f)
                        // paired pointed leaves with a changing highlight, not a rigid rectangle.
                        detail.reset();detail.moveTo(px,py-r*.065f)
                        detail.quadTo(px+r*.065f,py,px,py+r*.065f)
                        detail.quadTo(px-r*.065f,py,px,py-r*.065f)
                        solid(accent,63+glimmer);c.drawPath(detail,paint)
                    }
                    ink(80,.7f);c.drawCircle(x,-dy,r*.048f,paint)
                }
                // quatrefoil rosette at each point of the mirrored arch.
                val ry=-dy*.79f;val q=r*.075f
                ink(110,.95f)
                for(a in 0..3){val a1=(PI/2*a+PI/4);c.drawCircle(cos(a1).toFloat()*q,ry+sin(a1).toFloat()*q,q*.8f,paint)}
                solid(accent,100+glimmer);c.drawCircle(0f,ry,q*.28f,paint)
                c.restoreToCount(save)
            }
        }
        private fun smoke(c:Canvas,w:Int,h:Int,cx:Float,cy:Float,phase:Float) {
            val t=phase*2f*PI.toFloat()
            val r=min(w,h)*.48f
            if(smokeW!=w||smokeH!=h||smokeY!=cy||smokeAccent!=accent){
                smokeW=w;smokeH=h;smokeY=cy;smokeAccent=accent
                for(i in 0..6){
                    val a=i/6f;val top=max(r*.10f,cy-r*(.78f+a*.22f));val alpha=(if(light)40 else 63)-i*4
                    smokeShades[i]=LinearGradient(0f,top,0f,cy+r*.12f,intArrayOf(accent and 0x00ffffff,
                        (alpha.coerceAtLeast(6) shl 24) or (accent and 0x00ffffff),
                        (8 shl 24) or (accent and 0x00ffffff)),floatArrayOf(0f,.54f,1f),Shader.TileMode.CLAMP)
                }
            }
            // Silky, overlapping wisps unfurl from behind the wordmark and taper away.
            for(i in 0..6){
                val s=if(i%2==0) -1f else 1f
                val a=i/6f
                val x=cx+s*r*(.06f+a*.27f)
                val top=max(r*.10f,cy-r*(.78f+a*.22f))
                val wave=sin(t+i*.8f)*r*.10f
                dynamic.reset();dynamic.moveTo(x,cy+r*.12f)
                dynamic.cubicTo(x+s*r*.35f,cy-r*.13f, x-s*r*.39f+wave,cy-r*.26f,x+s*r*.21f,cy-r*.43f)
                dynamic.cubicTo(x+s*r*.48f,top+r*.15f,x+wave,top+r*.11f,x-s*r*.06f,top)
                dynamic.cubicTo(x+s*r*.15f+wave,top+r*.24f,x+s*r*.15f,cy-r*.52f,x+s*r*.02f,cy-r*.4f)
                dynamic.cubicTo(x-s*r*.32f,cy-r*.26f,x+s*r*.38f,cy-r*.1f,x,cy+r*.12f)
                dynamic.close()
                solid(accent,255)
                paint.shader=smokeShades[i]
                c.drawPath(dynamic,paint);paint.shader=null
            }
        }
        private fun ritual(c:Canvas,w:Int,h:Int,cx:Float,cy:Float,phase:Float) {
            val r=min(w,h)*.40f;val spin=phase*360f
            ink(if(light)73 else 93,1.05f);c.drawCircle(cx,cy,r,paint)
            ink(46,.7f);c.drawCircle(cx,cy,r*.92f,paint);c.drawCircle(cx,cy,r*.79f,paint)
            for(i in 0 until 36){
                val a=i*PI/18
                val cos=cos(a).toFloat();val sin=sin(a).toFloat()
                val longer=i%3==0
                ink(if(longer)95 else 45,if(longer) .95f else .6f)
                c.drawLine(cx+cos*r*(if(longer).925f else .96f),cy+sin*r*(if(longer).925f else .96f),cx+cos*r*.985f,cy+sin*r*.985f,paint)
            }
            // Five-point sigil, one restrained continuous contour.
            detail.reset()
            for(i in 0..5){
                val a=-PI/2+i*4*PI/5
                val x=cx+cos(a).toFloat()*r*.77f;val y=cy+sin(a).toFloat()*r*.77f
                if(i==0)detail.moveTo(x,y) else detail.lineTo(x,y)
            }
            ink(if(light)36 else 48,1.2f);c.drawPath(detail,paint)
            for(i in 0..7){
                val a=(i*PI/4-PI/2)
                val x=cx+cos(a).toFloat()*r*.86f;val y=cy+sin(a).toFloat()*r*.86f
                val k=r*.025f
                ink(90,.75f);detail.reset()
                detail.moveTo(x,y-k);detail.lineTo(x+k,y);detail.lineTo(x,y+k);detail.lineTo(x-k,y);detail.close()
                c.drawPath(detail,paint)
            }
            // Two tracer arcs move slowly around the circle, no rotating text.
            scratch.set(cx-r,cy-r,cx+r,cy+r)
            ink(160,1.25f);c.drawArc(scratch,spin,19f,false,paint);c.drawArc(scratch,spin+180f,19f,false,paint)
        }
        fun draw(c:Canvas,w:Int,h:Int,cx:Float,cy:Float,style:String,phase:Float) {
            if(w<2||h<2)return
            accent=MainActivity.GOLD or 0xff000000.toInt();base=MainActivity.PANEL or 0xff000000.toInt()
            light=Color.luminance(base)>.45f
            unit=(min(w,h)/310f).coerceIn(.75f,3.0f)
            val save=c.save();c.clipRect(0,0,w,h)
            when(normalized(style)) {
                "kintsugi" -> kintsugi(c,w,h,phase)
                "smoke" -> smoke(c,w,h,cx,cy,phase)
                "ritual" -> ritual(c,w,h,cx,cy,phase)
                else -> gothic(c,w,h,cx,cy,phase)
            }
            c.restoreToCount(save)
        }
    }
}
