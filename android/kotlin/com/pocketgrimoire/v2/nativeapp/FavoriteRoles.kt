package com.pocketgrimoire.v2.nativeapp

import android.content.Context

/** Public character IDs only; independent of any active game or draft. */
object FavoriteRoles {
    private const val PREFS = "nocturne_character_favorites"
    private const val KEY = "ids"
    private val ID = Regex("[A-Za-z0-9_:-]{1,120}")
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @JvmStatic fun valid(id: String?) = id != null && id != "_meta" && ID.matches(id)
    @JvmStatic fun ids(context: Context): MutableSet<String> =
        LinkedHashSet(prefs(context).getStringSet(KEY, emptySet()).orEmpty())

    @JvmStatic fun contains(context: Context, id: String?) =
        valid(id) && ids(context).contains(id)

    @JvmStatic @Synchronized fun set(context: Context, id: String?, favorite: Boolean): Boolean {
        if (!valid(id) || id == null) return false
        val all = ids(context)
        if (favorite) all.add(id) else all.remove(id)
        return prefs(context).edit().putStringSet(KEY, LinkedHashSet(all)).commit()
    }
}
