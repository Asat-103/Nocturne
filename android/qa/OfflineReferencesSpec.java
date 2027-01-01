package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.LruCache;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class OfflineReferencesSpec {
 Context ctx(){return RuntimeEnvironment.getApplication();}
 private static byte[] all(InputStream stream)throws Exception{ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] b=new byte[8192];for(int n;(n=stream.read(b))!=-1;)bytes.write(b,0,n);return bytes.toByteArray();}
 JSONObject bundled(String title)throws Exception{
  try(InputStream raw=ctx().getAssets().open("official-almanacs-v1/"+OfficialAlmanacs.Store.key(title)+".json.gz");GZIPInputStream in=new GZIPInputStream(raw)){return new JSONObject(new String(all(in),StandardCharsets.UTF_8));}
 }
 @Test public void exactOfflineRosterAndSafeUpdate()throws Exception{
  GrimoireData d=new GrimoireData(ctx());OfficialAlmanacs.Store store=new OfficialAlmanacs.Store(ctx());
  List<String> names=OfficialAlmanacs.roster(d);Assert.assertEquals(181,names.size());
  Set<String> files=new HashSet<>(Arrays.asList(ctx().getAssets().list("official-almanacs-v1")));Assert.assertEquals(181,files.size());
  long min=Long.MAX_VALUE,max=0;int validated=0;
  for(String name:names){
   Assert.assertTrue(name,files.contains(OfficialAlmanacs.Store.key(name)+".json.gz"));
   Assert.assertTrue(name,store.exists(name));WikiClient.Article page=store.load(name,t->{throw new AssertionError("Bundled almanac attempted network "+t);});
   Assert.assertNotNull(name,page);Assert.assertTrue(name,page.revision>0);Assert.assertFalse(name,page.blocks.isEmpty());
   Set<WikiClient.Semantic> sections=new HashSet<>();for(WikiClient.Block b:page.blocks){sections.add(b.semantic);sections.add(b.section);}
   Assert.assertTrue(name+" summary",sections.contains(WikiClient.Semantic.SUMMARY));
   Assert.assertTrue(name+" how to run",sections.contains(WikiClient.Semantic.HOW_TO_RUN));
   Assert.assertTrue(name+" examples",sections.contains(WikiClient.Semantic.EXAMPLE));min=Math.min(min,page.revision);max=Math.max(max,page.revision);validated++;
  }
  String title="Imp";WikiClient.Article original=store.read(title);long revision=original.revision;
  Assert.assertEquals(java.time.Instant.parse("2026-12-31T08:47:48Z").toEpochMilli(),store.readSnapshot(title).getFetchedAt().longValue());
  Assert.assertFalse(store.update(title,t->bundled(t)));Assert.assertEquals(revision,store.read(title).revision);
  Assert.assertFalse(store.update(title,t->{JSONObject raw=bundled(t);raw.getJSONObject("parse").put("revid",revision-1);return raw;}));
  try{store.update(title,t->{throw new IOException("offline");});Assert.fail("Network failure hidden");}catch(IOException expected){}
  Assert.assertEquals(revision,store.read(title).revision);
  try{store.update(title,t->{JSONObject source=bundled(t);source.getJSONObject("parse").put("title","Poisoner").put("revid",revision+1);return source;});Assert.fail("Wrong role allowed");}catch(IOException expected){}
  Assert.assertEquals(revision,store.read(title).revision);
  JSONObject updated=bundled(title);updated.getJSONObject("parse").put("revid",revision+100);
  Assert.assertTrue(store.update(title,t->updated));Assert.assertEquals(revision+100,new OfficialAlmanacs.Store(ctx()).read(title).revision);
  Assert.assertEquals(store.file(title).lastModified(),store.readSnapshot(title).getFetchedAt().longValue());
  Assert.assertFalse(store.update(title,t->bundled(t)));Assert.assertEquals(revision+100,store.read(title).revision);
  try{store.update(title,t->{JSONObject bad=bundled(t);bad.getJSONObject("parse").put("revid",revision+101).put("text","<p>Incomplete!</p>");return bad;});Assert.fail("Incomplete update replaced full almanac");}catch(IOException expected){}
  Assert.assertEquals(revision+100,store.read(title).revision);
  Assert.assertTrue(store.file(title).delete());Assert.assertEquals(revision,store.read(title).revision);
  System.out.println("ALMANACS "+validated+" parser-verified offline; original revisions "+min+"-"+max+"; update rollback and corruption checks passed");
 }
 @Test public void sharedActiveScriptArtwork()throws Exception{
  GrimoireData data=new GrimoireData(ctx());AtomicInteger calls=new AtomicInteger();
  Bitmap full=Bitmap.createBitmap(480,320,Bitmap.Config.ARGB_8888);full.eraseColor(Color.MAGENTA);ByteArrayOutputStream raw=new ByteArrayOutputStream();full.compress(Bitmap.CompressFormat.PNG,100,raw);full.recycle();
  java.lang.reflect.Field shared=HomebrewArtCache.class.getDeclaredField("shared");shared.setAccessible(true);Object old=shared.get(null);
  CountDownLatch loading=new CountDownLatch(1),release=new CountDownLatch(1);
  HomebrewArtCache fake=new HomebrewArtCache(new File(ctx().getCacheDir(),"homebrew-art-v1"),url->{calls.incrementAndGet();loading.countDown();release.await(5,TimeUnit.SECONDS);return raw.toByteArray();});shared.set(null,fake);
  String url=HomebrewIndex.ORIGIN+"/assets/art/offlinefixture"+System.nanoTime()+".png";
  JSONObject definition=new JSONObject().put("id","offlineFixture").put("name","Fixture").put("team","townsfolk").put("ability","Test").put("image",url);
  JSONArray script=new JSONArray().put(new JSONObject().put("id","_meta").put("name","Fixture")).put(definition);
  ExecutorService threads=Executors.newSingleThreadExecutor();
  try{
   Future<Bitmap> preview=threads.submit(()->fake.load(url,true));Assert.assertTrue(loading.await(2,TimeUnit.SECONDS));
   HomebrewCatalog catalog=new HomebrewCatalog(data);
   Assert.assertNull(catalog.byId("offlineFixture"));
   data.applyScript(script,false);
   CompletableFuture<Boolean> active=catalog.pendingRetention(URI.create(url));Assert.assertNotNull("Active script application did not prewarm",active);
   data.loadGame(data.gameJson());data.loadGame(data.gameJson());
   Assert.assertSame("Hydration duplicated in-flight artwork",active,catalog.pendingRetention(URI.create(url)));
   CompletableFuture<Integer> first=RoleArtwork.prewarmScript(data,script),second=catalog.retainScriptArt(script);
   Thread.sleep(80);release.countDown();Assert.assertEquals(192,preview.get(3,TimeUnit.SECONDS).getWidth());
   Assert.assertEquals(0,(int)first.get(4,TimeUnit.SECONDS));Assert.assertEquals(0,(int)second.get(4,TimeUnit.SECONDS));
   Assert.assertEquals(1,calls.get());Assert.assertTrue(catalog.durableArt(definition));
   Assert.assertNull(catalog.byId("offlineFixture"));
   Bitmap permanent=HomebrewCatalog.durableArtBitmap(ctx(),definition);Assert.assertNotNull(permanent);Assert.assertEquals(480,permanent.getWidth());Assert.assertEquals(Color.MAGENTA,permanent.getPixel(2,2));permanent.recycle();
   Bitmap shown=data.roleArtAt(new GrimoireData.Role(definition),"good",320);Assert.assertNotNull(shown);Assert.assertTrue(shown.getWidth()>192);
   fake.clearMemory();java.lang.reflect.Field field=HomebrewCatalog.class.getDeclaredField("ART");field.setAccessible(true);((LruCache<?,?>)field.get(null)).evictAll();
   // New GrimoireData simulates a cache-cold process without any Glossary entry.
   Bitmap cold=new GrimoireData(ctx()).roleArtAt(new GrimoireData.Role(definition),"good",320);
   Assert.assertNotNull(cold);Assert.assertTrue(cold.getWidth()>192);Assert.assertEquals(Color.MAGENTA,cold.getPixel(cold.getWidth()/2,cold.getHeight()/2));Assert.assertEquals(1,calls.get());
   TownPublicRoleArt.Snapshot snapshot=TownPublicRoleArt.collect(ctx(),script,Collections.emptySet());
   Assert.assertEquals(0,snapshot.unavailable());Assert.assertTrue(snapshot.images().containsKey("offlineFixture"));
   JSONObject alias=new JSONObject(definition.toString());alias.remove("image");alias.put("art",url);
   Assert.assertEquals(url,HomebrewCatalog.sanitize(alias).optString("image"));
   JSONArray aliasScript=new JSONArray().put(script.getJSONObject(0)).put(alias);
   TownPublicRoleArt.Snapshot aliasSnapshot=TownPublicRoleArt.collect(ctx(),aliasScript,Collections.emptySet());
   Assert.assertEquals(0,aliasSnapshot.unavailable());Assert.assertArrayEquals(snapshot.images().get("offlineFixture"),aliasSnapshot.images().get("offlineFixture"));
   System.out.println("ART exact source fetch once; whole durable original retained, cache-cold role, no Glossary import, Town snapshot pass");
  }finally{release.countDown();threads.shutdownNow();shared.set(null,old);}
 }
}

