package com.pocketgrimoire.v2.nativeapp;
import android.app.Dialog;
import android.content.*;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.time.Duration;
import java.util.Arrays;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ExportQrFlow {
    private void idle(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    private MainActivity app(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization")) c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("game_notification",0).edit().putBoolean("asked",true).commit();c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity h=Robolectric.buildActivity(MainActivity.class).setup().get();h.data.reduceMotion=true;h.data.resetGame();h.showBoard();idle(300);layout(h,null);return h;
    }
    private View layout(MainActivity h,Dialog d){
        View v=d==null?h.getWindow().getDecorView():d.getWindow().getDecorView();
        int w=h.getResources().getDisplayMetrics().widthPixels,n=h.getResources().getDisplayMetrics().heightPixels;
        if(d!=null){WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)n=p.height;}
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(n,View.MeasureSpec.EXACTLY));v.layout(0,0,w,n);idle(35);return v;
    }
    private View surface(MainActivity h){return layout(h,h.sheet!=null&&h.sheet.isShowing()?h.sheet:null);}
    private View find(View view,String label){
        if(view.getContentDescription()!=null&&label.contentEquals(view.getContentDescription()))return view;
        if(view instanceof TextView t&&label.equals(t.getText().toString().replaceFirst("^[\\uFFFC\\s\\u2009]+","")))return t;
        if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View hit=find(g.getChildAt(i),label);if(hit!=null)return hit;}return null;
    }
    @Test public void setupQrAndFallbackRetainParent()throws Exception{
        MainActivity h=app();Assert.assertNotNull(h.emptyBoardAction);h.emptyBoardAction.performClick();View tray=surface(h).findViewWithTag("setup-public-actions");Assert.assertNotNull(tray);
        tray.findViewWithTag("setup-public-qr").performClick();idle(200);Assert.assertNotNull(h.privateOverlayView);
        View qr=find(h.privateOverlayView,"Public character-sheet QR");Assert.assertTrue(qr instanceof ImageView);Assert.assertTrue(((ImageView)qr).getDrawable() instanceof BitmapDrawable);
        View done=find(h.privateOverlayView,"Done");Assert.assertNotNull(done);done.performClick();idle(150);Assert.assertNull(h.privateOverlayView);Assert.assertSame(tray,surface(h).findViewWithTag("setup-public-actions"));
        JSONArray custom=new JSONArray().put(new JSONObject().put("id","_meta").put("name","Custom")).put(new JSONObject().put("id","myhomebrew").put("name","Role").put("team","townsfolk").put("ability","Public ability"));
        ScriptTools.qrFromSetup(h,h.data,custom);idle(200);View fallback=find(surface(h),"Share JSON / PDF");Assert.assertNotNull(fallback);fallback.performClick();idle(200);
        View copy=surface(h).findViewWithTag("share-copy-json");Assert.assertNotNull(copy);copy.performClick();idle(80);
        ClipboardManager clipboard=(ClipboardManager)h.getSystemService(Context.CLIPBOARD_SERVICE);Assert.assertEquals(ScriptTools.exportScript(custom).toString(),clipboard.getPrimaryClip().getItemAt(0).getText().toString());
        h.dismissUserSheet();idle(250);Assert.assertSame(tray,surface(h).findViewWithTag("setup-public-actions"));h.closeSheet();h.finish();
    }
    @Test public void explicitPrivateGrimExportCoversBoardAndLeavesOnlyShownRole()throws Exception{
        MainActivity h=app();h.data.players.add(new GrimoireData.Player("Player One","drunk","fortuneteller",false));h.data.players.add(new GrimoireData.Player("Player Two","imp","imp",true));h.data.players.get(0).notes="HIDDEN SECRET";h.data.notes="ST PRIVATE NOTE";h.showBoard();layout(h,null);
        ScriptTools.exportGame(h,h.data);idle(200);View action=find(surface(h),"Share private JSON");Assert.assertNotNull(action);action.performClick();idle(250);
        Assert.assertTrue(h.data.covered);Assert.assertFalse(h.board.isShown());Intent chooser=Shadows.shadowOf(h).getNextStartedActivity();Assert.assertNotNull(chooser);Assert.assertEquals(Intent.ACTION_CHOOSER,chooser.getAction());
        Intent send=chooser.getParcelableExtra(Intent.EXTRA_INTENT);Uri uri=send.getParcelableExtra(Intent.EXTRA_STREAM);Assert.assertEquals("application/json",send.getType());
        File file=new File(new File(new File(h.getCacheDir(),"script_share"),uri.getPathSegments().get(0)),uri.getPathSegments().get(1));
        String bytes=new String(java.nio.file.Files.readAllBytes(file.toPath()),java.nio.charset.StandardCharsets.UTF_8);
        Assert.assertTrue(file.getName().endsWith("-grim.json"));Assert.assertFalse(bytes.contains("HIDDEN SECRET"));Assert.assertFalse(bytes.contains("ST PRIVATE NOTE"));Assert.assertFalse(bytes.contains("drunk"));
        JSONObject game=new JSONObject(bytes);Assert.assertEquals("fortuneteller",game.getJSONArray("players").getJSONObject(0).getJSONObject("suspectedRole").getString("id"));
        h.finish();
    }
}
