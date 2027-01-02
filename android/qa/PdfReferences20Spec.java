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
  Assert.assertEquals("Player and Storyteller by default",2,baseline.size());
  Assert.assertEquals(baseline.size()+1,ScriptSheetPdf.preview(a,roles,meta,first).size());
  Assert.assertEquals(baseline.size()+1,ScriptSheetPdf.preview(a,roles,meta,other).size());
  Assert.assertEquals("Split table always included in the Storyteller sheet",baseline.size(),ScriptSheetPdf.preview(a,roles,meta,split).size());
  var both=new PdfExportOptions.Selection("light","simple","digital",true,true,false);
  Assert.assertEquals("Detailed night orders occupy independent sheets",baseline.size()+2,ScriptSheetPdf.preview(a,roles,meta,both).size());
  var all=new PdfExportOptions.Selection("dark","simple","print",true,true,true);
  Assert.assertEquals("light",all.theme);
  List<Picture> pages=ScriptSheetPdf.preview(a,roles,meta,all);
  Assert.assertEquals("Print has Player, Storyteller and two detailed night pages; no filler logo",4,pages.size());
  Assert.assertEquals(pages.size(),ScriptSheetPdf.imagePages(a,roles,meta,all).size());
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
    Assert.assertEquals(edition+" "+theme+" baseline",2,base.size());
    Assert.assertEquals(edition+" "+theme,base.size()+2,pages.size());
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
  Assert.assertEquals("Small table is embedded in Storyteller sheet",2,base.size());
  Assert.assertEquals(base.size(),ScriptSheetPdf.preview(a,tiny,meta,table).size());
  a.finish();
 }
 @Test public void storytellerRailOrientationAndGeneratedPages() throws Exception {
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  JSONArray script=ScriptTools.exportScript(ScriptTools.officialScript(a.data,"tb"));
  List<ScriptTools.RoleLine> roles=ScriptTools.roleLines(a.data,script);
  JSONObject meta=ScriptTools.meta(script);
  var digital=new PdfExportOptions.Selection("light","simple","digital",false,false,false);
  var print=new PdfExportOptions.Selection("light","simple","print",false,false,false);
  List<Picture> d=ScriptSheetPdf.preview(a,roles,meta,digital),p=ScriptSheetPdf.imagePages(a,roles,meta,print);
  Assert.assertEquals(2,d.size());Assert.assertEquals(2,p.size());
  Bitmap ds=bitmap(d.get(1)),ps=bitmap(p.get(1));
  // The rail outer area excludes the vertical divider. Digital starts at the top;
  // the print rail is inverted at bottom right, while the left rail is unchanged.
  int digitalTop=ink(ds,540,105,583,380),digitalBottom=ink(ds,540,540,583,800);
  int printTop=ink(ps,540,105,583,380),printBottom=ink(ps,540,540,583,800);
  Assert.assertTrue("Digital begins at upper right",digitalTop>digitalBottom);
  Assert.assertTrue("Print begins at lower right",printBottom>printTop);
  Assert.assertTrue("Left rail stays upright",ink(ps,12,105,55,380)>ink(ps,12,540,55,800));
  for(Picture page:d){Bitmap b=bitmap(page);Assert.assertTrue("Nocturne credit at bottom on every page",ink(b,260,817,340,838)>20);b.recycle();}
  snapshot(ds,"beta5-storyteller-digital");snapshot(ps,"beta5-storyteller-print");
  Bitmap player=bitmap(d.get(0));snapshot(player,"beta5-player-digital");player.recycle();ds.recycle();ps.recycle();
  a.finish();
 }
 Bitmap bitmap(Picture p){Bitmap b=Bitmap.createBitmap(595,842,Bitmap.Config.ARGB_8888);new Canvas(b).drawPicture(p);return b;}
 int ink(Bitmap b,int x0,int y0,int x1,int y1){int n=0;for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){int c=b.getPixel(x,y);if(Color.red(c)<215||Color.green(c)<215||Color.blue(c)<215)n++;}return n;}
 void snapshot(Bitmap b,String name)throws Exception{try(FileOutputStream out=new FileOutputStream(new File(System.getProperty("probe.output"),name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}}
 @Test public void supportAndJinxAreOnStorytellerOnly() throws Exception {
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  List<ScriptTools.RoleLine> fixture=new ArrayList<>();
  fixture.add(new ScriptTools.RoleLine("imp","Imp","demon","The demon ability."));
  fixture.add(new ScriptTools.RoleLine("spy","Spy","minion","See the Grimoire.",new JSONObject().put("jinxes",new JSONArray().put(new JSONObject().put("id","imp").put("reason","The first completely custom test rule.")))));
  fixture.add(new ScriptTools.RoleLine("stormcatcher","Storm Catcher","fabled","The support ability."));
  JSONObject meta=new JSONObject().put("name","Fixture");
  List<Picture> first=ScriptSheetPdf.preview(a,fixture,meta);
  fixture.set(1,new ScriptTools.RoleLine("spy","Spy","minion","See the Grimoire.",new JSONObject().put("jinxes",new JSONArray().put(new JSONObject().put("id","imp").put("reason","An entirely different and much longer custom jinx rule applies only to the Storyteller.")))));
  List<Picture> second=ScriptSheetPdf.preview(a,fixture,meta);
  Assert.assertEquals(2,first.size());Assert.assertEquals(2,second.size());
  Bitmap f0=bitmap(first.get(0)),s0=bitmap(second.get(0)),f1=bitmap(first.get(1)),s1=bitmap(second.get(1));
  Assert.assertTrue("Jinx text belongs on the Storyteller sheet only",f0.sameAs(s0));Assert.assertFalse("Storyteller rules actually rendered",f1.sameAs(s1));
  snapshot(s1,"beta5-storyteller-jinx-support");f0.recycle();s0.recycle();f1.recycle();s1.recycle();a.finish();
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
