package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.widget.LinearLayout;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CharacterTypeArtwork22Spec {
    @Test public void allSevenOfflineMarksHaveRealAlphaAndCache(){
        Context c=RuntimeEnvironment.getApplication();
        for(String team:List.of("townsfolk","outsider","minion","demon","traveller","fabled","loric")){
            Bitmap b=CharacterTypeArtwork.bitmap(c,team);
            Assert.assertNotNull(team,b);Assert.assertTrue(b.hasAlpha());
            Assert.assertTrue(b.getWidth()<=144&&b.getHeight()<=144);
            Assert.assertEquals(0,b.getPixel(0,0)>>>24);
            Assert.assertSame(b,CharacterTypeArtwork.bitmap(c,team));
            BitmapDrawable art=CharacterTypeArtwork.drawable(c,team,32);
            Assert.assertNotNull(art);Assert.assertEquals(32,Math.max(art.getBounds().width(),art.getBounds().height()));
        }
        Assert.assertEquals("traveller",CharacterTypeArtwork.teamForLabel(" Travellers "));
        Assert.assertNull(CharacterTypeArtwork.teamForLabel("All teams"));
        Assert.assertNull(CharacterTypeArtwork.bitmap(c,"not_a_character_type"));
    }
    @Test public void sharedHeaderAndTileKeepTextAndChildStructure(){
        Context c=RuntimeEnvironment.getApplication();
        c.getSharedPreferences("pg_native_v2",0).edit().clear().commit();
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        ScriptTools.SectionHeading heading=ScriptTools.sectionHeading(a,"Travellers","users","2",MainActivity.GOLD);
        Assert.assertEquals("Travellers",heading.label.getText().toString());
        Assert.assertTrue(heading.label.getCompoundDrawables()[0] instanceof BitmapDrawable);
        heading.bind("Alphabetical","users",null,MainActivity.GOLD);
        Assert.assertFalse(heading.label.getCompoundDrawables()[0] instanceof BitmapDrawable);
        CharacterViewer viewer=new CharacterViewer(a,"type-art-qa",CharacterViewer.TILES,false);
        viewer.mode(CharacterViewer.TILES);
        CharacterViewer.Card card=viewer.card(a.data.role("washerwoman"),true,()->{},null,true);
        Assert.assertTrue(card.view instanceof CharacterTypeTile);
        Assert.assertEquals(2,card.view.getChildCount()); // artwork and copy stay intact; no watermark child
        Assert.assertEquals("Washerwoman",card.name.getText().toString());
        viewer.rebindBare(card,a.data.role("imp"),()->{},null,true,"Imp",true,"Imp");
        Assert.assertEquals("Imp",card.name.getText().toString());
        Assert.assertTrue(card.view.isSelected());
        Assert.assertEquals(2,card.view.getChildCount());
        a.finish();
    }
}
