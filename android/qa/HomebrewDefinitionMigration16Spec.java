package com.pocketgrimoire.v2.nativeapp;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class HomebrewDefinitionMigration16Spec {
 @Test public void schemaAndTrustedOriginParity() throws Exception {
  JSONObject role=new JSONObject().put("id","fixture:sample").put("name","Sample")
      .put("team","townsfolk").put("ability","Learn a public fact.")
      .put("firstNightReminder",JSONObject.NULL).put("firstNight",12.5).put("setup",true)
      .put("reminders",new JSONArray().put("Test")).put("art",new JSONArray().put("art/sample.webp"))
      .put("jinxes",new JSONArray().put(new JSONObject().put("id","imp").put("reason","Example rule").put("private","not retained")))
      .put("special",new JSONArray().put(new JSONObject().put("name","fixture").put("type","ability").put("value",3)))
      .put("player","private-seat").put("notes","private-note");
  JSONObject clean=HomebrewCatalog.sanitize(role);
  Assert.assertFalse(clean.has("player"));Assert.assertFalse(clean.has("notes"));
  Assert.assertEquals("art/sample.webp",clean.getJSONArray("image").getString(0));
  Assert.assertFalse(clean.getJSONArray("jinxes").getJSONObject(0).has("private"));
  Assert.assertTrue(clean.isNull("firstNightReminder"));
  for(JSONObject invalid:List.of(new JSONObject(role.toString()).put("id","_meta"),
      new JSONObject(role.toString()).put("team","bogus"),new JSONObject(role.toString()).put("firstNight",-1),
      new JSONObject(role.toString()).put("setup","yes"))){
   try{HomebrewCatalog.sanitize(invalid);Assert.fail("invalid definition accepted");}catch(IllegalArgumentException expected){}
  }
  Assert.assertEquals("https://www.botchomebrew.wiki/c/sample/role",HomebrewCatalog.pageUri("https://www.botchomebrew.wiki/c/sample/role").toString());
  Assert.assertTrue(HomebrewCatalog.artUri("art/sample.webp").toString().endsWith("/assets/art/sample.webp"));
  for(String bad:List.of("http://botchomebrew.wiki/assets/art/a.png","https://example.net/assets/art/a.png",
      "https://botchomebrew.wiki:443/assets/art/a.png","https://botchomebrew.wiki/assets/art/../a.png",
      "https://botchomebrew.wiki/assets/art/a.png#x","file:///tmp/a.png")){
   try{HomebrewCatalog.artUri(bad);Assert.fail("untrusted image accepted");}catch(IllegalArgumentException expected){}
  }
  URI script=URI.create("https://www.botchomebrew.wiki/s/example");
  String valid="<div class='json-box'><button class='json-copy'>Copy</button><pre class='json-body' hidden><code>[{&quot;id&quot;:&quot;imp&quot;}]</code></pre></div>";
  Assert.assertEquals("[{\"id\":\"imp\"}]",HomebrewCatalog.parseExportPage(valid,script));
  String hidden="<div class='json-box'><pre class='json-body' hidden><code>[{&quot;id&quot;:&quot;imp&quot;}]</code></pre></div>";
  try{HomebrewCatalog.parseExportPage(hidden,script);Assert.fail("hidden export without affordance accepted");}catch(IllegalArgumentException expected){}
  String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(clean.toString().getBytes(StandardCharsets.UTF_8)));
  try(PrintWriter p=new PrintWriter(new File(System.getProperty("probe.output"),"homebrew-schema-sha256.txt"),StandardCharsets.UTF_8)){p.println(hash);}
 }
}
