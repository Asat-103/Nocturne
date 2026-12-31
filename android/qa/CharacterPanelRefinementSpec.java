package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class CharacterPanelRefinementSpec extends AlmanacVisualSpec {
 @Test public void glossaryScriptEntryAndCollapsibleSections() throws Exception {
  MainActivity a=launch("dark",100);
  GrimoireData.Role role=a.data.official.get("fortuneteller");
  // Actual Glossary detail entry (context action is retained).
  new CharactersUi(a).detailRole(role);
  Assert.assertTrue(a.hasActiveSheet());
  View root=surface(a);
  Assert.assertNotNull(findText(root,"Add to draft"));
  checkTabOrder(root);
  TextView flavour=(TextView)waitTag(a,"character-flavour");
  Assert.assertEquals(MainActivity.MUTED,flavour.getCurrentTextColor());
  Assert.assertTrue((flavour.getTypeface().getStyle()&Typeface.ITALIC)!=0);
  Assert.assertTrue(flavour.getTextSize()<((TextView)findText(surface(a),role.ability)).getTextSize());
  snap(a,"glossary_character");
  tap(a,"Almanac");
  View summary=waitTag(a,"almanac-section:Summary");
  LinearLayout card=(LinearLayout)summary;
  Assert.assertEquals(2,card.getChildCount());
  View body=card.getChildAt(1);
  Assert.assertEquals(View.VISIBLE,body.getVisibility());
  findDesc(surface(a),"Collapse Summary").performClick();surface(a);
  Assert.assertEquals(View.GONE,body.getVisibility());
  Assert.assertNotNull(findDesc(surface(a),"Expand Summary"));
  snap(a,"almanac_summary_collapsed");
  findDesc(surface(a),"Jump to Summary").performClick();surface(a);
  Assert.assertEquals(View.VISIBLE,body.getVisibility());
  Assert.assertTrue(scroll(summary).getScrollY()>0);
  Assert.assertNotNull(findDesc(surface(a),"Collapse Summary"));
  View how=tag(surface(a),"almanac-section:How to Run");
  Assert.assertNotNull(how);
  findDesc(surface(a),"Collapse How to Run").performClick();surface(a);
  Assert.assertEquals(View.GONE,((LinearLayout)how).getChildAt(1).getVisibility());
  Assert.assertEquals(View.VISIBLE,body.getVisibility());
  findDesc(surface(a),"Expand How to Run").performClick();surface(a);
  Assert.assertEquals(View.VISIBLE,((LinearLayout)how).getChildAt(1).getVisibility());
  tap(a,"Token");Assert.assertNotNull(find(surface(a),x->x instanceof GrimoireBoard.TokenView));
  tap(a,"Almanac");Assert.assertSame(summary,tag(surface(a),"almanac-section:Summary"));
  a.dismissUserSheet();surface(a);
  Assert.assertFalse(a.hasActiveSheet());
  // Actual ScriptTools detail row in a real independently-owned ScriptTools window.
  ScriptTools.Window script=new ScriptTools.Window(a,"Script");
  View row=ScriptTools.detailRole(a,new ScriptTools.RoleLine(role.id,role.name,role.team,role.ability,role.raw));
  script.body.addView(row,new LinearLayout.LayoutParams(-1,-2));
  surface(a);
  Assert.assertTrue(script.d.isShowing());Assert.assertTrue(row.performClick());
  Assert.assertTrue(a.hasActiveSheet());Assert.assertTrue(script.d.isShowing());
  root=surface(a);checkTabOrder(root);Assert.assertNotNull(findText(root,role.ability));Assert.assertNull(findText(root,"Add to draft"));
  waitTag(a,"character-flavour");snap(a,"script_character");
  Assert.assertNotNull(tag(root,"character-panel-hero"));
  a.dismissUserSheet();surface(a);
  Assert.assertFalse(a.hasActiveSheet());Assert.assertTrue(script.d.isShowing());Assert.assertSame(script.body,row.getParent());script.d.dismiss();
 }
 void checkTabOrder(View root){
  View overview=findText(root,"Overview"),almanac=findText(root,"Almanac"),token=findText(root,"Token");
  Assert.assertNotNull(overview);Assert.assertNotNull(almanac);Assert.assertNotNull(token);
  int[] p=new int[2],q=new int[2],r=new int[2];overview.getLocationOnScreen(p);almanac.getLocationOnScreen(q);token.getLocationOnScreen(r);
  Assert.assertTrue(p[0]<q[0]&&q[0]<r[0]);
 }
}
