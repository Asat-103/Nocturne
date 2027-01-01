package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class GrimGameplay08 {
    private MainActivity app(){
        Context c=RuntimeEnvironment.getApplication();
        for(String key:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(key,0).edit().clear().commit();
        new GrimoireData(c); c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.resetGame();
        return a;
    }
    void idle(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    View layout(MainActivity a,Dialog d){
        View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(d!=null){WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);idle(80);return v;
    }
    @Test public void ranksOnlyInPlayAndSupportReminders(){
        MainActivity a=app();GrimoireData d=a.data;d.players.clear();
        ArrayList<String> ids=new ArrayList<>();
        for(String id:d.firstNight){GrimoireData.Role r=d.role(id);if(r!=null&&!r.first.isEmpty()&&r.team.equals("townsfolk"))ids.add(id);}
        Assert.assertTrue(ids.size()>8);
        for(String id:Arrays.asList(ids.get(2),ids.get(5),ids.get(8),ids.get(8)))d.players.add(new GrimoireData.Player(id,id,id,false));
        Map<String,Integer> ranks=NightChecklist.badgeRanks(d,true);
        Assert.assertEquals(3,ranks.size());Assert.assertEquals(Integer.valueOf(1),ranks.get(ids.get(2)));Assert.assertEquals(Integer.valueOf(2),ranks.get(ids.get(5)));Assert.assertEquals(Integer.valueOf(3),ranks.get(ids.get(8)));
        Assert.assertFalse(ranks.containsKey(ids.get(3)));
        GrimoireData.Role support=null,traveller=null;
        for(GrimoireData.Role r:d.roles.values())if(!r.reminders.isEmpty()&&!d.scriptIds.contains(r.id)){
            if(r.team.equals("fabled")||r.team.equals("loric"))support=r;
            if(r.team.equals("traveller"))traveller=r;
        }
        Assert.assertNotNull(support);Assert.assertNotNull(traveller);
        final String supportId=support.id,travellerId=traveller.id;
        d.fabled.add(supportId);d.players.add(new GrimoireData.Player("Visitor",travellerId,travellerId,true));
        List<GrimoireData.Reminder> tokens=ReminderCatalog.tokens(d,false,"");
        Assert.assertTrue(tokens.stream().anyMatch(r->r.roleId.equals(supportId)));Assert.assertTrue(tokens.stream().anyMatch(r->r.roleId.equals(travellerId)));
        GrimoireData.Reminder example=tokens.stream().filter(r->r.roleId.equals(supportId)).findFirst().get();
        ReminderCatalog.remember(d,example);ReminderCatalog.remember(d,example);Assert.assertEquals(1,ReminderCatalog.recents(d,tokens,"").size());
        d.fabled.remove(supportId);tokens=ReminderCatalog.tokens(d,false,"");Assert.assertFalse(tokens.stream().anyMatch(r->r.roleId.equals(supportId)));
        Assert.assertEquals(0,ReminderCatalog.recents(d,tokens,"").size());a.finish();
    }
    private GrimoireBoard.TokenView findToken(View view){
        if(view instanceof GrimoireBoard.TokenView)return (GrimoireBoard.TokenView)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){GrimoireBoard.TokenView v=findToken(((ViewGroup)view).getChildAt(i));if(v!=null)return v;}
        return null;
    }
    private Bitmap renderTraveller(MainActivity a,GrimoireData.Player player)throws Exception{
        TokenStudio.showPlayer(a,a.data,player);idle(180);Dialog dialog=ShadowDialog.getLatestDialog();
        Assert.assertNotNull(dialog);View view=layout(a,dialog);GrimoireBoard.TokenView token=findToken(view);Assert.assertNotNull(token);
        java.lang.reflect.Field alignment=token.getClass().getDeclaredField("alignment");alignment.setAccessible(true);Assert.assertEquals("neutral",alignment.get(token));Assert.assertFalse(token.hasPrivateDualRole());
        Bitmap b=Bitmap.createBitmap(token.getWidth(),token.getHeight(),Bitmap.Config.ARGB_8888);token.draw(new Canvas(b));
        a.closePrivateOverlay();idle(180);return b;
    }
    @Test public void travellerRevealDoesNotEncodeAlignment()throws Exception{
        MainActivity a=app();a.showBoard();layout(a,null);
        GrimoireData.Role role=a.data.role("bureaucrat");Assert.assertNotNull(role);
        Bitmap art=a.data.roleArt(role,"neutral");Assert.assertTrue(art.sameAs(a.data.image("characters/bureaucrat.webp")));
        Assert.assertFalse(art.sameAs(a.data.roleArt(role,"good")));Assert.assertFalse(art.sameAs(a.data.roleArt(role,"evil")));
        Bitmap good=renderTraveller(a,new GrimoireData.Player("Visitor",role.id,role.id,false)),evil=renderTraveller(a,new GrimoireData.Player("Visitor",role.id,role.id,true));
        Assert.assertTrue("No visible alignment leak",good.sameAs(evil));good.recycle();evil.recycle();a.finish();
    }
    @Test public void quickSecondAddGoesDirectlyToTray(){
        MainActivity a=app();a.showBoard();idle(250);View root=layout(a,null);
        View add=root.findViewWithTag("dock-add");Assert.assertNotNull(add);a.data.reduceMotion=false;
        add.performClick();Assert.assertNotNull(a.addStrip);add.performClick();idle(280);
        Assert.assertNull(a.addStrip);View screen=layout(a,a.sheet!=null&&a.sheet.isShowing()?a.sheet:null);
        Assert.assertNotNull(screen.findViewWithTag("reminder-tray-header"));Assert.assertNotNull(screen.findViewWithTag("reminder-footer"));a.finish();
    }
}
