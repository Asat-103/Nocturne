package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Native tutorial flow and retained step across window reflow. No player data required. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class AppTour19Spec {
    MainActivity a;
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));}
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
            c.getSharedPreferences(key,0).edit().clear().commit();
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("known_install",true).putBoolean("intro_seen",true).commit();
        new GrimoireData(c);
        a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.reduceMotion=true;a.currentHomeTab=0;a.showHome();layout(a.getWindow().getDecorView());return a;
    }
    View layout(View v){
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(a.sheet!=null&&v==a.sheet.getWindow().getDecorView()){
            WindowManager.LayoutParams p=a.sheet.getWindow().getAttributes();
            if(p.width>0)w=p.width;if(p.height>0)h=p.height;
        }
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();idle();return v;
    }
    View sheet(){Assert.assertNotNull(a.sheet);return layout(a.sheet.getWindow().getDecorView());}
    View text(View v,String s){
        if(v instanceof TextView t&&t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim().equals(s))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View result=text(g.getChildAt(i),s);if(result!=null)return result;}
        return null;
    }
    void tap(String s){View b=text(sheet(),s);Assert.assertNotNull(s,b);Assert.assertTrue(s,b.performClick());idle();}
    void freshOnboarding(){
        a.getSharedPreferences("nocturne_first_game_help",0).edit().clear().commit();
        FirstRunHelp.onLaunch(a,false);idle();
        Assert.assertNotNull(sheet().findViewWithTag("onboarding-step-0"));
    }
    void step(int n){
        View root=sheet();
        Assert.assertNotNull(root.findViewWithTag("app-tour-step-"+n));
        View demo=root.findViewWithTag("app-tour-diagram-"+n);
        Assert.assertNotNull(demo);Assert.assertTrue(demo.getWidth()>0&&demo.getHeight()>0);
        View skip=text(root,"Skip");Assert.assertNotNull(skip);
        Rect bounds=new Rect();Assert.assertTrue("Skip must remain visible",skip.getGlobalVisibleRect(bounds));Assert.assertTrue("Skip touch height",bounds.height()>=a.touchSize());
        Assert.assertTrue(a.data.players.isEmpty());
    }
    void snap(String name)throws Exception{
        View root=sheet();Bitmap bitmap=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));File dir=new File(System.getProperty("probe.output"));dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
    }
    @Test public void freshDoneOffersTourAndSkipDoesNotChangePreferences(){
        launch();freshOnboarding();tap("Next");tap("Next");tap("Done");step(0);
        String theme=a.data.theme;tap("Skip");Assert.assertNull(a.sheet);Assert.assertEquals(theme,a.data.theme);
        Assert.assertTrue(FirstRunHelp.prefs(a).getBoolean("tour_seen",false));
    }
    @Test public void freshSkipOffersTourAndDoneIsDismissible()throws Exception{
        launch();freshOnboarding();tap("Skip");step(0);snap("tour-phone-hold");
        tap("Next");step(1);snap("tour-phone-double");
        tap("Next");step(2);snap("tour-phone-pull");
        tap("Back");step(1);tap("Next");tap("Next");step(3);snap("tour-phone-custom");
        tap("Done");Assert.assertNull(a.sheet);Assert.assertTrue(a.data.players.isEmpty());
        FirstRunHelp.replayTour(a);step(0);tap("Skip");Assert.assertNull(a.sheet);
    }
    @Test @Config(qualifiers="w960dp-h600dp-land-mdpi") public void tabletRetainsTourDraftOnReflow()throws Exception{
        launch();FirstRunHelp.replayTour(a);step(0);tap("Next");step(1);
        a.adaptiveMeasuredWidthPx=810;
        java.lang.reflect.Field field=MainActivity.class.getDeclaredField("lifecycle");
        field.setAccessible(true);((ActivityLifecycle)field.get(a)).reflowScene();
        layout(a.getWindow().getDecorView());step(1);snap("tour-tablet-reflow");
        tap("Skip");Assert.assertNull(a.sheet);
    }
    @Test @Config(qualifiers="w640dp-h360dp-land-mdpi") public void shortLandscapeKeepsSkipAndNextVisible()throws Exception{
        launch();FirstRunHelp.replayTour(a);step(0);snap("tour-short-landscape");
        tap("Next");step(1);tap("Skip");Assert.assertNull(a.sheet);
    }
    @After public void finish(){if(a!=null)a.finish();}
}
