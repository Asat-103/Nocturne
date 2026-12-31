package com.pocketgrimoire.v2.nativeapp;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.json.*;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class PreferencesParity {
  GrimoireData fresh(){var c=RuntimeEnvironment.getApplication();c.getSharedPreferences("pg_native_v2",0).edit().clear().commit();return new GrimoireData(c);}
  JSONObject clean(GrimoireData d)throws Exception{JSONObject o=d.fullJson();o.remove(GameDuration.KEY);
    // Alpha06 intentionally restores Original for unsaved cover preferences.
    // Normalize just that expected default in the frozen Alpha04 hash; the new
    // default is separately asserted and legacy smoke migration tested by GrimCoverSpec.
    if("original".equals(o.optString("coverLook")))o.put("coverLook","gothic");return o;}
  @Test public void legacyAndCustomPreferenceWireParity()throws Exception{
    List<JSONObject> results=new ArrayList<>();
    GrimoireData d=fresh();assertEquals(GrimCoverArtwork.DEFAULT,d.coverLook);results.add(clean(d));
    JSONObject missing=new JSONObject();
    d.load(missing);results.add(clean(d));
    JSONObject legacy=new JSONObject().put("theme","dim").put("surfaceTexture","paper").put("textureIntensity",61)
        .put("secondaryFont","Goudy").put("bodyFont","Goudy").put("verticalInfoTokens",false)
        .put("homeTabOrder",new JSONArray(List.of("8","1","2","5","6","7")))
        .put("quickTools",new JSONArray(List.of("Info","Add","Notes","Script","Cover","Show","Night","More")));
    d.load(legacy);assertEquals("midnight",d.theme);assertEquals(61,d.parchmentIntensity);assertEquals(50,d.velvetIntensity);
    assertEquals("Literata",d.bodyFont);assertTrue(d.verticalInfoTokens);assertEquals(List.of("Show","Add","Notes","Script","More"),d.quickTools);results.add(clean(d));
    JSONObject selected=new JSONObject().put("surfaceTexture","leather").put("velvetIntensity",45).put("parchmentIntensity",17).put("calfskinIntensity",67)
       .put("theme","system").put("accent","bogus").put("backgroundPalette","bogus").put("uiScale",137).put("privacyProtection",true)
       .put("pdfTheme","bogus").put("pdfStyle","bogus").put("pdfOutput","print").put("cornerStyle","pill")
       .put("infoLayoutChosen",true).put("verticalInfoTokens",false).put("homebrewDiscovery",true).put("townsEnabled",false)
       .put("homeTabOrderV2",true).put("homeTabOrder",new JSONArray(List.of("8","6","2","7","invalid","1","6")))
       .put("hiddenHomeTabs",new JSONArray(List.of("1","7","3","1","8"))).put("reminderGridSize",99).put("exploreView",-2).put("exploreSort",88);
    d.load(selected);assertEquals(67,d.textureIntensity);assertEquals(140,d.uiScale);assertEquals("dark",d.theme);assertEquals("gold",d.accent);
    assertEquals("print",d.pdfOutput);assertEquals("pill",d.cornerStyle);assertFalse(d.verticalInfoTokens);assertEquals(List.of("1","7"),d.hiddenHomeTabs);results.add(clean(d));
    d.selectMaterial("none");assertEquals(0,d.textureIntensity);d.setMaterialIntensity("paper",89);assertEquals(0,d.textureIntensity);
    d.selectMaterial("paper");assertEquals(89,d.textureIntensity);results.add(clean(d));d.resetMaterials();results.add(clean(d));
    JSONObject collections=new JSONObject().put("library",new JSONArray().put(new JSONArray().put("synthetic"))).put("customReminders",new JSONArray().put("fixture"));
    d.load(collections);results.add(clean(d));assertEquals(1,d.library.length());assertEquals(1,d.customReminders.length());
    var canonical=GrimoireData.canonicalScriptJson(new JSONArray(results));var digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
    Path file=Path.of(System.getProperty("preferences.parity.path"));if(Boolean.getBoolean("preferences.parity.write"))Files.writeString(file,digest);else assertEquals(Files.readString(file).trim(),digest);
    System.out.println("PREFERENCES 7 V1 states exact canonical digest "+digest);
  }
}
