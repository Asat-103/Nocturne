package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Rect;
import android.view.View;
import android.widget.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class AlmanacCompactSpec extends AlmanacVisualSpec {
 void checkCompact(String prefix,String mode,int scale,String id,boolean dialog)throws Exception {
  MainActivity a=launch(mode,scale);GrimoireData.Role role=a.data.official.get(id);
  if(dialog)CharacterPanel.showInWindow(a,role,null,null);else CharacterPanel.show(a,role);
  View root=surface(a);View tabs=findText(root,"Overview");Assert.assertNotNull(tabs);
  Rect before=new Rect();Assert.assertTrue(tabs.getGlobalVisibleRect(before));Assert.assertEquals(tabs.getHeight(),before.height());
  Assert.assertNotNull(findText(root,role.ability));snap(a,prefix+"_overview");
  tap(a,"Almanac");View summary=waitTag(a,"almanac-section:Summary");
  root=surface(a);Assert.assertNotNull(findDesc(root,"Expand Summary"));
  Assert.assertNotNull(findDesc(root,"Expand How to Run"));
  Assert.assertEquals(View.GONE,((LinearLayout)summary).getChildAt(1).getVisibility());
  View quick=tag(root,"almanac-section:Quick reference");
  Assert.assertNull("Almanac does not repeat overview quick facts",quick);
  View source=tag(root,"wiki-source-attribution");Assert.assertNotNull(source);LinearLayout sourceRows=(LinearLayout)source;Assert.assertEquals(4,sourceRows.getChildCount());
  float typeSize=((TextView)sourceRows.getChildAt(0)).getTextSize();for(int i=0;i<sourceRows.getChildCount();i++){TextView t=(TextView)sourceRows.getChildAt(i);Assert.assertEquals(typeSize,t.getTextSize(),.01);Assert.assertEquals(android.view.Gravity.CENTER_HORIZONTAL,t.getGravity()&android.view.Gravity.HORIZONTAL_GRAVITY_MASK);}
  Assert.assertTrue(((TextView)sourceRows.getChildAt(3)).getText().toString().startsWith("Updated on "));
  snap(a,prefix+"_collapsed");
  View info=tag(surface(a),"almanac-section:Information");
  if(info!=null){
   findDesc(surface(a),"Expand Information").performClick();surface(a);
   View table=tag(info,"wiki-native-table");if(table==null)table=find(info,v->v instanceof HorizontalScrollView);
   if(table!=null){Assert.assertTrue("Rounded native table clip",table.getClipToOutline());AlmanacPresentation.jump(a,info);surface(a);snap(a,prefix+"_table");}
   findDesc(surface(a),"Collapse Information").performClick();surface(a);
   scroll(summary).scrollTo(0,0);surface(a);
  }
  View contents=tag(surface(a),"almanac-contents");Assert.assertNotNull(contents);Assert.assertNotNull(findText(contents,"In this page"));
  Assert.assertTrue("Whole contents card toggles",contents.performClick());surface(a);Assert.assertNotNull(findDesc(surface(a),"Collapse almanac contents"));
  Assert.assertTrue(contents.performClick());surface(a);Assert.assertNotNull(findDesc(surface(a),"Expand almanac contents"));
  contents.performClick();surface(a);
  findDesc(surface(a),"Jump to Summary").performClick();surface(a);
  Assert.assertEquals(View.VISIBLE,((LinearLayout)summary).getChildAt(1).getVisibility());Assert.assertTrue(scroll(summary).getScrollY()>0);
  Rect after=new Rect();View sticky=findText(surface(a),"Overview");Assert.assertNotNull(sticky);Assert.assertTrue(sticky.getGlobalVisibleRect(after));Assert.assertEquals(sticky.getHeight(),after.height());Assert.assertEquals(before.top,after.top);
  snap(a,prefix+"_expanded_summary");
  findDesc(surface(a),"Collapse Summary").performClick();surface(a);
  Assert.assertEquals(View.GONE,((LinearLayout)summary).getChildAt(1).getVisibility());
  tap(a,"Token");Assert.assertNotNull(find(surface(a),v->v instanceof GrimoireBoard.TokenView));
  tap(a,"Almanac");Assert.assertSame(summary,tag(surface(a),"almanac-section:Summary"));Assert.assertEquals(View.GONE,((LinearLayout)summary).getChildAt(1).getVisibility());
 }
 @Test public void phoneDarkCollapsed()throws Exception{checkCompact("phone_dark","dark",100,"fortuneteller",false);}
 @Test @Config(qualifiers="w320dp-h640dp-hdpi") public void shortLightCollapsed()throws Exception{checkCompact("short_light","light",125,"imp",false);}
 @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void tabletCollapsed()throws Exception{checkCompact("tablet","light",100,"alchemist",true);}
 @Test public void duplicateFactsAndSourcePreserved()throws Exception{
  MainActivity a=launch("dark",100);
  OfficialAlmanacs.Store store=new OfficialAlmanacs.Store(a);
  int roles=0,suppressed=0,types=0,jinxRows=0,credits=0;
  for(GrimoireData.Role role:a.data.official.values()){
   WikiClient.Article article=store.read(role.name);Assert.assertNotNull(role.name,article);
   List<WikiClient.Block> visible=AlmanacDedup.visibleBlocks(a.data,role,article.blocks);
   roles++;suppressed+=article.blocks.size()-visible.size();
   for(WikiClient.Block b:article.blocks){
    if(b.kind==WikiClient.Kind.TABLE&&b.cells.size()==2){
     String first=b.cells.get(0).text.trim();
     if(first.equalsIgnoreCase("Type")&&!visible.contains(b))types++;
     if((first.equalsIgnoreCase("Artist")||first.equalsIgnoreCase("Aritst"))&&visible.contains(b))credits++;
     if(!first.equalsIgnoreCase("Type")&&!visible.contains(b))jinxRows++;
    }
   }
   Assert.assertEquals(article.revision,store.read(role.name).revision);
  }
  System.out.println("Dedup roles="+roles+" removed="+suppressed+" type rows="+types+" duplicate jinx rows="+jinxRows+" credits retained="+credits);
  Assert.assertEquals(181,roles);Assert.assertEquals(181,types);Assert.assertEquals(181,credits);Assert.assertTrue(jinxRows>0);
 }
}
