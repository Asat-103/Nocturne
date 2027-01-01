package com.pocketgrimoire.v2.nativeapp;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Picture;
import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import com.google.zxing.common.BitMatrix;
import org.json.*;
import java.io.*;
import java.net.URLEncoder;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ScriptExportParity {
    private MainActivity app(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
            c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));return a;
    }
    private JSONArray mixed(int seed)throws Exception{
        Random r=new Random(seed);JSONArray source=new JSONArray();
        JSONObject m=new JSONObject().put("id","_meta").put("name","Script "+seed+" – தமிழில்").put("author","Author").put("notes","Public script notes")
            .put("catalogue_id","123").put("catalogue_version","v1").put("score",99).put("tags",new JSONArray().put("curated").put(3).put("homebrew"))
            .put("privateNotes","NOT PUBLIC").put("playerName","SECRET").put("script_type",seed%2==0?"Full":"wrong").put("bootlegger",new JSONArray().put("Rule"));
        source.put(m);source.put("chef").put(JSONObject.NULL).put(12);
        for(int i=0;i<280;i++){
            int kind=r.nextInt(5);
            if(kind==0){source.put("role"+i);continue;}
            if(kind==1){source.put(new JSONObject().put("id",i).put("name","bad"));continue;}
            if(kind==2){source.put(JSONObject.NULL);continue;}
            JSONObject jinx=new JSONObject().put("id","imp").put("reason","Reason "+i).put("private","SECRET");
            JSONObject special=new JSONObject().put("name","bag").put("type","selection").put("time","night").put("value",i).put("global",true).put("private","SECRET");
            JSONObject item=new JSONObject().put("id","role"+i).put("name","Role "+i).put("team","townsfolk").put("ability","Ability "+i)
                .put("image",new JSONArray().put("https://example.invalid/icon.png").put(123)).put("reminders",new JSONArray().put("Reminder").put(JSONObject.NULL))
                .put("jinxes",new JSONArray().put(jinx).put("not object")).put("special",new JSONArray().put(special))
                .put("firstNight",i).put("setup",i%2==0).put("privateNotes","SECRET").put("playerId","PRIVATE");
            source.put(item);
        }
        return source;
    }
    @Test public void exactPublicJsonBytes()throws Exception{
        Assert.assertEquals(LegacyScriptCodec.publicOnly(null).toString(),ScriptTools.publicOnly(null).toString());
        for(int seed=0;seed<24;seed++){
            JSONArray source=mixed(seed);String before=source.toString();
            Assert.assertArrayEquals(LegacyScriptCodec.publicOnly(source).toString().getBytes("UTF-8"),ScriptTools.publicOnly(source).toString().getBytes("UTF-8"));
            String expected=LegacyScriptCodec.exportScript(source).toString(),actual=ScriptTools.exportScript(source).toString();
            Assert.assertEquals(expected,actual);Assert.assertEquals(before,source.toString());Assert.assertFalse(actual.contains("SECRET"));Assert.assertFalse(actual.contains("privateNotes"));
            Assert.assertFalse(ScriptTools.meta(ScriptTools.exportScript(source)).has("catalogue_id"));
            Assert.assertTrue(ScriptTools.exportScript(source).length()<=250);
        }
        for(String name:new String[]{"  Fancy—தமிழ்! #1  ","!!!","A (B)-C_d.","\t\n","x".repeat(120),"a\u00a0b","123","Résumé"})Assert.assertEquals(LegacyScriptCodec.safe(name),ScriptTools.safe(name));
        JSONArray input=new JSONArray().put("chef").put(new JSONObject().put("id","_meta").put("name","Old")).put("imp");JSONObject left=new JSONObject().put("name","New"),right=new JSONObject(left.toString());
        JSONArray expected=LegacyScriptCodec.prependMeta(input,left),actual=ScriptTools.prependMeta(input,right);
        Assert.assertEquals(expected.toString(),actual.toString());Assert.assertSame(right,actual.getJSONObject(0));
    }
    @Test public void qrBytesAndEligibility()throws Exception{
        List<String> ids=Arrays.asList("chef","imp","washerwoman");
        for(String name:new String[]{"Trouble Brewing","A & B + C / D","தமிழ் Night","Skull 👻 – title","space  two"}){
            String old=LegacyPublicSheetQR.url(name,ids),now=PublicSheetQR.url(name,ids);Assert.assertEquals(old,now);
            for(int size:new int[]{64,144,512}){BitMatrix a=LegacyPublicSheetQR.matrix(old,size),b=PublicSheetQR.matrix(now,size);Assert.assertEquals(a,b);}
        }
        Set<String> official=new HashSet<>(Arrays.asList("chef","imp"));
        JSONArray basic=new JSONArray().put(new JSONObject().put("id","_meta").put("name","Basic")).put("chef").put("imp").put("chef").put(new JSONObject().put("id","imp"));
        ScriptExportCodec.QrPlan plan=ScriptExportCodec.INSTANCE.qrPlan(basic,official);
        Assert.assertTrue(plan.getEligible());Assert.assertEquals(Arrays.asList("chef","imp"),plan.getIds());
        for(JSONArray bad:Arrays.asList(
            new JSONArray().put("chef").put("homebrew"),
            new JSONArray().put(new JSONObject().put("id","chef").put("ability","Override")),
            new JSONArray().put(new JSONObject().put("id","_meta").put("bootlegger",new JSONArray().put("rule"))).put("chef"),
            new JSONArray().put(new JSONObject().put("id","_meta").put("firstNight",new JSONArray())).put("chef"),
            new JSONArray().put(new JSONObject().put("id","_meta").put("otherNight",new JSONArray())).put("imp"),
            new JSONArray()
        )) Assert.assertFalse(ScriptExportCodec.INSTANCE.qrPlan(bad,official).getEligible());
    }
    @Test public void pdfChoiceModelParity(){
        for(String theme:new String[]{"light","dark","amoled","midnight","unknown",null})
        for(String style:new String[]{"simple","fancy","unknown",null})
        for(String output:new String[]{"digital","print","unknown",null}){
            LegacyPdfExportOptions.Selection old=new LegacyPdfExportOptions.Selection(theme,style,output);
            PdfExportOptions.Selection now=new PdfExportOptions.Selection(theme,style,output);
            Assert.assertEquals(old.theme,now.theme);Assert.assertEquals(old.preferredTheme,now.preferredTheme);Assert.assertEquals(old.style,now.style);Assert.assertEquals(old.output,now.output);Assert.assertEquals(old.print(),now.print());Assert.assertEquals(old.suffix(),now.suffix());
            PdfExportOptions.Selection roundtrip=new PdfExportOptions(now).selection();Assert.assertEquals(now.theme,roundtrip.theme);Assert.assertEquals(now.preferredTheme,roundtrip.preferredTheme);
        }
    }
    private void rolesEqual(GrimoireData data,List<ScriptTools.RoleLine> expected,List<ScriptTools.RoleLine> actual){
        Assert.assertEquals(expected.size(),actual.size());
        for(int i=0;i<expected.size();i++){
            ScriptTools.RoleLine l=expected.get(i),r=actual.get(i);Assert.assertEquals(l.id,r.id);Assert.assertEquals(l.name,r.name);Assert.assertEquals(l.team,r.team);Assert.assertEquals(l.ability,r.ability);Assert.assertEquals(l.raw.toString(),r.raw.toString());
            Assert.assertEquals(LegacyScriptCodec.publicRole(data,l).raw.toString(),ScriptTools.publicRole(data,r).raw.toString());
        }
    }
    @Test public void publicRoleAndPrivateGrimParity()throws Exception{
        MainActivity a=app();GrimoireData data=a.data;data.resetGame();
        JSONObject privateChef=GrimoireData.cloneObj(data.official.get("chef").raw);privateChef.put("ability","SESSION PRIVATE OVERRIDE");data.roles.put("chef",new GrimoireData.Role(privateChef));
        JSONArray script=new JSONArray().put(new JSONObject().put("id","_meta").put("name","Public")).put("chef").put(new JSONObject().put("id","imp").put("ability","Explicit published override"))
                .put(new JSONObject().put("id","homebrew").put("name","H").put("ability","Public homebrew").put("team","invalid")).put("unknown");
        List<ScriptTools.RoleLine> now=ScriptTools.roleLines(data,script);rolesEqual(data,LegacyScriptCodec.roleLines(data,script),now);
        Assert.assertNotEquals("SESSION PRIVATE OVERRIDE",now.get(0).ability);Assert.assertEquals("other",now.get(2).team);
        data.players.add(new GrimoireData.Player("Seat one","drunk","fortuneteller",false));data.players.add(new GrimoireData.Player("Seat two","imp","imp",true));
        data.players.get(0).notes="SECRET NOTE";data.players.get(1).dead=true;data.notes="SECRET ST NOTES";data.day=3;
        JSONObject old=LegacyScriptCodec.grimExport(data),current=ScriptTools.grimExport(data);Instant.parse(current.optString("date"));
        old.remove("date");current.remove("date");Assert.assertEquals(old.toString(),current.toString());Assert.assertFalse(current.toString().contains("SECRET"));Assert.assertFalse(current.toString().contains("drunk"));
        Assert.assertEquals("fortuneteller",current.getJSONArray("players").getJSONObject(0).getJSONObject("suspectedRole").getString("id"));
        a.finish();
    }
    private int[] pixels(Picture picture){
        Bitmap b=Bitmap.createBitmap(420,600,Bitmap.Config.ARGB_8888);
        new Canvas(b).drawPicture(picture,new Rect(0,0,420,600));
        int[] result=new int[420*600];b.getPixels(result,0,420,0,0,420,600);b.recycle();return result;
    }
    @Test public void actualPdfPictureParityAcrossThemesAndDuplex()throws Exception{
        MainActivity a=app();int pairs=0;
        for(String edition:Arrays.asList("tb","bmr","snv")){
            JSONArray source=ScriptTools.officialScript(a.data,edition);
            JSONArray oldScript=LegacyScriptCodec.exportScript(source),newScript=ScriptTools.exportScript(source);
            List<ScriptTools.RoleLine> oldRoles=LegacyScriptCodec.roleLines(a.data,oldScript),newRoles=ScriptTools.roleLines(a.data,newScript);rolesEqual(a.data,oldRoles,newRoles);
            JSONObject oldMeta=LegacyScriptCodec.meta(oldScript),newMeta=ScriptTools.meta(newScript);
            for(String style:Arrays.asList("simple","fancy"))for(String theme:Arrays.asList("light","dark","amoled")){
                List<Picture> before=ScriptSheetPdf.preview(a,oldRoles,oldMeta,theme,style,false),after=ScriptSheetPdf.preview(a,newRoles,newMeta,theme,style,false);
                Assert.assertFalse(before.isEmpty());Assert.assertEquals(before.size(),after.size());
                for(int i=0;i<before.size();i++)Assert.assertArrayEquals(edition+" "+theme+" "+style+" page "+i,pixels(before.get(i)),pixels(after.get(i)));
                pairs++;
            }
            for(String style:Arrays.asList("simple","fancy")){
                LegacyPdfExportOptions.Selection oldChoice=new LegacyPdfExportOptions.Selection("dark",style,"print");PdfExportOptions.Selection nowChoice=new PdfExportOptions.Selection("dark",style,"print");
                List<Picture> before=ScriptSheetPdf.preview(a,oldRoles,oldMeta,oldChoice.theme,oldChoice.style,oldChoice.print()),after=ScriptSheetPdf.preview(a,newRoles,newMeta,nowChoice.theme,nowChoice.style,nowChoice.print());
                Assert.assertTrue(before.size()>=2);Assert.assertEquals(before.size(),after.size());
                for(int i=0;i<before.size();i++)Assert.assertArrayEquals(edition+" print "+style+" page "+i,pixels(before.get(i)),pixels(after.get(i)));
                pairs++;
            }
        }
        Assert.assertEquals(24,pairs);System.out.println("24 actual PDF Picture comparison pairs passed");a.finish();
    }
}
/** Frozen Alpha03 Java behavior oracle. Production never references this class. */
final class LegacyScriptCodec {
  static final Set<String> META_KEYS=new HashSet<>(Arrays.asList("id","name","author","logo","hideTitle","background","almanac","bootlegger","firstNight","otherNight","script_type","notes","tags","catalogue_id","catalogue_version","score"));
  static final Set<String> ROLE_KEYS=new HashSet<>(Arrays.asList("id","name","team","ability","image","edition","flavor","reminders","remindersGlobal","globalReminders","firstNight","otherNight","firstNightReminder","otherNightReminder","setup","jinxes","special","creator","source_url","icon_credit"));
  static JSONObject meta(JSONArray arr){for(int i=0;i<arr.length();i++){JSONObject o=arr.optJSONObject(i);if(o!=null&&"_meta".equals(o.optString("id")))return o;}return new JSONObject();}
  static JSONArray prependMeta(JSONArray arr,JSONObject m){JSONArray out=new JSONArray();try{m.put("id","_meta");}catch(Exception ignored){}out.put(m);for(int i=0;i<arr.length();i++)if(!"_meta".equals(GrimoireData.idOf(arr.opt(i))))out.put(arr.opt(i));return out;}
  static JSONArray cleanStrings(JSONArray a){JSONArray b=new JSONArray();if(a!=null)for(int i=0;i<Math.min(a.length(),250);i++)if(a.opt(i) instanceof String)b.put(a.opt(i));return b;}
  static Object cleanField(String k,Object v,boolean isMeta){
    if(k.equals("script_type"))return v instanceof String&&(v.equals("Full")||v.equals("Teensyville"))?v:null;
    if(v instanceof String||v instanceof Boolean||v instanceof Number)return v;
    if(!(v instanceof JSONArray))return null;JSONArray a=(JSONArray)v;
    if((k.equals("jinxes")||k.equals("special"))&&!isMeta){
      JSONArray out=new JSONArray();Set<String> keys=k.equals("jinxes")?new HashSet<>(Arrays.asList("id","reason")):new HashSet<>(Arrays.asList("name","type","time","value","global"));
      for(int i=0;i<Math.min(a.length(),250);i++){JSONObject x=a.optJSONObject(i);if(x==null)continue;JSONObject y=new JSONObject();for(String field:keys){Object val=x.opt(field);if(val instanceof String||val instanceof Number||val instanceof Boolean)try{y.put(field,val);}catch(Exception ignored){}}out.put(y);}return out;
    }
    if(Arrays.asList("tags","image","bootlegger","firstNight","otherNight","reminders","remindersGlobal","globalReminders").contains(k))return cleanStrings(a);return null;
  }
  public static JSONArray publicOnly(JSONArray source){
    JSONArray out=new JSONArray();if(source==null)return out;
    for(int i=0;i<Math.min(source.length(),250);i++){Object e=source.opt(i);if(e instanceof String){out.put(e);continue;}if(!(e instanceof JSONObject))continue;JSONObject o=(JSONObject)e;if(!(o.opt("id") instanceof String))continue;boolean isMeta="_meta".equals(o.optString("id"));
      JSONObject clean=new JSONObject();for(String k:isMeta?META_KEYS:ROLE_KEYS){Object value=cleanField(k,o.opt(k),isMeta);if(value!=null)try{clean.put(k,value);}catch(Exception ignored){}}
      out.put(clean);
    }return out;
  }
  static JSONArray exportScript(JSONArray source){JSONArray result=publicOnly(source);JSONObject m=meta(result);for(String key:new String[]{"catalogue_id","catalogue_version","score","tags"})m.remove(key);return result;}
  static String safe(String name){String s=name.replaceAll("[^A-Za-z0-9 ._()\u002D]","").trim();if(s.isEmpty())s="Clocktower script";return s.substring(0,Math.min(75,s.length()));}
  static JSONObject grimExport(GrimoireData data){
    JSONObject game=new JSONObject();JSONArray players=new JSONArray();
    GrimoireData.put(game,"script",data.scriptName);GrimoireData.put(game,"date",java.time.Instant.now().toString());GrimoireData.put(game,"day",Math.max(1,data.day));
    for(GrimoireData.Player p:data.players){JSONObject item=new JSONObject(),role=new JSONObject();GrimoireData.Role shown=data.displayRole(p);GrimoireData.put(role,"id",shown==null?p.perceived:shown.id);
      GrimoireData.put(item,"tokens",new JSONArray());GrimoireData.put(item,"name",p.name);GrimoireData.put(item,"me",false);GrimoireData.put(item,"dead",p.dead);GrimoireData.put(item,"id",p.uid);GrimoireData.put(item,"suspectedRole",role);players.put(item);}
    GrimoireData.put(game,"players",players);return game;
  }
  static GrimoireData.Role publicRole(GrimoireData data,ScriptTools.RoleLine line){GrimoireData.Role known=data.official.get(line.id);JSONObject raw=known==null?new JSONObject():GrimoireData.cloneObj(known.raw);Iterator<String> it=line.raw.keys();while(it.hasNext()){String k=it.next();GrimoireData.put(raw,k,line.raw.opt(k));}GrimoireData.put(raw,"id",line.id);GrimoireData.put(raw,"name",line.name);GrimoireData.put(raw,"team",line.team);GrimoireData.put(raw,"ability",line.ability);return new GrimoireData.Role(raw);}
  static List<ScriptTools.RoleLine> roleLines(GrimoireData data,JSONArray script){
    List<ScriptTools.RoleLine> out=new ArrayList<>();for(int i=0;i<script.length();i++){
      Object x=script.opt(i);String id=GrimoireData.idOf(x);if(id.isEmpty()||id.equals("_meta"))continue;
      // Only the official public catalogue plus explicit script override, never data.roles (which can contain current session overrides).
      GrimoireData.Role r=data.official.get(id);JSONObject o=x instanceof JSONObject?(JSONObject)x:new JSONObject();
      String name=o.optString("name",r==null?id:r.name),team=o.optString("team",r==null?"other":r.team),ability=o.optString("ability",r==null?"Refer to the script character definition.":r.ability);
      if(!Arrays.asList(ScriptTools.TEAMS).contains(team))team="other";
      out.add(new ScriptTools.RoleLine(id,name,team,ability,o));
    }return out;
  }
}
final class LegacyPublicSheetQR {
 static String url(String name,List<String> ids)throws UnsupportedEncodingException{
   return "https://www.pocketgrimoire.co.uk/en_GB/sheet?name="+URLEncoder.encode(name,"UTF-8")+"&characters="+URLEncoder.encode(String.join(",",ids),"UTF-8");
 }
 static com.google.zxing.common.BitMatrix matrix(String payload,int size)throws com.google.zxing.WriterException{
   java.util.Map<com.google.zxing.EncodeHintType,Object> hints=new java.util.EnumMap<>(com.google.zxing.EncodeHintType.class);
   hints.put(com.google.zxing.EncodeHintType.ERROR_CORRECTION,com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M);
   hints.put(com.google.zxing.EncodeHintType.CHARACTER_SET,"UTF-8");
   hints.put(com.google.zxing.EncodeHintType.MARGIN,4);
   return new com.google.zxing.qrcode.QRCodeWriter().encode(payload,com.google.zxing.BarcodeFormat.QR_CODE,size,size,hints);
 }
}

