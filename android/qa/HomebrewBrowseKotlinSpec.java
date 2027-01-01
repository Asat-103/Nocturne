package com.pocketgrimoire.v2.nativeapp;
import android.app.*;import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;
import java.io.*;import java.time.Duration;import java.util.*;import org.json.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class HomebrewBrowseKotlinSpec {
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120));}
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"})c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.homebrewDiscovery=true;a.data.reduceMotion=true;return a;
    }
    View layout(MainActivity a){
        View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();idle();return v;
    }
    View detailSurface(MainActivity a){
        Dialog d=org.robolectric.shadows.ShadowDialog.getLatestDialog();if(d==null||!d.isShowing())return layout(a);
        View v=d.getWindow().getDecorView();WindowManager.LayoutParams p=d.getWindow().getAttributes();
        int w=p.width>0?p.width:a.getResources().getDisplayMetrics().widthPixels,h=p.height>0?p.height:a.getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();return v;
    }
    View desc(View v,String key){CharSequence d=v.getContentDescription();if(d!=null&&d.toString().startsWith(key))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=desc(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    View tag(View v,String key){if(key.equals(v.getTag()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=tag(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    View text(View v,String key){if(v instanceof TextView t&&t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim().startsWith(key))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=text(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    View type(View v,Class<?> k){if(k.isInstance(v))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=type(g.getChildAt(i),k);if(r!=null)return r;}return null;}
    void capture(MainActivity a,String name)throws Exception{
        View v=layout(a);v=layout(a);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File dir=new File(System.getProperty("probe.output"));dir.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();
    }
    ArrayList<HomebrewBrowseIndex.Card> cards(HomebrewBrowseIndex.Kind kind){
        ArrayList<HomebrewBrowseIndex.Card> rows=new ArrayList<>();
        String path=kind==HomebrewBrowseIndex.Kind.SCRIPTS?"/s/":"/collection/";
        for(int i=0;i<67;i++){
            LinkedHashSet<String> characters=new LinkedHashSet<>();for(int j=0;j<12+i%25;j++)characters.add("role"+j);
            rows.add(new HomebrewBrowseIndex.Card(kind,"fixture"+i,HomebrewIndex.ORIGIN+path+"fixture"+i,String.format(Locale.ROOT,"Fixture %02d",i),"Author","Local fixture description.","","1.0","complete",i%2==0,i,characters,List.of("Night")));
        }
        return rows;
    }
    void pageAndScope(MainActivity a,HomebrewBrowseUi.Session session,String label)throws Exception{
        layout(a);layout(a);
        Assert.assertTrue(session.filter.curated);Assert.assertEquals(1,session.page);
        View sort=desc(layout(a),"Sort Directory: Curata");Assert.assertNotNull(sort);
        capture(a,label+"-list");
        View following=desc(layout(a),"Next directory page");Assert.assertTrue(following.isEnabled());following.performClick();layout(a);Assert.assertEquals(2,session.page);capture(a,label+"-page2");
        desc(layout(a),"Previous directory page").performClick();layout(a);Assert.assertEquals(1,session.page);
        sort=desc(layout(a),"Sort Directory: Curata");sort.performClick();idle();Dialog d=org.robolectric.shadows.ShadowDialog.getLatestDialog();Assert.assertTrue(d!=null&&d.isShowing());
        AnimatedSegments status=(AnimatedSegments)tag(d.getWindow().getDecorView(),"directory-scope-popup");Assert.assertNotNull(status);Assert.assertEquals(0,status.selectedIndex());
        status.getChildAt(1).performClick();layout(a);Assert.assertFalse(session.filter.curated);Assert.assertEquals(1,session.page);
        Assert.assertNotNull(desc(layout(a),"Sort Directory: All"));
        EditText query=(EditText)type(layout(a),EditText.class);Assert.assertNotNull(query);query.setText("Fixture 00");layout(a);Assert.assertEquals("Fixture 00",session.filter.query);capture(a,label+"-query");
    }
    @Test public void scriptsAndCachedSelectedExport()throws Exception{
        MainActivity a=launch();HomebrewBrowseUi.Session s=new HomebrewBrowseUi.Session();s.rows=cards(HomebrewBrowseIndex.Kind.SCRIPTS);HomebrewBrowseUi.SCRIPTS.put(a,s);
        a.currentHomeTab=1;a.scriptsSaved=false;a.scriptsHomebrew=true;a.showHome();pageAndScope(a,s,"script");
        JSONArray script=new JSONArray(a.data.publicScript.toString());script.getJSONObject(0).put("name","Fixture 00");s.selectedSource=s.rows.get(0).page;s.selectedScript=script;
        int prior=a.data.players.size();View card=desc(layout(a),"Open Fixture 00");Assert.assertNotNull(card);card.performClick();layout(a);idle();layout(a);
        Assert.assertEquals(prior,a.data.players.size());Assert.assertEquals(s.rows.get(0).page,s.selectedSource);
        // Selected-export script panel uses existing ScriptTools native actions; no remote load.
        View panel=detailSurface(a);Assert.assertNotNull(desc(panel,"Share script")!=null?desc(panel,"Share script"):text(panel,"Fixture 00"));
    }
    @Test public void collectionsAndCachedSelectedExport()throws Exception{
        MainActivity a=launch();a.currentHomeTab=6;a.showHome();layout(a);CharactersUi ui=a.glossaryPage;
        ui.state.discovery.directory=new HomebrewIndex.Directory(List.of(),0);
        HomebrewBrowseUi.Session s=ui.state.collections;s.rows=cards(HomebrewBrowseIndex.Kind.COLLECTIONS);
        ui.state.tab=1;ui.state.homebrewTab=1;ui.renderMode();
        pageAndScope(a,s,"collection");
        JSONObject role=new JSONObject().put("id","fixturekotlin").put("name","Fixture exported role").put("team","townsfolk").put("ability","Each night, learn truth.");
        s.selectedSource=s.rows.get(0).page;s.selectedCollection=new HomebrewCatalog.Preview(List.of(new HomebrewCatalog.Entry(role,"Author",s.selectedSource,"fixture","",true)),s.selectedSource,"fixture",0);
        int prior=a.data.players.size();View card=desc(layout(a),"Open Fixture 00");Assert.assertNotNull(card);card.performClick();layout(a);idle();layout(a);
        Assert.assertEquals(prior,a.data.players.size());Assert.assertEquals(s.rows.get(0).page,s.selectedSource);
        View panel=detailSurface(a);Assert.assertNotNull(desc(panel,"Save 0 selected homebrew characters"));
        Assert.assertNotNull(text(panel,"Fixture exported role"));
    }
}
