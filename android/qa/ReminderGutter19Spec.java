package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.*;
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
public class ReminderGutter19Spec {
    MainActivity a;
    @Before public void begin(){
        var c=RuntimeEnvironment.getApplication();
        for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(key,0).edit().clear().commit();
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.resetGame();
        for(String id:List.of("washerwoman","chef","monk","poisoner","imp"))a.data.players.add(new GrimoireData.Player(id,id,id,a.data.role(id).evil()));
        a.showBoard();layout();
    }
    void layout(){
        View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        for(int i=0;i<3;i++){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120));}
    }
    GrimoireBoard.Chip chip(GrimoireData.Reminder r){
        for(int i=0;i<a.board.getChildCount();i++)if(a.board.getChildAt(i) instanceof GrimoireBoard.Chip c&&c.reminder==r)return c;
        return null;
    }
    float x(View v){return v.getX()+v.getWidth()/2f;}
    float y(View v){return v.getY()+v.getHeight()/2f;}
    void drag(View v,float nx,float ny){
        float startX=x(v),startY=y(v);long time=android.os.SystemClock.uptimeMillis();
        for(int k=0;k<3;k++){
            int event=k==0?MotionEvent.ACTION_DOWN:k==1?MotionEvent.ACTION_MOVE:MotionEvent.ACTION_UP;
            MotionEvent e=MotionEvent.obtain(time,time+k*40,event,k==0?startX:nx,k==0?startY:ny,0);
            a.board.dispatchTouchEvent(e);e.recycle();
        };layout();
    }
    @Test public void gutterRoundTripAndUndo(){
        a.uiPersonalization.setReminderGutter("fixed","bottom");
        GrimoireData.Reminder r=new GrimoireData.Reminder("Safe","monk",0xffd9c89b);a.data.orphan.add(r);a.board.reload();layout();
        Assert.assertNotNull(a.board.findViewWithTag("reminder-gutter-grip"));
        float tx=a.board.getWidth()*.57f,ty=a.board.getHeight()-a.board.dp(24f);
        drag(chip(r),tx,ty);Assert.assertTrue("Stored after drag into gutter",r.inGutter);Assert.assertTrue(a.data.orphan.contains(r));
        GrimoireBoard.Chip storage=chip(r);Assert.assertEquals(View.VISIBLE,storage.getVisibility());Assert.assertTrue(y(storage)>a.board.getHeight()-a.board.dp(100f));
        Assert.assertTrue(new GrimoireData.Reminder(r.json()).inGutter);
        a.board.findViewWithTag("reminder-gutter-grip").performClick();layout();Assert.assertEquals(View.GONE,chip(r).getVisibility());
        a.board.findViewWithTag("reminder-gutter-grip").performClick();layout();Assert.assertEquals(View.VISIBLE,chip(r).getVisibility());
        drag(chip(r),a.board.getWidth()/2f,a.board.getHeight()/2f);Assert.assertFalse("Returned to board",r.inGutter);
        Assert.assertTrue(a.data.undoBoard());a.showBoard();layout();Assert.assertTrue(a.data.orphan.stream().anyMatch(v->v.inGutter));
    }
    @Test public void gutterPreferenceAndCover(){
        a.uiPersonalization.setReminderGutter("pull","left");Assert.assertFalse(a.uiPersonalization.reminderGutterOpen());
        a.uiPersonalization.setReminderGutterOpen(true);
        String json=a.uiPersonalization.toJson();UiPersonalization.validateJson(json);
        a.uiPersonalization.importJson(json);Assert.assertEquals("pull",a.uiPersonalization.reminderGutterMode());Assert.assertEquals("left",a.uiPersonalization.reminderGutterSide());Assert.assertTrue(a.uiPersonalization.reminderGutterOpen());
        GrimoireData.Reminder r=new GrimoireData.Reminder("Gutter","monk",0xffd9c89b);r.inGutter=true;a.data.orphan.add(r);a.showBoard();layout();
        Assert.assertTrue(x(chip(r))<a.board.dp(100f));
        a.showCoverDrawer(false);layout();Assert.assertEquals(View.INVISIBLE,a.board.getVisibility());
        a.toggleCoverDrawer(false);layout();Assert.assertEquals(View.VISIBLE,a.board.getVisibility());
        a.uiPersonalization.setReminderGutter("off","left");a.board.reload();layout();Assert.assertEquals(View.VISIBLE,chip(r).getVisibility());Assert.assertNull(a.board.findViewWithTag("reminder-gutter-grip"));
    }
    @Test public void pullGutterIsOverlayAndRemindersKeepFreeCoordinates(){
        a.uiPersonalization.setReminderGutter("pull","bottom");
        var r=new GrimoireData.Reminder("Free","monk",0xffd9c89b);
        a.data.orphan.add(r);a.board.reload();layout();
        var seat=a.board.getChildAt(0);
        float bx=x(seat),by=y(seat);int width=seat.getWidth(),height=seat.getHeight();
        a.board.findViewWithTag("reminder-gutter-grip").performClick();layout();
        Assert.assertEquals(width,seat.getWidth());Assert.assertEquals(height,seat.getHeight());
        Assert.assertEquals(bx,x(seat),1f);Assert.assertEquals(by,y(seat),1f);
        drag(chip(r),a.board.getWidth()*.42f,a.board.getHeight()-a.board.dp(35f));
        Assert.assertTrue(r.inGutter);Assert.assertTrue(Float.isFinite(r.gutterX));
        float before=r.gutterX;
        drag(chip(r),a.board.getWidth()*.72f,a.board.getHeight()-a.board.dp(35f));
        Assert.assertTrue(r.inGutter);Assert.assertTrue(r.gutterX>before+.12f);
        var saved=new GrimoireData.Reminder(r.json());
        Assert.assertEquals(r.gutterX,saved.gutterX,.001f);Assert.assertEquals(r.gutterY,saved.gutterY,.001f);
        a.board.findViewWithTag("reminder-gutter-grip").performClick();layout();
        Assert.assertEquals(View.GONE,chip(r).getVisibility());
        a.board.findViewWithTag("reminder-gutter-grip").performClick();layout();
        Assert.assertEquals(View.VISIBLE,chip(r).getVisibility());Assert.assertEquals(saved.gutterX,r.gutterX,.001f);
    }
    @Test public void compactGripLeavesStorageCanvasFree(){
        for(String side:List.of("top","bottom","left","right"))for(String mode:List.of("fixed","pull")){
            ReminderGutterLayout layout=ReminderGutterLayout.Companion.resolve(600,900,1f,mode,side,true);
            var strip=layout.getStrip();var grip=layout.getGrip();var inner=layout.getInner();
            Assert.assertFalse("Open grip does not reserve a first reminder column",android.graphics.RectF.intersects(grip,strip));
            Assert.assertTrue(inner.width()>strip.width()-10f);Assert.assertTrue(inner.height()>strip.height()-10f);
            Assert.assertEquals(48f,grip.width(),1f);Assert.assertEquals(48f,grip.height(),1f);
            if(mode.equals("pull")){var closed=ReminderGutterLayout.Companion.resolve(600,900,1f,mode,side,false);Assert.assertEquals(layout.getPlay(),closed.getPlay());}
        }
    }
    @Test public void detachOutsideAttraction(){
        GrimoireData.Player p=a.data.players.get(0);GrimoireData.Reminder r=new GrimoireData.Reminder("Near","washerwoman",0xffd9c89b);p.reminders.add(r);a.board.reload();layout();
        a.board.detachReminder(0,r);layout();Assert.assertTrue(a.data.orphan.contains(r));Assert.assertFalse(p.reminders.contains(r));Assert.assertFalse(r.inGutter);
        GrimoireBoard.Chip c=chip(r);Assert.assertNotNull(c);Assert.assertNotEquals(0,a.board.attachmentTarget(c,x(c),y(c)));
    }
    @Test public void shroudedTokenNeverDrawsNightBadge(){
        var role=a.data.role("washerwoman");int size=a.board.dp(100f);
        for(boolean dead:new boolean[]{true,false}){
            var token=new GrimoireBoard.TokenView(a,a.data,role,"good",dead,false,-1);
            token.measure(View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY));token.layout(0,0,size,size);
            a.data.showFirst=true;Bitmap first=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);token.draw(new Canvas(first));
            a.data.showFirst=false;Bitmap second=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);token.draw(new Canvas(second));
            Assert.assertEquals("Badge only on alive token",dead,first.sameAs(second));first.recycle();second.recycle();
        }
    }
    @After public void finish(){a.finish();}
}
