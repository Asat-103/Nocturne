package com.pocketgrimoire.v2.nativeapp;
import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ReminderTray05 {
  void idle(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
  MainActivity app(){
    Context c=RuntimeEnvironment.getApplication();
    for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
    new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
    a.data.reduceMotion=true;a.data.resetGame();a.showBoard();idle(300);layout(a);return a;
  }
  View layout(MainActivity a){
    Dialog d=a.sheet!=null&&a.sheet.isShowing()?a.sheet:null;
    View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
    int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
    if(d!=null){WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
    v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle(70);return v;
  }
  View tagged(MainActivity a,String t){View v=layout(a).findViewWithTag(t);Assert.assertNotNull(t,v);return v;}
  void noBars(View root){
    if(root instanceof ScrollView||root instanceof HorizontalScrollView||root instanceof AbsListView||root instanceof EditText){
      Assert.assertFalse("Vertical scrollbar "+root.getTag(),root.isVerticalScrollBarEnabled());
      Assert.assertFalse("Horizontal scrollbar "+root.getTag(),root.isHorizontalScrollBarEnabled());
    }
    if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++)noBars(((ViewGroup)root).getChildAt(i));
  }
  void snap(MainActivity a,String name)throws Exception{
    View v=layout(a);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
    File out=new File(System.getProperty("probe.output"));out.mkdirs();
    try(FileOutputStream os=new FileOutputStream(new File(out,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,os);}b.recycle();
  }
  private void flow(String label)throws Exception{
    MainActivity a=app();a.reminderPicker(-1);idle(240);
    LinearLayout header=(LinearLayout)tagged(a,"reminder-tray-header");
    AnimatedSegments scope=(AnimatedSegments)tagged(a,"reminder-scope");
    EditText search=(EditText)tagged(a,"reminder-search-field");
    TextView searchButton=(TextView)tagged(a,"reminder-search-toggle"),grid=(TextView)tagged(a,"reminder-view");
    LinearLayout tiles=(LinearLayout)tagged(a,"reminder-tile-grid");ScrollView scroll=(ScrollView)tagged(a,"reminder-scroll");
    Assert.assertEquals(View.VISIBLE,scope.getVisibility());Assert.assertEquals(View.GONE,search.getVisibility());
    Assert.assertTrue(searchButton.getRight()<=grid.getLeft());Assert.assertTrue(grid.getLeft()-searchButton.getRight()>=a.dp(4));
    Assert.assertTrue(searchButton.getWidth()>=a.touchSize());Assert.assertTrue(grid.getWidth()>=a.touchSize());
    Assert.assertEquals("Search and scope share column",scope.getWidth()+scope.getLeft(),((View)scope.getParent()).getWidth());
    Assert.assertEquals(0,PanelScrollbars.gutterPx(scroll));Assert.assertEquals(0,scroll.getPaddingEnd());noBars(layout(a));snap(a,label+"-scope");
    scope.getChildAt(1).performClick();idle(130);layout(a);Assert.assertEquals(1,scope.selectedIndex());int allRows=tiles.getChildCount();Assert.assertTrue(allRows>0);scroll.scrollTo(0,a.dp(250));idle(100);Assert.assertTrue("Native scrolling retained",scroll.getScrollY()>0);
    searchButton.performClick();idle(100);layout(a);Assert.assertEquals(View.GONE,scope.getVisibility());Assert.assertEquals(View.VISIBLE,search.getVisibility());Assert.assertTrue(search.hasFocus());
    search.setText("ZZZ completely unmatched");layout(a);Assert.assertEquals(0,tiles.getChildCount());snap(a,label+"-search");
    searchButton.performClick();idle(100);layout(a);Assert.assertEquals(View.VISIBLE,scope.getVisibility());Assert.assertEquals(1,scope.selectedIndex());Assert.assertEquals(allRows,tiles.getChildCount());
    searchButton.performClick();idle(100);layout(a);Assert.assertEquals("ZZZ completely unmatched",search.getText().toString());Assert.assertEquals(0,tiles.getChildCount());
    Assert.assertTrue(search.performAccessibilityAction(0x1085701,null));layout(a);Assert.assertEquals(View.VISIBLE,scope.getVisibility());Assert.assertEquals(0,search.length());
    EditText custom=(EditText)tagged(a,"custom-reminder-field");TextView add=(TextView)tagged(a,"custom-reminder-add");
    View done=tagged(a,"reminder-done");Assert.assertEquals(View.VISIBLE,done.getVisibility());Assert.assertEquals(View.GONE,custom.getVisibility());
    Assert.assertEquals("Custom reminder",add.getContentDescription());int before=a.data.orphan.size();
    add.performClick();layout(a);Assert.assertEquals(View.GONE,done.getVisibility());Assert.assertEquals(View.VISIBLE,custom.getVisibility());
    View footer=tagged(a,"reminder-footer");
    Assert.assertTrue("Custom entry comes before weighted list while keyboard is shown",footer.getTop()<=scroll.getTop());
    Assert.assertEquals("Space-consuming headers are hidden while typing",View.GONE,header.getVisibility());
    View surface=a.sheetSurface;
    if(surface!=null){
      int width=surface.getWidth(),height=a.dp(165);
      surface.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
      surface.layout(0,0,width,height);
      int[] at=new int[2],field=new int[2];surface.getLocationOnScreen(at);custom.getLocationOnScreen(field);
      Assert.assertTrue("Editor remains in a very short IME-constrained sheet",field[1]>=at[1]&&field[1]+custom.getHeight()<=at[1]+height);
      layout(a);
    }

    custom.setText("   ");Assert.assertEquals("Cancel custom reminder",add.getContentDescription());
    custom.setText("Alpha QA marker");Assert.assertEquals("Confirm custom reminder",add.getContentDescription());snap(a,label+"-ready");
    add.performClick();idle(150);layout(a);Assert.assertEquals(before+1,a.data.orphan.size());Assert.assertEquals("Alpha QA marker",a.data.orphan.get(before).text);Assert.assertEquals("",custom.getText().toString());Assert.assertEquals("Custom reminder",add.getContentDescription());
    Assert.assertEquals(View.VISIBLE,done.getVisibility());Assert.assertEquals(View.GONE,custom.getVisibility());
    View recent=tagged(a,"reminder-recents");Assert.assertEquals(View.VISIBLE,recent.getVisibility());
    HorizontalScrollView recentScroll=(HorizontalScrollView)tagged(a,"reminder-recents-scroll");
    LinearLayout recents=(LinearLayout)recentScroll.getChildAt(0);Assert.assertEquals(1,recents.getChildCount());
    Assert.assertNotNull("Recent tray has a surface",recentScroll.getBackground());Assert.assertTrue(recentScroll.getPaddingStart()>0);Assert.assertTrue(recents.getChildAt(0) instanceof GrimoireBoard.Chip);
    Assert.assertEquals("Add custom Alpha QA marker",recents.getChildAt(0).getContentDescription());
    recents.getChildAt(0).performClick();layout(a);Assert.assertEquals(before+2,a.data.orphan.size());Assert.assertEquals(1,recents.getChildCount());
    Assert.assertNotEquals(a.data.orphan.get(before).uid,a.data.orphan.get(before+1).uid);
    noBars(layout(a));
    a.openBottom("Nested scroll",440,l->{LinearLayout body=a.vertical();for(int i=0;i<25;i++)a.add(body,a.pill("Test row "+i,false,()->{}),-1,48,2);ScrollView outer=a.scroll(body);outer.setTag("qa-nested-scroll");l.addView(outer,new LinearLayout.LayoutParams(-1,0,1));});
    idle(180);ScrollView nested=(ScrollView)tagged(a,"qa-nested-scroll");noBars(layout(a));nested.scrollTo(0,a.dp(300));idle(100);Assert.assertTrue(nested.getScrollY()>0);a.dismissUserSheet();idle(180);Assert.assertSame(scope,tagged(a,"reminder-scope"));noBars(layout(a));
    a.closeSheet();a.finish();
  }
  View described(View root,String value){
    if(value.equals(root.getContentDescription()))return root;
    if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View result=described(g.getChildAt(i),value);if(result!=null)return result;}
    return null;
  }
  @Test public void generalAlignmentMarkersCanBePlacedAndFoundInRecents(){
    MainActivity a=app();a.reminderPicker(-1);idle(200);
    LinearLayout inPlay=(LinearLayout)tagged(a,"reminder-in-play");
    View good=described(inPlay,"Add general Good Team"),evil=described(inPlay,"Add general Evil Team");
    Assert.assertNotNull(good);Assert.assertNotNull(evil);Assert.assertTrue(good.performClick());layout(a);
    Assert.assertEquals(1,a.data.orphan.size());Assert.assertEquals("Good Team",a.data.orphan.get(0).text);Assert.assertEquals("",a.data.orphan.get(0).roleId);
    View recent=described(tagged(a,"reminder-recents"),"Add general Good Team");Assert.assertNotNull(recent);
    Assert.assertTrue(recent.performClick());layout(a);Assert.assertEquals(2,a.data.orphan.size());
    Assert.assertNotEquals(a.data.orphan.get(0).uid,a.data.orphan.get(1).uid);
    AnimatedSegments scope=(AnimatedSegments)tagged(a,"reminder-scope");
    scope.getChildAt(1).performClick();idle(130);layout(a);
    Assert.assertNotNull(described(tagged(a,"reminder-in-play"),"Add general Evil Team"));
    tagged(a,"reminder-search-toggle").performClick();idle(100);layout(a);
    EditText search=(EditText)tagged(a,"reminder-search-field");search.setText("IS EVIL");layout(a);
    Assert.assertNotNull(described(tagged(a,"reminder-in-play"),"Add general Evil Team"));
    Assert.assertNull(described(tagged(a,"reminder-in-play"),"Add general Good Team"));
    a.closeSheet();a.finish();
  }
  @Test @Config(sdk=34,qualifiers="w960dp-h600dp-land-xhdpi") public void tabletGroupsAndSizes(){
    MainActivity a=app();
    a.data.players.add(new GrimoireData.Player("Demon","imp","imp",true));
    a.data.players.add(new GrimoireData.Player("Fortune","fortuneteller","fortuneteller",false));
    a.data.reminderGridSize=0;a.showBoard();layout(a);a.reminderPicker(-1);idle(180);layout(a);
    int[] widths=new int[3];
    for(int mode=0;mode<3;mode++){
      LinearLayout whole=(LinearLayout)tagged(a,"reminder-tile-grid");
      LinearLayout playing=(LinearLayout)tagged(a,"reminder-in-play");
      LinearLayout absent=(LinearLayout)tagged(a,"reminder-not-in-play");
      Assert.assertTrue(whole.indexOfChild(playing)<whole.indexOfChild(absent));
      Assert.assertTrue("Real gap and divider",whole.indexOfChild(absent)>whole.indexOfChild(playing)+1);
      LinearLayout row=(LinearLayout)playing.getChildAt(1);
      LinearLayout tile=(LinearLayout)row.getChildAt(0);
      widths[mode]=tile.getChildAt(0).getMeasuredWidth();
      Assert.assertTrue(widths[mode]>0);
      Assert.assertTrue(tagged(a,"reminder-view").getWidth()>=a.touchSize());
      Assert.assertTrue(tagged(a,"reminder-done").getHeight()>=a.touchSize());
      if(mode<2){tagged(a,"reminder-view").performClick();idle(150);layout(a);}
    }
    Assert.assertTrue("Small, medium, large are visually different",widths[0]<widths[1]&&widths[1]<widths[2]);
    a.closeSheet();a.finish();
  }
  @Test public void phone()throws Exception{flow("phone");}
  @Test @Config(sdk=34,qualifiers="w640dp-h360dp-land-mdpi") public void landscape()throws Exception{flow("landscape");}
  @Test @Config(sdk=34,qualifiers="w320dp-h640dp-mdpi") public void compact()throws Exception{flow("compact");}
}
