package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.text.Html
import android.view.View
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.Collections
import java.util.Locale
import com.pocketgrimoire.v2.nativeapp.ScriptTools.ORIGIN
import com.pocketgrimoire.v2.nativeapp.ScriptTools.definitelyOffline
import com.pocketgrimoire.v2.nativeapp.ScriptTools.iconAction
import com.pocketgrimoire.v2.nativeapp.ScriptTools.cleanNote
import com.pocketgrimoire.v2.nativeapp.ScriptTools.tagLabels
import com.pocketgrimoire.v2.nativeapp.ScriptTools.canonicalSource
import com.pocketgrimoire.v2.nativeapp.ScriptTools.catalogueScript
import com.pocketgrimoire.v2.nativeapp.ScriptTools.officialEdition
import com.pocketgrimoire.v2.nativeapp.ScriptTools.officialScript
import com.pocketgrimoire.v2.nativeapp.ScriptTools.sameOfficial
import com.pocketgrimoire.v2.nativeapp.ScriptTools.officialSaved
import com.pocketgrimoire.v2.nativeapp.ScriptTools.setOfficialSaved
import com.pocketgrimoire.v2.nativeapp.ScriptTools.saved
import com.pocketgrimoire.v2.nativeapp.ScriptTools.unsave
import com.pocketgrimoire.v2.nativeapp.ScriptTools.styleSave
import com.pocketgrimoire.v2.nativeapp.ScriptTools.saveIcon
import com.pocketgrimoire.v2.nativeapp.ScriptTools.localItem
import com.pocketgrimoire.v2.nativeapp.ScriptTools.inferType
import com.pocketgrimoire.v2.nativeapp.ScriptTools.add
import com.pocketgrimoire.v2.nativeapp.ScriptTools.get
import com.pocketgrimoire.v2.nativeapp.ScriptTools.open
import com.pocketgrimoire.v2.nativeapp.ScriptTools.CataloguePage
import com.pocketgrimoire.v2.nativeapp.ScriptTools.ExplorerState
import com.pocketgrimoire.v2.nativeapp.ScriptTools.meta
import com.pocketgrimoire.v2.nativeapp.ScriptTools.prependMeta
import com.pocketgrimoire.v2.nativeapp.ScriptTools.publicOnly
import com.pocketgrimoire.v2.nativeapp.ScriptTools.roleLines

