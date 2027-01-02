package com.pocketgrimoire.v2.nativeapp;

import android.os.Looper;
import android.view.*;
import com.nocturne.core.TableLayout;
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
public class InteractionDelayBeta3Spec {
  MainActivity a; GrimoireBoard board; Host host; long down; float x,y;
  static class Host implements GrimoireBoard.Host {
    int taps=0,actions=0,supportTaps=0,reminderActions=0,supportActions=0; String action="";
    public void select(int i){taps++;} public void swap(int a,int b){} public void moveReminder(int a,int b,int c){}
    public void selectReminder(int a,int b){} public void selectSupport(String id){supportTaps++;} public void haptic(){}
    public void radialAction(int seat,String action){actions++;this.action=action;}
    public void radialReminderAction(int owner,int index,String action){reminderActions++;this.action=action;}
    public void radialSupportAction(String id,String action){supportActions++;this.action=action;}
  }
  void idle(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
  void layout(){View root=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);idle(100);}
  @Before public void init(){var c=RuntimeEnvironment.getApplication();for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","nocturne_player_radial","nocturne_interactions"))c.getSharedPreferences(key,0).edit().clear().commit();c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.resetGame();a.data.reduceMotion=true;for(String id:List.of("washerwoman","chef","monk","poisoner","imp"))a.data.players.add(new GrimoireData.Player(id,id,id,a.data.role(id).evil()));host=new Host();board=new GrimoireBoard(a,a.data,host);a.setContentView(board);layout();float[] center=board.publicSeatCenters()[0];x=center[0]*board.getWidth();y=center[1]*board.getHeight();}
  void event(int type,float px,float py){int[] loc=new int[2];board.getLocationOnScreen(loc);long now=android.os.SystemClock.uptimeMillis();if(type==MotionEvent.ACTION_DOWN)down=now;MotionEvent e=MotionEvent.obtain(down,now,type,px+loc[0],py+loc[1],0);e.offsetLocation(-loc[0],-loc[1]);board.dispatchTouchEvent(e);e.recycle();}
  void press(){event(MotionEvent.ACTION_DOWN,x,y);}
  PlayerRadialMenu.Plan plan(){return PlayerRadialMenu.INSTANCE.plan(board.getWidth(),board.getHeight(),a.getResources().getDisplayMetrics().density,x,y,board.actualTokenDiameterPx()*.56f,PlayerRadialMenu.INSTANCE.actions(a,a.data,a.data.players.get(0)));}
  @Test public void fastHoldPolicyAndDeviceAccessibility(){
    for(int device:new int[]{250,400,500,1000,1500}){
      Assert.assertEquals(250L,InteractionPreferences.resolveHoldTimeout(false,-1,device));
      Assert.assertEquals(100L,InteractionPreferences.resolveHoldTimeout(true,-1,device));
      Assert.assertEquals(50L,InteractionPreferences.resolveHoldTimeout(true,50,device));
      Assert.assertEquals(1000L,InteractionPreferences.resolveHoldTimeout(true,1500,device));
      Assert.assertEquals(device,InteractionPreferences.resolveHoldTimeout(true,0,device));
      Assert.assertEquals(device,InteractionPreferences.resolveHoldTimeout(false,0,device));
      Assert.assertEquals(350L,InteractionPreferences.resolveHoldTimeout(true,350,device));
    }
    InteractionPreferences.setHoldOverride(a,true,350);
    InteractionPreferences.setHoldOverride(a,false,750);
    Assert.assertEquals(350L,PlayerRadialMenu.INSTANCE.holdDelay(a));
    Assert.assertEquals(750L,InteractionPreferences.holdTimeout(a,false));
    Assert.assertEquals(350,InteractionPreferences.holdOverride(a.getApplicationContext(),true));
    InteractionPreferences.setHoldOverride(a,true,0);
    Assert.assertEquals(ViewConfiguration.getLongPressTimeout(),PlayerRadialMenu.INSTANCE.holdDelay(a));
    InteractionPreferences.reset(a);
    Assert.assertEquals(-1,InteractionPreferences.holdOverride(a,true));
    Assert.assertEquals(-1,InteractionPreferences.holdOverride(a,false));
  }
  @Test public void settingsHoldChoicesDriveActualAddMenu(){
    a.currentHomeTab=0;a.showHome();a.navigateHomeTab(4);layout();a.settingsHub.gotoPage("grimoire",1);layout();
    View page=a.settingsHub.page;
    var radial=(android.widget.EditText)page.findViewWithTag("interaction-delay-radial-value");
    var addHold=(android.widget.EditText)page.findViewWithTag("interaction-delay-add-hold-value");
    var radialSlider=(android.widget.SeekBar)page.findViewWithTag("interaction-delay-radial-slider");
    var addSlider=(android.widget.SeekBar)page.findViewWithTag("interaction-delay-add-hold-slider");
    var doubleField=(android.widget.EditText)page.findViewWithTag("interaction-delay-add-double-value");
    var doubleSlider=(android.widget.SeekBar)page.findViewWithTag("interaction-delay-add-double-slider");
    Assert.assertNotNull(radial);Assert.assertNotNull(addHold);Assert.assertNotNull(doubleField);
    Assert.assertNotNull(radialSlider);Assert.assertNotNull(addSlider);Assert.assertNotNull(doubleSlider);
    Assert.assertEquals("100",radial.getText().toString());Assert.assertEquals("250",addHold.getText().toString());
    Assert.assertEquals(950,radialSlider.getMax());Assert.assertEquals(950,addSlider.getMax());Assert.assertEquals(950,doubleSlider.getMax());
    Assert.assertEquals(50,radialSlider.getProgress());Assert.assertEquals(200,addSlider.getProgress());
    radial.setText("350");Assert.assertEquals(300,radialSlider.getProgress());Assert.assertEquals(350,InteractionPreferences.holdOverride(a,true));
    doubleField.setText("50");Assert.assertEquals(0,doubleSlider.getProgress());Assert.assertEquals(50,InteractionPreferences.doubleTapTimeout(a));
    // Out-of-range text is committed only when the user submits it.
    radial.setText("1200");radial.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
    Assert.assertEquals("1000",radial.getText().toString());Assert.assertEquals(950,radialSlider.getProgress());Assert.assertEquals(1000,InteractionPreferences.holdOverride(a,true));
    radial.setText("350");
    addHold.setText("150");Assert.assertEquals(100,addSlider.getProgress());Assert.assertEquals(150,InteractionPreferences.holdOverride(a,false));
    // Real seekbar keyboard event produces a native user progress change.
    addSlider.requestFocus();addSlider.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT,new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT));
    Assert.assertEquals(160,InteractionPreferences.holdTimeout(a,false));Assert.assertEquals("160",addHold.getText().toString());
    addHold.setText("150");
    // Fresh activity proves the preferences survive remount; the original
    // fixture temporarily replaced its Activity content with an isolated board.
    a.finish();a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.showBoard();layout();
    Assert.assertEquals(150L,InteractionPreferences.holdTimeout(a,false));
    View add=a.root.findViewWithTag("dock-add");Assert.assertNotNull(add);
    Assert.assertTrue("Live dock laid out",add.isAttachedToWindow()&&add.getWidth()>0&&add.getHeight()>0);
    Assert.assertNotNull(a.boardFrame);Assert.assertFalse(a.addPanelActive());
    float px=add.getWidth()/2f,py=add.getHeight()/2f;long t=android.os.SystemClock.uptimeMillis();
    MotionEvent e=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,px,py,0);
    try{Assert.assertTrue(add.dispatchTouchEvent(e));}finally{e.recycle();}
    idle(120);Assert.assertNull(a.addStrip);idle(40);Assert.assertNotNull("Add opens at the saved 150ms delay",a.addStrip);
    e=MotionEvent.obtain(t,android.os.SystemClock.uptimeMillis(),MotionEvent.ACTION_CANCEL,px,py,0);
    try{Assert.assertTrue(add.dispatchTouchEvent(e));}finally{e.recycle();}
    Assert.assertNull(a.addStrip);
  }
}
