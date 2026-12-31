package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;
import java.util.Arrays;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class GrimCoverSpec {
    static final String[] LOOKS={"kintsugi","gothic","smoke","ritual"};
    private void idle(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    private MainActivity app(String theme,String accent){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.theme=theme;a.data.accent=accent;a.data.reduceMotion=true;a.applyTheme();a.showHome();
        return a;
    }
    private View root(MainActivity a){
        View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);idle(140);v.getViewTreeObserver().dispatchOnPreDraw();return v;
    }
    private View desc(View v,String s){
        if(v.getContentDescription()!=null&&s.contentEquals(v.getContentDescription()))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View child=desc(g.getChildAt(i),s);if(child!=null)return child;}
        return null;
    }
    private void snap(View v,String name)throws Exception{
        Bitmap bm=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(bm));capture(bm,name);bm.recycle();
    }
    private void capture(Bitmap bm,String name)throws Exception{
        File out=new File(System.getProperty("probe.output","out/cover-shots"));out.mkdirs();
        try(FileOutputStream f=new FileOutputStream(new File(out,name+".png"))){bm.compress(Bitmap.CompressFormat.PNG,100,f);}
    }
    private Bitmap render(GrimCoverArtwork.Renderer render,String look,float phase){
        Bitmap b=Bitmap.createBitmap(370,620,Bitmap.Config.ARGB_8888); b.eraseColor(MainActivity.PANEL|0xff000000);
        render.draw(new Canvas(b),370,620,185,310,look,phase);return b;
    }
    private void verifyCoverage(MainActivity a,String theme,boolean tablet)throws Exception{
        a.data.players.add(new GrimoireData.Player("Private Seat","chef","chef",false));
        for(String look:LOOKS){
            a.data.coverLook=look;a.showBoard();root(a);a.showCoverDrawer(false);View v=root(a);
            Assert.assertTrue(a.data.covered);Assert.assertNotNull(a.coverDrawer);
            Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());
            Assert.assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,a.board.getImportantForAccessibility());
            Assert.assertNull("Private player label invisible",desc(v,"Private Seat")!=null&&desc(v,"Private Seat").isShown()?"leaking":null);
            if(tablet){Assert.assertNotNull(v.findViewWithTag("grim-tablet-cover-wordmark"));View layer=v.findViewWithTag("grim-cover-art");Assert.assertNotNull(layer);Assert.assertTrue(layer.isShown());}
            else {View mark=a.coverDrawer.findViewWithTag("cover-wordmark");Assert.assertNotNull(mark);Assert.assertTrue(mark.isShown());}
            snap(v,theme+"-"+look+(tablet?"-tablet":"-phone"));
            a.toggleCoverDrawer(false);root(a);Assert.assertFalse(a.data.covered);Assert.assertEquals(View.VISIBLE,a.board.getVisibility());
        }
        a.finish();
    }
    @Test public void allPhoneLooksAndAnimations()throws Exception{
        for(String theme:new String[]{"dark","light","midnight"}){
            MainActivity a=app(theme,"gold");
            GrimCoverArtwork.Renderer ink=new GrimCoverArtwork.Renderer(a);
            for(String look:LOOKS){
                Bitmap a1=render(ink,look,0f),a2=render(ink,look,.37f),same=render(ink,look,0f);
                int[] one=new int[370*620],two=new int[one.length],again=new int[one.length];
                a1.getPixels(one,0,370,0,0,370,620);a2.getPixels(two,0,370,0,0,370,620);same.getPixels(again,0,370,0,0,370,620);
                int changed=0,inked=0;for(int i=0;i<one.length;i++){Assert.assertEquals(one[i],again[i]);Assert.assertEquals(255,Color.alpha(one[i]));if(one[i]!=two[i])changed++;if(one[i]!=(MainActivity.PANEL|0xff000000))inked++;}
                Assert.assertTrue("Animated "+theme+" "+look+" changed pixels "+changed,changed>20);Assert.assertTrue("Visible artwork "+inked,inked>150);
                System.out.println("Cover "+theme+" "+look+" changing pixels="+changed+" visible pixels="+inked);
                if(look.equals("smoke")){capture(a1,theme+"-smoke-phase00");capture(a2,theme+"-smoke-phase37");}
                a1.recycle();a2.recycle();same.recycle();
            }
            verifyCoverage(a,theme,false);
        }
    }
    @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void tabletPrivacy()throws Exception{
        verifyCoverage(app("midnight","teal"),"midnight-teal",true);
    }
    @Test public void actualPickerAndBackupMigration()throws Exception{
        MainActivity a=app("dark","violet");a.currentHomeTab=4;a.showHome();root(a);a.settingsHub.gotoPage("grimoire",1);
        View v=root(a);
        for(String name:new String[]{"Kintsugi","Smoke","Ritual","Gothic"}){
            View tile=desc(v,name+" cover");if(tile==null)tile=desc(v,name+" cover, selected");Assert.assertNotNull(tile);tile.performClick();
            Assert.assertEquals(name.equals("Kintsugi")?"kintsugi":name.toLowerCase(),a.data.coverLook);
            Assert.assertEquals(a.data.coverLook,new GrimoireData(a).coverLook);
        }
        snap(v,"cover-settings");
        a.data.coverLook="ritual";String encoded=AppearanceBackup.encode(a.data,a.uiPersonalization);AppearanceBackup.Decoded decoded=AppearanceBackup.decode(encoded);
        a.data.coverLook="smoke";AppearanceBackup.apply(a,decoded);Assert.assertEquals("ritual",a.data.coverLook);
        JSONObject older=new JSONObject(encoded);older.getJSONObject("appearance").remove("coverLook");
        AppearanceBackup.apply(a,AppearanceBackup.decode(older.toString()));Assert.assertEquals(GrimCoverArtwork.DEFAULT,a.data.coverLook);
        a.finish();
    }
}
