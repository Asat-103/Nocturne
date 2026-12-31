package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Run unchanged against Alpha03 Java baseline first (write digest) and again
 * against the next Kotlin state implementation (compare digest). No network,
 * device, role reveals or user saves. All fixtures are synthetic/private.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class GameStateParity {
    private Context context(){return RuntimeEnvironment.getApplication();}
    private SharedPreferences prefs(){return context().getSharedPreferences("pg_native_v2",0);}
    private GrimoireData fresh(){prefs().edit().clear().commit();return new GrimoireData(context());}
    private JSONObject copy(JSONObject o)throws Exception{return new JSONObject(o.toString());}
    private JSONObject player(JSONObject o,int i){return o.optJSONArray("players").optJSONObject(i);}
    private String digest(JSONObject object)throws Exception{
        JSONObject clean=copy(object);
        removeClock(clean);
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(
            GrimoireData.canonicalScriptJson(clean).getBytes(StandardCharsets.UTF_8)));
    }
    private void removeClock(JSONObject object)throws Exception{
        object.remove(GameDuration.KEY);
        // The user explicitly retired all experimental cover choices in Alpha06.
        // Historical fixture comparison excludes only that approved appearance
        // migration by mapping the single new Original to the old default.
        if("original".equals(object.optString("coverLook")))object.put("coverLook","gothic");
        JSONArray archives=object.optJSONArray("archives");
        if(archives!=null)for(int i=0;i<archives.length();i++)if(archives.optJSONObject(i)!=null)removeClock(archives.optJSONObject(i));
    }
    private void record(String label,String actual)throws Exception{
        String fixture=System.getProperty("state.parity.dir");
        if(fixture==null||fixture.isEmpty())return;
        Path dir=Path.of(fixture);Files.createDirectories(dir);Path path=dir.resolve(label+".sha256");
        if(Boolean.getBoolean("state.parity.write"))Files.writeString(path,actual);
        else assertEquals("V1 parity "+label,Files.readString(path).trim(),actual);
    }
    private GrimoireData fixture()throws Exception{
        GrimoireData d=fresh();
        // Keep the frozen old-state fixture on its explicit old cover choice.
        d.coverLook="gothic";
        JSONArray script=new JSONArray(d.publicScript.toString());
        JSONObject homebrew=new JSONObject().put("id","fixture_homebrew").put("name","Fixture homebrew")
            .put("team","townsfolk").put("ability","Synthetic test ability").put("firstNightReminder","")
            .put("reminders",new JSONArray().put("Synthetic marker"));
        script.put(homebrew);
        script.optJSONObject(0).put("fixtureIgnored","not imported").put("author","Synthetic author");
        d.applyScript(script,false);
        d.count=7;
        GrimoireData.Player p=new GrimoireData.Player("Ada","drunk","chef",false);
        p.uid="seat_1";p.notes="PRIVATE_SEAT_FIXTURE";p.dead=true;p.ghost=true;
        p.x=.29f;p.y=.85f;p.rotation=90;p.z=6;p.history.add("chef");
        GrimoireData.Reminder r=new GrimoireData.Reminder("Synthetic reminder","chef",0xffddccaa);
        r.uid="reminder_1";r.x=.1f;r.y=.2f;r.autoDisguise=true;p.reminders.add(r);
        d.players.add(p);
        GrimoireData.Player q=new GrimoireData.Player("Bryn","fixture_homebrew","fixture_homebrew",false);q.uid="seat_2";d.players.add(q);
        GrimoireData.Reminder loose=new GrimoireData.Reminder("Loose synthetic","",0xff222222);loose.uid="reminder_2";d.orphan.add(loose);
        d.notes="PRIVATE_STORYTELLER_FIXTURE";d.phase="day";d.day=3;d.covered=true;
        d.tokenSize=120;d.reminderSize=90;d.arrangeMode="horseshoe";
        d.bluffs.add("empath");d.bluffGroups.put("Demon bluffs",new ArrayList<>(List.of("empath","monk")));
        d.bluffGroups.put("Spare",new ArrayList<>(List.of("chef")));
        d.nightDone.put("1",new JSONObject().put("chef","completed"));
        d.disguises.put("drunk","chef");
        String support=d.official.values().stream().filter(x->"fabled".equals(x.team)).findFirst().orElseThrow().id;
        d.fabled.add(support);d.supportPositions.put(support,new float[]{.33f,.66f});
        d.customInfo.put(new JSONArray().put("Synthetic title").put("Synthetic information").put(2));
        d.customReminders.put(new JSONObject().put("text","Synthetic custom marker"));
        // Ensure generated group UIDs are deterministic across baseline/candidate.
        JSONObject state=d.fullJson();JSONArray groups=state.optJSONArray("bluffSets");
        for(int i=0;i<groups.length();i++)groups.optJSONObject(i).put("uid","fixture_group_"+i);
        d.load(state);d.save();d.validateBackup(d.fullJson());return d;
    }
    @Test public void exactVersionOneRoundTrip()throws Exception{
        GrimoireData d=fixture();
        JSONObject original=d.fullJson();
        record("full",digest(original));
        record("game",digest(d.gameJson()));
        record("player",digest(d.players.get(0).json()));
        record("reminder",digest(d.players.get(0).reminders.get(0).json()));
        GrimoireData.Player restoredPlayer=new GrimoireData.Player(copy(d.players.get(0).json()));
        assertEquals(digest(restoredPlayer.json()),digest(d.players.get(0).json()));
        GrimoireData.Reminder restoredReminder=new GrimoireData.Reminder(copy(d.orphan.get(0).json()));
        assertEquals(digest(restoredReminder.json()),digest(d.orphan.get(0).json()));
        d.drawRevealed=true;
        d.load(copy(original));assertFalse(d.drawRevealed);
        assertEquals(digest(original),digest(d.fullJson()));
        assertTrue(d.save());
        GrimoireData restarted=new GrimoireData(context());
        assertEquals(digest(d.fullJson()),digest(restarted.fullJson()));
        assertNotNull(restarted.role("fixture_homebrew"));
        assertEquals("fixture_homebrew",restarted.players.get(1).roleId);
        assertEquals("seat_1",restarted.players.get(0).uid);
    }

    @Test public void historicalFieldsAndNoReplay()throws Exception{
        GrimoireData d=fixture();
        JSONObject legacy=d.gameJson();
        legacy.remove("drawSlots");legacy.remove("bluffSets");
        legacy.put("drawOrder",new JSONArray().put("chef").put("imp").put(
            d.official.values().stream().filter(r->"traveller".equals(r.team)).findFirst().orElseThrow().id));
        legacy.put("drawChosen",true);
        legacy.put("bluffGroups",new JSONObject().put("Legacy",new JSONArray().put("chef")));
        legacy.put("drawActive",false);
        d.drawRevealed=true;d.loadGame(legacy);
        assertFalse(d.drawRevealed);
        assertEquals(List.of(1,2),d.drawSlots);
        assertTrue(d.drawChosen);
        assertEquals(List.of("Legacy"),new ArrayList<>(d.bluffGroups.keySet()));
        assertEquals(List.of("chef"),d.bluffGroups.get("Legacy"));
        // A valid V1 game with omitted publicScript keeps already hydrated roles.
        JSONObject partial=d.gameJson();partial.remove("publicScript");partial.remove("scriptIds");
        List<String> script=new ArrayList<>(d.scriptIds);d.loadGame(partial);
        assertEquals(script,d.scriptIds);assertNotNull(d.role("fixture_homebrew"));
        // Avoid hashing migrated random UID; verify deterministic semantic values instead.
        record("legacy",digest(d.gameJson().put("bluffSets",new JSONArray())));
    }

    @Test public void historyIsDetachedAndBounded()throws Exception{
        GrimoireData d=fixture();String before=digest(d.gameJson());
        d.checkpoint();
        d.notes="changed";d.players.get(0).notes="changed";d.players.get(0).reminders.clear();
        d.nightDone.put("1",new JSONObject().put("chef","different"));
        d.publicScript.optJSONObject(0).put("author","Changed only in active");
        String after=digest(d.gameJson());
        assertTrue(d.undoBoard());assertEquals(before,digest(d.gameJson()));
        assertTrue(d.redoBoard());assertEquals(after,digest(d.gameJson()));
        d.clearBoardHistory();
        for(int i=0;i<35;i++){d.checkpoint();d.notes="iteration-"+i;}
        int steps=0;while(d.undoBoard())steps++;
        assertEquals(30,steps);
        steps=0;while(d.redoBoard())steps++;
        assertEquals(30,steps);assertEquals("iteration-34",d.notes);
        assertTrue(d.undoBoard());assertTrue(d.canRedoBoard());
        d.checkpoint();assertFalse(d.canRedoBoard());assertTrue(d.canUndoBoard());
        record("history",digest(d.gameJson()));
    }

    interface Mutation {void change(JSONObject value)throws Exception;}
    private void reject(GrimoireData d,JSONObject source,String expected,Mutation mutation)throws Exception{
        JSONObject candidate=copy(source);mutation.change(candidate);
        String before=digest(d.fullJson());
        try{d.validateBackup(candidate);fail("Accepted invalid backup: "+expected);}
        catch(IllegalArgumentException failure){assertEquals(expected,failure.getMessage());}
        assertEquals("Rejected import cannot mutate game",before,digest(d.fullJson()));
    }
    @Test public void strictValidationMatrix()throws Exception{
        GrimoireData d=fixture();JSONObject good=d.fullJson();
        d.validateBackup(copy(good));
        reject(d,good,"Unsupported backup format",o->o.put("version",2));
        reject(d,good,"Unsafe backup key",o->o.put("constructor","bad"));
        reject(d,good,"Invalid game collections",o->o.put("players",new JSONObject()));
        reject(d,good,"Invalid script roles",o->o.optJSONArray("scriptIds").put("chef"));
        reject(d,good,"Invalid game phase or count",o->o.put("count",4));
        reject(d,good,"Bag exceeds seat count",o->o.put("bag",new JSONArray(List.of("chef","imp","spy","empath","monk","mayor","drunk","chef"))));
        reject(d,good,"Invalid game switch",o->o.put("covered","true"));
        reject(d,good,"Player roster mismatch",o->o.optJSONArray("roster").put(0,"other"));
        reject(d,good,"Invalid player record",o->player(o,0).put("roleId","unknown_fixture"));
        reject(d,good,"Invalid token position",o->player(o,0).remove("y"));
        reject(d,good,"Invalid rotation",o->player(o,0).put("rotation",360));
        reject(d,good,"Invalid stacking order",o->player(o,0).put("z",-1));
        reject(d,good,"Invalid role history",o->player(o,0).optJSONArray("history").put("unknown_fixture"));
        reject(d,good,"Invalid reminder source",o->player(o,0).optJSONArray("reminders").optJSONObject(0).put("autoDisguise","true"));
        reject(d,good,"Invalid token scaling",o->o.put("tokenSize",141));
        reject(d,good,"Invalid bluff set identity",o->o.optJSONArray("bluffSets").optJSONObject(0).put("label"," "));
        reject(d,good,"Invalid demon bluff",o->o.put("bluffs",new JSONArray().put("imp")));
        reject(d,good,"Invalid support role",o->{o.put("supportPositions",new JSONObject());o.put("fabled",new JSONArray().put("chef"));});
        reject(d,good,"Invalid night checklist",o->o.optJSONObject("nightDone").put("bad",new JSONObject()));
        reject(d,good,"Invalid numbered draw slot",o->o.put("drawSlots",new JSONArray().put(1).put(1)));
        reject(d,good,"Invalid interrupted draw",o->o.put("drawActive",true));
        reject(d,good,"Invalid information token",o->o.put("customInfo",new JSONArray().put(new JSONArray().put("one"))));
        reject(d,good,"Invalid custom reminder",o->o.put("customReminders",new JSONArray().put(new JSONObject())));
        reject(d,good,"Invalid PDF output",o->o.put("pdfOutput","invalid"));
        reject(d,good,"Invalid corner style",o->o.put("cornerStyle","invalid"));
        reject(d,good,"Invalid cover look",o->o.put("coverLook","invalid"));
        record("validation-still-valid",digest(d.fullJson()));
    }

    @Test public void archiveCapacityRestoreAndQuarantine()throws Exception{
        GrimoireData d=fixture();
        for(int i=0;i<12;i++){d.notes="archive-"+i;assertTrue(d.archiveCurrent());}
        assertEquals(12,d.archives.length());
        assertEquals("archive-11",d.archives.optJSONObject(0).optString("notes"));
        assertEquals("archive-0",d.archives.optJSONObject(11).optString("notes"));
        assertFalse(d.archiveCurrent());assertFalse(d.endActiveGame(true));
        assertEquals(2,d.players.size());
        JSONObject limit=d.fullJson();String before=digest(limit);
        try{d.restoreBackup(copy(limit));fail("Must not evict to restore");}
        catch(IllegalStateException expected){assertEquals("Backup has 12 saved games. End the current game before restoring.",expected.getMessage());}
        assertEquals(before,digest(d.fullJson()));
        record("archives",before);
        String raw="{\"version\":1,\"players\":{},\"notes\":\"damaged synthetic state\"}";
        prefs().edit().clear().putString("state",raw).commit();
        GrimoireData repaired=new GrimoireData(context());
        assertTrue(repaired.recoveryPending());assertEquals(raw,repaired.damagedSave());
        assertFalse(repaired.recoveryBlocked());assertEquals(0,repaired.players.size());
        assertTrue(repaired.needsRecoveryNotice());repaired.markRecoveryNoticeSeen();assertFalse(repaired.needsRecoveryNotice());
        assertEquals(raw,new GrimoireData(context()).damagedSave());
    }
}
