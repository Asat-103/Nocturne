package com.nocturne.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.pow
import kotlin.math.sign

/**
 * Android-independent table geometry, in physical pixels. One instance is owned by
 * the board. Saved/manual coordinates remain normalized; pins never mutate the
 * cached automatic geometry. Repeated measurements reuse both coordinate buffers.
 */
class TableLayout {
    private data class Bounds(val width: Int, val height: Int, val inset: Int,
                              val density: Float, val count: Int, val arrangement: String?,
                              val physical: Boolean, val names: Boolean, val absolute:Boolean,
                              val first:Int=0,val stretchX:Int=100,val stretchY:Int=100,val spacing:Int=100,val customized:Boolean=false)
    private var bounds = Bounds(0, 0, 0, 1f, 0, null, false, true,false)
    private var initialized = false
    private var zoom = Int.MIN_VALUE
    private var baseline = 0
    private var unit = 0
    private var face = 0
    private var recommended=100
    private var effective=100
    private var nodeW = 0
    private var nodeH = 0
    private var columns = 1
    private var grid = false
    private var points = FloatArray(0)
    private var automatic = FloatArray(0)
    private var cosine = FloatArray(0)
    private var sine = FloatArray(0)

    private val width get() = bounds.width
    private val height get() = bounds.height
    private val inset get() = bounds.inset
    private val density get() = bounds.density
    private val count get() = bounds.count
    private fun dp(size: Int) = Math.round(size * density)
    fun face(): Int = face
    fun suggestedPercent():Int=recommended
    fun effectivePercent():Int=effective
    fun seatWidth(): Int = nodeW
    fun seatHeight(): Int = nodeH
    fun x(i: Int): Float = points[2 * i]
    fun y(i: Int): Float = points[2 * i + 1]

    /** Legacy deterministic fixture entry point remains unchanged. */
    fun measure(w: Int, h: Int, edge: Int, scale: Float, n: Int, arrangement: String?, percent: Int) =
        measureInternal(w,h,edge,scale,n,arrangement,percent,false,true,false,false)

    /** The physical canvas fits circular token faces and their label strips,
     * not unused rectangular touch corners, at its true 100% scale. */
    fun measureBoard(w: Int, h: Int, edge: Int, scale: Float, n: Int, arrangement: String?, percent: Int, names: Boolean) =
        measureInternal(w,h,edge,scale,n,arrangement,percent,true,names,false,false)

