package com.pocketgrimoire.v2.nativeapp;
import android.graphics.Rect;
import android.view.View;
import android.widget.TextView;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class AlmanacLeadCompactSpec extends AlmanacVisualSpec {
 void verify(String prefix,String theme,int scale,String id)throws Exception{
  MainActivity a=launch(theme,scale);GrimoireData.Role role=a.data.official.get(id);
  CharacterPanel.show(a,role);
  tap(a,"Almanac");waitTag(a,"almanac-section:Summary");
  View root=surface(a),lead=tag(root,"character-almanac-lead");
  Assert.assertNotNull(lead);Assert.assertTrue("Compact lead height="+lead.getHeight(),lead.getHeight()<=a.dp(100));
  TextView title=(TextView)findText(lead,role.name);Assert.assertNotNull(title);Assert.assertTrue(title.getLineCount()<=2);
  Assert.assertEquals("Common character name should fit one line",1,title.getLineCount());
  TextView ability=(TextView)findText(root,role.ability);Assert.assertNotNull(ability);
  Assert.assertFalse("Ability must use normal body rather than bold",ability.getTypeface().isBold());
  View art=tag(lead,"character-panel-hero");Assert.assertNotNull(art);Assert.assertTrue("Icon compact",art.getWidth()<=a.dp(56));
  Rect tabs=new Rect();View tab=findText(root,"Overview");Assert.assertTrue(tab.getGlobalVisibleRect(tabs));Assert.assertEquals(tab.getHeight(),tabs.height());
  Assert.assertNotNull(findDesc(root,"Expand Summary"));Assert.assertNotNull(findDesc(root,"Expand How to Run"));
  snap(a,prefix);
  findDesc(root,"Expand almanac contents").performClick();surface(a);
  findDesc(surface(a),"Jump to Summary").performClick();surface(a);
  Assert.assertNotNull(findDesc(surface(a),"Collapse Summary"));Rect after=new Rect();Assert.assertTrue(findText(surface(a),"Overview").getGlobalVisibleRect(after));Assert.assertEquals(tabs.top,after.top);
  System.out.println(prefix+": lead "+lead.getHeight()+"px, "+title.getLineCount()+" title line, regular ability, sticky tabs");
 }
 @Test public void phoneLead()throws Exception{verify("phone_lead","dark",100,"fortuneteller");}
 @Test @Config(qualifiers="w320dp-h640dp-hdpi") public void shortLead()throws Exception{verify("short_lead","light",125,"imp");}
}
