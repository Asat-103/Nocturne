package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

/** Bundled role catalogue and shared raster cache, independent of game state. */
class RoleRepository(private val context:Context) {
    data class Bundled(val roles:Map<String,GrimoireData.Role>,val first:MutableList<String>,
        val other:MutableList<String>,val jinxes:JSONArray)
    private val assets=AssetBitmapCache(context.assets)
    private val samples=object:LruCache<String,Bitmap>(12*1024*1024) {
        override fun sizeOf(key:String,image:Bitmap)=image.byteCount
    }
    @Throws(IOException::class)
    fun read(path:String):String=context.assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) }
    fun load():Bundled {
        try {
            val data=JSONArray(read("data/roles.json"));val roles=LinkedHashMap<String,GrimoireData.Role>()
            for(i in 0 until data.length()) GrimoireData.Role(data.getJSONObject(i)).also{roles[it.id]=it}
            val nights=JSONObject(read("data/nightsheet.json"))
            return Bundled(roles,GrimoireData.strings(nights.getJSONArray("firstNight")),
                GrimoireData.strings(nights.getJSONArray("otherNight")),JSONArray(read("data/jinxes.json")))
        } catch(e:Exception){throw IllegalStateException("Bundled role data unavailable",e)}
    }
    fun image(path:String):Bitmap?=assets.original(path)
    fun imageAt(path:String,targetPx:Int):Bitmap?=assets.display(path,targetPx)
    fun roleArt(official:Map<String,GrimoireData.Role>,role:GrimoireData.Role?,alignment:String):Bitmap? {
        if(role==null)return null
        if(role.id !in official)HomebrewCatalog.cachedArt(context,role.raw)?.let{return it}
        val suffix=if(alignment=="evil")"_e" else "_g"
        return image("characters/"+role.id+suffix+".webp")
            ?: image("characters/"+role.id+".webp")
            ?: image("characters/"+role.id+(if(suffix=="_e")"_g" else "_e")+".webp")
    }
    fun roleArtAt(official:Map<String,GrimoireData.Role>,role:GrimoireData.Role?,alignment:String,targetPx:Int):Bitmap? {
        if(role==null)return null
        val key="role|"+role.id+"|"+alignment+"|"+targetPx+"|"+(if(role.id in official)"" else HomebrewCatalog.artSampleKey(role.raw))
        samples.get(key)?.let{return it}
        val original=roleArt(official,role,alignment) ?: return null
        val cap=max(original.width,original.height)
        if(targetPx>=cap)return original
        val edge=max(16,min(cap,((max(1,targetPx)+7)/8)*8))
        return RoleArtSampler.fit(original,edge,edge,false)?.also{samples.put(key,it)}
    }
    fun scriptRoleArtAt(official:Map<String,GrimoireData.Role>,id:String,evil:Boolean,width:Int,height:Int,definition:JSONObject):Bitmap? {
        val key="script|"+id+"|"+evil+"|"+width+"|"+height+"|"+(if(id in official)"" else HomebrewCatalog.artSampleKey(definition))
        samples.get(key)?.let{return it}
        var original=if(id in official)null else HomebrewCatalog.cachedArt(context,definition)
        if(original==null) {
            val suffixes=listOf(if(evil)"_e.webp" else "_g.webp",if(evil)"_g.webp" else "_e.webp",".webp",".png")
            for(suffix in suffixes){original=image("characters/"+id+suffix);if(original!=null)break}
        }
        return original?.let{RoleArtSampler.fit(it,width,height,true)}?.also{samples.put(key,it)}
    }
}