    /** Absolute board zoom: 100% is always the same 88dp token diameter.
     * Auto-fit is a suggestion from the collision-free baseline, not the meaning of 100%.
     * Manual zoom remains user's choice, limited only by the physical canvas. */
    fun measureBoardAbsolute(w:Int,h:Int,edge:Int,scale:Float,n:Int,arrangement:String?,percent:Int,names:Boolean,auto:Boolean)=
        measureInternal(w,h,edge,scale,n,arrangement,percent,true,names,true,auto)
    /** Rotates the numbered seats without changing the enclosing shape or private player identity.
     * Percentages shrink the shape around its center, never beyond the board bounds. */
    fun measureBoardCustomized(w:Int,h:Int,edge:Int,scale:Float,n:Int,arrangement:String?,percent:Int,names:Boolean,auto:Boolean,
                               first:Int,stretchX:Int,stretchY:Int,spacing:Int)=
        measureInternal(w,h,edge,scale,n,arrangement,percent,true,names,true,auto,first,stretchX,stretchY,spacing,true)
    private fun measureInternal(w: Int, h: Int, edge: Int, scale: Float, n: Int, arrangement: String?, percent: Int, physical: Boolean, names: Boolean,absolute:Boolean,auto:Boolean,first:Int=0,stretchX:Int=100,stretchY:Int=100,spacing:Int=100,customized:Boolean=false) {
        val start=if(n==0)0 else Math.floorMod(first,n)
        val sx=stretchX.coerceIn(60,100);val sy=stretchY.coerceIn(60,100);val space=spacing.coerceIn(70,100)
        val geometryChanged = !initialized || width != w || height != h || inset != edge ||
            density != scale || count != n || bounds.arrangement != arrangement || bounds.physical != physical || bounds.names != names || bounds.absolute != absolute || bounds.stretchX != sx || bounds.stretchY != sy || bounds.spacing != space || bounds.customized != customized
        val changed=geometryChanged || bounds.first!=start
        if (changed) {
            if (points.size != n * 2) {
                points = FloatArray(n * 2)
                automatic = FloatArray(n * 2)
                cosine = FloatArray(n)
                sine = FloatArray(n)
            }
            bounds = Bounds(w, h, edge, scale, n, arrangement, physical, names,absolute,start,sx,sy,space,customized)
            initialized = true
            // Pure rotation only permutes numbered seats; their baseline fit is identical.
            if(geometryChanged){
            // Trig depends on seat order, not the candidate token size.
            if (n > 1) for (i in 0 until n) {
                val angle = if (arrangement == "horseshoe")
                    Math.toRadians(132 + 276.0 * i / (n - 1))
                else Math.PI * (2.0 * i / n - .5)
                cosine[i] = cos(angle).toFloat()
                sine[i] = sin(angle).toFloat()
            }
            chooseBaseline()
            recommended=if(absolute) ((baseline*100f / max(1,dp(88)) / 10f).toInt()*10).coerceIn(20,160) else 100
            }
        }
        val p=if(absolute){if(auto)recommended else percent.coerceIn(20,160)}else percent.coerceIn(60,140)
        effective=p
        if (changed || p != zoom) {
            val fit = min(width-dp(10), height-dp(labelHeight())) - 2*inset
            face = max(1,min(fit,Math.round((if(absolute)dp(88) else baseline)*p/100f)))
            nodeW = max(1,min(width-2*inset,max(unit,face+dp(10))))
            nodeH = max(1,min(height-2*inset,max(unit,face+dp(labelHeight()))))
            position(nodeW,nodeH)
            if (face > baseline) spread()
            // Resolve collisions in canonical order before assigning seat numbers.
            // Rotating at a large manual scale must not change the underlying geometry.
            if(bounds.absolute&&count>1&&bounds.first!=0){
                points.copyInto(automatic)
                for(i in 0 until count){val target=Math.floorMod(i-bounds.first,count);put(target,automatic[i*2],automatic[i*2+1])}
            }
            points.copyInto(automatic)
            zoom = p
        } else {
            // Layout callers pin manual positions after every measure. Restore defaults
            // even on a cache hit, so an unpinned seat cannot retain a previous pin.
            automatic.copyInto(points)
        }
    }

    fun pin(i: Int, x: Float, y: Float) {
        if (!x.isFinite() || !y.isFinite()) return
        put(i,bound(x*width,width,nodeW),bound(y*height,height,nodeH))
    }

    private fun put(i: Int, x: Float, y: Float) {
        points[2*i] = x
        points[2*i+1] = y
    }
    private fun bound(p: Float, extent: Int, seat: Int): Float {
        val margin = min(extent*.5f,inset+seat*.5f)
        return max(margin,min(extent-margin,p))
    }

    private fun chooseBaseline() {
        grid=false; unit=dp(48)
        var low=0
        var high=dp(if (bounds.physical) 132 else 112)
        while (low<high) {
            val candidate=(low+high+1)/2
            val w=max(unit,candidate+dp(10))
            val h=max(unit,candidate+dp(labelHeight()))
            position(w,h)
            if (if (bounds.physical) visualFits(w,h,candidate) else fits(w,h)) low=candidate else high=candidate-1
        }
        baseline=low
        if (count<2 || baseline>=dp(48)) return
        var best=0
        var bestCols=1
        var bestUnit=unit
        for (c in 1..count) {
            val rows=(count+c-1)/c
            // Grid fallback must respect the same two-axis bounds as the shaped paths,
            // otherwise compact customization could overestimate the auto token diameter.
            val sx=(bounds.stretchX/100f)*(bounds.spacing/100f)
            val sy=(bounds.stretchY/100f)*(bounds.spacing/100f)
            val cw=if(sx==1f)(width-2*inset)/c else ((width-2*inset)*sx/(sx+c-1)).toInt()
            val ch=if(sy==1f)(height-2*inset)/rows else ((height-2*inset)*sy/(sy+rows-1)).toInt()
            val possible=min(cw-dp(12),ch-dp(labelHeight()+2))
            if (possible>best) {
                best=possible; bestCols=c; bestUnit=min(unit,min(cw,ch))
            }
        }
        if (best>baseline) {
            columns=bestCols; grid=true; unit=bestUnit; baseline=min(dp(if (bounds.physical) 104 else 84),best)
        }
    }

