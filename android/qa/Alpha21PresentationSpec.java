package com.pocketgrimoire.v2.nativeapp;
import android.graphics.Bitmap;
import android.os.Looper;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class Alpha21PresentationSpec {
 private MainActivity launch(){
  var c=RuntimeEnvironment.getApplication();
  c.getSharedPreferences("pg_native_v2",0).edit().clear().commit();
  c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("known_install",true).putBoolean("context_hints_enabled",false).commit();
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;return a;
 }
 private View layout(MainActivity a){
  var v=a.getWindow().getDecorView();var d=a.getResources().getDisplayMetrics();
  v.measure(View.MeasureSpec.makeMeasureSpec(d.widthPixels,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(d.heightPixels,View.MeasureSpec.EXACTLY));v.layout(0,0,d.widthPixels,d.heightPixels);
  Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));return v;
 }
 @Test public void travellerArtAndNamesIgnorePrivateAlignment(){
  MainActivity a=launch();var role=a.data.role("beggar");Assert.assertEquals("traveller",role.team);
  Bitmap neutral=a.data.roleArt(role,"neutral");
  Assert.assertNotNull(neutral);Assert.assertSame(neutral,a.data.roleArt(role,"good"));Assert.assertSame(neutral,a.data.roleArt(role,"evil"));
  Assert.assertSame(neutral,a.data.image("characters/beggar.webp"));
  SpannableString source=new SpannableString("Beggar");ClickableSpan link=new ClickableSpan(){public void onClick(View v){}};
  source.setSpan(link,0,source.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  Spanned ink=(Spanned)TravellerInk.text(source,"traveller",false);
  Assert.assertEquals(2,ink.getSpans(0,ink.length(),ForegroundColorSpan.class).length);
  Assert.assertSame(link,ink.getSpans(0,ink.length(),ClickableSpan.class)[0]);
  TextView name=new TextView(a);TravellerInk.name(name,role,"Beggar");
  TravellerInk.name(name,a.data.role("chef"),"Chef");Assert.assertEquals("Chef",name.getText().toString());
  a.finish();
 }
 @Test public void scriptLikesSameMetadataRowAndZeroHidden()throws Exception{
  MainActivity a=launch();
  NativeScriptCard c=new NativeScriptCard(a,a.data,s->{},s->{},null,null,0);
  JSONObject item=new JSONObject().put("name","Fixture").put("author","Tester").put("script_type","Full").put("version","1.0.0").put("score",0);
  c.bind(item,0,false);
  TextView metric=c.findViewWithTag("script-likes"),meta=c.findViewWithTag("script-meta");
  Assert.assertNotNull(metric);Assert.assertNotNull(meta);Assert.assertSame(meta.getParent(),metric.getParent());Assert.assertEquals(View.GONE,metric.getVisibility());
  c.bind(item.put("score",18),0,false);Assert.assertEquals(View.VISIBLE,metric.getVisibility());Assert.assertEquals("18",metric.getText().toString());Assert.assertTrue(metric.getContentDescription().toString().contains("likes"));
  a.finish();
 }
 @Test public void settingsArchiveShortcutStaysInSettingsScene(){
  MainActivity a=launch();a.navigateHomeTab(4);View root=layout(a);View shortcut=root.findViewWithTag("settings-archives");
  View scene=a.root;Assert.assertNotNull(shortcut);Assert.assertTrue(shortcut.performClick());layout(a);Assert.assertEquals(4,a.currentHomeTab);Assert.assertSame(scene,a.root);Assert.assertEquals("archives",a.settingsRoute);a.onBackPressed();layout(a);Assert.assertEquals(4,a.currentHomeTab);Assert.assertEquals("",a.settingsRoute);a.closeSettings();layout(a);Assert.assertEquals(0,a.currentHomeTab);a.finish();
 }
}
