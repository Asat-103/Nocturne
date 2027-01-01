package com.pocketgrimoire.v2.nativeapp;
import android.graphics.Rect;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.os.Bundle;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewGroup;
import java.time.Duration;
import java.util.List;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w840dp-h1200dp-port-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GrimFocus13Spec {
 MainActivity a;
 @Before public void begin(){
  for(String pref:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
   RuntimeEnvironment.getApplication().getSharedPreferences(pref,0).edit().clear().commit();
  RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
  a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.resetGame();
  for(String role:List.of("chef","imp","empath","washerwoman","monk","spy","mayor"))
   a.data.players.add(new GrimoireData.Player("Guest "+(a.data.players.size()+1),role,role,false));
  a.data.save();a.showBoard();layout();
 }
 @After public void finish(){a.finish();}
 void layout(){layout(a.getResources().getDisplayMetrics().widthPixels,a.getResources().getDisplayMetrics().heightPixels);}
 void layout(int w,int h){
  View v=a.getWindow().getDecorView();
  for(int i=0;i<3;i++){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(160));}
 }
 GrimFocusWorkspace focus(){return (GrimFocusWorkspace)a.root.findViewWithTag("grim-expanded-workspace");}
 View pane(){return a.root.findViewWithTag("grim-inspector-body");}
 Rect bounds(View v){int[] p=new int[2];v.getLocationOnScreen(p);return new Rect(p[0],p[1],p[0]+v.getWidth(),p[1]+v.getHeight());}
 void checkCover(){
  Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());
  Assert.assertNotNull(a.coverDrawer);
  Rect cover=bounds(a.coverDrawer),rail=bounds(a.folderRail);
  Assert.assertEquals("cover follows every canvas edge",rail,cover);
  ViewGroup wrapper=(ViewGroup)a.coverDrawer;
  Assert.assertEquals("opaque cover face fills clipping viewport",rail,bounds(wrapper.getChildAt(0)));
 }
 void snap(String name)throws Exception{
  View v=a.getWindow().getDecorView();Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
  try(FileOutputStream f=new FileOutputStream(new File(System.getProperty("probe.output"),name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}
  b.recycle();
 }
 @Test public void focusKeepsBoardAndInspectorMounted()throws Exception{
  View board=a.board,pane=pane();int boardWidth=board.getWidth(),paneWidth=pane.getWidth();
  View inspector=(View)pane.getParent();Assert.assertEquals("Inspector lines up with board content top",bounds(board).top,bounds(inspector).top,1f);Assert.assertEquals("Inspector lines up with board content bottom",bounds(board).bottom,bounds(inspector).bottom,1f);
Assert.assertTrue(boardWidth>=focus().getWidth()*.84f);Assert.assertTrue(paneWidth>=290&&paneWidth<=380);Assert.assertEquals(0,focus().getScrollX());Assert.assertEquals(0f,pane.getAlpha(),.01f);
  snap("alpha15-board-primary");
  View nightHandle=a.root.findViewWithTag("grim-panel-Night");Assert.assertSame(a.tabFor("Night"),nightHandle);nightHandle.performClick();layout();
  Assert.assertTrue(focus().isInspectorPrimary());Assert.assertEquals(1f,pane.getAlpha(),.01f);Assert.assertTrue(focus().getScrollX()>0);Assert.assertEquals(boardWidth,board.getWidth());Assert.assertEquals(paneWidth,pane.getWidth());
  Assert.assertSame(board,a.board);Assert.assertSame(pane,pane());
  View night=a.nightDrawer;Assert.assertNotNull(night);snap("alpha15-inspector-primary");
  focus().focusInspector(false,false);layout();
  Assert.assertSame(night,a.nightDrawer);Assert.assertEquals(boardWidth,board.getWidth());Assert.assertEquals(paneWidth,pane.getWidth());Assert.assertEquals(0,focus().getScrollX());
  focus().focusInspector(true,false);layout();Assert.assertSame(night,a.nightDrawer);
  nightHandle.performClick();layout();Assert.assertNull(a.nightDrawer);Assert.assertFalse(focus().isInspectorPrimary());
 }
 @Test public void animatedCoverDoesNotFlashBlankBoard(){
  a.data.reduceMotion=false;a.showCoverDrawer(true);
  Assert.assertEquals("The cover slides over still-visible board",View.VISIBLE,a.board.getVisibility());
  Assert.assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,a.board.getImportantForAccessibility());
  layout();Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());
 }
 @Test public void coverMatchesLiveViewportAndRotatesWithState()throws Exception{
  a.openPlayer(2);layout();a.showCoverDrawer(false);layout();checkCover();
  focus().focusInspector(false,false);layout();checkCover();snap("alpha15-covered-board-primary");
  focus().focusInspector(true,false);layout();checkCover();snap("alpha15-covered-inspector-primary");
  Bundle state=new Bundle();a.captureGrimWorkspaceState(state);
  a.finish();RuntimeEnvironment.setQualifiers("w960dp-h600dp-land-mdpi");
  a=Robolectric.buildActivity(MainActivity.class).create(state).start().resume().visible().get();
  a.data.reduceMotion=true;layout(960,600);checkCover();
  Assert.assertFalse(a.root.findViewWithTag("grim-expanded-workspace") instanceof GrimFocusWorkspace);
  Assert.assertTrue(bounds(a.board).right<bounds(pane()).left);
  Assert.assertNotNull(a.root.findViewWithTag("grim-context-panel"));snap("alpha15-covered-landscape");
  a.toggleCoverDrawer(false);layout();Assert.assertEquals(View.VISIBLE,a.board.getVisibility());Assert.assertEquals(7,a.data.players.size());
 }
 @Test public void focusTapAndDragDoNotConflict(){
  GrimFocusWorkspace row=focus();View inspector=(View)pane().getParent();float x=inspector.getLeft()-row.getScrollX()+8,y=inspector.getTop()+8;
  row.dispatchTouchEvent(MotionEvent.obtain(10,10,MotionEvent.ACTION_DOWN,x,y,0));
  row.dispatchTouchEvent(MotionEvent.obtain(10,40,MotionEvent.ACTION_MOVE,x,y+90,0));
  row.dispatchTouchEvent(MotionEvent.obtain(10,90,MotionEvent.ACTION_UP,x,y+90,0));
  layout();Assert.assertFalse(row.isInspectorPrimary());
  row.dispatchTouchEvent(MotionEvent.obtain(110,110,MotionEvent.ACTION_DOWN,x,y,0));
  row.dispatchTouchEvent(MotionEvent.obtain(110,160,MotionEvent.ACTION_UP,x,y,0));
  layout();Assert.assertTrue(row.isInspectorPrimary());Assert.assertFalse("Peek tap must not activate the hidden dashboard controls",a.hasActiveSheet());
 }
 @Test public void animatedTransitionRetainsIntermediateGeometry()throws Exception{
  GrimFocusWorkspace focus=focus();View board=a.board,panel=pane();int boardWidth=board.getWidth(),panelWidth=panel.getWidth(),start=focus.getScrollX();
  a.data.reduceMotion=false;focus.focusInspector(true,true);
  java.lang.reflect.Field animation=GrimFocusWorkspace.class.getDeclaredField("animation");animation.setAccessible(true);
  android.animation.ValueAnimator animator=(android.animation.ValueAnimator)animation.get(focus);
  Assert.assertNotNull("Renderer animations enabled="+android.animation.ValueAnimator.areAnimatorsEnabled()+" laid out="+focus.isLaidOut(),animator);
  // Robolectric's wall clock can fast-forward a frame; seek the actual production animator.
  animator.setCurrentPlayTime(100);
  View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
  v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);
  Assert.assertTrue("Inspector content fades during the animation",panel.getAlpha()>0f&&panel.getAlpha()<1f);
  int intermediate=focus.getScrollX();Assert.assertEquals(boardWidth,board.getWidth());Assert.assertEquals(panelWidth,panel.getWidth());layout();int end=focus.getScrollX();
  Assert.assertTrue("Expected animated intermediate geometry "+start+"/"+intermediate+"/"+end,intermediate>start&&intermediate<end);
  Assert.assertSame(board,a.board);Assert.assertTrue(focus.isInspectorPrimary());
  focus.focusInspector(false,true);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(80));focus.focusInspector(true,true);layout();
  Assert.assertTrue(focus.isInspectorPrimary());Assert.assertEquals(end,focus.getScrollX(),2f);Assert.assertEquals(boardWidth,board.getWidth());Assert.assertEquals(panelWidth,panel.getWidth());
 }
 @Test public void latestInspectorPanelAndParkedPullReopen(){
  a.openPlayer(2);layout();View seat=a.dockSurface;Assert.assertNotNull(seat);Assert.assertEquals(View.VISIBLE,seat.getVisibility());
  a.launchPullFolder("Night");layout();View night=a.nightDrawer;Assert.assertNotNull(night);
  Assert.assertEquals(View.VISIBLE,night.getVisibility());Assert.assertEquals(View.INVISIBLE,seat.getVisibility());
  focus().focusInspector(false,false);layout();Assert.assertFalse(a.tabFor("Night").isSelected());
  a.launchPullFolder("Night");layout();Assert.assertSame(night,a.nightDrawer);Assert.assertTrue(focus().isInspectorPrimary());
  a.openPlayer(3);layout();Assert.assertEquals(View.VISIBLE,a.dockSurface.getVisibility());Assert.assertEquals(View.INVISIBLE,night.getVisibility());
 }
 View described(View root,String description){
  if(description.contentEquals(root.getContentDescription()==null?"":root.getContentDescription()))return root;
  if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View match=described(g.getChildAt(i),description);if(match!=null)return match;}
  return null;
 }
 @Test public void setupWarningAndNestedOptionsStayInForemostPane(){
  a.data.bag.clear();a.data.bag.add("baron");a.showSetup(1);layout();
  View setup=a.dockSurface;Assert.assertNotNull("Tablet setup is not a dialog",setup);Assert.assertNull(a.sheet);
  Assert.assertSame(pane(),setup.getParent());View warning=described(setup,"Read all setup rules and jinxes");Assert.assertNotNull(warning);
  warning.performClick();layout();Assert.assertEquals("Setup warnings",a.activePage.caption);Assert.assertSame(pane(),a.dockSurface.getParent());
  Assert.assertEquals(View.VISIBLE,a.dockSurface.getVisibility());Assert.assertEquals(View.INVISIBLE,setup.getVisibility());Assert.assertNull(a.sheet);
  a.dismissUserSheet();layout();Assert.assertSame(setup,a.dockSurface);
  // Route exactly as the compact duplicate/options control does.
  a.openBottom("Setup options",420,body->a.add(body,a.pill("Done",true,()->a.dismissUserSheet()),-1,48,0));layout();
  Assert.assertEquals(View.VISIBLE,a.dockSurface.getVisibility());Assert.assertEquals(View.INVISIBLE,setup.getVisibility());Assert.assertNull(a.sheet);
  a.dismissUserSheet();layout();Assert.assertSame(setup,a.dockSurface);
 }
 @Test @Config(qualifiers="w960dp-h600dp-land-mdpi") public void landscapeDefaultsLeftButSavedEdgesRemain(){
  a.uiPersonalization.resetPullLayout();a.showBoard();layout();Assert.assertEquals(FourEdgePacking.LEFT,a.edgeSlots.get("Cover").side);
  a.uiPersonalization.applyPullLayout(List.of("Cover","Notes"),java.util.Map.of("Cover",FourEdgePacking.pack(FourEdgePacking.RIGHT,500)),true);
  a.showBoard();layout();Assert.assertEquals(FourEdgePacking.RIGHT,a.edgeSlots.get("Cover").side);Assert.assertEquals(FourEdgePacking.LEFT,a.edgeSlots.get("Notes").side);
 }
 @Test @Config(qualifiers="w1280dp-h720dp-land-mdpi") public void largeTabletStorytellerFlow()throws Exception{
  for(String role:List.of("librarian","investigator","fortune teller".replace(" ",""),"soldier","slayer","ravenkeeper","poisoner","scarletwoman"))
   a.data.players.add(new GrimoireData.Player("Guest "+(a.data.players.size()+1),role,role,a.data.role(role).evil()));
  a.data.save();a.showBoard();layout();View board=a.board;View inspector=pane();
  Assert.assertEquals(15,a.data.players.size());Assert.assertTrue(bounds(board).right<bounds(inspector).left);
  snap("alpha26-16x9-15-seats");
  a.root.findViewWithTag("grim-roster-1").performClick();layout();Assert.assertNotNull(a.dockSurface);
  snap("alpha26-16x9-player");
  a.launchPullFolder("Night");layout();Assert.assertNotNull(a.nightDrawer);Assert.assertEquals(View.VISIBLE,a.nightDrawer.getVisibility());snap("alpha26-16x9-night");
  a.closeSheet();a.showCoverDrawer(false);layout();checkCover();snap("alpha26-16x9-covered");
  a.toggleCoverDrawer(false);layout();Assert.assertEquals(View.VISIBLE,a.board.getVisibility());
  a.root.findViewWithTag("dock-home").performClick();layout();Assert.assertEquals("home",a.screen);
  a.root.findViewWithTag("route-8").performClick();layout();Assert.assertNotNull(a.board);Assert.assertEquals(15,a.data.players.size());
  a.showSetup(1);layout();Assert.assertNotNull(a.dockSurface);Assert.assertEquals(View.VISIBLE,a.dockSurface.getVisibility());snap("alpha26-16x9-setup");
  View count=a.dockSurface.findViewWithTag("setup-player-options");Assert.assertNotNull("Slim inspector has direct player-count access",count);
  View menu=null;for(String label:CharacterViewer.LABELS){
   for(int zoom:CharacterViewer.SIZES){View candidate=described(a.dockSurface,"Character view: "+label+", "+zoom+" percent");if(candidate!=null)menu=candidate;}
  }
  Assert.assertNotNull(menu);Rect menuRect=new Rect();Assert.assertTrue(menu.getGlobalVisibleRect(menuRect));Assert.assertEquals("Full view-mode target is reachable",menu.getWidth(),menuRect.width());
  View visibleRole=null;for(View tile:a.roleTiles.values()){Rect r=new Rect();if(tile.getGlobalVisibleRect(r)&&r.height()>=a.touchSize()){visibleRole=tile;break;}}
  Assert.assertNotNull("A Storyteller can select a character without first scrolling past the entire split table",visibleRole);
  visibleRole.performClick();layout();Assert.assertFalse(a.data.bag.isEmpty());int selected=a.data.bag.size();
  count.performClick();layout();Assert.assertNotNull(a.dockSurface.findViewWithTag("setup-count-slider"));
  snap("alpha26-16x9-setup-options");a.dismissUserSheet();layout();Assert.assertEquals(selected,a.data.bag.size());
  Assert.assertNotNull(a.dockSurface.findViewWithTag("setup-player-options"));
 }
 @Test public void hingeAndPortraitRemainSeparate(){
  RuntimeEnvironment.setQualifiers("w1000dp-h800dp-land-mdpi");
  a.adaptiveMeasuredWidthPx=1000;a.adaptiveMeasuredHeightPx=800;a.adaptiveSeparatingHinge=new Rect(490,0,510,800);a.showBoard();layout();
  Assert.assertFalse(a.root.findViewWithTag("grim-expanded-workspace") instanceof GrimFocusWorkspace);
  Assert.assertTrue(bounds(a.board).right<=490&&bounds(pane()).left>=510);
 }
}
