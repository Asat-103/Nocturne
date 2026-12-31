package com.pocketgrimoire.v2.nativeapp

/** One-axis monotonic packing with a pinned moving target and cover breathing room. */
object PullTabPacking {
    @JvmStatic fun layout(input:List<String>?,normalized:Map<String,Int?>?,railHeight:Int,tabHeight:Int,gap:Int,movingId:String?,desiredBottom:Int?):Map<String,Int>{
        val out=LinkedHashMap<String,Int>()
        if(input.isNullOrEmpty()||railHeight<tabHeight||tabHeight<=0)return out
        val maxBottom=maxOf(0,railHeight-tabHeight);val space=maxOf(0,gap)
        val count=minOf(input.size,railHeight/tabHeight);if(count<=0)return out
        val ids=ArrayList(input.subList(0,count))
        if(movingId!=null&&movingId in input&&movingId !in ids)ids[count-1]=movingId
        val ideal=HashMap<String,Int>();val sourceIndex=HashMap<String,Int>()
        var off=minOf(maxOf(0,space/2),maxBottom)
        for(i in ids.indices.reversed()){
            val id=ids[i];sourceIndex[id]=i;val n=normalized?.get(id)
            val want=if(n==null)off else Math.round(maxBottom*clamp(n,0,1000)/1000f)
            ideal[id]=clamp(want,0,maxBottom)
            if(i>0)off+=tabHeight+space+coverExtra(id,ids[i-1],space)
        }
        if(movingId!=null&&movingId in ideal&&desiredBottom!=null)ideal[movingId]=clamp(desiredBottom,0,maxBottom)
        ids.sortWith(compareBy<String>{ideal.getValue(it)}.thenByDescending{sourceIndex.getValue(it)})
        val free=maxOf(0,maxBottom-(count-1)*tabHeight)
        val extraCount=(1 until count).count{ids[it]=="Cover"||ids[it-1]=="Cover"}
        val gapUnits=count-1+extraCount*2;val fittingGap=if(gapUnits==0)0 else minOf(space,free/gapUnits)
        val lower=IntArray(count);val upper=IntArray(count);val positions=IntArray(count);val separation=IntArray(count)
        for(i in 1 until count){separation[i]=tabHeight+fittingGap+coverExtra(ids[i],ids[i-1],fittingGap);lower[i]=lower[i-1]+separation[i]}
        upper[count-1]=maxBottom;for(i in count-2 downTo 0)upper[i]=upper[i+1]-separation[i+1]
        val anchor=if(movingId==null)-1 else ids.indexOf(movingId)
        if(anchor<0){
            for(i in 0 until count)positions[i]=clamp(ideal.getValue(ids[i]),maxOf(lower[i],if(i==0)0 else positions[i-1]+separation[i]),upper[i])
        }else{
            positions[anchor]=clamp(ideal.getValue(ids[anchor]),lower[anchor],upper[anchor])
            for(i in anchor-1 downTo 0)positions[i]=clamp(ideal.getValue(ids[i]),lower[i],minOf(upper[i],positions[i+1]-separation[i+1]))
            for(i in anchor+1 until count)positions[i]=clamp(ideal.getValue(ids[i]),maxOf(lower[i],positions[i-1]+separation[i]),upper[i])
        }
        for(i in ids.indices)out[ids[i]]=positions[i]
        return out
    }
    private fun coverExtra(a:String,b:String,gap:Int)=if(a=="Cover"||b=="Cover")gap*2 else 0
    @JvmStatic fun normalizedPositions(positions:Map<String?,Int?>?,railHeight:Int,tabHeight:Int):Map<String,Int>{
        val out=LinkedHashMap<String,Int>();val maxBottom=maxOf(0,railHeight-tabHeight)
        if(positions!=null)for((k,v) in positions)if(k!=null&&v!=null)out[k]=if(maxBottom==0)0 else clamp(Math.round(1000f*v/maxBottom),0,1000)
        return out
    }
    @JvmStatic fun clamp(n:Int,lo:Int,hi:Int)=minOf(hi,maxOf(lo,n))
}
