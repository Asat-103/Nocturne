package com.pocketgrimoire.v2.nativeapp;
import android.view.*;import android.os.*;import android.widget.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.annotation.*;import org.robolectric.*;import org.json.*;import java.util.*;import java.io.*;import java.time.Duration;import android.graphics.*;import android.content.*;import android.app.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class CatalogueGestureTrace {
    void idle(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"})c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.homebrewDiscovery=true;a.data.reduceMotion=false;
        return a;
    }
    View layout(MainActivity a){
        View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();return v;
    }
    void frames(MainActivity a,int n){for(int i=0;i<n;i++){idle(17);layout(a);}}
    void noSettingsOverlap(AnimatedSegments tabs){View parent=(View)tabs.getParent();if(!(parent instanceof FrameLayout f)||f.getChildCount()<2)return;View v=f.getChildAt(0);if(!(v instanceof LinearLayout row)||row.getChildCount()<2)return;View gear=row.getChildAt(row.getChildCount()-1);Rect a=new Rect(),b=new Rect();if(tabs.getGlobalVisibleRect(a)&&gear.getGlobalVisibleRect(b))Assert.assertFalse("selector must never overlap Settings: "+a+" "+b,Rect.intersects(a,b));}
    View tag(View v,String key){if(key.equals(v.getTag()))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=tag(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    View desc(View v,String key){CharSequence d=v.getContentDescription();if(d!=null&&d.toString().startsWith(key))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=desc(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    View type(View v,Class<?> k){if(k.isInstance(v))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=type(g.getChildAt(i),k);if(r!=null)return r;}return null;}
    void touch(View view,long down,long when,int action,float x,float y){MotionEvent e=MotionEvent.obtain(down,when,action,x,y,0);try{view.dispatchTouchEvent(e);}finally{e.recycle();}}
    long begin(View view){
        long t=SystemClock.uptimeMillis();float y=Math.min(view.getHeight()-10,100);
        touch(view,t,t,MotionEvent.ACTION_DOWN,2,y);
        touch(view,t,t+40,MotionEvent.ACTION_MOVE,2,y-28);
        return t;
    }
    void release(View view,long t){float y=Math.min(view.getHeight()-10,100)-28;touch(view,t,t+420,MotionEvent.ACTION_MOVE,2,y);touch(view,t,t+460,MotionEvent.ACTION_UP,2,y);}
    void snap(MainActivity a,String name)throws Exception{View v=layout(a);save(v,name);}
    void save(View v,String name)throws Exception{
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        File dir=new File(System.getProperty("probe.output"));dir.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();
    }

    void input(View viewport,long down,long time,int action,int rawX,int rawY){
        int[] position=new int[2];viewport.getLocationOnScreen(position);
        touch(viewport,down,time,action,rawX-position[0],rawY-position[1]);
    }
    void trace(boolean script,boolean reduced,boolean shimmer)throws Exception{
        MainActivity a=launch();a.data.reduceMotion=reduced;a.data.scriptLogoShimmer=shimmer;
        if(script){for(int i=0;i<20;i++){JSONArray s=new JSONArray(a.data.publicScript.toString());s.getJSONObject(0).put("name","Touch fixture "+i);a.data.library.put(s);}a.currentHomeTab=1;a.scriptsSaved=true;}
        else a.currentHomeTab=6;
        a.showHome();frames(a,10);
        View v=script?tag(layout(a),"catalogue-momentum-scroll"):type(layout(a),CharactersUi.CatalogueList.class);
        Assert.assertNotNull(v);
        java.util.function.IntSupplier offset=()->script?((ScrollView)v).getScrollY():((CharactersUi.CatalogueList)v).headerOffset();
        AnimatedSegments seg=(AnimatedSegments)type(layout(a),AnimatedSegments.class);
        int[] origin=new int[2];v.getLocationOnScreen(origin);int x=origin[0]+v.getWidth()/2,y=origin[1]+Math.min(v.getHeight()/2,a.dp(170));
        long t=SystemClock.uptimeMillis();input(v,t,t,MotionEvent.ACTION_DOWN,x,y);
        ArrayList<Integer> forward=new ArrayList<>(), reverse=new ArrayList<>();int step=a.dp(8);
        for(int i=1;i<=12;i++){input(v,t,t+40*i,MotionEvent.ACTION_MOVE,x,y-step*i);frames(a,3);forward.add(offset.getAsInt());noSettingsOverlap(seg);}
        for(int i=11;i>=0;i--){input(v,t,t+40*(24-i),MotionEvent.ACTION_MOVE,x,y-step*i);frames(a,3);reverse.add(offset.getAsInt());noSettingsOverlap(seg);}
        input(v,t,t+1000,MotionEvent.ACTION_CANCEL,x,y);frames(a,8);
        System.out.println((script?"scripts":"glossary")+(reduced?" reduced":"")+" raw step="+step+" forward="+forward+" reverse="+reverse);
        int previous=0;for(int z:forward){Assert.assertTrue("forward reversed unexpectedly "+forward,z>=previous-2);Assert.assertTrue("moving viewport fed additional drag "+forward,z-previous<=step+4);previous=z;}
        for(int z:reverse){Assert.assertTrue("reverse moved forward "+reverse,z<=previous+2);Assert.assertTrue("moving viewport fed reverse "+reverse,previous-z<=step+4);previous=z;}
        Assert.assertTrue("back at top "+reverse,previous<=a.dp(8));
        Assert.assertSame(v,script?tag(layout(a),"catalogue-momentum-scroll"):type(layout(a),CharactersUi.CatalogueList.class));
    }
    @Test public void glossaryWindowCoordinates()throws Exception{trace(false,false,true);}
    @Test public void scriptsWindowCoordinates()throws Exception{trace(true,false,true);}
    @Test public void scriptsNoShimmerWindowCoordinates()throws Exception{trace(true,false,false);}
    @Test public void reducedWindowCoordinates()throws Exception{trace(false,true,false);}
}
