package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.graphics.drawable.GradientDrawable;
import android.os.Looper;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.time.Duration;
import java.util.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PlayerControls08Spec {
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));}
    private MainActivity start(){
        for(String p:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
            RuntimeEnvironment.getApplication().getSharedPreferences(p,0).edit().clear().commit();
        new GrimoireData(RuntimeEnvironment.getApplication());
        RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.resetGame();a.data.reduceMotion=true;
        for(String id:List.of("chef","imp","empath","washerwoman","monk","spy","mayor"))
            a.data.players.add(new GrimoireData.Player(id,id,id,false));
        a.showBoard();page(a,false);return a;
    }
    private View page(MainActivity a,boolean modal){
        Dialog d=modal&&a.sheet!=null&&a.sheet.isShowing()?a.sheet:null;
        View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(d!=null){WindowManager.LayoutParams z=d.getWindow().getAttributes();if(z.width>0)w=z.width;if(z.height>0)h=z.height;}
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);idle();return v;
    }
    private View desc(View v,String key){
        if(key.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View q=desc(g.getChildAt(i),key);if(q!=null)return q;}return null;
    }
    private View findText(View v,String key){
        if(v instanceof TextView t&&key.equals(t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim()))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View q=findText(g.getChildAt(i),key);if(q!=null)return q;}return null;
    }
    private EditText field(View v,String hint){
        if(v instanceof EditText e&&hint.contentEquals(e.getHint()==null?"":e.getHint()))return e;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){EditText q=field(g.getChildAt(i),hint);if(q!=null)return q;}return null;
    }
    private void tap(View v){Assert.assertNotNull(v);Assert.assertTrue(v.performClick());idle();}
    @Test public void contextualReminderSideAndFinishedInput(){
        MainActivity a=start();a.openPlayer(0);View p=page(a,true);p=page(a,true);
        EditText name=field(p,"Player name"),notes=field(p,"Private player notes");
        Assert.assertNotNull(name);Assert.assertNotNull(notes);Assert.assertEquals(EditorInfo.IME_ACTION_DONE,name.getImeOptions()&EditorInfo.IME_MASK_ACTION);
        View nameDone=desc(p,"Finish editing player name");
        Assert.assertNotNull(nameDone);Assert.assertSame("Done occupies the field, not an adjacent column",name.getParent(),nameDone.getParent());
        Assert.assertEquals(View.GONE,nameDone.getVisibility());
        name.requestFocus();name.setText("Edited seat");Assert.assertEquals(View.VISIBLE,nameDone.getVisibility());tap(nameDone);
        Assert.assertEquals(View.GONE,nameDone.getVisibility());
        Assert.assertFalse(name.hasFocus());Assert.assertEquals("Edited seat",a.data.players.get(0).name);
        notes.requestFocus();notes.setText("one\ntwo");tap(desc(p,"Finish editing player notes"));
        Assert.assertFalse(notes.hasFocus());Assert.assertEquals("one\ntwo",a.data.players.get(0).notes);
        tap(findText(p,"Edit Panel"));View editor=page(a,true);editor=page(a,true);
        View side=desc(editor,"Move add reminder button to opposite side");
        Assert.assertNotNull(side);Assert.assertEquals(View.GONE,side.getVisibility());
        tap(desc(editor,"Reminders control. Hold to move. Use the side control to change add button placement."));
        Assert.assertEquals(View.VISIBLE,side.getVisibility());tap(side);
        tap(desc(editor,"Save layout"));p=page(a,true);p=page(a,true);
        View add=desc(p,"Add reminder");
        Assert.assertEquals(1,((ViewGroup)add.getParent()).indexOfChild(add));
        a.closeSheet();a.openNotes();View board=page(a,false);EditText st=board.findViewWithTag("storyteller-note-editor");
        Assert.assertNotNull(st);st.requestFocus();st.setText("private\nnotes");tap(desc(board,"Finish editing Storyteller notes"));
        Assert.assertEquals("private\nnotes",a.data.notes);Assert.assertFalse(st.hasFocus());a.finish();
    }
    @Test public void infoSideTransactionalAndWarningColor()throws Exception{
        MainActivity a=start();TokenStudio.showHub(a,a.data);View info=page(a,true);info=page(a,true);
        View edit=desc(info,"Customize info layout");Assert.assertNotNull(edit);Assert.assertEquals(Gravity.CENTER,((LinearLayout)edit.getParent()).getGravity());
        View attach=desc(info,"Attach character tokens");Assert.assertEquals(0,((ViewGroup)attach.getParent()).indexOfChild(attach));
        tap(edit);View editor=page(a,true);editor=page(a,true);
        View side=desc(editor,"Move attach button to opposite side");Assert.assertNotNull(side);Assert.assertEquals(View.GONE,side.getVisibility());
        tap(desc(editor,"Attachments information control; hold to move"));Assert.assertEquals(View.VISIBLE,side.getVisibility());tap(side);
        Assert.assertFalse(a.uiPersonalization.infoAttachRight());tap(desc(editor,"Save information layout"));
        info=page(a,true);info=page(a,true);attach=desc(info,"Attach character tokens");
        Assert.assertNotNull(attach);Assert.assertEquals(1,((ViewGroup)attach.getParent()).indexOfChild(attach));
        Assert.assertTrue(a.uiPersonalization.infoAttachRight());
        String json=a.uiPersonalization.toJson();JSONObject layout=new JSONObject(json);
        Assert.assertEquals(9,layout.getInt("version"));Assert.assertTrue(layout.getBoolean("infoAttachRight"));
        Assert.assertTrue(UiPersonalization.open(a).infoAttachRight());
        layout.remove("infoAttachRight");layout.put("version",8);
        a.uiPersonalization.importJson(layout.toString());Assert.assertFalse(a.uiPersonalization.infoAttachRight());
        a.closeSheet();a.data.accent="teal";a.applyTheme();a.moreMenu();View tools=page(a,true);tools=page(a,true);
        LinearLayout archive=(LinearLayout)desc(tools,"Start New"),end=(LinearLayout)desc(tools,"End game");
        Assert.assertEquals(GrimToolsController.archiveWarningColor(a.data.theme.equals("light")),((TextView)archive.getChildAt(1)).getCurrentTextColor());
        Assert.assertNotEquals(MainActivity.GOLD,((TextView)archive.getChildAt(1)).getCurrentTextColor());
        Assert.assertEquals(MainActivity.SURFACE,((GradientDrawable)archive.getBackground()).getColor().getDefaultColor());
        Assert.assertEquals(MainActivity.RED,((TextView)end.getChildAt(1)).getCurrentTextColor());
        View disclosure=tools.findViewWithTag("grim-more-arrangement-disclosure");Assert.assertNotNull(disclosure);if(!disclosure.isSelected())tap(disclosure);tools=page(a,true);
        View small=tools.findViewWithTag("grim-token-size-smaller"),large=tools.findViewWithTag("grim-token-size-larger"),slider=tools.findViewWithTag("grim-token-scale");
        Assert.assertNotNull(small);Assert.assertNotNull(large);Assert.assertNotNull(slider);
        Assert.assertEquals("Equal accessible touch targets",small.getMeasuredWidth(),large.getMeasuredWidth());Assert.assertTrue(small.getMeasuredWidth()>=a.dp(48));Assert.assertTrue("Visual circle sizes remain distinct",((ViewGroup)small).getChildAt(0).getMeasuredWidth()<((ViewGroup)large).getChildAt(0).getMeasuredWidth());Assert.assertEquals(0,((ViewGroup)slider.getParent()).indexOfChild(small));Assert.assertEquals(2,((ViewGroup)slider.getParent()).indexOfChild(large));
        a.finish();
    }
    @Test public void largeHorizontalSpacingRemainsOneCompactRule(){
        MainActivity a=start();UiPersonalization u=a.uiPersonalization;
        List<String> order=new ArrayList<>(u.controlOrder());
        a.openPlayer(0);View first=page(a,true);View normal=first.findViewWithTag("player-spacing-line:divider:1");
        Assert.assertNotNull(normal);LinearLayout.LayoutParams n=(LinearLayout.LayoutParams)normal.getLayoutParams();
        a.closeSheet();u.applyControls(order,Map.of("divider:1",6),false);a.openPlayer(0);
        View large=page(a,true).findViewWithTag("player-spacing-line:divider:1");
        Assert.assertNotNull(large);LinearLayout.LayoutParams l=(LinearLayout.LayoutParams)large.getLayoutParams();
        Assert.assertEquals(n.height,l.height);
        Assert.assertTrue(l.topMargin>n.topMargin);
        Assert.assertTrue(l.height+l.topMargin+l.bottomMargin<a.dp(48));
        a.finish();
    }
    @Test public void legacyVerticalSpacerRetiredWithoutDroppingControls(){
        MainActivity a=start();UiPersonalization u=a.uiPersonalization;
        List<String> ids=new ArrayList<>(u.controlOrder());ids.add(2,"divider-v:5");
        u.applyControls(ids,Map.of("divider-v:5",5),false);
        a.openPlayer(0);View p=page(a,true);Assert.assertNull(p.findViewWithTag("player-spacing-line:divider-v:5"));
        Assert.assertNotNull(desc(p,"Add reminder"));tap(findText(p,"Edit Panel"));View editor=page(a,true);
        Assert.assertNull(findText(editor,"Vertical"));tap(desc(editor,"Save layout"));
        Assert.assertFalse(u.controlOrder().contains("divider-v:5"));Assert.assertEquals(UiPersonalization.defaultControls(),u.controlOrder());a.finish();
    }
}
