package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Alpha20HostActionsSpec {
    private MainActivity start(){
        var app=RuntimeEnvironment.getApplication();
        for(String pref: List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","nocturne_player_radial"))
            app.getSharedPreferences(pref,0).edit().clear().commit();
        app.getSharedPreferences("nocturne_first_game_help",0).edit()
            .putBoolean("known_install",true).putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).commit();
        var a=Robolectric.buildActivity(MainActivity.class).setup().get();
        FirstRunHelp.setHintsEnabled(a,false);
        a.data.resetGame();a.data.reduceMotion=true;
        for(String id:List.of("chef","imp","empath","washerwoman","monk","spy","mayor"))
            a.data.players.add(new GrimoireData.Player(id,id,id,false));
        a.showBoard(); layout(a,false);return a;
    }
    private View layout(MainActivity a,boolean modal){
        Dialog d=modal&&a.sheet!=null&&a.sheet.isShowing()?a.sheet:null;
        View root=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
        var dm=a.getResources().getDisplayMetrics();
        int w=dm.widthPixels,h=dm.heightPixels;
        if(d!=null){var z=d.getWindow().getAttributes();if(z.width>0)w=z.width;if(z.height>0)h=z.height;}
        root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        root.layout(0,0,w,h);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));return root;
    }
    @Test public void hostShortcutsUseExistingPlayerActions(){
        MainActivity a=start();var p=a.data.players.get(1);
        Assert.assertFalse(p.dead);
        a.radialAction(1,"shroud");Assert.assertTrue(p.dead);Assert.assertTrue(p.ghost);
        a.radialAction(1,"shroud");Assert.assertFalse(p.dead);Assert.assertFalse(p.ghost);
        int prior=p.reminders.size();
        a.radialAction(1,"reminder:NOT A ROLE REMINDER");Assert.assertEquals(prior,p.reminders.size());
        var role=a.data.role(p.roleId);
        Assert.assertFalse(role.reminders.isEmpty());
        String label=role.reminders.get(0);
        a.radialAction(1,"reminder:"+label);Assert.assertEquals(prior+1,p.reminders.size());
        Assert.assertEquals(label,p.reminders.get(prior).text);
        Assert.assertEquals(p.roleId,p.reminders.get(prior).roleId);
        a.radialAction(-1,"shroud");Assert.assertFalse(p.dead);
        a.radialAction(1,"change");layout(a,true);Assert.assertTrue(a.hasActiveSheet());
        a.closeSheet();a.finish();
    }
    @Test public void demonArtIsSmallLegibleTransparentMask(){
        MainActivity a=start();
        Bitmap b=a.data.image(InfoEngraving.assetPath("demon"));
        Assert.assertNotNull(b); Assert.assertTrue(b.getWidth()>=300&&b.getHeight()>=300);
        Assert.assertEquals(0,Color.alpha(b.getPixel(0,0)));
        Assert.assertEquals(0,Color.alpha(b.getPixel(b.getWidth()-1,b.getHeight()-1)));
        Bitmap scaled=Bitmap.createScaledBitmap(b,48,48,true);
        int ink=0,blank=0;
        for(int y=0;y<48;y++)for(int x=0;x<48;x++){
            int alpha=Color.alpha(scaled.getPixel(x,y));
            if(alpha>190)ink++; if(alpha<10)blank++;
        }
        Assert.assertTrue("strong readable silhouette in a 48px token",ink>450&&blank>600);
        a.finish();
    }
}
