package com.pocketgrimoire.v2.nativeapp;

import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.view.View;
import android.widget.TextView;
import android.widget.ScrollView;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;

/** Exact native Homebrew cached article entry, safe spans, comments and unavailable discussion. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class HomebrewArticleKotlinParitySpec extends AlmanacVisualSpec {
 HomebrewArticle article(String url,boolean commentsKnown){
  List<HomebrewArticle.Block> copy=List.of(
   new HomebrewArticle.Block(HomebrewArticle.Kind.PARAGRAPH,"Read Imp and a useful note.",List.of("useful"),List.of("note"),List.of(new HomebrewArticle.Link("Imp","https://wiki.bloodontheclocktower.com/Imp"))),
   new HomebrewArticle.Block(HomebrewArticle.Kind.BULLET,"Remember the role.",List.of(),List.of(),List.of()),
   new HomebrewArticle.Block(HomebrewArticle.Kind.TABLE,"Imp: an example role.",List.of(),List.of(),List.of(new HomebrewArticle.Link("Imp","https://wiki.bloodontheclocktower.com/Imp"))));
  return new HomebrewArticle(url,"Fixture Role","Learn a public example.","A small flavour quote.",
   List.of(new HomebrewArticle.Section("Summary",copy),new HomebrewArticle.Section("How to run",List.of(new HomebrewArticle.Block(HomebrewArticle.Kind.EXAMPLE,"A new example.",List.of(),List.of(),List.of())))),
   List.of(new HomebrewArticle.Field("Creator","Fixture creator",List.of())),
   commentsKnown?List.of(new HomebrewArticle.Comment("Public Author","Today","A public test comment.",0),new HomebrewArticle.Comment("","", "Anonymous nested reply.",1)):List.of(),
   commentsKnown,!commentsKnown,null);
 }
 @Test public void homebrewArticleAndComments()throws Exception{
  MainActivity a=launch("dark",100);a.data.homebrewDiscovery=false;
  CharactersUi glossary=new CharactersUi(a);
  String url="https://www.botchomebrew.wiki/c/fixture/role";
  HomebrewArticle.CACHE.put(article(url,true));
  HomebrewArticleUi ui=new HomebrewArticleUi(glossary,source->{throw new AssertionError("Unexpected online fetch");});
  ui.open(url,"Fixture Role","townsfolk","Learn a public example.","Fixture creator","",null,null,null);
  View root=surface(a);Assert.assertTrue(a.hasActiveSheet());
  Assert.assertNotNull(findText(root,"Learn a public example."));Assert.assertNotNull(findText(root,"A small flavour quote."));
  TextView rich=(TextView)findText(root,"Read Imp and a useful note.");
  Assert.assertNotNull(rich);Assert.assertEquals(1,((Spanned)rich.getText()).getSpans(0,rich.length(),ClickableSpan.class).length);
  Assert.assertNotNull(findText(root,"A public test comment."));Assert.assertNotNull(findText(root,"Anonymous nested reply."));
  snap(a,"homebrew_article");
  View comment=findText(root,"A public test comment.");ScrollView scroll=scroll(comment);scroll.fullScroll(View.FOCUS_DOWN);surface(a);snap(a,"homebrew_comments");
  a.dismissUserSheet();surface(a);
  String lazy="https://www.botchomebrew.wiki/c/fixture/lazy";
  HomebrewArticle.CACHE.put(article(lazy,false));
  ui.open(lazy,"Fixture Role","townsfolk","Learn a public example.","Fixture creator","",null,null,null);
  root=surface(a);Assert.assertNotNull(findText(root,"Live discussion is not available to the native reader yet."));Assert.assertNotNull(findText(root,"Read discussion on source"));Assert.assertNull(findText(root,"No comments yet"));
  View status=findText(root,"Live discussion is not available to the native reader yet.");scroll(status).fullScroll(View.FOCUS_DOWN);surface(a);snap(a,"homebrew_lazy_comments");
 }
}
