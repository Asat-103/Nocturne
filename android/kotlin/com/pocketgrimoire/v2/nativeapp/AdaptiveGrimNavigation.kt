package com.pocketgrimoire.v2.nativeapp

/** Automatic tablet relocation is view-only. Explicitly assigned pull tabs
 * and saved quick-tool order are never altered by the workspace. */
object AdaptiveGrimNavigation {
    @JvmStatic fun canonical(key:String):String = if(key=="Info")"Show" else key

    @JvmStatic fun relocated(
        requestedPulls:List<String>, visiblePulls:List<String>, quick:List<String>
    ):List<String> {
        val pinned=quick.map(::canonical).toSet()
        return listOf("Night","Notes").filter {
            it in requestedPulls && it !in visiblePulls && it !in pinned
        }
    }

    @JvmStatic fun dock(quick:List<String>, relocated:List<String>, rail:Boolean):List<String> {
        val tools=ArrayList<String>()
        if(rail)tools.addAll(relocated)
        for(key in quick)if(key!="Home" && tools.none{canonical(it)==canonical(key)})tools.add(key)
        tools.add("Home")
        return tools
    }
}
