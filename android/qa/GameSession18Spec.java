package com.pocketgrimoire.v2.nativeapp;

import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.Duration;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class GameSession18Spec {
    MainActivity a;
    @Before public void begin() {
        var c=RuntimeEnvironment.getApplication();
        for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
            c.getSharedPreferences(key,0).edit().clear().commit();
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.reduceMotion=true;a.data.resetGame();
        a.data.players.add(new GrimoireData.Player("Archive fixture","chef","chef",false));
        a.data.notes="Private fixture notes";a.data.save();a.showBoard();idle();
    }
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));}
    View text(View v,String label){
        if(v instanceof TextView t && t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim().equals(label)) return v;
        if(v instanceof ViewGroup g) for(int i=0;i<g.getChildCount();i++){View q=text(g.getChildAt(i),label);if(q!=null)return q;}
        return null;
    }
    @Test public void saveAndRestoreThroughSameSessionUi(){
        a.finishEndGame(true);idle();
        Assert.assertFalse(a.data.hasActiveSession());Assert.assertEquals(1,a.data.archives.length());
        LinearLayout saved=a.vertical();a.renderGames(saved);
        View restore=text(saved,"Restore");Assert.assertNotNull(restore);restore.performClick();idle();
        Assert.assertNotNull(a.sheetBody);
        View proceed=text(a.sheetBody,"Continue");Assert.assertNotNull(proceed);proceed.performClick();idle();
        Assert.assertEquals("board",a.screen);Assert.assertEquals("Archive fixture",a.data.players.get(0).name);Assert.assertEquals("Private fixture notes",a.data.notes);
        Assert.assertFalse(a.isFinishing());Assert.assertEquals(1,a.data.archives.length());
    }
    @Test public void endingWithoutSavingKeepsExistingArchive(){
        Assert.assertTrue(a.tryArchiveCurrent());Assert.assertEquals(1,a.data.archives.length());
        a.finishEndGame(false);idle();
        Assert.assertFalse(a.data.hasActiveSession());Assert.assertEquals(1,a.data.archives.length());
        Assert.assertEquals("home",a.screen);Assert.assertFalse(a.isFinishing());
    }
    @After public void finish(){a.finish();}
}
