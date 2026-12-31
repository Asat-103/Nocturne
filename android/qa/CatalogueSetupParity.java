package com.pocketgrimoire.v2.nativeapp;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class CatalogueSetupParity {
  GrimoireData fresh(){var c=RuntimeEnvironment.getApplication();c.getSharedPreferences("pg_native_v2",0).edit().clear().commit();return new GrimoireData(c);}
  JSONObject character(String id,String team)throws Exception{return new JSONObject().put("id",id).put("name","Fixture "+id).put("team",team).put("ability","Synthetic ability").put("reminders",new JSONArray().put("Marker"));}
  JSONObject meta(String name,String author)throws Exception{return new JSONObject().put("id","_meta").put("name",name).put("author",author);}
  String failure(Runnable action){try{action.run();fail("Expected rejection");return "";}catch(IllegalArgumentException e){return e.getMessage();}}
  @Test public void catalogueGoldenAndLibraryReplacement()throws Exception{
    GrimoireData d=fresh();JSONArray result=new JSONArray();
    JSONObject meta=meta(" Ａ  title ","Some Author").put("junk","ignored").put("bootlegger",new JSONArray().put("rule")).put("script_type","Teensyville");
    JSONObject homebrew=character("fixture:custom","townsfolk").put("unused","ignored");
    JSONArray raw=new JSONArray().put(meta).put("washerwoman").put("washerwoman").put("not valid id").put(homebrew).put("imp");
    JSONArray clean=d.normalizePublic(raw);result.put(clean);assertEquals(4,clean.length());assertFalse(clean.getJSONObject(0).has("junk"));
    assertFalse(clean.getJSONObject(2).has("unused"));result.put(GrimoireData.scriptFingerprint(clean));result.put(GrimoireData.scriptIdentity(clean));
    JSONArray permuted=new JSONArray().put(meta("A title","some author").put("bootlegger",new JSONArray().put("rule"))).put("imp").put(homebrew).put("washerwoman");
    JSONArray normalizedPermuted=d.normalizePublic(permuted);assertTrue(GrimoireData.sameScript(clean,normalizedPermuted));
    result.put(GrimoireData.scriptFingerprint(normalizedPermuted));
    JSONObject official=meta("A title","some author").put("catalogue_id",32).put("catalogue_version","1.2.3").put("bootlegger",new JSONArray().put("rule"));
    JSONArray catalogued=d.normalizePublic(new JSONArray().put(official).put("imp").put(homebrew).put("washerwoman"));
    assertEquals("catalogue:32:1.2.3",GrimoireData.scriptIdentity(catalogued));assertTrue(GrimoireData.sameScript(clean,catalogued));
    d.savePublic(clean);String oldKey="saved:"+GrimoireData.scriptIdentity(clean);d.scriptOrder.add(oldKey);d.hiddenScripts.add(oldKey);
    d.savePublic(catalogued);assertEquals(1,d.library.length());assertTrue(d.scriptOrder.contains("saved:catalogue:32:1.2.3"));assertTrue(d.hiddenScripts.contains("saved:catalogue:32:1.2.3"));
    result.put(d.library).put(new JSONArray(d.scriptOrder)).put(new JSONArray(d.hiddenScripts));
    JSONArray versionTwo=new JSONArray(catalogued.toString());versionTwo.getJSONObject(0).put("catalogue_version","2.0");
    assertFalse(GrimoireData.sameScript(catalogued,versionTwo));d.savePublic(versionTwo);assertEquals(2,d.library.length());result.put(d.library);
    result.put(failure(()->d.normalizePublic(null)));
    JSONArray unknown=new JSONArray().put(meta("Unknown","")).put("fixture:no-such-id");
    result.put(failure(()->d.normalizePublic(unknown)));
    JSONArray bad=new JSONArray().put(meta("Bad","")).put(character("fixture:bad","badteam"));
    result.put(failure(()->d.normalizePublic(bad)));
    JSONArray missing=new JSONArray().put(meta("Missing","")).put(new JSONObject().put("id","fixture:missing").put("name","Missing").put("team","townsfolk"));
    result.put(failure(()->d.normalizePublic(missing)));
    d.applyScript(clean,false);assertNotNull(d.role("fixture:custom"));assertEquals(7,d.maxSetupPlayers());assertTrue(d.isTeensy());
    result.put(new JSONArray(d.scriptIds)).put(d.role("fixture:custom").raw);
    d.selectEdition("tb",false);assertNull(d.role("fixture:custom"));assertEquals(20,d.maxSetupPlayers());
    digest("catalogue",result);
  }
  @Test public void setupAndDrawGolden()throws Exception {
    GrimoireData d=fresh();JSONArray result=new JSONArray();
    for(int n=5;n<=20;n++){int[] split=GrimoireData.split(n);assertEquals(n,Arrays.stream(split).sum());result.put(new JSONArray(split));}
    d.count=8;d.bag=new ArrayList<>(List.of("washerwoman","librarian","investigator","chef","empath","baron","imp","drunk"));
    result.put(new JSONArray(d.actual())).put(new JSONArray(d.target()));assertTrue(d.validDisguise("drunk","fortuneteller"));
    d.disguises.put("drunk","fortuneteller");
    d.beginDraw(false);assertTrue(d.covered);assertTrue(d.manualDraw);assertFalse(d.chooseDrawSlot(1));
    result.put(new JSONArray(d.drawOrder)).put(new JSONArray(d.drawSlots));d.dealAll();assertFalse(d.covered);assertEquals(8,d.players.size());
    var drunk=d.players.get(7);assertEquals("fortuneteller",drunk.perceived);assertEquals("drunk",drunk.roleId);assertTrue(drunk.reminders.get(0).autoDisguise);
    JSONArray players=new JSONArray();for(var p:d.players){var o=p.json();o.remove("uid");for(int i=0;i<o.optJSONArray("reminders").length();i++)o.optJSONArray("reminders").getJSONObject(i).remove("uid");players.put(o);}result.put(players);
    // Random shuffle invariants: all same IDs, travellers keep order, only one chosen slot per index.
    d.resetGame();d.count=17;d.bag=new ArrayList<>(List.of("washerwoman","chef","imp","bureaucrat","thief"));
    d.beginDraw(true);assertEquals(3,d.hiddenDrawCount());assertEquals("bureaucrat",d.drawOrder.get(3));assertEquals("thief",d.drawOrder.get(4));
    String wanted=d.drawOrder.get(2);assertTrue(d.chooseDrawSlot(3));assertEquals(wanted,d.drawOrder.get(0));assertFalse(d.chooseDrawSlot(2));
    d.drawChosen=false;d.drawIndex=1;assertFalse(d.chooseDrawSlot(3));assertTrue(d.chooseDrawSlot(2));
    result.put(new JSONArray(d.drawSlots));assertFalse(d.drawRevealed);
    d.resetGame();d.count=7;d.bag=new ArrayList<>(List.of("washerwoman","imp"));d.allowDuplicates=false;assertFalse(d.addBag("washerwoman"));assertTrue(d.addBag("chef"));
    int added=d.addSelectedToBoard();assertEquals(3,added);assertEquals(3,d.players.size());assertTrue(d.canUndoBoard());assertTrue(d.undoBoard());assertEquals(0,d.players.size());
    result.put(new JSONArray(d.bag));digest("setup",result);
  }
  void digest(String name,JSONArray result)throws Exception{
    var hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(GrimoireData.canonicalScriptJson(result).getBytes(StandardCharsets.UTF_8)));
    Path f=Path.of(System.getProperty("catalogue.setup.parity.dir"),name+".sha256");if(Boolean.getBoolean("catalogue.setup.parity.write"))Files.writeString(f,hash);else assertEquals(Files.readString(f).trim(),hash);
    System.out.println(name+" exact digest "+hash);
  }
}
