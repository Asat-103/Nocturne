package com.pocketgrimoire.v2.nativeapp;
import android.app.*;import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;
import java.io.*;import java.time.Duration;import java.util.*;import org.json.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class CharactersUiFullParitySpec {
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(70));}
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","character-viewer"})c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.homebrewDiscovery=true;a.data.reduceMotion=true;a.currentHomeTab=6;a.showHome();layout(a);return a;
    }
    View layout(MainActivity a){View r=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;measure(r,w,h);idle();return r;}
    View sheet(MainActivity a){Assert.assertNotNull(a.sheet);View r=a.sheet.getWindow().getDecorView();WindowManager.LayoutParams p=a.sheet.getWindow().getAttributes();measure(r,p.width>0?p.width:a.getResources().getDisplayMetrics().widthPixels,p.height>0?p.height:a.dp(570));idle();return r;}
    void measure(View r,int w,int h){r.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));r.layout(0,0,w,h);r.getViewTreeObserver().dispatchOnPreDraw();}
    View desc(View v,String key){CharSequence d=v.getContentDescription();if(d!=null&&d.toString().startsWith(key))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=desc(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    View text(View v,String key){if(v instanceof TextView t&&key.equals(t.getText().toString()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=text(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    View type(View v,Class<?> cls){if(cls.isInstance(v))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=type(g.getChildAt(i),cls);if(r!=null)return r;}return null;}
    void capture(View v,String name)throws Exception{Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File d=new File(System.getProperty("probe.output"));d.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(d,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
    @Test public void actualGlossaryFilterCreatorAndArchiveIsolation()throws Exception{
        MainActivity a=launch();CharactersUi ui=a.glossaryPage;int seats=a.data.players.size();String live=a.data.publicScript.toString();int saved=a.data.library.length();
        capture(layout(a),"01-glossary");
        View filter=desc(layout(a),"Character Filters");Assert.assertNotNull(filter);filter.performClick();
        View panel=sheet(a);View demons=desc(panel,"Demons, selected");Assert.assertNotNull(demons);demons.performClick();Assert.assertFalse(ui.state.glossary.teams.contains("demon"));capture(sheet(a),"02-filter");
        a.dismissUserSheet();layout(a);
        EditText search=(EditText)desc(layout(a),"Search names or abilities");Assert.assertNotNull(search);search.setText("imp");layout(a);Assert.assertEquals("imp",ui.state.glossary.query);
        // Excluding demons prevents the Imp exact role appearing, though other
        // matches can legitimately mention the text in their abilities.
        CharactersUi.CatalogAdapter ca=(CharactersUi.CatalogAdapter)((ListView)type(layout(a),CharactersUi.CatalogueList.class)).getAdapter();
        for(CharactersUi.Entry e:ca.entries)for(GrimoireData.Role r:e.roles)Assert.assertNotEquals("demon",r.team);
        search.setText("");layout(a);
        View make=text(layout(a),"Make Script");Assert.assertNotNull(make);make.performClick();layout(a);Assert.assertTrue(ui.creating());
        EditText title=(EditText)desc(layout(a),"Script title"),author=(EditText)desc(layout(a),"Script author");Assert.assertNotNull(title);Assert.assertNotNull(author);
        title.setText("Migration fixture");author.setText("Local test");
        ui.pickCharacters();View picker=sheet(a);EditText pickerSearch=(EditText)desc(picker,"Search names or abilities");Assert.assertNotNull(pickerSearch);
        pickerSearch.setText("imp");picker=sheet(a);
        View imp=desc(picker,"Imp, Demons, add");Assert.assertNotNull(imp);imp.performClick();Assert.assertTrue(ui.model.contains("imp"));
        capture(sheet(a),"03-picker");
        a.dismissUserSheet();layout(a);
        ui.model.add("chef");ui.model.add("washerwoman");ui.refreshCreatorRoster();layout(a);Assert.assertTrue(ui.model.canExport());
        capture(layout(a),"04-creator");
        ui.save();Assert.assertEquals(saved+1,a.data.library.length());Assert.assertEquals(seats,a.data.players.size());Assert.assertEquals(live,a.data.publicScript.toString());
        ui.preview();Dialog preview=org.robolectric.shadows.ShadowDialog.getLatestDialog();Assert.assertNotNull(preview);Assert.assertTrue(preview.isShowing());View pv=preview.getWindow().getDecorView();measure(pv,a.getResources().getDisplayMetrics().widthPixels,a.getResources().getDisplayMetrics().heightPixels);idle();capture(pv,"05-script-preview");preview.dismiss();
        ui.returnToList();layout(a);Assert.assertFalse(ui.creating());Assert.assertEquals("Migration fixture",ui.model.title());Assert.assertTrue(ui.model.contains("imp"));
    }
    @Test public void selectedHomebrewPreviewDoesNotImplicitlySave()throws Exception{
        MainActivity a=launch();CharactersUi ui=a.glossaryPage;
        ArrayList<HomebrewCatalog.Entry> roles=new ArrayList<>();
        for(int i=0;i<3;i++){JSONObject def=new JSONObject().put("id","hb:recycle_fixture_"+i).put("name","Local fixture "+i).put("team","townsfolk").put("ability","Each night, learn a fixture.").put("edition","homebrew");roles.add(new HomebrewCatalog.Entry(def,"Local author","","","",false));}
        HomebrewCatalog.Preview preview=new HomebrewCatalog.Preview(roles,"","",0);
        int before=ui.homebrew.entries().size();
        ui.showExportPreview(preview,()->{});View panel=sheet(a);capture(panel,"06-import-preview");
        View first=desc(panel,"Local fixture 0, Townsfolk");Assert.assertNotNull(first);first.performClick();panel=sheet(a);
        View save=desc(panel,"Save 1 selected homebrew characters");Assert.assertNotNull(save);Assert.assertTrue(save.isEnabled());Assert.assertEquals(before,ui.homebrew.entries().size());
        EditText search=(EditText)type(panel,EditText.class);Assert.assertNotNull(search);search.setText("Local fixture 2");panel=sheet(a);Assert.assertNotNull(desc(panel,"Local fixture 2"));Assert.assertNull(desc(panel,"Local fixture 0, Townsfolk"));
        capture(panel,"07-import-search");
        a.dismissUserSheet();Assert.assertEquals(before,ui.homebrew.entries().size());
    }
}
