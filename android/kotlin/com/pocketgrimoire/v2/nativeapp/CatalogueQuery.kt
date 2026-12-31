package com.pocketgrimoire.v2.nativeapp

import java.util.Locale

/**
 * Shared catalogue query and pagination value policy, independent of Android UI.
 * Search words are normalized exactly as the V8 Java implementation; calculate
 * once per filter transaction instead of splitting N times per visible catalogue.
 */
internal object CatalogueQuery {
    private val whitespace=Regex("\\s+")
    fun trim(value:String)=value.trim{it<=' '}
    fun fold(value:String?)=trim(value.orEmpty()).lowercase(Locale.ROOT)
    fun words(value:String?):List<String> = fold(value).split(whitespace)
    fun accepts(haystack:String,terms:List<String>)=terms.all{haystack.contains(it)}
    fun pages(count:Int,size:Int)=maxOf(1,(count+size-1)/size)
    fun <T> page(rows:List<T>,index:Int,size:Int):MutableList<T> {
        val start=(index.coerceIn(1,pages(rows.size,size))-1)*size
        return ArrayList(rows.subList(minOf(rows.size,start),minOf(rows.size,start+size)))
    }
}

