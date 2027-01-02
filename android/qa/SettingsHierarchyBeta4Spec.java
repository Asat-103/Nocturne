package com.pocketgrimoire.v2.nativeapp;

import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.Duration;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** The new hierarchy uses the same routes and keeps every storytelling preference reachable. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SettingsHierarchyBeta4Spec {
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","nocturne_interactions"))
            c.getSharedPreferences(key,0).edit().clear().commit();
        new GrimoireData(c);
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("known_install",true).putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.reduceMotion=true;a.data.theme="dark";a.data.accent="gold";a.data.backgroundPalette="classic";a.applyTheme();
        a.currentHomeTab=0;a.showHome();settle(a);a.navigateHomeTab(4);settle(a);
        return a;
    }
    View layout(MainActivity a){
        View root=a.getWindow().getDecorView();
        var m=a.getResources().getDisplayMetrics();
        root.measure(View.MeasureSpec.makeMeasureSpec(m.widthPixels,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(m.heightPixels,View.MeasureSpec.EXACTLY));
        root.layout(0,0,m.widthPixels,m.heightPixels);return root;
    }
    View settle(MainActivity a){layout(a);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));return layout(a);}
    View tagged(View root,String tag){View result=root.findViewWithTag(tag);Assert.assertNotNull(tag,result);return result;}
    View text(View v,String label){
        if(v instanceof TextView t&&label.equalsIgnoreCase(t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim()))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=text(g.getChildAt(i),label);if(found!=null)return found;}
        return null;
    }
    void requireLabels(View page,String... labels){for(String label:labels)Assert.assertNotNull(label,text(page,label));}
    void choose(MainActivity a,String name){tagged(layout(a),"settings-category:"+name).performClick();settle(a);Assert.assertEquals(name,a.settingsHub.visibleRoute());}
    @Test public void groupedRootAndStorytellingOwnership(){
        MainActivity a=launch();View root=layout(a);
        for(String name:List.of("Customize","Storytelling","System & Support"))Assert.assertNotNull(tagged(root,"settings-group:"+name));
        for(String route:SettingsHub.ROUTES)Assert.assertNotNull(tagged(root,"settings-category:"+route));
        Assert.assertNotNull(tagged(root,"settings-archives"));
        choose(a,"personalization");
        View nav=a.settingsHub.page;requireLabels(nav,"Home Navigation","Home Script Columns","Haptic Feedback","Reduce Motion","Contextual Hints","Reset Hints");
        Assert.assertNull(text(nav,"Player Controls"));
        Assert.assertTrue(a.settingsHub.back());settle(a);
        choose(a,"grimoire");
        View grim=a.settingsHub.page;requireLabels(grim,"Grimoire Tabs","Player Controls","Information Controls","Night Order Markers","Night Order Panel","Token Shortcuts","Interaction Defaults");
        Assert.assertNotNull(tagged(grim,"reminder-gutter-mode"));Assert.assertNotNull(tagged(grim,"interaction-delay-radial-slider"));
        Assert.assertTrue(a.settingsHub.back());settle(a);
        choose(a,"data");
        requireLabels(a.settingsHub.page,"Saved Games & Archives","Backup & Restore","Privacy","Reset Options");
        a.finish();
    }
    @Test @Config(qualifiers="w960dp-h600dp-land-mdpi") public void tabletCategoryGroupsRetainRouteAndDetail(){
        MainActivity a=launch();
        Assert.assertTrue(a.settingsHub.splitMode);
        for(String group:SettingsHub.GROUPS)Assert.assertNotNull(tagged(layout(a),"settings-group:"+group));
        choose(a,"grimoire");
        Assert.assertTrue(tagged(layout(a),"settings-category:grimoire").isSelected());
        requireLabels(a.settingsHub.page,"Player Controls","Information Controls","Grimoire Tabs");
        choose(a,"scripts");
        requireLabels(a.settingsHub.page,"Homebrew Discovery","Update Official Content","Update Almanacs");
        Assert.assertTrue(tagged(layout(a),"settings-category:scripts").isSelected());
        a.finish();
    }
    @Test public void customThemeClipsAndPushesFollowingCardWithContinuousRetarget(){
        MainActivity a=launch();choose(a,"appearance");View root=layout(a);
        View toggle=tagged(root,"theme-custom-toggle");View reveal=tagged(root,"theme-custom-controls");
        View later=a.settingsHub.page.getChildAt(1);
        Assert.assertEquals(View.GONE,reveal.getVisibility());
        Assert.assertTrue(((LinearLayout.LayoutParams)toggle.getLayoutParams()).topMargin>=a.dp(12f));
        int baseline=later.getTop();
        a.data.reduceMotion=false;
        Assert.assertTrue(toggle.performClick());
        ValueAnimator open=a.settingsHub.customThemeAnimator;Assert.assertNotNull(open);
        layout(a);Assert.assertEquals(baseline,later.getTop());
        open.setCurrentPlayTime(96);layout(a);
        int mid=reveal.getHeight();Assert.assertTrue(mid>0);Assert.assertTrue(later.getTop()>baseline);
        ViewGroup clip=(ViewGroup)reveal;
        Assert.assertTrue("Child controls keep their full natural height while the viewport reveals them",clip.getChildAt(0).getHeight()>mid);
        Assert.assertTrue(toggle.performClick());
        ValueAnimator close=a.settingsHub.customThemeAnimator;Assert.assertNotNull(close);Assert.assertNotSame(open,close);
        Assert.assertEquals(mid,reveal.getLayoutParams().height);
        close.setCurrentPlayTime(100);layout(a);
        int retreat=reveal.getHeight();Assert.assertTrue(retreat>=0&&retreat<mid);
        Assert.assertTrue(toggle.performClick());ValueAnimator reopen=a.settingsHub.customThemeAnimator;
        Assert.assertNotNull(reopen);Assert.assertEquals(retreat,reveal.getLayoutParams().height);
        reopen.end();layout(a);
        Assert.assertEquals(View.VISIBLE,reveal.getVisibility());Assert.assertEquals(-2,reveal.getLayoutParams().height);
        Assert.assertTrue(later.getTop()>baseline+mid);
        a.data.reduceMotion=true;Assert.assertTrue(toggle.performClick());layout(a);
        Assert.assertNull(a.settingsHub.customThemeAnimator);Assert.assertEquals(View.GONE,reveal.getVisibility());Assert.assertEquals(baseline,later.getTop());
        a.finish();
    }
}
