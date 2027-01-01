package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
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
public class SeatInsertion22Spec {
    MainActivity a;
    @Before public void begin(){
        var c=RuntimeEnvironment.getApplication();
        for(String key:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(key,0).edit().clear().commit();
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("known_install",true).commit();
        a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.resetGame();a.data.reduceMotion=true;
        for(String id:List.of("chef","washerwoman","monk","poisoner","imp"))
            a.data.players.add(new GrimoireData.Player(id,id,id,a.data.role(id).evil()));
        a.showBoard();layout();
    }
    View layout(){
        View v=a.sheet!=null&&a.sheet.isShowing()?a.sheet.getWindow().getDecorView():a.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        for(int i=0;i<2;i++){
            v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        }
        return v;
    }
    @Test public void chooseVisualGapThenCommitTraveller(){
        a.data.arrangeFirst=1;
        var first=a.data.players.get(0);var next=a.data.players.get(1);
        SeatRosterEditor.INSTANCE.pickInsert(a,a.data.role("bureaucrat"));
        View root=layout();ViewGroup preview=root.findViewWithTag("seat-insertion-preview");Assert.assertNotNull(preview);Assert.assertEquals(6,preview.getChildCount());
        View insertion=preview.findViewWithTag("seat-insertion-1");Assert.assertNotNull(insertion);
        insertion.performClick();layout();
        Assert.assertEquals("Preview only: no roster mutation",5,a.data.players.size());Assert.assertTrue(insertion.isSelected());
        Assert.assertTrue(insertion.getContentDescription().toString().contains("before "+next.name));
        root.findViewWithTag("seat-insertion-confirm").performClick();layout();
        Assert.assertEquals(6,a.data.players.size());Assert.assertSame(first,a.data.players.get(0));Assert.assertSame(next,a.data.players.get(2));
        Assert.assertEquals("bureaucrat",a.data.players.get(1).roleId);Assert.assertEquals(2,a.data.arrangeFirst);
    }
    @Test public void densePreviewTouchTargetsAreDistinctAcrossArrangements(){
        var roster=new ArrayList<GrimoireData.Player>();
        for(int i=0;i<19;i++)roster.add(new GrimoireData.Player("Player "+(i+1),"chef","chef",false));
        var incoming=new GrimoireData.Player("New player","imp","imp",true);
        for(String mode:List.of("circle","horseshoe","columns")){
            a.data.arrangeMode=mode;a.data.arrangeFirst=6;a.data.arrangeStretchX=70;a.data.arrangeStretchY=70;a.data.arrangeSpacing=80;
            var preview=new SeatInsertionPreview(a,roster,incoming,i->kotlin.Unit.INSTANCE);
            preview.choose(4);
            preview.measure(View.MeasureSpec.makeMeasureSpec(a.dp(280),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            preview.layout(0,0,preview.getMeasuredWidth(),preview.getMeasuredHeight());
            Assert.assertEquals(20,preview.getChildCount());
            Assert.assertEquals("Dense preview uses available width, not horizontal scrolling",a.dp(280),preview.getMeasuredWidth());
            for(int i=0;i<20;i++){
                View v=preview.getChildAt(i);
                Assert.assertTrue(v.getWidth()>=a.dp(36)&&v.getHeight()>=a.dp(36));
                Assert.assertTrue(v.getLeft()>=0&&v.getRight()<=preview.getWidth()&&v.getTop()>=0&&v.getBottom()<=preview.getHeight());
                Assert.assertNotNull(v.getContentDescription());
                Rect bounds=new Rect(v.getLeft(),v.getTop(),v.getRight(),v.getBottom());
                for(int j=0;j<i;j++){View p=preview.getChildAt(j);Assert.assertFalse(mode+" overlapping seat targets "+i+" and "+j,Rect.intersects(bounds,new Rect(p.getLeft(),p.getTop(),p.getRight(),p.getBottom())));}
            }
        }
    }

    @Test public void dragSeatOntoAnotherSwapsLogicalRosterAndPersistsWhenArranged(){
        var first=a.data.players.get(0);var other=a.data.players.get(1);
        var reminder=new GrimoireData.Reminder("Test Attached","chef",0);first.reminders.add(reminder);
        a.showBoard();layout();
        float[][] centers=a.board.publicSeatCenters();int w=a.board.getWidth(),h=a.board.getHeight();
        float sx=centers[0][0]*w,sy=centers[0][1]*h,tx=centers[1][0]*w,ty=centers[1][1]*h;
        int[] screen=new int[2];a.board.getLocationOnScreen(screen);long t=android.os.SystemClock.uptimeMillis();
        for(int type:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_MOVE,android.view.MotionEvent.ACTION_UP}){
            float x=type==android.view.MotionEvent.ACTION_DOWN?sx:tx,y=type==android.view.MotionEvent.ACTION_DOWN?sy:ty;
            var event=android.view.MotionEvent.obtain(t,t+20,type,x+screen[0],y+screen[1],0);event.offsetLocation(-screen[0],-screen[1]);a.board.dispatchTouchEvent(event);event.recycle();
        }
        layout();Assert.assertSame(other,a.data.players.get(0));Assert.assertSame(first,a.data.players.get(1));
        Assert.assertSame(reminder,a.data.players.get(1).reminders.get(0));
        float[][] swapped=a.board.publicSeatCenters();
        Assert.assertEquals(centers[0][0],swapped[0][0],.02f);Assert.assertEquals(centers[1][0],swapped[1][0],.02f);
        var order=a.data.players.stream().map(q->q.uid).toList();
        a.data.resetPositions();a.data.arrangeMode="columns";a.data.save();a.board.reload();layout();
        Assert.assertEquals(order,a.data.players.stream().map(q->q.uid).toList());
        var restored=new GrimoireData(RuntimeEnvironment.getApplication());
        Assert.assertEquals(order,restored.players.stream().map(q->q.uid).toList());
        Assert.assertEquals(reminder.uid,restored.players.get(1).reminders.get(0).uid);
    }
    private View description(View root,String prefix){
        CharSequence d=root.getContentDescription();if(d!=null&&d.toString().startsWith(prefix))return root;
        if(root instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){View hit=description(group.getChildAt(i),prefix);if(hit!=null)return hit;}
        return null;
    }
    @Test public void changeRolePickerShowsTravellersOnLocalScript(){
        Assert.assertFalse(a.data.scriptIds.contains("bureaucrat"));
        var first=a.data.players.get(0);
        a.radialAction(0,"change");View root=layout();
        View traveller=description(root,"Bureaucrat");
        Assert.assertNotNull("Traveller visible in current-script picker",traveller);
        traveller.performClick();layout();Assert.assertEquals("bureaucrat",first.roleId);
    }
    @Test public void explicitSeatOrderEditorReordersWithoutChangingRoleIdentity(){
        var first=a.data.players.get(0);var second=a.data.players.get(1);
        SeatRosterEditor.INSTANCE.openOrder(a);View root=layout();
        View item=root.findViewWithTag("seat-order-"+first.uid);Assert.assertNotNull(item);
        Assert.assertTrue(item.performAccessibilityAction(0x1021021,null));
        Assert.assertSame("Draft does not mutate the live game",first,a.data.players.get(0));
        root.findViewWithTag("seat-order-done").performClick();layout();
        Assert.assertSame(second,a.data.players.get(0));Assert.assertSame(first,a.data.players.get(1));
        Assert.assertEquals("chef",first.roleId);
    }
    @Test public void unseatedCopiesAreMovableFullSizeAndNightStepsAreIndependent(){
        int original=a.data.players.size(),regular=a.data.regularPlayers(),alive=a.data.alive(),count=a.data.count;
        for(int i=0;i<2;i++){
            SeatRosterEditor.INSTANCE.pickInsert(a,a.data.role("poisoner"));
            View root=layout();View loose=root.findViewWithTag("unseated-token-place");Assert.assertNotNull(loose);
            loose.performClick();layout();
        }
        Assert.assertEquals(original,a.data.players.size());Assert.assertEquals(regular,a.data.regularPlayers());Assert.assertEquals(alive,a.data.alive());Assert.assertEquals(count,a.data.count);Assert.assertTrue(a.data.fabled.isEmpty());
        Assert.assertEquals(2,a.data.unseatedTokens.size());
        var first=a.data.unseatedTokens.get(0);var second=a.data.unseatedTokens.get(1);
        Assert.assertNotEquals(first.uid,second.uid);Assert.assertEquals(first.roleId,second.roleId);
        View v=a.board.findViewWithTag("unseated-token-"+first.uid);View other=a.board.findViewWithTag("unseated-token-"+second.uid);
        Assert.assertNotNull(v);Assert.assertNotNull(other);Assert.assertEquals(a.board.actualTokenDiameterPx(),v.getWidth());
        Assert.assertTrue("Initial copies have distinct positions",Math.hypot(v.getX()-other.getX(),v.getY()-other.getY())>a.dp(8));
        var steps=NightChecklist.plan(a.data,true,false).getSteps().stream().filter(q->q.getUnseated()!=null).toList();
        Assert.assertEquals(2,steps.size());Assert.assertNotEquals(steps.get(0).getId(),steps.get(1).getId());
        Assert.assertTrue(steps.get(0).getLabel().contains("Unseated"));
        var checked=new org.json.JSONObject();NightChecklist.setSeats(checked,steps.get(0).getId(),List.of(),List.of(),true);
        Assert.assertTrue(NightChecklist.groupComplete(checked,steps.get(0).getId(),List.of()));
        Assert.assertFalse(NightChecklist.groupComplete(checked,steps.get(1).getId(),List.of()));
        Assert.assertFalse(NightChecklist.hasSeatKeys(checked,"poisoner"));
        Assert.assertTrue(NightChecklist.badgeRanks(a.data,true).containsKey("poisoner"));
        float cx=v.getX()+v.getWidth()/2f,cy=v.getY()+v.getHeight()/2f;
        int[] screen=new int[2];a.board.getLocationOnScreen(screen);long t=android.os.SystemClock.uptimeMillis();
        for(int type:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_MOVE,android.view.MotionEvent.ACTION_UP}){
            float x=cx+(type==android.view.MotionEvent.ACTION_DOWN?0:a.dp(26)),y=cy+(type==android.view.MotionEvent.ACTION_DOWN?0:a.dp(18));
            var event=android.view.MotionEvent.obtain(t,t+20,type,x+screen[0],y+screen[1],0);event.offsetLocation(-screen[0],-screen[1]);a.board.dispatchTouchEvent(event);event.recycle();
        }
        layout();Assert.assertTrue(Float.isFinite(first.x)&&Float.isFinite(first.y));
        Assert.assertEquals((cx+a.dp(26))/a.board.getWidth(),first.x,.02f);
        Assert.assertEquals((cy+a.dp(18))/a.board.getHeight(),first.y,.02f);
        var json=a.data.fullJson();a.data.validateBackup(json);
        var restored=new GrimoireData(RuntimeEnvironment.getApplication());restored.loadGame(json);
        Assert.assertEquals(2,restored.unseatedTokens.size());Assert.assertEquals(first.uid,restored.unseatedTokens.get(0).uid);Assert.assertEquals(first.x,restored.unseatedTokens.get(0).x,.001);
        a.radialUnseatedAction(first.uid,"remove");Assert.assertEquals(1,a.data.unseatedTokens.size());Assert.assertTrue(a.data.undoBoard());Assert.assertEquals(2,a.data.unseatedTokens.size());
        Assert.assertEquals(original,a.data.players.size());a.data.resetGame();Assert.assertTrue(a.data.unseatedTokens.isEmpty());
    }
    @Test public void emptyRosterOffersTwoDirectActionsWithoutEmptyCanvas(){
        a.data.players.clear();a.showBoard();layout();
        SeatRosterEditor.INSTANCE.pickInsert(a,a.data.role("chef"));View root=layout();
        Assert.assertNull(root.findViewWithTag("seat-insertion-preview"));
        Assert.assertNotNull(root.findViewWithTag("seat-insertion-confirm"));
        root.findViewWithTag("unseated-token-place").performClick();layout();
        Assert.assertEquals(0,a.data.players.size());Assert.assertEquals(1,a.data.unseatedTokens.size());
        SeatRosterEditor.INSTANCE.pickInsert(a,a.data.role("imp"));root=layout();
        root.findViewWithTag("seat-insertion-confirm").performClick();layout();Assert.assertEquals(1,a.data.players.size());Assert.assertEquals(1,a.data.unseatedTokens.size());
    }
    @Test public void legacySnapshotWithoutUnseatedRestoresEmpty(){
        var snapshot=a.data.gameJson();Assert.assertFalse(snapshot.has("unseatedTokens"));
        a.data.unseatedTokens.add(new GrimoireData.UnseatedToken("imp","evil"));a.data.loadGame(snapshot);Assert.assertTrue(a.data.unseatedTokens.isEmpty());
    }
    @After public void finish(){a.finish();}
}
