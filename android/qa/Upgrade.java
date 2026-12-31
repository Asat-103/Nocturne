package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import java.nio.file.Files;
import java.nio.file.Path;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

/** Run on the baseline with -Dfixture.write=true, then on the candidate against the same file. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class Upgrade {
    @Test public void resumeAndRestore() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        var prefs = c.getSharedPreferences("pg_native_v2", 0);
        prefs.edit().clear().commit();
        Path fixture = Path.of(System.getProperty("fixture.path"));
        if (Boolean.getBoolean("fixture.write")) {
            var d = new GrimoireData(c);
            var seat = new GrimoireData.Player("South", "drunk", "chef", false);
            seat.notes = "Synthetic note";
            seat.dead = seat.ghost = true;
            seat.rotation = 90;
            seat.x = .4f;
            seat.y = .7f;
            d.players.add(seat);
            d.players.add(new GrimoireData.Player("North", "imp", "imp", true));
            d.tokenSize = 120;
            assertTrue(d.save());
            Files.writeString(fixture, prefs.getString("state",""));
            return;
        }
        String state = Files.readString(fixture);
        assertTrue(prefs.edit().putString("state",state).commit());
        var d = new GrimoireData(c);
        verify(d);
        assertTrue(d.save());
        verify(new GrimoireData(c));
        d.resetGame();
        d.restoreBackup(new JSONObject(state));
        verify(d);
    }

    private void verify(GrimoireData d) {
        assertFalse(d.recoveryBlocked());
        assertEquals(120,d.tokenSize);
        assertEquals(2,d.players.size());
        var seat = d.players.get(0);
        assertEquals("drunk",seat.roleId);
        assertEquals("chef",seat.perceived);
        assertEquals("Synthetic note",seat.notes);
        assertTrue(seat.dead && seat.ghost);
        assertEquals(90,seat.rotation);
        assertEquals(.4f,seat.x,.001f);
        assertEquals(.7f,seat.y,.001f);
        assertEquals("evil",d.players.get(1).alignment);
    }
}
