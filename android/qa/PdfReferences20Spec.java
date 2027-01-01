package com.pocketgrimoire.v2.nativeapp;

import android.graphics.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class PdfReferences20Spec {
 @Test public void optionalReferenceSheetsAndPrintPolarity() throws Exception {
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  JSONArray script=ScriptTools.exportScript(ScriptTools.officialScript(a.data,"tb"));
  List<ScriptTools.RoleLine> roles=ScriptTools.roleLines(a.data,script);
  JSONObject meta=ScriptTools.meta(script);
  List<Picture> baseline=ScriptSheetPdf.preview(a,roles,meta,"light","simple",false);
  var first=new PdfExportOptions.Selection("light","simple","digital",true,false,false);
  var other=new PdfExportOptions.Selection("light","simple","digital",false,true,false);
  var split=new PdfExportOptions.Selection("light","simple","digital",false,false,true);
  Assert.assertTrue(ScriptSheetPdf.preview(a,roles,meta,first).size()>baseline.size());
  Assert.assertTrue(ScriptSheetPdf.preview(a,roles,meta,other).size()>baseline.size());
  Assert.assertEquals(baseline.size()+1,ScriptSheetPdf.preview(a,roles,meta,split).size());
  var all=new PdfExportOptions.Selection("dark","simple","print",true,true,true);
  Assert.assertEquals("light",all.theme);
  List<Picture> pages=ScriptSheetPdf.preview(a,roles,meta,all);
  Assert.assertTrue(pages.size()>=baseline.size()+4);
  File dir=new File(System.getProperty("probe.output"));
  for(int i=0;i<pages.size();i++){
   Bitmap b=Bitmap.createBitmap(595,842,Bitmap.Config.ARGB_8888);new Canvas(b).drawPicture(pages.get(i));
   try(FileOutputStream out=new FileOutputStream(new File(dir,"reference-print-"+(i+1)+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}
   if(i==pages.size()-1)Assert.assertEquals("Print background",Color.WHITE,b.getPixel(5,5));
   b.recycle();
  }
  // Native Android PdfDocument's backend is not implemented by this host renderer.
  // Actual PDF bytes are exercised by the signed APK emulator share test.
  a.finish();
 }
 @Test public void longHomebrewNightPaginates() throws Exception {
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  List<ScriptTools.RoleLine> roles=new ArrayList<>();
  JSONArray order=new JSONArray().put("dusk");
  for(int i=0;i<26;i++){
    String id="custom_"+i;order.put(id);
    JSONObject raw=new JSONObject().put("id",id).put("name","Custom "+i).put("team","townsfolk")
      .put("firstNightReminder","Wake this character. Choose a player. ".repeat(30));
    roles.add(new ScriptTools.RoleLine(id,"Custom "+i,"townsfolk","Test ability.",raw));
  }
  order.put("dawn");JSONObject meta=new JSONObject().put("name","Custom night pagination").put("firstNight",order);
  int base=ScriptSheetPdf.preview(a,roles,meta).size();
  List<Picture> result=ScriptSheetPdf.preview(a,roles,meta,new PdfExportOptions.Selection("light","simple","digital",true,false,false));
  Assert.assertTrue("Long custom reminders create multiple reference pages",result.size()>=base+3);
  a.finish();
 }
}
