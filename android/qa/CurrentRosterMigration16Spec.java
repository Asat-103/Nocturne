package com.pocketgrimoire.v2.nativeapp;
import android.graphics.*;
import android.view.View;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.security.*;
import java.nio.charset.StandardCharsets;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CurrentRosterMigration16Spec {
 @Test public void currentFittedRosterExactPixels() throws Exception {
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;
  List<ScriptTools.RoleLine> roles=ScriptTools.roleLines(a.data,ScriptTools.officialScript(a.data,"tb"));
  List<String> hashes=new ArrayList<>();
  for(boolean info:new boolean[]{false,true})for(int width:new int[]{a.dp(250),a.dp(410),a.dp(650)}){
   ScriptTools.RosterOverview roster=new ScriptTools.RosterOverview(a,roles,a.dp(480),info);
   for(int cap:new int[]{a.dp(480),a.dp(320)}){
    roster.setCapHeight(cap);
    roster.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
    roster.layout(0,0,roster.getMeasuredWidth(),roster.getMeasuredHeight());
    int w=roster.getWidth(),h=roster.getHeight();
    Bitmap raster=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);roster.draw(new Canvas(raster));
    int[] p=new int[w*h];raster.getPixels(p,0,w,0,0,w,h);
    ByteBuffer bytes=ByteBuffer.allocate(8+p.length*4).putInt(w).putInt(h);
    for(int color:p)bytes.putInt(color);
    hashes.add(info+" "+width+" "+cap+" "+h+" "+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.array())));
    raster.recycle();
   }
  }
  Assert.assertEquals(12,hashes.size());
  try(PrintWriter p=new PrintWriter(new File(System.getProperty("probe.output"),"current-roster-sha256.txt"),StandardCharsets.UTF_8)){for(String row:hashes)p.println(row);}
  a.finish();
 }
}
