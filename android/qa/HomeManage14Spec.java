package com.pocketgrimoire.v2.nativeapp;
import android.app.Dialog;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import java.util.List;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-port-hdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HomeManage14Spec {
 MainActivity a;
 @Before public void begin(){
  for(String pref:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
    RuntimeEnvironment.getApplication().getSharedPreferences(pref,0).edit().clear().commit();
  RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
  a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.currentHomeTab=0;a.showHome();layout();
 }
 @After public void finish(){a.finish();}
 void measure(View v,int w,int h){for(int i=0;i<2;i++){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));}}
 void layout(){measure(a.getWindow().getDecorView(),a.getResources().getDisplayMetrics().widthPixels,a.getResources().getDisplayMetrics().heightPixels);}
 View find(View v,String desc){if(desc.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),desc);if(x!=null)return x;}return null;}
 void snap(View v,String name)throws Exception{Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));try(FileOutputStream f=new FileOutputStream(new File(System.getProperty("probe.output"),name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();}
 void flow(String name)throws Exception{
  FrameLayout tile=(FrameLayout)a.root.findViewWithTag("home-manage-scripts");Assert.assertNotNull(tile);Assert.assertEquals("Manage scripts",tile.getContentDescription());Assert.assertTrue(tile.getChildAt(0) instanceof ImageView);Assert.assertNotNull(((ImageView)tile.getChildAt(0)).getDrawable());Assert.assertTrue("restrained management glyph",tile.getChildAt(0).getLayoutParams().width<=a.dp(36));
  snap(a.getWindow().getDecorView(),name+"-home");
  tile.performClick();Assert.assertEquals(0,a.currentHomeTab);Assert.assertTrue(a.hasActiveSheet());
  Dialog d=a.sheet;Assert.assertNotNull(d);View sheet=d.getWindow().getDecorView();WindowManager.LayoutParams p=d.getWindow().getAttributes();measure(sheet,p.width>0?p.width:a.dp(360),p.height>0?p.height:a.dp(650));snap(sheet,name+"-manage");
  View add=find(sheet,"Add script");Assert.assertNotNull(add);Assert.assertTrue(add.performClick());layout();
  Assert.assertEquals(1,a.currentHomeTab);Assert.assertFalse(a.hasActiveSheet());
 }
 @Test public void phoneManageToScripts()throws Exception{flow("alpha14-phone");}
 @Test @Config(qualifiers="w960dp-h600dp-land-mdpi") public void landscapeManageToScripts()throws Exception{flow("alpha14-landscape");}
 @Test @Config(qualifiers="w840dp-h1200dp-port-mdpi") public void portraitManageToScripts()throws Exception{flow("alpha14-portrait");}
}
