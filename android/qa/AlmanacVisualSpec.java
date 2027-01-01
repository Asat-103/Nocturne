package com.pocketgrimoire.v2.nativeapp;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import java.util.*;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class AlmanacVisualSpec {
 final boolean baseline=Boolean.getBoolean("probe.baseline");
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(150));}
 MainActivity launch(String mode,int scale){
  Context c=RuntimeEnvironment.getApplication();for(String key:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(key,0).edit().clear().commit();
  new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.theme=mode;a.data.uiScale=scale;a.data.reduceMotion=true;a.applyTheme();a.showHome();return a;
 }
 View surface(MainActivity a){Dialog d=org.robolectric.shadows.ShadowDialog.getLatestDialog();if(d!=null&&!d.isShowing())d=null;View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
  int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
  if(d!=null){WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
  v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();return v;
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
 void checkRole(String prefix,String mode,int scale,String id,boolean dialog)throws Exception{
  MainActivity a=launch(mode,scale);GrimoireData.Role role=a.data.official.get(id);Assert.assertNotNull(role);
  if(dialog)CharacterPanel.showInWindow(a,role,"Add to draft",()->{});
  else CharacterPanel.show(a,role,"Add to draft",()->{});
  View surface=surface(a);Assert.assertNotNull(findText(surface,role.ability));Set<String> overview=sections(surface);
  snap(a,prefix+"_overview");
  tap(a,"Almanac"); 
  if(baseline){
   for(int i=0;i<50;i++){surface(a);Thread.sleep(35);}
   snap(a,prefix+"_almanac");return;
  }
  View summary=waitTag(a,"almanac-section:Summary");surface=surface(a);
  Assert.assertNotNull(tag(surface,"character-almanac-lead"));
  Assert.assertNotNull(findText(surface,role.ability));
  Set<String> almanac=sections(surface);
  Assert.assertTrue("No duplicate quick reference",almanac.isEmpty());
  Assert.assertNull(tag(surface,"almanac-section:Quick reference"));
  Assert.assertNull(findText(surface,"Official almanac"));
  Assert.assertNull(findDesc(surface,"Check for updated official almanacs"));
  Assert.assertEquals("Summary is the first article section",0,((ViewGroup)summary.getParent()).indexOfChild(summary));
  Assert.assertNotNull(findText(tag(surface,"character-almanac-lead"),role.ability));
  View info=tag(surface,"almanac-section:Information");
  if(info!=null){
   Assert.assertSame(summary.getParent(),info.getParent());
   ViewGroup article=(ViewGroup)summary.getParent();
   Assert.assertTrue(article.indexOfChild(summary)<article.indexOfChild(info));
   for(int i=article.indexOfChild(info)+1;i<article.getChildCount();i++){
    Object later=article.getChildAt(i).getTag();Assert.assertFalse(later instanceof String&&((String)later).startsWith("almanac-section:"));
   }
  }
  Assert.assertNotNull(tag(surface,"almanac-section:How to Run"));
  Assert.assertNotNull(tag(surface,"almanac-section:Examples"));
  Assert.assertNotNull(tag(surface,"almanac-contents"));
  Assert.assertNotNull(findText(surface,"Add to draft")); // contextual footer survives tab changes.
  assertContained(surface,tag(surface,"character-almanac-lead"));
  snap(a,prefix+"_almanac");
  View expand=findDesc(surface,"Expand almanac contents");Assert.assertNotNull(expand);expand.performClick();surface=surface(a);
  View jump=findDesc(surface,"Jump to Summary");Assert.assertNotNull(jump);jump.performClick();surface(a);
  ScrollView sc=scroll(summary);Assert.assertNotNull(sc);Assert.assertTrue("Contents did not scroll",sc.getScrollY()>0);
  Rect rect=new Rect();Assert.assertTrue("Summary wasn't visible",summary.getGlobalVisibleRect(rect));
  snap(a,prefix+"_summary");
  View example=tag(surface(a),"almanac-section:Examples");Assert.assertNotNull(example);AlmanacPresentation.jump(a,example);surface(a);
  assertWrapped(example);snap(a,prefix+"_examples");
  sc.scrollTo(0,0);surface(a);
  View favourite=findDesc(surface(a),"Add "+role.name+" to favourites");boolean already=false;if(favourite==null){favourite=findDesc(surface(a),"Remove "+role.name+" from favourites");already=true;}Assert.assertNotNull(favourite);favourite.performClick();surface(a);
  tap(a,"Overview");Assert.assertNotNull(findDesc(surface(a),(already?"Add ":"Remove ")+role.name));
  tap(a,"Token");Assert.assertNotNull(find(surface(a),x->x instanceof GrimoireBoard.TokenView));
  if(!role.reminders.isEmpty())Assert.assertNotNull(tag(surface(a),"character-section:Reminder tokens"));
  snap(a,prefix+"_token");
  tap(a,"Almanac");Assert.assertNotNull(tag(surface(a),"character-almanac-lead"));
  System.out.println(prefix+" role "+id+" shared sections "+overview.size()+" -> "+almanac.size()+", native lead/index/summary/examples/favourites/token pass");
 }
 @Test public void normalDark()throws Exception{checkRole("phone_dark","dark",100,"fortuneteller",false);}
 @Test @Config(qualifiers="w320dp-h640dp-hdpi") public void compactLight()throws Exception{checkRole("compact_light","light",125,"imp",false);}
 @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void tabletLight()throws Exception{checkRole("tablet_light","light",100,"philosopher",true);}
 @Test @Config(qualifiers="w640dp-h360dp-land-hdpi") public void landscapeDark()throws Exception{checkRole("land_dark","dark",100,"alchemist",true);}
}

