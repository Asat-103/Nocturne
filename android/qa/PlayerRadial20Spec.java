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
public class PlayerRadial20Spec {
  MainActivity a; GrimoireBoard board; Host host; long down; float x,y;
  static class Host implements GrimoireBoard.Host {
    int taps=0,actions=0; String action="";
    public void select(int i){taps++;} public void swap(int a,int b){} public void moveReminder(int a,int b,int c){}
    public void selectReminder(int a,int b){} public void selectSupport(String id){} public void haptic(){}
    public void radialAction(int seat,String action){actions++;this.action=action;}
  }
  void idle(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
  void layout(){View root=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);idle(100);}
  @Before public void init(){var c=RuntimeEnvironment.getApplication();for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","nocturne_player_radial"))c.getSharedPreferences(key,0).edit().clear().commit();c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.resetGame();a.data.reduceMotion=true;for(String id:List.of("washerwoman","chef","monk","poisoner","imp"))a.data.players.add(new GrimoireData.Player(id,id,id,a.data.role(id).evil()));host=new Host();board=new GrimoireBoard(a,a.data,host);a.setContentView(board);layout();float[] center=board.publicSeatCenters()[0];x=center[0]*board.getWidth();y=center[1]*board.getHeight();}
  void event(int type,float px,float py){int[] loc=new int[2];board.getLocationOnScreen(loc);long now=android.os.SystemClock.uptimeMillis();if(type==MotionEvent.ACTION_DOWN)down=now;MotionEvent e=MotionEvent.obtain(down,now,type,px+loc[0],py+loc[1],0);e.offsetLocation(-loc[0],-loc[1]);board.dispatchTouchEvent(e);e.recycle();}
  void press(){event(MotionEvent.ACTION_DOWN,x,y);}
  PlayerRadialMenu.Plan plan(){return PlayerRadialMenu.INSTANCE.plan(board.getWidth(),board.getHeight(),a.getResources().getDisplayMetrics().density,x,y,PlayerRadialMenu.INSTANCE.actions(a,a.data,a.data.players.get(0)));}
  @Test public void quickTapAndMoveAndCancelledHold(){press();idle(200);event(MotionEvent.ACTION_UP,x,y);Assert.assertEquals(1,host.taps);press();event(MotionEvent.ACTION_MOVE,x+70,y+65);idle(1300);event(MotionEvent.ACTION_UP,x+70,y+65);Assert.assertEquals(0,host.actions);layout();float[] center=board.publicSeatCenters()[0];x=center[0]*board.getWidth();y=center[1]*board.getHeight();press();idle(1100);event(MotionEvent.ACTION_CANCEL,x,y);event(MotionEvent.ACTION_UP,x,y);Assert.assertEquals(0,host.actions);}
  @Test public void deliberateSelectionAndNoActionOnStationaryRelease(){press();idle(1150);event(MotionEvent.ACTION_UP,x,y);Assert.assertEquals(0,host.actions);Assert.assertEquals(0,host.taps);var plan=plan();Assert.assertNotNull(plan);var first=plan.getTargets().get(0);press();idle(1100);event(MotionEvent.ACTION_MOVE,first.getX(),first.getY());idle(10);event(MotionEvent.ACTION_UP,first.getX(),first.getY());Assert.assertEquals(1,host.actions);Assert.assertEquals("shroud",host.action);}
  @Test public void settingsAndGeometry(){var actions=PlayerRadialMenu.INSTANCE.actions(a,a.data,a.data.players.get(0));Assert.assertTrue(actions.stream().anyMatch(v->v.getKey().startsWith("reminder:")));float d=1;for(float[] size:new float[][]{{300,500},{500,300},{900,600},{600,900}})for(float[] point:new float[][]{{20,20},{size[0]-20,20},{20,size[1]-20},{size[0]-20,size[1]-20},{size[0]/2,size[1]/2}}){var p=PlayerRadialMenu.INSTANCE.plan(size[0],size[1],d,point[0],point[1],actions);Assert.assertNotNull(p);Assert.assertEquals(-1,p.hit(point[0],point[1]));for(var t:p.getTargets()){Assert.assertTrue(t.getX()-t.getRadius()>=0&&t.getX()+t.getRadius()<=size[0]);Assert.assertTrue(t.getY()-t.getRadius()>=0&&t.getY()+t.getRadius()<=size[1]);}}a.getSharedPreferences("nocturne_player_radial",0).edit().putBoolean("enabled",false).commit();Assert.assertTrue(PlayerRadialMenu.INSTANCE.actions(a,a.data,a.data.players.get(0)).isEmpty());}
  @Test public void denseTablePositionsStayBounded(){TableLayout table=new TableLayout();for(String mode:List.of("circle","horseshoe"))for(int[] size:new int[][]{{360,680},{680,360},{720,1050},{1100,720}})for(int n=5;n<=20;n++){table.measureBoardCustomized(size[0],size[1],5,1,n,mode,100,true,true,0,100,100,100);float prior=table.face();for(int i=0;i<n;i++){Assert.assertTrue(table.x(i)>=table.seatWidth()*.5f&&table.x(i)<=size[0]-table.seatWidth()*.5f);Assert.assertTrue(table.y(i)>=table.seatHeight()*.5f&&table.y(i)<=size[1]-table.seatHeight()*.5f);for(int j=0;j<i;j++)Assert.assertTrue(Math.hypot(table.x(i)-table.x(j),table.y(i)-table.y(j))>=prior*.88f);} }}
  @Test public void seatInsertionAndRemovalPreserveIdentityAndReminders(){
    var initial=a.data.players.get(0);var next=a.data.players.get(1);String firstUid=initial.uid;
    a.data.arrangeFirst=1;var r=new GrimoireData.Reminder("Kept",initial.roleId,0xffd9c89b);r.x=.7f;r.y=.4f;initial.reminders.add(r);
    var loose=new GrimoireData.Reminder("Loose","",0xffd9c89b);loose.x=.33f;loose.y=.44f;a.data.orphan.add(loose);
    a.board=board;var traveller=new GrimoireData.Player("Traveller","bureaucrat","bureaucrat",false);
    SeatRosterEditor.INSTANCE.insert(a,1,traveller);Assert.assertEquals(firstUid,a.data.players.get(0).uid);Assert.assertSame(traveller,a.data.players.get(1));Assert.assertSame(next,a.data.players.get(2));Assert.assertEquals(2,a.data.arrangeFirst);Assert.assertSame(r,initial.reminders.get(0));Assert.assertEquals(.33f,loose.x,.0001f);
    SeatRosterEditor.INSTANCE.remove(a,1);Assert.assertEquals(firstUid,a.data.players.get(0).uid);Assert.assertSame(next,a.data.players.get(1));Assert.assertEquals(1,a.data.arrangeFirst);Assert.assertSame(r,initial.reminders.get(0));Assert.assertTrue(a.data.undoBoard());Assert.assertEquals(6,a.data.players.size());
  }
  @After public void finish(){a.finish();}
}
