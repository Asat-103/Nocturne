package com.pocketgrimoire.v2.nativeapp

/** Resolve the official night-sheet's :reminder: placeholders against a role's
 * actual printed reminder labels. Multi-label mappings are limited to cases
 * verified against the bundled official almanac and night-sheet instruction.
 * If the instruction is unfamiliar or uses a conditional/ambiguous token,
 * retain an honest generic placeholder rather than inventing a mapping. */
object NightReminderHints {
    private val placeholder=Regex(":reminder:")
    private data class Mapping(val phrase:String,val labels:List<String>)
    private fun m(phrase:String,vararg labels:String)=Mapping(phrase,labels.toList())
    private val mappings=mapOf(
        "grandmother" to listOf(m("Grandmother dies too","Dead")),
        "innkeeper" to listOf(m("Innkeeper chooses 2 players","Safe","Safe","Drunk")),
        "lycanthrope" to listOf(m("Lycanthrope chooses a player","Dead")),
        "courtier" to listOf(m("Courtier might choose a character","Drunk 1","No Ability")),
        "professor" to listOf(m("Professor might choose a dead player","Alive","No Ability")),
        "mezepheles" to listOf(m("good player said the secret word","Turns Evil","No Ability")),
        "godfather" to listOf(m("Outsider died today","Dead")),
        "harpy" to listOf(m("Harpy chooses 2 players","Mad","2nd")),
        "assassin" to listOf(m("Assassin might choose a player","Dead","No Ability")),
        "widow" to listOf(m("Widow chooses a player","Poisoned","Know")),
        "organgrinder" to listOf(m("Organ Grinder either nods","Drunk")),
        "pukka" to listOf(m("previously poisoned player dies","Poisoned","Dead"),m("Pukka chooses a player","Poisoned")),
        "lilmonsta" to listOf(m("player might die","Is The Demon","Dead"),m("Wake the Minions","Is The Demon")),
        "nodashii" to listOf(m("No Dashii chooses a player","Dead")),
        "shabaloth" to listOf(m("previously chosen player might be resurrected","Alive","Dead","Dead")),
        "po" to listOf(m("chooses 3 players","Dead","Dead","Dead","Dead")),
        "zombuul" to listOf(m("no one died today","Dead")),
        "vigormortis" to listOf(m("poison a neighboring Townsfolk","Dead","Has Ability","Poisoned")),
        "fanggu" to listOf(m("chose an Outsider","Dead","Once")),
        "lleech" to listOf(m("Lleech chooses a player","Poisoned"),m("Lleech chooses a player","Dead")),
        "alhadikhia" to listOf(m("Al-Hadikhia chooses 3 players","1","2","3")),
        "legion" to listOf(m("player might die","Dead")),
        "angel" to listOf(m("players are protected by the Angel","Protected"))
    )
    /** One slot per placeholder in original order, including repeated labels.
     * The same raw instruction is used by the native panel and exported PDF. */
    @JvmStatic @JvmOverloads fun resolve(text:String,role:GrimoireData.Role?,first:Boolean?=null):List<String?> {
        val count=placeholder.findAll(text).count()
        if(count==0)return emptyList()
        val available=role?.reminders?.distinct().orEmpty()
        if(available.size==1)return List(count){available.first()}
        if(role==null||role.edition=="custom")return List(count){null}
        // Two-phase instructions with identical wording need the caller's
        // role text; if both phases actually match but demand different
        // tokens, there is no truthful phase-independent answer.
        if(role.id=="lleech"){
            val exact=when{
                first==true&&text==role.first->"Poisoned"
                first==false&&text==role.other->"Dead"
                role.first!=role.other&&text==role.first->"Poisoned"
                role.first!=role.other&&text==role.other->"Dead"
                else->null
            }
            return List(count){exact?.takeIf{it in available}}
        }
        val mapped=mappings[role.id]?.firstOrNull{
            it.labels.size==count&&text.contains(it.phrase,true)&&it.labels.all(available::contains)
        }
        return mapped?.labels?:List(count){null}
    }
    @JvmStatic @JvmOverloads fun format(text:String,role:GrimoireData.Role?,first:Boolean?=null):String {
        val plain=text.replace(Regex("\\*([^*]+)\\*"),"$1")
        val slots=resolve(text,role,first)
        if(slots.isEmpty())return plain
        var index=0
        val value=placeholder.replace(plain){
            slots.getOrNull(index++)?.let{"[Reminder: $it]"}?:"[Reminder]"
        }
        val alternatives=role?.reminders?.distinct().orEmpty()
        return value+(if(slots.any{it==null}&&alternatives.isNotEmpty())"\nReminder tokens: "+alternatives.joinToString(" · ") else "")
    }
}
