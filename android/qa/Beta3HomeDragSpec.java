package com.pocketgrimoire.v2.nativeapp;
import android.content.Context;import android.os.*;import android.view.*;import android.widget.TextView;import java.time.Duration;import java.util.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;

/** Actual Home View touch stream, with one continuous DOWN/hold/MOVE/UP. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class Beta3HomeDragSpec {
    private MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();for(String k:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","character-viewer"))c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.currentHomeTab=0;a.showHome();layout(a);return a;
    }
    private View layout(MainActivity a){View v=a.getWindow().getDecorView();v.measure(View.MeasureSpec.makeMeasureSpec(a.getResources().getDisplayMetrics().widthPixels,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(a.getResources().getDisplayMetrics().heightPixels,View.MeasureSpec.EXACTLY));v.layout(0,0,v.getMeasuredWidth(),v.getMeasuredHeight());v.getViewTreeObserver().dispatchOnPreDraw();Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));return v;}
    private HomeScriptGrid grid(MainActivity a){return (HomeScriptGrid)layout(a).findViewWithTag("home-script-grid");}
    private View byDesc(View v,String key){CharSequence d=v.getContentDescription();if(d!=null&&d.toString().startsWith(key))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=byDesc(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    private View text(View v,String key){if(v instanceof TextView t&&t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim().equals(key))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=text(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    private void clickText(View v,String key){View button=text(v,key);Assert.assertNotNull(key,button);while(!button.isClickable()&&button.getParent() instanceof View parent)button=parent;Assert.assertTrue(key,button.performClick());}
    private void touch(View root,long down,int action,float x,float y){
        int[] pos=new int[2];root.getLocationOnScreen(pos);
        MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x-pos[0],y-pos[1],0);
        root.dispatchTouchEvent(e);e.recycle();
    }
    private void waitHold(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ViewConfiguration.getLongPressTimeout()+80));}
    private void continuous(boolean cancel,boolean motion){
        MainActivity a=launch();a.data.reduceMotion=!motion;View root=layout(a);
        HomeScriptGrid grid=(HomeScriptGrid)root.findViewWithTag("home-script-grid");Assert.assertNotNull(grid);
        ArrayList<String> orig=new ArrayList<>(grid.order);orig.remove("@manage");Assert.assertTrue(orig.size()>=2);
        View source=grid.tiles.get(orig.get(0)),target=grid.tiles.get(orig.get(1));
        int[] s=new int[2],t=new int[2];source.getLocationOnScreen(s);target.getLocationOnScreen(t);
        float anchorX=source.getWidth()*.37f,anchorY=source.getHeight()*.33f;
        long when=SystemClock.uptimeMillis();touch(root,when,MotionEvent.ACTION_DOWN,s[0]+anchorX,s[1]+anchorY);waitHold();
        Assert.assertSame(grid,root.findViewWithTag("home-script-grid"));Assert.assertSame(source,grid.tiles.get(orig.get(0)));
        Assert.assertFalse(grid.order.contains("@manage"));Assert.assertTrue(source.getTranslationZ()>0);
        layout(a);target.getLocationOnScreen(t);
        touch(root,when,MotionEvent.ACTION_MOVE,t[0]+anchorX,t[1]+anchorY);
        Assert.assertEquals(orig.get(0),grid.order.get(1));Assert.assertEquals(orig,a.homeScriptKeys());
        source.getLocationOnScreen(s);Assert.assertEquals(t[0],s[0],2f);Assert.assertEquals(t[1],s[1],2f);
        touch(root,when,cancel?MotionEvent.ACTION_CANCEL:MotionEvent.ACTION_UP,t[0]+anchorX,t[1]+anchorY);
        Assert.assertEquals(0f,source.getTranslationZ(),.01f);
        if(cancel)Assert.assertEquals(orig,grid.order);else Assert.assertEquals(orig.get(0),grid.order.get(1));
        ArrayList<String> expected=new ArrayList<>(grid.order);clickText(layout(a),cancel?"Discard":"Done");
        Assert.assertEquals(expected,a.homeScriptKeys());a.finish();
    }
    @Test public void phoneOneHoldDragCommitsOnlyOnDone(){continuous(false,false);}
    @Test @Config(qualifiers="w960dp-h600dp-hdpi") public void tabletOneGestureCancelsTransactionally(){continuous(true,false);}
    @Test public void mixedSpanHoverDoesNotOscillateOrRepeatHapticReflows(){
        MainActivity a=launch();a.data.haptics=true;View root=layout(a);
        HomeScriptGrid grid=(HomeScriptGrid)root.findViewWithTag("home-script-grid");
        ArrayList<String> orig=new ArrayList<>(grid.order);orig.remove("@manage");Assert.assertEquals(3,grid.columns);Assert.assertTrue(orig.size()>=3);
        for(String k:orig)grid.setSpan(k,1);grid.setSpan(orig.get(2),4);root=layout(a);
        View source=grid.tiles.get(orig.get(0)),wide=grid.tiles.get(orig.get(2));
        int[] from=new int[2],at=new int[2];source.getLocationOnScreen(from);
        long down=SystemClock.uptimeMillis();touch(root,down,MotionEvent.ACTION_DOWN,from[0]+source.getWidth()/2f,from[1]+source.getHeight()/2f);waitHold();layout(a);
        wide.getLocationOnScreen(at);float x=at[0]+wide.getWidth()/2f,y=at[1]+wide.getHeight()/2f;
        touch(root,down,MotionEvent.ACTION_MOVE,x,y);
        ArrayList<String> settled=new ArrayList<>(grid.order);Assert.assertEquals(orig.get(0),settled.get(2));
        // After the reflow, the wide tile still occupies this region. Native
        // MOVE events over it previously swapped orders and buzzed every time.
        for(int i=0;i<20;i++){
            touch(root,down,MotionEvent.ACTION_MOVE,x+(i%3-1)*a.dp(1f),y);
            Assert.assertEquals("Same destination remains latched",settled,grid.order);
        }
        // A genuine move out of the latched region permits a different target.
        View other=grid.tiles.get(orig.get(1));other.getLocationOnScreen(at);
        touch(root,down,MotionEvent.ACTION_MOVE,at[0]+other.getWidth()/2f,at[1]+other.getHeight()/2f);
        Assert.assertEquals(orig.get(0),grid.order.get(0));
        touch(root,down,MotionEvent.ACTION_CANCEL,x,y);clickText(layout(a),"Discard");a.finish();
    }
    @Test public void accessibilityLongClickKeepsResizeAndMoveActions(){
        MainActivity a=launch();HomeScriptGrid grid=grid(a);String key=grid.order.get(0);View tile=grid.tiles.get(key);
        Assert.assertTrue(tile.performLongClick());Assert.assertSame(grid,grid(a));Assert.assertTrue(tile.performAccessibilityAction(0x1021021,null));
        Assert.assertEquals(key,grid.order.get(1));Assert.assertNotNull(byDesc(tile,"Resize"));clickText(layout(a),"Discard");Assert.assertEquals(key,grid(a).order.get(0));a.finish();
    }
}
