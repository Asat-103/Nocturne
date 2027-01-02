package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.Field;
import java.time.Duration;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class TownAppearanceSpec {
 private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350));}
 private MainActivity launch(String theme,int scale,String shape){
  Context c=RuntimeEnvironment.getApplication();
  for(String k:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","towns-grim-link","towns-friend-connection"})c.getSharedPreferences(k,0).edit().clear().commit();
  new GrimoireData(c);
  c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  a.data.theme=theme;a.data.uiScale=scale;a.data.reduceMotion=true;a.data.cornerStyle=shape;a.applyTheme();a.currentHomeTab=TownUi.TAB;a.showHome();idle();return a;
 }
 private View layout(MainActivity a){
  View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,ht=a.getResources().getDisplayMetrics().heightPixels;
  v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(ht,View.MeasureSpec.EXACTLY));v.layout(0,0,w,ht);idle();v.getViewTreeObserver().dispatchOnPreDraw();return v;
 }
 private View text(View root,String want){
  if(root instanceof TextView t&&(want.equals(t.getContentDescription())||want.equals(t.getText().toString().replaceFirst("^[\\uFFFC\\s\\u2009]+",""))))return root;
  if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=text(g.getChildAt(i),want);if(found!=null)return found;}return null;
 }
 private void snap(View v,String name)throws Exception{
  Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File out=new File(System.getProperty("probe.output","out/ui-shots"));out.mkdirs();try(FileOutputStream f=new FileOutputStream(new File(out,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();
 }
 private void town(String theme,int scale,String shape,String shot)throws Exception{
  MainActivity a=launch(theme,scale,shape);View v=layout(a);
  View features=v.findViewWithTag("towns-features");Assert.assertNotNull(features);
  int previous=-1;
  for(int i=0;i<4;i++){ViewGroup cell=features.findViewWithTag("town-feature-"+i);Assert.assertNotNull(cell);Assert.assertTrue(cell.getHeight()>0);View icon=cell.getChildAt(0);TextView label=(TextView)cell.getChildAt(1);Assert.assertTrue(icon instanceof ImageView);Assert.assertTrue("Icon/label unit horizontally centred",Math.abs(icon.getLeft()+icon.getRight()-cell.getWidth())<=a.dp(2)&&Math.abs(label.getLeft()+label.getRight()-cell.getWidth())<=a.dp(2));Assert.assertTrue("Icon sits directly above its label",label.getTop()>=icon.getBottom()&&label.getTop()-icon.getBottom()<=a.dp(3));Assert.assertEquals(Gravity.CENTER,label.getGravity());Assert.assertSame(features.findViewWithTag("town-feature-row-"+i/2),cell.getParent());}
  ViewGroup featureGrid=features.findViewWithTag("town-feature-grid");Assert.assertNotNull(featureGrid.getBackground());
  for(int row=0;row<2;row++){
   ViewGroup left=featureGrid.findViewWithTag("town-feature-"+(row*2)),right=featureGrid.findViewWithTag("town-feature-"+(row*2+1));
   Assert.assertEquals("Balanced feature columns",left.getWidth(),right.getWidth(),1);
   Assert.assertEquals("Same icon baseline despite wrapping",left.getChildAt(0).getTop(),right.getChildAt(0).getTop());
   Assert.assertEquals("Same text baseline despite wrapping",left.getChildAt(1).getTop(),right.getChildAt(1).getTop());
  }
  for(String label:new String[]{"Draw Roles Simultaneously","Share Game Script","Live Town Square Info","No App Needed"})Assert.assertNotNull(text(features,label));
  View start=text(v,"Start Town"),hotspot=text(v,"Start Using Hotspot");Assert.assertNotNull(start);Assert.assertNotNull(hotspot);
  Assert.assertTrue(start.getHeight()>=a.touchSize());Assert.assertTrue(hotspot.getHeight()>=a.touchSize());
  snap(v,shot+"-towns");
  if(!"square".equals(shape)){GradientDrawable rounded=(GradientDrawable)((View)start.getParent()).getBackground();Assert.assertTrue("Joined card visibly rounded",rounded.getCornerRadius()>=a.dp("soft".equals(shape)?6:15));}
  View info=v.findViewWithTag("towns-info");Assert.assertNotNull(info);Assert.assertTrue(info.getWidth()>=a.touchSize());info.performClick();idle();
  Field fld=TownUi.class.getDeclaredField("townInfoPopup");fld.setAccessible(true);PopupWindow popup=(PopupWindow)fld.get(a.townUi);Assert.assertNotNull(popup);Assert.assertTrue(popup.isShowing());Assert.assertNotNull(text(popup.getContentView(),"Host a local game over shared WiFi or a Hotspot; Players scan a QR in their browsers to draw roles, read the script, and follow the live town square. Grimoire stays private."));popup.dismiss();
  Assert.assertNull(fld.get(a.townUi));
 }
 @Test public void portraitDark()throws Exception{town("dark",100,"rounded","phone");}
 @Test @Config(qualifiers="w320dp-h640dp-mdpi") public void narrowLight()throws Exception{town("light",130,"pill","narrow");}
 @Test @Config(qualifiers="w640dp-h360dp-land-mdpi") public void shortLandscape()throws Exception{town("midnight",120,"rounded","landscape");}
 @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void tablet()throws Exception{town("dark",100,"pill","tablet");}
 @Test public void historicalTownArtRemovesOnlyUpperDetachedBranch()throws Exception{
  try(InputStream input=RuntimeEnvironment.getApplication().getAssets().open("historical-ink/town.webp")){
   Bitmap art=BitmapFactory.decodeStream(input);Assert.assertNotNull(art);Assert.assertEquals(565,art.getWidth());Assert.assertEquals(446,art.getHeight());
   int fragment=0,spire=0,village=0;
   for(int y=0;y<60;y++)for(int x=210;x<300;x++)fragment=Math.max(fragment,Color.alpha(art.getPixel(x,y)));
   for(int y=3;y<90;y++)for(int x=365;x<416;x++)spire=Math.max(spire,Color.alpha(art.getPixel(x,y)));
   for(int y=200;y<400;y++)for(int x=260;x<500;x++)village=Math.max(village,Color.alpha(art.getPixel(x,y)));
   Assert.assertEquals("Disconnected upper branch erased",0,fragment);Assert.assertTrue("Spire retained",spire>80);Assert.assertTrue("Village retained",village>160);art.recycle();
  }
 }
 @Test public void cornersPreserveAndCap()throws Exception{
  MainActivity a=launch("dark",100,"rounded");Assert.assertEquals(1f,CornerStyles.factor("rounded"),0);Assert.assertEquals(.4f,CornerStyles.factor("soft"),0);Assert.assertEquals(0f,CornerStyles.factor("square"),0);
  for(String style:CornerStyles.KEYS){a.data.cornerStyle=style;JSONObject state=a.data.fullJson();a.data.load(state);Assert.assertEquals(style,a.data.cornerStyle);AppearanceBackup.validatePrefs(AppearanceBackup.preferences(a.data));}
  a.data.cornerStyle="pill";TextView b=a.pill("Start game",true,()->{});b.layout(0,0,180,54);Drawable d=b.getBackground();d.setBounds(0,0,180,54);GradientDrawable back=(GradientDrawable)((RippleDrawable)d).getDrawable(0);back.setBounds(0,0,180,54);Assert.assertEquals(27f,back.getCornerRadius(),.01f);back.setBounds(0,0,240,80);Assert.assertEquals(40f,back.getCornerRadius(),.01f);
  CornerSurface cs=new CornerSurface();cs.setCornerRadius(300);cs.setBounds(0,0,60,40);Assert.assertEquals(20f,cs.getCornerRadius(),0);cs.setBounds(0,0,120,70);Assert.assertEquals(35f,cs.getCornerRadius(),0);cs.setCornerRadii(new float[]{100,100,100,100,0,0,0,0});cs.setBounds(0,0,40,60);float[] rr=cs.getCornerRadii();Assert.assertTrue(rr[0]+rr[2]<=40f+.001f);Assert.assertEquals(0,rr[4],0);
  a.data.cornerStyle="rounded";a.currentHomeTab=4;a.settingsRoute="appearance/surface";a.showHome();View root=layout(a);SeekBar slider=root.findViewWithTag("corner-style-slider");Assert.assertNotNull(slider);Assert.assertEquals(3,slider.getMax());Assert.assertEquals(2,slider.getProgress());
  int[] where=new int[2];slider.getLocationInWindow(where);float x=slider.getWidth()-slider.getPaddingRight()-1,y=slider.getHeight()/2f;long t=SystemClock.uptimeMillis();slider.dispatchTouchEvent(MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,x,y,0));slider.dispatchTouchEvent(MotionEvent.obtain(t,t+30,MotionEvent.ACTION_UP,x,y,0));idle();Assert.assertEquals("pill",a.data.cornerStyle);Assert.assertEquals("pill",a.data.fullJson().optString("cornerStyle"));View after=layout(a);snap(after,"corner-settings-pill");
 }
}