final class LegacyPdfExportOptions {
 static final String[] THEMES={"light","dark","amoled"},STYLES={"simple","fancy"},OUTPUTS={"digital","print"};
 static String choice(String[] allowed,String value,String fallback){return Arrays.asList(allowed).contains(value)?value:fallback;}
 static final class Selection {
  final String theme,style,output,preferredTheme;
  Selection(String theme,String style,String output){this.preferredTheme=choice(THEMES,"midnight".equals(theme)?"amoled":theme,"light");this.style=choice(STYLES,style,"simple");this.output=choice(OUTPUTS,output,"digital");this.theme=print()?"light":preferredTheme;}
  boolean print(){return "print".equals(output);}
  String suffix(){return print()?"-print":"";}
 }
 private int theme,style,output;
 LegacyPdfExportOptions(GrimoireData data){this(new Selection(data.pdfTheme,data.pdfStyle,data.pdfOutput));}
 LegacyPdfExportOptions(Selection initial){theme=index(THEMES,initial.preferredTheme);style=index(STYLES,initial.style);output=index(OUTPUTS,initial.output);}
 private static int index(String[] xs,String s){return Math.max(0,Arrays.asList(xs).indexOf(s));}
 Selection selection(){return new Selection(THEMES[theme],STYLES[style],OUTPUTS[output]);}
 static Selection digital(GrimoireData data){return new Selection(data.pdfTheme,data.pdfStyle,"digital");}
 private void caption(Activity a,LinearLayout box,String label){TextView t=ScriptTools.t(a,label,13,MainActivity.GOLD,true);if(android.os.Build.VERSION.SDK_INT>=28)t.setAccessibilityHeading(true);ScriptTools.add(box,t,8);}
 private void segments(Activity a,LinearLayout box,AnimatedSegments control){ScriptTools.add(box,control,4);LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)control.getLayoutParams();p.height=Math.max(ScriptTools.dp(a,48),Math.round(48*a.getResources().getDisplayMetrics().density));control.setLayoutParams(p);}
 static void defaultControls(MainActivity h,LinearLayout panel){
  h.sectionSubheading(panel,"Default output");TextView note=h.text("",12,MainActivity.MUTED,false);LinearLayout themes=h.vertical();TextView printLight=h.text("Light · print-friendly",13,MainActivity.GOLD,true);
  Runnable refresh=()->{boolean print="print".equals(h.data.pdfOutput);note.setText(print?"Print uses Light to save ink; reverse cover included.":"Choose output, theme and style per export.");themes.setVisibility(print?View.GONE:View.VISIBLE);printLight.setVisibility(print?View.VISIBLE:View.GONE);};
  h.pdfSelector(panel,OUTPUTS,new String[]{"Digital","Print"},h.data.pdfOutput,"PDF default output",v->{h.data.pdfOutput=v;refresh.run();},8);h.add(panel,note,-1,-2,5);h.insetDivider(panel,6);h.sectionSubheading(panel,"Page theme");h.pdfSelector(themes,THEMES,new String[]{"Light","Dark","AMOLED"},h.data.pdfTheme,"PDF theme",v->h.data.pdfTheme=v,8);h.add(panel,themes,-1,-2,0);h.add(panel,printLight,-1,-2,8);refresh.run();
 }
 View content(Activity a){return content(a,()->{}); }
 View content(Activity a,Runnable changed){
  LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
  caption(a,box,"PDF output");TextView guidance=ScriptTools.t(a,"",12,MainActivity.MUTED,false);LinearLayout themes=new LinearLayout(a);themes.setOrientation(LinearLayout.VERTICAL);TextView printLight=ScriptTools.t(a,"Light · print-friendly",13,MainActivity.GOLD,false);Runnable refresh=()->{guidance.setText(output==1?"Double-sided · flip on long edge. Print uses Light to save ink.":"Roster pages only");themes.setVisibility(output==1?View.GONE:View.VISIBLE);printLight.setVisibility(output==1?View.VISIBLE:View.GONE);};
  AnimatedSegments kind=new AnimatedSegments(a,new String[]{"Digital","Print"},null,output,i->{output=i;refresh.run();changed.run();}).setContentDescriptions(new String[]{"PDF output Digital","PDF output Print"});
  segments(a,box,kind);refresh.run();ScriptTools.add(box,guidance,4);
  caption(a,box,"PDF theme");segments(a,themes,new AnimatedSegments(a,new String[]{"Light","Dark","AMOLED"},null,theme,i->{theme=i;changed.run();}).setContentDescriptions(new String[]{"PDF theme Light","PDF theme Dark","PDF theme AMOLED"}));box.addView(themes);ScriptTools.add(box,printLight,8);refresh.run();
  caption(a,box,"PDF style");segments(a,box,new AnimatedSegments(a,new String[]{"Simple","Fancy"},null,style,i->{style=i;changed.run();}).setContentDescriptions(new String[]{"PDF style Simple","PDF style Fancy"}));
  return box;
 }
}
