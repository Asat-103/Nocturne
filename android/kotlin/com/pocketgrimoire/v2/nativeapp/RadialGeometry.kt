package com.pocketgrimoire.v2.nativeapp

import kotlin.math.*

/** Window-local polar geometry. The origin is immutable: the actual player token centre. */
internal object RadialGeometry {
    const val SAMPLES=144
    private const val TAU=2*PI
    data class Position(val x:Float,val y:Float,val radius:Float,val angle:Double)
    data class Layout(val x:Float,val y:Float,val tokenRadius:Float,val ring:Float,val targets:List<Position>,val guard:Float,val reach:Float) {
        fun direct(px:Float,py:Float)=targets.indexOfFirst{hypot(px-it.x,py-it.y)<=it.radius}
        fun direction(px:Float,py:Float):Int {
            val dx=px-x;val dy=py-y;val distance=hypot(dx,dy)
            if(distance<guard||distance>reach)return -1
            val angle=atan2(dy.toDouble(),dx.toDouble())
            val best=targets.indices.minByOrNull{angularDistance(angle,targets[it].angle)}?:return -1
            val target=targets[best]
            // Angular capture follows the button's direction even when the finger is beside it.
            // Unoccupied sectors retain an explicit cancel gap rather than mapping the whole circle.
            val tolerance=max(Math.toRadians(18.0),atan2(target.radius.toDouble(),ring.toDouble())+Math.toRadians(10.0)).coerceAtMost(Math.toRadians(35.0))
            return if(angularDistance(angle,target.angle)<=tolerance)best else -1
        }
    }
    private fun angularDistance(a:Double,b:Double)=abs(atan2(sin(a-b),cos(a-b)))
    private fun angle(step:Double)=step*TAU/SAMPLES-PI*.5
    fun layout(w:Float,h:Float,density:Float,x:Float,y:Float,tokenRadius:Float,count:Int):Layout? {
        if(w<=0||h<=0||density<=0||count !in 1..5||!x.isFinite()||!y.isFinite())return null
        val pad=8*density;val gap=5*density;val token=max(0f,tokenRadius)
        val maxRing=min(hypot(w,h),token+230*density)
        for(size in 31 downTo 20 step 1){
            val r=size*density
            val minRing=max(token+r+gap,(2*r+gap)/(2*sin(PI/max(2,count))).toFloat())
            var ring=minRing
            while(ring<=maxRing+.5f){
                val valid=BooleanArray(SAMPLES){i->
                    val a=angle(i.toDouble());val cx=x+ring*cos(a).toFloat();val cy=y+ring*sin(a).toFloat()
                    cx>=pad+r&&cx<=w-pad-r&&cy>=pad+r&&cy<=h-pad-r
                }
                val minStep=ceil(2*asin(((2*r+gap)/(2*ring)).toDouble().coerceIn(0.0,1.0))*SAMPLES/TAU).toInt().coerceAtLeast(1)
                val slots=choose(valid,minStep,count)
                if(slots!=null){
                    val targets=slots.map{i->val a=angle(i);Position(x+ring*cos(a).toFloat(),y+ring*sin(a).toFloat(),r,a)}
                    return Layout(x,y,token,ring,targets,token+9*density,ring+r+55*density)
                }
                ring+=5*density
            }
        }
        return null
    }
    private fun choose(valid:BooleanArray,minimum:Int,n:Int):List<Double>? {
        if(valid.all{it})return List(n){it*SAMPLES.toDouble()/n}
        if(valid.none{it})return null
        var bestStart=-1;var bestLen=0
        for(start in valid.indices)if(valid[start]&&!valid[(start+SAMPLES-1)%SAMPLES]){
            var len=1;while(len<SAMPLES&&valid[(start+len)%SAMPLES])len++
            if(len>bestLen){bestStart=start;bestLen=len}
        }
        val required=(n-1)*minimum
        if(bestLen>required&&required<=SAMPLES-minimum){
            val span=min(bestLen-1,min(SAMPLES-minimum, max(required,(n-1)*20)))
            val first=bestStart+(bestLen-1-span)/2.0
            return if(n==1)listOf(first)else List(n){first+span.toDouble()*it/(n-1)}
        }
        // A narrow rectangular pane can offer two separated safe arcs. Keep angular
        // separation exact and select only valid samples rather than shifting the origin.
        for(start in valid.indices)if(valid[start]){
            val result=ArrayList<Double>();result.add(start.toDouble());var next=start+minimum
            while(result.size<n&&next<=start+SAMPLES-minimum){
                if(valid[next%SAMPLES]){result.add(next.toDouble());next+=minimum}else next++
            }
            if(result.size==n)return result
        }
        return null
    }
}
