package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** Small disposable cache of public catalogue pages. Never changes Saved scripts.
 * Cache reads and writes belong on the catalogue worker, not the UI thread. */
internal class ScriptCatalogueDiskCache(context:Context) {
    private val root=File(context.cacheDir,"script-catalogue-v2")
    companion object {
        private const val MAX_BYTES=2_500_000L
        private const val TOTAL_BYTES=8_000_000L
        private val lock=Any()
        private fun name(key:String)=MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}+".json"
    }
    private fun file(key:String)=File(root,name(key))
    fun get(key:String,now:Long):ScriptTools.CataloguePage?=synchronized(lock){
        val target=file(key)
        try{
            if(!target.isFile||target.length() !in 1L..MAX_BYTES)return@synchronized null
            val raw=AtomicFile(target).readFully();if(raw.size.toLong()>MAX_BYTES)return@synchronized null
            val json=JSONObject(String(raw,Charsets.UTF_8));if(json.optString("key")!=key)return@synchronized null
            val time=json.optLong("storedAt",-1L);val page=json.optInt("page",0);val count=json.optInt("count",-1)
            if(time<=0L||time>now||now-time>NativeCatalogueCache.STALE_TTL_MS||page<1||count<0){target.delete();return@synchronized null}
            val rows=json.optJSONArray("cards")?:return@synchronized null
            if(rows.length()>50)return@synchronized null
            val cards=ArrayList<String>();var chars=0
            for(i in 0 until rows.length()){
                val card=rows.optString(i);chars+=card.length;if(chars>NativeCatalogueCache.MAX_PAGE_CHARS)return@synchronized null
                JSONObject(card);cards.add(card)
            }
            target.setLastModified(now)
            ScriptTools.CataloguePage(key,page,count,json.optString("previous").takeIf{it.isNotEmpty()},json.optString("next").takeIf{it.isNotEmpty()},cards,time)
        }catch(_:Exception){null}
    }
    fun put(page:ScriptTools.CataloguePage)=synchronized(lock){
        try{
            if(!root.isDirectory&&!root.mkdirs())return@synchronized
            val data=JSONObject().put("key",page.key).put("page",page.page).put("count",page.count).put("storedAt",page.storedAt)
                .put("previous",page.previous.orEmpty()).put("next",page.next.orEmpty()).put("cards",JSONArray(page.prefix))
            val bytes=data.toString().toByteArray(Charsets.UTF_8);if(bytes.size.toLong()>MAX_BYTES)return@synchronized
            val atomic=AtomicFile(file(page.key));val out=atomic.startWrite()
            try{out.write(bytes);atomic.finishWrite(out)}catch(e:Exception){atomic.failWrite(out);throw e}
            val files=root.listFiles()?.filter{it.isFile&&it.name.matches(Regex("[0-9a-f]{64}\\.json"))}?.sortedByDescending{it.lastModified()}?:emptyList()
            var total=0L
            for((index,f) in files.withIndex()){total+=f.length();if(index>=NativeCatalogueCache.MAX_ENTRIES||total>TOTAL_BYTES)f.delete()}
        }catch(_:Exception){/* Cache failure does not fail the public results. */}
    }
}
