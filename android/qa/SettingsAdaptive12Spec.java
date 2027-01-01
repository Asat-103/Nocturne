package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Native geometry and settings state across representative adaptive windows. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w960dp-h600dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SettingsAdaptive12Spec {
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));}
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(key,0).edit().clear().commit();
        new GrimoireData(c);
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("known_install",true).putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.reduceMotion=true;a.currentHomeTab=0;a.showHome();measure(a.getWindow().getDecorView(),a);
        a.navigateHomeTab(4);measure(a.getWindow().getDecorView(),a);return a;
    }
    View measure(View v,MainActivity a){
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(a.sheet!=null&&v==a.sheet.getWindow().getDecorView()){
            WindowManager.LayoutParams p=a.sheet.getWindow().getAttributes();
            if(p.width>0)w=p.width;if(p.height>0)h=p.height;
        }
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();idle();return v;
    }
    View root(MainActivity a){return measure(a.getWindow().getDecorView(),a);}
    View sheet(MainActivity a){Assert.assertNotNull(a.sheet);return measure(a.sheet.getWindow().getDecorView(),a);}
    void snap(View v,String name)throws Exception{
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));File dir=new File(System.getProperty("probe.output"));dir.mkdirs();
        try(FileOutputStream f=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();
    }
    View findText(View v,String label){
        if(v instanceof TextView t&&t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim().equals(label))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View x=findText(g.getChildAt(i),label);if(x!=null)return x;}return null;
    }
    void tap(View v,String label){View x=findText(v,label);Assert.assertNotNull(label,x);while(!x.isClickable()&&x.getParent() instanceof View p)x=p;Assert.assertTrue(label,x.performClick());idle();}
    Rect bounds(View v){Rect r=new Rect();v.getGlobalVisibleRect(r);return r;}
    void route(MainActivity a,String name){a.settingsHub.gotoPage(name,1);root(a);Assert.assertEquals(name,a.settingsHub.visibleRoute());Assert.assertNotNull(a.settingsHub.page);}
    void verify(MainActivity a,String stem,boolean split)throws Exception{
        Assert.assertEquals(split,a.settingsHub.splitMode);
        route(a,"appearance");View r=root(a);
        SettingsHub hub=a.settingsHub;Assert.assertNotNull(hub.scroller());
        Assert.assertTrue(hub.page.getWidth()<=a.dp(split?760:680)+2);
        if(split){
            Rect nav=bounds(hub.categoryScroll),detail=bounds(hub.detailScroll);
            Assert.assertTrue("separate panes",nav.right<=detail.left);
            Assert.assertTrue("navigation has usable width",nav.width()>=a.dp(175));
        }
        if(split&&AdaptiveWindow.of(a).heightDp>=800){
            Assert.assertTrue("sidebar does not stretch into a tall empty slab",hub.categoryScroll.getHeight()<hub.splitHost.getHeight()*.8f);
            AdaptiveWindow w=AdaptiveWindow.of(a);
            if(w.heightDp>=850&&w.heightDp>w.widthDp)
                Assert.assertTrue("tall-tablet navigation within hand reach",hub.categoryScroll.getTop()>a.dp(100));
        }
        if(hub.usableWidthDp()/Math.max(1f,a.uiScale())>=560){
            ViewGroup pair=r.findViewWithTag("appearance-overview-pair");
            Assert.assertNotNull(pair);Assert.assertEquals(2,pair.getChildCount());
            View presets=pair.getChildAt(0),texture=pair.getChildAt(1);
            Assert.assertEquals(presets.getTop(),texture.getTop());
            Assert.assertTrue("both cards readable",presets.getWidth()>=a.dp(240)&&texture.getWidth()>=a.dp(240));
            Assert.assertTrue("paired cards not overlapping",presets.getRight()<texture.getLeft());
            Assert.assertEquals(presets.getHeight(),texture.getHeight());
        }
        for(String name:List.of("Nocturne","Sapphire","Rosewood","Druid","Amethyst","Amber","Monochrome","Verdigris")){
            View swatch=r.findViewWithTag("theme-preset:"+name);Assert.assertNotNull(name,swatch);
            Assert.assertTrue(name+" touch size",swatch.getWidth()>=a.dp(48)&&swatch.getHeight()>=a.dp(48));
        }
        snap(r,stem+"-appearance");
        for(String page:List.of("personalization","grimoire","scripts","data","about")){
            route(a,page);snap(root(a),stem+"-"+page);
            if(split&&page.equals("grimoire")&&AdaptiveWindow.of(a).heightDp>=850&&AdaptiveWindow.of(a).heightDp>AdaptiveWindow.of(a).widthDp){
                ScrollView details=hub.scroller();
                Assert.assertEquals(0,details.getScrollY());
                View content=details.getChildAt(0);
                int viewport=details.getHeight()-details.getPaddingTop()-details.getPaddingBottom();
                if(content.getHeight()<=viewport){
                    Assert.assertTrue("short content and heading within hand reach",hub.detailTitle.getTop()>a.dp(100));
                }else{
                    Rect heading=bounds(hub.detailTitle);
                    Assert.assertTrue("long-content heading visible",heading.height()>=a.dp(40));
                    Assert.assertTrue("long settings can scroll",details.canScrollVertically(1));
                    View gutter=r.findViewWithTag("reminder-gutter-mode");
                    View interactions=findText(r,"Interaction Defaults");
                    Assert.assertNotNull("new reminder gutter controls",gutter);
                    Assert.assertNotNull("new interaction controls",interactions);
                    for(View control:List.of(gutter,interactions)){
                        control.requestRectangleOnScreen(new Rect(0,0,control.getWidth(),control.getHeight()),true);
                        idle();root(a);
                        Assert.assertTrue("new setting reachable below initial viewport",bounds(control).height()>=control.getHeight()-a.dp(2));
                    }
                    Assert.assertTrue("long settings scrolled",details.getScrollY()>0);
                    details.scrollTo(0,0);idle();
                }
            }
        }
        route(a,"appearance");tap(root(a),"Custom Theme");root(a);
        Assert.assertEquals(View.VISIBLE,root(a).findViewWithTag("theme-custom-controls").getVisibility());
        if(hub.usableWidthDp()/Math.max(1f,a.uiScale())>=560&&AdaptiveWindow.of(a).heightDp<700){
            Assert.assertTrue("revealed custom controls are brought into view",hub.scroller().getScrollY()>0);
        }
        snap(root(a),stem+"-colour");
        FirstRunHelp.replay(a);View wizard=sheet(a);Assert.assertNotNull(wizard.findViewWithTag("onboarding-step-0"));
        if(AdaptiveWindow.of(a).widthDp>=840&&AdaptiveWindow.of(a).separatingHinge()==null){
            Assert.assertTrue("wide wizard reachable",wizard.getWidth()>=a.dp(640));
            View next=findText(wizard,"Next");Assert.assertNotNull(next);
            Assert.assertTrue("wide wizard action bounded",next.getWidth()<=a.dp(190));
        }
        snap(wizard,stem+"-wizard-1");
        tap(wizard,"Next");wizard=sheet(a);Assert.assertNotNull(wizard.findViewWithTag("onboarding-step-1"));snap(wizard,stem+"-wizard-2");
        tap(wizard,"Next");wizard=sheet(a);Assert.assertNotNull(wizard.findViewWithTag("onboarding-step-2"));snap(wizard,stem+"-wizard-3");
        tap(wizard,"Back");Assert.assertNotNull(sheet(a).findViewWithTag("onboarding-step-1"));
        a.dismissUserSheet();
    }
    /** Integrated reflow must retain the active wizard's draft closure. */
    @Test public void onboardingWindowReflowRetainsDraftAndStep()throws Exception{
        MainActivity a=launch();a.data.theme="dark";
        FirstRunHelp.replay(a);View wizard=sheet(a);
        tap(wizard,"Amethyst");tap(wizard,"Next");wizard=sheet(a);
        Assert.assertNotNull(wizard.findViewWithTag("onboarding-step-1"));
        a.adaptiveMeasuredWidthPx=810;
        java.lang.reflect.Field lifecycle=MainActivity.class.getDeclaredField("lifecycle");
        lifecycle.setAccessible(true);((ActivityLifecycle)lifecycle.get(a)).reflowScene();root(a);wizard=sheet(a);
        Assert.assertNotNull(wizard.findViewWithTag("onboarding-step-1"));
        tap(wizard,"Back");wizard=sheet(a);
        Assert.assertTrue(wizard.findViewWithTag("theme-preset:Amethyst").isSelected());
        Assert.assertEquals("dark",a.data.theme);a.dismissUserSheet();
    }
    @Test public void tabletLandscape960x600()throws Exception{verify(launch(),"settings-land960",true);}
    @Test @Config(qualifiers="w800dp-h1200dp-port-mdpi") public void tabletPortrait800x1200()throws Exception{verify(launch(),"settings-port800",true);}
    @Test @Config(qualifiers="w1280dp-h800dp-land-mdpi") public void tabletLandscape1280x800()throws Exception{verify(launch(),"settings-land1280",true);}
    @Test @Config(qualifiers="w411dp-h820dp-port-mdpi") public void phone411x820()throws Exception{verify(launch(),"settings-phone411",false);}
    @Test @Config(qualifiers="w650dp-h800dp-port-mdpi") public void foldableSinglePane650x800()throws Exception{verify(launch(),"settings-folded650",false);}
    @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void hingeGeometryAndRetainedRoute()throws Exception{
        MainActivity a=launch();route(a,"personalization");
        a.adaptiveSeparatingHinge=new Rect(490,0,510,800);a.showHome();View r=root(a);
        Assert.assertEquals("personalization",a.settingsRoute);SettingsHub hub=a.settingsHub;Assert.assertTrue(hub.splitMode);
        Rect nav=bounds(hub.categoryScroll),detail=bounds(hub.detailScroll);
        Assert.assertTrue("category clear of hinge "+nav,nav.right<=490);
        Assert.assertTrue("detail clear of hinge "+detail,detail.left>=510);
        snap(r,"settings-hinge1000");
        route(a,"appearance");a.data.uiScale=130;a.refreshSettingsPage();r=root(a);
        Assert.assertNotNull(r.findViewWithTag("theme-preset:Nocturne"));snap(r,"settings-hinge1000-scaled");
        FirstRunHelp.replay(a);View wizard=sheet(a);
        Assert.assertTrue("wizard safely contained by separating hinge",wizard.getWidth()<=490);
        snap(wizard,"settings-hinge1000-wizard");a.dismissUserSheet();
    }
}
