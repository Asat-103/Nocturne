package com.pocketgrimoire.v2.nativeapp

import org.json.JSONObject

/** Scoped per-night checklist state. Completion belongs to stable player IDs,
 * not mutable seat indices; the original singleton role key is retained. */
object NightChecklist {
    data class Step(val id:String,val role:GrimoireData.Role?,val label:String,val instruction:String,
        val all:List<GrimoireData.Player>,val visible:List<GrimoireData.Player>,val unseated:GrimoireData.UnseatedToken?=null)
    data class Discretion(val role:GrimoireData.Role,val note:String)
    data class Plan(val steps:List<Step>,val discretion:List<Discretion>)

    @JvmStatic fun seatKey(role:String,p:GrimoireData.Player)="$role@${p.uid}"
    @JvmStatic fun hasSeatKeys(checked:JSONObject,role:String)=checked.keys().asSequence().any{it.startsWith("$role@")}
    @JvmStatic fun seatComplete(checked:JSONObject,role:String,p:GrimoireData.Player)=
        checked.has(seatKey(role,p))||!hasSeatKeys(checked,role)&&checked.has(role)
    @JvmStatic fun groupComplete(checked:JSONObject,role:String,visible:List<GrimoireData.Player>)=
        if(visible.isEmpty())checked.has(role) else visible.all{seatComplete(checked,role,it)}
    @JvmStatic fun setSeats(checked:JSONObject,role:String,all:List<GrimoireData.Player>,changed:List<GrimoireData.Player>,done:Boolean){
        if(all.isEmpty()||changed.isEmpty()){
            if(done)GrimoireData.put(checked,role,"completed") else checked.remove(role)
            return
        }
        if(!hasSeatKeys(checked,role)&&checked.has(role))for(p in all)GrimoireData.put(checked,seatKey(role,p),"completed")
        checked.remove(role)
        for(p in changed){
            val key=seatKey(role,p)
            if(done)GrimoireData.put(checked,key,"completed") else checked.remove(key)
        }
        if(all.size==1&&checked.has(seatKey(role,all[0])))GrimoireData.put(checked,role,"completed")
    }
    @JvmStatic fun instruction(text:String,role:GrimoireData.Role?):String=NightReminderHints.format(text,role)

    /** Badge order for roles actually represented by seats on the board.
     * Duplicate roles share a wake step; no vacant script roles consume a rank.
     * Unlisted custom wake roles follow the ordered roles deterministically. */
    @JvmStatic fun badgeRanks(data:GrimoireData,first:Boolean):Map<String,Int>{
        val active=(data.players.filterNot{it.dead}.mapNotNull{data.displayRole(it)}+data.unseatedTokens.mapNotNull{data.role(it.roleId)})
            .filter{(if(first)it.first else it.other).isNotEmpty()}.map{it.id}.toSet()
        val order=GrimoireData.strings(GrimoireData.meta(data.publicScript).optJSONArray(if(first)"firstNight" else "otherNight"))
            .ifEmpty{if(first)data.firstNight else data.otherNight}
        val result=LinkedHashMap<String,Int>()
        (order+active).forEach{if(it in active && it !in result)result[it]=result.size+1}
        return result
    }
    /** Resolve visible rows, including fake-perceived Drunk/Marionette seats,
     * dusk/dawn, first-night info and Storyteller discretion. No view logic. */
    @JvmStatic fun plan(data:GrimoireData,first:Boolean,showNotInPlay:Boolean):Plan{
        val meta=GrimoireData.meta(data.publicScript)
        val order=GrimoireData.strings(meta.optJSONArray(if(first)"firstNight" else "otherNight"))
            .ifEmpty{if(first)data.firstNight else data.otherNight}
        val already=HashSet<String>()
        val steps=ArrayList<Step>()
        fun looseSteps(id:String):List<Step>{
            val role=data.role(id)?:return emptyList()
            val instruction=if(first)role.first else role.other
            if(instruction.isEmpty())return emptyList()
            val tokens=data.unseatedTokens.filter{it.roleId==id}
            return tokens.mapIndexed{i,t->
                val label=role.name+" · Unseated"+(if(tokens.size>1)" "+(i+1) else "")
                Step("unseated:"+t.uid+":"+id,role,label,instruction,emptyList(),emptyList(),t)
            }
        }
        for(id in order){
            already.add(id)
            val all=data.players.filter{p->p.roleId==id||((p.roleId=="drunk"||p.roleId=="marionette")&&p.perceived==id)}
            val visible=all.filter{!it.dead||data.showDeadNight}
            val role=data.role(id)
            var label=role?.name?:id
            var reminder=if(role==null)"" else if(first)role.first else role.other
            when(id){
                "dusk"->{label="Dusk";reminder="All players close their eyes."}
                "dawn"->{label="Dawn";reminder="All players open their eyes."}
                "minioninfo","demoninfo"->{
                    if(!first||(data.regularPlayers()<=6&&"toymaker" !in data.fabled))continue
                    label=if(id=="minioninfo")"Minion Info" else "Demon Info"
                    reminder=if(id=="minioninfo")"Wake Minions. Show the Demon and fellow Minions."
                    else "Wake Demon. Show Minions and three good bluffs."
                }
                else->if(visible.isEmpty()&&id !in data.fabled){
                    val loose=looseSteps(id)
                    if(loose.isNotEmpty()){steps.addAll(loose);continue}
                    if(!(showNotInPlay&&all.isEmpty()&&id in data.scriptIds))continue
                }
            }
            if(reminder.isNotEmpty())steps.add(Step(id,role,label,reminder,all,visible))
            steps.addAll(looseSteps(id))
        }
        // If a custom script omitted a waking loose role from its explicit order,
        // give it a distinct, checkable Storyteller entry before Dawn.
        val extra=data.unseatedTokens.map{it.roleId}.distinct().filter{it !in already}.flatMap(::looseSteps)
        if(extra.isNotEmpty()){val dawn=steps.indexOfFirst{it.id=="dawn"};steps.addAll(if(dawn>=0)dawn else steps.size,extra)}
        val discretion=data.players.mapNotNull {p->
            val role=data.role(p.roleId)?:return@mapNotNull null
            if(role.id in already||p.dead&&!data.showDeadNight)return@mapNotNull null
            val note=if(first)role.first else role.other
            if(note.isEmpty())null else Discretion(role,note)
        }
        return Plan(steps,discretion)
    }
}
