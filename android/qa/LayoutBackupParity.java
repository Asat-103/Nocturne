package com.pocketgrimoire.v2.nativeapp;
import android.content.*;import android.os.*;import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import java.nio.charset.StandardCharsets;import java.nio.file.*;import java.security.*;import java.util.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34) @LooperMode(LooperMode.Mode.PAUSED)
public class LayoutBackupParity {
 static String hash(String s)throws Exception{byte[] b=MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte x:b)out.append(String.format(Locale.ROOT,"%02x",x&255));return out.toString();}
 static void verify(String key,String data)throws Exception{String h=hash(data);Path p=Path.of(System.getProperty("probe.output"),key+".sha");Files.createDirectories(p.getParent());Files.writeString(p,h+"\n");String r=System.getProperty("layout.reference");if(r!=null)Assert.assertEquals(Files.readString(Path.of(r,key+".sha")).trim(),h);System.out.println(key+" "+h);}
 static void invalid(Runnable r){try{r.run();Assert.fail("accepted invalid layout");}catch(IllegalArgumentException expected){}}
 @Test public void versionedLayoutAndTransactionalEdits()throws Exception{
    Context c=RuntimeEnvironment.getApplication();c.getSharedPreferences("nocturne_ui_personalization",0).edit().clear().commit();
    UiPersonalization u=UiPersonalization.open(c);String base=u.toJson();JSONObject b=new JSONObject(base);StringBuilder trace=new StringBuilder(base);
    for(int version=1;version<=8;version++){
       JSONObject v=new JSONObject(base);v.put("version",version);
       if(version<8){v.remove("reminderAddRight");v.remove("automaticTokenScale");}else{v.put("reminderAddRight",false);v.put("automaticTokenScale",true);v.put("homeColumns",0);}
       if(version<7){v.remove("infoOrder");v.remove("infoSizes");}
       if(version<4){v.remove("controlOrder");v.remove("controlSizes");}
       if(version<3){v.remove("pullPositions");v.remove("pullExplicit");}
       if(version<2)v.remove("scriptSizes");
       if(version==4){JSONArray a=new JSONArray();for(String x:Arrays.asList("name","shroud","ghost","alignment","show","reminders","change","swap","shown","rotate","front","back","notes"))a.put(x);v.put("controlOrder",a);}
       u.importJson(v.toString());Assert.assertFalse(u.needsBackup());
       trace.append("\n").append(version).append("=>").append(u.toJson());
    }
    u.reset();u.setScriptSize("tb",6);u.setPullEnabled("Show",true);u.applyPullLayout(List.of("Cover","Show","Night","Notes"),Map.of("Show",3002),true);
    ArrayList<String> controls=new ArrayList<>(u.controlOrder());controls.add("divider-v:4");u.applyControls(controls,Map.of("divider:1",2,"divider-v:4",1),true);u.setAutomaticTokenScale(false);
    Assert.assertTrue(u.reminderAddRight());Assert.assertFalse(u.automaticTokenScale());Assert.assertEquals(2,u.controlSize("divider:1"));Assert.assertEquals(1,u.controlSize("divider-v:4"));
    u.applyInfoLayout(List.of("tokens","bluffs","attach","custom","show","character"),Map.of("show",2,"bluffs",6));
    Assert.assertTrue(u.needsBackup());String saved=u.toJson();
    invalid(()->u.setScriptSize("bad-key",2));invalid(()->u.applyPullLayout(List.of("Cover","Cover"),Map.of()));
    invalid(()->u.applyInfoLayout(List.of("tokens","bluffs","attach","custom","show","character"),Map.of("show",3)));
    invalid(()->u.importJson(saved+" trailing"));Assert.assertEquals(saved,u.toJson());
    u.markExported();Assert.assertFalse(u.needsBackup());Assert.assertEquals(saved,UiPersonalization.open(c).toJson());
    trace.append("\ncustom:").append(saved);verify("ui-layout",trace.toString());
 }
 @Test public void portableAppearanceNoGameAndOldMigration()throws Exception{
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
    a.data.theme="dark";a.data.accent="teal";a.data.cornerStyle="pill";a.data.coverLook="ritual";a.data.scriptLogoShimmer=false;
    GrimoireData.Player p=new GrimoireData.Player("Secret Fixture","drunk","chef",false);p.notes="sensitive-fixture";a.data.players.add(p);
    String original=AppearanceBackup.encode(a.data,a.uiPersonalization);Assert.assertFalse(original.contains("Secret Fixture"));Assert.assertFalse(original.contains("sensitive-fixture"));Assert.assertFalse(original.contains("\"players\""));
    AppearanceBackup.Decoded d=AppearanceBackup.decode(original);Assert.assertFalse(d.prefs.optBoolean("scriptLogoShimmer",true));
    JSONObject old=new JSONObject(original),pref=old.getJSONObject("appearance");
    for(String key:new String[]{"scriptLogoShimmer","coverLook","homebrewDiscovery","privacyProtection","verticalInfoTokens","infoLayoutChosen","backgroundPalette","velvetIntensity","parchmentIntensity","calfskinIntensity","pdfOutput"})pref.remove(key);
    pref.put("bodyFont","Goudy");AppearanceBackup.Decoded migrated=AppearanceBackup.decode(old.toString());Assert.assertEquals("Literata",migrated.prefs.optString("bodyFont"));Assert.assertTrue(migrated.prefs.optBoolean("scriptLogoShimmer"));Assert.assertEquals(GrimCoverArtwork.DEFAULT,migrated.prefs.optString("coverLook"));
    String before=a.uiPersonalization.toJson();JSONObject bad=new JSONObject(original);bad.getJSONObject("appearance").put("theme","invalid");
    invalid(()->AppearanceBackup.decode(bad.toString()));Assert.assertEquals(before,a.uiPersonalization.toJson());
    AppearanceBackup.apply(a,migrated);Assert.assertEquals(1,a.data.players.size());Assert.assertEquals("sensitive-fixture",a.data.players.get(0).notes);
    // Compare the frozen layout hash after accounting for the approved new default only.
    String trace=d.prefs.toString()+"\n"+migrated.prefs.toString()+"\n"+AppearanceBackup.preferences(a.data);
    verify("appearance",trace.replace("\"coverLook\":\"original\"","\"coverLook\":\"gothic\""));
 }
}
