package com.pocketgrimoire.v2.nativeapp;

import android.app.Dialog;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SharePanelVisual {
    private void idle(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    private MainActivity launch(String theme,int scale){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))
            c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.theme=theme;a.data.uiScale=scale;a.data.reduceMotion=true;a.data.pdfOutput="digital";a.data.pdfTheme="light";a.data.pdfStyle="simple";a.applyTheme();a.data.resetGame();a.showHome();idle(300);layout(a,null);return a;
    }
    private View layout(MainActivity a,Dialog d){
        View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
        int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        if(d!=null){WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle(40);return v;
    }
    private View surface(MainActivity a){return layout(a,a.sheet!=null&&a.sheet.isShowing()?a.sheet:null);}
    private View byDesc(View v,String s){
        if(v.isShown()&&v.getContentDescription()!=null&&(s.contentEquals(v.getContentDescription())||(s+", selected").contentEquals(v.getContentDescription())))return v;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View hit=byDesc(g.getChildAt(i),s);if(hit!=null)return hit;}return null;
    }
    private View byTag(View v,String s){View hit=v.findViewWithTag(s);Assert.assertNotNull(s,hit);return hit;}
    private void visible(View v){Rect r=new Rect();Assert.assertTrue("Visible "+v.getTag(),v.getGlobalVisibleRect(r));Assert.assertEquals("No bottom clip "+v.getTag(),v.getHeight(),r.height());Assert.assertEquals("No side clip "+v.getTag(),v.getWidth(),r.width());}
    private String value(View root,String name){
        TextView v=(TextView)byTag(root,"share-pdf-value-"+name);
        return v.getText().toString().replaceFirst("^[\\uFFFC\\s\\u2009]+","");
    }
    private void values(View root,String output,String theme,String style){Assert.assertEquals(output,value(root,"output"));Assert.assertEquals(theme,value(root,"theme"));Assert.assertEquals(style,value(root,"style"));}
    private void snap(MainActivity a,String name)throws Exception{
        View v=surface(a);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        File out=new File(System.getProperty("probe.output","out/share-shots"));out.mkdirs();
        try(FileOutputStream os=new FileOutputStream(new File(out,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,os);}b.recycle();
    }
    private void footer(MainActivity a,View root){
        View strip=byTag(root,"share-action-strip"),copy=byTag(strip,"share-copy-json"),json=byTag(strip,"share-json-action"),pdf=byTag(strip,"share-pdf-action");
        for(View action:new View[]{copy,json,pdf}){Assert.assertTrue(action.isClickable());visible(action);Assert.assertTrue("48dp touch target "+action.getTag(),action.getWidth()>=a.touchSize()&&action.getHeight()>=a.touchSize());}
        Assert.assertEquals("Equal compact JSON controls",copy.getWidth(),json.getWidth());Assert.assertTrue("Large primary share",pdf.getWidth()>copy.getWidth());
        View group=byTag(strip,"share-json-group"),divider=byTag(group,"share-json-divider");
        Assert.assertSame(group,copy.getParent());Assert.assertSame(group,json.getParent());
        Assert.assertSame(group,divider.getParent());Assert.assertTrue(divider.getWidth()>0&&divider.getHeight()>0);
        for(View action:new View[]{copy,json})Assert.assertTrue(((TextView)action).getCompoundDrawables()[1].getIntrinsicWidth()<=a.dp(15f));
    }
    private void bringIntoView(MainActivity a,View v){Rect local=new Rect();v.getDrawingRect(local);v.requestRectangleOnScreen(local,true);idle(120);surface(a);Rect exposed=new Rect();Assert.assertTrue("Reachable: "+v.getContentDescription(),v.getGlobalVisibleRect(exposed));}
    private void clickDesc(MainActivity a,String desc){View v=byDesc(surface(a),desc);Assert.assertNotNull(desc,v);bringIntoView(a,v);v.performClick();idle(280);}
    private void flow(String theme,int scale,String name)throws Exception{
        MainActivity a=launch(theme,scale);a.showBoard();layout(a,null);Assert.assertNotNull(a.emptyBoardAction);a.emptyBoardAction.performClick();
        View tray=byTag(surface(a),"setup-public-actions");byTag(tray,"setup-public-share").performClick();idle(250);
        View root=surface(a);View summary=byTag(root,"share-pdf-summary");Assert.assertNotNull(summary);Assert.assertEquals(View.GONE,byTag(root,"share-pdf-options").getVisibility());
        values(root,"Digital","Light","Simple");footer(a,root);bringIntoView(a,byTag(root,"share-preview"));visible(byTag(root,"share-preview"));visible(byTag(root,"share-script-tool"));snap(a,name+"-collapsed");
        byTag(root,"share-copy-json").performClick();idle(120);
        ClipboardManager clipboard=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);Assert.assertNotNull(clipboard.getPrimaryClip());
        String exported=clipboard.getPrimaryClip().getItemAt(0).getText().toString();Assert.assertEquals(ScriptTools.exportScript(a.data.publicScript).toString(),exported);
        byTag(surface(a),"share-json-action").performClick();idle(120);
        Intent chosen=Shadows.shadowOf(a).getNextStartedActivity();Assert.assertNotNull("JSON chooser",chosen);Assert.assertEquals(Intent.ACTION_CHOOSER,chosen.getAction());
        Intent send=chosen.getParcelableExtra(Intent.EXTRA_INTENT);Assert.assertNotNull(send);Assert.assertEquals(Intent.ACTION_SEND,send.getAction());Assert.assertEquals("application/json",send.getType());
        Uri uri=send.getParcelableExtra(Intent.EXTRA_STREAM);Assert.assertNotNull(uri);Assert.assertEquals(ShareProvider.AUTHORITY,uri.getAuthority());
        Assert.assertTrue((send.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);File shared=new File(new File(new File(a.getCacheDir(),"script_share"),uri.getPathSegments().get(0)),uri.getPathSegments().get(1));Assert.assertEquals(exported,new String(java.nio.file.Files.readAllBytes(shared.toPath()),java.nio.charset.StandardCharsets.UTF_8));

        byTag(surface(a),"share-script-tool").performClick();idle(80);Intent tool=Shadows.shadowOf(a).getNextStartedActivity();Assert.assertNotNull(tool);Assert.assertEquals(Intent.ACTION_VIEW,tool.getAction());Assert.assertEquals("https://script.bloodontheclocktower.com/",tool.getDataString());

        summary.performClick();idle(250);root=surface(a);Assert.assertEquals(View.VISIBLE,byTag(root,"share-pdf-options").getVisibility());footer(a,root);
        clickDesc(a,"PDF theme Dark");values(surface(a),"Digital","Dark","Simple");
        clickDesc(a,"PDF output Print");values(surface(a),"Print","Light","Simple");Assert.assertNull("Print hides theme choices",byDesc(surface(a),"PDF theme Dark"));
        clickDesc(a,"PDF style Fancy");values(surface(a),"Print","Light","Fancy");footer(a,surface(a));snap(a,name+"-print");
        clickDesc(a,"PDF output Digital");values(surface(a),"Digital","Dark","Fancy");Assert.assertNotNull(byDesc(surface(a),"PDF theme Dark"));footer(a,surface(a));
        clickDesc(a,"Export Format PNG");
        Assert.assertNotNull(byDesc(surface(a),"PNG output Digital"));Assert.assertNotNull(byDesc(surface(a),"PNG theme Dark"));Assert.assertNotNull(byDesc(surface(a),"PNG style Fancy"));
        Assert.assertEquals("Share PNG",byTag(surface(a),"share-pdf-action").getContentDescription());Assert.assertEquals("Preview PNG",byTag(surface(a),"share-preview").getContentDescription());
        values(surface(a),"Digital","Dark","Fancy");
        clickDesc(a,"Export Format PDF");Assert.assertEquals("Share PDF",byTag(surface(a),"share-pdf-action").getContentDescription());
        Assert.assertNotNull(byDesc(surface(a),"PDF output Digital"));
        snap(a,name+"-expanded");
        bringIntoView(a,summary);summary.performClick();idle(250);values(surface(a),"Digital","Dark","Fancy");footer(a,surface(a));
        byTag(surface(a),"share-preview").performClick();idle(250);Dialog preview=ShadowDialog.getLatestDialog();Assert.assertNotNull(preview);Assert.assertTrue(preview.isShowing());Assert.assertNotSame(a.sheet,preview);preview.dismiss();idle(200);
        values(surface(a),"Digital","Dark","Fancy");footer(a,surface(a));
        // Choices are per-export and must never modify defaults.
        Assert.assertEquals("digital",a.data.pdfOutput);Assert.assertEquals("light",a.data.pdfTheme);Assert.assertEquals("simple",a.data.pdfStyle);
        a.dismissUserSheet();idle(300);Assert.assertSame(tray,byTag(surface(a),"setup-public-actions"));a.closeSheet();a.finish();
        System.out.println("Share flow passed "+name);
    }
    @Test public void phoneDark()throws Exception{flow("dark",100,"phone-dark");}
    @Test @Config(sdk=34,qualifiers="w320dp-h640dp-mdpi") public void smallLight()throws Exception{flow("light",125,"small-light");}
    @Test @Config(sdk=34,qualifiers="w640dp-h360dp-land-mdpi") public void landscape()throws Exception{flow("dark",140,"landscape");}
    @Test @Config(sdk=34,qualifiers="w800dp-h1200dp-mdpi") public void tablet()throws Exception{flow("midnight",100,"tablet");}

    private void scrollbar(String theme)throws Exception{
        MainActivity a=launch(theme,100);
        final ScrollView[] holder={null};final LinearLayout[] rows={null};
        a.openBottom("Scrollbar test",380,l->{LinearLayout body=a.vertical();rows[0]=body;
            for(int i=0;i<24;i++){TextView row=a.pill("Scrollable card "+(i+1),false,()->{});a.add(body,row,-1,48,5);}
            holder[0]=a.scroll(body);l.addView(holder[0],new LinearLayout.LayoutParams(-1,0,1));});
        View root=surface(a);ScrollView s=holder[0];Assert.assertNotNull(s);
        Assert.assertEquals(0,PanelScrollbars.gutterPx(s));Assert.assertFalse(s.isVerticalScrollBarEnabled());Assert.assertFalse(s.isHorizontalScrollBarEnabled());
        Assert.assertEquals("No scrollbar gutter",0,s.getPaddingEnd());
        Assert.assertEquals("Cards use full viewport width",s.getWidth(),rows[0].getWidth());
        int padding=s.getPaddingEnd();PanelScrollbars.applyTree(root);surface(a);Assert.assertEquals("No gutter added",padding,s.getPaddingEnd());
        s.scrollTo(0,a.dp(210));idle(120);Assert.assertTrue(s.getScrollY()>0);snap(a,"scrollbar-"+theme);
        a.closeSheet();a.finish();
    }
    @Test public void scrollbars()throws Exception{scrollbar("dark");scrollbar("light");scrollbar("midnight");}
}
