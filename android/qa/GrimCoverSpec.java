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
    static final String[] LOOKS={"original","kintsugi","gothic","ritual","smoke"};
    private void idle(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    private MainActivity app(String theme,String accent){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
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
        for(String look:new String[]{"original"}){
            a.data.coverLook=look;a.showBoard();root(a);a.showCoverDrawer(false);View v=root(a);
            Assert.assertTrue(a.data.covered);Assert.assertNotNull(a.coverDrawer);
            Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());
            Assert.assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,a.board.getImportantForAccessibility());
            Assert.assertNull("Private player label invisible",desc(v,"Private Seat")!=null&&desc(v,"Private Seat").isShown()?"leaking":null);
            // The current tablet design covers only the physical board, not the independent inspector.
            View mark=a.coverDrawer.findViewWithTag("cover-wordmark");Assert.assertNotNull(mark);Assert.assertTrue(mark.isShown());
            int[] markAt=new int[2],coverAt=new int[2];mark.getLocationOnScreen(markAt);a.coverDrawer.getLocationOnScreen(coverAt);
            View caption=((android.view.ViewGroup)mark.getParent()).getChildAt(1);int[] captionAt=new int[2];caption.getLocationOnScreen(captionAt);
            Assert.assertEquals("Wordmark and caption group centered on the actual visible cover",coverAt[1]+a.coverDrawer.getHeight()/2f,(markAt[1]+captionAt[1]+caption.getHeight())/2f,a.dp(2));

            Assert.assertSame("Cover remains inside the board",a.boardFrame,a.coverDrawer.getParent());
            if(tablet){View inspector=v.findViewWithTag("grim-inspector-body");Assert.assertNotNull(inspector);Assert.assertTrue("Independent inspector stays mounted",inspector.isShown());}
            snap(v,theme+"-"+look+(tablet?"-tablet":"-phone"));
            a.toggleCoverDrawer(false);root(a);Assert.assertFalse(a.data.covered);Assert.assertEquals(View.VISIBLE,a.board.getVisibility());
        }
        a.finish();
    }
    @Test public void allPhoneLegacyLooksUseSameOriginalPattern()throws Exception{
        for(String theme:new String[]{"dark","light","midnight"}){
            MainActivity a=app(theme,"gold");GrimCoverArtwork.Renderer ink=new GrimCoverArtwork.Renderer(a);
            Bitmap master=render(ink,"original",0f);int[] baseline=new int[370*620];master.getPixels(baseline,0,370,0,0,370,620);
            Assert.assertTrue("Leaf texture has visible tonal variation",Arrays.stream(baseline).distinct().count()>5);
            for(String look:LOOKS){Bitmap b=render(ink,look,.63f);int[] pixels=new int[baseline.length];b.getPixels(pixels,0,370,0,0,370,620);Assert.assertArrayEquals("Legacy choices all match Original",baseline,pixels);b.recycle();}
            capture(master,theme+"-leaf-direct");master.recycle();
            a.data.surfaceTexture="none";Bitmap smooth=render(ink,"original",.5f);int[] pixels=new int[baseline.length];smooth.getPixels(pixels,0,370,0,0,370,620);Assert.assertTrue("Smooth has zero leaf pixels",Arrays.stream(pixels).allMatch(i->i==(MainActivity.PANEL|0xff000000)));smooth.recycle();
            a.data.surfaceTexture="grain";a.data.textureIntensity=0;Bitmap flat=render(ink,"original",.5f);flat.getPixels(pixels,0,370,0,0,370,620);Assert.assertTrue("Zero intensity has zero leaf pixels",Arrays.stream(pixels).allMatch(i->i==(MainActivity.PANEL|0xff000000)));flat.recycle();
            a.data.textureIntensity=50;a.data.coverLook="original";verifyCoverage(a,theme,false);
        }
    }
    @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void tabletPrivacy()throws Exception{
        verifyCoverage(app("midnight","teal"),"midnight-teal",true);
    }
    private void verifyEmptyBoardCoverMotion() throws Exception {
        MainActivity a=app("dark","gold");a.data.reduceMotion=false;a.showBoard();root(a);
        View setup=a.emptyBoardAction;Assert.assertNotNull(setup);Assert.assertTrue(setup.isShown());
        Assert.assertTrue(setup.isClickable());
        a.setPanelFolderDragging(true);a.showCoverDrawer(true);root(a);
        Assert.assertSame(setup,a.emptyBoardAction);
        Assert.assertEquals("Setup button stays visible behind moving cover",View.VISIBLE,setup.getVisibility());
        Assert.assertEquals(View.VISIBLE,a.board.getVisibility());
        Assert.assertFalse("No setup activation while covering",setup.isClickable());
        Assert.assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,setup.getImportantForAccessibility());
        float travel=a.folderTravel("Cover",a.coverDrawer);
        a.setFolderMotion("Cover",travel*.65f);
        Assert.assertEquals(View.VISIBLE,setup.getVisibility());Assert.assertEquals(View.VISIBLE,a.board.getVisibility());
        snap(root(a),"empty-board-cover-travel");
        a.setPanelFolderDragging(false);a.setFolderMotion("Cover",0f);
        Assert.assertEquals(View.INVISIBLE,setup.getVisibility());Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());
        a.setPanelFolderDragging(true);a.setFolderMotion("Cover",travel*.65f);
        Assert.assertEquals("Setup button follows board on uncover drag",View.VISIBLE,setup.getVisibility());
        Assert.assertEquals(View.VISIBLE,a.board.getVisibility());Assert.assertFalse(setup.isClickable());
        a.setPanelFolderDragging(false);a.toggleCoverDrawer(false);root(a);
        Assert.assertTrue(setup.isShown());Assert.assertTrue(setup.isClickable());
        a.showCoverDrawer(false);root(a);Assert.assertEquals(View.INVISIBLE,setup.getVisibility());Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());
        a.toggleCoverDrawer(false);root(a);Assert.assertTrue(setup.isShown());a.finish();
    }
    @Test public void emptyBoardCoverMotionPhone()throws Exception{verifyEmptyBoardCoverMotion();}
    @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void emptyBoardCoverMotionTablet()throws Exception{verifyEmptyBoardCoverMotion();}
    @Test public void boardAndCoverUseSharedCornerStyle()throws Exception{
        MainActivity a=app("dark","gold");for(String style:CornerStyles.KEYS){
            a.data.cornerStyle=style;a.showBoard();root(a);
            float density=a.getResources().getDisplayMetrics().density;
            float expected=Math.round(CornerStyles.cardRadius(style,12f*density));
            Assert.assertEquals(style,expected,GrimoireBoard.outlineRadius(a.data,density),.001f);
            float inset=a.canvasStrokeInset()-GrimoireBoard.outlineInset(density);
            Assert.assertEquals(style,Math.max(0,expected-inset),a.canvasCorner(),.001f);
            a.showCoverDrawer(false);root(a);snap(a.root,"cover-corners-"+style);
            a.toggleCoverDrawer(false);
        }a.finish();
    }
    @Test public void settingsRemovePickerAndMigrateAllLegacyChoices()throws Exception{
        MainActivity a=app("dark","violet");Assert.assertEquals("original",a.data.coverLook);a.currentHomeTab=4;a.showHome();root(a);a.settingsHub.gotoPage("grimoire",1);
        View v=root(a);for(String name:new String[]{"Original","Kintsugi","Ritual","Gothic","Smoke"}){Assert.assertNull(desc(v,name+" cover"));Assert.assertNull(desc(v,name+" cover, selected"));}
        String encoded=AppearanceBackup.encode(a.data,a.uiPersonalization);JSONObject game=a.data.fullJson();
        for(String legacy:LOOKS){
            JSONObject appearance=new JSONObject(encoded);appearance.getJSONObject("appearance").put("coverLook",legacy);AppearanceBackup.apply(a,AppearanceBackup.decode(appearance.toString()));Assert.assertEquals("original",a.data.coverLook);
            game.put("coverLook",legacy);GameBackupValidator.validateBackup(a.data,game);a.data.load(game);Assert.assertEquals("original",a.data.coverLook);
        }
        game.remove("coverLook");a.data.load(game);Assert.assertEquals("original",a.data.coverLook);
        JSONObject older=new JSONObject(encoded);older.getJSONObject("appearance").remove("coverLook");AppearanceBackup.apply(a,AppearanceBackup.decode(older.toString()));Assert.assertEquals("original",a.data.coverLook);
        a.finish();
    }
}
