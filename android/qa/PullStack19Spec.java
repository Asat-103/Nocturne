package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.os.Looper;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.*;
import android.widget.EditText;
import android.widget.TextView;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class PullStack19Spec {
    MainActivity app(){
        Context c=RuntimeEnvironment.getApplication();
        for(String key:List.of("pg_native_v2","nocturne_ui_personalization","nocturne_first_game_help"))
            c.getSharedPreferences(key,0).edit().clear().commit();
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.reduceMotion=true;a.data.resetGame();
        for(String role:List.of("chef","imp","empath","washerwoman","monk","spy","mayor"))
            a.data.players.add(new GrimoireData.Player(role,role,role,a.data.role(role).evil()));
        List<String> ids=List.of("Cover","Night","Notes","Script","Show");
        Map<String,Integer> positions=new LinkedHashMap<>();
        int i=0;for(String role:ids)positions.put(role,FourEdgePacking.pack(i++%4,250+i*90));
        a.uiPersonalization.applyPullLayout(ids,positions,true);a.data.save();a.showBoard();layout(a);return a;
    }
    void layout(MainActivity a){
        View v=a.getWindow().getDecorView();
        for(int i=0;i<3;i++){
            int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
            v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            v.layout(0,0,w,h);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(160));v.getViewTreeObserver().dispatchOnPreDraw();
        }
        a.refreshFolders();
    }
    void verifyStack(MainActivity a){
        a.showCoverDrawer(false);layout(a);
        Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());
        Assert.assertTrue(a.tabFor("Notes").isShown());
        a.launchPullFolder("Notes");layout(a);View notes=a.notesDrawer;Assert.assertNotNull(notes);
        a.launchPullFolder("Night");layout(a);View night=a.nightDrawer;Assert.assertNotNull(night);
        Assert.assertSame(notes,a.notesDrawer);
        Assert.assertTrue(night.getElevation()>notes.getElevation());
        Assert.assertTrue(a.closeFor("Notes").isShown());Assert.assertTrue(a.closeFor("Night").isShown());
        TextView close=a.closeFor("Night");
        Assert.assertEquals(a.tabFor("Night").getWidth(),close.getWidth());
        Assert.assertTrue(close.getText() instanceof Spanned);
        Assert.assertTrue(((Spanned)close.getText()).getSpans(0,close.length(),ImageSpan.class).length>0);
        // Closing the lower surface must not affect the upper one or uncover private tokens.
        a.closeFor("Notes").performClick();layout(a);
        Assert.assertNull(a.notesDrawer);Assert.assertSame(night,a.nightDrawer);
        Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());
        a.closeFor("Night").performClick();layout(a);Assert.assertNull(a.nightDrawer);
        Assert.assertNotNull(a.coverDrawer);Assert.assertTrue(a.tabFor("Script").isShown());
        a.launchPullFolder("Script");layout(a);Assert.assertEquals("Script",a.activePage.edgePullKey);
        View script=a.dockSurface;
        a.launchPullFolder("Show");layout(a);Assert.assertEquals("Show",a.activePage.edgePullKey);
        Assert.assertTrue(a.sheetHistory.stream().anyMatch(p->p.retainedSurface==script));
        Assert.assertTrue(a.closeFor("Script").isShown());
        a.closeFor("Script").performClick();layout(a);
        Assert.assertEquals("Show",a.activePage.edgePullKey);
        Assert.assertTrue(a.sheetHistory.stream().noneMatch(p->p.retainedSurface==script));
        a.closeFor("Show").performClick();layout(a);
        Assert.assertNull(a.activePage);Assert.assertTrue(a.data.covered);
        a.toggleCoverDrawer(false);layout(a);Assert.assertEquals(View.VISIBLE,a.board.getVisibility());
        a.finish();
    }
    @Test public void phonePullsStackOverCover(){verifyStack(app());}
    @Test @Config(qualifiers="w960dp-h600dp-land-mdpi") public void tabletPullsStackOverCover(){verifyStack(app());}
    @Test public void tabBarSheetsAbovePullRailAndCover(){
        MainActivity a=app();a.showCoverDrawer(false);layout(a);
        a.launchPullFolder("Night");layout(a);
        Assert.assertTrue(a.folderRail.getElevation()>a.nightDrawer.getElevation());
        a.launchGrimoireTool("More");layout(a);
        Assert.assertNotNull(a.dockSurface);
        Assert.assertTrue(a.dockSurface.getElevation()>a.folderRail.getElevation());
        Assert.assertTrue(a.dockTabs.getElevation()>a.dockSurface.getElevation());
        Assert.assertTrue(a.nightDrawer.getElevation()>a.coverDrawer.getElevation());
        a.finish();
    }
    @Test public void dockNightAndNotesSitAboveCoveredBoardClose(){
        MainActivity a=app();
        a.uiPersonalization.applyPullLayout(List.of("Cover","Script","Show"),Map.of("Cover",FourEdgePacking.pack(FourEdgePacking.RIGHT,500)),true);
        a.showBoard();layout(a);a.showCoverDrawer(false);layout(a);
        Assert.assertNotNull(a.coverDrawer);Assert.assertNotNull(a.closeFor("Cover"));
        a.launchGrimoireTool("Night");layout(a);Assert.assertNotNull(a.nightDrawer);
        Assert.assertTrue("Night tab panel overlays cover close rail",a.nightDrawer.getElevation()>a.folderRail.getElevation());
        a.launchGrimoireTool("Notes");layout(a);Assert.assertNotNull(a.notesDrawer);
        Assert.assertTrue("Notes tab panel overlays cover close rail",a.notesDrawer.getElevation()>a.folderRail.getElevation());
        Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());a.finish();
    }
    @Test public void notesCancelAndDoneDoNotRelayoutText(){
        MainActivity a=app();a.data.notes="original";a.openNotes();layout(a);
        EditText field=a.notesDrawer.findViewWithTag("storyteller-note-editor");
        View tick=a.notesDrawer.findViewWithTag("keyboard-done-tick");
        View cancel=a.notesDrawer.findViewWithTag("keyboard-cancel-tick");
        int start=field.getPaddingStart(),end=field.getPaddingEnd(),width=field.getWidth();
        field.requestFocus();layout(a);
        Assert.assertEquals(start,field.getPaddingStart());Assert.assertEquals(end,field.getPaddingEnd());Assert.assertEquals(width,field.getWidth());
        int[] fieldPos=new int[2],tickPos=new int[2];field.getLocationOnScreen(fieldPos);tick.getLocationOnScreen(tickPos);
        Assert.assertTrue(tickPos[1]+tick.getHeight()<=fieldPos[1]);
        field.setText("discard");cancel.performClick();layout(a);Assert.assertEquals("original",a.data.notes);
        field.requestFocus();field.setText("saved");tick.performClick();layout(a);Assert.assertEquals("saved",a.data.notes);
        a.finish();
    }
}
