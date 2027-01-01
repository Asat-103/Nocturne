package com.pocketgrimoire.v2.nativeapp;

import android.graphics.*;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.view.View;
import android.widget.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static com.pocketgrimoire.v2.nativeapp.WikiClient.*;

/** Actual public Wiki reader entry with deterministic semantic article, no network. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class WikiReaderKotlinParitySpec extends AlmanacVisualSpec {
 Block block(Kind kind,int level,String value,List<Run> runs,Semantic semantic,Semantic section,int group,boolean ordered,int ordinal,List<Cell> cells,MediaRef media){
  return new Block(kind,level,value,runs,semantic,section,group,ordered,ordinal,false,"","",cells,media);
 }
 @Test public void nativeArticle()throws Exception {
  MainActivity a=launch("dark",100);
  WikiClient.Cache cache=new WikiClient.Cache();
  List<Block> blocks=new ArrayList<>();
  blocks.add(block(Kind.PARAGRAPH,0,"Read the Imp.",List.of(new Run(9,12,Style.LINK,"Imp")),Semantic.BODY,Semantic.BODY,0,false,0,List.of(),null));
  blocks.add(block(Kind.HEADING,2,"Summary",List.of(),Semantic.SUMMARY,Semantic.SUMMARY,0,false,0,List.of(),null));
  blocks.add(block(Kind.PARAGRAPH,0,"A useful summary.",List.of(new Run(2,8,Style.BOLD,null)),Semantic.BODY,Semantic.SUMMARY,0,false,0,List.of(),null));
  blocks.add(block(Kind.PARAGRAPH,0,"Imp · Chef",List.of(new Run(0,3,Style.LINK,"Imp"),new Run(6,10,Style.LINK,"Chef")),Semantic.BODY,Semantic.SUMMARY,0,false,0,List.of(),null));
  blocks.add(block(Kind.PARAGRAPH,0,"First term: a definition.",List.of(),Semantic.BODY,Semantic.SUMMARY,0,false,0,List.of(),null));
  blocks.add(block(Kind.PARAGRAPH,0,"Second term: another definition.",List.of(),Semantic.BODY,Semantic.SUMMARY,0,false,0,List.of(),null));
  blocks.add(block(Kind.PARAGRAPH,0,"Third term: the last definition.",List.of(),Semantic.BODY,Semantic.SUMMARY,0,false,0,List.of(),null));
  blocks.add(block(Kind.HEADING,2,"How to Run",List.of(),Semantic.HOW_TO_RUN,Semantic.HOW_TO_RUN,0,false,0,List.of(),null));
  blocks.add(block(Kind.LIST,0,"1. Read carefully.",List.of(),Semantic.BODY,Semantic.HOW_TO_RUN,4,true,1,List.of(),null));
  blocks.add(block(Kind.LIST,0,"2. Inspect the result.",List.of(),Semantic.BODY,Semantic.HOW_TO_RUN,4,true,2,List.of(),null));
  blocks.add(block(Kind.PARAGRAPH,0,"A note in a callout.",List.of(),Semantic.ASIDE,Semantic.HOW_TO_RUN,0,false,0,List.of(),null));
  blocks.add(block(Kind.TABLE,0,"",List.of(),Semantic.BODY,Semantic.HOW_TO_RUN,5,false,0,List.of(new Cell("Name",List.of(),true,1,1),new Cell("Meaning",List.of(),true,1,1)),null));
  blocks.add(block(Kind.TABLE,0,"",List.of(),Semantic.BODY,Semantic.HOW_TO_RUN,5,false,0,List.of(new Cell("Imp",List.of(new Run(0,3,Style.LINK,"Imp")),false,1,1),new Cell("Demon role",List.of(),false,1,1)),null));
  blocks.add(block(Kind.HEADING,2,"Examples",List.of(),Semantic.EXAMPLE,Semantic.EXAMPLE,0,false,0,List.of(),null));
  blocks.add(block(Kind.PARAGRAPH,0,"A long example explains the situation without creating another rule.",List.of(),Semantic.BODY,Semantic.EXAMPLE,0,false,0,List.of(),null));
  Article article=new Article("QA Reference",12345,blocks,false);
  cache.put(article.title,article,System.currentTimeMillis());
  WikiClientSource source=new WikiClientSource(){public Article article(String t){throw new AssertionError("Unexpected network fetch");}public List<Result> search(String q){throw new AssertionError("Unexpected search");}};
  WikiUi ui=new WikiUi(a,source,cache);ui.openArticle(article.title);
  View root=surface(a);
  Assert.assertNull("Wiki sections start collapsed",findText(root,"A useful summary."));
  View summary=findDesc(root,"Expand Summary");Assert.assertNotNull(summary);summary.performClick();root=surface(a);
  Assert.assertNotNull(findText(root,"A useful summary."));
  TextView sourceLink=(TextView)findText(root,"Read the Imp.");
  Assert.assertNotNull(sourceLink);Assert.assertTrue(sourceLink.getText() instanceof Spanned);Assert.assertEquals(1,((Spanned)sourceLink.getText()).getSpans(0,sourceLink.length(),ClickableSpan.class).length);
  Assert.assertNotNull(findDesc(root,"Open character reference: Chef"));
  Assert.assertNull("Other sections remain collapsed",findText(root,"Demon role"));
  View attribution=tag(root,"wiki-source-attribution");Assert.assertNotNull(attribution);Assert.assertTrue(((TextView)((LinearLayout)attribution).getChildAt(3)).getText().toString().startsWith("Updated on "));
  snap(a,"wiki_native_article");
  View show=findDesc(root,"Show article contents");Assert.assertNotNull(show);show.performClick();surface(a);snap(a,"wiki_native_contents");
  View jump=findDesc(surface(a),"Jump to How to Run");Assert.assertNotNull(jump);jump.performClick();surface(a);
  View step=findText(surface(a),"1. Read carefully.");Assert.assertNotNull(step);Assert.assertNotNull(findText(surface(a),"Demon role"));
  Assert.assertNotNull(findDesc(surface(a),"Collapse How to Run"));
  ScrollView sc=scroll(step);Assert.assertNotNull(sc);Assert.assertTrue("Contents failed to jump",sc.getScrollY()>0);
  snap(a,"wiki_native_how_to_run");
  Assert.assertNotNull(findDesc(surface(a),"Show article contents"));
  Assert.assertNotNull(findText(surface(a),"Open Original"));
 }
}
