package com.pocketgrimoire.v2.nativeapp

import java.util.ArrayDeque
import org.json.JSONArray
import org.json.JSONObject

/** The history owns immutable GameSnapshots, not aliased mutable JSON trees. */
class BoardHistory {
    private val undo=ArrayDeque<GameSnapshot>()
    private val redo=ArrayDeque<GameSnapshot>()
    fun clear(){undo.clear();redo.clear()}
    fun checkpoint(snapshot: GameSnapshot){
        undo.push(snapshot)
        while(undo.size>30)undo.removeLast()
        redo.clear()
    }
    fun canUndo()=!undo.isEmpty()
    fun canRedo()=!redo.isEmpty()
    fun undo(current: GameSnapshot): GameSnapshot? {
        if(undo.isEmpty())return null
        redo.push(current)
        return undo.pop()
    }
    fun redo(current: GameSnapshot): GameSnapshot? {
        if(redo.isEmpty())return null
        undo.push(current)
        return redo.pop()
    }
}

/** Archive capacity is authoritative; never evict an existing game on save/restore. */
object GameArchives {
    const val LIMIT=12
    @JvmStatic fun hasCapacity(archives: JSONArray)=archives.length()<LIMIT
    @JvmStatic fun prepend(archives: JSONArray, snapshot: JSONObject): JSONArray? {
        if(!hasCapacity(archives))return null
        return JSONArray().apply {
            put(snapshot);for(i in 0 until archives.length())put(archives.opt(i))
        }
    }
}
