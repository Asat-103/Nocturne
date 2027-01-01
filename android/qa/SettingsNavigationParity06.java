package com.pocketgrimoire.v2.nativeapp;
import android.graphics.Bitmap;import android.graphics.Canvas;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.nio.file.*;import java.security.*;import java.nio.ByteBuffer;import java.util.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.RobolectricTestRunner;import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class SettingsNavigationParity06 extends Visual {
 String hash(View view)throws Exception{Bitmap b=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);view.draw(new Canvas(b));int[] p=new int[b.getWidth()*b.getHeight()];b.getPixels(p,0,b.getWidth(),0,0,b.getWidth(),b.getHeight());ByteBuffer bytes=ByteBuffer.allocate(p.length*4);bytes.asIntBuffer().put(p);String sum=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.array()));b.recycle();return sum;}
 void record(MainActivity a,String key)throws Exception{View v=surf(a);String sum=hash(v);Path path=Path.of(System.getProperty("probe.output"),key+".sha");Files.createDirectories(path.getParent());Files.writeString(path,sum+"\n");String ref=System.getProperty("settings.reference");if(ref!=null)Assert.assertEquals(key,Files.readString(Path.of(ref,key+".sha")).trim(),sum);shot(a,key);System.out.println(key+" "+sum);}
 void routes(String prefix,String theme,int scale)throws Exception{
  MainActivity a=launch(theme,scale);a.data.cornerStyle="pill";a.currentHomeTab=4;a.settingsRoute="";a.showHome();surf(a);
  record(a,prefix+"-root");for(String route:List.of("appearance/colours","appearance/surface","appearance/typography","personalization","grimoire","scripts","data","about")){
   a.settingsHub.gotoPage(route,1);surf(a);Assert.assertNotNull(a.settingsHub.scroller());Assert.assertNotNull(surf(a).findViewWithTag("settings-page:"+route));record(a,prefix+"-"+route.replace('/','-'));
  }
  a.settingsHub.gotoPage("appearance/surface",1);surf(a);SeekBar slider=surf(a).findViewWithTag("corner-style-slider");Assert.assertNotNull(slider);
  String before=a.data.cornerStyle;slider.setProgress(1);idle();Assert.assertEquals(before,a.data.cornerStyle);
  BundleCompat.change(slider,2f);idle();Assert.assertEquals(CornerStyles.KEYS[2],a.data.cornerStyle);
  a.settingsHub.gotoPage("appearance/typography",1);surf(a);View ui=find(surf(a),"Interface and text scale");Assert.assertTrue(ui instanceof SeekBar);BundleCompat.change((SeekBar)ui,4f);idle();Assert.assertEquals(120,a.data.uiScale);
  a.settingsHub.gotoPage("appearance/colours",1);surf(a);Assert.assertTrue(a.settingsHub.child());Assert.assertTrue(a.settingsHub.back());surf(a);Assert.assertEquals("appearance",a.settingsRoute);
 }
 static class BundleCompat{static void change(SeekBar s,float n){android.os.Bundle b=new android.os.Bundle();b.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,n);Assert.assertTrue(s.performAccessibilityAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),b));}}
 @Test public void phone()throws Exception{routes("phone","dark",100);}
 @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi")public void expanded()throws Exception{routes("tablet","light",100);}
}
