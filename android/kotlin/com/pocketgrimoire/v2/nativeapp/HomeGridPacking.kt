package com.pocketgrimoire.v2.nativeapp

import java.util.Collections

/** Ordered native-grid packing with stable keys and deterministic non-overlapping spans. */
internal object HomeGridPacking {
    class Cell(@JvmField val col:Int,@JvmField val row:Int,@JvmField val width:Int,@JvmField val height:Int)
    class Layout(c:Map<String,Cell>,@JvmField val rows:Int){@JvmField val cells:Map<String,Cell> = Collections.unmodifiableMap(c)}
    @JvmStatic fun spanWidth(size:Int)=when(size){2,3->2;4,6->3;else->1}
    @JvmStatic fun spanHeight(size:Int)=if(size==3||size==5||size==6)2 else 1
    @JvmStatic fun sizeLabel(size:Int)="${spanWidth(size)} × ${spanHeight(size)}"
    @JvmStatic fun pack(keys:List<String>,sizes:Map<String,Int>,columns:Int):Layout{
        require(columns in 1..12&&keys.size<=1000&&keys.toSet().size==keys.size){"Invalid grid"}
        val used=ArrayList<BooleanArray>();val result=LinkedHashMap<String,Cell>();var start=0;var height=0
        for(key in keys){
            val size=(sizes[key]?:1).let{if(it in 1..6)it else 1}
            val w=minOf(columns,spanWidth(size));val h=spanHeight(size)
            var i=start
            while(true){
                val row=i/columns;val col=i%columns
                if(col+w>columns){i++;continue}
                while(used.size<row+h)used.add(BooleanArray(columns))
                var fits=true
                for(y in row until row+h)for(x in col until col+w)if(used[y][x])fits=false
                if(!fits){i++;continue}
                for(y in row until row+h)for(x in col until col+w)used[y][x]=true
                result[key]=Cell(col,row,w,h);height=maxOf(height,row+h);start=i+1;break
            }
        }
        return Layout(result,height)
    }
}
