package com.pocketgrimoire.v2.nativeapp;

import android.app.*;import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;
import java.io.*;import java.time.Duration;import java.util.*;import org.json.*;
import org.junit.*;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class CatalogueMomentumSpec {
    void idle(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"})c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.homebrewDiscovery=true;a.data.reduceMotion=false;
        return a;
    }
    View layout(MainActivity a){
        View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();return v;
    }
    void frames(MainActivity a,int n){for(int i=0;i<n;i++){idle(17);layout(a);}}
    void noSettingsOverlap(AnimatedSegments tabs){View parent=(View)tabs.getParent();if(!(parent instanceof FrameLayout f)||f.getChildCount()<2)return;View v=f.getChildAt(0);if(!(v instanceof LinearLayout row)||row.getChildCount()<2)return;View gear=row.getChildAt(row.getChildCount()-1);Rect a=new Rect(),b=new Rect();if(tabs.getGlobalVisibleRect(a)&&gear.getGlobalVisibleRect(b))Assert.assertFalse("selector must never overlap Settings: "+a+" "+b,Rect.intersects(a,b));}
    View tag(View v,String key){if(key.equals(v.getTag()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=tag(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    View desc(View v,String key){CharSequence d=v.getContentDescription();if(d!=null&&d.toString().startsWith(key))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=desc(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    View type(View v,Class<?> k){if(k.isInstance(v))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=type(g.getChildAt(i),k);if(r!=null)return r;}return null;}
    void touch(View view,long down,long when,int action,float x,float y){MotionEvent e=MotionEvent.obtain(down,when,action,x,y,0);try{view.dispatchTouchEvent(e);}finally{e.recycle();}}
    final java.util.IdentityHashMap<View,int[]> downOrigins=new java.util.IdentityHashMap<>();
    long begin(View view){
        int[] position=new int[2];view.getLocationOnScreen(position);downOrigins.put(view,position);
        long t=SystemClock.uptimeMillis();float y=Math.min(view.getHeight()-10,100);
        touch(view,t,t,MotionEvent.ACTION_DOWN,2,y);
        touch(view,t,t+40,MotionEvent.ACTION_MOVE,2,y-28);
        return t;
    }
    void release(View view,long t){int[] origin=downOrigins.remove(view),now=new int[2];view.getLocationOnScreen(now);float y=Math.min(view.getHeight()-10,100)-28+origin[1]-now[1],x=2+origin[0]-now[0];touch(view,t,t+420,MotionEvent.ACTION_MOVE,x,y);touch(view,t,t+460,MotionEvent.ACTION_UP,x,y);}
    void snap(MainActivity a,String name)throws Exception{View v=layout(a);save(v,name);}
    void save(View v,String name)throws Exception{
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        File dir=new File(System.getProperty("probe.output"));dir.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();
    }
    void glossary(boolean reduced,boolean wide,String name)throws Exception {
        MainActivity a=launch();a.data.reduceMotion=reduced;a.currentHomeTab=6;a.showHome();frames(a,3);
        CharactersUi ui=a.glossaryPage;CharactersUi.CatalogueList list=(CharactersUi.CatalogueList)type(layout(a),CharactersUi.CatalogueList.class);
        Assert.assertNotNull(list);Assert.assertNotNull(ui.topTabs);
        AnimatedSegments tabs=ui.topTabs;int selected=tabs.selectedIndex(),boundary=CatalogueHeaderMorph.boundary(a);
        int initialHeader=ui.headerMorph.getHeight();
        Assert.assertEquals("Fresh Glossary starts at first row",0,list.getFirstVisiblePosition());
        Assert.assertEquals("No manufactured top-padding scroll",list.getPaddingTop(),list.getChildAt(0).getTop());
        Assert.assertEquals(0,list.headerOffset());
        Assert.assertEquals(0f,ui.headerFraction,.001f);
        long t=begin(list);list.scrollListBy(boundary/3-list.headerOffset());frames(a,4);
        int partial=list.headerOffset();Assert.assertTrue("virtual list offset "+partial,partial>0&&partial<boundary);
        if(!wide&&!reduced)Assert.assertTrue(ui.headerFraction>0&&ui.headerFraction<1);noSettingsOverlap(tabs);
        if(!wide&&!reduced)snap(a,name+"-partial");
        release(list,t);frames(a,34);
        if(wide){Assert.assertTrue("wide pane did not snap",list.headerOffset()>0&&list.headerOffset()<boundary);Assert.assertEquals(initialHeader,ui.headerMorph.getHeight());}
        else {Assert.assertTrue("expanded offset "+list.headerOffset(),list.headerOffset()<=2);Assert.assertEquals(0,ui.headerFraction,.03f);}
        t=begin(list);list.scrollListBy(boundary*3/4-list.headerOffset());frames(a,4);release(list,t);frames(a,34);
        if(!wide){Assert.assertTrue("collapsed offset "+list.headerOffset(),list.headerOffset()>=boundary-2);Assert.assertEquals(1,ui.headerFraction,.03f);}
        Assert.assertSame(tabs,ui.topTabs);Assert.assertEquals(selected,tabs.selectedIndex());
        snap(a,name+"-end");
    }
    @Test public void glossaryPhone()throws Exception{glossary(false,false,"glossary-phone");}
    @Test @Config(qualifiers="w320dp-h640dp-hdpi") public void glossaryReduced()throws Exception{glossary(true,false,"glossary-reduced");}
    @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void glossaryWide()throws Exception{glossary(false,true,"glossary-wide");}
    @Test public void scriptsSaved()throws Exception {
        MainActivity a=launch();
        for(int i=0;i<8;i++){JSONArray s=new JSONArray(a.data.publicScript.toString());s.getJSONObject(0).put("name","Momentum fixture "+i);a.data.library.put(s);}
        a.currentHomeTab=1;a.scriptsSaved=true;a.showHome();frames(a,4);
        HeroScrollView scroll=(HeroScrollView)tag(layout(a),"catalogue-momentum-scroll");
        Assert.assertNotNull(scroll);int boundary=CatalogueHeaderMorph.boundary(a);
        AnimatedSegments tabs=(AnimatedSegments)type(layout(a),AnimatedSegments.class);Assert.assertNotNull(tabs);int chosen=tabs.selectedIndex();
        long t=begin(scroll);scroll.scrollTo(0,boundary/3);frames(a,3);Assert.assertEquals(boundary/3,scroll.getScrollY());release(scroll,t);frames(a,34);
        Assert.assertTrue("scripts expanded "+scroll.getScrollY(),scroll.getScrollY()<=2);
        t=begin(scroll);scroll.scrollTo(0,boundary*3/4);frames(a,3);noSettingsOverlap(tabs);snap(a,"scripts-partial");release(scroll,t);frames(a,34);
        Assert.assertTrue("scripts collapsed "+scroll.getScrollY(),scroll.getScrollY()>=boundary-2);
        Assert.assertSame(tabs,type(layout(a),AnimatedSegments.class));Assert.assertEquals(chosen,tabs.selectedIndex());
        snap(a,"scripts-end");
    }
    @Test public void homebrewScopePopup()throws Exception {
        MainActivity a=launch();a.data.reduceMotion=true;a.currentHomeTab=6;a.showHome();frames(a,3);
        CharactersUi ui=a.glossaryPage;
        ArrayList<HomebrewIndex.Card> cards=new ArrayList<>();
        for(int i=0;i<9;i++)cards.add(new HomebrewIndex.Card("https://www.botchomebrew.wiki/c/test"+i,"Fixture "+i,"townsfolk","Each night, learn something.","Author","",i%3==1?"partial":"","",List.of(),i%3==0,i));
        ui.state.discovery.directory=new HomebrewIndex.Directory(cards,0);
        ui.topTabs.getChildAt(1).performClick();frames(a,3);View root=layout(a);
        Assert.assertEquals(0,ui.state.discovery.filter.status);
        Assert.assertNull("scope only in popup",tag(root,"directory-scope-popup"));
        Assert.assertNull(desc(root,"Curata, selected"));
        View sort=desc(root,"Sort Homebrew: Curata");Assert.assertNotNull(sort);sort.performClick();idle(50);
        Dialog d=org.robolectric.shadows.ShadowDialog.getLatestDialog();Assert.assertTrue(d!=null&&d.isShowing());
        View surface=d.getWindow().getDecorView();WindowManager.LayoutParams p=d.getWindow().getAttributes();surface.measure(View.MeasureSpec.makeMeasureSpec(p.width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(p.height,View.MeasureSpec.EXACTLY));surface.layout(0,0,p.width,p.height);idle(30);
        AnimatedSegments scope=(AnimatedSegments)tag(surface,"directory-scope-popup");Assert.assertNotNull(scope);Assert.assertEquals(0,scope.selectedIndex());save(surface,"homebrew-popup");
        scope.getChildAt(2).performClick();frames(a,4);Assert.assertEquals(2,ui.state.discovery.filter.status);
        Assert.assertEquals(3,HomebrewIndex.select(ui.state.discovery.directory,ui.state.discovery.filter).size());
        Assert.assertNotNull(desc(layout(a),"Sort Homebrew: Partial"));
        // Opening the same popup again preserves the explicit scope and order.
        desc(layout(a),"Sort Homebrew: Partial").performClick();idle(50);d=org.robolectric.shadows.ShadowDialog.getLatestDialog();scope=(AnimatedSegments)tag(d.getWindow().getDecorView(),"directory-scope-popup");Assert.assertNotNull(scope);Assert.assertEquals(2,scope.selectedIndex());d.dismiss();
        Bundle saved=new Bundle();CharactersUi.saveAdaptiveState(a,saved);MainActivity other=Robolectric.buildActivity(MainActivity.class).setup().get();CharactersUi.restoreAdaptiveState(other,saved);Assert.assertEquals(2,new CharactersUi(other).state.discovery.filter.status);
        Assert.assertTrue(new HomebrewBrowseIndex.Filter().curated);
    }
}
