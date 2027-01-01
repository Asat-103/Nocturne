package com.pocketgrimoire.v2.nativeapp;

import android.view.View;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class NavigationHistory23Spec extends Visual {
 @Test public void tabsReturnInVisitOrder(){
  MainActivity a=launch("dark",100);a.data.reduceMotion=true;a.data.townsEnabled=true;
  a.navigateHomeTab(6);surf(a);a.navigateHomeTab(5);surf(a);
  Assert.assertEquals(6,a.homeBackTab());a.onBackPressed();surf(a);
  Assert.assertEquals(6,a.currentHomeTab);a.onBackPressed();surf(a);
  Assert.assertEquals(0,a.currentHomeTab);Assert.assertTrue(a.tabHistory.isEmpty());
 }
 @Test public void archivesUseOneSettingsScene(){
  MainActivity a=launch("dark",100);a.data.reduceMotion=true;
  a.navigateHomeTab(6);surf(a);a.navigateHomeTab(4);surf(a);
  View root=a.root;
  a.settingsHub.gotoPage("data",1);surf(a);
  a.settingsHub.gotoPage("data/archives",1);surf(a);
  Assert.assertSame(root,a.root);Assert.assertEquals(4,a.currentHomeTab);
  Assert.assertEquals("data/archives",a.settingsRoute);
  a.onBackPressed();surf(a);Assert.assertEquals("data",a.settingsRoute);
  a.onBackPressed();surf(a);Assert.assertEquals("",a.settingsRoute);
  a.settingsHub.gotoPage("archives",1);surf(a);
  a.onBackPressed();surf(a);Assert.assertEquals("",a.settingsRoute);
  a.closeSettings();surf(a);Assert.assertEquals(6,a.currentHomeTab);
  a.onBackPressed();surf(a);Assert.assertEquals(0,a.currentHomeTab);
 }
 @Test @Config(qualifiers="w960dp-h600dp-land-mdpi") public void tabletArchivesNotSeparateNavigation(){
  MainActivity a=launch("dark",100);a.data.reduceMotion=true;a.navigateHomeTab(4);surf(a);
  Assert.assertTrue(a.settingsHub.splitMode);
  View root=a.root;a.settingsHub.gotoPage("archives",1);surf(a);
  Assert.assertSame(root,a.root);Assert.assertEquals("archives",a.settingsRoute);
  a.onBackPressed();surf(a);Assert.assertEquals("appearance",a.settingsHub.visibleRoute());
  a.closeSettings();surf(a);Assert.assertEquals(0,a.currentHomeTab);
 }
}
