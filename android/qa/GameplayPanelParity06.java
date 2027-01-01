package com.pocketgrimoire.v2.nativeapp;
import android.app.Dialog;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import java.util.*;
import java.security.MessageDigest;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class GameplayPanelParity06 {
 private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));}
 private View layout(MainActivity a,boolean modal){Dialog d=modal&&a.sheet!=null&&a.sheet.isShowing()?a.sheet:null;View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;if(d!=null){WindowManager.LayoutParams z=d.getWindow().getAttributes();if(z.width>0)w=z.width;if(z.height>0)h=z.height;}v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();return v;}
 private View byDesc(View v,String key){if(key.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=byDesc(g.getChildAt(i),key);if(r!=null)return r;}return null;}
 private void hash(View v,String label)throws Exception {Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));int[] pixels=new int[v.getWidth()*v.getHeight()];b.getPixels(pixels,0,v.getWidth(),0,0,v.getWidth(),v.getHeight());MessageDigest d=MessageDigest.getInstance("SHA-256");for(int p:pixels){d.update((byte)(p>>>24));d.update((byte)(p>>>16));d.update((byte)(p>>>8));d.update((byte)p);}b.recycle();System.out.println("PANEL "+label+" "+HexFormat.of().formatHex(d.digest()));}
 private MainActivity start(){for(String p:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))RuntimeEnvironment.getApplication().getSharedPreferences(p,0).edit().clear().commit();new GrimoireData(RuntimeEnvironment.getApplication());RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.theme="dark";a.data.reduceMotion=true;a.applyTheme();a.data.resetGame();for(String id:Arrays.asList("chef","imp","empath","washerwoman","monk","chef","mayor"))a.data.players.add(new GrimoireData.Player(id,id,id,false));a.showBoard();layout(a,false);layout(a,false);return a;}
 @Test public void stateAndPlayer()throws Exception{
  MainActivity a=start();GrimoireData.Player p=a.data.players.get(0),q=a.data.players.get(5);JSONObject j=new JSONObject();GrimoireData.put(j,"chef","completed");
  Assert.assertTrue(MainActivity.nightSeatComplete(j,"chef",p));Assert.assertTrue(MainActivity.nightSeatComplete(j,"chef",q));
  MainActivity.setNightSeats(j,"chef",List.of(p,q),List.of(p),false);
  Assert.assertFalse(MainActivity.nightSeatComplete(j,"chef",p));Assert.assertTrue(MainActivity.nightSeatComplete(j,"chef",q));
  MainActivity.setNightSeats(j,"chef",List.of(p,q),List.of(p),true);Assert.assertTrue(MainActivity.nightGroupComplete(j,"chef",List.of(p,q)));
  Assert.assertEquals("Text bold",MainActivity.nightInstruction("Text *bold*",a.data.role("chef")));
  a.openPlayer(0);View panel=layout(a,true);panel=layout(a,true);hash(panel,"player-initial");View dead=byDesc(panel,"Shroud player");Assert.assertNotNull(dead);dead.performClick();panel=layout(a,true);Assert.assertTrue(p.dead&&p.ghost);hash(panel,"player-shrouded");
  View ghost=byDesc(panel,"Use ghost vote");Assert.assertNotNull(ghost);ghost.performClick();panel=layout(a,true);Assert.assertFalse(p.ghost);hash(panel,"player-vote-used");
  View alignment=byDesc(panel,"Alignment: good");Assert.assertNotNull(alignment);alignment.performClick();panel=layout(a,true);Assert.assertEquals("evil",p.alignment);hash(panel,"player-evil");
  a.closeSheet();layout(a,false);a.openNight();View root=layout(a,false);root=layout(a,false);Assert.assertNotNull(root.findViewWithTag("night-bottom-controls"));hash(root,"night-first");View phase=root.findViewWithTag("night-phase-toggle");Assert.assertNotNull(phase);
  a.nightReferenceFirst=false;a.renderNightDrawer(false);root=layout(a,false);root=layout(a,false);hash(root,"night-other");a.finish();
 }
}
