package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.io.File;
import java.io.FileOutputStream;
import android.os.Looper;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import java.util.Arrays;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Exercise real dispatch from the scroll container rather than invoking the
 * token listener directly; a MOVE used to become scroll/CANCEL. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w360dp-h800dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ReactiveTokenAlpha11Spec {
    private void idle(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    private MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String name:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
            c.getSharedPreferences(name,0).edit().clear().commit();
        new GrimoireData(c);
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.reduceMotion=true;a.applyTheme();a.showHome();surface(a);return a;
    }
    private View surface(MainActivity a){
        Dialog d=a.sheet!=null&&a.sheet.isShowing()?a.sheet:null;
        View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(d!=null){WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);idle(240);return v;
    }
    private View findText(View v,String text){
        if(v.getVisibility()!=View.VISIBLE)return null;
        if(v instanceof TextView t&&text.equals(t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim()))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View match=findText(g.getChildAt(i),text);if(match!=null)return match;}
        return null;
    }
    private View findTag(View v,String tag){
        if(v.getVisibility()!=View.VISIBLE)return null;
        if(tag.equals(v.getTag()))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View match=findTag(g.getChildAt(i),tag);if(match!=null)return match;}
        return null;
    }
    private ScrollView scroll(View child){
        ViewParent p=child.getParent();
        while(p!=null&&!(p instanceof ScrollView))p=p.getParent();
        return (ScrollView)p;
    }
    private void tap(MainActivity a,String text){
        View v=findText(surface(a),text);Assert.assertNotNull(text,v);
        Assert.assertTrue(text,v.performClick());surface(a);surface(a);surface(a);
    }
    private View open(MainActivity a,String id){
        GrimoireData.Role role=a.data.official.get(id);
        Assert.assertNotNull(role);Assert.assertFalse(role.reminders.isEmpty());
        CharacterPanel.show(a,role,"Add to draft",()->{});
        surface(a);tap(a,"Token");
        View v=surface(a);Assert.assertNotNull(findTag(v,"character-token-fit"));
        Assert.assertNotNull(findTag(v,"character-section:Reminder tokens"));
        Assert.assertNotNull(findTag(v,"character-reminder-art"));
        return v;
    }
    private void dispatch(ScrollView scroll,long start,int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,x,y,0);
        try{scroll.dispatchTouchEvent(e);}finally{e.recycle();}
    }
    private void circle(MainActivity a,View root,boolean expectFit){
        ViewGroup hit=(ViewGroup)findTag(root,"character-token-hit");
        View token=hit.getChildAt(0);
        ScrollView sc=scroll(hit);Assert.assertNotNull(sc);
        System.out.println("Reactive token layout "+hit.getWidth()+"x"+hit.getHeight()+", viewport "+sc.getWidth()+"x"+sc.getHeight()+", scroll "+sc.canScrollVertically(1));
        if(expectFit){
            Assert.assertTrue("Hero remains pleasantly large",hit.getWidth()>=a.dp(a.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE?100:175));
            Assert.assertFalse("Ordinary reference should fit without vertical scrolling",sc.canScrollVertically(1));
            View reminder=findTag(root,"character-section:Reminder tokens");
            Rect clip=new Rect();Assert.assertTrue(reminder.getGlobalVisibleRect(clip));
            Assert.assertEquals("Reminder reference fully visible",reminder.getHeight(),clip.height());
        }
        Rect hitBounds=new Rect();Assert.assertTrue(hit.getGlobalVisibleRect(hitBounds));
        int[] origin=new int[2];sc.getLocationOnScreen(origin);
        float cx=hitBounds.exactCenterX()-origin[0],cy=hitBounds.exactCenterY()-origin[1];
        float radius=Math.min(hitBounds.width(),hitBounds.height())*.28f;
        Assert.assertTrue("Useful touch area",radius>=a.dp(16));
        a.data.reduceMotion=false;int previousY=sc.getScrollY();
        long start=SystemClock.uptimeMillis();
        dispatch(sc,start,MotionEvent.ACTION_DOWN,cx+radius,cy);
        idle(50);
        dispatch(sc,start,MotionEvent.ACTION_MOVE,cx,cy-radius);
        Assert.assertTrue("Parent did not intercept first move",Math.abs(token.getRotationX())>1.0f);
        dispatch(sc,start,MotionEvent.ACTION_MOVE,cx-radius,cy);
        Assert.assertTrue("Horizontal movement reacts",token.getRotationY()<-1.0f);
        dispatch(sc,start,MotionEvent.ACTION_MOVE,cx,cy+radius);
        Assert.assertTrue("Circle reaches lower edge",token.getRotationX()<-1.0f);
        Assert.assertEquals("Token gesture must not scroll",previousY,sc.getScrollY());
        dispatch(sc,start,MotionEvent.ACTION_UP,cx,cy+radius);idle(400);
        Assert.assertEquals(0f,token.getRotationX(),.15f);
        Assert.assertEquals(0f,token.getRotationY(),.15f);
        Assert.assertEquals(1f,token.getScaleX(),.01f);
        a.data.reduceMotion=true;start=SystemClock.uptimeMillis();
        dispatch(sc,start,MotionEvent.ACTION_DOWN,cx,cy);
        dispatch(sc,start,MotionEvent.ACTION_MOVE,cx+radius,cy-radius);
        dispatch(sc,start,MotionEvent.ACTION_CANCEL,cx,cy);
        Assert.assertEquals("Reduced motion",0f,token.getRotationY(),.01f);
        tap(a,"Overview");Assert.assertNotNull(findText(surface(a),"Open in Wiki"));
        tap(a,"Token");Assert.assertNotNull(findTag(surface(a),"character-token-hit"));
        Assert.assertNull("Wiki button must not crowd token tab",findText(surface(a),"Open in Wiki"));
        try{
            View image=surface(a);Bitmap bitmap=Bitmap.createBitmap(image.getWidth(),image.getHeight(),Bitmap.Config.ARGB_8888);image.draw(new Canvas(bitmap));
            String name="reactive-token-"+a.getResources().getConfiguration().screenWidthDp+"x"+a.getResources().getConfiguration().screenHeightDp+".png";
            File folder=new File(System.getProperty("probe.output"));folder.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(folder,name))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
        }catch(Exception ex){throw new AssertionError(ex);}
        a.closeSheet();a.finish();
    }
    @Test public void phoneTokenAndRemindersFitAndReact(){
        MainActivity a=launch();circle(a,open(a,"courtier"),true);
    }
    @Test @Config(qualifiers="w320dp-h520dp-hdpi") public void longReferenceTouchStillOwnedWhenContentScrolls(){
        MainActivity a=launch();circle(a,open(a,"leviathan"),false);
    }
    @Test @Config(qualifiers="w640dp-h360dp-land-hdpi") public void landscapeSplitKeepsTouchAndReminders(){
        MainActivity a=launch();View v=open(a,"courtier");
        View fit=findTag(v,"character-token-fit");Assert.assertNotNull(fit);
        ViewGroup group=(ViewGroup)fit;
        Assert.assertTrue("Short layout is side-by-side",group.getChildAt(1).getLeft()>group.getChildAt(0).getRight());
        circle(a,v,true);
    }
}
