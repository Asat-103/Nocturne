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
            for(int i=0;i<20;i++){
                View v=preview.getChildAt(i);
                Assert.assertTrue(v.getWidth()>=a.dp(48)&&v.getHeight()>=a.dp(48));
                Assert.assertTrue(v.getLeft()>=0&&v.getRight()<=preview.getWidth()&&v.getTop()>=0&&v.getBottom()<=preview.getHeight());
                Assert.assertNotNull(v.getContentDescription());
                Rect bounds=new Rect(v.getLeft(),v.getTop(),v.getRight(),v.getBottom());
                for(int j=0;j<i;j++){View p=preview.getChildAt(j);Assert.assertFalse(mode+" overlapping seat targets "+i+" and "+j,Rect.intersects(bounds,new Rect(p.getLeft(),p.getTop(),p.getRight(),p.getBottom())));}
            }
        }
    }
    @After public void finish(){a.finish();}
}
