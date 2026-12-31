package com.pocketgrimoire.v2.nativeapp

/** One roster-aware source for available reminder tokens and a bounded, locally
 * scoped recent-use list. Recents are token templates, never attached instances. */
object ReminderCatalog {
    private const val MAX_RECENTS=12
    private const val DEFAULT_COLOR=0xffd9c89b.toInt()
    private data class Key(val roleId:String,val text:String)
    private val used=java.util.WeakHashMap<GrimoireData,LinkedHashMap<Key,Int>>()

    @JvmStatic fun tokens(data:GrimoireData,allRoles:Boolean,query:String):List<GrimoireData.Reminder>{
        val q=query.trim().lowercase(java.util.Locale.ROOT)
        val roles=LinkedHashMap<String,GrimoireData.Role>()
        fun add(role:GrimoireData.Role?){if(role!=null)roles.putIfAbsent(role.id,role)}
        for(p in data.players){
            add(data.role(p.roleId))
            add(data.displayRole(p))
        }
        for(id in data.fabled)add(data.role(id))
        for(role in if(allRoles)data.roles.values else data.scriptRoles())add(role)
        val result=LinkedHashMap<Key,GrimoireData.Reminder>()
        for(role in roles.values) for(label in role.reminders){
            if((role.name+" "+label).lowercase(java.util.Locale.ROOT).contains(q))
                result.putIfAbsent(Key(role.id,label),GrimoireData.Reminder(label,role.id,DEFAULT_COLOR))
        }
        for(i in 0 until data.customReminders.length()){
            val item=data.customReminders.optJSONObject(i)?:continue
            val label=item.optString("text")
            if(label.lowercase(java.util.Locale.ROOT).contains(q))
                result.putIfAbsent(Key("",label),GrimoireData.Reminder(label,"",DEFAULT_COLOR))
        }
        return result.values.toList()
    }

    @JvmStatic fun remember(data:GrimoireData,reminder:GrimoireData.Reminder){
        val recent=used.getOrPut(data){LinkedHashMap()}
        val key=Key(reminder.roleId,reminder.text)
        recent.remove(key)
        recent[key]=reminder.color
        while(recent.size>MAX_RECENTS)recent.remove(recent.keys.first())
    }

    @JvmStatic fun recents(data:GrimoireData,available:List<GrimoireData.Reminder>,query:String):List<GrimoireData.Reminder>{
        val keys=available.mapTo(HashSet()){Key(it.roleId,it.text)}
        val q=query.trim().lowercase(java.util.Locale.ROOT)
        return used[data]?.entries?.toList()?.asReversed()?.mapNotNull{(key,color)->
            if(key in keys || key.roleId.isEmpty()&&key.text.lowercase(java.util.Locale.ROOT).contains(q))
                GrimoireData.Reminder(key.text,key.roleId,color) else null
        }?:emptyList()
    }
}
