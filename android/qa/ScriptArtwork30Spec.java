package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.io.*;
import java.net.URI;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ScriptArtwork30Spec {
    private static byte[] png(int color,int size){
        Bitmap b=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);b.eraseColor(color);
        ByteArrayOutputStream out=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.PNG,100,out);b.recycle();
        return out.toByteArray();
    }
    private static boolean ready(ImageView v){return v.getDrawable() instanceof BitmapDrawable d && d.getBitmap()!=null;}
    private static int center(BitmapDrawable drawable){Bitmap b=drawable.getBitmap();Assert.assertNotNull("Actual artwork bitmap",b);return b.getPixel(b.getWidth()/2,b.getHeight()/2);}
    @Test public void thumbnailSpeedAndExactRetentionAreIndependent()throws Exception{
        Context context=RuntimeEnvironment.getApplication();
        String filename="qa_thumb_"+System.nanoTime()+".png";
        String full=HomebrewIndex.ORIGIN+"/assets/art/"+filename;
        String bare=full.replace("://www.","://");
        String thumb=HomebrewIndex.ORIGIN+"/assets/thumb/"+filename+".webp";
        List<String> calls=new CopyOnWriteArrayList<>();
        HomebrewArtCache cache=new HomebrewArtCache(new File(context.getCacheDir(),filename),u->{
            calls.add(u);return png(u.endsWith("?v=2")?Color.GREEN:u.equals(full)?Color.RED:Color.BLUE,64);
        });
        Assert.assertEquals(thumb,HomebrewArtCache.thumbnail(URI.create(bare)));
        Assert.assertEquals(full,HomebrewArtCache.canonicalOriginal(bare));
        Assert.assertEquals(full,HomebrewArtCache.canonicalOriginal(thumb.replace("://www.","://")+"?v=1"));
        Bitmap preview=cache.loadRolePreview(URI.create(bare));
        Assert.assertEquals(Color.BLUE,preview.getPixel(4,4));
        Assert.assertSame(preview,cache.hit(full));Assert.assertEquals(List.of(thumb),calls);
        Assert.assertNull("Thumbnail must never satisfy durable exact-original retention",cache.rawExact(full));
        Assert.assertNull(cache.rawExact(bare));
        cache.clearMemory();
        Assert.assertEquals(Color.BLUE,cache.loadRolePreview(URI.create(full)).getPixel(4,4));
        Assert.assertEquals("Warm disk path must not re-fetch",List.of(thumb),calls);
        Assert.assertEquals(Color.BLUE,cache.load(thumb+"?v=1",true).getPixel(4,4));
        Assert.assertEquals(Color.GREEN,cache.load(thumb+"?v=2",true).getPixel(4,4));
        Assert.assertEquals(Color.GREEN,cache.hit(bare).getPixel(4,4));
        Assert.assertNull(cache.rawExact(full));
        Assert.assertEquals("A versioned directory thumbnail must not reuse stale art",List.of(thumb,thumb+"?v=1",thumb+"?v=2"),calls);
        // If an exact full transfer separately occurs, its bytes remain exact.
        cache.clearMemory();
        Assert.assertEquals(Color.RED,cache.load(full,true).getPixel(4,4));
        Assert.assertArrayEquals(png(Color.RED,64),cache.rawExact(full));
    }
    @Test public void scriptRowsPopulateWithoutGlossarySaveAndAliasExports()throws Exception{
        Context c=RuntimeEnvironment.getApplication();
        c.getSharedPreferences("pg_native_v2",0).edit().clear().commit();
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("known_install",true).putBoolean("context_hints_enabled",false).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        java.lang.reflect.Field shared=HomebrewArtCache.class.getDeclaredField("shared");shared.setAccessible(true);
        Object old=shared.get(null);List<String> calls=new CopyOnWriteArrayList<>();
        String filename="qa_script_"+System.nanoTime()+".png";
        String full=HomebrewIndex.ORIGIN+"/assets/art/"+filename;
        String bare=full.replace("://www.","://");
        String thumb=HomebrewIndex.ORIGIN+"/assets/thumb/"+filename+".webp";
        HomebrewArtCache fake=new HomebrewArtCache(new File(a.getCacheDir(),"homebrew-art-v1"),u->{calls.add(u);return png(Color.MAGENTA,96);});
        shared.set(null,fake);
        try {
            JSONObject raw1=new JSONObject().put("id","qa-script-art1").put("name","Fixture One").put("team","townsfolk").put("ability","Learn a test value.").put("art",bare);
            JSONObject raw2=new JSONObject().put("id","qa-script-art2").put("name","Fixture Two").put("team","outsider").put("ability","Learn a test value.").put("image",new JSONArray().put(full));
            JSONArray script=a.data.normalizePublic(new JSONArray().put(new JSONObject().put("id","_meta").put("name","Unsaved art")).put(raw1).put(raw2));
            Assert.assertEquals(bare,ScriptExportCodec.publicOnly(script).getJSONObject(1).getString("image"));
            List<ScriptTools.RoleLine> roles=ScriptTools.roleLines(a.data,script);
            LinearLayout row1=(LinearLayout)ScriptTools.overviewRole(a,roles.get(0),true);
            LinearLayout row2=(LinearLayout)ScriptTools.overviewRole(a,roles.get(1),true);
            ImageView img1=(ImageView)row1.getChildAt(0),img2=(ImageView)row2.getChildAt(0);
            for(int i=0;i<160&&(!ready(img1)||!ready(img2));i++){
                Thread.sleep(15);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(30));
            }
            Assert.assertTrue("First script row loaded an actual raster",ready(img1));
            Assert.assertTrue("Second script row loaded an actual raster",ready(img2));
            Assert.assertEquals(Color.MAGENTA,center((BitmapDrawable)img1.getDrawable()));
            Assert.assertEquals(Color.MAGENTA,center((BitmapDrawable)img2.getDrawable()));
            Assert.assertEquals("Both script rows share one public preview transfer",List.of(thumb),calls);
            Assert.assertNull(new HomebrewCatalog(a.data).byId("qa-script-art1"));
            // The same image is immediately available from the character panel,
            // independent of saving a copy of the role to the Glossary.
            ImageView panelArt=new ImageView(a);
            CharacterPanel.bindArt(a,ScriptTools.publicRole(a.data,roles.get(0)),panelArt,a.dp(80));
            Assert.assertTrue(panelArt.getDrawable() instanceof BitmapDrawable);
            Assert.assertEquals(Color.MAGENTA,center((BitmapDrawable)panelArt.getDrawable()));
        } finally {shared.set(null,old);a.finish();}
    }
}
