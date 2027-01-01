package com.pocketgrimoire.v2.nativeapp;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.view.View;
import android.widget.ImageView;
import com.google.zxing.*;
import com.google.zxing.common.*;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w960dp-h600dp-land-xhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ThemedQr16Spec {
 static String decode(Bitmap b)throws Exception{
  int w=b.getWidth(),h=b.getHeight();int[] pixels=new int[w*h];b.getPixels(pixels,0,w,0,0,w,h);
  RGBLuminanceSource source=new RGBLuminanceSource(w,h,pixels);
  try{return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText();}
  catch(NotFoundException needsInversion){return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(source.invert()))).getText();}
 }
 @Test public void accentSolidQuietZoneAndEveryPaletteDecode()throws Exception{
  Context c=RuntimeEnvironment.getApplication();int checks=0;
  String payload="https://nocturne.invalid/town/ABCD-1234?invite=ordinary-test-fixture";
  BitMatrix matrix=ThemedQr.encode(payload);int count=matrix.getWidth();
  for(String theme:List.of("dark","light","midnight"))for(String backdrop:AppearanceDesign.BACKGROUNDS)for(String accent:AppearanceDesign.ACCENTS){
    int bg=AppearanceDesign.backgroundRoles(theme,backdrop)[0],ink=AppearanceDesign.accentFor(c,accent,theme,backdrop);
    for(int size:new int[]{127,270,512}){
      Bitmap b=ThemedQr.render(matrix,size,ink,bg);int scale=Math.max(1,size/(count+4));int offset=(size-count*scale)/2;
      Assert.assertEquals(bg,b.getPixel(0,0));
      Assert.assertEquals(bg,b.getPixel(offset+2*scale,offset+2*scale));
      int fg=ThemedQr.ink(ink,bg);
      if(AppearanceDesign.contrast(ink,bg)>=4.7)Assert.assertEquals("exact app accent",ink,fg);
      Assert.assertTrue("safe module contrast",AppearanceDesign.contrast(fg,bg)>=4.69);
      for(int y=0;y<count;y++)for(int x=0;x<count;x++)Assert.assertEquals(matrix.get(x,y)?fg:bg,b.getPixel(offset+x*scale,offset+y*scale));
      Assert.assertEquals(payload,decode(b));checks++;
      if(backdrop.equals("classic")&&accent.equals("gold")&&size==512)try(FileOutputStream out=new FileOutputStream(new File(System.getProperty("probe.output"),"themed-qr-"+theme+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}
      b.recycle();
    }
  }
  System.out.println("Themed QR decode: "+checks+" theme/palette/size combinations");
 }
 @Test public void tabletQrDrawableCappedAndCentered()throws Exception{
  Context c=RuntimeEnvironment.getApplication();int priorBg=MainActivity.BG,priorGold=MainActivity.GOLD;
  try{
   MainActivity.BG=0xff120e19;MainActivity.GOLD=0xffe5c17b;
   String payload="https://nocturne.invalid/test";
   ImageView view=ThemedQr.image(c,payload,720,"Test QR");
   int w=1500,h=900;view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));view.layout(0,0,w,h);
   Bitmap b=((BitmapDrawable)view.getDrawable()).getBitmap();int cap=Math.round(300*c.getResources().getDisplayMetrics().density);
   Assert.assertTrue(b.getWidth()<=cap);Assert.assertEquals(Math.min(cap,h),b.getWidth());Assert.assertEquals(ImageView.ScaleType.CENTER,view.getScaleType());Assert.assertEquals(payload,decode(b));
   Assert.assertTrue(view.performClick());Bitmap alternate=((BitmapDrawable)view.getDrawable()).getBitmap();Assert.assertEquals(MainActivity.GOLD,alternate.getPixel(0,0));int[] normal=new int[alternate.getWidth()*alternate.getHeight()];alternate.getPixels(normal,0,alternate.getWidth(),0,0,alternate.getWidth(),alternate.getHeight());Assert.assertEquals(payload,new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(alternate.getWidth(),alternate.getHeight(),normal)))).getText());Assert.assertTrue(view.performClick());
   int small=250;view.measure(View.MeasureSpec.makeMeasureSpec(small,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(small,View.MeasureSpec.EXACTLY));view.layout(0,0,small,small);
   Assert.assertEquals(small,((BitmapDrawable)view.getDrawable()).getBitmap().getWidth());
  }finally{MainActivity.BG=priorBg;MainActivity.GOLD=priorGold;}
 }
}
