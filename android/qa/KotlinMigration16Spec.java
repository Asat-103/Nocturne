package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import org.json.JSONArray;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import java.util.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class KotlinMigration16Spec {
    final Context context = RuntimeEnvironment.getApplication();

    @Before public void reset() {
        for (String name : List.of("nocturne_character_favorites", "nocturne_script_builder",
                "pg_native_v2", "nocturne_homebrew_catalog"))
            context.getSharedPreferences(name, 0).edit().clear().commit();
    }

    @Test public void favoritesAreExactAndPersist() {
        Assert.assertFalse(FavoriteRoles.valid(null));
        Assert.assertFalse(FavoriteRoles.valid("_meta"));
        Assert.assertFalse(FavoriteRoles.valid("bad id"));
        Assert.assertFalse(FavoriteRoles.set(context, "_meta", true));
        Assert.assertTrue(FavoriteRoles.set(context, "chef", true));
        Assert.assertTrue(FavoriteRoles.set(context, "hb:fixture", true));
        Assert.assertTrue(FavoriteRoles.contains(context, "chef"));
        Assert.assertEquals(Set.of("chef", "hb:fixture"), FavoriteRoles.ids(context));
        Assert.assertFalse(FavoriteRoles.contains(context, "CHEF"));
        Assert.assertTrue(FavoriteRoles.set(context, "chef", false));
        Assert.assertEquals(Set.of("hb:fixture"), FavoriteRoles.ids(context));
    }

    @Test public void draftRoundTripAndDuplicateSaveDoNotAlterGame() throws Exception {
        GrimoireData data = new GrimoireData(context);
        data.players.add(new GrimoireData.Player("private player","imp","imp",true));
        data.players.get(0).notes="never export these private notes";
        ScriptBuilderModel draft = new ScriptBuilderModel(data);
        Assert.assertFalse(draft.canExport());
        Assert.assertFalse(draft.add("absent"));
        Assert.assertTrue(draft.add("chef"));
        Assert.assertTrue(draft.add("baron"));
        Assert.assertTrue(draft.add("imp"));
        Assert.assertFalse(draft.add("chef"));
        Assert.assertTrue(draft.move(2,0));
        draft.setTitle("Public draft");
        draft.setAuthor("Fixture storyteller");
        draft.setKind("Full");
        ScriptBuilderModel restored = new ScriptBuilderModel(data);
        Assert.assertEquals(List.of("imp","chef","baron"),restored.selected());
        Assert.assertEquals("Public draft",restored.title());
        Assert.assertEquals("Fixture storyteller",restored.author());
        Assert.assertEquals(1,restored.count("demon"));
        Assert.assertTrue(restored.warnings().stream().anyMatch(w->w.contains("Baron")));
        String json=restored.json();
        Assert.assertFalse(json.contains("private player"));
        Assert.assertFalse(json.contains("private notes"));
        Assert.assertEquals(4,new JSONArray(json).length());
        Assert.assertTrue(restored.save());
        Assert.assertFalse(restored.save());
        Assert.assertEquals("private player",data.players.get(0).name);
        Assert.assertEquals("never export these private notes",data.players.get(0).notes);
        restored.reset();
        Assert.assertTrue(new ScriptBuilderModel(data).selected().isEmpty());
    }

    @Test public void offlineHomebrewAlmanacRoundTrip() throws Exception {
        String url="https://www.botchomebrew.wiki/c/fixture/role";
        HomebrewArticle article=new HomebrewArticle(url,"Fixture","An ability.","A quote.",
            List.of(new HomebrewArticle.Section("Summary",List.of(new HomebrewArticle.Block(
                HomebrewArticle.Kind.PARAGRAPH,"Read Imp.",List.of("Read"),List.of(),
                List.of(new HomebrewArticle.Link("Imp","https://wiki.bloodontheclocktower.com/Imp")))))),
            List.of(new HomebrewArticle.Field("Creator","Fixture author",List.of())),
            List.of(new HomebrewArticle.Comment("User","Today","A public note",1)),true,false,null);
        HomebrewArticleStore store=new HomebrewArticleStore(context);
        store.remove("fixture-almanac");
        Assert.assertFalse(store.has("fixture-almanac"));
        Assert.assertTrue(store.put("fixture-almanac",article));
        Assert.assertTrue(store.has("fixture-almanac"));
        HomebrewArticle restored=new HomebrewArticleStore(context).get("fixture-almanac",url);
        Assert.assertNotNull(restored);
        Assert.assertEquals(HomebrewArticleStore.encode(article).toString(),HomebrewArticleStore.encode(restored).toString());
        Assert.assertNull(store.get("fixture-almanac","https://www.botchomebrew.wiki/c/fixture/another"));
        store.remove("fixture-almanac");
        Assert.assertNull(store.get("fixture-almanac",url));
    }
    @Test public void qrStillDecodesAcrossSizesAndPalette() throws Exception {
        String payload="https://example.invalid/town/ABCD?x=Nocturne";
        for(int color:new int[]{0xffe5c17b,0xff9c75e4,0xfffafafa,0xff102610})
            for(int size:new int[]{64,127,212,512}) {
                Bitmap bitmap=ThemedQr.render(ThemedQr.encode(payload),size,color);
                int w=bitmap.getWidth(),h=bitmap.getHeight();
                int[] pixels=new int[w*h];
                bitmap.getPixels(pixels,0,w,0,0,w,h);
                RGBLuminanceSource luminance=new RGBLuminanceSource(w,h,pixels);
                com.google.zxing.Result result;
                try{result=new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(luminance)));}
                catch(com.google.zxing.NotFoundException inverted){result=new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(luminance.invert())));}
                Assert.assertEquals(payload,result.getText());
                bitmap.recycle();
            }
    }

    @Test public void transparentArtworkRemainsUnmodified() {
        Bitmap original=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888);
        original.eraseColor(Color.TRANSPARENT);
        for(int y=20;y<100;y++) for(int x=40;x<80;x++) original.setPixel(x,y,Color.RED);
        Bitmap fit=RoleArtSampler.fit(original,48,48,true);
        Assert.assertNotNull(fit);
        Assert.assertEquals(48,fit.getWidth());
        Assert.assertEquals(48,fit.getHeight());
        Assert.assertEquals(Color.TRANSPARENT,fit.getPixel(0,0));
        Assert.assertEquals(Color.RED,fit.getPixel(24,24));
        Assert.assertFalse(original.isRecycled());
        Assert.assertEquals(128, original.getWidth());
        Assert.assertEquals(Color.RED, original.getPixel(60,60));
        fit.recycle(); original.recycle();
    }
}
