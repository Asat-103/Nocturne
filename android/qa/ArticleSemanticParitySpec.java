package com.pocketgrimoire.v2.nativeapp;
import android.content.Context;
import java.io.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static com.pocketgrimoire.v2.nativeapp.WikiClient.*;

/** Compare exact semantic content, links, spans, cells, headings and media across all bundled roles.
 * Only hashes/counts and synthetic fixtures are emitted; source page text never leaves the device. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class ArticleSemanticParitySpec {
 MessageDigest d;
 void add(Object value){byte[] b=String.valueOf(value).getBytes(StandardCharsets.UTF_8);d.update((b.length+":").getBytes(StandardCharsets.UTF_8));d.update(b);}
 void runs(List<Run> list){add(list.size());for(Run r:list){add(r.start);add(r.end);add(r.style);add(r.target);}}
 void media(MediaRef m){if(m==null){add("null");return;}add(m.alt);add(m.characterTitle);add(m.caption);}
 String hash(Article a)throws Exception{
  d=MessageDigest.getInstance("SHA-256");add(a.title);add(a.revision);add(a.images);add(a.originalUrl);add(a.revisionUrl);
  add(a.blocks.size());for(Block b:a.blocks){add(b.kind);add(b.level);add(b.text);runs(b.runs);add(b.semantic);add(b.section);add(b.group);add(b.ordinal);add(b.ordered);add(b.continuation);add(b.anchor);add(b.sectionTitle);add(b.cells.size());for(Cell c:b.cells){add(c.text);runs(c.runs);add(c.header);add(c.columnSpan);add(c.rowSpan);add(c.media.size());for(MediaRef m:c.media)media(m);}media(b.media);}
  add(a.sections.size());for(Section s:a.sections){add(s.title);add(s.anchor);add(s.level);add(s.blockIndex);add(s.semantic);}
  add(a.media.size());for(MediaRef m:a.media)media(m);
  return HexFormat.of().formatHex(d.digest());
 }
 @Test public void all181ExactSemanticHashes()throws Exception{
  Context c=RuntimeEnvironment.getApplication();GrimoireData data=new GrimoireData(c);OfficialAlmanacs.Store store=new OfficialAlmanacs.Store(c);
  ArrayList<String> rows=new ArrayList<>();int blocks=0,cells=0,links=0;
  for(GrimoireData.Role role:data.official.values()){
   Article a=store.read(role.name);Assert.assertNotNull(role.name,a);rows.add(role.id+" "+hash(a));blocks+=a.blocks.size();
   for(Block b:a.blocks){cells+=b.cells.size();links+=b.runs.size();for(Cell cell:b.cells)links+=cell.runs.size();}
  }
  Collections.sort(rows);Assert.assertEquals(181,rows.size());
  File out=new File(System.getProperty("probe.output"),"article-semantic-sha256.txt");out.getParentFile().mkdirs();try(PrintWriter p=new PrintWriter(out,StandardCharsets.UTF_8)){for(String row:rows)p.println(row);}
  System.out.println("Exact 181 canonical article hashes; "+blocks+" semantic blocks "+cells+" table cells "+links+" rich spans");
 }
 @Test public void protocolSourceBoundaries()throws Exception{
  for(String name:List.of("Imp","Fortune Teller","Sects & Violets","Éxample","Role_Reference","  Philosopher  ")){String url=WikiClient.articleUrl(name);Assert.assertTrue(WikiClient.allowedApiAddress(url));Assert.assertEquals(WikiClient.title(name),WikiClient.titleFromHref(WikiClient.original(name)));}
  String search=WikiClient.searchUrl("minion & demon");Assert.assertTrue(WikiClient.allowedApiAddress(search));
  for(String bad:List.of(search+"&extra=1",search+"&",search.replace("https://","http://"),search.replace("wiki.bloodontheclocktower.com","bad.example"),search.replace("/api.php","/index.php")))Assert.assertFalse(WikiClient.allowedApiAddress(bad));
  for(String bad:List.of("//wiki.bloodontheclocktower.com/Imp","https://bad.example/Imp","https://wiki.bloodontheclocktower.com/Imp?q=1","/File:Icon.png","/index.php","/a/b"))Assert.assertNull(WikiClient.titleFromHref(bad));
  JSONObject response=new JSONObject("{\"query\":{\"search\":[{\"ns\":0,\"title\":\"Imp\"},{\"ns\":0,\"title\":\"Imp\"},{\"ns\":6,\"title\":\"File:Icon\"},{\"ns\":0,\"title\":\"Chef\"}]}}");
  List<Result> r=WikiClient.parseSearch(response);Assert.assertEquals(2,r.size());Assert.assertEquals("Imp",r.get(0).title);Assert.assertEquals("Chef",r.get(1).title);
 }
 @Test public void homebrewSemantic()throws Exception{
  String source="https://www.botchomebrew.wiki/c/fixture/role";
  String html="<main id='content'><h1>Fixture Role</h1><div class='char-infocard'><blockquote class='quote'>A quote</blockquote><dl><dt>Creator:</dt><dd>Fixture Artist</dd></dl></div><article class='char-parchment'><p class='ability'>Learn a thing.</p><h2>Summary</h2><p>Read <a href='https://wiki.bloodontheclocktower.com/Imp'>Imp</a> and <strong>bold</strong> <i>italic</i>.</p><div hidden>DO NOT READ</div><ol><li>First</li><li>Second</li></ol><div class='ex'>Example text</div><table><tr><td>Label</td><td>Value</td></tr></table><script>BAD</script></article><section class='comments-section' id='sec-comments'><div class='comment'><div class='comment-author'>Tester</div><time>Today</time><div class='comment-body'>Public comment</div></div></section></main>";
  HomebrewArticle a=HomebrewArticle.parse(html,source,null);
  Assert.assertEquals("Fixture Role",a.title);Assert.assertEquals("Learn a thing.",a.ability);Assert.assertEquals("A quote",a.quote);Assert.assertTrue(a.commentsKnown);Assert.assertTrue(a.commentsLazy);Assert.assertEquals(1,a.comments.size());Assert.assertEquals("Tester",a.comments.get(0).author());Assert.assertEquals("Public comment",a.comments.get(0).text());Assert.assertEquals(1,a.fields.size());Assert.assertEquals("Creator",a.fields.get(0).title());
  List<HomebrewArticle.Block> b=a.sections.get(0).blocks();Assert.assertEquals(5,b.size());Assert.assertEquals("Summary",a.sections.get(0).title());Assert.assertEquals(List.of("bold"),b.get(0).bold());Assert.assertEquals(List.of("italic"),b.get(0).italic());Assert.assertEquals("Imp",b.get(0).links().get(0).label());Assert.assertEquals("1. First",b.get(1).text());Assert.assertEquals("2. Second",b.get(2).text());Assert.assertEquals(HomebrewArticle.Kind.EXAMPLE,b.get(3).kind());Assert.assertEquals(HomebrewArticle.Kind.TABLE,b.get(4).kind());
 }
}
