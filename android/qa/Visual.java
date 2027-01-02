package com.pocketgrimoire.v2.nativeapp;
import android.app.*;import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;import java.time.Duration;import java.util.*;import java.io.*;import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class Visual {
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
 View byText(View v,String text){
  if(v instanceof TextView t&&t.getText().toString().startsWith(text))return v;
  if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View hit=byText(g.getChildAt(i),text);if(hit!=null)return hit;}return null;
 }
 void run(String prefix,int scale,String mode)throws Exception{
  MainActivity a=launch(mode,scale);a.currentHomeTab=6;a.showHome();surf(a);
  byText(surf(a),"Make Script").performClick();shot(a,prefix+"create");
  a.data.reduceMotion=false;
  checkBack(a,a.glossaryPage.body,prefix+"glide");
  a.onBackPressed();surf(a);Assert.assertFalse(a.glossaryPage.creating());
  a.currentHomeTab=4;a.showHome();surf(a);a.settingsHub.gotoPage("appearance",1);surf(a);
  a.settingsHub.gotoPage("appearance/colours",1);surf(a);checkBack(a,a.settingsHub.scroller(),prefix+"settingsBack");
  a.onBackPressed();Assert.assertEquals("appearance",a.settingsRoute);a.data.reduceMotion=true;
  a.currentHomeTab=0;a.showHome();ScriptTools.share(a,a.data,a.data.publicScript);
  shot(a,prefix+"share");
  View options=find(surf(a),"Customize Export Options"),copy=find(surf(a),"Copy JSON"),json=find(surf(a),"Share JSON file"),pdf=find(surf(a),"Share PDF"),tool=find(surf(a),"Open Official Script Tool");
  Assert.assertNotNull(options);Assert.assertNotNull(copy);Assert.assertNotNull(json);Assert.assertNotNull(pdf);Assert.assertNotNull(tool);
  for(View action:new View[]{copy,json,pdf}){Rect r=new Rect();Assert.assertTrue(action.getGlobalVisibleRect(r)&&r.height()==action.getHeight()&&r.width()==action.getWidth());}
  Assert.assertTrue(pdf.getWidth()>copy.getWidth()&&copy.getWidth()==json.getWidth());
  View group=surf(a).findViewWithTag("share-json-group"),divider=surf(a).findViewWithTag("share-json-divider");
  Assert.assertNotNull(group);Assert.assertNotNull(divider);Assert.assertSame(group,copy.getParent());Assert.assertSame(group,json.getParent());Assert.assertSame(group,divider.getParent());
  options.performClick();shot(a,prefix+"expand");options.performClick();shot(a,prefix+"direct");
  a.closeSheet();a.data.resetGame();
  for(String id:new String[]{"chef","imp","empath","washerwoman","monk","spy","mayor"})a.data.players.add(new GrimoireData.Player(id,id,id,false));
  a.uiPersonalization.setAutomaticTokenScale(false);a.showBoard();int prev=0;
  for(int scaleValue:new int[]{60,100,120,140}){
   a.data.tokenSize=scaleValue;a.board.requestLayout();shot(a,prefix+scaleValue);
   int size=((ViewGroup)a.board.getChildAt(0)).getChildAt(0).getWidth();
   System.out.println(prefix+" "+scaleValue+"% "+size);
   Assert.assertTrue(size>prev);prev=size;
   for(int k=0;k<7;k++){View v=a.board.getChildAt(k);Assert.assertTrue(v.getLeft()>=0&&v.getTop()>=0&&v.getRight()<=a.board.getWidth()&&v.getBottom()<=a.board.getHeight());}
  }
  a.openPlayer(0);a.toast("Saved changes");shot(a,prefix+"toast");
 }
 void checkBack(MainActivity a,View target,String label)throws Exception{
  android.window.OnBackAnimationCallback cb=(android.window.OnBackAnimationCallback)a.registerBack(a.getWindow(),()->target,()->false,a::onBackPressed);
  cb.onBackStarted(new android.window.BackEvent(0,100,0,0));cb.onBackProgressed(new android.window.BackEvent(110,100,.55f,0));
  shot(a,label);cb.onBackCancelled();idle();a.getWindow().getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(cb);
 }
 @Test public void unsavedArtwork()throws Exception{
  MainActivity a=launch("dark",100);
  java.lang.reflect.Field shared=HomebrewArtCache.class.getDeclaredField("shared");shared.setAccessible(true);
  Object old=shared.get(null);
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  Bitmap b=Bitmap.createBitmap(50,50,Bitmap.Config.ARGB_8888);b.eraseColor(Color.CYAN);b.compress(Bitmap.CompressFormat.PNG,100,bytes);
  java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
  HomebrewArtCache fake=new HomebrewArtCache(new File(a.getCacheDir(),"homebrew-art-v1"),u->{calls.incrementAndGet();return bytes.toByteArray();});shared.set(null,fake);
  try{
   String url=HomebrewIndex.ORIGIN+"/assets/art/fixture"+System.nanoTime()+".png";
   JSONObject raw=new JSONObject().put("id","unlisted").put("name","Unlisted").put("ability","Test").put("team","townsfolk").put("image",new JSONArray().put(url+"?v=2"));
   GrimoireData.Role role=new GrimoireData.Role(raw);
   ImageView img=new ImageView(a);CharacterPanel.bindArt(a,role,img,96);
   ImageView recycled=new ImageView(a);RoleArtwork.bind(recycled,a.data,raw);RoleArtwork.bind(recycled,a.data,new JSONObject());recycled.setImageResource(android.R.drawable.ic_delete);Object replacement=recycled.getDrawable();
   ScriptTools.RoleLine line=new ScriptTools.RoleLine(role.id,role.name,role.team,role.ability,raw);
   ViewGroup row=(ViewGroup)ScriptTools.overviewRole(a,line,true);
   for(int n=0;n<100&&!(img.getDrawable() instanceof android.graphics.drawable.BitmapDrawable);n++){Thread.sleep(15);idle();}
   idle();idle();
   Assert.assertNotNull(fake.hit(url));Assert.assertEquals(1,calls.get());
   Assert.assertSame(replacement,recycled.getDrawable());
   Assert.assertEquals(Color.CYAN,((android.graphics.drawable.BitmapDrawable)img.getDrawable()).getBitmap().getPixel(2,2));
   android.graphics.drawable.Drawable rowArtwork=((ImageView)row.getChildAt(0)).getDrawable();
   Assert.assertTrue(rowArtwork instanceof android.graphics.drawable.BitmapDrawable);
   Bitmap rowBitmap=((android.graphics.drawable.BitmapDrawable)rowArtwork).getBitmap();
   Assert.assertNotNull("Script overview contains actual artwork",rowBitmap);
   Assert.assertEquals(Color.CYAN,rowBitmap.getPixel(rowBitmap.getWidth()/2,rowBitmap.getHeight()/2));
   Assert.assertNotNull(a.data.roleArtAt(role,"good",50));
   Assert.assertEquals("",HomebrewCatalog.artCacheKey(new JSONObject().put("image","https://untrusted.invalid/x.png")));
  }finally{shared.set(null,old);}
 }
 @Test @Config(qualifiers="w320dp-h640dp-hdpi") public void small()throws Exception{run("s",140,"dark");}
 @Test @Config(qualifiers="w640dp-h360dp-land-hdpi") public void land()throws Exception{run("l",125,"light");}
 @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void wide()throws Exception{run("w",100,"dark");}
 @Test public void normal()throws Exception{run("n",100,"light");}
}
