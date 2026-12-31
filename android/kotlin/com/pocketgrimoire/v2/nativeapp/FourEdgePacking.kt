package com.pocketgrimoire.v2.nativeapp

/** Capacity-aware perimeter packing; legacy 0–1000 anchors remain on the right. */
object FourEdgePacking {
    const val RIGHT=0;const val LEFT=1;const val TOP=2;const val BOTTOM=3;const val UNIT=1001
    @JvmStatic fun edge(packed:Int)=(packed/UNIT).coerceIn(0,3)
    @JvmStatic fun anchor(packed:Int)=(packed%UNIT).coerceIn(0,1000)
    @JvmStatic fun pack(side:Int,anchor:Int)=side.coerceIn(0,3)*UNIT+anchor.coerceIn(0,1000)
    @JvmStatic fun vertical(e:Int)=e==RIGHT||e==LEFT
    class Slot(@JvmField val side:Int,@JvmField val x:Int,@JvmField val y:Int,@JvmField val size:Int,@JvmField val packed:Int)
    @JvmStatic fun nearestEdge(x:Float,y:Float,w:Int,h:Int,previous:Int):Int{
        val d=floatArrayOf(w-x,x,y,h-y);var best=previous.coerceIn(0,3)
        for(i in 0..3)if(d[i]<d[best]-3)best=i
        return best
    }
    @JvmStatic fun point(x:Float,y:Float,w:Int,h:Int,size:Int,gap:Int,previous:Int):Int{
        val side=nearestEdge(x,y,w,h,previous);val inset=size+gap;val len=(if(vertical(side))h else w)-2*inset
        val pos=if(vertical(side))h-y-inset-size*.5f else x-inset-size*.5f
        return pack(side,if(len<=size)500 else Math.round(1000*pos/(len-size)))
    }
    @JvmStatic fun layout(ids:List<String>,saved:Map<String,Int?>,width:Int,height:Int,size:Int,gap:Int,moving:String?,destination:Int?):Map<String,Slot>{
        val out=LinkedHashMap<String,Slot>();if(width<=0||height<=0||size<=0)return out
        val inset=size+maxOf(0,gap)
        val lengths=intArrayOf(maxOf(0,height-2*inset),maxOf(0,height-2*inset),maxOf(0,width-2*inset),maxOf(0,width-2*inset))
        val groups=Array(4){ArrayList<String>()};val wants=HashMap<String,Int>();val priority=ArrayList(ids)
        if(moving!=null&&priority.remove(moving))priority.add(0,moving)
        for(id in priority){
            val n=if(id==moving&&destination!=null)destination else saved[id];val side=if(n==null)RIGHT else edge(n)
            val choices=if(side==TOP||side==BOTTOM)intArrayOf(side,if(side==TOP)BOTTOM else TOP,RIGHT,LEFT) else intArrayOf(side,if(side==LEFT)RIGHT else LEFT,TOP,BOTTOM)
            val chosen=choices.firstOrNull{groups[it].size<lengths[it]/size}?:continue
            groups[chosen].add(id);if(n!=null&&side==chosen)wants[id]=anchor(n)else if(chosen!=side)wants[id]=500
        }
        for(e in 0..3){
            groups[e].sortBy{ids.indexOf(it)}
            val target=if(moving!=null&&destination!=null&&moving in groups[e])Math.round(maxOf(0,lengths[e]-size)*anchor(destination)/1000f)else null
            val slots=PullTabPacking.layout(groups[e],wants,lengths[e],size,gap,moving,target)
            for((id,p) in slots){
                val x:Int;val y:Int
                if(vertical(e)){x=if(e==RIGHT)width-size else 0;y=height-inset-size-p}else{x=inset+p;y=if(e==TOP)0 else height-size}
                val normalized=if(lengths[e]==size)500 else Math.round(1000f*p/maxOf(1,lengths[e]-size))
                out[id]=Slot(e,x,y,size,pack(e,normalized))
            }
        }
        return out
    }
}
