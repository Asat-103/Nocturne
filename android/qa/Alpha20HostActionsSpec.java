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
    private boolean hasText(View root,String text){
        if(root instanceof TextView tv&&tv.getText().toString().equals(text))return true;
        if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)if(hasText(g.getChildAt(i),text))return true;return false;
    }
    @Test public void reminderAndSupportActionsUseExistingStateAndCharacterPanel(){
        MainActivity a=start();var p=a.data.players.get(0);var r=new GrimoireData.Reminder("Test reminder","chef",0xffd9c89b);
        p.reminders.add(r);a.board.reload();layout(a,false);
        a.radialReminderAction(0,0,"detach");Assert.assertFalse(p.reminders.contains(r));Assert.assertTrue(a.data.orphan.contains(r));
        int index=a.data.orphan.indexOf(r);a.radialReminderAction(-1,index,"attach");Assert.assertTrue(a.hasActiveSheet());a.closeSheet();
        a.radialReminderAction(-1,index,"delete");Assert.assertFalse(a.data.orphan.contains(r));
        a.radialReminderAction(999,0,"delete");
        var support=a.data.official.values().stream().filter(x->(x.team.equals("fabled")||x.team.equals("loric"))&&!x.reminders.isEmpty()).findFirst().orElseThrow();
        a.data.fabled.add(support.id);a.board.reload();int count=a.data.orphan.size();
        a.radialSupportAction(support.id,"reminder:INVALID");Assert.assertEquals(count,a.data.orphan.size());
        a.radialSupportAction(support.id,"reminder:"+support.reminders.get(0));Assert.assertEquals(count+1,a.data.orphan.size());Assert.assertEquals(support.id,a.data.orphan.get(count).roleId);
        a.selectSupport(support.id);View sheet=layout(a,true);Assert.assertTrue(a.hasActiveSheet());Assert.assertTrue(hasText(sheet,"Overview"));Assert.assertTrue(hasText(sheet,"Token"));a.closeSheet();
        a.radialSupportAction(support.id,"remove");Assert.assertFalse(a.data.fabled.contains(support.id));a.finish();
    }
    @Test public void ghostVoteUsesSharedUndoablePlayerAction(){
        MainActivity a=start();var p=a.data.players.get(0);
        a.radialAction(0,"ghost");Assert.assertFalse(p.ghost);
        Assert.assertFalse(PlayerRadialMenu.INSTANCE.actions(a,a.data,p).stream().anyMatch(v->v.getKey().equals("ghost")));
        var liveShroud=PlayerRadialMenu.INSTANCE.actions(a,a.data,p).stream().filter(v->v.getKey().equals("shroud")).findFirst().orElseThrow();
        a.radialAction(0,"shroud");Assert.assertTrue(p.dead);Assert.assertTrue(p.ghost);
        var deadActions=PlayerRadialMenu.INSTANCE.actions(a,a.data,p);
        Assert.assertTrue(deadActions.size()<=5);
        var activeShroud=deadActions.stream().filter(v->v.getKey().equals("shroud")).findFirst().orElseThrow();
        Assert.assertNotEquals(liveShroud.getIcon(),activeShroud.getIcon());
        var normalGlyph=IconGlyph.drawable(a,liveShroud.getIcon(),Color.WHITE,24);
        var activeGlyph=IconGlyph.drawable(a,activeShroud.getIcon(),Color.WHITE,24);
        Assert.assertNotNull(normalGlyph);Assert.assertNotNull(activeGlyph);
        Bitmap normal=Bitmap.createBitmap(normalGlyph.getBounds().width(),normalGlyph.getBounds().height(),Bitmap.Config.ARGB_8888);
        Bitmap active=Bitmap.createBitmap(activeGlyph.getBounds().width(),activeGlyph.getBounds().height(),Bitmap.Config.ARGB_8888);
        normalGlyph.draw(new android.graphics.Canvas(normal));activeGlyph.draw(new android.graphics.Canvas(active));
        Assert.assertFalse("Checked shroud glyph must render differently",normal.sameAs(active));
        Assert.assertEquals("ghost",deadActions.stream().filter(v->v.getKey().equals("ghost")).findFirst().orElseThrow().getIcon());
        a.radialAction(0,"ghost");Assert.assertTrue(p.dead);Assert.assertFalse(p.ghost);
        Assert.assertEquals("x",PlayerRadialMenu.INSTANCE.actions(a,a.data,p).stream().filter(v->v.getKey().equals("ghost")).findFirst().orElseThrow().getIcon());
        a.radialAction(0,"ghost");Assert.assertTrue(p.ghost);
        Assert.assertTrue(a.data.undoBoard());Assert.assertFalse(a.data.players.get(0).ghost);Assert.assertTrue(a.data.players.get(0).dead);
        a.getSharedPreferences("nocturne_player_radial",0).edit().putBoolean("ghost",false).commit();
        Assert.assertFalse(PlayerRadialMenu.INSTANCE.actions(a,a.data,a.data.players.get(0)).stream().anyMatch(v->v.getKey().equals("ghost")));
        a.finish();
    }
    @Test public void reminderShowsItsSourceCharacterPrivately(){
        MainActivity a=start();var player=a.data.players.get(0);
        var role=new GrimoireData.Reminder("Is Alchemist","alchemist",0xffd9c89b);
        var generic=new GrimoireData.Reminder("Good Team","",0xffd9c89b);
        player.reminders.add(role);player.reminders.add(generic);
        Assert.assertTrue(PlayerRadialMenu.INSTANCE.reminderActions(a,a.data,0,role).stream().anyMatch(v->v.getKey().equals("show")));
        Assert.assertFalse(PlayerRadialMenu.INSTANCE.reminderActions(a,a.data,0,generic).stream().anyMatch(v->v.getKey().equals("show")));
        a.radialReminderAction(0,1,"show");Assert.assertTrue(a.privateLayers.isEmpty());
        a.radialReminderAction(0,0,"show");
        Assert.assertEquals(1,a.privateLayers.size());
        Dialog reveal=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        Assert.assertNotNull(reveal);
        Assert.assertTrue("Source role, not attached player",hasDescription(reveal.getWindow().getDecorView(),"Alchemist"));
        reveal.onBackPressed();Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250));
        Assert.assertTrue(a.privateLayers.isEmpty());
        Assert.assertEquals("chef",player.roleId);Assert.assertSame(role,player.reminders.get(0));
        var scriptOnly=new GrimoireData.Role(new org.json.JSONObject(Map.of("id","localtestrole","name","Local Test Role","team","townsfolk","ability","A test-only ability.")));
        a.data.roles.put(scriptOnly.id,scriptOnly);
        var localReminder=new GrimoireData.Reminder("Test Source",scriptOnly.id,0xffd9c89b);a.data.orphan.add(localReminder);
        Assert.assertTrue(PlayerRadialMenu.INSTANCE.reminderActions(a,a.data,-1,localReminder).stream().anyMatch(v->v.getKey().equals("show")));
        a.radialReminderAction(-1,a.data.orphan.indexOf(localReminder),"show");
        Assert.assertTrue(hasDescription(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(),"Local Test Role"));
        a.finish();
    }
    private boolean hasDescription(View root,String description){
        if(description.contentEquals(root.getContentDescription()==null?"":root.getContentDescription()))return true;
        if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)if(hasDescription(g.getChildAt(i),description))return true;
        return false;
    }
    @Test public void demonArtIsSmallLegibleTransparentMask(){
        MainActivity a=start();
        Bitmap b=a.data.image(InfoEngraving.assetPath("demon"));
        Assert.assertNotNull(b);
        Assert.assertTrue("Native engraving retains source detail",Math.max(b.getWidth(),b.getHeight())>=180&&Math.min(b.getWidth(),b.getHeight())>=100);
        Assert.assertEquals(0,Color.alpha(b.getPixel(0,0)));
        Assert.assertEquals(0,Color.alpha(b.getPixel(b.getWidth()-1,b.getHeight()-1)));
        // Fit the authentic engraving proportionally, just as InfoEngraving.drawSymbol does.
        float scale=48f/Math.max(b.getWidth(),b.getHeight());
        int width=Math.round(b.getWidth()*scale),height=Math.round(b.getHeight()*scale);
        Bitmap scaled=Bitmap.createScaledBitmap(b,width,height,true);
        int ink=0,strong=0,blank=48*48-width*height;
        for(int y=0;y<height;y++)for(int x=0;x<width;x++){
            int alpha=Color.alpha(scaled.getPixel(x,y));
            if(alpha>32)ink++; if(alpha>190)strong++; if(alpha<10)blank++;
        }
        Assert.assertTrue("Readable engraving strokes and negative space in a 48px token: "+ink+"/"+strong+"/"+blank,ink>350&&strong>75&&blank>850);
        a.finish();
    }
}
