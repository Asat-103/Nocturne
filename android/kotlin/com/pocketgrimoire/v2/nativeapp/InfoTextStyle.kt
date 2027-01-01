package com.pocketgrimoire.v2.nativeapp

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan

/** Restricted local inline styling. No HTML, links, images or executable markup. */
object InfoTextStyle {
    private val spans=Regex("(?s)\\*\\*(.+?)\\*\\*|__(.+?)__|\\*(.+?)\\*")
    @JvmStatic fun plain(raw:String):String=spans.replace(raw){m->m.groups[1]?.value?:m.groups[2]?.value?:m.groups[3]?.value.orEmpty()}
    @JvmStatic fun styled(raw:String):CharSequence{
        val out=SpannableStringBuilder();var from=0
        for(m in spans.findAll(raw)){
            out.append(raw.substring(from,m.range.first))
            val start=out.length
            val word=m.groups[1]?.value?:m.groups[2]?.value?:m.groups[3]?.value.orEmpty()
            out.append(word)
            val format=when{m.groups[1]!=null->StyleSpan(Typeface.BOLD);m.groups[2]!=null->UnderlineSpan();else->StyleSpan(Typeface.ITALIC)}
            out.setSpan(format,start,out.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            from=m.range.last+1
        }
        out.append(raw.substring(from));return out
    }
    @JvmStatic fun hasStyle(raw:String)=spans.containsMatchIn(raw)

    data class Edit(val start:Int,val end:Int,val replacement:String,val selectionStart:Int,val selectionEnd:Int)
    /** Convert the currently selected range without replacing the Editable or
     * touching the IME. An already formatted complete word can be restyled or
     * returned to plain text without leaving nested delimiter debris. */
    @JvmStatic fun formatSelection(raw:String,from:Int,to:Int,marker:String):Edit?{
        if(marker !in listOf("**","*","__",""))return null
        var left=minOf(from,to)
        var right=maxOf(from,to)
        if(left<0||right>raw.length||right<=left)return null
        for(m in spans.findAll(raw)){
            val group=m.groups[1]?:m.groups[2]?:m.groups[3]?:continue
            if(left==group.range.first&&right==group.range.last+1){
                left=m.range.first;right=m.range.last+1;break
            }
        }
        val chosen=plain(raw.substring(left,right))
        val replacement=marker+chosen+marker
        if(raw.length-(right-left)+replacement.length>500)return null
        return Edit(left,right,replacement,left+marker.length,left+marker.length+chosen.length)
    }
}

/** Saved independent ordering for built-in and custom card tiles. Existing
 * custom indices remain stable; deletion remaps only the subsequent indices. */
object InfoTokenOrdering {
    @JvmStatic fun reconcile(saved:List<String>,builtins:Int,custom:Int):List<String>{
        val available=(0 until builtins).map{"builtin:$it"}+(0 until custom).map{"custom:$it"}
        return (saved.filter{it in available}.distinct()+available.filter{it !in saved})
    }
    @JvmStatic fun move(order:List<String>,source:String,target:String):List<String>{
        val out=order.toMutableList();val from=out.indexOf(source);val to=out.indexOf(target)
        if(from>=0&&to>=0&&from!=to){out.removeAt(from);out.add(to,source)}
        return out
    }
    @JvmStatic fun deleted(order:List<String>,index:Int):List<String> =order.mapNotNull{key->
        val custom=key.takeIf{it.startsWith("custom:")}?.substringAfter(':')?.toIntOrNull()
        when{custom==null->key;custom==index->null;custom>index->"custom:${custom-1}";else->key}
    }
}
