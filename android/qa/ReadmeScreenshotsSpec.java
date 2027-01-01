package com.pocketgrimoire.v2.nativeapp;
import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Repeatable public README captures from this release's actual native views. No live user game data. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-port-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class ReadmeScreenshotsSpec {
 MainActivity launch(){Context c=RuntimeEnvironment.getApplication();for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","character-viewer","towns-grim-link","towns-friend-connection"))c.getSharedPreferences(key,0).edit().clear().commit();new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.uiScale=100;a.data.theme="dark";a.applyTheme();a.currentHomeTab=0;a.showHome();return a;}
 void settle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));}
 void measure(View v,int w,int h){for(int n=0;n<3;n++){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();settle();}}
 View layout(MainActivity a){View v=a.getWindow().getDecorView();measure(v,a.getResources().getDisplayMetrics().widthPixels,a.getResources().getDisplayMetrics().heightPixels);return v;}
 boolean logosSettled(View view){
   if(view instanceof AsyncCatalogueLogo logo&&view.isShown()&&view.getLocalVisibleRect(new Rect())&&(!logo.isReady()||logo.isFallback()))return false;
   if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)if(!logosSettled(group.getChildAt(i)))return false;
   return true;
 }
 void snap(MainActivity a,String filename)throws Exception{
   View v=layout(a);for(int i=0;i<100&&!logosSettled(v);i++){Thread.sleep(50);v=layout(a);}Assert.assertTrue("Settled visible native script artwork: "+filename,logosSettled(v));Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(b);v.draw(canvas);
   Dialog d=a.sheet;if(d!=null&&d.isShowing()){View content=d.getWindow().getDecorView();WindowManager.LayoutParams p=d.getWindow().getAttributes();int w=p.width>0?Math.min(p.width,v.getWidth()):v.getWidth(),h=p.height>0?Math.min(p.height,v.getHeight()):v.getHeight();measure(content,w,h);Paint dim=new Paint();dim.setColor(Color.BLACK);dim.setAlpha(Math.round(p.dimAmount*255));canvas.drawRect(0,0,v.getWidth(),v.getHeight(),dim);canvas.save();canvas.translate((v.getWidth()-w)/2f,(p.gravity&Gravity.BOTTOM)==Gravity.BOTTOM?v.getHeight()-h:(v.getHeight()-h)/2f);content.draw(canvas);canvas.restore();}
   File out=new File(System.getProperty("probe.output"),filename+".png");try(FileOutputStream f=new FileOutputStream(out)){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();
 }
 View textOrDesc(View v,String name){if(name.equals(v.getContentDescription())||v instanceof TextView t&&name.equals(t.getText().toString()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=textOrDesc(g.getChildAt(i),name);if(r!=null)return r;}return null;}
 void game(MainActivity a){a.data.resetGame();List<String> roles=List.of("chef","imp","empath","washerwoman","monk","spy","mayor");for(String id:roles)a.data.players.add(new GrimoireData.Player("Guest "+(a.data.players.size()+1),id,id,false));a.data.save();a.showBoard();layout(a);}
 @Test public void phones()throws Exception{
   MainActivity a=launch();snap(a,"phone-home");a.currentHomeTab=6;a.showHome();snap(a,"phone-glossary");
   CharacterPanel.show(a,a.data.official.get("fortuneteller"));layout(a);Assert.assertNotNull(a.sheet);View decor=a.sheet.getWindow().getDecorView();WindowManager.LayoutParams sp=a.sheet.getWindow().getAttributes();measure(decor,sp.width>0?sp.width:a.root.getWidth(),sp.height>0?sp.height:a.root.getHeight());View token=textOrDesc(decor,"Token");Assert.assertNotNull(token);token.performClick();settle();snap(a,"token-reference");a.closeSheet();
   a.navigateHomeTab(4);layout(a);a.settingsHub.gotoPage("appearance",1);snap(a,"phone-appearance");
   game(a);snap(a,"phone-grimoire-dark");a.data.theme="light";a.data.surfaceTexture="paper";a.data.textureIntensity=30;a.applyTheme();a.showBoard();snap(a,"phone-grimoire-parchment");a.finish();
 }
 @Test @Config(qualifiers="w960dp-h600dp-land-xhdpi") public void landscape()throws Exception{
   MainActivity a=launch();game(a);snap(a,"tablet-board");a.currentHomeTab=1;a.scriptsSaved=true;a.showHome();layout(a);AdaptiveCataloguePane pane=AdaptiveCataloguePane.active(a);Assert.assertNotNull(pane);JSONArray script=ScriptTools.officialScript(a.data,"tb");JSONObject item=new JSONObject().put("name","Trouble Brewing").put("author","The Pandemonium Institute");ScriptTools.detail(a,a.data,item,script,"tb",x->{},x->{},()->{},()->{},pane);snap(a,"tablet-scripts");a.currentHomeTab=5;a.showHome();snap(a,"towns");a.finish();
 }
 @Test @Config(qualifiers="w800dp-h1200dp-port-xhdpi") public void portraitTablet()throws Exception{MainActivity a=launch();game(a);snap(a,"tablet-portrait");a.finish();}
}
