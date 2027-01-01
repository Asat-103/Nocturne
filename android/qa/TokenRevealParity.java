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
public class TokenRevealParity {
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
        if(screenshot){File d=new File(System.getProperty("probe.output"),"native-reveal");d.mkdirs();try(FileOutputStream f=new FileOutputStream(new File(d,name+".png"))){bm.compress(Bitmap.CompressFormat.PNG,100,f);}}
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
    private View described(View v,String name){
        if(name.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=described(g.getChildAt(i),name);if(found!=null)return found;}
        return null;
    }
    private int countTokens(View v){
        int result=v instanceof GrimoireBoard.TokenView?1:0;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)result+=countTokens(g.getChildAt(i));
        return result;
    }
    private View captureDialog(MainActivity a,String name)throws Exception{
        Dialog d=ShadowDialog.getLatestDialog();Assert.assertNotNull(d);
        layout(a,d);View view=layout(a,d);capture(name,view);return view;
    }
    private void direct(MainActivity a,String front,String back,List<String> ids,int pigment)throws Exception{
        TokenReveal.present(a,a.data,front,back,ids,pigment);idle();
    }
    @Test public void exactRevealInteractions()throws Exception{
        MainActivity a=app();
        a.data.players.clear();
        var player=new GrimoireData.Player("South","drunk","fortuneteller",false);
        a.ensureDisguiseMarker(player);a.data.players.add(player);
        for(String id:new String[]{"chef","washerwoman","imp","spy","monk","mayor"})a.data.players.add(new GrimoireData.Player(id,id,id,a.data.role(id).evil()));
        a.showBoard();layout(a,null);
        Assert.assertNull(token(a.board,true));Assert.assertTrue(player.reminders.stream().anyMatch(r->r.autoDisguise&&r.roleId.equals("drunk")));
        TokenStudio.showPlayer(a,a.data,player);idle();
        View reveal=captureDialog(a,"role");
        Assert.assertNull(token(reveal,true));
        Assert.assertEquals("Fortune Teller",token(reveal,false).getContentDescription());
        View info=described(reveal,"Show character ability");
        Assert.assertNotNull(info);info.performClick();idle();
        reveal=captureDialog(a,"role-expanded");
        Assert.assertNotNull(described(reveal,"Hide character ability"));
        a.closePrivateOverlay();idle();
        direct(a,"These characters are not in play","This is the Demon",List.of("chef","washerwoman","monk"),0);
        View combined=captureDialog(a,"attached-three");
        Assert.assertEquals(3,countTokens(combined));Assert.assertNull(token(combined,true));
        Assert.assertNotNull(described(combined,"These characters are not in play"));
        View flip=described(combined,"Flip info token");Assert.assertNotNull(flip);flip.performClick();idle();
        combined=captureDialog(a,"attached-reverse");
        Assert.assertNotNull(described(combined,"This is the Demon"));
        Assert.assertEquals(3,countTokens(combined));
        View attachment=described(combined,"Chef, show character");Assert.assertNotNull(attachment);attachment.performClick();idle();
        View nested=captureDialog(a,"nested-attached-role");
        Assert.assertEquals(1,countTokens(nested));Assert.assertNull(token(nested,true));Assert.assertEquals("Chef",token(nested,false).getContentDescription());
        Assert.assertNotNull(described(nested,"Return to information"));
        a.closePrivateOverlay();idle();
        Assert.assertEquals(3,countTokens(combined));Assert.assertNotNull(described(combined,"This is the Demon"));
        a.closePrivateOverlay();idle();
        direct(a,"You are","",List.of("imp"),0xff751f31);
        View one=captureDialog(a,"custom-single-attachment");Assert.assertEquals(1,countTokens(one));Assert.assertNull(token(one,true));
        a.closePrivateOverlay();idle();
        TokenStudio.present(a,a.data,"These characters are not in play","These are your minions");idle();
        View card=captureDialog(a,"card-only");Assert.assertEquals(0,countTokens(card));
        View physical=card.findViewWithTag("info-reveal-card");
        Assert.assertNotNull(physical);
        Assert.assertTrue("Physical 9:16 standalone card",physical.getHeight()>=physical.getWidth()*16f/9f-2);
        Assert.assertTrue("Nearly physical ratio",physical.getHeight()<=physical.getWidth()*1.9f);
        View flipOnly=described(card,"Flip info token");Assert.assertNotNull(flipOnly);flipOnly.performClick();idle();captureDialog(a,"card-only-reverse");
        a.closePrivateOverlay();idle();
        a.finish();
        File out=new File(System.getProperty("probe.output"),"reveal-digests.txt");
        try(PrintWriter pw=new PrintWriter(out)){for(var e:digests.entrySet())pw.println(e.getKey()+" "+e.getValue());}
    }
}
