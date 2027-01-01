package com.pocketgrimoire.v2.nativeapp;

import android.app.*;
import android.content.*;
import android.graphics.*;
import java.io.*;
import org.json.*;
import android.graphics.Rect;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class CharacterPanelUnifiedSpec {
 final boolean baseline=Boolean.getBoolean("probe.baseline");
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(150));}
 MainActivity launch(String mode,int scale){
  Context c=RuntimeEnvironment.getApplication();for(String key:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(key,0).edit().clear().commit();
  new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.theme=mode;a.data.uiScale=scale;a.data.reduceMotion=true;a.applyTheme();a.showHome();return a;
 }
 void snap(MainActivity a,String name)throws Exception{View v=surface(a);surface(a);Bitmap image=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(image));File dir=new File(System.getProperty("probe.output"));dir.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){image.compress(Bitmap.CompressFormat.PNG,100,out);}image.recycle();}
 interface Predicate{boolean ok(View v);}
 View find(View v,Predicate pred){if(v.getVisibility()!=View.VISIBLE)return null;if(pred.ok(v))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View hit=find(g.getChildAt(i),pred);if(hit!=null)return hit;}return null;}
 View findText(View v,String text){return find(v,x->x instanceof TextView t&&t.getText().toString().replaceFirst("^[\\uFFFC\\s\\u2009]+","").equals(text));}
 View findDesc(View v,String text){return find(v,x->x.getContentDescription()!=null&&x.getContentDescription().toString().startsWith(text));}
 View tag(View v,String tag){return find(v,x->tag.equals(x.getTag()));}
 Set<String> sections(View v){Set<String> out=new LinkedHashSet<>();collect(v,out);return out;}
 void collect(View v,Set<String> out){if(v.getVisibility()!=View.VISIBLE)return;if(v.getTag() instanceof String t&&t.startsWith("character-section:"))out.add(t);if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)collect(group.getChildAt(i),out);}
 ScrollView scroll(View child){ViewParent p=child.getParent();while(p!=null&&!(p instanceof ScrollView))p=p.getParent();return (ScrollView)p;}
 View waitTag(MainActivity a,String tag)throws Exception{for(int i=0;i<80;i++){View v=surface(a);View hit=tag(v,tag);if(hit!=null)return hit;Thread.sleep(35);idle();}throw new AssertionError("Timed out: "+tag);}
 void tap(MainActivity a,String text){View v=findText(surface(a),text);Assert.assertNotNull(text,v);Assert.assertTrue(text,v.performClick());surface(a);}
 void assertContained(View root,View v){Assert.assertTrue(v.getMeasuredWidth()>0);Assert.assertTrue(v.getMeasuredHeight()>0);Rect r=new Rect();v.getGlobalVisibleRect(r);Assert.assertTrue(r.width()<=root.getWidth());}
 void assertWrapped(View v){if(v.getVisibility()!=View.VISIBLE)return;if(v instanceof TextView t&&t.getLayout()!=null&&t.getLayout().getLineCount()>1&&t.getMaxLines()==Integer.MAX_VALUE){int wanted=t.getLayout().getHeight()+t.getCompoundPaddingTop()+t.getCompoundPaddingBottom();Assert.assertTrue("Clipped multiline text: "+t.getText()+" measured="+t.getHeight()+" expected="+wanted,t.getHeight()+1>=wanted);}if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)assertWrapped(g.getChildAt(i));}

 View surface(MainActivity a){
  Dialog d=a.sheet!=null&&a.sheet.isShowing()?a.sheet:org.robolectric.shadows.ShadowDialog.getLatestDialog();
  if(d!=null&&!d.isShowing())d=null;
  View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
  int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
  if(d!=null){WindowManager.LayoutParams lp=d.getWindow().getAttributes();if(lp.width>0)w=lp.width;if(lp.height>0)h=lp.height;}
  v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();return v;
 }
 void visibleTabs(View root){
  for(String label:List.of("Overview","Almanac","Token")){
   View tab=findText(root,label);Assert.assertNotNull(label,tab);Rect rect=new Rect();Assert.assertTrue(tab.getGlobalVisibleRect(rect));Assert.assertEquals(label,tab.getHeight(),rect.height());
  }
 }
 @Test public void glossaryAndScriptUseSameSheet()throws Exception{
  MainActivity a=launch("dark",100);GrimoireData.Role role=a.data.official.get("fortuneteller");
  new CharactersUi(a).detailRole(role);
  Assert.assertTrue(a.hasActiveSheet());View glossary=surface(a);visibleTabs(glossary);
  Assert.assertNotNull(findText(glossary,"Add to draft"));Assert.assertNotNull(findText(glossary,role.ability));
  View hero=tag(glossary,"character-panel-hero");int heroWidth=hero.getWidth(),tabHeight=findText(glossary,"Overview").getHeight();
  snap(a,"glossary");a.dismissUserSheet();surface(a);Assert.assertFalse(a.hasActiveSheet());
  a.getSharedPreferences("character-viewer",0).edit().putInt("script.mode",CharacterViewer.SINGLE).putBoolean("script.info",true).commit();
  JSONArray result=new JSONArray().put(new JSONObject().put("id","_meta").put("name","QA script")).put(role.id);
  ScriptDetailController.detail(a,a.data,new JSONObject().put("name","QA script"),result,null,v->{},v->{},null,null,null,"qa-script");
  View parentSurface=surface(a);Dialog parent=a.sheet;Assert.assertNotNull(parent);Assert.assertTrue(parent.isShowing());
  View roleRow=findDesc(parentSurface,role.name);Assert.assertNotNull("Actual script roster role",roleRow);
  ViewParent originalParent=roleRow.getParent();Assert.assertTrue(roleRow.performClick());Assert.assertTrue(a.hasActiveSheet());
  Assert.assertNotSame("Character is a stacked native sheet",parent,a.sheet);
  View script=surface(a);visibleTabs(script);Assert.assertNotNull(findText(script,role.ability));Assert.assertNull(findText(script,"Add to draft"));
  Assert.assertEquals(heroWidth,tag(script,"character-panel-hero").getWidth());Assert.assertEquals(tabHeight,findText(script,"Overview").getHeight());
  snap(a,"script");a.dismissUserSheet();Assert.assertSame(parent,a.sheet);Assert.assertTrue(parent.isShowing());Assert.assertSame(originalParent,roleRow.getParent());surface(a);a.dismissUserSheet();Assert.assertFalse(a.hasActiveSheet());
 }
 @Test public void resizeAndNestedParent()throws Exception{
  MainActivity a=launch("dark",100);GrimoireData.Role role=a.data.official.get("alchemist");
  CharacterPanel.show(a,role);surface(a);Dialog first=a.sheet;int overview=first.getWindow().getAttributes().height;
  a.data.reduceMotion=false;
  tap(a,"Token");Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(320));surface(a);
  int token=first.getWindow().getAttributes().height;Assert.assertNotEquals("Overview vs Token should fit different content",overview,token);
  Assert.assertTrue(token<overview);visibleTabs(surface(a));snap(a,"token_fitted");
  tap(a,"Almanac");View summary=waitTag(a,"almanac-section:Summary");Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(320));surface(a);
  int almanac=first.getWindow().getAttributes().height;Assert.assertTrue(almanac>=token);Assert.assertNotNull(findDesc(surface(a),"Expand Summary"));
  a.data.reduceMotion=true;findDesc(surface(a),"Expand almanac contents").performClick();surface(a);findDesc(surface(a),"Jump to Summary").performClick();surface(a);surface(a);
  a.data.reduceMotion=false;
  ScrollView scroll=scroll(summary);int oldY=scroll.getScrollY();Assert.assertTrue("Jump scrollY="+oldY+" extent="+scroll.getHeight()+" content="+scroll.getChildAt(0).getHeight(),oldY>0);snap(a,"almanac_fitted");
  tap(a,"Token");Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(320));surface(a);
  tap(a,"Almanac");Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(320));surface(a);
  Assert.assertSame(summary,tag(surface(a),"almanac-section:Summary"));Assert.assertTrue("Per-tab scroll retained",scroll.getScrollY()>0);
  int restoreY=scroll.getScrollY();
  GrimoireData.Role child=a.data.official.get("boffin");
  CharacterPanel.showInWindow(a,child,null,null,false);surface(a);Assert.assertNotSame(first,a.sheet);Assert.assertTrue(first.isShowing());
  Assert.assertNotNull(findText(surface(a),child.ability));Assert.assertNull(findText(surface(a),"Open in Wiki"));
  a.dismissUserSheet();Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350));surface(a);Assert.assertSame(first,a.sheet);
  Assert.assertSame(summary,tag(surface(a),"almanac-section:Summary"));Assert.assertEquals(restoreY,scroll.getScrollY());
  System.out.println("fit heights overview="+overview+" token="+token+" almanac="+almanac+" retainedScroll="+restoreY);
 }
}
