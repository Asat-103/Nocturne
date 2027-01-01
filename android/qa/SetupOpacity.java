package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;
import java.util.Arrays;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SetupOpacity {
    private void idle(int ms) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); }
    private MainActivity launch(String theme, int scale) {
        for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
            RuntimeEnvironment.getApplication().getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(RuntimeEnvironment.getApplication());
        RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit()
            .putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.theme=theme;a.data.uiScale=scale;a.data.reduceMotion=true;a.applyTheme();a.showHome();idle(300);
        layout(a,null);return a;
    }
    private View layout(MainActivity a,Dialog d) {
        View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(d!=null){WindowManager.LayoutParams z=d.getWindow().getAttributes();if(z.width>0)w=z.width;if(z.height>0)h=z.height;}
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);idle(35);return v;
    }
    private View setup(MainActivity a) { return layout(a,a.sheet!=null&&a.sheet.isShowing()?a.sheet:null); }
    private View byText(View v,String s) {
        if(v instanceof TextView t&&s.equals(t.getText().toString().replaceFirst("^[\\uFFFC\\s\\u2009]+","")))return t;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View out=byText(g.getChildAt(i),s);if(out!=null)return out;}
        return null;
    }
    private View byDesc(View v,String s) {
        if(v.getContentDescription()!=null&&s.contentEquals(v.getContentDescription()))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View out=byDesc(g.getChildAt(i),s);if(out!=null)return out;}
        return null;
    }
    private View plate(MainActivity a) {
        View v=setup(a).findViewWithTag("setup-public-actions");Assert.assertNotNull("Setup action card",v);
        Assert.assertTrue(v.isShown());Assert.assertEquals(1f,v.getAlpha(),.001f);
        ViewGroup p=(ViewGroup)v.getParent();Assert.assertEquals(0,p.indexOfChild(v));Assert.assertTrue(p.getChildCount()>=2);
        Assert.assertTrue(v.getBottom()<p.getChildAt(1).getTop());
        for(String key:Arrays.asList("qr","sheet","share")){
            View b=v.findViewWithTag("setup-public-"+key);Assert.assertNotNull(b);Assert.assertTrue(b.isShown());
            Assert.assertTrue("48dp target "+key,b.getWidth()>=a.touchSize()&&b.getHeight()>=a.touchSize());
            Rect rect=new Rect();Assert.assertTrue("Visible "+key,b.getGlobalVisibleRect(rect));Assert.assertEquals(b.getHeight(),rect.height());
            Assert.assertEquals(1f,b.getAlpha(),.001f);
        }
        return v;
    }
    private void snap(MainActivity a,String name) throws Exception {
        View v=setup(a);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        File out=new File(System.getProperty("probe.output","out/ui-shots"));out.mkdirs();
        try(FileOutputStream file=new FileOutputStream(new File(out,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,file);}b.recycle();
    }
    private void flow(String theme,int scale,String name) throws Exception {
        MainActivity a=launch(theme,scale);a.data.resetGame();a.showBoard();layout(a,null);
        View start=a.emptyBoardAction;Assert.assertNotNull("Actual Setup game control",start);start.performClick();View tray=plate(a);if("tablet".equals(name))Assert.assertNotNull("Portrait tablet setup stays in the active inspector",a.dockSurface);snap(a,name+"-editions");
        View next=byText(setup(a),"Select Characters");Assert.assertNotNull(next);next.performClick();idle(350);
        Assert.assertEquals(1,a.setupStep);Assert.assertSame(tray,plate(a));View random=setup(a).findViewWithTag("setup-randomize"),bag=setup(a).findViewWithTag("setup-bag");Assert.assertNotNull(random);Assert.assertNotNull(bag);Assert.assertTrue("Equal Randomize/Bag width",Math.abs(random.getWidth()-bag.getWidth())<=1);Assert.assertTrue("Randomize/Bag touch width "+random.getWidth()+"/"+bag.getWidth(),random.getWidth()>=a.touchSize()&&bag.getWidth()>=a.touchSize());snap(a,name+"-characters");
        View chef=a.roleTiles.get("chef");if(chef!=null)chef.performClick();int selected=a.data.bag.size();
        tray.findViewWithTag("setup-public-qr").performClick();idle(250);Assert.assertNotNull(a.privateOverlayView);
        View done=byText(a.privateOverlayView,"Done");Assert.assertNotNull(done);done.performClick();idle(250);Assert.assertNull(a.privateOverlayView);Assert.assertSame(tray,plate(a));Assert.assertEquals(selected,a.data.bag.size());
        tray.findViewWithTag("setup-public-sheet").performClick();idle(250);Dialog preview=ShadowDialog.getLatestDialog();Assert.assertNotNull(preview);Assert.assertTrue(preview.isShowing());Assert.assertNotSame(a.sheet,preview);
        View pv=layout(a,preview);Assert.assertNotNull(byText(pv,"Script sheet"));preview.dismiss();idle(200);Assert.assertSame(tray,plate(a));
        tray.findViewWithTag("setup-public-share").performClick();idle(250);Assert.assertNotNull(byDesc(setup(a),"Share PDF"));a.dismissUserSheet();idle(350);Assert.assertSame(tray,plate(a));Assert.assertEquals(selected,a.data.bag.size());
        a.data.reduceMotion=false;a.showSetup(0);idle(60);assertAdjacent(a);a.showSetup(1);idle(50);assertAdjacent(a);a.showSetup(0);idle(50);assertAdjacent(a);a.showSetup(1);idle(500);
        Assert.assertEquals(1,a.setupStep);Assert.assertSame(tray,plate(a));Assert.assertEquals(selected,a.data.bag.size());snap(a,name+"-rapid");
        System.out.println("Setup flow "+name+" passed on "+a.getResources().getConfiguration().screenWidthDp+"x"+a.getResources().getConfiguration().screenHeightDp);
        a.closeSheet();a.finish();
    }
    private void assertAdjacent(MainActivity a){
        ViewGroup pages=(ViewGroup)setup(a).findViewWithTag("setup-pages");Assert.assertNotNull(pages);
        View first=null,second=null;for(int i=0;i<pages.getChildCount();i++){View p=pages.getChildAt(i);if(p.getVisibility()==View.VISIBLE){Assert.assertEquals(1f,p.getAlpha(),.001f);if(first==null)first=p;else second=p;}}
        if(second!=null){float lower=Math.max(first.getY(),second.getY()),upper=Math.min(first.getY(),second.getY());Assert.assertEquals("Slides share one viewport edge",pages.getHeight(),lower-upper,1.5f);}
    }
    @Test public void phoneDark()throws Exception{flow("dark",100,"phone-dark");}
    @Test @Config(sdk=34,qualifiers="w320dp-h640dp-mdpi") public void smallLight()throws Exception{flow("light",125,"small-light");}
    @Test @Config(sdk=34,qualifiers="w640dp-h360dp-land-mdpi") public void landscape()throws Exception{flow("dark",140,"landscape");}
    @Test @Config(sdk=34,qualifiers="w800dp-h1200dp-mdpi") public void tablet()throws Exception{flow("midnight",100,"tablet");}
    @Test @Config(sdk=34,qualifiers="w1280dp-h900dp-land-mdpi") public void roomyLandscapeKeepsInspector() throws Exception{
        MainActivity a=launch("dark",100);a.data.resetGame();a.showBoard();layout(a,null);Assert.assertNotNull(a.emptyBoardAction);
        a.emptyBoardAction.performClick();View card=plate(a);Assert.assertNull("Roomy landscape stays docked",a.sheet);
        snap(a,"roomy-landscape-inspector");a.closeSheet();a.finish();
    }
    private int centerAlpha(Drawable d){Bitmap b=Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888);d.setBounds(0,0,40,40);d.draw(new Canvas(b));int alpha=Color.alpha(b.getPixel(20,20));b.recycle();return alpha;}
    @Test public void openedPullPanelsAreOpaqueOnEveryEdge(){
        MainActivity a=launch("dark",100);a.data.surfaceTexture="velvet";a.data.textureIntensity=100;
        a.showBoard();layout(a,null);
        for(int edge=0;edge<4;edge++){
            a.edgeSlots.put("Night",new FourEdgePacking.Slot(edge,80,80,56,FourEdgePacking.pack(edge,500)));
            Drawable handle=a.folderTabSurface("Night",false);
            int alpha=centerAlpha(handle);Assert.assertTrue("closed handle remains translucent: "+alpha,alpha>0&&alpha<255);
            Drawable panel=a.joinedFolderSurface("Night",40);
            Bitmap b=Bitmap.createBitmap(300,340,Bitmap.Config.ARGB_8888);panel.setBounds(0,0,300,340);panel.draw(new Canvas(b));
            for(int x=95;x<=205;x+=22)for(int y=100;y<=240;y+=28)
                Assert.assertEquals("opaque panel "+edge+" "+x+","+y,255,Color.alpha(b.getPixel(x,y)));
            b.recycle();
        }
        a.finish();
    }
    @Test public void layeredSurfacesAlwaysOpaque(){
        MainActivity a=launch("dark",100);a.data.reduceMotion=false;a.data.surfaceTexture="velvet";a.data.textureIntensity=100;
        View v=new View(a);v.setBackground(a.bg(MainActivity.RAISED,0,4));a.root.addView(v,new FrameLayout.LayoutParams(60,60));layout(a,null);
        a.transitionSurface(v,a.bg(MainActivity.SURFACE,0,4));Assert.assertEquals(255,centerAlpha(v.getBackground()));
        for(int i=0;i<5;i++){idle(25);Assert.assertEquals(255,centerAlpha(v.getBackground()));}
        a.transitionSurface(v,a.bg(MainActivity.PANEL,0,4));idle(35);Assert.assertEquals(255,centerAlpha(v.getBackground()));
        a.transitionSurface(v,a.bg(MainActivity.RAISED,0,4));idle(200);Assert.assertEquals(255,centerAlpha(v.getBackground()));
        Drawable texture=a.bg(MainActivity.PANEL,0,8);texture.setAlpha(0);Assert.assertEquals("Texture must respect transition alpha",0,centerAlpha(texture));
        a.finish();
    }
}
