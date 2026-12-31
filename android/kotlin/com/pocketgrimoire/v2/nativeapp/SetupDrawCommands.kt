package com.pocketgrimoire.v2.nativeapp

import org.json.JSONObject
import java.security.SecureRandom
import java.util.Collections
import java.util.Random

/**
 * Storyteller setup and draw domain. Production uses SecureRandom; tests may
 * supply a deterministic Random. Persistence and history boundaries remain
 * explicit facade operations. No private character is revealed by this layer.
 */
object SetupDrawCommands {
    private const val DISGUISE_COLOR=0xffd9c89b.toInt()
    private fun teamIndex(role:GrimoireData.Role?) = role?.let { GrimoireData.TEAMS.indexOf(it.team) } ?: -1
    @JvmStatic fun playerRole(role:GrimoireData.Role?) = teamIndex(role) in 0..4
    @JvmStatic fun scriptRoles(data:GrimoireData):MutableList<GrimoireData.Role> =
        data.scriptIds.mapNotNull { data.role(it) }.toMutableList()
    @JvmStatic fun validDisguise(data:GrimoireData,actual:String,shown:String):Boolean {
        val role=data.role(shown) ?: return false
        if(shown !in data.scriptIds)return false
        if(actual=="lunatic")return role.team=="demon"
        if(shown in data.bag)return false
        return if(actual=="drunk")role.team=="townsfolk" else actual=="marionette" && role.team in listOf("townsfolk","outsider")
    }
    @JvmStatic fun regularPlayers(data:GrimoireData):Int =
        if(data.players.isEmpty())data.count.coerceAtMost(15) else data.players.count { p -> data.role(p.roleId)?.let{it.team!="traveller"}==true }
    @JvmStatic fun playable(data:GrimoireData):MutableList<GrimoireData.Role> {
        val result=scriptRoles(data).filter(::playerRole).toMutableList()
        if(data.count>15&&result.none{it.team=="traveller"}) result.addAll(data.official.values.filter{it.team=="traveller"})
        return result
    }
    @JvmStatic fun ensureSeats(data:GrimoireData) {
        while(data.seats.size<data.count)data.seats.add("Player "+(data.seats.size+1))
        while(data.seats.size>data.count)data.seats.removeAt(data.seats.size-1)
    }
    @JvmStatic fun split(n:Int):IntArray {
        val x=n.coerceAtMost(15)
        val base=when {
            x<=6 -> intArrayOf(3,x-5,1,1)
            x<=9 -> intArrayOf(5,x-7,1,1)
            x<=12 -> intArrayOf(7,x-10,2,1)
            else -> intArrayOf(9,x-13,3,1)
        }
        return base + (n-15).coerceAtLeast(0)
    }
    @JvmStatic fun isTeensy(data:GrimoireData):Boolean {
        if(data.edition!="custom")return false
        val type=ScriptCatalogue.meta(data.publicScript).optString("script_type")
        if(type.equals("Teensyville",true))return true
        if(type.equals("Full",true))return false
        val n=data.scriptIds.count { teamIndex(data.role(it)) in 0..3 }
        return n in 1..13
    }
    @JvmStatic fun actual(data:GrimoireData):IntArray {
        val a=IntArray(5)
        for(id in data.bag){val index=teamIndex(data.role(id));if(index in 0..4)a[index]++}
        return a
    }
    private fun policyRole(role:GrimoireData.Role)=SetupPolicy.Role(role.id,role.name,role.team,role.ability,role.setup)
    private fun selectedRules(data:GrimoireData)=
        (data.bag + data.fabled.distinct()).mapNotNull{data.role(it)?.let(::policyRole)}
    @JvmStatic fun target(data:GrimoireData):IntArray =
        SetupPolicy.target(split(data.count),data.outsiderAdjust,selectedRules(data),actual(data))
    @JvmStatic fun setupReview(data:GrimoireData):List<String>{
        val selected=selectedRules(data)
        return selected.distinctBy{it.id}.flatMap{role->SetupPolicy.review(role,selected).map{"${role.name} · $it"}}
    }
    private fun jinxPairs(data:GrimoireData,roles:List<GrimoireData.Role>):Set<String> {
        val pairs=linkedSetOf<String>();val ids=roles.mapTo(hashSetOf()){it.id}
        for(i in 0 until data.jinxes.length()){
            val source=data.jinxes.optJSONObject(i)?:continue
            val a=source.optString("id");if(a !in ids)continue
            val rows=source.optJSONArray("jinx")?:continue
            for(j in 0 until rows.length()){val b=rows.optJSONObject(j)?.optString("id")?:continue;if(b in ids)pairs+=SetupPolicy.pairKey(a,b)}
        }
        for(role in roles){
            val rows=role.raw.optJSONArray("jinxes")?:continue
            for(j in 0 until rows.length()){val b=rows.optJSONObject(j)?.optString("id")?:continue;if(b in ids)pairs+=SetupPolicy.pairKey(role.id,b)}
        }
        return pairs
    }
    @JvmStatic fun addBag(data:GrimoireData,id:String):Boolean {
        if(data.bag.size>=data.count||!data.allowDuplicates&&id in data.bag||!playerRole(data.role(id)))return false
        data.bag.add(id);return true
    }
    internal data class BagRequest(
        val options:List<SetupPolicy.Role>,val count:Int,val adjustment:Int,
        val previous:List<String>,val support:List<String>,val jinxes:Set<String>
    )
    @JvmStatic internal fun bagRequest(data:GrimoireData):BagRequest{
        val roles=playable(data)
        return BagRequest(roles.map(::policyRole),data.count,data.outsiderAdjust,data.bag.toList(),data.fabled.toList(),jinxPairs(data,roles))
    }
    @JvmStatic internal fun plan(request:BagRequest,rng:Random):List<String>? =
        SetupPolicy.plan(request.options,split(request.count),request.adjustment,request.previous,request.jinxes,rng)
    @JvmStatic internal fun applyBag(data:GrimoireData,request:BagRequest,planned:List<String>?):Boolean{
        if(planned==null||planned.size!=data.count||data.drawActive||bagRequest(data)!=request)return false
        val previous=data.bag;data.bag=planned.toMutableList()
        if(!actual(data).contentEquals(target(data))){data.bag=previous;return false}
        data.disguises.keys.retainAll(data.bag.toSet())
        return true
    }
    @JvmStatic fun autoBag(data:GrimoireData):Boolean=autoBag(data,SecureRandom())
    @JvmStatic fun autoBag(data:GrimoireData,rng:Random):Boolean {
        val request=bagRequest(data)
        return applyBag(data,request,plan(request,rng))
    }
    @JvmStatic fun beginDraw(data:GrimoireData,random:Boolean)=beginDraw(data,random,if(random)SecureRandom()else null)
    @JvmStatic fun beginDraw(data:GrimoireData,random:Boolean,rng:Random?) {
        ensureSeats(data)
        data.drawOrder=data.bag.toMutableList()
        if(random) {
            val (travellers,regular)=data.drawOrder.partition{data.role(it)?.team=="traveller"}
            val standard=regular.toMutableList()
            Collections.shuffle(standard,rng ?: SecureRandom())
            standard.addAll(travellers); data.drawOrder=standard
        }
        data.drawSlots.clear();for(i in 1..hiddenDrawCount(data))data.drawSlots.add(i)
        data.drawChosen=false;data.drawIndex=0;data.drawActive=true;data.drawRevealed=false
        data.manualDraw=!random;data.covered=true
    }
    @JvmStatic fun chooseDrawSlot(data:GrimoireData,number:Int):Boolean {
        val total=hiddenDrawCount(data)
        if(!data.drawActive||data.manualDraw||data.drawChosen||data.drawIndex>=total)return false
        val index=data.drawSlots.indexOf(number)
        if(index<data.drawIndex||index>=total)return false
        Collections.swap(data.drawSlots,index,data.drawIndex)
        Collections.swap(data.drawOrder,index,data.drawIndex)
        data.drawChosen=true
        return true
    }
    @JvmStatic fun hiddenDrawCount(data:GrimoireData):Int=data.drawOrder.count{data.role(it)?.team!="traveller"}
    @JvmStatic fun canAddSelected(data:GrimoireData)=data.bag.isNotEmpty()&&data.players.size+data.bag.size<=20
    private fun makePlayer(name:String,actual:String,shown:String,role:GrimoireData.Role?):GrimoireData.Player {
        val player=GrimoireData.Player(name,actual,shown,role?.evil()==true)
        if(actual!=shown) player.reminders.add(GrimoireData.Reminder("Is the "+role!!.name,actual,DISGUISE_COLOR).also{it.autoDisguise=true})
        return player
    }
    /** Caller has already checkpointed if this adds any board players. */
    @JvmStatic fun addSelected(data:GrimoireData):Int {
        if(!canAddSelected(data))return 0
        val added=data.bag.size;val original=data.players.size
        for((i,actual) in data.bag.withIndex()){
            val shown=data.disguises.getOrDefault(actual,actual)
            val role=data.role(actual)
            if(!playerRole(role))continue
            val name=data.seats.getOrNull(original+i) ?: "Player "+(original+i+1)
            data.players.add(makePlayer(name,actual,shown,role))
        }
        data.bag.clear();data.drawOrder.clear();data.drawSlots.clear();data.drawIndex=0
        finishDraw(data);return added
    }
    @JvmStatic fun dealAll(data:GrimoireData) {
        ensureSeats(data);data.players.clear()
        for((i,actual) in data.drawOrder.withIndex()){
            val shown=data.disguises.getOrDefault(actual,actual)
            data.players.add(makePlayer(data.seats[i],actual,shown,data.role(actual)))
        }
        finishDraw(data)
    }
    private fun finishDraw(data:GrimoireData) {
        data.drawActive=false;data.drawRevealed=false;data.drawChosen=false;data.manualDraw=false;data.covered=false
    }
    @JvmStatic fun reset(data:GrimoireData,bluffIds:MutableMap<String,String>) {
        data.players.clear();data.bag.clear();data.drawOrder.clear();data.seats.clear();data.bluffs.clear()
        data.bluffGroups.clear();bluffIds.clear();data.supportPositions.clear();data.fabled.clear()
        data.orphan.clear();data.disguises.clear();data.phase="night";data.day=1
        data.nightDone=JSONObject();data.notes="";data.covered=false;data.drawActive=false;data.drawRevealed=false
        data.drawChosen=false;data.drawSlots.clear();data.manualDraw=false;data.drawIndex=0
        data.allowDuplicates=false;data.outsiderAdjust=0
    }
}
