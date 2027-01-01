package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.Duration;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Integrated native entry points, with detached settings-page refresh and wizard draft invariants. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SettingsOnboardingAlpha08Spec {
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));}
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String name:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
            c.getSharedPreferences(name,0).edit().clear().commit();
        new GrimoireData(c);
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;
        a.currentHomeTab=0;a.showHome();layout(a);return a;
    }
    View measure(View v,int w,int h){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();idle();return v;}
    View layout(MainActivity a){return measure(a.getWindow().getDecorView(),a.getResources().getDisplayMetrics().widthPixels,a.getResources().getDisplayMetrics().heightPixels);}
    View sheet(MainActivity a){Dialog d=a.sheet;Assert.assertNotNull(d);WindowManager.LayoutParams p=d.getWindow().getAttributes();return measure(d.getWindow().getDecorView(),p.width>0?p.width:a.getResources().getDisplayMetrics().widthPixels,p.height>0?p.height:a.dp(550));}
    View desc(View v,String key){CharSequence d=v.getContentDescription();if(d!=null&&key.equals(d.toString()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=desc(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    View text(View v,String key){if(v instanceof TextView t&&t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim().equals(key))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=text(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    void click(View v,String key){View b=text(v,key);if(b==null)b=desc(v,key);Assert.assertNotNull(key,b);while(!b.isClickable()&&b.getParent() instanceof View p)b=p;Assert.assertTrue(key,b.performClick());idle();}
    @Test public void threeStepDraftAndBackThenDone(){
        MainActivity a=launch();a.data.theme="dark";a.data.homebrewDiscovery=false;a.data.hiddenHomeTabs.add("7");
        FirstRunHelp.replay(a);View s=sheet(a);
        Assert.assertNotNull(s.findViewWithTag("onboarding-step-0"));Assert.assertNull(text(s,"Show homebrew"));
        for(String name:List.of("Nocturne","Sapphire","Rosewood","Druid","Amethyst","Amber","Monochrome","Verdigris"))Assert.assertNotNull(s.findViewWithTag("theme-preset:"+name));
        Assert.assertNotNull(s.findViewWithTag("appearance-mode-selector"));Assert.assertNull(text(s,"Theme colour"));
        click(s,"Amethyst");Assert.assertEquals("dark",a.data.theme);click(s,"Light");Assert.assertEquals("dark",a.data.theme);
        click(s,"Next");s=sheet(a);Assert.assertNotNull(s.findViewWithTag("onboarding-step-1"));
        Assert.assertNull(text(s,"Wiki"));click(s,"Show homebrew");Assert.assertFalse(a.data.homebrewDiscovery);
        click(s,"Next");s=sheet(a);Assert.assertNotNull(s.findViewWithTag("onboarding-step-2"));click(s,"Wiki");
        Assert.assertTrue(a.data.hiddenHomeTabs.contains("7"));
        click(s,"Back");s=sheet(a);Assert.assertNotNull(s.findViewWithTag("onboarding-step-1"));
        click(s,"Next");s=sheet(a);
        Assert.assertNotNull(desc(s,"Wiki, visible"));
        click(s,"Done");layout(a);Assert.assertEquals("light",a.data.theme);Assert.assertTrue(a.data.homebrewDiscovery);
        Assert.assertFalse(a.data.hiddenHomeTabs.contains("7"));Assert.assertTrue(a.data.players.isEmpty());
        Assert.assertNull(a.sheet);
        FirstRunHelp.replay(a);s=sheet(a);click(s,"Nocturne");click(s,"Skip");
        Assert.assertEquals("light",a.data.theme);Assert.assertNull(a.sheet);
    }
    @Test public void presetsAndCollapsedCustomTheme(){
        MainActivity a=launch();a.data.theme="dark";a.data.accent="gold";a.data.backgroundPalette="classic";
        a.navigateHomeTab(4);layout(a);a.settingsHub.gotoPage("appearance",1);View root=layout(a);
        for(String name:List.of("Nocturne","Sapphire","Rosewood","Druid","Amethyst","Amber","Monochrome","Verdigris"))Assert.assertNotNull(root.findViewWithTag("theme-preset:"+name));
        View controls=root.findViewWithTag("theme-custom-controls");Assert.assertNotNull(controls);Assert.assertEquals(View.GONE,controls.getVisibility());
        click(root,"Custom theme");root=layout(a);Assert.assertEquals(View.VISIBLE,root.findViewWithTag("theme-custom-controls").getVisibility());
        click(root,"Light");root=layout(a);Assert.assertEquals("light",a.data.theme);click(root,"Rosewood");root=layout(a);Assert.assertEquals("light",a.data.theme);Assert.assertEquals("coral",a.data.accent);Assert.assertEquals("oxblood",a.data.backgroundPalette);
        Assert.assertEquals(View.GONE,root.findViewWithTag("theme-custom-controls").getVisibility());
    }
    @Test public void settingsCloseReturnsPreviousRoutesIncludingBoard(){
        MainActivity a=launch();
        for(int tab:new int[]{1,6,3,0}){
            a.currentHomeTab=tab;a.showHome();layout(a);a.navigateHomeTab(4);View root=layout(a);
            View close=desc(root,"Close Settings");Assert.assertNotNull(close);
            a.settingsHub.gotoPage("personalization",1);root=layout(a);close=desc(root,"Close Settings");
            Assert.assertTrue(close.performClick());layout(a);Assert.assertEquals(tab,a.currentHomeTab);
        }
        a.showBoard();View board=layout(a);View settings=desc(board,"Settings");Assert.assertNotNull(settings);settings.performClick();
        View page=layout(a);Assert.assertTrue(desc(page,"Close Settings").performClick());layout(a);Assert.assertEquals("board",a.screen);
        a.data.players.add(new GrimoireData.Player("Ada","chef","chef",false));a.showBoard();a.showCover();board=layout(a);
        Assert.assertTrue(a.data.covered);Assert.assertTrue(desc(board,"Settings").performClick());page=layout(a);
        Assert.assertTrue(desc(page,"Close Settings").performClick());layout(a);Assert.assertEquals("board",a.screen);Assert.assertTrue(a.data.covered);
    }
    @Test public void predictiveBackAfterRecreatedSettingsHubUsesLogicalDirection(){
        MainActivity a=launch();a.navigateHomeTab(4);layout(a);a.settingsHub.gotoPage("appearance",1);layout(a);
        a.settingsHub.gotoPage("appearance/colours",1);layout(a);a.refreshSettingsPage();layout(a);a.data.reduceMotion=false;
        ScrollView target=a.settingsHub.scroller();
        Assert.assertNotNull(target);View current=target.getChildAt(0);
        Assert.assertTrue(a.settingsHub.previousPage() instanceof ScrollView);
        for(int edge:new int[]{android.window.BackEvent.EDGE_LEFT,android.window.BackEvent.EDGE_RIGHT}){
            android.window.OnBackAnimationCallback cb=(android.window.OnBackAnimationCallback)a.registerBack(a.getWindow(),()->target,()->false,a::onBackPressed);
            cb.onBackStarted(new android.window.BackEvent(0,100,0,edge));
            cb.onBackProgressed(new android.window.BackEvent(120,100,.55f,edge));
            Assert.assertTrue(current.getTranslationX()>0);
            cb.onBackCancelled();idle();Assert.assertEquals(0f,current.getTranslationX(),.01f);
            a.getWindow().getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(cb);
        }
        a.onBackPressed();layout(a);Assert.assertEquals("appearance",a.settingsRoute);
    }
    @Test public void phoneDefaultAndColumnChoiceDiagrams(){
        MainActivity a=launch();
        HomeScriptGrid grid=(HomeScriptGrid)layout(a).findViewWithTag("home-script-grid");
        Assert.assertEquals(3,grid.columns);
        Assert.assertEquals(4,HomeGridEditor.columns(0,800,1000,true,3));
        Assert.assertEquals(5,HomeGridEditor.columns(5,320,360,false,3));
        HomeGridEditor.chooseColumns(a,0,n->{a.uiPersonalization.setHomeColumns(n);});
        View s=sheet(a);
        for(String name:List.of("Auto, selected","2 columns","3 columns","4 columns","5 columns")){
            View r=desc(s,name);Assert.assertTrue(name,r instanceof LinearLayout);
            ImageView first=(ImageView)((LinearLayout)r).getChildAt(0);
            Assert.assertNotNull(first.getDrawable());
            Assert.assertTrue(first.getDrawable().getClass().getName().contains("ColumnsGlyph"));
            Assert.assertEquals(name.equals("Auto, selected"),((ImageView)((LinearLayout)r).getChildAt(2)).getDrawable()!=null);
        }
        click(s,"4 columns");Assert.assertEquals(4,a.uiPersonalization.homeColumns());Assert.assertNull(a.sheet);
    }
}
