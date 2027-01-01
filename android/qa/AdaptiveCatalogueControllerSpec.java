package com.pocketgrimoire.v2.nativeapp;
import android.app.*;import android.content.*;import android.graphics.*;import android.graphics.drawable.*;import android.os.*;import android.view.*;import android.widget.*;
import java.time.Duration;import java.util.concurrent.atomic.AtomicInteger;import java.io.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class AdaptiveCatalogueControllerSpec {
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(80));}
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();for(String key:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"})c.getSharedPreferences(key,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.homebrewDiscovery=true;a.data.reduceMotion=true;a.currentHomeTab=6;a.showHome();layout(a);return a;
    }
    View layout(MainActivity a){View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();idle();return v;}
    void snap(MainActivity a,String stem)throws Exception{View v=layout(a);Bitmap bitmap=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(bitmap));File out=new File(System.getProperty("probe.output"));out.mkdirs();try(FileOutputStream s=new FileOutputStream(new File(out,stem+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,s);}bitmap.recycle();}
    @Test public void compactTicketReflowCannotClearNewSelection(){
        MainActivity a=launch();Assert.assertNull(a.glossaryPage.pane);Assert.assertNull(AdaptiveCataloguePane.active(a));
        Bundle b=new Bundle(),keys=new Bundle();keys.putString("fixture:compact","role:imp");b.putBundle("nocturne.catalogue.selection",keys);AdaptiveCataloguePane.restoreState(a,b);
        View host=a.glossaryPage.root;AtomicInteger opens=new AtomicInteger();
        AdaptiveCataloguePane.restoreCompact(a,host,"fixture:compact","role:imp",opens::incrementAndGet);idle();long first=AdaptiveCataloguePane.compactTicket(a,"fixture:compact","role:imp");Assert.assertTrue(first>0);
        AdaptiveCataloguePane.restoreCompact(a,host,"fixture:compact","role:imp",opens::incrementAndGet);idle();Assert.assertEquals(1,opens.get());
        AdaptiveCataloguePane.beginReflow(a);AdaptiveCataloguePane.restoreCompact(a,host,"fixture:compact","role:imp",opens::incrementAndGet);idle();long second=AdaptiveCataloguePane.compactTicket(a,"fixture:compact","role:imp");Assert.assertTrue(second>first);Assert.assertEquals(2,opens.get());
        AdaptiveCataloguePane.closeCompact(a,"fixture:compact","role:imp",first);Assert.assertEquals("role:imp",AdaptiveCataloguePane.remembered(a,"fixture:compact"));
        AdaptiveCataloguePane.closeCompact(a,"fixture:compact","role:imp",second);Assert.assertEquals("",AdaptiveCataloguePane.remembered(a,"fixture:compact"));
        View notMeasured=new View(a);AdaptiveCataloguePane.hint(notMeasured,321);Assert.assertEquals(321,AdaptiveCataloguePane.width(notMeasured,a,99));
    }
    @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void wideSemanticSelectionAndRecycledCardForeground()throws Exception{
        MainActivity a=launch();AdaptiveCataloguePane p=a.glossaryPage.pane;Assert.assertNotNull(p);Assert.assertSame(p,AdaptiveCataloguePane.active(a));Assert.assertTrue(p.listWidth>=a.dp(276));Assert.assertTrue(p.detailWidth>=a.dp(340));Assert.assertSame(p,AdaptiveCataloguePane.of(p.list));
        View recycled=new View(a);Drawable original=new ColorDrawable(Color.MAGENTA);recycled.setForeground(original);
        p.register("role:a","",recycled);p.select("role:a");Assert.assertTrue(recycled.isSelected());Assert.assertNotSame(original,recycled.getForeground());
        p.register("role:b","",recycled);Assert.assertFalse(recycled.isSelected());Assert.assertSame(original,recycled.getForeground());
        p.page("role:b","Fixture detail",body->{TextView child=a.text("Selected fixture content",15,MainActivity.TEXT,false);body.addView(child);Assert.assertTrue(p.contains(child));});
        Assert.assertEquals("role:b",p.selected());Assert.assertTrue(recycled.isSelected());snap(a,"wide-pane");
        Bundle out=new Bundle();AdaptiveCataloguePane.saveState(a,out);Assert.assertEquals("role:b",out.getBundle("nocturne.catalogue.selection").getString(p.channel));
        p.clear();Assert.assertFalse(recycled.isSelected());Assert.assertSame(original,recycled.getForeground());
        AdaptiveCataloguePane.restoreState(a,out);AtomicInteger restores=new AtomicInteger();p.restore("role:b",restores::incrementAndGet);idle();Assert.assertEquals(1,restores.get());
    }
    @Test @Config(qualifiers="w1000dp-h800dp-land-mdpi") public void separatingHingeUsesSafePaneWidth()throws Exception{
        MainActivity a=launch();a.adaptiveSeparatingHinge=new Rect(490,0,510,800);a.showHome();layout(a);
        AdaptiveWindow w=AdaptiveWindow.of(a);Assert.assertNotNull(w.separatingHinge());AdaptiveCataloguePane p=a.glossaryPage.pane;Assert.assertNotNull(p);
        int safety=Math.max(4,Math.round(w.density*8)),expected=w.leftPanePx()-w.railWidthPx()-a.dp(14)-safety;
        Assert.assertEquals(expected,p.listWidth);LinearLayout.LayoutParams right=(LinearLayout.LayoutParams)p.detail.getLayoutParams();Assert.assertEquals(w.hingeGapPx()+2*safety,right.leftMargin);snap(a,"hinge-pane");
    }
    private View findDescription(View v,String prefix){if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith(prefix))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View child=findDescription(g.getChildAt(i),prefix);if(child!=null)return child;}return null;}
    @Test public void glossaryControlNeverClipsItsOwnLeftEdge(){
        MainActivity a=launch();a.currentHomeTab=6;a.data.cornerStyle="pill";
        for(int scale:new int[]{75,85,100,125}){a.data.uiScale=scale;a.applyTheme();a.showHome();View root=layout(a);View menu=findDescription(root,"Character view:");Assert.assertNotNull(menu);
            ViewGroup bar=(ViewGroup)menu.getParent();Assert.assertEquals("Chooser width at scale "+scale,CharacterViewer.compactWidth(a),bar.getWidth());Assert.assertTrue("Menu left edge at scale "+scale+": "+menu.getLeft(),menu.getLeft()>=0);Assert.assertTrue("Menu right edge at scale "+scale,menu.getRight()<=bar.getWidth());
            Assert.assertEquals("Shared row gap at scale "+scale,CharacterViewer.controlGap(a),bar.getChildAt(1).getLeft()-menu.getRight());
            Rect visible=new Rect();Assert.assertTrue(menu.getGlobalVisibleRect(visible));Assert.assertEquals(menu.getWidth(),visible.width());
        }a.finish();
    }
    @Test public void popupCentersBelowAnchorAndClampsAtSafeEdges(){
        Assert.assertEquals(360,ExpressiveChoices.centeredX(500,280,new Rect(0,0,1000,700),8));
        Assert.assertEquals(8,ExpressiveChoices.centeredX(40,280,new Rect(0,0,1000,700),8));
        Assert.assertEquals(712,ExpressiveChoices.centeredX(980,280,new Rect(0,0,1000,700),8));
        Assert.assertEquals(520,ExpressiveChoices.centeredX(550,280,new Rect(512,0,1000,700),8));
        MainActivity a=launch();FrameLayout stage=new FrameLayout(a);a.setContentView(stage);
        View anchor=new View(a);FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(a.dp(48),a.dp(48),Gravity.TOP|Gravity.CENTER_HORIZONTAL);params.topMargin=a.dp(80);stage.addView(anchor,params);layout(a);
        ExpressiveChoices.Floating popup=new ExpressiveChoices.Floating(a,anchor,a.dp(180),"Sort");popup.body.addView(a.text("Example",14,MainActivity.TEXT,false));popup.show();idle();
        Rect safe=new Rect();anchor.getWindowVisibleDisplayFrame(safe);int[] location=new int[2];anchor.getLocationOnScreen(location);WindowManager.LayoutParams result=popup.dialog.getWindow().getAttributes();
        Assert.assertEquals(ExpressiveChoices.centeredX(location[0]+anchor.getWidth()/2,result.width,safe,a.dp(6)),result.x);
        Assert.assertTrue("Popup below anchor",result.y>=location[1]+anchor.getHeight());popup.dialog.dismiss();a.finish();
    }
}
