package com.pocketgrimoire.v2.nativeapp;
import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;
import java.time.Duration;import java.io.*;import org.json.*;import org.junit.*;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class HomeParity {
  void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));}
  MainActivity app(){
    Context c=RuntimeEnvironment.getApplication();
    for(String k:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"})c.getSharedPreferences(k,0).edit().clear().commit();
    new GrimoireData(c);
    c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
    a.data.reduceMotion=true;a.currentHomeTab=0;
    // Deterministic scroll range without live catalogue dependencies.
    for(int i=0;i<5;i++){try{JSONArray script=new JSONArray(a.data.publicScript.toString());script.getJSONObject(0).put("name","Fixture "+(i+1));a.data.library.put(script);}catch(JSONException e){throw new AssertionError(e);}}
    a.showHome();
    return a;
  }
  View root(MainActivity a){
    View v=a.getWindow().getDecorView();
    int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
    v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();
    v.getViewTreeObserver().dispatchOnPreDraw();
    return v;
  }
  View tag(View v,String t){
    if(t.equals(v.getTag()))return v;
    if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=tag(g.getChildAt(i),t);if(found!=null)return found;}
    return null;
  }
  View type(View v,Class<?> c){
    if(c.isInstance(v))return v;
    if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=type(g.getChildAt(i),c);if(found!=null)return found;}
    return null;
  }
  View text(View v,String t){
    if(v instanceof TextView tv&&(t.equals(tv.getContentDescription())||t.equals(tv.getText().toString().replace("\uFFFC","").replace("\u2009","").trim())))return v;
    if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=text(g.getChildAt(i),t);if(found!=null)return found;}
    return null;
  }
  void capture(MainActivity a,String name)throws Exception{
    View v=root(a);v=root(a);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
    v.draw(new Canvas(b));File f=new File(System.getProperty("probe.output"),name+".png");
    try(OutputStream o=new FileOutputStream(f)){b.compress(Bitmap.CompressFormat.PNG,100,o);}b.recycle();
  }
  void home(String name,boolean wide)throws Exception{
    MainActivity a=app();View v=root(a);View mark=tag(v,"home-wordmark");Assert.assertNotNull(mark);
    Assert.assertNotNull(text(v,"New game"));
    Assert.assertEquals(wide,tag(v,"adaptive-home-workspace")!=null);
    if(!wide){
      HeroScrollView scroll=(HeroScrollView)type(v,HeroScrollView.class);
      Assert.assertNotNull(scroll);Assert.assertEquals(1f,mark.getScaleX(),.001f);
      capture(a,name+"-top");
      a.data.reduceMotion=false;
      scroll.scrollTo(0,Math.round(a.dp(48)));v.getViewTreeObserver().dispatchOnPreDraw();
      Assert.assertTrue(mark.getScaleX()<1&&mark.getScaleX()>.14f);
      float midway=mark.getScaleX();
      scroll.scrollTo(0,a.dp(180));v.getViewTreeObserver().dispatchOnPreDraw();
      Assert.assertTrue(mark.getScaleX()<midway);
      capture(a,name+"-collapsed");
      a.data.reduceMotion=true;
    } else {
      Assert.assertNotNull(tag(v,"adaptive-home-game-actions"));
      Assert.assertNull(text(tag(v,"adaptive-home-game-actions"),"Saved games"));
      Assert.assertNull(text(tag(v,"adaptive-home-station"),"Recent games"));
      Assert.assertNotNull(tag(v,"adaptive-home-library"));
      capture(a,name+"-wide");
    }
    a.data.players.add(new GrimoireData.Player("Ada","chef","chef",false));a.showHome();v=root(a);
    Assert.assertNotNull(text(v,"Start New"));
    capture(a,name+"-active");
  }
  @Test public void phone()throws Exception{home("phone",false);}
  @Test @Config(qualifiers="w320dp-h640dp-hdpi") public void small()throws Exception{home("small",false);}
  @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void wide()throws Exception{home("wide",true);}
  @Test public void durationAndAdaptive()throws Exception{
    class Clock implements GameDuration.Clock {long elapsed=1000;int boot=1;public long elapsed(){return elapsed;}public int boot(){return boot;}}
    Clock c=new Clock();GameDuration g=GameDuration.draft().start(c);c.elapsed+=1234567;Assert.assertEquals(1234567,g.millis(c));
    JSONObject saved=g.json(c);Assert.assertTrue(GameDuration.valid(saved));Assert.assertEquals("active",saved.optString("state"));
    c.elapsed+=4567;GameDuration resumed=GameDuration.restore(saved,true,c,false);Assert.assertEquals(1239134,resumed.millis(c));
    c.boot=2;Assert.assertEquals(-1,resumed.millis(c));Assert.assertEquals(-1,GameDuration.restore(saved,true,c,false).millis(c));
    GameDuration portable=GameDuration.restore(saved,true,c,true);Assert.assertEquals(1234567,portable.millis(c));
    Assert.assertEquals("1h 2m",GameDuration.label(3720000));
    for(float d:new float[]{1,1.5f,2.625f})for(int w:new int[]{320,411,600,720,840,1000})for(int h:new int[]{360,480,640,820}){
      int px=Math.round(w*d),py=Math.round(h*d);
      for(Rect gap:new Rect[]{null,new Rect(px/2-1,0,px/2+1,py),new Rect(0,py/2-1,px,py/2+1),new Rect(0,0,0,py)}){
        for(boolean span:new boolean[]{false,true})for(boolean home:new boolean[]{false,true}){
          AdaptiveWindow a=AdaptiveWindow.geometry(px,py,d,gap,span,home);
          Assert.assertTrue(a.widthPx>0&&a.heightPx>0);
          Rect safe=a.safeBounds();Assert.assertTrue(safe.width()==a.widthPx&&safe.height()==a.heightPx);
          String topology=a.topology();Assert.assertNotNull(topology);safe.setEmpty();Assert.assertFalse(a.safeBounds().isEmpty());
          if(a.separatingHinge()!=null){Rect fold=a.separatingHinge();fold.setEmpty();Assert.assertFalse(a.separatingHinge().isEmpty());}
        }
      }
    }
  }
}

