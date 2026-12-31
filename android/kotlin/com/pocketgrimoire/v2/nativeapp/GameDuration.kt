package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import org.json.JSONObject
import org.json.JSONException

/** Immutable duration state. The serialized V8 timing format and clock rules remain
 * unchanged; no guessed duration across a boot or knowledge of the wall clock. */
class GameDuration private constructor(private val state: State,private val duration:Long,
                                       private val anchor:Long,private val boot:Int,private val ended:Boolean) {
    private enum class State(val wire:String) {
        DRAFT("draft"), UNKNOWN("unknown"), ACTIVE("active"), FROZEN("frozen");
        companion object {
            fun parse(s:String)=values().firstOrNull{it.wire==s}
        }
    }
    interface Clock { fun elapsed():Long; fun boot():Int }

    fun isDraft()=state==State.DRAFT
    fun start(clock:Clock)=if(isDraft()) GameDuration(State.ACTIVE,0,clock.elapsed(),clock.boot(),false) else this
    fun millis(clock:Clock):Long {
        if(state==State.FROZEN) return duration
        if(state!=State.ACTIVE) return -1
        val now=clock.elapsed()
        val b=clock.boot()
        return if((boot>=0&&b>=0&&boot!=b)||now<anchor||duration<0||now-anchor>MAX-duration) -1
        else duration+now-anchor
    }
    fun json(clock:Clock):JSONObject {
        val d=millis(clock)
        if(state==State.ACTIVE&&d<0) return unknown().json(clock)
        return build(state,d,if(state==State.ACTIVE)clock.elapsed() else 0,
            if(state==State.ACTIVE)clock.boot() else -1,ended)
    }
    fun frozen(clock:Clock,end:Boolean)=build(State.FROZEN,millis(clock),0,-1,end)

    companion object {
        const val KEY="gameTiming"
        const val MAX=366L*24*60*60*1000
        @JvmStatic fun system(c:Context):Clock=object:Clock {
            override fun elapsed()=SystemClock.elapsedRealtime()
            override fun boot()=try {
                Settings.Global.getInt(c.contentResolver,Settings.Global.BOOT_COUNT,-1)
            }catch(_:Exception){-1}
        }
        @JvmStatic fun draft()=GameDuration(State.DRAFT,-1,0,-1,false)
        @JvmStatic fun unknown()=GameDuration(State.UNKNOWN,-1,0,-1,false)
        private fun build(state:State,d:Long,a:Long,b:Int,e:Boolean):JSONObject=try {
            JSONObject().apply {
                put("version",1);put("state",state.wire);put("durationMillis",d)
                put("elapsedAnchor",a);put("boot",b);put("ended",e)
            }
        }catch(x:JSONException){throw AssertionError(x)}
        @JvmStatic fun valid(x:JSONObject?):Boolean {
            if(x==null||x.length()!=6||x.opt("version")!=1||x.opt("state") !is String||x.opt("ended") !is Boolean) return false
            val d=number(x.opt("durationMillis"),-2)
            val a=number(x.opt("elapsedAnchor"),-1)
            val b=number(x.opt("boot"),-2)
            if(d < -1||d>MAX||a<0||b< -1||b>Int.MAX_VALUE)return false
            return when(State.parse(x.optString("state"))) {
                State.DRAFT,State.UNKNOWN -> d==-1L&&a==0L&&b==-1L&&!x.optBoolean("ended")
                State.ACTIVE -> d>=0&&!x.optBoolean("ended")
                State.FROZEN -> a==0L&&b==-1L
                null -> false
            }
        }
        private fun number(x:Any?,fallback:Long):Long=when(x){is Int->x.toLong();is Long->x;else->fallback}
        @JvmStatic fun restore(x:JSONObject?,hasPlayers:Boolean,clock:Clock,portable:Boolean):GameDuration {
            if(x==null)return if(hasPlayers)unknown() else draft()
            if(!valid(x))return unknown()
            val state=State.parse(x.optString("state"))!!
            val d=x.optLong("durationMillis")
            val b=x.optInt("boot")
            if(state==State.FROZEN||state==State.ACTIVE&&portable)return if(d<0)unknown() else GameDuration(State.ACTIVE,d,clock.elapsed(),clock.boot(),false)
            if(state==State.DRAFT)return if(hasPlayers)unknown() else draft()
            if(state==State.UNKNOWN)return unknown()
            val duration=GameDuration(state,d,x.optLong("elapsedAnchor"),b,false)
            return if(b<0||clock.boot()<0||duration.millis(clock)<0)unknown() else duration
        }
        @JvmStatic fun savedMillis(game:JSONObject?):Long {
            val x=game?.optJSONObject(KEY)
            return if(valid(x)&&x!!.optString("state")=="frozen") x.optLong("durationMillis") else -1
        }
        @JvmStatic fun savedEnded(game:JSONObject?):Boolean {
            val x=game?.optJSONObject(KEY)
            return valid(x)&&x!!.optString("state")=="frozen"&&x.optBoolean("ended")
        }
        @JvmStatic fun label(millis:Long):String {
            if(millis<0)return ""
            val min=millis/60000
            if(min==0L)return "<1 min"
            val h=min/60;val m=min%60
            return if(h==0L)"$m min" else h.toString()+"h"+if(m==0L)"" else " ${m}m"
        }
    }
}

