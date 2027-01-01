package com.pocketgrimoire.v2.nativeapp;
import android.content.Context;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class GrimClippingShadowSpec {
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(160));}
    View layout(MainActivity a){
        View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();v.getViewTreeObserver().dispatchOnPreDraw();return v;
    }
    MainActivity app(){
        Context c=RuntimeEnvironment.getApplication();for(String k:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.theme="dark";a.applyTheme();
        for(String id:List.of("chef","imp","washerwoman","monk","spy","mayor","empath"))a.data.players.add(new GrimoireData.Player(id,id,id,a.data.role(id).evil()));
        return a;
    }
    Outline outline(View v,float expected){
        assertTrue(v.getClipToOutline());assertNotNull(v.getOutlineProvider());assertTrue("elevation still provides z-order",v.getElevation()>0);
        Outline out=new Outline();out.setEmpty();out.setAlpha(1f);v.getOutlineProvider().getOutline(v,out);
        assertEquals("transparent clip must not cast a hardware shadow",expected,out.getAlpha(),0f);
        Rect rect=new Rect();assertTrue(out.getRect(rect));assertEquals(new Rect(0,0,v.getWidth(),v.getHeight()),rect);
        return out;
    }
    RectF gold(MainActivity a){return GrimoireBoard.outlineRect(a.board.getLeft(),a.board.getTop(),a.board.getRight(),a.board.getBottom(),a.getResources().getDisplayMetrics().density);}
    Bitmap render(View v){Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);b.eraseColor(Color.TRANSPARENT);v.draw(new Canvas(b));return b;}
    String digest(Bitmap b)throws Exception{
        int[] px=new int[b.getWidth()*b.getHeight()];b.getPixels(px,0,b.getWidth(),0,0,b.getWidth(),b.getHeight());
        ByteBuffer buffer=ByteBuffer.allocate(8+4*px.length).putInt(b.getWidth()).putInt(b.getHeight());for(int p:px)buffer.putInt(p);
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(buffer.array()));
    }
    boolean nearGold(Bitmap b,float x,float y){
        int gold=MainActivity.GOLD;
        for(int oy=-2;oy<=2;oy++)for(int ox=-2;ox<=2;ox++){
            int xx=Math.round(x)+ox,yy=Math.round(y)+oy;if(xx<0||yy<0||xx>=b.getWidth()||yy>=b.getHeight())continue;
            int p=b.getPixel(xx,yy);
            if(Math.abs(Color.red(p)-Color.red(gold))<=3&&Math.abs(Color.green(p)-Color.green(gold))<=3&&Math.abs(Color.blue(p)-Color.blue(gold))<=3)return true;
        }
        return false;
    }
    void checkRim(Bitmap b,RectF r){
        assertTrue("top gold",nearGold(b,r.centerX(),r.top));assertTrue("bottom gold",nearGold(b,r.centerX(),r.bottom));
        assertTrue("left gold",nearGold(b,r.left,r.centerY()));assertTrue("right gold",nearGold(b,r.right,r.centerY()));
    }
    void checkEdges(String label)throws Exception{
        float expected=Float.parseFloat(System.getProperty("grim.shadow.alpha","0"));
        MainActivity a=app();StringBuilder hashes=new StringBuilder();
        for(int edge=0;edge<4;edge++){
            a.uiPersonalization.applyPullLayout(List.of("Cover"),Map.of("Cover",FourEdgePacking.pack(edge,500)),true);
            a.showBoard();layout(a);layout(a);
            assertEquals(edge,a.edgeSlots.get("Cover").side);
            Outline rail=outline(a.folderRail,expected);
            RectF before=gold(a);float radius=GrimoireBoard.outlineRadius(a.data,a.getResources().getDisplayMetrics().density);
            Bitmap open=render(a.boardFrame);checkRim(open,before);hashes.append(label).append('-').append(edge).append("-open ").append(digest(open)).append('\n');open.recycle();
            a.showCoverDrawer(false);layout(a);layout(a);
            assertEquals(View.INVISIBLE,a.board.getVisibility());assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,a.board.getImportantForAccessibility());
            Outline cover=outline(a.coverDrawer,expected);Outline coveredRail=outline(a.folderRail,expected);
            assertEquals(rail.getRadius(),coveredRail.getRadius(),0f);assertEquals(rail.getRadius(),cover.getRadius(),0f);
            assertEquals(before,gold(a));assertEquals(radius,GrimoireBoard.outlineRadius(a.data,a.getResources().getDisplayMetrics().density),0f);
            assertEquals(a.folderRail.getLeft(),a.coverDrawer.getLeft());assertEquals(a.folderRail.getTop(),a.coverDrawer.getTop());
            assertEquals(a.folderRail.getWidth(),a.coverDrawer.getWidth());assertEquals(a.folderRail.getHeight(),a.coverDrawer.getHeight());
            Bitmap closed=render(a.boardFrame);checkRim(closed,before);hashes.append(label).append('-').append(edge).append("-closed ").append(digest(closed)).append('\n');closed.recycle();
            a.toggleCoverDrawer(false);layout(a);layout(a);assertEquals(View.VISIBLE,a.board.getVisibility());assertEquals(before,gold(a));outline(a.folderRail,expected);
            Bitmap reopened=render(a.boardFrame);checkRim(reopened,before);hashes.append(label).append('-').append(edge).append("-reopened ").append(digest(reopened)).append('\n');reopened.recycle();
            System.out.println(label+" edge "+edge+" clip alpha "+expected+" rim "+before+" radius "+radius);
        }
        Files.writeString(java.nio.file.Path.of(System.getProperty("probe.output"),"grim-shadow-"+label+"-digests.txt"),hashes.toString());
        a.finish();
    }
    @Test public void portraitEdges()throws Exception{checkEdges("portrait");}
    @Test @Config(qualifiers="w640dp-h360dp-land-mdpi") public void landscapeEdges()throws Exception{checkEdges("landscape");}
}