    private fun labelHeight() = if (bounds.physical && !bounds.names) 2 else 20

    /** Conservative union of the circular face (including numbered badges)
     * and rectangular maximum-width nameplate strip. Empty corner overlap is
     * allowed and the Android node delegates such empty touches to the next
     * token; visible faces/labels remain distinct at default scale. */
    private fun visualFits(w: Int, h: Int, size: Int): Boolean {
        if (w>width-2*inset || h>height-2*inset) return false
        val radius=size*.51f+dp(1)
        val labelHalf=w*.5f+dp(1)
        val labelH=dp(19)
        for (i in 0 until count) for (j in 0 until i) {
            val dx=abs(x(i)-x(j))
            val dy=y(i)-y(j)
            if (hypot(dx.toDouble(),dy.toDouble())<2*radius) return false
            if (bounds.names) {
                if (dx<2*labelHalf && abs(dy)<labelH+dp(2)) return false
                fun labelTouchesFace(relativeY: Float): Boolean {
                    val nearestX=max(0f,dx-labelHalf)
                    val nearestY=when {
                        relativeY<size*.5f -> size*.5f-relativeY
                        relativeY>size*.5f+labelH -> relativeY-size*.5f-labelH
                        else -> 0f
                    }
                    return hypot(nearestX.toDouble(),nearestY.toDouble())<radius
                }
                if (labelTouchesFace(dy) || labelTouchesFace(-dy)) return false
            }
        }
        return true
    }

    private fun fits(w: Int, h: Int): Boolean {
        if (w>width-2*inset || h>height-2*inset) return false
        for (i in 0 until count) for (j in 0 until i) {
            if (abs(x(i)-x(j))<w+dp(2) && abs(y(i)-y(j))<h+dp(2)) return false
        }
        return true
    }

    /** arc-length lookup for a rounded U. A tall board no longer crowds the central seats. */
    private fun horseshoe(rx:Float,ry:Float,exponent:Double=.79):FloatArray {
        val samples=96
        val xs=FloatArray(samples+1);val ys=FloatArray(samples+1);val length=FloatArray(samples+1)
        for(i in 0..samples){
            val theta=Math.toRadians(135+270.0*i/samples)
            val c=cos(theta);val s=sin(theta)
            xs[i]=(sign(c)*abs(c).pow(exponent)*rx).toFloat()
            ys[i]=(sign(s)*abs(s).pow(exponent)*ry).toFloat()
            if(i>0)length[i]=length[i-1]+hypot((xs[i]-xs[i-1]).toDouble(),(ys[i]-ys[i-1]).toDouble()).toFloat()
        }
        var k=1
        val result=FloatArray(count*2)
        for(i in 0 until count){
            val wanted=length[samples]*i/max(1,count-1)
            while(k<samples&&length[k]<wanted)k++
            val progress=((wanted-length[k-1])/max(.001f,length[k]-length[k-1])).coerceIn(0f,1f)
            result[i*2]=xs[k-1]+(xs[k]-xs[k-1])*progress
            result[i*2+1]=ys[k-1]+(ys[k]-ys[k-1])*progress
        }
        return result
    }

