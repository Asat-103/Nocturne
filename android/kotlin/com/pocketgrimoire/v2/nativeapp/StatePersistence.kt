package com.pocketgrimoire.v2.nativeapp

import android.content.SharedPreferences

/** Owns atomic state transitions and the single private damaged-save slot. */
class StatePersistence(private val storage:Storage) {
    constructor(prefs:SharedPreferences):this(AndroidStorage(prefs))
    interface Storage {
        fun text(key:String):String?
        fun flag(key:String):Boolean
        fun commit(strings:Map<String,String>,flags:Map<String,Boolean>,remove:Set<String>):Boolean
    }
    private class AndroidStorage(private val p:SharedPreferences):Storage {
        override fun text(key:String)=p.getString(key,null)
        override fun flag(key:String)=p.getBoolean(key,false)
        override fun commit(strings:Map<String,String>,flags:Map<String,Boolean>,remove:Set<String>):Boolean {
            val edit=p.edit()
            strings.forEach { (k,v) -> edit.putString(k,v) }
            flags.forEach { (k,v) -> edit.putBoolean(k,v) }
            remove.forEach(edit::remove)
            return edit.commit()
        }
    }
    private var blockedRaw:String?=null
    fun state()=storage.text(STATE)
    fun recoveryBlocked()=blockedRaw!=null
    fun recoveryPending()=recoveryBlocked()||storage.flag(PENDING)
    fun needsRecoveryNotice()=recoveryPending()&&!storage.flag(NOTICE)
    fun markRecoveryNoticeSeen() { storage.commit(emptyMap(),mapOf(NOTICE to true),emptySet()) }
    fun damagedSave()=blockedRaw?:storage.text(QUARANTINE)
    fun quarantine(raw:String):Boolean {
        val ok=storage.commit(mapOf(QUARANTINE to raw),mapOf(PENDING to true),setOf(NOTICE,STATE))
        blockedRaw=if(ok) null else raw
        return ok
    }
    fun save(raw:String):Boolean = !recoveryBlocked()&&storage.commit(mapOf(STATE to raw),emptyMap(),emptySet())
    fun restore(raw:String):Boolean {
        val blocked=blockedRaw
        if(blocked!=null&&!quarantine(blocked)) return false
        return storage.commit(mapOf(STATE to raw),emptyMap(),setOf(PENDING,NOTICE))
    }
    companion object {
        private const val STATE="state"
        private const val QUARANTINE="state_quarantine"
        private const val PENDING="state_recovery_pending"
        private const val NOTICE="state_recovery_notice_seen"
    }
}
