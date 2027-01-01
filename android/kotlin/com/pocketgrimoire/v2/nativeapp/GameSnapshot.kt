package com.pocketgrimoire.v2.nativeapp

import org.json.JSONArray
import org.json.JSONObject
import java.util.LinkedHashMap
import java.util.UUID

/**
 * Version-1 game payload, not UI state. Every capture owns its data, so undo
 * and archives cannot observe later mutations to Java-facing fields. Opaque
 * script metadata, role definitions and checklist values are retained as
 * serialized JSON, rather than losing unknown keys through typed projection.
 *
 * The public GrimoireData fields remain the compatibility boundary for this
 * migration slice. No file I/O, Android view, network or preferences access.
 */
class GameSnapshot private constructor(
    private val timing: JsonObjectValue?,
    private val script: ScriptState,
    private val draw: DrawState,
    private val session: SessionState,
    private val board: BoardState,
    private val bluffs: BluffState,
    private val players: List<PlayerState>,
    private val orphan: List<ReminderState>,
    private val supplemental: JsonArrayValue? = null
) {
    private class JsonObjectValue private constructor(private val json: String) {
        fun value() = JSONObject(json)
        companion object {
            fun copyOf(value: JSONObject?) = value?.let { JsonObjectValue(it.toString()) }
        }
    }
    private class JsonArrayValue private constructor(private val json: String) {
        fun value() = JSONArray(json)
        companion object {
            fun copyOf(value: JSONArray?) = value?.let { JsonArrayValue(it.toString()) }
        }
    }
    private data class ScriptState(
        val edition: String, val name: String,
        val payload: JsonArrayValue?, val ids: List<String>
    )
    private data class DrawState(
        val count: Int, val bag: List<String>, val order: List<String>,
        val seats: List<String>, val index: Int, val slots: List<Int>,
        val chosen: Boolean, val active: Boolean, val manual: Boolean,
        val allowDuplicates: Boolean, val outsiderAdjust: Int,
        val setupTargetChoice:String,val setupReference:String,
        val disguises: Map<String, String>
    )
    private data class SessionState(
        val covered: Boolean, val phase: String, val day: Int,
        val notes: String, val checklist: JsonObjectValue
    )
    private data class Position(val x: Float, val y: Float) {
        fun write(out: JSONObject) {
            if (x.isFinite() && y.isFinite()) {
                out.put("x", x.coerceIn(0f, 1f) as Any)
                out.put("y", y.coerceIn(0f, 1f) as Any)
            }
        }
        companion object {
            fun read(o: JSONObject) = Position(
                o.optDouble("x", Double.NaN).toFloat(),
                o.optDouble("y", Double.NaN).toFloat()
            )
        }
    }
    private data class BoardState(
        val arrangement: String, val tokenSize: Int, val reminderSize: Int,
        val supports: List<String>, val supportPositions: Map<String, Position>,
        val first:Int=0,val stretchX:Int=100,val stretchY:Int=100,val spacing:Int=100,
        val unseated:List<UnseatedState> = emptyList()
    )
    private data class UnseatedState(val uid:String,val role:String,val alignment:String,val position:Position) {
        fun json()=JSONObject().apply{put("uid",uid);put("roleId",role);put("alignment",alignment);position.write(this)}
        fun mutableValue()=GrimoireData.UnseatedToken(role,alignment).also{it.uid=uid;it.x=position.x;it.y=position.y}
        companion object {
            fun capture(v:GrimoireData.UnseatedToken)=UnseatedState(v.uid,v.roleId,v.alignment,Position(v.x,v.y))
            fun read(o:JSONObject)=UnseatedState(o.optString("uid"),o.optString("roleId"),o.optString("alignment"),Position.read(o))
        }
    }
    private data class BluffGroup(val label: String, val uid: String?, val roles: List<String>)
    private data class BluffState(val legacy: List<String>, val groups: List<BluffGroup>)
    private data class ReminderState(
        val uid: String, val text: String, val role: String, val color: Int,
        val autoDisguise: Boolean, val position: Position, val inGutter:Boolean=false, val gutterPosition:Position=Position(Float.NaN,Float.NaN)
    ) {
        fun json() = JSONObject().apply {
            put("uid",uid); put("text",text); put("roleId",role); put("color",color)
            put("autoDisguise",autoDisguise); if(inGutter)put("inGutter",true); position.write(this);if(gutterPosition.x.isFinite()&&gutterPosition.y.isFinite()){put("gutterX",gutterPosition.x);put("gutterY",gutterPosition.y)}
        }
        fun applyTo(it: GrimoireData.Reminder) {
            it.uid=uid; it.text=text; it.roleId=role; it.color=color
            it.autoDisguise=autoDisguise; it.inGutter=inGutter; it.x=position.x; it.y=position.y;it.gutterX=gutterPosition.x;it.gutterY=gutterPosition.y
        }
        fun mutableValue() = GrimoireData.Reminder(text,role,color).also(::applyTo)
        companion object {
            fun capture(r: GrimoireData.Reminder) = ReminderState(
                r.uid,r.text,r.roleId,r.color,r.autoDisguise,Position(r.x,r.y),r.inGutter,Position(r.gutterX,r.gutterY)
            )
            fun read(o: JSONObject) = ReminderState(
                o.optString("uid",UUID.randomUUID().toString()),o.optString("text"),
                o.optString("roleId"),o.optInt("color",0xffd9c89b.toInt()),
                o.optBoolean("autoDisguise"),Position.read(o),o.optBoolean("inGutter",false),Position(o.optDouble("gutterX",Double.NaN).toFloat(),o.optDouble("gutterY",Double.NaN).toFloat())
            )
        }
    }
    private data class PlayerState(
        val uid: String, val name: String, val role: String, val perceived: String,
        val alignment: String, val notes: String, val dead: Boolean, val ghost: Boolean,
        val position: Position, val rotation: Int, val z: Int,
        val reminders: List<ReminderState>, val history: List<String>
    ) {
        fun json() = JSONObject().apply {
            put("uid",uid); put("name",name); put("roleId",role); put("perceived",perceived)
            put("alignment",alignment); put("notes",notes); put("dead",dead); put("ghost",ghost)
            position.write(this); put("rotation",rotation); put("z",z)
            put("reminders",array(reminders.map { it.json() })); put("history",array(history))
        }
        fun applyTo(it: GrimoireData.Player) {
            it.uid=uid; it.name=name; it.roleId=role; it.perceived=perceived
            it.alignment=alignment; it.notes=notes
            it.dead=dead; it.ghost=ghost; it.x=position.x; it.y=position.y
            it.rotation=rotation; it.z=z
            it.reminders=reminders.map { r->r.mutableValue() }.toMutableList()
            it.history=history.toMutableList()
        }
        fun mutableValue() = GrimoireData.Player(name,role,perceived,alignment=="evil").also(::applyTo)
        companion object {
            fun capture(p: GrimoireData.Player) = PlayerState(
                p.uid,p.name,p.roleId,p.perceived,p.alignment,p.notes,p.dead,p.ghost,
                Position(p.x,p.y),p.rotation,p.z,
                p.reminders.map { ReminderState.capture(it) },p.history.toList()
            )
            fun read(o: JSONObject): PlayerState {
                val role=o.optString("roleId")
                val dead=o.optBoolean("dead")
                return PlayerState(o.optString("uid"),o.optString("name"),role,
                    o.optString("perceived",role),o.optString("alignment","good"),
                    o.optString("notes"),dead,dead&&o.optBoolean("ghost",true),
                    Position.read(o),o.optInt("rotation",0),o.optInt("z",0),
                    objects(o.optJSONArray("reminders")).map { ReminderState.read(it) },
                    strings(o.optJSONArray("history")))
            }
        }
    }

    /** Same ordered wire keys as Alpha03 gameJson; no alias back into live model. */
    fun toJson() = JSONObject().apply {
        put(GameDuration.KEY,timing?.value())
        put("edition",script.edition); put("scriptName",script.name)
        put("publicScript",script.payload?.value()); put("scriptIds",array(script.ids))
        put("bag",array(draw.bag)); put("drawOrder",array(draw.order)); put("seats",array(draw.seats))
        put("count",draw.count); put("drawIndex",draw.index); put("drawSlots",array(draw.slots))
        put("drawChosen",draw.chosen); put("drawActive",draw.active); put("manualDraw",draw.manual)
        put("covered",session.covered); put("phase",session.phase); put("day",session.day)
        put("notes",session.notes); put("nightDone",session.checklist.value())
        put("bluffs",array(bluffs.legacy))
        val legacyGroups=JSONObject()
        val ordered=JSONArray()
        for(group in bluffs.groups) {
            legacyGroups.put(group.label,array(group.roles))
            ordered.put(JSONObject().apply {
                put("uid",group.uid); put("label",group.label); put("roleIds",array(group.roles))
            })
        }
        put("bluffGroups",legacyGroups); put("bluffSets",ordered)
        put("arrangeMode",board.arrangement); put("tokenSize",board.tokenSize)
        if(board.first!=0)put("arrangeFirst",board.first)
        if(board.stretchX!=100)put("arrangeStretchX",board.stretchX)
        if(board.stretchY!=100)put("arrangeStretchY",board.stretchY)
        if(board.spacing!=100)put("arrangeSpacing",board.spacing)
        put("reminderSize",board.reminderSize); put("fabled",array(board.supports))
        val supportPositions=JSONObject()
        for((id,pos) in board.supportPositions) supportPositions.put(id,JSONObject().also(pos::write))
        put("supportPositions",supportPositions); put("disguises",JSONObject(draw.disguises))
        if(board.unseated.isNotEmpty())put("unseatedTokens",array(board.unseated.map{it.json()}))
        put("allowDuplicates",draw.allowDuplicates); put("outsiderAdjust",draw.outsiderAdjust)
        if(draw.setupTargetChoice.isNotEmpty())put("setupTargetChoice",draw.setupTargetChoice)
        if(draw.setupReference.isNotEmpty())put("setupReference",draw.setupReference)
        put("players",array(players.map { it.json() })); put("roster",array(players.map { it.uid }))
        put("orphan",array(orphan.map { it.json() }))
        supplemental?.let{put("supplementalRoles",it.value())}
    }

    /** Mutable compatibility adapter; the typed snapshot itself remains detached. */
    private fun applyTo(data: GrimoireData, groupIds: MutableMap<String,String>) {
        data.edition=script.edition; data.scriptName=script.name
        data.count=draw.count; data.bag=draw.bag.toMutableList()
        data.drawOrder=draw.order.toMutableList(); data.seats=draw.seats.toMutableList()
        data.drawIndex=draw.index; data.drawSlots=draw.slots.toMutableList()
        data.drawChosen=draw.chosen; data.drawActive=draw.active; data.manualDraw=draw.manual
        data.drawRevealed=false // Never replay private role reveal after hydration.
        data.covered=session.covered; data.phase=session.phase; data.day=session.day; data.notes=session.notes
        data.nightDone=session.checklist.value()
        data.bluffs=bluffs.legacy.toMutableList()
        data.bluffGroups=LinkedHashMap(); groupIds.clear()
        for(group in bluffs.groups) {
            data.bluffGroups[group.label]=group.roles.toMutableList()
            group.uid?.let { groupIds[group.label]=it }
        }
        data.arrangeMode=board.arrangement; data.arrangeFirst=board.first;data.arrangeStretchX=board.stretchX;data.arrangeStretchY=board.stretchY;data.arrangeSpacing=board.spacing; data.tokenSize=board.tokenSize; data.reminderSize=board.reminderSize
        data.fabled=board.supports.toMutableList(); data.supportPositions=LinkedHashMap()
        for((id,pos) in board.supportPositions) data.supportPositions[id]=floatArrayOf(pos.x,pos.y)
        data.allowDuplicates=draw.allowDuplicates; data.outsiderAdjust=draw.outsiderAdjust
        data.setupTargetChoice=draw.setupTargetChoice;data.setupReference=draw.setupReference
        data.disguises=LinkedHashMap(draw.disguises)
        data.players=players.map { it.mutableValue() }.toMutableList()
        data.unseatedTokens=board.unseated.map{it.mutableValue()}.toMutableList()
        data.orphan=orphan.map { it.mutableValue() }.toMutableList()
    }

    companion object {
        @JvmStatic fun writePlayer(player: GrimoireData.Player)=PlayerState.capture(player).json()
        @JvmStatic fun writeReminder(reminder: GrimoireData.Reminder)=ReminderState.capture(reminder).json()
        @JvmStatic fun readPlayerInto(player: GrimoireData.Player,source:JSONObject)=PlayerState.read(source).applyTo(player)
        @JvmStatic fun readReminderInto(reminder: GrimoireData.Reminder,source:JSONObject)=ReminderState.read(source).applyTo(reminder)
        private fun strings(values: JSONArray?): List<String> =
            if(values==null) emptyList() else (0 until values.length()).mapNotNull { values.opt(it) as? String }
        private fun objects(values: JSONArray?): List<JSONObject> =
            if(values==null) emptyList() else (0 until values.length()).mapNotNull(values::optJSONObject)
        private fun array(values: Collection<*>) = JSONArray().apply { for(v in values)put(v) }

        /** Capture once; UID generation is deliberately stored in the live group map just as V1 did. */
        @JvmStatic fun capture(data: GrimoireData, timing: JSONObject,
                               groupIds: MutableMap<String,String>): GameSnapshot {
            val groups=data.bluffGroups.map { (label,roles) ->
                BluffGroup(label,groupIds.getOrPut(label) { UUID.randomUUID().toString() },roles.toList())
            }
            val supportPositions=LinkedHashMap<String,Position>()
            for((id,coords) in data.supportPositions) supportPositions[id]=Position(coords[0],coords[1])
            // Future official Travellers/Fabled can be introduced outside the script roster.
            // Preserve their public definitions too so a backup opened offline is still usable.
            val portable=LinkedHashSet<String>().apply{
                addAll(data.bag);addAll(data.drawOrder);addAll(data.bluffs);addAll(data.fabled);data.unseatedTokens.forEach{add(it.roleId)}
                addAll(data.disguises.keys);addAll(data.disguises.values)
                for(p in data.players){add(p.roleId);add(p.perceived);addAll(p.history);for(r in p.reminders)add(r.roleId)}
                for(r in data.orphan)add(r.roleId)
                for(roles in data.bluffGroups.values)addAll(roles)
            }
            val supplemental=JSONArray()
            for(id in portable)if(id !in data.scriptIds&&(id in data.downloadedOfficial||id in data.supplementalRoleIds)){
                data.role(id)?.let{supplemental.put(OfficialReleaseCatalog.role(it.raw))}
            }
            return GameSnapshot(JsonObjectValue.copyOf(timing),
                ScriptState(data.edition,data.scriptName,JsonArrayValue.copyOf(data.publicScript),data.scriptIds.toList()),
                DrawState(data.count,data.bag.toList(),data.drawOrder.toList(),data.seats.toList(),
                    data.drawIndex,data.drawSlots.toList(),data.drawChosen,data.drawActive,data.manualDraw,
                    data.allowDuplicates,data.outsiderAdjust,data.setupTargetChoice,data.setupReference,LinkedHashMap(data.disguises)),
                SessionState(data.covered,data.phase,data.day,data.notes,JsonObjectValue.copyOf(data.nightDone)!!),
                BoardState(data.arrangeMode,data.tokenSize,data.reminderSize,data.fabled.toList(),supportPositions,data.arrangeFirst,data.arrangeStretchX,data.arrangeStretchY,data.arrangeSpacing,data.unseatedTokens.map{UnseatedState.capture(it)}),
                BluffState(data.bluffs.toList(),groups),data.players.map { PlayerState.capture(it) },
                data.orphan.map { ReminderState.capture(it) },
                if(supplemental.length()>0)JsonArrayValue.copyOf(supplemental) else null)
        }
        private fun read(o: JSONObject, roleTeam: (String)->String?): GameSnapshot {
            val payload=o.optJSONArray("publicScript")
            val script=ScriptState(o.optString("edition","tb"),o.optString("scriptName","Trouble Brewing"),
                JsonArrayValue.copyOf(payload),strings(o.optJSONArray("scriptIds")))
            val order=strings(o.optJSONArray("drawOrder"))
            // V1 old saves without numbered draw slots generate only hidden/player slots.
            val savedSlots=o.optJSONArray("drawSlots")
            val slots=if(savedSlots!=null) (0 until savedSlots.length()).map(savedSlots::optInt)
                      else (1..order.count { roleTeam(it)!="traveller" }).toList()
            val disguises=LinkedHashMap<String,String>()
            o.optJSONObject("disguises")?.let { d -> for(k in d.keys())disguises[k]=d.optString(k) }
            val draw=DrawState(o.optInt("count",7),strings(o.optJSONArray("bag")),order,
                strings(o.optJSONArray("seats")),o.optInt("drawIndex"),slots,o.optBoolean("drawChosen"),
                o.optBoolean("drawActive"),o.optBoolean("manualDraw"),
                o.optBoolean("allowDuplicates"),o.optInt("outsiderAdjust"),o.optString("setupTargetChoice"),o.optString("setupReference"),disguises)
            val legacy=strings(o.optJSONArray("bluffs"))
            // Ordered sets take precedence, then legacy name map, then single legacy bluff list.
            val groups=LinkedHashMap<String,BluffGroup>()
            val ordered=o.optJSONArray("bluffSets")
            val legacyGroups=o.optJSONObject("bluffGroups")
            if(ordered!=null) {
                for(g in objects(ordered)) {
                    val label=g.optString("label")
                    groups[label]=BluffGroup(label,g.optString("uid"),strings(g.optJSONArray("roleIds")))
                }
            } else if(legacyGroups!=null) {
                for(k in legacyGroups.keys()) groups[k]=BluffGroup(k,null,strings(legacyGroups.optJSONArray(k)))
            } else if(legacy.isNotEmpty()) groups["Demon bluffs"]=BluffGroup("Demon bluffs",null,legacy)
            val supportPositions=LinkedHashMap<String,Position>()
            o.optJSONObject("supportPositions")?.let { p -> for(k in p.keys())p.optJSONObject(k)?.let{xy->supportPositions[k]=Position.read(xy)} }
            val board=BoardState(o.optString("arrangeMode","circle"),o.optInt("tokenSize",100),
                o.optInt("reminderSize",100),strings(o.optJSONArray("fabled")),supportPositions,
                o.optInt("arrangeFirst",0).coerceIn(0,19),o.optInt("arrangeStretchX",100).coerceIn(60,100),
                o.optInt("arrangeStretchY",100).coerceIn(60,100),o.optInt("arrangeSpacing",100).coerceIn(70,100),objects(o.optJSONArray("unseatedTokens")).map{UnseatedState.read(it)})
            return GameSnapshot(JsonObjectValue.copyOf(o.optJSONObject(GameDuration.KEY)),script,draw,
                SessionState(o.optBoolean("covered"),o.optString("phase","night"),o.optInt("day",1),
                    o.optString("notes"),JsonObjectValue.copyOf(o.optJSONObject("nightDone")?:JSONObject())!!),
                board,BluffState(legacy,groups.values.toList()),
                objects(o.optJSONArray("players")).map { PlayerState.read(it) },
                objects(o.optJSONArray("orphan")).map { ReminderState.read(it) },
                JsonArrayValue.copyOf(o.optJSONArray("supplementalRoles")))
        }

        /**
         * Hydrate roles before legacy draw-slot migration, exactly as V1.
         * If an old partial state omitted publicScript (or contained <=1 entry),
         * leave the caller's already installed default script/roles intact.
         */
        @JvmStatic fun restoreInto(data: GrimoireData, source: JSONObject,
                                   groupIds: MutableMap<String,String>): JSONObject? {
            val payload=source.optJSONArray("publicScript")
            if(payload!=null&&payload.length()>1) {
                data.roles.clear(); data.roles.putAll(data.official);data.supplementalRoleIds.clear()
                data.publicScript=JSONArray(payload.toString())
                data.scriptIds=strings(source.optJSONArray("scriptIds")).toMutableList()
                for(entry in objects(payload)) {
                    val id=entry.optString("id")
                    if(id=="_meta")continue
                    val base=data.official[id]?.raw?.let { JSONObject(it.toString()) }?:JSONObject()
                    for(k in entry.keys())base.put(k,entry.opt(k))
                    data.roles[id]=GrimoireData.Role(base)
                }
            }
            source.optJSONArray("supplementalRoles")?.let{extras->
                if(extras.length()<=OfficialReleaseCatalog.MAX_ROLES)for(i in 0 until extras.length()){
                    val raw=extras.optJSONObject(i)?:continue
                    val checked=OfficialReleaseCatalog.role(raw);val id=checked.getString("id")
                    if(id !in data.roles){data.roles[id]=GrimoireData.Role(checked);data.supplementalRoleIds.add(id)}
                }
            }
            val snapshot=read(source) { id -> data.role(id)?.team }
            snapshot.applyTo(data,groupIds)
            return snapshot.timing?.value()
        }
    }
}
