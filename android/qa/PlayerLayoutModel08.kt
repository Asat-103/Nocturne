package com.pocketgrimoire.v2.nativeapp
import android.content.SharedPreferences
import java.lang.reflect.Proxy
import org.json.JSONObject

fun main(){
    val stored=HashMap<String,Any?>()
    @Suppress("UNCHECKED_CAST")
    fun prefs():SharedPreferences {
        lateinit var editor:SharedPreferences.Editor
        editor=Proxy.newProxyInstance(SharedPreferences.Editor::class.java.classLoader,arrayOf(SharedPreferences.Editor::class.java)){_,m,a->
            when(m.name){"putString","putBoolean"->{stored[a[0] as String]=a[1];editor};"commit"->true;else->null}
        } as SharedPreferences.Editor
        return Proxy.newProxyInstance(SharedPreferences::class.java.classLoader,arrayOf(SharedPreferences::class.java)){_,m,a->
            when(m.name){"getString","getBoolean"->stored[a[0] as String]?:a[1];"edit"->editor;else->null}
        } as SharedPreferences
    }
    fun model():UiPersonalization=UiPersonalization::class.java.getDeclaredConstructor(SharedPreferences::class.java)
        .apply{isAccessible=true}.newInstance(prefs())
    val m=model();val default=m.toJson();check(JSONObject(default).getInt("version")==7)
    check(!m.infoAttachRight())
    var checks=2
    for(i in 0..199){
        m.reset()
        val order=m.infoOrder().let{if(i%2==0)it else listOf(it[1],it[0])+it.drop(2)}
        val sizes=if(i%3==0)mapOf("bluffs" to 6) else emptyMap()
        val selected=i%4==0
        m.applyInfoLayout(order,sizes,selected)
        check(m.infoAttachRight()==selected);checks++
        val json=m.toJson();val raw=JSONObject(json)
        check(raw.getInt("version")==if(selected)9 else 7);checks++
        check(model().infoAttachRight()==selected);checks++
        if(selected){
            check(raw.getBoolean("infoAttachRight"));checks++
            val legacy=JSONObject(json).put("version",8).apply{remove("infoAttachRight")}
            m.importJson(legacy.toString());check(!m.infoAttachRight());checks++
            m.importJson(json);check(m.toJson()==json);checks++
            val bad=JSONObject(json).put("infoAttachRight","true").toString()
            try{m.importJson(bad);error("Accepted malformed side preference")}catch(_:IllegalArgumentException){checks++}
            check(m.toJson()==json);checks++
            m.applyInfoLayout(order,sizes);check(m.infoAttachRight());checks++
        }
    }
    m.reset();check(m.toJson()==default);checks++
    val moreDefault=m.moreOrder()
    val reorder=moreDefault.reversed()
    m.applyMoreOrder(reorder)
    val more=m.toJson();check(JSONObject(more).getInt("version")==10);checks++
    check(model().moreOrder()==reorder);checks++
    check(!JSONObject(more).getBoolean("infoAttachRight"));checks++
    m.importJson(more);check(m.toJson()==more);checks++
    val badMore=JSONObject(more).put("moreOrder",org.json.JSONArray(listOf("unknown"))).toString()
    try{m.importJson(badMore);error("Accepted malformed More order")}catch(_:IllegalArgumentException){checks++}
    check(m.toJson()==more);checks++
    m.reset();check(m.moreOrder()==moreDefault&&m.toJson()==default);checks++
    println("Info attachment side and More ordering backup/transaction fixture: $checks checks passed")
}
