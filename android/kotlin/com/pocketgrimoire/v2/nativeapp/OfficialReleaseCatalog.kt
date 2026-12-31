package com.pocketgrimoire.v2.nativeapp

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Versioned, additive publisher catalogue. Existing IDs and the order of existing night
 * steps remain frozen, so old saves, archives, homebrew collisions and undo stay valid.
 * A publisher correction to an existing role is not silently applied to an ongoing game.
 * New classes of game mechanics still need application-level support.
 */
internal object OfficialReleaseCatalog {
    const val MAX_ROLES=512
    const val MAX_BYTES=4*1024*1024
    private val identity=Regex("[a-z0-9][a-z0-9_-]{0,119}")
    private val reserved=setOf("dusk","dawn","minioninfo","demoninfo")
    private val unsafe=setOf("constructor","prototype","__proto__")
    private val teams=setOf("townsfolk","outsider","minion","demon","traveller","fabled","loric")
    private val nonEditions=setOf("tb","bmr","snv","carousel","fabled","loric","custom","taf","homebrew")

    data class Release(val roles:LinkedHashMap<String,JSONObject>, val first:List<String>, val other:List<String>, val jinxes:JSONArray) {
        fun json()=JSONObject().put("schema",1).put("roles",JSONArray(roles.values))
            .put("nights",JSONObject().put("firstNight",JSONArray(first)).put("otherNight",JSONArray(other))).put("jinxes",jinxes)
    }
    private fun check(ok:Boolean,reason:String){if(!ok)throw IOException(reason)}
    private fun id(s:String)=identity.matches(s)&&s !in unsafe
    private fun string(obj:JSONObject,k:String,limit:Int,optional:Boolean=false):String {
        val v=obj.opt(k)
        if(optional&&(v==null||v===JSONObject.NULL))return ""
        check(v is String&&(v as String).length<=limit&&(optional||v.isNotBlank()),"Invalid official $k")
        return v as String
    }
    private fun list(obj:JSONObject,k:String,required:Boolean):JSONArray? {
        if(!required&&!obj.has(k))return null
        val a=obj.optJSONArray(k)
        check(a!=null&&a.length()<=100,"Invalid official $k")
        for(i in 0 until a!!.length())check(a.opt(i) is String&&a.getString(i).length<=500,"Invalid official reminder")
        return JSONArray(a.toString())
    }
    /** Allowlisted, inert public content only. No third-party URL or executable instruction is retained. */
    fun role(raw:JSONObject):JSONObject {
        val key=string(raw,"id",120)
        val title=string(raw,"name",240)
        val team=string(raw,"team",32)
        val edition=string(raw,"edition",120)
        check(id(key)&&key !in reserved&&id(edition)&&team in teams,"Unknown official identity/team")
        val ability=string(raw,"ability",12000)
        check(raw.opt("setup") is Boolean,"Invalid official setup flag")
        val clean=JSONObject().put("id",key).put("name",title).put("team",team).put("edition",edition)
            .put("ability",ability).put("setup",raw.getBoolean("setup")).put("reminders",list(raw,"reminders",true))
        for(k in arrayOf("flavor","firstNightReminder","otherNightReminder")){
            val v=string(raw,k,12000,true);if(v.isNotEmpty())clean.put(k,v)
        }
        for(k in arrayOf("remindersGlobal","globalReminders"))list(raw,k,false)?.let{clean.put(k,it)}
        if(raw.has("special")){
            val src=raw.optJSONArray("special")
            check(src!=null&&src.length()<=100,"Invalid official special attributes")
            val specials=JSONArray()
            for(i in 0 until src!!.length()){
                val x=src.optJSONObject(i)?:throw IOException("Invalid official special")
                val value=JSONObject()
                for(k in arrayOf("name","type","time","value","global"))if(x.has(k)){
                    val v=x.opt(k)
                    check(v is Boolean||v is String&&v.length<=2000||v is Number&&v.toDouble().isFinite(),"Invalid official special value")
                    value.put(k,v)
                }
                specials.put(value)
            }
            clean.put("special",specials)
        }
        check(clean.toString().length<=96_000,"Official role too large")
        return clean
    }
    fun parse(roles:JSONArray,nights:JSONObject,jinxes:JSONArray):Release {
        check(roles.length() in 1..MAX_ROLES,"Official roster size invalid")
        val known=LinkedHashMap<String,JSONObject>()
        for(i in 0 until roles.length()){
            val r=role(roles.optJSONObject(i)?:throw IOException("Invalid official role"))
            val k=r.getString("id")
            check(known.put(k,r)==null,"Duplicate official role")
        }
        fun order(k:String):List<String>{
            val array=nights.optJSONArray(k)?:throw IOException("Missing official $k")
            check(array.length()<=MAX_ROLES+reserved.size,"Night order too large")
            val result=LinkedHashSet<String>()
            for(i in 0 until array.length()){
                val key=array.opt(i)
                check(key is String&&(key in known||key in reserved)&&result.add(key),"Invalid or duplicate night step")
            }
            check("dusk" in result&&"dawn" in result,"Incomplete official night order")
            return ArrayList(result)
        }
        val seen=HashSet<String>();val clean=JSONArray()
        check(jinxes.length()<=MAX_ROLES,"Too many official jinx groups")
        for(i in 0 until jinxes.length()){
            val row=jinxes.optJSONObject(i)?:throw IOException("Invalid official jinx group")
            val a=string(row,"id",120)
            check(a in known&&seen.add(a),"Unknown or duplicate official jinx group")
            val arr=row.optJSONArray("jinx")?:throw IOException("Missing jinx collection")
            check(arr.length()<=MAX_ROLES,"Too many official jinxes")
            val out=JSONArray();val peer=HashSet<String>()
            for(j in 0 until arr.length()){
                val pair=arr.optJSONObject(j)?:throw IOException("Invalid official jinx")
                val b=string(pair,"id",120)
                check(b in known&&b!=a&&peer.add(b),"Unknown or duplicate jinx partner")
                out.put(JSONObject().put("id",b).put("reason",string(pair,"reason",12000)))
            }
            clean.put(JSONObject().put("id",a).put("jinx",out))
        }
        return Release(known,order("firstNight"),order("otherNight"),clean)
    }
    fun parseEnvelope(o:JSONObject):Release {
        check(o.opt("schema") is Number&&o.optInt("schema")==1,"Unsupported publisher snapshot")
        return parse(o.getJSONArray("roles"),o.getJSONObject("nights"),o.getJSONArray("jinxes"))
    }
    /** Retain every previously accepted role and insert novel IDs near their publisher neighbours.
     * If publisher reordered existing roles, their original relative ordering stays frozen. */
    fun add(previous:Release,latest:Release,blocked:Set<String> = emptySet()):Release {
        val merged=LinkedHashMap(previous.roles)
        for((key,value) in latest.roles)if(key !in blocked&&key !in merged)merged[key]=value
        check(merged.size<=MAX_ROLES,"Official catalogue exceeds limit")
        val novel=merged.keys-previous.roles.keys
        if(novel.isEmpty())return previous
        fun order(old:List<String>,fresh:List<String>):List<String>{
            val result=old.toMutableList()
            for((i,key) in fresh.withIndex()){
                if(key !in novel||key in result)continue
                val previousAnchor=(i-1 downTo 0).firstOrNull{fresh[it] in result}
                val laterAnchor=(i+1 until fresh.size).firstOrNull{fresh[it] in result}
                val index=if(previousAnchor!=null)result.indexOf(fresh[previousAnchor])+1
                    else if(laterAnchor!=null)result.indexOf(fresh[laterAnchor]) else result.size
                result.add(index,key)
            }
            return result
        }
        val groups=LinkedHashMap<String,JSONArray>()
        for(i in 0 until previous.jinxes.length()){
            val r=previous.jinxes.getJSONObject(i);groups[r.getString("id")]=JSONArray(r.getJSONArray("jinx").toString())
        }
        for(i in 0 until latest.jinxes.length()){
            val r=latest.jinxes.getJSONObject(i);val a=r.getString("id");if(a !in merged)continue
            val arr=r.getJSONArray("jinx")
            for(j in 0 until arr.length()){
                val p=arr.getJSONObject(j);val b=p.getString("id")
                if(b !in merged||a !in novel&&b !in novel)continue
                val dst=groups.getOrPut(a){JSONArray()}
                if((0 until dst.length()).none{dst.getJSONObject(it).getString("id")==b})dst.put(JSONObject(p.toString()))
            }
        }
        val jinx=JSONArray()
        for((a,arr) in groups)jinx.put(JSONObject().put("id",a).put("jinx",arr))
        return Release(merged,order(previous.first,latest.first),order(previous.other,latest.other),jinx)
    }
    /** A publisher edition group is presented only once it contains a complete standard role split.
     * The data manifest has an edition key, not a title; display the exact source key. */
    fun newEditionGroups(roles:Iterable<GrimoireData.Role>):Map<String,List<GrimoireData.Role>> =
        roles.filter{it.edition !in nonEditions&&it.team in setOf("townsfolk","outsider","minion","demon")}
            .groupBy{it.edition}.filterValues{v->v.size>=13&&v.map{it.team}.toSet().size==4}
}
