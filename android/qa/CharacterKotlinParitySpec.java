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
import java.util.concurrent.atomic.AtomicInteger;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class CharacterKotlinParitySpec {
 void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(80));}
 Context ctx(){return RuntimeEnvironment.getApplication();}
 MainActivity app(){
  for(String key:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","character-viewer"))ctx().getSharedPreferences(key,0).edit().clear().commit();
  new GrimoireData(ctx());ctx().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;return a;
 }
 void layout(View v,int width){v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));v.layout(0,0,width,v.getMeasuredHeight());idle();}
 void shot(View v,String name)throws Exception{Bitmap b=Bitmap.createBitmap(v.getMeasuredWidth(),v.getMeasuredHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File dir=new File(System.getProperty("probe.output"));dir.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
 View findDesc(View v,String prefix){if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith(prefix))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View hit=findDesc(g.getChildAt(i),prefix);if(hit!=null)return hit;}return null;}
 View findType(View v,Class<?> type){if(type.isInstance(v))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=findType(g.getChildAt(i),type);if(found!=null)return found;}return null;}
 @Test public void persistedViewerAndNativeTiles()throws Exception{
  boolean kotlin=false;try{CharacterViewer.class.getDeclaredField("Companion");kotlin=true;}catch(NoSuchFieldException old){}
  Assert.assertEquals(Boolean.getBoolean("probe.kotlin"),kotlin);
  System.out.println("Actual CharacterViewer implementation: "+(kotlin?"Kotlin":"Java baseline"));
  MainActivity a=app();
  String scope="migration-test";a.getSharedPreferences("character-viewer",0).edit().putInt(scope+".size",2).putInt(scope+".mode",2).putBoolean(scope+".info",false).commit();
  CharacterViewer initial=new CharacterViewer(a,scope,CharacterViewer.SINGLE,true);
  Assert.assertEquals(CharacterViewer.DOUBLE,initial.mode);Assert.assertEquals(120,CharacterViewer.SIZES[initial.zoom]);Assert.assertFalse(initial.abilities);
  initial.mode(CharacterViewer.ICONS);Assert.assertFalse(initial.abilities);initial.toggleInfo();Assert.assertTrue(initial.abilities);
  initial.zoom(8);CharacterViewer restored=new CharacterViewer(a,scope,CharacterViewer.SINGLE,true);
  Assert.assertEquals(CharacterViewer.ICONS,restored.mode);Assert.assertTrue(restored.abilities);Assert.assertEquals(115,CharacterViewer.SIZES[restored.zoom]);
  restored.zoom(999);Assert.assertEquals(130,CharacterViewer.SIZES[restored.zoom]);restored.zoom(-4);Assert.assertEquals(75,CharacterViewer.SIZES[restored.zoom]);
  a.getSharedPreferences("character-viewer",0).edit().putInt("picker.mode",CharacterViewer.TILES).commit();
  Assert.assertEquals(CharacterViewer.DOUBLE,new CharacterViewer(a,"picker",CharacterViewer.DOUBLE,false).mode);
  AtomicInteger changed=new AtomicInteger();LinearLayout options=restored.controls(changed::incrementAndGet);View info=findDesc(options,"Hide character abilities");Assert.assertNotNull(info);Assert.assertTrue(info.performClick());Assert.assertEquals(1,changed.get());Assert.assertFalse(restored.abilities);
  LinearLayout stage=a.vertical();stage.addView(options,new LinearLayout.LayoutParams(-1,a.dp(60)));a.setContentView(stage);idle();layout(stage,a.dp(375));
  View menu=findDesc(options,"Character view:");Assert.assertNotNull(menu);menu.performClick();idle();
  Dialog popup=org.robolectric.shadows.ShadowDialog.getLatestDialog();Assert.assertNotNull(popup);Assert.assertTrue(popup.isShowing());
  View two=findDesc(popup.getWindow().getDecorView(),"Two Columns");Assert.assertNotNull(two);two.performClick();idle();
  Assert.assertEquals(CharacterViewer.DOUBLE,restored.mode);Assert.assertTrue(restored.abilities);Assert.assertEquals(2,changed.get());
  SeekBar slider=(SeekBar)findType(popup.getWindow().getDecorView(),SeekBar.class);Assert.assertNotNull(slider);
  SeekBar.OnSeekBarChangeListener drag=Shadows.shadowOf(slider).getOnSeekBarChangeListener();Assert.assertNotNull(drag);int previousZoom=restored.zoom;
  drag.onStartTrackingTouch(slider);drag.onProgressChanged(slider,7,true);Assert.assertEquals(previousZoom,restored.zoom);drag.onStopTrackingTouch(slider);Assert.assertEquals(7,restored.zoom);Assert.assertEquals(3,changed.get());
  View fitted=findDesc(popup.getWindow().getDecorView(),"Fit to Screen");Assert.assertNotNull(fitted);fitted.performClick();idle();Assert.assertEquals(CharacterViewer.FITTED,restored.mode);Assert.assertFalse(slider.isShown());popup.dismiss();
  int geometry=0;
  for(int mode=0;mode<=CharacterViewer.FITTED;mode++)for(int zoom=0;zoom<CharacterViewer.SIZES.length;zoom++)for(int width:new int[]{a.dp(180),a.dp(260),a.dp(411),a.dp(620),a.dp(1000)})for(boolean bare:new boolean[]{true,false})for(boolean infoOn:new boolean[]{true,false}){
   restored.mode=mode;restored.zoom=zoom;restored.abilities=infoOn;int factor=CharacterViewer.SIZES[zoom];int base=mode==0?(bare?42:65):mode==1?52:mode==2?38:mode==4?30:57;Assert.assertEquals(Math.round(base*factor/100f),restored.artSize(bare));
   int cols=mode==1?1:mode==2||mode==4?2:mode==3?Math.max(2,Math.min(4,width/a.dp(124*factor/100f))):Math.max(2,Math.min(8,width/Math.max(infoOn?a.dp(105):0,Math.max(ScriptTools.touch(a)+a.dp(12),a.dp(75*factor/100f)))));Assert.assertEquals(cols,restored.columns(width,bare));geometry++;
  }
  System.out.println("Viewer geometry: "+geometry+" exact legacy combinations; floating mode/drag/info controls pass");
  List<GrimoireData.Role> roles=new ArrayList<>();for(String id:Arrays.asList("fortuneteller","imp","drunk","poisoner","lordoftyphon","spiritofivory"))roles.add(a.data.official.get(id));
  JSONObject raw=new JSONObject().put("id","fixture-homebrew").put("name","Fixture Homebrew").put("team","outsider").put("ability","A private test definition with no network artwork.");
  roles.add(new GrimoireData.Role(raw));
  int width=a.dp(375),scenarios=0;
  for(String theme:Arrays.asList("dark","light")){
   a.data.theme=theme;a.applyTheme();
   CharacterViewer viewer=new CharacterViewer(a,"parity-"+theme,CharacterViewer.SINGLE,true);
   for(int mode=CharacterViewer.ICONS;mode<=CharacterViewer.FITTED;mode++){
    viewer.mode(mode);
    viewer.zoom(mode==CharacterViewer.ICONS?5:mode==CharacterViewer.DOUBLE?8:5);
    boolean bare=mode!=CharacterViewer.TILES;
    boolean showInfo=mode!=CharacterViewer.ICONS;
    LinearLayout host=a.vertical();host.setPadding(a.dp(6),a.dp(6),a.dp(6),a.dp(6));host.setBackgroundColor(MainActivity.BG);
    AtomicInteger hooks=new AtomicInteger(),taps=new AtomicInteger(),refs=new AtomicInteger();
    viewer.rows(host,roles,bare,showInfo,r->taps.incrementAndGet(),r->refs.incrementAndGet(),(r,card)->{
     hooks.incrementAndGet();
     Assert.assertEquals(r.name,card.name.getText().toString());
     Assert.assertEquals(showInfo?View.VISIBLE:View.GONE,card.ability.getVisibility());
     Assert.assertTrue(card.view.performClick());Assert.assertTrue(card.view.performLongClick());
     Assert.assertTrue(bare?card.art instanceof ImageView:card.art instanceof GrimoireBoard.TokenView);
    });
    Assert.assertEquals(roles.size(),hooks.get());Assert.assertEquals(roles.size(),taps.get());Assert.assertEquals(roles.size(),refs.get());
    layout(host,width);Assert.assertTrue(host.getMeasuredHeight()>0);
    shot(host,theme+"-mode"+mode);scenarios++;
   }
  }
  System.out.println("CharacterViewer "+scenarios+" native visual scenarios; mode, legacy zoom, info, callbacks, homebrew placeholder and card hooks PASS");
 }
 @Test public void referenceFactsExactOfficialAndCustom()throws Exception{
  GrimoireData d=new GrimoireData(ctx());int count=0,expectedJinxes=0;
  for(GrimoireData.Role role:d.official.values()){
   CharacterReferenceFacts facts=CharacterReferenceFacts.build(d,role);
   Assert.assertFalse(facts.homebrew);Assert.assertEquals(CharactersUi.teamLabel(role.team),facts.team);Assert.assertEquals(CharactersUi.editionLabel(role.edition),facts.edition);
   java.util.regex.Matcher bracket=java.util.regex.Pattern.compile("\\[([^\\]]+)\\]").matcher(role.ability==null?"":role.ability);List<String> setup=new ArrayList<>();while(bracket.find())setup.add(bracket.group(1));
   Assert.assertEquals(role.setup||!setup.isEmpty()?setup.isEmpty()?"This character modifies setup.":String.join(" · ",setup):null,facts.setup);
   LinkedHashMap<String,Integer> labels=new LinkedHashMap<>();for(String entry:role.reminders)if(entry!=null&&!entry.trim().isEmpty())labels.put(entry,labels.getOrDefault(entry,0)+1);Assert.assertEquals(labels,facts.reminders);
   Assert.assertEquals(expectedNight(role.first,role),facts.firstNight);Assert.assertEquals(expectedNight(role.other,role),facts.otherNight);
   Set<String> jinx=new LinkedHashSet<>();for(int i=0;i<d.jinxes.length();i++){JSONObject base=d.jinxes.optJSONObject(i);if(base==null)continue;String left=base.optString("id");JSONArray pairs=base.optJSONArray("jinx");if(pairs==null)continue;for(int k=0;k<pairs.length();k++){JSONObject pair=pairs.optJSONObject(k);if(pair==null)continue;String right=pair.optString("id"),why=pair.optString("reason");if(left.equals(role.id)||right.equals(role.id)){String partner=left.equals(role.id)?right:left;if(!partner.isEmpty()&&!why.isEmpty())jinx.add(partner+"\u0000"+why);}}}
   JSONArray custom=role.raw.optJSONArray("jinxes");if(custom!=null)for(int i=0;i<custom.length();i++){JSONObject pair=custom.optJSONObject(i);if(pair!=null&&!pair.optString("id").isEmpty()&&!pair.optString("reason").isEmpty())jinx.add(pair.optString("id")+"\u0000"+pair.optString("reason"));}
   Set<String> actual=new LinkedHashSet<>();for(CharacterReferenceFacts.Jinx line:facts.jinxes)actual.add(line.id+"\u0000"+line.reason);Assert.assertEquals(jinx,actual);expectedJinxes+=actual.size();count++;
  }
  Assert.assertEquals(181,count);
  JSONArray jinx=new JSONArray().put(new JSONObject().put("id","imp").put("reason","Test jinx")).put(new JSONObject().put("id","imp").put("reason","Test jinx"));
  JSONObject raw=new JSONObject().put("id","customFixture").put("name","Custom Fixture").put("team","outsider").put("ability","Test ability [+1 Outsider]").put("reminders",new JSONArray().put("Marked").put("Marked")).put("jinxes",jinx);
  CharacterReferenceFacts facts=CharacterReferenceFacts.build(d,new GrimoireData.Role(raw));
  Assert.assertTrue(facts.homebrew);Assert.assertEquals("Homebrew · unofficial",facts.edition);Assert.assertEquals("+1 Outsider",facts.setup);Assert.assertEquals(Integer.valueOf(2),facts.reminders.get("Marked"));Assert.assertEquals(1,facts.jinxes.size());Assert.assertEquals("imp",facts.jinxes.get(0).id);
  try{facts.reminders.put("bad",1);Assert.fail("Facts unexpectedly mutable");}catch(UnsupportedOperationException expected){}
  try{facts.jinxes.clear();Assert.fail("Facts unexpectedly mutable");}catch(UnsupportedOperationException expected){}
  System.out.println("Immutable public reference facts: "+count+" exact official roles, "+expectedJinxes+" verified jinx entries, custom source/dedup PASS");
 }
 String expectedNight(String value,GrimoireData.Role role){if(value.isEmpty())return null;String s=MainActivity.nightInstruction(value,role);String suffix="\nReminder tokens: "+String.join(" · ",new LinkedHashSet<>(role.reminders));return s.endsWith(suffix)?s.substring(0,s.length()-suffix.length()):s;}
}

