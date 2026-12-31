package com.pocketgrimoire.v2.nativeapp;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class TownQrScanner16Spec {
 @Test public void exactQrLumaAcrossOrientations() throws Exception {
  String payload="nocturne://join?invite=fixture%3Aexample";
  for(int size:new int[]{128,192,320}) {
   BitMatrix matrix=new QRCodeWriter().encode(payload,BarcodeFormat.QR_CODE,size,size);
   for(int rotation=0;rotation<4;rotation++)for(boolean inverted:new boolean[]{false,true}){
    byte[] luma=new byte[size*size];
    for(int y=0;y<size;y++)for(int x=0;x<size;x++){
     int sx=x,sy=y;
     if(rotation==1){sx=y;sy=size-1-x;}else if(rotation==2){sx=size-1-x;sy=size-1-y;}
     else if(rotation==3){sx=size-1-y;sy=x;}
     boolean black=matrix.get(sx,sy)^inverted;luma[y*size+x]=(byte)(black?0:255);
    }
    Assert.assertEquals(payload,TownQrScanner.decodeQrLuma(luma,size,size));
   }
  }
  Assert.assertEquals("",TownQrScanner.decodeQrLuma(null,128,128));
  Assert.assertEquals("",TownQrScanner.decodeQrLuma(new byte[16],128,128));
 }
 @Test public void foreignOrPartialInviteNeverAccepted(){
  for(String invalid:Arrays.asList(null,"","https://example.invalid/invitation","simplex:/invitation#partial",
      "nocturne-town:","nocturne-town:https://example.invalid/partial",
      "nocturne://join?invite=x&unexpected=y","nocturne://join?invite=x&invite=y",
      "nocturne-town:bad\nlink","nocturne://join?invite=x#fragment"))
     Assert.assertEquals("",TownQrScanner.canonicalInvite(invalid));
 }
}
