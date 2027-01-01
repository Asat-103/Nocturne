package com.pocketgrimoire.v2.nativeapp;
import android.app.*;import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;
import java.io.*;import java.time.Duration;import java.util.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class HomebrewControllerParity {
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(90));}
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"})c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.homebrewDiscovery=true;a.data.reduceMotion=true;a.currentHomeTab=6;a.showHome();
        return a;
    }
    View layout(MainActivity a){
        View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();idle();return v;
    }
    View desc(View v,String key){
        CharSequence d=v.getContentDescription();if(d!=null&&d.toString().startsWith(key))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=desc(g.getChildAt(i),key);if(r!=null)return r;}return null;
    }
    View type(View v,Class<?> k){if(k.isInstance(v))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=type(g.getChildAt(i),k);if(r!=null)return r;}return null;}
    void capture(MainActivity a,String name)throws Exception{
        View v=layout(a);v=layout(a);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File dir=new File(System.getProperty("probe.output"));dir.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();
    }
    @Test public void browseLifecycle()throws Exception{
        MainActivity a=launch();layout(a);CharactersUi ui=a.glossaryPage;
        ArrayList<HomebrewIndex.Card> cards=new ArrayList<>();
        for(int i=0;i<130;i++)cards.add(new HomebrewIndex.Card("https://www.botchomebrew.wiki/c/fixture/role"+i,"Fixture role "+i,i%2==0?"townsfolk":"outsider","Each night, learn an example of the current phase.","Creator","Fixture Collection",i%7==0?"partial":"complete","",List.of("Night"),i%3!=0,i));
        HomebrewDiscovery.Session session=ui.state.discovery;session.directory=new HomebrewIndex.Directory(cards,0);
        ui.topTabs.getChildAt(1).performClick();layout(a);layout(a);
        Assert.assertEquals(0,session.filter.status);Assert.assertEquals(1,session.page);
        View root=layout(a);View next=desc(root,"Next Homebrew page");Assert.assertNotNull(next);Assert.assertTrue(next.isEnabled());
        capture(a,"01-list");
        next.performClick();layout(a);Assert.assertEquals(2,session.page);capture(a,"02-page-two");
        View prev=desc(layout(a),"Previous Homebrew page");Assert.assertTrue(prev.isEnabled());prev.performClick();layout(a);Assert.assertEquals(1,session.page);
        View grid=desc(layout(a),"Homebrew view:");Assert.assertNotNull(grid);grid.performClick();layout(a);Assert.assertTrue(session.grid);capture(a,"03-grid");
        desc(layout(a),"Homebrew view:").performClick();layout(a);Assert.assertFalse(session.grid);
        EditText search=(EditText)desc(layout(a),"Search names, abilities, creators or tags");Assert.assertNotNull(search);search.setText("Fixture role 10");layout(a);
        Assert.assertEquals("Fixture role 10",session.filter.search);Assert.assertEquals(1,session.page);capture(a,"04-search");
        search.setText("");layout(a);
        ListView list=(ListView)type(layout(a),CharactersUi.CatalogueList.class);Assert.assertNotNull(list);list.setSelectionFromTop(7,0);layout(a);layout(a);int before=list.getFirstVisiblePosition();Assert.assertTrue("fixture actual first row "+before,before>0);Assert.assertEquals("session captures native position",before,session.first);
        a.showHome();layout(a);layout(a);
        Assert.assertEquals(1,session.page);Assert.assertTrue("restored first visible row "+session.first+" vs "+before,Math.abs(session.first-before)<=1);capture(a,"05-restored");
    }
}

