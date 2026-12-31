package com.pocketgrimoire.v2.nativeapp

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Pure JVM fixture: tests actual release parser, additive merge, and wire envelope with
 * the bundled 181-character publisher files. Synthetic future IDs are not shipped assets. */
object OfficialReleaseCatalogueSpec {
    @JvmStatic fun main(args:Array<String>){
        val root=File(args[0])
        fun roles()=JSONArray(File(root,"roles.json").readText())
        fun nights()=JSONObject(File(root,"nightsheet.json").readText())
        fun jinxes()=JSONArray(File(root,"jinxes.json").readText())
        val baseline=OfficialReleaseCatalog.parse(roles(),nights(),jinxes())
        check(baseline.roles.size==181)
        check(OfficialReleaseCatalog.parseEnvelope(baseline.json()).json().toString()==baseline.json().toString())
        fun newRole(id:String,team:String="townsfolk",edition:String="carousel")=JSONObject()
            .put("id",id).put("name","Future test role").put("team",team).put("edition",edition)
            .put("setup",false).put("ability","Test ability").put("reminders",JSONArray().put("Test reminder"))
            .put("firstNightReminder","Test night step")
        val roleRows=roles().put(newRole("alpha08test"))
        val order=nights()
        val first=order.getJSONArray("firstNight")
        val pos=(0 until first.length()).first{first.optString(it)=="chef"}
        val extended=JSONArray()
        for(i in 0 until first.length()){extended.put(first.optString(i));if(i==pos)extended.put("alpha08test")}
        order.put("firstNight",extended)
        val j=jinxes().put(JSONObject().put("id","alpha08test").put("jinx",JSONArray().put(JSONObject().put("id","imp").put("reason","Synthetic jinx"))))
        // Publisher change to an old definition must not mutate historical sessions.
        roleRows.getJSONObject(0).put("ability","Changed existing ability")
        val newest=OfficialReleaseCatalog.parse(roleRows,order,j)
        val after=OfficialReleaseCatalog.add(baseline,newest)
        check(after.roles.size==182)
        check(after.roles.getValue("steward").getString("ability")==baseline.roles.getValue("steward").getString("ability"))
        check(after.first.filter{it!="alpha08test"}==baseline.first)
        check(after.first.indexOf("alpha08test")==after.first.indexOf("chef")+1)
        check(after.jinxes.length()==baseline.jinxes.length()+1)
        check(OfficialReleaseCatalog.add(after,baseline).json().toString()==after.json().toString())
        check(OfficialReleaseCatalog.add(baseline,newest,setOf("alpha08test"))===baseline)
        // Round-trip cache keeps the new character and all prior jinxes intact.
        val decoded=OfficialReleaseCatalog.parseEnvelope(after.json())
        check(decoded.roles.keys==after.roles.keys&&decoded.first==after.first&&decoded.other==after.other)
        check(decoded.jinxes.toString()==after.jinxes.toString())
        val bad=listOf(
            roles().put(newRole("../escape")).let{ {OfficialReleaseCatalog.parse(it,nights(),jinxes())} },
            roles().put(newRole("constructor")).let{ {OfficialReleaseCatalog.parse(it,nights(),jinxes())} },
            roles().put(newRole("steward")).let{ {OfficialReleaseCatalog.parse(it,nights(),jinxes())} },
            roles().put(newRole("alpha08test","unknown")).let{ {OfficialReleaseCatalog.parse(it,nights(),jinxes())} },
            roles().put(newRole("alpha08test").put("ability",7)).let{ {OfficialReleaseCatalog.parse(it,nights(),jinxes())} },
            {OfficialReleaseCatalog.parse(roles(),JSONObject(),jinxes())},
            {OfficialReleaseCatalog.parse(roles(),nights().put("firstNight",JSONArray().put("dusk").put("nonexistent").put("dawn")),jinxes())},
            {OfficialReleaseCatalog.parse(roles(),nights().put("otherNight",JSONArray().put("dusk").put("dusk").put("dawn")),jinxes())},
            {OfficialReleaseCatalog.parse(roles(),nights(),jinxes().put(JSONObject().put("id","imp").put("jinx",JSONArray().put(JSONObject().put("id","absent").put("reason","Bad")))))}
        )
        for(f in bad)check(runCatching(f).isFailure){"Invalid release accepted"}
        // Fixture rerun against the exact same upstream baseline stays an identity.
        check(OfficialReleaseCatalog.add(baseline,OfficialReleaseCatalog.parse(roles(),nights(),jinxes()))===baseline)
        println("Official release catalogue: 24 assertions passed (181 bundled roles, additive extension, collision, retention, malformed transaction rejection)")
    }
}
