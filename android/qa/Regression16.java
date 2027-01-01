package com.pocketgrimoire.v2.nativeapp;
import android.app.*;import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;import java.time.Duration;import java.util.*;import java.io.*;import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class Regression16 {
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));}
 Dialog dialog(MainActivity a){Dialog d=org.robolectric.shadows.ShadowDialog.getLatestDialog();return d!=null&&d.isShowing()?d:null;}
 MainActivity app(String mode,int scale){MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.theme=mode;a.data.uiScale=scale;a.applyTheme();return a;}
 Context ctx(){return RuntimeEnvironment.getApplication();}
 void clear(){for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))ctx().getSharedPreferences(k,0).edit().clear().commit();}
 MainActivity launch(String mode,int scale){clear();new GrimoireData(ctx());ctx().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();MainActivity a=app(mode,scale);a.data.reduceMotion=true;return a;}
 View surf(MainActivity a){Dialog d=dialog(a);View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;if(d!=null){WindowManager.LayoutParams par=d.getWindow().getAttributes();if(par.width>0)w=par.width;if(par.height>0)h=par.height;}v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();return v;}
 void snap(MainActivity a,String name)throws Exception{View v=surf(a);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File dir=new File(System.getProperty("probe.output"));dir.mkdirs();try(FileOutputStream os=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,os);}b.recycle();}
 View find(View v,String d){if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith(d))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=find(g.getChildAt(i),d);if(r!=null)return r;}return null;}
 void shot(MainActivity a,String name)throws Exception{surf(a);surf(a);snap(a,name);}
 void run(String prefix,int scale,String mode)throws Exception{
 MainActivity a=launch(mode,scale);
 for(int i:new int[]{0,6,3,5,4,2}){a.currentHomeTab=i;a.showHome();shot(a,prefix+i);}
 a.currentHomeTab=6;a.showHome();CharacterPanel.show(a,a.data.official.get("fortuneteller"));shot(a,prefix+"role");
 View tab=find(surf(a),"Token");Assert.assertNotNull(tab);if(tab!=null){tab.performClick();shot(a,prefix+"token");}
 a.closeSheet();a.showSetup(0);shot(a,prefix+"setup");
 a.data.resetGame();for(String id:new String[]{"chef","imp","empath","washerwoman","monk","spy","mayor"})a.data.players.add(new GrimoireData.Player(id,id,id,false));
 a.showBoard();shot(a,prefix+"board");a.reference();shot(a,prefix+"script");a.closeSheet();a.openPlayer(0);shot(a,prefix+"player");View rotate=find(surf(a),"Rotate 90");Assert.assertNotNull(rotate);for(int j=1;j<=4;j++){rotate.performClick();Assert.assertEquals(j*90%360,a.data.players.get(0).rotation);}
 }
 @Test @Config(qualifiers="w320dp-h640dp-hdpi") public void small()throws Exception{run("s",140,"dark");}
 @Test @Config(qualifiers="w640dp-h360dp-land-hdpi") public void land()throws Exception{run("l",125,"light");}
 @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void wide()throws Exception{run("w",100,"dark");}
 @Test public void normal()throws Exception{run("n",100,"light");}
}
