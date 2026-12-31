package com.pocketgrimoire.v2.nativeapp

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/**
 * Canonical public script import and persistent-library identity. V1 field
 * ordering/allowlists are stable. Runtime art prewarm and game archive policy
 * stay with the caller so rejected imports cannot replace an active game.
 */
object ScriptCatalogue {
    private val idPattern=Regex("[A-Za-z0-9_:-]{1,120}")
    private val versionPattern=Regex("[A-Za-z0-9._-]{1,64}")
    private val whitespace=Regex("\\s+")
    private val metaFields=listOf("author","logo","hideTitle","background","almanac","bootlegger","firstNight","otherNight","notes","tags","catalogue_id","catalogue_version","catalogue_url","score")
    private val roleFields=listOf("id","name","team","edition","ability","image","art","flavor","reminders","remindersGlobal","globalReminders","firstNight","otherNight","firstNightReminder","otherNightReminder","setup","special","jinxes","creator","source_url","icon_credit")

    @JvmStatic fun meta(script:JSONArray):JSONObject {
        for(i in 0 until script.length()) {
            val entry=script.optJSONObject(i)
            if(entry?.optString("id")=="_meta")return entry
        }
        return JSONObject()
    }
    @JvmStatic fun idOf(entry:Any?):String=when(entry) {
        is String -> entry
        is JSONObject -> entry.optString("id")
        else -> ""
    }
    private fun retain(source:JSONObject, target:JSONObject, fields:List<String>) {
        for(key in fields) if(source.has(key)) GrimoireData.put(target,key,source.opt(key))
    }
    @JvmStatic fun normalize(data:GrimoireData,source:JSONArray?):JSONArray {
        require(source!=null&&source.length() in 2..250){"Invalid script"}
        val oldMeta=meta(source)
        val clean=JSONObject()
        GrimoireData.put(clean,"id","_meta")
        GrimoireData.put(clean,"name",oldMeta.optString("name","Custom Script").ifEmpty{"Custom Script"})
        retain(oldMeta,clean,metaFields)
        val type=oldMeta.optString("script_type")
        if(type=="Full" || type=="Teensyville") GrimoireData.put(clean,"script_type",type)
        val out=JSONArray().put(clean)
        val seen=HashSet<String>()
        var localCatalog:HomebrewCatalog?=null
        for(i in 0 until source.length()) {
            var entry=source.opt(i)
            val id=idOf(entry)
            if(id=="_meta" || !idPattern.matches(id) || !seen.add(id))continue
            val official=data.official.containsKey(id)
            if(id in data.downloadedOfficial&&(entry is String||entry is JSONObject&&entry.length()==1)){
                entry=GrimoireData.cloneObj(data.official.getValue(id).raw)
            }
            if(!official && (entry is String || entry is JSONObject && entry.length()==1)) {
                var local=data.roles[id]?.raw?.let(GrimoireData::cloneObj)
                if(local==null) {
                    if(localCatalog==null)localCatalog=HomebrewCatalog(data)
                    local=localCatalog.byId(id)?.definition()
                }
                entry=local ?: throw IllegalArgumentException("Unknown character $id; import its definition first")
            }
            when(entry) {
                is String -> out.put(id)
                is JSONObject -> {
                    val role=JSONObject()
                    retain(entry,role,roleFields)
                    if(role.has("team") && role.optString("team") !in GrimoireData.TEAMS)
                        throw IllegalArgumentException("Invalid team: $id")
                    if(!official && (role.opt("name") !is String || !role.has("team") || role.opt("ability") !is String))
                        throw IllegalArgumentException("Incomplete homebrew: $id")
                    out.put(role)
                }
            }
        }
        require(out.length()>=2){"Script has no usable characters"}
        return out
    }
    @JvmStatic fun installEdition(data:GrimoireData,id:String) {
        data.roles.clear();data.roles.putAll(data.official);data.supplementalRoleIds.clear()
        data.edition=id;data.scriptName=GrimoireData.EDITIONS.getOrDefault(id,"Custom Script")
        data.scriptIds.clear()
        data.publicScript=JSONArray().put(JSONObject().also {
            GrimoireData.put(it,"id","_meta");GrimoireData.put(it,"name",data.scriptName)
        })
        data.official.values.filter{it.edition==id && it.team!="traveller"}.forEach {
            data.scriptIds.add(it.id);data.publicScript.put(if(it.id in data.downloadedOfficial)GrimoireData.cloneObj(it.raw) else it.id)
        }
    }
    @JvmStatic fun installCustom(data:GrimoireData,clean:JSONArray) {
        data.roles.clear();data.roles.putAll(data.official);data.supplementalRoleIds.clear()
        data.publicScript=clean;data.edition="custom";data.scriptName=meta(clean).optString("name","Custom Script")
        data.scriptIds=ArrayList()
        for(i in 1 until clean.length()) {
            val entry=clean.opt(i);val id=idOf(entry)
            data.scriptIds.add(id)
            if(entry is JSONObject) {
                val base=data.official[id]?.raw?.let(GrimoireData::cloneObj) ?: JSONObject()
                entry.keys().forEach { key -> GrimoireData.put(base,key,entry.opt(key)) }
                data.roles[id]=GrimoireData.Role(base)
            }
        }
    }
    @JvmStatic fun normalizedText(input:String?) =
        Normalizer.normalize(input ?: "",Normalizer.Form.NFKC).trim { it<=' ' }.replace(whitespace," ").lowercase(Locale.ROOT)
    @JvmStatic fun canonicalJson(x:Any?):String=when {
        x==null || x===JSONObject.NULL -> "null"
        x is JSONObject -> x.keys().asSequence().sorted().joinToString(",","{","}") { key -> JSONObject.quote(key)+":"+canonicalJson(x.opt(key)) }
        x is JSONArray -> (0 until x.length()).joinToString(",","[","]") { canonicalJson(x.opt(it)) }
        x is String -> JSONObject.quote(x)
        else -> x.toString()
    }
    @JvmStatic fun source(script:JSONArray):String {
        val m=meta(script); val id=m.optInt("catalogue_id",0);val version=m.optString("catalogue_version")
        return if(id>0&&versionPattern.matches(version))"$id:$version" else ""
    }
    @JvmStatic fun fingerprint(script:JSONArray):String {
        val m=meta(script)
        val roles=(0 until script.length()).mapNotNull {
            val entry=script.opt(it);val id=idOf(entry)
            when {
                id.isEmpty()||id=="_meta" -> null
                entry is JSONObject&&entry.length()>1 -> canonicalJson(entry)
                else -> JSONObject.quote(id)
            }
        }.sorted()
        val body=listOf(normalizedText(m.optString("name")),normalizedText(m.optString("author")),roles.joinToString(","),
            canonicalJson(m.opt("bootlegger")),canonicalJson(m.opt("firstNight")),canonicalJson(m.opt("otherNight"))).joinToString("|")
        try {
            return MessageDigest.getInstance("SHA-256").digest(body.toByteArray(Charsets.UTF_8))
                .joinToString("") { String.format(Locale.ROOT,"%02x",it.toInt() and 255) }
        } catch(e:Exception){throw IllegalStateException(e)}
    }
    @JvmStatic fun identity(script:JSONArray):String {
        val source=source(script)
        return if(source.isEmpty())"local:"+fingerprint(script) else "catalogue:"+source
    }
    @JvmStatic fun same(a:JSONArray?,b:JSONArray?):Boolean {
        if(a==null||b==null)return false
        val x=source(a);val y=source(b)
        return if(x.isNotEmpty()&&y.isNotEmpty())x==y else fingerprint(a)==fingerprint(b)
    }
    /** Return newest-first saved collection and update matching home layout keys. */
    @JvmStatic fun save(data:GrimoireData,source:JSONArray?) {
        val script=normalize(data,source);val next=JSONArray().put(script);val newKey="saved:"+identity(script)
        for(i in 0 until data.library.length()) {
            val existing=data.library.optJSONArray(i) ?: continue
            if(same(existing,script)) {
                val oldKey="saved:"+identity(existing)
                val order=data.scriptOrder.indexOf(oldKey)
                if(order>=0)data.scriptOrder[order]=newKey
                val hidden=data.hiddenScripts.indexOf(oldKey)
                if(hidden>=0)data.hiddenScripts[hidden]=newKey
            } else next.put(existing)
        }
        data.library=next
    }
}