/** Public catalogue metadata and saved-script identity, separate from private grimoire players. */
internal object ScriptCatalogueData {
    private val versionPattern=Regex("[A-Za-z0-9._-]{1,64}")
    private val officialNamePattern=Regex("[^a-z0-9]")
    private val standardTeams=setOf("townsfolk","outsider","minion","demon")
    @JvmStatic fun definitelyOffline(a:Context):Boolean{
        return try{
            val cm=a.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager?:return false
            val n=cm.activeNetwork?:return true
            val cap=cm.getNetworkCapabilities(n)
            cap!=null&&!cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }catch(_:RuntimeException){false}
    }
    @JvmStatic fun cleanNote(text:String?):String{
        if(text==null)return ""
        val raw=if(text.length>20000)text.substring(0,20000)else text
        return Html.fromHtml(raw,Html.FROM_HTML_MODE_LEGACY).toString().trim{it<=' '}
    }
    @JvmStatic fun tagLabels(value:Any?):JSONArray{
        val out=JSONArray()
        if(value is JSONArray)for(i in 0 until Math.min(100,value.length())){
            val tag=value.opt(i)
            val label=when(tag){is JSONObject->tag.optString("name",tag.optString("label"));is String->tag;else->""}.trim{it<=' '}
            if(label.isNotEmpty())out.put(label)
        }else if(value is String&&value.trim{it<=' '}.isNotEmpty())out.put(value.trim{it<=' '})
        return out
    }
    @JvmStatic fun canonicalSource(m:JSONObject):String{
        val id=m.optInt("catalogue_id",0);val version=m.optString("catalogue_version")
        if(id<=0||!versionPattern.matches(version))return ""
        return ORIGIN+"/script/$id/$version"
    }
    @JvmStatic fun catalogueScript(item:JSONObject):JSONArray?{
        val content=item.optJSONArray("content")?:return null
        val script=publicOnly(content);val m=meta(script)
        return try{
            if(m.optString("name").isEmpty())m.put("name",item.optString("name","Untitled"))
            if(m.optString("author").isEmpty())m.put("author",item.optString("author",""))
            val kind=item.optString("script_type")
            if(kind=="Full"||kind=="Teensyville")m.put("script_type",kind)
            val notes=item.optString("notes",item.optString("description",m.optString("notes")));if(notes.isNotEmpty())m.put("notes",cleanNote(notes))
            val tags=tagLabels(if(item.has("tags"))item.opt("tags")else m.opt("tags"));if(tags.length()>0)m.put("tags",tags)
            val id=item.optInt("script_id",m.optInt("catalogue_id",0));val version=item.optString("version",m.optString("catalogue_version"))
            if(id>0&&versionPattern.matches(version)){m.put("catalogue_id",id);m.put("catalogue_version",version)}
            if(item.has("score"))m.put("score",item.optInt("score"))
            prependMeta(script,m)
        }catch(_:Exception){script}
    }
    @JvmStatic fun officialEdition(title:String?):String?{
        val clean=title?.lowercase(Locale.ROOT)?.replace("&","and")?.replace(officialNamePattern,"")?:""
        return when(clean){"troublebrewing","tb"->"tb";"badmoonrising","bmr"->"bmr";"sectsandviolets","sectsviolets","snv"->"snv";else->null}
    }
    @JvmStatic fun officialScript(data:GrimoireData,edition:String):JSONArray{
        val a=JSONArray();val m=JSONObject()
        GrimoireData.put(m,"id","_meta");GrimoireData.put(m,"name",GrimoireData.EDITIONS[edition]);GrimoireData.put(m,"author","The Pandemonium Institute");GrimoireData.put(m,"script_type","Full");a.put(m)
        for(role in data.official.values)if(edition==role.edition&&role.team!="traveller")a.put(if(role.id in data.downloadedOfficial)GrimoireData.cloneObj(role.raw) else role.id)
        return a
    }
    @JvmStatic fun sameOfficial(data:GrimoireData,script:JSONArray?,edition:String?):Boolean{
        if(script==null||edition==null)return false
        val m=meta(script);if(listOf("firstNight","otherNight","bootlegger").any{(m.optJSONArray(it)?.length()?:0)>0})return false
        val ids=HashSet<String>();val expected=HashSet<String>()
        for(i in 0 until script.length()){
            val e=script.opt(i);val id=GrimoireData.idOf(e);if(id=="_meta")continue
            val role=data.official[id];if(role!=null&&role.team=="traveller")continue
            if(e is JSONObject&&e.length()>1){
                if(id !in data.downloadedOfficial||role==null||ScriptCatalogue.canonicalJson(e)!=ScriptCatalogue.canonicalJson(role.raw))return false
            }
            ids.add(id)
        }
        val official=officialScript(data,edition);for(i in 1 until official.length())expected.add(GrimoireData.idOf(official.opt(i)))
        return ids==expected
    }
    @JvmStatic fun officialSaved(data:GrimoireData,edition:String?):Boolean=when(edition){"tb"->!data.hideOfficialTb;"bmr"->!data.hideOfficialBmr;"snv"->!data.hideOfficialSnv;else->false}
    @JvmStatic fun setOfficialSaved(data:GrimoireData,edition:String?,saved:Boolean){
        when(edition){"tb"->data.hideOfficialTb=!saved;"bmr"->data.hideOfficialBmr=!saved;"snv"->data.hideOfficialSnv=!saved}
        data.save()
    }
    @JvmStatic fun saved(data:GrimoireData,script:JSONArray?):Boolean{
        if(script==null)return false
        val edition=officialEdition(meta(script).optString("name"));if(sameOfficial(data,script,edition))return officialSaved(data,edition)
        for(i in 0 until data.library.length()){val item=data.library.optJSONArray(i);if(item!=null&&GrimoireData.sameScript(item,script))return true}
        return false
    }
    @JvmStatic fun unsave(data:GrimoireData,script:JSONArray){
        val edition=officialEdition(meta(script).optString("name"))
        if(sameOfficial(data,script,edition)){setOfficialSaved(data,edition,false);return}
        for(i in data.library.length()-1 downTo 0){val entry=data.library.optJSONArray(i)
            if(entry!=null&&GrimoireData.sameScript(entry,script)){val key="saved:"+GrimoireData.scriptIdentity(entry);data.scriptOrder.remove(key);data.hiddenScripts.remove(key);data.library.remove(i)}}
        data.save()
    }
    @JvmStatic fun styleSave(v:TextView,state:Boolean){
        IconGlyph.apply(v,if(state)"material:bookmark" else "material:bookmark_border",MainActivity.GOLD,24,false)
        v.isSelected=state;v.contentDescription=if(state)"Unsave script (saved)" else "Save script (not saved)"
    }
    @JvmStatic fun saveIcon(a:Activity,data:GrimoireData,script:JSONArray?,save:java.util.function.Consumer<JSONArray>,after:Runnable?):View{
        val v=iconAction(a,"material:bookmark_border","Save script",Runnable{}) as TextView
        v.tag=script;v.isEnabled=script!=null;styleSave(v,saved(data,script))
        v.setOnClickListener{
            if(script!=null){
                if(saved(data,script))unsave(data,script)
                else{val official=officialEdition(meta(script).optString("name"));if(sameOfficial(data,script,official))setOfficialSaved(data,official,true)else save.accept(script)}
                styleSave(v,saved(data,script));after?.run()
            }
        };return v
    }
    @JvmStatic fun localItem(data:GrimoireData,script:JSONArray):JSONObject{
        val m=meta(script);val item=JSONObject();val title=m.optString("name","Untitled")
        GrimoireData.put(item,"name",title);GrimoireData.put(item,"author",m.optString("author"))
        GrimoireData.put(item,"script_type",m.optString("script_type",inferType(data,script)));GrimoireData.put(item,"content",script)
        GrimoireData.put(item,"version",m.optString("catalogue_version"));GrimoireData.put(item,"script_id",m.optInt("catalogue_id"))
        if(m.has("score"))GrimoireData.put(item,"score",m.optInt("score"));if(m.has("notes"))GrimoireData.put(item,"notes",m.optString("notes"));if(m.has("tags"))GrimoireData.put(item,"tags",m.opt("tags"))
        return item
    }
    @JvmStatic fun inferType(data:GrimoireData,script:JSONArray):String{
        val known=meta(script).optString("script_type");if(known=="Full"||known=="Teensyville")return known
        val count=roleLines(data,script).count{it.team in standardTeams}
        return if(count>0&&count<=13)"Teensyville" else "Full"
    }
}

