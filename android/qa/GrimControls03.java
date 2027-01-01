package com.pocketgrimoire.v2.nativeapp;
import android.app.Dialog;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class GrimControls03 {
 private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));}
 private View layout(MainActivity a,boolean modal){Dialog d=modal&&a.sheet!=null&&a.sheet.isShowing()?a.sheet:null;View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;if(d!=null){WindowManager.LayoutParams z=d.getWindow().getAttributes();if(z.width>0)w=z.width;if(z.height>0)h=z.height;}v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();return v;}
 private void snap(MainActivity a,String key,boolean modal)throws Exception{View v=layout(a,modal);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File f=new File(System.getProperty("probe.output"),key+".png");try(FileOutputStream o=new FileOutputStream(f)){b.compress(Bitmap.CompressFormat.PNG,100,o);}b.recycle();}
 private View byDesc(View v,String key){if(key.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=byDesc(g.getChildAt(i),key);if(r!=null)return r;}return null;}
 private View byText(View v,String key){if(v instanceof TextView t&&t.getText().toString().contains(key))return t;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=byText(g.getChildAt(i),key);if(r!=null)return r;}return null;}
 private int face(MainActivity a){return ((ViewGroup)a.board.getChildAt(0)).getChildAt(0).getWidth();}
 private void flow(String theme,int scale,String key)throws Exception{
  for(String p:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))RuntimeEnvironment.getApplication().getSharedPreferences(p,0).edit().clear().commit();
  new GrimoireData(RuntimeEnvironment.getApplication());
  RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.theme=theme;a.data.uiScale=scale;a.data.reduceMotion=true;a.applyTheme();
  a.data.resetGame();for(String id:Arrays.asList("chef","imp","empath","washerwoman","monk","spy","mayor"))a.data.players.add(new GrimoireData.Player(id,id,id,false));a.data.tokenSize=100;a.uiPersonalization.setAutomaticTokenScale(false);
  a.showBoard();layout(a,false);layout(a,false);Assert.assertNotNull(a.board);
  int original=face(a);Assert.assertTrue(original>0);
  int[] bp=new int[2],dp=new int[2],sp=new int[2];a.board.getLocationOnScreen(bp);a.dockTabs.getLocationOnScreen(dp);a.boardStatus.getLocationOnScreen(sp);
  Assert.assertTrue("board does not intersect status",bp[1]+a.board.getHeight()<=sp[1]+2);
  // A native draw of just the board must leave its outer corner and margin transparent.
  Bitmap b=Bitmap.createBitmap(a.board.getWidth(),a.board.getHeight(),Bitmap.Config.ARGB_8888);a.board.draw(new Canvas(b));Assert.assertEquals(0,Color.alpha(b.getPixel(0,0)));Assert.assertEquals(0,Color.alpha(b.getPixel(b.getWidth()/2,0)));b.recycle();
  snap(a,key+"-board",false);
  View add=a.dockTabs.findViewWithTag("dock-add");Assert.assertNotNull(add);add.performClick();layout(a,false);
  View strip=a.root.findViewWithTag("grimoire-add-strip");Assert.assertNotNull(strip);int[] p=new int[2],q=new int[2];strip.getLocationOnScreen(p);add.getLocationOnScreen(q);
  boolean wide=a.dockTabs.getOrientation()==LinearLayout.VERTICAL;
  if(wide)Assert.assertTrue("add emerges behind side tab",p[0]+strip.getWidth()>q[0]);else Assert.assertTrue("drop-up overlaps add tab",p[1]+strip.getHeight()>q[1]);
  Assert.assertTrue("add remains behind nav",strip.getZ()<a.dockTabs.getZ());snap(a,key+"-add",false);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getDoubleTapTimeout()+50L));add.performClick();layout(a,false);
  a.moreMenu();View panel=layout(a,true);Assert.assertNotNull(byDesc(panel,"Script reference"));Assert.assertNotNull(byText(panel,"Customize grimoire tabs"));View end=byDesc(panel,"End game");Assert.assertTrue(end instanceof ViewGroup);Assert.assertEquals(MainActivity.RED,((TextView)((ViewGroup)end).getChildAt(1)).getCurrentTextColor());
  View disclosure=panel.findViewWithTag("grim-more-arrangement-disclosure");Assert.assertNotNull(disclosure);if(!disclosure.isSelected())disclosure.performClick();panel=layout(a,true);
  SeekBar slider=panel.findViewWithTag("grim-token-scale");Assert.assertNotNull(slider);Assert.assertEquals(14,slider.getMax());
  slider.setProgress(10);Assert.assertEquals(120,a.data.tokenSize);layout(a,false);Assert.assertTrue(face(a)>=original);
  boolean[] prior={a.data.showNames,a.data.showSeats,a.data.showFirst,a.data.showOther};
  for(int i=0;i<4;i++){View toggle=panel.findViewWithTag("grim-display-"+i);Assert.assertNotNull(toggle);toggle.performClick();Assert.assertEquals(!prior[i],toggle.isSelected());}
  Assert.assertEquals(!prior[0],a.data.showNames);Assert.assertEquals(!prior[1],a.data.showSeats);Assert.assertEquals(!prior[2],a.data.showFirst);Assert.assertEquals(!prior[3],a.data.showOther);
  snap(a,key+"-more",true);a.closeSheet();layout(a,false);
  System.out.printf(Locale.ROOT,"%s board %dx%d face %dpx@100%% -> %dpx@120%%%n",key,a.board.getWidth(),a.board.getHeight(),original,face(a));
  a.finish();
 }
 @Test public void normal()throws Exception{flow("dark",100,"phone");}
 @Test @Config(qualifiers="w320dp-h640dp-mdpi") public void small()throws Exception{flow("light",125,"small");}
 @Test @Config(qualifiers="w640dp-h360dp-land-mdpi") public void landscape()throws Exception{flow("dark",100,"landscape");}
 @Test @Config(qualifiers="w1280dp-h900dp-land-mdpi") public void tablet()throws Exception{flow("midnight",100,"tablet");}
}
