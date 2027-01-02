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
  @Test public void quickTapAndMoveAndCancelledHold(){press();idle(60);event(MotionEvent.ACTION_UP,x,y);Assert.assertEquals(1,host.taps);press();event(MotionEvent.ACTION_MOVE,x+70,y+65);idle(1300);event(MotionEvent.ACTION_UP,x+70,y+65);Assert.assertEquals(0,host.actions);layout();float[] center=board.publicSeatCenters()[0];x=center[0]*board.getWidth();y=center[1]*board.getHeight();press();idle(1100);event(MotionEvent.ACTION_CANCEL,x,y);event(MotionEvent.ACTION_UP,x,y);Assert.assertEquals(0,host.actions);}
  @Test public void fastHoldPolicyAndDeviceAccessibility(){
    for(int device:new int[]{250,400,500,1000,1500}){
      Assert.assertEquals(250L,InteractionPreferences.resolveHoldTimeout(false,-1,device));
      Assert.assertEquals(device>500?device:100L,InteractionPreferences.resolveHoldTimeout(true,-1,device));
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
  View findLabel(View v,String label){
    if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith(label))return v;
    if(v instanceof android.widget.TextView t&&t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim().equals(label))return v;
    if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View match=findLabel(g.getChildAt(i),label);if(match!=null)return match;}
    return null;
  }
  void clickLabel(View v){
    Assert.assertNotNull(v);while(!v.isClickable()&&v.getParent() instanceof View p)v=p;
    Assert.assertTrue(v.performClick());idle(250);
  }
  void selectHold(String caption,String choice){
    clickLabel(findLabel(a.settingsHub.page,caption));
    Assert.assertNotNull(a.sheet);View root=a.sheet.getWindow().getDecorView();
    int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
    root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
    root.layout(0,0,w,h);idle(200);
    clickLabel(findLabel(root,choice));layout();
  }
  @Test public void settingsHoldChoicesDriveActualAddMenu(){
    a.currentHomeTab=0;a.showHome();a.navigateHomeTab(4);layout();a.settingsHub.gotoPage("grimoire",1);layout();
    Assert.assertNotNull(findLabel(a.settingsHub.page,"Radial Menu Hold Delay: Default"));
    Assert.assertNotNull(findLabel(a.settingsHub.page,"Add Menu Hold Delay: Default"));
    selectHold("Radial Menu Hold Delay","350 ms");Assert.assertEquals(350,InteractionPreferences.holdOverride(a,true));
    selectHold("Add Menu Hold Delay","150 ms");Assert.assertEquals(150,InteractionPreferences.holdOverride(a,false));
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
  @Test public void configuredDelayChangesLiveWithoutRemount(){
    InteractionPreferences.setHoldOverride(a,true,350);
    press();idle(120);event(MotionEvent.ACTION_UP,x,y);Assert.assertEquals(1,host.taps);
    InteractionPreferences.setHoldOverride(a,true,100);
    press();idle(120);event(MotionEvent.ACTION_UP,x,y);Assert.assertEquals(2,host.taps);
    var target=plan().getTargets().get(0);
    press();idle(105);event(MotionEvent.ACTION_MOVE,target.getX(),target.getY());event(MotionEvent.ACTION_UP,target.getX(),target.getY());
    Assert.assertEquals(1,host.actions);Assert.assertEquals("shroud",host.action);
  }
  @Test public void deliberateSelectionAndNoActionOnStationaryRelease(){long hold=PlayerRadialMenu.INSTANCE.holdDelay(a);press();idle(Math.max(200,hold+25));event(MotionEvent.ACTION_UP,x,y);Assert.assertEquals(0,host.actions);Assert.assertEquals(0,host.taps);var plan=plan();Assert.assertNotNull(plan);var first=plan.getTargets().get(0);press();idle(hold+25);event(MotionEvent.ACTION_MOVE,first.getX(),first.getY());idle(10);event(MotionEvent.ACTION_UP,first.getX(),first.getY());Assert.assertEquals(1,host.actions);Assert.assertEquals("shroud",host.action);}
  @Test public void offCentreHoldAndDirectionalRelease(){
    float near=x+board.actualTokenDiameterPx()*.16f;var p=plan();Assert.assertNotNull(p);
    var first=p.getTargets().get(0);float dx=first.getX()-p.getX(),dy=first.getY()-p.getY();float distance=(float)Math.hypot(dx,dy);
    float px=Float.NaN,py=Float.NaN;double angle=Math.atan2(dy,dx);float unit=a.getResources().getDisplayMetrics().density;
    for(int degrees=-25;degrees<=25&&Float.isNaN(px);degrees+=5)for(float radial=distance-first.getRadius()-12*unit;radial<=distance+first.getRadius()+40*unit;radial+=3*unit){
      double theta=angle+Math.toRadians(degrees);float tx=p.getX()+radial*(float)Math.cos(theta),ty=p.getY()+radial*(float)Math.sin(theta);
      if(tx>=0&&tx<board.getWidth()&&ty>=0&&ty<board.getHeight()&&p.hit(tx,ty)==-1&&p.direction(tx,ty)==0){px=tx;py=ty;break;}
    }
    Assert.assertTrue("A direction beside the button can be selected",Float.isFinite(px));Assert.assertEquals(-1,p.hit(px,py));Assert.assertEquals(0,p.direction(px,py));
    event(MotionEvent.ACTION_DOWN,near,y);idle(1100);event(MotionEvent.ACTION_MOVE,px,py);event(MotionEvent.ACTION_UP,px,py);
    Assert.assertEquals(1,host.actions);Assert.assertEquals("shroud",host.action);
    event(MotionEvent.ACTION_DOWN,near,y);idle(1100);event(MotionEvent.ACTION_MOVE,px,py);event(MotionEvent.ACTION_MOVE,x,y);event(MotionEvent.ACTION_UP,x,y);Assert.assertEquals(1,host.actions);
  }
  @Test public void roleSpecificOptionUsesActualReminderToken(){
    var p=plan();Assert.assertNotNull(p);var chips=PlayerRadialMenu.INSTANCE.reminderChips(a,a.data,p);
    for(int i=0;i<p.getTargets().size();i++){var action=p.getTargets().get(i).getAction();if(action.getKey().startsWith("reminder:")){var chip=chips.get(i);Assert.assertNotNull(chip);Assert.assertEquals(a.data.players.get(0).roleId,chip.reminder.roleId);Assert.assertEquals(action.getLabel(),chip.reminder.text);return;}}
    Assert.fail("Role-specific option missing");
  }
  @Test public void travellerCurvedNameHasBothColorsAndRespectsMonochrome(){
    var role=a.data.role("bureaucrat");Assert.assertNotNull(role);int size=240;
    for(boolean mono:new boolean[]{false,true}){
      a.data.grayscaleIcons=mono;var token=new GrimoireBoard.TokenView(a,a.data,role,"good",false,false,0);
      token.measure(View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY));token.layout(0,0,size,size);
      android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888);token.draw(new android.graphics.Canvas(b));int blue=0,red=0;
      for(int y=(int)(size*.66);y<size;y++)for(int x=0;x<size;x++){
        int color=b.getPixel(x,y),r=android.graphics.Color.red(color),g=android.graphics.Color.green(color),v=android.graphics.Color.blue(color);
        if(x<size/2&&Math.abs(r-0x24)<20&&Math.abs(g-0x5b)<20&&Math.abs(v-0x85)<20)blue++;
        if(x>=size/2&&Math.abs(r-0x98)<20&&Math.abs(g-0x2f)<20&&Math.abs(v-0x3c)<20)red++;
      }
      b.recycle();if(mono){Assert.assertEquals(0,blue);Assert.assertEquals(0,red);}else{Assert.assertTrue("Blue left name ink",blue>5);Assert.assertTrue("Red right name ink",red>5);}
    }
  }
  @Test public void supportWithoutRemindersHasNoReminderShortcut(){
        var actions=PlayerRadialMenu.INSTANCE.supportActions(a,a.data,"sentinel");
        if(a.data.role("sentinel").reminders.isEmpty())
            Assert.assertFalse(actions.stream().anyMatch(q->q.getKey().equals("reminder")));
        Assert.assertTrue(actions.stream().anyMatch(q->q.getKey().equals("show")));
        Assert.assertTrue(actions.stream().anyMatch(q->q.getKey().equals("remove")));
    }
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
  @Test public void reminderAndSupportHoldShortcutsPreserveTapAndDrag(){
    var r=new GrimoireData.Reminder("Loose","chef",0xffd9c89b);r.x=.5f;r.y=.5f;a.data.orphan.add(r);board.reload();layout();
    GrimoireBoard.Chip chip=null;for(int i=0;i<board.getChildCount();i++)if(board.getChildAt(i) instanceof GrimoireBoard.Chip c&&c.reminder==r)chip=c;
    Assert.assertNotNull(chip);float cx=chip.getX()+chip.getWidth()/2f,cy=chip.getY()+chip.getHeight()/2f;
    var p=PlayerRadialMenu.INSTANCE.plan(board.getWidth(),board.getHeight(),a.getResources().getDisplayMetrics().density,cx,cy,chip.boardVisualSize*.5f,PlayerRadialMenu.INSTANCE.reminderActions(a,-1));Assert.assertNotNull(p);
    var target=p.getTargets().get(0);event(MotionEvent.ACTION_DOWN,cx,cy);idle(PlayerRadialMenu.INSTANCE.holdDelay(a)+50);event(MotionEvent.ACTION_MOVE,target.getX(),target.getY());event(MotionEvent.ACTION_UP,target.getX(),target.getY());Assert.assertEquals(1,host.reminderActions);Assert.assertEquals("attach",host.action);
    a.data.fabled.add("sentinel");a.data.supportPositions.put("sentinel",new float[]{.5f,.68f});board.reload();layout();View support=null;
    for(int i=0;i<board.getChildCount();i++){View v=board.getChildAt(i);if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith("Support token"))support=v;}
    Assert.assertNotNull(support);cx=support.getX()+support.getWidth()/2f;cy=support.getY()+support.getHeight()/2f;
    event(MotionEvent.ACTION_DOWN,cx,cy);idle(60);event(MotionEvent.ACTION_UP,cx,cy);Assert.assertEquals(1,host.supportTaps);
    p=PlayerRadialMenu.INSTANCE.plan(board.getWidth(),board.getHeight(),a.getResources().getDisplayMetrics().density,cx,cy,Math.max(support.getWidth(),support.getHeight())*.5f,PlayerRadialMenu.INSTANCE.supportActions(a,a.data,"sentinel"));Assert.assertNotNull(p);target=p.getTargets().get(0);
    event(MotionEvent.ACTION_DOWN,cx,cy);idle(PlayerRadialMenu.INSTANCE.holdDelay(a)+50);event(MotionEvent.ACTION_MOVE,target.getX(),target.getY());event(MotionEvent.ACTION_UP,target.getX(),target.getY());Assert.assertEquals(1,host.supportActions);Assert.assertEquals("show",host.action);
  }
  @Test public void rapidArrangementRotationKeepsSeatsSeparated(){
    a.data.reduceMotion=false;float[][] original=board.publicSeatCenters();int n=original.length;
    for(int i=1;i<=3;i++){
      a.data.arrangeFirst=i;board.animateArrangementRotation(i-1,i,1);layout();float[][] current=board.publicSeatCenters();
      for(int j=0;j<n;j++)for(int k=0;k<j;k++)Assert.assertTrue(Math.hypot((current[j][0]-current[k][0])*board.getWidth(),(current[j][1]-current[k][1])*board.getHeight())>board.actualTokenDiameterPx()*.60f);
    }
    idle(1000);layout();float[][] done=board.publicSeatCenters();for(int i=0;i<n;i++){Assert.assertEquals(original[(i+3)%n][0],done[i][0],.005f);Assert.assertEquals(original[(i+3)%n][1],done[i][1],.005f);}
  }
  @Test public void privateTravellerNameRetainsBothColoursRegardlessOfAlignment(){
    var role=a.data.role("bureaucrat");Assert.assertNotNull(role);int size=240;a.data.grayscaleIcons=false;
    for(String alignment:List.of("good","evil")){
      var token=new GrimoireBoard.TokenView(a,a.data,role,alignment,false,false,-1);token.measure(View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY));token.layout(0,0,size,size);
      android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888);token.draw(new android.graphics.Canvas(b));int blue=0,red=0;
      for(int y=(int)(size*.72);y<size;y++)for(int x=0;x<size;x++){int color=b.getPixel(x,y),rr=android.graphics.Color.red(color),g=android.graphics.Color.green(color),v=android.graphics.Color.blue(color);if(x<size/2&&Math.abs(rr-0x24)<16&&Math.abs(g-0x5b)<16&&Math.abs(v-0x85)<16)blue++;if(x>=size/2&&Math.abs(rr-0x98)<16&&Math.abs(g-0x2f)<16&&Math.abs(v-0x3c)<16)red++;}
      b.recycle();Assert.assertTrue("Both colours on board",blue>5&&red>5);
    }
  }
  @Test public void occupiedSeatSwapAnimatesByIdentityUnlessDisabled(){
    a.data.reduceMotion=false;
    InteractionPreferences.setAnimateSeatSwaps(a,true);
    var first=a.data.players.get(0);var second=a.data.players.get(1);
    float[][] prior=board.publicSeatCenters();
    float x0=prior[0][0]*board.getWidth(),y0=prior[0][1]*board.getHeight();
    float x1=prior[1][0]*board.getWidth(),y1=prior[1][1]*board.getHeight();
    event(MotionEvent.ACTION_DOWN,x0,y0);event(MotionEvent.ACTION_MOVE,x1,y1);event(MotionEvent.ACTION_UP,x1,y1);
    // Lay out the new authoritative roster without advancing the animation clock.
    board.measure(View.MeasureSpec.makeMeasureSpec(board.getWidth(),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(board.getHeight(),View.MeasureSpec.EXACTLY));
    board.layout(board.getLeft(),board.getTop(),board.getRight(),board.getBottom());
    Assert.assertSame(second,a.data.players.get(0));Assert.assertSame(first,a.data.players.get(1));
    float[][] moving=board.publicSeatCenters();
    Assert.assertTrue("Other token should visibly be in transit",Math.hypot((moving[0][0]-prior[0][0])*board.getWidth(),(moving[0][1]-prior[0][1])*board.getHeight())>1.0);
    idle(350);layout();
    float[][] done=board.publicSeatCenters();
    Assert.assertEquals(prior[0][0],done[0][0],.015f);Assert.assertEquals(prior[0][1],done[0][1],.015f);
    InteractionPreferences.setAnimateSeatSwaps(a,false);
    event(MotionEvent.ACTION_DOWN,x1,y1);event(MotionEvent.ACTION_MOVE,x0,y0);event(MotionEvent.ACTION_UP,x0,y0);
    layout();Assert.assertSame(first,a.data.players.get(0));
    float[][] immediate=board.publicSeatCenters();Assert.assertEquals(prior[0][0],immediate[0][0],.015f);
    Assert.assertEquals(prior[0][1],immediate[0][1],.015f);
    InteractionPreferences.setAnimateSeatSwaps(a,true);
  }
  @Test public void offCentreDragsKeepFingerAnchorAndCommitFinalLift(){
    a.data.reduceMotion=false;View player=null;
    for(int i=0;i<board.getChildCount();i++){View v=board.getChildAt(i);if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith("Seat 1,"))player=v;}
    Assert.assertNotNull(player);float diameter=board.actualTokenDiameterPx();float px=x+diameter*.18f,py=y+diameter*.13f;
    float grabX=px-player.getLeft(),grabY=py-player.getTop();
    event(MotionEvent.ACTION_DOWN,px,py);event(MotionEvent.ACTION_MOVE,px+48,py+75);idle(130);
    float[] actual={grabX,grabY};player.getMatrix().mapPoints(actual);
    Assert.assertEquals(px+48,player.getLeft()+actual[0],2f);Assert.assertEquals(py+75,player.getTop()+actual[1],2f);
    event(MotionEvent.ACTION_UP,px+61,py+94);layout();float[] seat=board.publicSeatCenters()[0];
    Assert.assertEquals(x+61,seat[0]*board.getWidth(),2f);Assert.assertEquals(y+94,seat[1]*board.getHeight(),2f);
    a.data.reduceMotion=true;
    var reminder=new GrimoireData.Reminder("Loose","chef",0xffd9c89b);reminder.x=.5f;reminder.y=.5f;a.data.orphan.add(reminder);board.reload();layout();
    GrimoireBoard.Chip chip=null;for(int i=0;i<board.getChildCount();i++)if(board.getChildAt(i) instanceof GrimoireBoard.Chip c&&c.reminder==reminder)chip=c;
    Assert.assertNotNull(chip);float cx=chip.getX()+chip.getWidth()/2f,cy=chip.getY()+chip.getHeight()/2f;
    px=cx+chip.boardVisualSize*.15f;py=cy-chip.boardVisualSize*.15f;event(MotionEvent.ACTION_DOWN,px,py);event(MotionEvent.ACTION_MOVE,px+28,py+37);event(MotionEvent.ACTION_UP,px+36,py+45);layout();
    Assert.assertEquals(cx+36,reminder.x*board.getWidth(),2f);Assert.assertEquals(cy+45,reminder.y*board.getHeight(),2f);
    a.data.fabled.add("sentinel");a.data.supportPositions.put("sentinel",new float[]{.48f,.68f});board.reload();layout();View support=null;
    for(int i=0;i<board.getChildCount();i++){View v=board.getChildAt(i);if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith("Support token"))support=v;}
    Assert.assertNotNull(support);cx=support.getX()+support.getWidth()/2f;cy=support.getY()+support.getHeight()/2f;
    px=cx-support.getWidth()*.18f;py=cy+support.getHeight()*.16f;event(MotionEvent.ACTION_DOWN,px,py);event(MotionEvent.ACTION_MOVE,px+27,py+23);event(MotionEvent.ACTION_UP,px+40,py+34);layout();float[] supportCenter=a.data.supportPositions.get("sentinel");
    Assert.assertEquals(cx+40,supportCenter[0]*board.getWidth(),2f);Assert.assertEquals(cy+34,supportCenter[1]*board.getHeight(),2f);
  }
  @After public void finish(){a.finish();}
}
