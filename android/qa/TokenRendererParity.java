package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

/** Same native entry points on alpha03 baseline + alpha04 candidate; compare
 * raw ARGB SHA256, not PNG encodings or representative synthetic geometry. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class TokenRendererParity {
    private final SortedMap<String,String> digests=new TreeMap<>();
    private MainActivity app() {
        Context c=RuntimeEnvironment.getApplication();
        for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);
        c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.reduceMotion=true;a.data.theme="dark";a.data.accent="gold";a.applyTheme();a.showHome();return a;
    }
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120));}
    private View layout(MainActivity a,Dialog dialog){
        View v=dialog==null?a.getWindow().getDecorView():dialog.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(dialog!=null){WindowManager.LayoutParams p=dialog.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle();v.getViewTreeObserver().dispatchOnPreDraw();return v;
    }
    private Bitmap blank(int w,int h){Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);b.eraseColor(Color.TRANSPARENT);return b;}
    private void record(String name,Bitmap bm,boolean screenshot)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        md.update(ByteBuffer.allocate(8).putInt(bm.getWidth()).putInt(bm.getHeight()).array());
        int[] pixels=new int[bm.getWidth()*bm.getHeight()];
        bm.getPixels(pixels,0,bm.getWidth(),0,0,bm.getWidth(),bm.getHeight());
        ByteBuffer buf=ByteBuffer.allocate(pixels.length*4);for(int p:pixels)buf.putInt(p);
        md.update(buf.array());digests.put(name,HexFormat.of().formatHex(md.digest()));
        if(screenshot){File d=new File(System.getProperty("probe.output"),"native-tokens");d.mkdirs();try(FileOutputStream f=new FileOutputStream(new File(d,name+".png"))){bm.compress(Bitmap.CompressFormat.PNG,100,f);}}
        bm.recycle();
    }
    private void capture(String name,View v)throws Exception{
        Bitmap b=blank(v.getWidth(),v.getHeight());v.draw(new Canvas(b));record(name,b,true);
    }
    private GrimoireBoard.TokenView token(View v,boolean dual){
        if(v instanceof GrimoireBoard.TokenView t&&t.hasPrivateDualRole()==dual)return t;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){GrimoireBoard.TokenView r=token(g.getChildAt(i),dual);if(r!=null)return r;}
        return null;
    }
    private void actualBoardAndReveal(MainActivity a)throws Exception{
        a.data.players.clear();
        var disguised=new GrimoireData.Player("South","drunk","fortuneteller",false);
        disguised.dead=true;disguised.ghost=true;disguised.reminders.add(new GrimoireData.Reminder("Red Herring","fortuneteller",0xffd9c89b));
        disguised.reminders.add(new GrimoireData.Reminder("Custom warning","",0xff674189));
        a.ensureDisguiseMarker(disguised);a.data.players.add(disguised);
        for(String id:new String[]{"chef","washerwoman","imp","spy","monk","mayor"})a.data.players.add(new GrimoireData.Player(id,id,id,a.data.role(id).evil()));
        a.data.showSeats=true;a.data.showFirst=true;a.data.showOther=true;
        a.showBoard();layout(a,null);View view=layout(a,null);
        GrimoireBoard.TokenView board=token(a.board,false);Assert.assertNotNull("ST board perceived role",board);
        Assert.assertNull("No dual role on ST board",token(a.board,true));Assert.assertTrue(disguised.reminders.stream().anyMatch(r->r.autoDisguise&&r.roleId.equals("drunk")&&r.text.equals("Is the Drunk")));capture("actual-grimoire",view);
        TokenStudio.showPlayer(a,a.data,disguised);idle();
        Dialog d=ShadowDialog.getLatestDialog();Assert.assertNotNull(d);View reveal=layout(a,d);layout(a,d);
        GrimoireBoard.TokenView role=token(reveal,false);
        Assert.assertNotNull("normal shown token",role);Assert.assertFalse(role.hasPrivateDualRole());
        Assert.assertEquals(a.data.role("fortuneteller").name,role.getContentDescription());
        Assert.assertNull("No dual role in player's reveal",token(reveal,true));capture("actual-player-reveal",reveal);
        a.closePrivateOverlay();idle();
        TokenStudio.present(a,a.data,"These characters are not in play","These are your minions");
        idle();d=ShadowDialog.getLatestDialog();Assert.assertNotNull(d);View card=layout(a,d);layout(a,d);
        capture("actual-info-reveal",card);a.closePrivateOverlay();a.finish();
    }
    @Test public void exactPixelsAndPrivateRoleSeparation()throws Exception{
        MainActivity a=app();
        // Native Java-facing static API and exact material draw positions.
        String[] overlays={"top-1","top-2","top-3","top-4","top-5","top-6","first","other","setup"};
        for(float r:new float[]{35f,65f,112f}){
            for(String skin:new String[]{"paper","reminder"}){
                Bitmap b=blank(256,256);Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
                var before=new PorterDuffColorFilter(0xfff6c0b0,PorterDuff.Mode.MULTIPLY);p.setColorFilter(before);
                Assert.assertTrue(PhysicalTokenSkin.paint(a.data,c,p,skin,128,128,r));Assert.assertSame(before,p.getColorFilter());
                record("skin-"+skin+"-"+(int)r,b,r==112f);
            }
            for(String overlay:overlays){
                Bitmap b=blank(256,256);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);Canvas c=new Canvas(b);
                Assert.assertTrue(PhysicalTokenSkin.overlay(a.data,c,p,overlay,128,128,r));Assert.assertEquals(255,p.getAlpha());
                record("leaf-"+overlay+"-"+(int)r,b,false);
            }
        }
        // Factory remains in TokenStudio; old nested vs new Kotlin Drawable is not exposed.
        Method physical=TokenStudio.class.getDeclaredMethod("physicalCard",MainActivity.class,int.class,boolean.class,String.class,boolean.class);physical.setAccessible(true);
        String[] phrases={"These characters are not in play","This character selected you","This player is","These are your minions","Custom message"};
        int[] tones={0xff174e7a,0xff674189,0xff225b43};
        for(int pi=0;pi<phrases.length;pi++){
            Bitmap motif=blank(220,220);Canvas c=new Canvas(motif);c.translate(110,110);c.scale(100,100);
            InfoEngraving.draw(c,new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG),phrases[pi],a);record("engraving-"+pi,motif,true);
            for(int ti=0;ti<tones.length;ti++)for(int config=0;config<3;config++){
                int w=config==0?120:config==1?180:300,h=config==2?160:260;
                Drawable drawable=(Drawable)physical.invoke(null,a,tones[ti],config==1,phrases[pi],true);
                drawable.setBounds(0,0,w,h);
                if(config==2)drawable.setAlpha(180);
                Bitmap b=blank(w,h);drawable.draw(new Canvas(b));record("card-"+pi+"-"+ti+"-"+config,b,ti==0&&config==1);
            }
        }
        actualBoardAndReveal(a);
        java.nio.file.Path out=Paths.get(System.getProperty("probe.output"),"token-native-pixel-digests.txt");
        StringBuilder body=new StringBuilder();digests.forEach((k,v)->body.append(k).append(' ').append(v).append('\n'));
        Files.writeString(out,body);
        System.out.println("Native token pixel fixtures: "+digests.size());
    }
}