    /** Sample equal arc distances around the physical ellipse from the top.
     * Uniform angles crowd its short-axis ends on tall/wide screens. The
     * legacy measure APIs are deliberately unchanged for exact fixture parity. */
    private fun circle(rx:Float,ry:Float,exponent:Double=1.0):FloatArray {
        val samples=128
        val xs=FloatArray(samples+1);val ys=FloatArray(samples+1);val lengths=FloatArray(samples+1)
        for(i in 0..samples){
            val theta=2.0*Math.PI*i/samples-Math.PI/2
            val c=cos(theta);val s=sin(theta)
            xs[i]=(sign(c)*abs(c).pow(exponent)*rx).toFloat();ys[i]=(sign(s)*abs(s).pow(exponent)*ry).toFloat()
            if(i>0)lengths[i]=lengths[i-1]+hypot((xs[i]-xs[i-1]).toDouble(),(ys[i]-ys[i-1]).toDouble()).toFloat()
        }
        var k=1
        val result=FloatArray(count*2)
        for(i in 0 until count){
            val wanted=lengths[samples]*i/count
            while(k<samples&&lengths[k]<wanted)k++
            val progress=((wanted-lengths[k-1])/max(.001f,lengths[k]-lengths[k-1])).coerceIn(0f,1f)
            result[i*2]=xs[k-1]+(xs[k]-xs[k-1])*progress
            result[i*2+1]=ys[k-1]+(ys[k]-ys[k-1])*progress
        }
        return result
    }
    private fun position(w: Int, h: Int) {
        val cx=width*.5f; val cy=height*.5f
        val rx=max(0f,cx-inset-w*.5f)*(bounds.stretchX/100f)*(bounds.spacing/100f)
        val ry=max(0f,cy-inset-h*.5f)*(bounds.stretchY/100f)*(bounds.spacing/100f)
        // Dense tables gain useful perimeter by progressively filling the rounded corners.
        // Shape evolves continuously with seat count and physical token footprint, retaining
        // equal arc-length spacing and the unchanged small-table ellipse.
        val densityPressure=((count-10)/10f).coerceIn(0f,1f)*(.55f+.45f*(max(w,h).toFloat()/max(1,min(width,height))/.22f).coerceIn(0f,1f))
        val arc=if(!grid&&bounds.absolute&&count>1)when {
            bounds.arrangement=="horseshoe"->horseshoe(rx,ry,.79-.24*densityPressure)
            bounds.customized&&bounds.arrangement=="circle"->circle(rx,ry,1.0-.38*densityPressure)
            else->null
        } else null
        for (i in 0 until count) {
            var px=cx; var py=cy
            if (grid) {
                val row=i/columns
                val rows=(count+columns-1)/columns
                val len=min(columns,count-row*columns)
                val k=if (row%2==0) i%columns else len-1-i%columns
                if (len>1) px=cx+rx*(2f*k/(len-1)-1)
                if (rows>1) py=cy+ry*(2f*row/(rows-1)-1)
            } else if (count>1 && bounds.arrangement=="columns") {
                val left=(count+1)/2
                val n=if (i<left) left else count-left
                px=cx+(if (i<left) -rx else rx)*.78f
                if (n>1){
                    val inColumn=i%left
                    val order=if(bounds.customized&&i>=left)n-1-inColumn else inColumn
                    py=cy+ry*(2f*order/(n-1)-1)
                }
            } else if (arc!=null) {
                px+=arc[i*2];py+=arc[i*2+1]
            } else if (count>1) {
                px+=rx*cosine[i]; py+=ry*sine[i]
            }
            put(i,px,py)
        }
    }

    private fun spread() {
        repeat(12) {
            var changed=false
            for (i in 0 until count) for (j in 0 until i) {
                val dx=x(i)-x(j); val dy=y(i)-y(j)
                val dist=hypot(dx.toDouble(),dy.toDouble()).toFloat()
                val min=face*.94f+dp(3)+(if (abs(dx)<face*.62f) dp(17) else 0)
                if (dist<.01f || dist>=min-.5f) continue
                val by=(min-dist)*.5f/dist
                put(j,bound(x(j)-by*dx,width,nodeW),bound(y(j)-by*dy,height,nodeH))
                put(i,bound(x(i)+by*dx,width,nodeW),bound(y(i)+by*dy,height,nodeH))
                changed=true
            }
            if (!changed) return
        }
    }
}

