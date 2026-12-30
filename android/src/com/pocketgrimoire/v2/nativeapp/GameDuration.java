package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.os.SystemClock;
import android.provider.Settings;
import org.json.*;

/** Game duration includes time away from the app on the same boot, independent of wall-clock changes.
 * Unknown across a reboot when continuity cannot be established; no guessed historic timing. */
public final class GameDuration {
    static final String KEY="gameTiming";
    static final long MAX=366L*24*60*60*1000;
    private final String state; // draft, unknown, active, frozen
    private final long duration, anchor;
    private final int boot;
    private final boolean ended;
    interface Clock {long elapsed();int boot();}
    static Clock system(Context c){return new Clock(){public long elapsed(){return SystemClock.elapsedRealtime();} public int boot(){try{return Settings.Global.getInt(c.getContentResolver(),Settings.Global.BOOT_COUNT,-1);}catch(Exception e){return -1;}}};}
    private GameDuration(String s,long d,long a,int b,boolean e){state=s;duration=d;anchor=a;boot=b;ended=e;}
    static GameDuration draft(){return new GameDuration("draft",-1,0,-1,false);}
    static GameDuration unknown(){return new GameDuration("unknown",-1,0,-1,false);}
    boolean isDraft(){return "draft".equals(state);}
    GameDuration start(Clock clock){return isDraft()?new GameDuration("active",0,clock.elapsed(),clock.boot(),false):this;}
    long millis(Clock clock){
        if("frozen".equals(state))return duration;
        if(!"active".equals(state))return -1;
        long now=clock.elapsed();int b=clock.boot();
        if((boot>=0&&b>=0&&boot!=b)||now<anchor||duration<0||now-anchor>MAX-duration)return -1;
        return duration+now-anchor;
    }
    JSONObject json(Clock clock){
        long d=millis(clock);
        if("active".equals(state)&&d<0)return unknown().json(clock);
        return build(state,d,"active".equals(state)?clock.elapsed():0,"active".equals(state)?clock.boot():-1,ended);
    }
    JSONObject frozen(Clock clock,boolean end){return build("frozen",millis(clock),0,-1,end);}
    private static JSONObject build(String s,long d,long a,int b,boolean e){JSONObject o=new JSONObject();try{o.put("version",1);o.put("state",s);o.put("durationMillis",d);o.put("elapsedAnchor",a);o.put("boot",b);o.put("ended",e);return o;}catch(JSONException x){throw new AssertionError(x);}}
    static boolean valid(JSONObject x){
        if(x==null||x.length()!=6||!Integer.valueOf(1).equals(x.opt("version"))||!(x.opt("state") instanceof String)||!(x.opt("ended") instanceof Boolean))return false;
        String s=x.optString("state");long d=number(x.opt("durationMillis"),-2),a=number(x.opt("elapsedAnchor"),-1),b=number(x.opt("boot"),-2);
        if(d < -1||d>MAX||a<0||b< -1||b>Integer.MAX_VALUE)return false;
        switch(s){case "draft":case "unknown":return d==-1&&a==0&&b==-1&&!x.optBoolean("ended");case "active":return d>=0&&!x.optBoolean("ended");case "frozen":return a==0&&b==-1;default:return false;}
    }
    private static long number(Object x,long fallback){return x instanceof Integer||x instanceof Long?((Number)x).longValue():fallback;}
    static GameDuration restore(JSONObject x,boolean hasPlayers,Clock clock,boolean portable){
        if(x==null)return hasPlayers?unknown():draft();
        if(!valid(x))return unknown();
        String s=x.optString("state");long d=x.optLong("durationMillis");int b=x.optInt("boot");
        if("frozen".equals(s)||("active".equals(s)&&portable))return d<0?unknown():new GameDuration("active",d,clock.elapsed(),clock.boot(),false);
        if("draft".equals(s))return hasPlayers?unknown():draft();
        if("unknown".equals(s))return unknown();
        GameDuration g=new GameDuration(s,d,x.optLong("elapsedAnchor"),b,false);
        // An unavailable boot marker cannot prove continuity after process restart.
        if(b<0||clock.boot()<0||g.millis(clock)<0)return unknown();
        return g;
    }
    public static long savedMillis(JSONObject game){JSONObject x=game==null?null:game.optJSONObject(KEY);return valid(x)&&"frozen".equals(x.optString("state"))?x.optLong("durationMillis"):-1;}
    public static boolean savedEnded(JSONObject game){JSONObject x=game==null?null:game.optJSONObject(KEY);return valid(x)&&"frozen".equals(x.optString("state"))&&x.optBoolean("ended");}
    public static String label(long millis){if(millis<0)return "";long min=millis/60000;if(min==0)return "<1 min";long h=min/60,m=min%60;if(h==0)return m+" min";return h+"h"+(m==0?"":" "+m+"m");}
}
