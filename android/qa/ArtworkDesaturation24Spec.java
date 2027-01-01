package com.pocketgrimoire.v2.nativeapp;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.widget.ImageView;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ArtworkDesaturation24Spec {
 @Test public void equalStrengthPigmentsStayEqualAndAlphaIsUnchanged(){
  Assert.assertEquals(0xff808080,ArtworkDesaturation.pixel(0xffff0000));
  Assert.assertEquals(0xff808080,ArtworkDesaturation.pixel(0xff00ff00));
  Assert.assertEquals(0xff808080,ArtworkDesaturation.pixel(0xff0000ff));
  Assert.assertEquals(0x84919191,ArtworkDesaturation.pixel(0x84e84a3a));
  Assert.assertEquals(0xffacacac,ArtworkDesaturation.pixel(0xffacacac));
 }
 @Test public void cachedRasterPreservesColorOriginalAndTransparentEdge(){
  Bitmap b=Bitmap.createBitmap(2,1,Bitmap.Config.ARGB_8888);b.setPixel(0,0,0xffff0000);b.setPixel(1,0,0x00000000);
  Bitmap mono=ArtworkDesaturation.bitmap(b);Assert.assertSame(mono,ArtworkDesaturation.bitmap(b));Assert.assertEquals(0xff808080,mono.getPixel(0,0));Assert.assertEquals(0,mono.getPixel(1,0));Assert.assertEquals(0xffff0000,b.getPixel(0,0));
 }
 @Test public void roleArtworkReusesRasterThroughAdjacentPixelSizes(){
  GrimoireData d=new GrimoireData(RuntimeEnvironment.getApplication());GrimoireData.Role r=d.role("imp");
  Assert.assertNotNull(r);Bitmap first=d.roleArtAt(r,"evil",65);Assert.assertNotNull(first);Assert.assertSame(first,d.roleArtAt(r,"evil",71));Assert.assertSame(ArtworkDesaturation.bitmap(first),ArtworkDesaturation.bitmap(d.roleArtAt(r,"evil",71)));
 }
 @Test public void toggleAndAsyncReplacementPreserveLatestAndDeadGrayPolicy(){
  ImageView v=new ImageView(RuntimeEnvironment.getApplication());Bitmap blue=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);blue.eraseColor(0xff0000ff);v.setImageBitmap(blue);
  ArtworkDesaturation.apply(v,true,false);Assert.assertEquals(0xff808080,((BitmapDrawable)v.getDrawable()).getBitmap().getPixel(0,0));
  Bitmap red=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);red.eraseColor(0xffff0000);v.setImageBitmap(red);ArtworkDesaturation.refreshedArt(v);
  Assert.assertEquals(0xff808080,((BitmapDrawable)v.getDrawable()).getBitmap().getPixel(0,0));
  ArtworkDesaturation.apply(v,false,false);Assert.assertSame(red,((BitmapDrawable)v.getDrawable()).getBitmap());
  ArtworkDesaturation.apply(v,false,true);ArtworkDesaturation.refresh(v,false);Assert.assertEquals(0xff808080,((BitmapDrawable)v.getDrawable()).getBitmap().getPixel(0,0));
 }
}
