package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

/** Exact native ARGB parity and live editor behavior, same Java-facing API. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class TokenStudioParity {
    private final SortedMap<String,String> digests=new TreeMap<>();
    private MainActivity app(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.reduceMotion=true;a.data.theme="dark";a.data.accent="gold";a.applyTheme();
        a.data.players.clear();a.data.players.add(new GrimoireData.Player("Seat A","drunk","fortuneteller",false));
        a.data.players.add(new GrimoireData.Player("Seat B","imp","imp",true));a.data.players.add(new GrimoireData.Player("Seat C","chef","chef",false));
        a.data.customInfo=new JSONArray();a.data.customInfo.put(new JSONArray().put("Test front").put("Test reverse").put(2));
        a.data.bluffGroups.clear();a.data.verticalInfoTokens=true;a.showBoard();layout(a,null);return a;
    }
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120));}
    private View layout(MainActivity a,Dialog dialog){
        View v=dialog==null?a.getWindow().getDecorView():dialog.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(dialog!=null){WindowManager.LayoutParams p=dialog.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();v.getViewTreeObserver().dispatchOnPreDraw();return v;
    }
    private View current(MainActivity a){idle();Dialog d=a.sheet;layout(a,d);layout(a,d);Assert.assertNotNull(a.sheetBody);return a.sheetBody;}
    private View desc(View v,String name){
        if(v.getContentDescription()!=null&&name.contentEquals(v.getContentDescription()))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View result=desc(g.getChildAt(i),name);if(result!=null)return result;}return null;
    }
    private View text(View v,String name){
        if(v instanceof TextView t&&(name.contentEquals(t.getText())||(t.isClickable()&&t.getText().toString().endsWith(name))))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View result=text(g.getChildAt(i),name);if(result!=null)return result;}return null;
    }
    private EditText edit(View v,String hint){
        if(v instanceof EditText t&&hint.contentEquals(t.getHint()))return t;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){EditText result=edit(g.getChildAt(i),hint);if(result!=null)return result;}return null;
    }
    private void tap(View v){Assert.assertNotNull(v);Assert.assertTrue("Click failed: "+v.getClass().getName()+" "+v.getContentDescription(),v.performClick());idle();}
    private void record(View v,String name)throws Exception{
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        MessageDigest md=MessageDigest.getInstance("SHA-256");md.update(ByteBuffer.allocate(8).putInt(b.getWidth()).putInt(b.getHeight()).array());
        int[] p=new int[b.getWidth()*b.getHeight()];b.getPixels(p,0,b.getWidth(),0,0,b.getWidth(),b.getHeight());
        ByteBuffer bb=ByteBuffer.allocate(p.length*4);for(int c:p)bb.putInt(c);md.update(bb.array());digests.put(name,HexFormat.of().formatHex(md.digest()));
        File o=new File(System.getProperty("probe.output"),name+".png");try(FileOutputStream f=new FileOutputStream(o)){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();
    }
    private void showCharacterRestoresPicker(){
        MainActivity a=app();
        TokenStudio.showHub(a,a.data);View hub=current(a);
        tap(desc(hub,"Show character"));View picker=current(a);
        Assert.assertNotNull(text(picker,"Close"));Assert.assertNull(text(picker,"Cancel"));
        EditText query=edit(picker,"Search characters");Assert.assertNotNull(query);
        query.setText("Chef");idle();current(a);
        View surface=a.sheetSurface,owner=a.sheet==null?a.root:surface;
        int oldAccess=owner.getImportantForAccessibility(),depth=a.sheetHistory.size();
        var page=a.activePage;var pickerDialog=a.sheet;
        for(int attempt=0;attempt<2;attempt++){
            tap(desc(picker,"Chef"));
            Assert.assertSame("Picker must remain mounted during reveal",picker,a.sheetBody);
            Assert.assertSame(surface,a.sheetSurface);Assert.assertSame(page,a.activePage);
            Assert.assertSame(pickerDialog,a.sheet);Assert.assertEquals(depth,a.sheetHistory.size());
            Assert.assertEquals(1,a.privateLayers.size());
            Assert.assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,owner.getImportantForAccessibility());
            Dialog reveal=ShadowDialog.getLatestDialog();Assert.assertNotSame(pickerDialog,reveal);
            View player=layout(a,reveal);layout(a,reveal);
            Assert.assertNotNull(desc(player,"Chef"));
            Assert.assertNull("Private picker must not be a child of the public reveal",edit(player,"Search characters"));
            View close=desc(player,"Return to characters");Assert.assertNotNull(close);
            if(attempt==0)tap(close);else {reveal.onBackPressed();idle();}
            Assert.assertTrue(a.privateLayers.isEmpty());Assert.assertNull(a.privateOverlayView);
            Assert.assertSame(picker,current(a));Assert.assertSame(query,edit(picker,"Search characters"));
            Assert.assertEquals("Chef",query.getText().toString());
            Assert.assertEquals(oldAccess,owner.getImportantForAccessibility());
        }
        tap(text(picker,"Close"));Assert.assertSame(hub,current(a));
        a.finish();
    }
    @Test public void showCharacterRestoresPickerPhone(){showCharacterRestoresPicker();}
    @Test @Config(qualifiers="w960dp-h600dp-land-hdpi") public void showCharacterRestoresPickerTabletLandscape(){showCharacterRestoresPicker();}
    @Test @Config(qualifiers="w720dp-h1000dp-port-hdpi") public void showCharacterRestoresPickerTabletPortrait(){showCharacterRestoresPicker();}
    @Test public void liveInfoGridReorderUsesStableViewsAndPersists(){
        MainActivity a=app();
        TokenStudio.showHub(a,a.data);View hub=current(a);
        View before=hub.findViewWithTag("info-order:builtin:0");
        View second=hub.findViewWithTag("info-order:builtin:1");
        Assert.assertNotNull(before);Assert.assertNotNull(second);
        Assert.assertTrue(second.performAccessibilityAction(0x1021070,null));
        Assert.assertEquals("builtin:1",a.data.infoTokenOrder.get(0));
        Assert.assertSame(before,hub.findViewWithTag("info-order:builtin:0"));
        Assert.assertSame(second,hub.findViewWithTag("info-order:builtin:1"));
        current(a);Assert.assertTrue(second.getLeft()<before.getLeft());
        a.finish();
    }
    @Test public void nativeSelectionFormattingKeepsEditableAndCanRestyle(){
        MainActivity a=app();TokenStudio.showHub(a,a.data);
        tap(desc(current(a),"Add custom info token"));
        EditText front=edit(current(a),"Front");
        Assert.assertNotNull(front.getCustomSelectionActionModeCallback());
        front.setText("Choose wisely");front.requestFocus();front.setSelection(0,6);
        android.text.Editable identity=front.getText();
        InfoTextStyle.Edit bold=InfoTextStyle.formatSelection(identity.toString(),0,6,"**");
        Assert.assertNotNull(bold);
        identity.replace(bold.getStart(),bold.getEnd(),bold.getReplacement());
        front.setSelection(bold.getSelectionStart(),bold.getSelectionEnd());
        InfoTextStyle.Edit plain=InfoTextStyle.formatSelection(identity.toString(),front.getSelectionStart(),front.getSelectionEnd(),"");
        Assert.assertNotNull(plain);
        identity.replace(plain.getStart(),plain.getEnd(),plain.getReplacement());
        Assert.assertEquals("Choose wisely",front.getText().toString());
        Assert.assertSame(identity,front.getText());
        a.finish();
    }
    @Test public void reversiblePreviewSwipesWithoutSelectingOrRebuilding(){
        MainActivity a=app();TokenStudio.showHub(a,a.data);
        View hub=current(a),tile=desc(hub,"Test front");
        Assert.assertNotNull(tile);
        long now=android.os.SystemClock.uptimeMillis();
        int step=0;for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP}){
            float x=action==MotionEvent.ACTION_DOWN?tile.getWidth()*.7f:tile.getWidth()*.2f;
            MotionEvent event=MotionEvent.obtain(now,now+step++*20L,action,x,tile.getHeight()*.5f,0);
            tile.dispatchTouchEvent(event);event.recycle();
        }
        Assert.assertSame(tile,desc(hub,"Test reverse"));
        Assert.assertFalse(tile.isSelected());
        tap(tile);
        Assert.assertSame(tile,desc(hub,"Test reverse, selected"));
        Assert.assertFalse(((TextView)tile).getText().toString().contains("\u2713"));
        Assert.assertTrue(tile.performAccessibilityAction(0x1021072,null));
        Assert.assertSame(tile,desc(hub,"Test front, selected"));
        a.finish();
    }
    @Test public void nativeInfoCatalogueEditorAttachAndBluff()throws Exception{
        MainActivity a=app();
        TokenStudio.showHub(a,a.data);
        View hub=current(a);Assert.assertNotNull(hub.findViewWithTag("info-action-grid"));record(hub,"01-info-default");
        tap(desc(hub,"This is the Demon"));hub=current(a);Assert.assertNotNull(desc(hub,"This is the Demon, selected"));record(hub,"02-info-selected");
        tap(desc(hub,"Attach character tokens"));View picker=current(a);record(picker,"03-attachment-picker");
        tap(desc(picker,"Fortune Teller"));picker=current(a);tap(text(picker,"Attach"));
        hub=current(a);Assert.assertNotNull(desc(hub,"Remove Fortune Teller"));Assert.assertNotNull(desc(hub,"This is the Demon, selected"));record(hub,"04-attachment-mounted");
        tap(desc(hub,"Remove Fortune Teller"));hub=current(a);Assert.assertNull(desc(hub,"Remove Fortune Teller"));
        tap(desc(hub,"Add custom info token"));View editor=current(a);record(editor,"05-custom-editor");
        EditText front=edit(editor,"Front"),reverse=edit(editor,"Reverse (optional)");Assert.assertNotNull(front);Assert.assertNotNull(reverse);Assert.assertFalse(reverse.isShown());front.setText("Choose wisely");tap(editor.findViewWithTag("info-reverse-toggle"));reverse.setText("Thank you");idle();
        tap(text(editor,"Save"));hub=current(a);Assert.assertEquals(2,a.data.customInfo.length());Assert.assertEquals("Choose wisely",a.data.customInfo.optJSONArray(1).optString(0));Assert.assertNotNull(desc(hub,"Choose wisely, selected"));record(hub,"06-custom-created");
        tap(desc(hub,"Show bluff sets"));hub=current(a);record(hub,"07-bluff-expanded");
        tap(desc(hub,"Add bluff set"));hub=current(a);Assert.assertEquals(2,a.data.bluffGroups.size());
        tap(desc(hub,"Choose bluff"));picker=current(a);Assert.assertNull("Actual in-play role excluded",desc(picker,"Chef"));Assert.assertNull("Evil role excluded",desc(picker,"Imp"));tap(desc(picker,"Monk"));
        hub=current(a);Assert.assertNotNull(desc(hub,"Monk, change bluff"));Assert.assertTrue(a.data.bluffGroups.values().stream().anyMatch(x->x.contains("monk")));record(hub,"08-bluff-selected");
        a.closeSheet();idle();a.data.verticalInfoTokens=false;TokenStudio.showHub(a,a.data);hub=current(a);Assert.assertNotNull(hub.findViewWithTag("info-token-carousel"));record(hub,"09-horizontal-catalogue");
        a.closeSheet();idle();
        TokenStudio.studio(a,a.data);View reminders=current(a);record(reminders,"10-reminder-empty");
        View launch=text(reminders,"New reminder");Assert.assertNotNull("New reminder action",launch);tap(launch);View rem=current(a);EditText e=edit(rem,"e.g. Knows");Assert.assertNotNull(e);e.setText("Test reminder");idle();View save=text(rem,"Save Reminder");Assert.assertNotNull("Save reminder action",save);tap(save);
        reminders=current(a);Assert.assertEquals("Test reminder",a.data.customReminders.optJSONObject(0).optString("text"));record(reminders,"11-reminder-created");
        a.finish();
        File out=new File(System.getProperty("probe.output"),"studio-digests.txt");
        try(PrintWriter pw=new PrintWriter(out)){for(var entry:digests.entrySet())pw.println(entry.getKey()+" "+entry.getValue());}
    }
}
