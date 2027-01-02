package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.time.Duration;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class StationaryChrome25Spec extends Visual {
  View layoutOnly(MainActivity a){
    View v=a.getWindow().getDecorView();var m=a.getResources().getDisplayMetrics();
    v.measure(View.MeasureSpec.makeMeasureSpec(m.widthPixels,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(m.heightPixels,View.MeasureSpec.EXACTLY));v.layout(0,0,m.widthPixels,m.heightPixels);return v;
  }
  View tagged(View v,String tag){View hit=v.findViewWithTag(tag);Assert.assertNotNull(tag,hit);return hit;}
  int count(View v,String tag){int count=tag.equals(v.getTag())?1:0;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)count+=count(g.getChildAt(i),tag);return count;}
  Rect bounds(View v){int[] xy=new int[2];v.getLocationOnScreen(xy);return new Rect(xy[0],xy[1],xy[0]+v.getWidth(),xy[1]+v.getHeight());}
  void tick(MainActivity a,int ms){layoutOnly(a);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));layoutOnly(a);}
  void routeTest()throws Exception{
    MainActivity a=launch("dark",100);a.data.reduceMotion=false;a.data.townsEnabled=true;a.scriptsSaved=true;a.data.hiddenHomeTabs.remove("7");a.navigateHomeTab(1);tick(a,260);
    View nav=tagged(a.root,"home-nav-tabs"),gear=tagged(a.root,"stationary-settings-action");Rect navBounds=bounds(nav);Rect headBounds=bounds(gear);
    for(int route:new int[]{6,0,1,5,7}){
      a.navigateHomeTab(route);tick(a,70);View root=layoutOnly(a);
      Assert.assertSame("One retained navigation instance",nav,tagged(a.root,"home-nav-tabs"));Assert.assertSame("One retained settings action",gear,tagged(a.root,"stationary-settings-action"));
      Assert.assertEquals("Nav never translates with content",navBounds,bounds(nav));Assert.assertEquals(1f,nav.getAlpha(),.01f);Assert.assertEquals(1f,gear.getAlpha(),.01f);
      Assert.assertEquals(1,count(root,"home-nav-tabs"));Assert.assertEquals(1,count(root,"stationary-settings-action"));
      Rect current=bounds(gear);Assert.assertEquals("Settings control remains in identical window coordinates",headBounds,current);
      tick(a,250);
      View indicator=nav.findViewWithTag("home-nav-indicator");int expected=route==4?7:route;View selected=nav.findViewWithTag("route-"+expected);
      if(indicator!=null&&selected!=null)Assert.assertEquals("Live marker follows current tab",selected.getLeft(),indicator.getX(),1f);
    }
    a.navigateHomeTab(4);tick(a,260);finishPageMotion(a);layoutOnly(a);
    Assert.assertNull("Settings cover owns no navigation",a.root.findViewWithTag("home-nav-tabs"));Assert.assertEquals("Close Settings",gear.getContentDescription());View settings=tagged(a.root,"adaptive-page-header");Rect start=bounds(settings);a.prepareRootBackLayer();Assert.assertTrue(a.progressStationaryBack(.6f));Assert.assertTrue("Settings header follows its page upward",bounds(settings).top<start.top);Assert.assertEquals(headBounds,bounds(gear));Assert.assertEquals(navBounds,bounds(nav));Assert.assertEquals(1f,nav.getAlpha(),.01f);Assert.assertEquals(1f,gear.getAlpha(),.01f);a.clearBackLayers();a.closeSettings();tick(a,260);finishPageMotion(a);Assert.assertEquals(7,a.currentHomeTab);Assert.assertSame(nav,tagged(a.root,"home-nav-tabs"));a.finish();
  }
  Object scenes(MainActivity a)throws Exception{
    var f=MainActivity.class.getDeclaredField("navigationScenes");f.setAccessible(true);return f.get(a);
  }
  android.animation.ValueAnimator animator(Object owner,String field)throws Exception{
    var f=owner.getClass().getDeclaredField(field);f.setAccessible(true);return (android.animation.ValueAnimator)f.get(owner);
  }
  void finishPageMotion(MainActivity a)throws Exception{
    var motion=animator(scenes(a),"moving");if(motion!=null)motion.end();
  }
  Object tabBar(MainActivity a)throws Exception{
    Object s=scenes(a);var f=s.getClass().getDeclaredField("tabBar$delegate");f.setAccessible(true);return ((kotlin.Lazy<?>)f.get(s)).getValue();
  }
  void boardMorphTest()throws Exception{
    MainActivity a=launch("dark",100);a.data.reduceMotion=false;tick(a,260);View host=tagged(a.root,"persistent-tab-bar");View homeNav=tagged(a.root,"home-nav-tabs");
    a.navigateHomeTab(8);layoutOnly(a);host.getViewTreeObserver().dispatchOnPreDraw();
    Assert.assertSame("Board uses the same physical navigation host",host,tagged(a.root,"persistent-tab-bar"));
    Assert.assertSame(host,a.dockTabs.getParent());Assert.assertNull("Home cells are replaced as controls",a.root.findViewWithTag("home-nav-tabs"));
    View add=tagged(a.dockTabs,"dock-add");
    var entering=animator(tabBar(a),"motion");Assert.assertNotNull("Morph has a live animator",entering);Assert.assertEquals("No destination flash",0f,add.getAlpha(),.01f);
    entering.setCurrentPlayTime(75);Assert.assertTrue(add.getAlpha()>0&&add.getAlpha()<1);
    entering.end();Assert.assertEquals(1f,add.getAlpha(),.01f);Assert.assertEquals(0f,add.getTranslationX(),.01f);
    a.navigateHomeTab(4);layoutOnly(a);finishPageMotion(a);layoutOnly(a);
    Assert.assertNull("Settings cover does not display even the board controls",a.root.findViewWithTag("persistent-tab-bar"));
    a.prepareRootBackLayer();Assert.assertTrue(a.progressStationaryBack(.6f));Assert.assertSame("Actual board toolbar appears beneath predictive Settings cover",host,tagged(a.root,"persistent-tab-bar"));
    a.clearBackLayers();a.closeSettings();layoutOnly(a);finishPageMotion(a);
    Assert.assertEquals("board",a.screen);Assert.assertSame(host,tagged(a.root,"persistent-tab-bar"));
    tagged(a.dockTabs,"dock-home").performClick();layoutOnly(a);host.getViewTreeObserver().dispatchOnPreDraw();
    Assert.assertSame(host,tagged(a.root,"persistent-tab-bar"));homeNav=tagged(a.root,"home-nav-tabs");
    var leaving=animator(tabBar(a),"motion");Assert.assertNotNull(leaving);leaving.setCurrentPlayTime(70);View scripts=tagged(homeNav,"route-1");Assert.assertTrue(scripts.getAlpha()>0&&scripts.getAlpha()<1);leaving.end();
    Assert.assertEquals("Returning controls settle at real positions",0f,scripts.getTranslationX(),.01f);Assert.assertEquals(1f,scripts.getAlpha(),.01f);a.finish();
  }
  @Test public void rapidBoardHomeReversalKeepsOneHostAndRetargets()throws Exception{
    MainActivity a=launch("dark",100);a.data.reduceMotion=false;tick(a,260);
    View host=tagged(a.root,"persistent-tab-bar");a.navigateHomeTab(8);layoutOnly(a);host.getViewTreeObserver().dispatchOnPreDraw();
    var entering=animator(tabBar(a),"motion");Assert.assertNotNull(entering);entering.setCurrentPlayTime(55);
    View home=tagged(a.dockTabs,"dock-home");Rect prior=bounds(home);
    home.performClick();layoutOnly(a);host.getViewTreeObserver().dispatchOnPreDraw();
    Assert.assertSame(host,tagged(a.root,"persistent-tab-bar"));Assert.assertEquals(1,count(layoutOnly(a),"persistent-tab-bar"));
    var reverse=animator(tabBar(a),"motion");Assert.assertNotNull(reverse);Assert.assertNotSame(entering,reverse);
    View grim=tagged(a.root,"route-8");Assert.assertEquals(0f,grim.getAlpha(),.01f);
    Rect start=bounds(grim);Assert.assertTrue("Round-trip slot stays anchored during reversal",Math.abs(start.centerX()-prior.centerX())<a.dp(12f));
    reverse.setCurrentPlayTime(55);grim.performClick();layoutOnly(a);host.getViewTreeObserver().dispatchOnPreDraw();
    var returnMotion=animator(tabBar(a),"motion");Assert.assertNotNull(returnMotion);Assert.assertNotSame(reverse,returnMotion);returnMotion.end();
    Assert.assertEquals(1,count(layoutOnly(a),"persistent-tab-bar"));Assert.assertSame(host,a.dockTabs.getParent());Assert.assertEquals(1f,tagged(a.dockTabs,"dock-home").getAlpha(),.01f);a.finish();
  }
  @Test public void phoneToolbarMorphAndSettingsCover()throws Exception{boardMorphTest();}
  @Test @Config(qualifiers="w960dp-h600dp-land-mdpi") public void landscapeRailMorphAndSettingsCover()throws Exception{boardMorphTest();}
  @Test @Config(qualifiers="w800dp-h1200dp-mdpi") public void portraitTabletToolbarMorphAndSettingsCover()throws Exception{boardMorphTest();}
  // Robolectric's PAUSED looper can advance handler time without advancing
  // the native Choreographer. Seek the actual production animator to a
  // deterministic in-flight frame, rather than relying on scheduler cadence.
  android.animation.ValueAnimator markerAnimator(View marker)throws Exception{
    java.lang.reflect.Field motions=HomeNavigationUi.class.getDeclaredField("markerMotion");motions.setAccessible(true);
    Object motion=((java.util.Map<?,?>)motions.get(null)).get(marker);Assert.assertNotNull("Live indicator animator",motion);
    java.lang.reflect.Field animator=motion.getClass().getDeclaredField("animator");animator.setAccessible(true);
    return (android.animation.ValueAnimator)animator.get(motion);
  }
  android.animation.ValueAnimator selectionAnimator(View cell)throws Exception{
    Object surface=cell.getBackground();java.lang.reflect.Field field=surface.getClass().getDeclaredField("motion");field.setAccessible(true);
    android.animation.ValueAnimator motion=(android.animation.ValueAnimator)field.get(surface);Assert.assertNotNull("Live selection-ink animator",motion);return motion;
  }
  @Test public void navMarkerNeverFlashesAndRapidTapRetargetsFromRenderedPosition()throws Exception{
    MainActivity a=launch("dark",100);a.data.reduceMotion=false;a.data.townsEnabled=true;a.scriptsSaved=true;tick(a,260);
    View nav=tagged(a.root,"home-nav-tabs"),marker=tagged(nav,"home-nav-indicator");
    float start=marker.getX();View glossary=tagged(nav,"route-6"),scripts=tagged(nav,"route-1");
    a.navigateHomeTab(6);layoutOnly(a);
    Assert.assertEquals("No target flash at tap",start,marker.getX(),1f);
    android.animation.ValueAnimator first=markerAnimator(marker);first.setCurrentPlayTime(55);float midway=marker.getX();
    Assert.assertTrue("Marker is travelling: "+start+" -> "+midway+" -> "+glossary.getLeft(),midway>start+1&&midway<glossary.getLeft()-1);
    a.navigateHomeTab(1);layoutOnly(a);
    Assert.assertEquals("Fast retarget starts at the actual current position",midway,marker.getX(),1f);
    android.animation.ValueAnimator retarget=markerAnimator(marker);Assert.assertNotSame(first,retarget);
    retarget.setCurrentPlayTime(55);float redirected=marker.getX();
    Assert.assertTrue("Retarget advances toward new destination",redirected>Math.min(midway,scripts.getLeft())&&redirected<Math.max(midway,scripts.getLeft()));
    retarget.end();Assert.assertEquals(scripts.getLeft(),marker.getX(),1f);Assert.assertEquals(1f,marker.getScaleX(),.001f);
    a.data.reduceMotion=true;a.navigateHomeTab(6);layoutOnly(a);
    Assert.assertEquals("Reduced motion snaps directly without motion",glossary.getLeft(),marker.getX(),1f);
    a.finish();
  }
  @Test @Config(qualifiers="w960dp-h600dp-land-mdpi") public void railSelectionRetargetsFromCurrentInk()throws Exception{
    MainActivity a=launch("dark",100);a.data.reduceMotion=false;a.data.townsEnabled=true;a.scriptsSaved=true;tick(a,260);
    View nav=tagged(a.root,"home-nav-tabs"),home=tagged(nav,"route-0"),glossary=tagged(nav,"route-6");
    Assert.assertEquals(1f,HomeNavigationUi.adaptiveSelectionProgress(home),.001f);
    a.navigateHomeTab(6);layoutOnly(a);
    Assert.assertEquals(0f,HomeNavigationUi.adaptiveSelectionProgress(glossary),.001f);
    android.animation.ValueAnimator first=selectionAnimator(glossary);first.setCurrentPlayTime(55);selectionAnimator(home).setCurrentPlayTime(55);float mid=HomeNavigationUi.adaptiveSelectionProgress(glossary);
    Assert.assertTrue("Selection ink is fading: "+mid,mid>0&&mid<1);
    a.navigateHomeTab(0);layoutOnly(a);Assert.assertEquals(mid,HomeNavigationUi.adaptiveSelectionProgress(glossary),.001f);
    android.animation.ValueAnimator retarget=selectionAnimator(glossary);Assert.assertNotSame(first,retarget);
    retarget.setCurrentPlayTime(55);float redirected=HomeNavigationUi.adaptiveSelectionProgress(glossary);
    Assert.assertTrue("Ink fades from interrupted opacity",redirected>0&&redirected<mid);
    retarget.end();Assert.assertEquals(0f,HomeNavigationUi.adaptiveSelectionProgress(glossary),.001f);
    selectionAnimator(home).end();Assert.assertEquals(1f,HomeNavigationUi.adaptiveSelectionProgress(home),.001f);a.finish();
  }
  @Test public void phoneHeaderNavigationAndPredictiveBackStayStationary()throws Exception{routeTest();}
  @Test @Config(qualifiers="w960dp-h600dp-land-mdpi") public void tabletRailAndHeaderStayStationary()throws Exception{routeTest();}
  @Test @Config(qualifiers="w720dp-h1280dp-mdpi") public void portraitTabletGearAndHeaderStayStationary()throws Exception{routeTest();}
  @Test @Config(qualifiers="w720dp-h360dp-land-mdpi") public void shortLandscapeGearAndHeaderStayStationary()throws Exception{routeTest();}
  void boardHeaderTest()throws Exception{
    MainActivity a=launch("dark",100);a.data.reduceMotion=true;tick(a,100);
    Rect home=bounds(tagged(a.root,"stationary-settings-action"));a.showBoard();tick(a,100);
    Rect gear=bounds(tagged(a.root,"stationary-settings-action"));Rect gray=bounds(tagged(a.root,"grim-grayscale-action"));Rect header=bounds(tagged(a.root,"grim-header"));
    Assert.assertEquals("Stationary gear retains window coordinates",home,gear);
    Assert.assertEquals("Identical top alignment",gear.top,gray.top);Assert.assertEquals("Identical size",gear.height(),gray.height());
    Assert.assertTrue("Grayscale doesn't overlap settings",gray.right<gear.left);Assert.assertTrue("Header contains controls",header.top<=gray.top&&header.bottom>=gray.bottom);a.finish();
  }
  @Test public void phoneBoardHeaderUsesSameControlBaseline()throws Exception{boardHeaderTest();}
  @Test @Config(qualifiers="w1280dp-h720dp-land-mdpi") public void largeLandscapeBoardHeaderUsesSameControlBaseline()throws Exception{boardHeaderTest();}
  @Test @Config(qualifiers="w800dp-h1200dp-mdpi") public void portraitTabletBoardHeaderUsesSameControlBaseline()throws Exception{boardHeaderTest();}
  @Test public void nestedTownPageCannotKeepTheLandingGear()throws Exception{
    MainActivity a=launch("dark",100);a.data.townsEnabled=true;a.navigateHomeTab(5);tick(a,260);
    View gear=tagged(a.root,"stationary-settings-action");Rect anchor=bounds(gear);
    a.townUi.push(new android.widget.FrameLayout(a));tick(a,260);
    Assert.assertNull(a.root.findViewWithTag("stationary-settings-action"));a.townUi.goBack();tick(a,260);
    Assert.assertSame(gear,tagged(a.root,"stationary-settings-action"));Assert.assertEquals(anchor,bounds(gear));a.finish();
  }
  @Test public void quickPredictiveBackCompletesInsteadOfCutting()throws Exception{
    MainActivity a=launch("dark",100);a.data.reduceMotion=false;a.data.townsEnabled=true;a.navigateHomeTab(6);tick(a,260);a.navigateHomeTab(5);tick(a,260);
    View nav=tagged(a.root,"home-nav-tabs");var cb=(android.window.OnBackAnimationCallback)a.registerBack(a.getWindow(),()->a.root,()->false,a::onBackPressed);
    cb.onBackStarted(new android.window.BackEvent(0,120,0,android.window.BackEvent.EDGE_LEFT));cb.onBackProgressed(new android.window.BackEvent(6,120,.04f,android.window.BackEvent.EDGE_LEFT));cb.onBackInvoked();
    Assert.assertEquals("Quick gesture still has an animated completion",5,a.currentHomeTab);tick(a,340);Assert.assertEquals(6,a.currentHomeTab);Assert.assertSame(nav,tagged(a.root,"home-nav-tabs"));a.getWindow().getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(cb);a.finish();
  }
  @Test public void quickSheetGestureFinishesWithoutHardCut()throws Exception{
    MainActivity a=launch("dark",100);a.data.reduceMotion=false;a.navigateHomeTab(6);tick(a,260);CharacterPanel.show(a,a.data.official.get("imp"));surf(a);
    Assert.assertTrue(a.hasActiveSheet());Assert.assertNotNull(a.sheet);var w=a.sheet.getWindow();var cb=(android.window.OnBackAnimationCallback)a.registerBack(w,()->a.sheetSurface,()->false,a::dismissUserSheet);
    cb.onBackStarted(new android.window.BackEvent(0,120,0,android.window.BackEvent.EDGE_LEFT));cb.onBackProgressed(new android.window.BackEvent(8,120,.05f,android.window.BackEvent.EDGE_LEFT));cb.onBackInvoked();Assert.assertTrue(a.hasActiveSheet());
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600));Assert.assertFalse(a.hasActiveSheet());a.finish();
  }
  @Test public void badgeIsVisibleAndMovesWithWordmark()throws Exception{
    MainActivity a=launch("dark",100);View root=surf(a);View badge=tagged(root,"release-stage-chip"),word=tagged(root,"home-wordmark");Assert.assertTrue(badge instanceof TextView);Assert.assertEquals("Beta",((TextView)badge).getText().toString());Assert.assertTrue(badge.isShown());Assert.assertTrue(badge.getWidth()>0&&badge.getHeight()>0);View subtitle=byText(root,"An Unofficial Grimoire App");Assert.assertNotNull(subtitle);Assert.assertTrue("Badge and subtitle must not overlap",bounds(badge).bottom<=bounds(subtitle).top);snap(a,"beta-stage-home");a.finish();
  }
}
