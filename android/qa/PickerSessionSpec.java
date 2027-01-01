package com.pocketgrimoire.v2.nativeapp;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class PickerSessionSpec {
  static View byDesc(View v,String prefix){if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith(prefix))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View f=byDesc(g.getChildAt(i),prefix);if(f!=null)return f;}return null;}
  @Test public void sharedPickerRowsRetainCallbacksAndBagCounts(){
    var context=RuntimeEnvironment.getApplication();for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","character-viewer"))context.getSharedPreferences(key,0).edit().clear().commit();new GrimoireData(context);context.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
    a.data.reduceMotion=true;a.data.allowDuplicates=false;a.data.bag.clear();a.data.bag.addAll(List.of("chef","imp","washerwoman"));
    a.getSharedPreferences("character-viewer",0).edit().clear().commit();
    a.data.pickerView=CharacterViewer.DOUBLE;
    List<GrimoireData.Role> roles=List.of(a.data.role("chef"),a.data.role("imp"),a.data.role("washerwoman"));
    ArrayList<String> clicked=new ArrayList<>();ArrayList<NativePicker.Tile> cards=new ArrayList<>();
    LinearLayout parent=a.vertical();
    NativePicker.rows(a,parent,roles,true,true,r->clicked.add(r.id),(r,t)->cards.add(t));
    Assert.assertEquals(3,cards.size());Assert.assertEquals(2,parent.getChildCount());
    cards.get(1).view.performClick();Assert.assertEquals(List.of("imp"),clicked);
    a.openInventory();Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
    View root=a.sheet.getWindow().getDecorView();View chef=byDesc(root,"Chef, 1 selected");
    Assert.assertNotNull(chef);chef.performClick();
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));
    Assert.assertFalse(a.data.bag.contains("chef"));Assert.assertEquals(2,a.data.bag.size());
    Assert.assertNotNull(byDesc(root,"Imp, 1 selected"));Assert.assertEquals(null,byDesc(root,"Chef, 1 selected"));
  }
}
