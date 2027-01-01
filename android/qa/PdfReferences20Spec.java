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
  Assert.assertTrue(ScriptSheetPdf.preview(a,roles,meta,split).size()<=baseline.size()+1);
  var both=new PdfExportOptions.Selection("light","simple","digital",true,true,false);
  Assert.assertEquals("Both night orders share a single sheet",baseline.size()+1,ScriptSheetPdf.preview(a,roles,meta,both).size());
  var all=new PdfExportOptions.Selection("dark","simple","print",true,true,true);
  Assert.assertEquals("light",all.theme);
  List<Picture> pages=ScriptSheetPdf.preview(a,roles,meta,all);
  int splitPageCount=ScriptSheetPdf.preview(a,roles,meta,split).size();
  Assert.assertEquals(splitPageCount+ScriptSheetPdf.printExtraPages(splitPageCount)+1,pages.size());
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
 @Test public void allOfficialNightOrdersFitOneSheet() throws Exception {
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  for(String edition:List.of("tb","bmr","snv")){
   JSONArray script=ScriptTools.exportScript(ScriptTools.officialScript(a.data,edition));
   List<ScriptTools.RoleLine> roles=ScriptTools.roleLines(a.data,script);
   JSONObject meta=ScriptTools.meta(script);
   for(String theme:List.of("light","dark","amoled")){
    List<Picture> base=ScriptSheetPdf.preview(a,roles,meta,theme,"simple",false);
    var both=new PdfExportOptions.Selection(theme,"simple","digital",true,true,false);
    List<Picture> pages=ScriptSheetPdf.preview(a,roles,meta,both);
    Assert.assertEquals(edition+" "+theme,base.size()+1,pages.size());
    if(theme.equals("light")){
      Bitmap b=Bitmap.createBitmap(595,842,Bitmap.Config.ARGB_8888);
      new Canvas(b).drawPicture(pages.get(pages.size()-1));
      try(FileOutputStream out=new FileOutputStream(new File(System.getProperty("probe.output"),edition+"-night-sheet.png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}
      b.recycle();
    }
   }
  }
  List<ScriptTools.RoleLine> tiny=List.of(new ScriptTools.RoleLine("custom","Custom","townsfolk","Test ability."));
  JSONObject meta=new JSONObject().put("name","Compact table").put("script_type","Teensyville");
  List<Picture> base=ScriptSheetPdf.preview(a,tiny,meta);
  var table=new PdfExportOptions.Selection("light","simple","digital",false,false,true);
  Assert.assertEquals("Small table is embedded, not a separate page",base.size(),ScriptSheetPdf.preview(a,tiny,meta,table).size());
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
