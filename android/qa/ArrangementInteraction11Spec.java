package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.SeekBar;
import android.widget.TextView;
import java.time.Duration;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w360dp-h700dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class ArrangementInteraction11Spec {
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(160));}
    private MainActivity start(){
        for(String p:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","nocturne_interactions"))
            RuntimeEnvironment.getApplication().getSharedPreferences(p,0).edit().clear().commit();
        new GrimoireData(RuntimeEnvironment.getApplication());
        RuntimeEnvironment.getApplication().getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.resetGame();a.data.reduceMotion=true;
        for(String id:List.of("chef","imp","empath","washerwoman","monk","spy","mayor","undertaker","slayer","ravenkeeper","baron"))
            a.data.players.add(new GrimoireData.Player(id,id,id,false));
        a.showBoard();surface(a);return a;
    }
    private View surface(MainActivity a){
        Dialog d=a.sheet!=null&&a.sheet.isShowing()?a.sheet:null;
        View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(d!=null){WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);idle();return v;
    }
    private View desc(View v,String key){
        if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith(key))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View child=desc(g.getChildAt(i),key);if(child!=null)return child;}return null;
    }
    private void tap(View v){Assert.assertNotNull(v);Assert.assertTrue(v.performClick());idle();}
    private void draw(View v){Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));b.recycle();}
    private void gesture(View v,int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(10,20,action,x,y,0);
        try{Assert.assertTrue(v.dispatchTouchEvent(e));}finally{e.recycle();}
    }
    @Test public void rotateStretchAndReset(){
        MainActivity a=start();a.moreMenu();View root=surface(a);
        tap(desc(root,"Expand Arrange & display"));root=surface(a);tap(desc(root,"Expand arrangement editor"));root=surface(a);
        View preview=desc(root,"Drag Seat 1 or the rotation handle to rotate the arrangement.");Assert.assertNotNull(preview);Assert.assertTrue(preview.getHeight()>=a.dp(280));draw(preview);
        View controls=root.findViewWithTag("grim-arrangement-rotate-controls");
        Assert.assertNotNull(controls);Assert.assertSame(preview.getParent(),controls.getParent());
        Assert.assertTrue("Rotate/reset controls appear before the preview",controls.getBottom()<=preview.getTop());
        View back=desc(root,"Move first seat back");Assert.assertNotNull(back);Assert.assertTrue(((TextView)back).getText().toString().contains("\uFFFC"));tap(back);root=surface(a);Assert.assertEquals(10,a.data.arrangeFirst);
        tap(desc(root,"Move first seat forward"));root=surface(a);Assert.assertEquals(0,a.data.arrangeFirst);
        preview=desc(root,"Drag Seat 1 or the rotation handle to rotate the arrangement.");draw(preview);
        float x=preview.getWidth()/2f,y=preview.getHeight()/2f;
        MotionEvent scrollStart=MotionEvent.obtain(10,20,MotionEvent.ACTION_DOWN,x,y,0);
        try{Assert.assertFalse("Normal scroll touch does not own arrangement gesture",preview.dispatchTouchEvent(scrollStart));}finally{scrollStart.recycle();}
        Assert.assertEquals(0,a.data.arrangeFirst);
        float pad=a.dp(21),factor=Math.min((preview.getWidth()-2*pad)/a.board.getWidth(),(preview.getHeight()-2*pad)/a.board.getHeight());
        float rx=x-(a.board.getWidth()*factor/2f-a.dp(9))*a.data.arrangeStretchX/100f;
        float ry=y-(a.board.getHeight()*factor/2f-a.dp(9))*a.data.arrangeStretchY/100f;
        float scrub=rx+a.board.getWidth()*factor*.4f;
        gesture(preview,MotionEvent.ACTION_DOWN,rx,ry);
        gesture(preview,MotionEvent.ACTION_MOVE,scrub,ry);
        gesture(preview,MotionEvent.ACTION_UP,scrub,ry);surface(a);
        Assert.assertTrue(a.data.arrangeFirst>0);
        Assert.assertTrue(a.data.canUndoBoard());
    }
    @Test public void seatOneGripAndEdgeToEdgeRotateWithoutScrolling(){
        MainActivity a=start();a.moreMenu();View root=surface(a);
        tap(desc(root,"Expand Arrange & display"));root=surface(a);
        tap(desc(root,"Expand arrangement editor"));root=surface(a);
        View preview=desc(root,"Drag Seat 1 or the rotation handle to rotate the arrangement.");Assert.assertNotNull(preview);draw(preview);
        float px=preview.getWidth()/2f,py=preview.getHeight()/2f,pad=a.dp(21);
        float factor=Math.min((preview.getWidth()-2*pad)/a.board.getWidth(),(preview.getHeight()-2*pad)/a.board.getHeight());
        float width=a.board.getWidth()*factor,height=a.board.getHeight()*factor;
        float rx=px-(width/2f-a.dp(9))*a.data.arrangeStretchX/100f;
        float ry=py-(height/2f-a.dp(9))*a.data.arrangeStretchY/100f;
        int count=a.data.players.size(),initial=a.data.arrangeFirst;
        gesture(preview,MotionEvent.ACTION_DOWN,rx,ry);
        gesture(preview,MotionEvent.ACTION_MOVE,rx+width/2f,ry);
        Assert.assertTrue("Half-width scrub rotates approximately half the seats",Math.floorMod(a.data.arrangeFirst-initial,count)>=count/2-1);
        gesture(preview,MotionEvent.ACTION_MOVE,rx+width,ry);
        gesture(preview,MotionEvent.ACTION_UP,rx+width,ry);surface(a);
        Assert.assertEquals("One board-width scrub completes a full rotation",initial,a.data.arrangeFirst);
        draw(preview);
        com.nocturne.core.TableLayout table=new com.nocturne.core.TableLayout();
        table.measureBoardCustomized(a.board.getWidth(),a.board.getHeight(),a.dp(8),a.getResources().getDisplayMetrics().density,count,
           a.data.arrangeMode,a.data.tokenSize,a.data.showNames,a.uiPersonalization.automaticTokenScale(),a.data.arrangeFirst,
           a.data.arrangeStretchX,a.data.arrangeStretchY,a.data.arrangeSpacing);
        float sx=px-width/2f+table.x(0)*factor,sy=py-height/2f+table.y(0)*factor;
        float dx=(sx<px?1:-1)*width*.25f;
        gesture(preview,MotionEvent.ACTION_DOWN,sx,sy);
        gesture(preview,MotionEvent.ACTION_MOVE,sx+dx,sy);
        gesture(preview,MotionEvent.ACTION_UP,sx+dx,sy);
        Assert.assertNotEquals("Dragging highlighted Seat 1 rotates",initial,a.data.arrangeFirst);
        // Direct manipulations are independent of ordinary preview scrolling.
        MotionEvent down=MotionEvent.obtain(10,20,MotionEvent.ACTION_DOWN,px,py,0);
        try{Assert.assertFalse(preview.dispatchTouchEvent(down));}finally{down.recycle();}
        a.closeSheet();
    }

    private float privateFloat(View v,String field)throws Exception{
        var f=v.getClass().getDeclaredField(field);f.setAccessible(true);return f.getFloat(v);
    }
    @Test public void directSeatRotaryTracksCurveAndReversesAcrossWrap()throws Exception{
        MainActivity a=start();
        var ids=a.data.players.stream().map(p->p.uid).collect(java.util.stream.Collectors.toList());
        var roles=a.data.players.stream().map(p->p.roleId).collect(java.util.stream.Collectors.toList());
        GrimoireData.UnseatedToken free=new GrimoireData.UnseatedToken("chef","good");
        free.x=.47f;free.y=.6f;a.data.unseatedTokens.add(free);
        a.data.fabled.add("fiddler");a.data.supportPositions.put("fiddler",new float[]{.35f,.55f});
        GrimoireData.Reminder loose=new GrimoireData.Reminder("Loose","chef",0);
        loose.x=.63f;loose.y=.45f;a.data.orphan.add(loose);
        a.data.save();a.showBoard();surface(a);a.moreMenu();View root=surface(a);
        tap(desc(root,"Expand Arrange & display"));root=surface(a);tap(desc(root,"Expand arrangement editor"));root=surface(a);
        int count=a.data.players.size();View preview=desc(root,"Drag Seat 1 or the rotation handle to rotate the arrangement.");
        Assert.assertNotNull(preview);
        for(String mode:List.of("circle","horseshoe","columns")){
            for(int index:new int[]{0,count/2,count-1}){
                a.data.arrangeMode=mode;a.data.arrangeFirst=index;a.data.clearSeatPositions();a.board.requestLayout();surface(a);draw(preview);
                float pad=a.dp(21),factor=Math.min((preview.getWidth()-2*pad)/a.board.getWidth(),(preview.getHeight()-2*pad)/a.board.getHeight());
                float width=a.board.getWidth()*factor,height=a.board.getHeight()*factor;
                com.nocturne.core.TableLayout table=new com.nocturne.core.TableLayout();
                table.measureBoardCustomized(a.board.getWidth(),a.board.getHeight(),a.dp(8),a.getResources().getDisplayMetrics().density,count,
                   mode,a.data.tokenSize,a.data.showNames,a.uiPersonalization.automaticTokenScale(),0,
                   a.data.arrangeStretchX,a.data.arrangeStretchY,a.data.arrangeSpacing);
                float cx=preview.getWidth()*.5f,cy=preview.getHeight()*.5f;
                java.util.function.IntFunction<float[]> anchor=i->new float[]{cx-width*.5f+table.x(Math.floorMod(i,count))*factor,
                    cy-height*.5f+table.y(Math.floorMod(i,count))*factor};
                float[] start=anchor.apply(index);
                gesture(preview,MotionEvent.ACTION_DOWN,start[0],start[1]);
                // Intermediate finger points exercise live fractional motion,
                // including the angular seam between the last and first anchors.
                for(int k=0;k<3;k++){
                    float[] from=anchor.apply(index+k),to=anchor.apply(index+k+1);
                    View player=desc(a.board,"Seat 1,");Assert.assertNotNull(player);float beforeX=player.getX(),beforeY=player.getY();
                    for(float t:new float[]{.35f,.7f,1f}){
                        float x=from[0]+(to[0]-from[0])*t,y=from[1]+(to[1]-from[1])*t;
                        if(!mode.equals("columns")){
                            double aa=Math.atan2(from[1]-cy,from[0]-cx),bb=Math.atan2(to[1]-cy,to[0]-cx);
                            while(bb<aa)bb+=2*Math.PI;
                            double radius=Math.hypot(from[0]-cx,from[1]-cy)*(1-t)+Math.hypot(to[0]-cx,to[1]-cy)*t;
                            x=cx+(float)(radius*Math.cos(aa+(bb-aa)*t));y=cy+(float)(radius*Math.sin(aa+(bb-aa)*t));
                        }
                        gesture(preview,MotionEvent.ACTION_MOVE,x,y);draw(preview);
                        if(k==0&&t==.35f){
                            Assert.assertTrue("Board moves directly before a whole seat increment",Math.hypot(player.getX()-beforeX,player.getY()-beforeY)>a.dp(2));
                        }
                        if(k==0&&t==.35f&&!mode.equals("columns")){
                            Assert.assertEquals("Fractional phase keeps the nearest seat",index,a.data.arrangeFirst);
                            Assert.assertTrue("Seat 1 follows finger continuously",Math.hypot(privateFloat(preview,"firstSeatX")-x,privateFloat(preview,"firstSeatY")-y)<a.dp(4));
                        }
                    }
                    Assert.assertEquals(mode+" forward seat "+k,Math.floorMod(index+k+1,count),a.data.arrangeFirst);
                }
                for(int k=2;k>=0;k--){
                    float[] from=anchor.apply(index+k+1),to=anchor.apply(index+k);
                    for(float t:new float[]{.7f,.35f,0f}){
                        float x=to[0]+(from[0]-to[0])*t,y=to[1]+(from[1]-to[1])*t;
                        if(!mode.equals("columns")){
                            double aa=Math.atan2(to[1]-cy,to[0]-cx),bb=Math.atan2(from[1]-cy,from[0]-cx);
                            while(bb<aa)bb+=2*Math.PI;
                            double radius=Math.hypot(to[0]-cx,to[1]-cy)*(1-t)+Math.hypot(from[0]-cx,from[1]-cy)*t;
                            x=cx+(float)(radius*Math.cos(aa+(bb-aa)*t));y=cy+(float)(radius*Math.sin(aa+(bb-aa)*t));
                        }
                        gesture(preview,MotionEvent.ACTION_MOVE,x,y);draw(preview);
                    }
                    Assert.assertEquals(mode+" reversed seat "+k,Math.floorMod(index+k,count),a.data.arrangeFirst);
                }
                gesture(preview,MotionEvent.ACTION_UP,start[0],start[1]);
            }
        }
        a.closeSheet();
        GrimoireData restored=new GrimoireData(RuntimeEnvironment.getApplication());
        Assert.assertEquals("Last committed seat survives process recreation",count-1,restored.arrangeFirst);
        Assert.assertEquals("Columns persist","columns",restored.arrangeMode);
        Assert.assertEquals(ids,restored.players.stream().map(p->p.uid).collect(java.util.stream.Collectors.toList()));
        Assert.assertEquals(roles,restored.players.stream().map(p->p.roleId).collect(java.util.stream.Collectors.toList()));
        Assert.assertEquals(free.uid,restored.unseatedTokens.get(0).uid);
        Assert.assertEquals(.47f,restored.unseatedTokens.get(0).x,.001f);
        Assert.assertEquals(.6f,restored.unseatedTokens.get(0).y,.001f);
        Assert.assertArrayEquals(new float[]{.35f,.55f},restored.supportPositions.get("fiddler"),.001f);
        Assert.assertEquals(loose.uid,restored.orphan.get(0).uid);
        Assert.assertEquals(.63f,restored.orphan.get(0).x,.001f);
        Assert.assertEquals(.45f,restored.orphan.get(0).y,.001f);
    }
    @Test public void rapidRotationsKeepOneSeatOrderAndResponsiveControls(){
        MainActivity a=start();a.data.reduceMotion=false;a.moreMenu();View root=surface(a);
        tap(desc(root,"Expand Arrange & display"));root=surface(a);
        tap(desc(root,"Expand arrangement editor"));root=surface(a);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350));root=surface(a);
        View preview=desc(root,"Drag Seat 1 or the rotation handle to rotate the arrangement."),forward=desc(root,"Move first seat forward"),back=desc(root,"Move first seat back");
        Assert.assertNotNull(preview);Assert.assertNotNull(forward);Assert.assertNotNull(back);
        Assert.assertTrue("Large arrow touch target",forward.getHeight()>=a.dp(48));
        var uids=a.data.players.stream().map(p->p.uid).collect(java.util.stream.Collectors.toList());
        int before=a.data.arrangeFirst;
        draw(preview);
        // No between-tap idle: all changes retarget the same shared animation.
        for(int i=0;i<8;i++)Assert.assertTrue(forward.performClick());
        for(int i=0;i<3;i++)Assert.assertTrue(back.performClick());
        Assert.assertEquals(Math.floorMod(before+5,a.data.players.size()),a.data.arrangeFirst);
        draw(preview);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(90));draw(preview);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(450));surface(a);draw(preview);
        Assert.assertEquals(uids,a.data.players.stream().map(p->p.uid).collect(java.util.stream.Collectors.toList()));
        Assert.assertFalse(a.isFinishing());a.closeSheet();
    }
    @Test public void disclosureMovesFollowingSectionsAndKeepsSlider(){
        MainActivity a=start();a.data.reduceMotion=false;a.moreMenu();View root=surface(a);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350));root=surface(a);
        View following=root.findViewWithTag("grim-more-section-game"),disclosure=root.findViewWithTag("grim-more-arrangement-disclosure");
        View slider=root.findViewWithTag("grim-token-scale");
        Assert.assertNotNull(following);Assert.assertNotNull(disclosure);Assert.assertNotNull(slider);
        int collapsed=following.getTop();Assert.assertTrue(slider.isShown());
        disclosure.performClick();surface(a);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350));root=surface(a);
        Assert.assertTrue("Following card moves down when arrangement expands",following.getTop()>collapsed);
        Assert.assertSame(slider,root.findViewWithTag("grim-token-scale"));
        disclosure.performClick();surface(a);Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350));root=surface(a);
        Assert.assertEquals("Collapse returns neighboring card to its previous position",collapsed,following.getTop());
        Assert.assertTrue(slider.isShown());a.closeSheet();
    }
    private View text(View v,String label){
        if(v instanceof TextView t&&t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim().equals(label))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View child=text(g.getChildAt(i),label);if(child!=null)return child;}return null;
    }
    @Test public void repeatedEditsAndSheetClosingNeverCrash(){
        MainActivity a=start();a.data.uiScale=125;
        for(int round=0;round<3;round++){
            a.moreMenu();View root=surface(a);
            tap(desc(root,"Expand Arrange & display"));root=surface(a);tap(desc(root,"Expand arrangement editor")); root=surface(a);
            for(String method:List.of("Arrange horseshoe","Arrange columns","Arrange circle")){
                tap(desc(root,method));root=surface(a);
                View preview=desc(root,"Drag Seat 1 or the rotation handle to rotate the arrangement.");
                Assert.assertNotNull(preview);Assert.assertTrue(preview.getHeight()>=a.dp(280));draw(preview);
                tap(desc(root,"Move first seat back"));
                tap(desc(root,"Move first seat forward"));
                root=surface(a);preview=desc(root,"Drag Seat 1 or the rotation handle to rotate the arrangement.");draw(preview);
                // Hit the bottom-right grip on this specific mounted board, then
                // drag both axes repeatedly before releasing or leaving the sheet.
                float pad=a.dp(21),pw=preview.getWidth(),ph=preview.getHeight();
                float factor=Math.min((pw-2*pad)/a.board.getWidth(),(ph-2*pad)/a.board.getHeight());
                float gripX=pw/2f+(a.board.getWidth()*factor/2f-a.dp(9))*a.data.arrangeStretchX/100f;
                float gripY=ph/2f+(a.board.getHeight()*factor/2f-a.dp(9))*a.data.arrangeStretchY/100f;
                gesture(preview,MotionEvent.ACTION_DOWN,gripX,gripY);
                gesture(preview,MotionEvent.ACTION_MOVE,gripX-a.dp(12),gripY-a.dp(18));
                gesture(preview,MotionEvent.ACTION_MOVE,gripX-a.dp(21),gripY-a.dp(27));
                gesture(preview,MotionEvent.ACTION_UP,gripX-a.dp(21),gripY-a.dp(27));
                Assert.assertTrue("Grip changes width",a.data.arrangeStretchX<100);Assert.assertTrue("Grip changes height",a.data.arrangeStretchY<100);
                root=surface(a);
                SeekBar spacing=(SeekBar)desc(root,"Seat spacing, 70");
                Assert.assertNotNull(spacing);
                gesture(spacing,MotionEvent.ACTION_DOWN,spacing.getWidth()*.75f,spacing.getHeight()/2f);
                gesture(spacing,MotionEvent.ACTION_MOVE,spacing.getWidth()*.25f,spacing.getHeight()/2f);
                gesture(spacing,MotionEvent.ACTION_UP,spacing.getWidth()*.25f,spacing.getHeight()/2f);
                root=surface(a);tap(text(root,"Reset"));root=surface(a);
                Assert.assertEquals(100,a.data.arrangeStretchX);Assert.assertEquals(100,a.data.arrangeStretchY);
                Assert.assertEquals(100,a.data.arrangeSpacing);Assert.assertEquals(0,a.data.arrangeFirst);
            }
            a.closeSheet();surface(a);
        }
        Assert.assertTrue(a.data.canUndoBoard());
    }
    @Test public void scalePeekRestoresOnReleaseAndCancel(){
        MainActivity a=start();a.moreMenu();View root=surface(a);
        tap(desc(root,"Expand Arrange & display"));root=surface(a);
        SeekBar slider=(SeekBar)root.findViewWithTag("grim-token-scale");Assert.assertNotNull(slider);
        View target=a.sheet!=null&&a.sheet.isShowing()?a.sheet.getWindow().getDecorView():a.dockSurface;
        Assert.assertNotNull(target);float before=target.getAlpha(); View label=root.findViewWithTag("grim-token-scale-label");Assert.assertNotNull(label);float labelBefore=label.getAlpha();
        float x=slider.getWidth()*.5f,y=slider.getHeight()*.5f;
        gesture(slider,MotionEvent.ACTION_DOWN,x,y);
        Assert.assertEquals("Slider stays opaque",1f,slider.getAlpha(),.01f); Assert.assertEquals("Parent remains opaque",before,target.getAlpha(),.01f);
        Assert.assertEquals("Non-slider header fades",0f,((View)label.getParent()).getAlpha(),.01f);
        gesture(slider,MotionEvent.ACTION_MOVE,x+slider.getWidth()*.2f,y);
        gesture(slider,MotionEvent.ACTION_UP,x+slider.getWidth()*.2f,y);
        Assert.assertEquals(before,target.getAlpha(),.01f);
        gesture(slider,MotionEvent.ACTION_DOWN,x,y);Assert.assertEquals(0f,((View)label.getParent()).getAlpha(),.01f);
        gesture(slider,MotionEvent.ACTION_CANCEL,x,y);Assert.assertEquals(before,target.getAlpha(),.01f);Assert.assertEquals(1f,((View)label.getParent()).getAlpha(),.01f);Assert.assertEquals(labelBefore,label.getAlpha(),.01f);
        a.closeSheet();
    }

    @Test public void markerButtonsAndDefaultMoreOrder(){
        MainActivity a=start();a.uiPersonalization.setAutomaticTokenScale(false);a.data.tokenSize=100;
        a.moreMenu();View root=surface(a);
        View reference=root.findViewWithTag("grim-more-section-reference"),arrange=root.findViewWithTag("grim-more-section-arrangement");
        Assert.assertNotNull(reference);Assert.assertNotNull(arrange);
        Assert.assertTrue("Table Reference above scale by default",reference.getTop()<arrange.getTop());
        View minus=root.findViewWithTag("grim-token-size-smaller"),plus=root.findViewWithTag("grim-token-size-larger");
        Assert.assertNotNull(minus);Assert.assertNotNull(plus);
        Assert.assertTrue("Marker is hand reachable",minus.getWidth()>=a.touchSize()&&plus.getWidth()>=a.touchSize());
        tap(plus);Assert.assertEquals(110,a.data.tokenSize);
        tap(minus);Assert.assertEquals(100,a.data.tokenSize);
        for(int i=0;i<16;i++)tap(minus);
        Assert.assertEquals(20,a.data.tokenSize);
        a.closeSheet();
    }
    @Test public void headerArrangeScaleFadesRetainedScriptSheet(){
        MainActivity a=start();View header=a.root.findViewWithTag("grim-script-header-holder");
        tap(header);surface(a);MainActivity.SheetPage parent=a.activePage;
        View original=a.sheetSurface;Assert.assertNotNull(original);
        a.arrangeMenu();View root=surface(a);
        Assert.assertSame("Header sheet retained",parent,a.sheetHistory.peekFirst());
        float originalAlpha=original.getAlpha();
        View shield=parent.shield;float shieldAlpha=shield==null?0f:shield.getAlpha();
        float parentDim=parent.retainedDialog==null?0f:parent.retainedDialog.getWindow().getAttributes().dimAmount;
        SeekBar slider=root.findViewWithTag("grim-token-scale");
        Assert.assertNotNull(slider);float x=slider.getWidth()*.5f,y=slider.getHeight()*.5f;
        gesture(slider,MotionEvent.ACTION_DOWN,x,y);
        Assert.assertEquals(0f,original.getAlpha(),.01f);
        if(shield!=null)Assert.assertEquals(0f,shield.getAlpha(),.01f);
        if(parent.retainedDialog!=null)Assert.assertEquals(0f,parent.retainedDialog.getWindow().getAttributes().dimAmount,.01f);
        Assert.assertEquals(1f,slider.getAlpha(),.01f);
        gesture(slider,MotionEvent.ACTION_CANCEL,x,y);
        Assert.assertEquals(originalAlpha,original.getAlpha(),.01f);
        if(shield!=null)Assert.assertEquals(shieldAlpha,shield.getAlpha(),.01f);
        if(parent.retainedDialog!=null)Assert.assertEquals(parentDim,parent.retainedDialog.getWindow().getAttributes().dimAmount,.01f);
        a.closeSheet();
    }
    @Test public void interactionDefaultsAndRotationSlider(){
        MainActivity a=start();
        Assert.assertFalse(InteractionPreferences.arrangeExpanded(a));
        Assert.assertEquals(ViewConfiguration.getDoubleTapTimeout(),InteractionPreferences.doubleTapTimeout(a));
        InteractionPreferences.setDoubleTapOverride(a,900);Assert.assertEquals(900,InteractionPreferences.doubleTapTimeout(a));
        InteractionPreferences.setDoubleTapOverride(a,0);Assert.assertEquals(ViewConfiguration.getDoubleTapTimeout(),InteractionPreferences.doubleTapTimeout(a));
        a.moreMenu();View root=surface(a);
        View detail=root.findViewWithTag("grim-more-arrangement-content");Assert.assertNotNull(detail);Assert.assertEquals(View.GONE,detail.getVisibility());
        SeekBar alwaysScale=root.findViewWithTag("grim-token-scale");
        Assert.assertNotNull(alwaysScale);Assert.assertTrue("Token slider remains usable while collapsed",alwaysScale.isShown());
        View scaleGroup=root.findViewWithTag("grim-token-scale-group"),disclosure=root.findViewWithTag("grim-more-arrangement-disclosure");
        Assert.assertSame("Scale and disclosure share card",scaleGroup.getParent(),disclosure.getParent());
        Assert.assertTrue("Disclosure is below token size",((ViewGroup)scaleGroup.getParent()).indexOfChild(scaleGroup)<((ViewGroup)scaleGroup.getParent()).indexOfChild(disclosure));
        tap(desc(root,"Expand Arrange & display"));root=surface(a);
        Assert.assertSame("Same slider instance retains gesture/state",alwaysScale,root.findViewWithTag("grim-token-scale"));
        tap(desc(root,"Expand arrangement editor"));root=surface(a);
        SeekBar rotation=root.findViewWithTag("grim-seat-rotation");Assert.assertNotNull(rotation);Assert.assertEquals(10,rotation.getMax());
        SeekBar.OnSeekBarChangeListener listener=Shadows.shadowOf(rotation).getOnSeekBarChangeListener();
        listener.onStartTrackingTouch(rotation);listener.onProgressChanged(rotation,4,true);listener.onStopTrackingTouch(rotation);
        Assert.assertEquals(4,a.data.arrangeFirst);Assert.assertFalse(a.isFinishing());
        Assert.assertFalse(BluffScopeChooser.eligible(a.data,"chef",List.of(),false));
        Assert.assertTrue(BluffScopeChooser.eligible(a.data,"chef",List.of(),true));
        Assert.assertFalse(BluffScopeChooser.eligible(a.data,"imp",List.of(),true));
        Assert.assertFalse(BluffScopeChooser.eligible(a.data,"chef",List.of("chef"),true));
        a.closeSheet();InteractionPreferences.setArrangeExpanded(a,true);a.moreMenu();root=surface(a);
        Assert.assertEquals(View.VISIBLE,root.findViewWithTag("grim-more-arrangement-content").getVisibility());
        a.closeSheet();
    }
}