internal open class NativeCataloguePage(
    @JvmField val key:String,@JvmField val page:Int,@JvmField val count:Int,
    @JvmField val previous:String?,@JvmField val next:String?,prefix:List<String>,@JvmField val storedAt:Long
){
    @JvmField val prefix:List<String> = Collections.unmodifiableList(ArrayList(prefix))
    fun cards():List<JSONObject>{
        val cards=ArrayList<JSONObject>()
        for(json in prefix)try{cards.add(JSONObject(json))}catch(_:JSONException){}
        return cards
    }
}
internal open class NativeCatalogueCache{
    companion object{
        const val MAX_ENTRIES=6
        const val MAX_PAGE_CHARS=2_000_000
        const val TTL_MS=15*60_000L
        const val STALE_TTL_MS=7*24*60*60_000L
        fun capacity(viewport:Int,rowHeight:Int)=Math.max(4,Math.min(50,4*Math.ceil(Math.max(1,viewport).toDouble()/Math.max(1,rowHeight)).toInt()))
    }
    @JvmField val entries=LinkedHashMap<String,CataloguePage>(8,.75f,true)
    @Synchronized fun get(key:String,now:Long):CataloguePage?{
        val p=stale(key,now)
        return p?.takeIf{now-it.storedAt<=TTL_MS}
    }
    @Synchronized fun stale(key:String,now:Long):CataloguePage?{
        val p=entries[key]
        if(p!=null&&(now<p.storedAt||now-p.storedAt>STALE_TTL_MS)){entries.remove(key);return null}
        return p
    }
    @Synchronized fun put(key:String,page:Int,count:Int,previous:String?,next:String?,cards:List<JSONObject>,limit:Int,now:Long){
        val prefix=ArrayList<String>();var chars=0
        for(card in cards){
            if(prefix.size>=Math.min(50,Math.max(0,limit)))break
            val json=card.toString();if(chars+json.length>MAX_PAGE_CHARS)break
            prefix.add(json);chars+=json.length
        }
        if(cards.isNotEmpty()&&prefix.isEmpty())return
        entries[key]=CataloguePage(key,page,count,previous,next,prefix,now)
        while(entries.size>MAX_ENTRIES)entries.remove(entries.keys.iterator().next())
    }
}
internal open class NativeExplorerState(
    @JvmField val search:String,@JvmField val author:String,@JvmField val include:String,@JvmField val exclude:String,
    @JvmField val mono:Boolean,@JvmField val homebrew:Boolean,@JvmField val type:Int,@JvmField val sort:Int,
    @JvmField val query:String,@JvmField val url:String,@JvmField val page:Int,@JvmField val scroll:Int
){
    fun position(url:String,page:Int,scroll:Int)=ExplorerState(search,author,include,exclude,mono,homebrew,type,sort,query,url,page,Math.max(0,scroll))
}
