package com.pocketgrimoire.v2.nativeapp;
import android.app.*;import android.content.*;import android.os.*;import android.view.*;import android.widget.*;
import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;
import java.time.Duration;

/** Exercise the mounted native catalogue routes, not mock view models. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class BetaCatalogueSpec {
    private final HomebrewBrowseKotlinSpec harness=new HomebrewBrowseKotlinSpec();
    private void frames(MainActivity a){for(int i=0;i<6;i++)harness.layout(a);}
    private View find(MainActivity a,String description){View v=harness.desc(harness.layout(a),description);Assert.assertNotNull(description,v);return v;}
    private int logos(View v){
        int n=v instanceof AsyncCatalogueLogo?1:0;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)n+=logos(g.getChildAt(i));
        return n;
    }
    @Test public void homebrewViewParityAndCloseReturnsToDirectory()throws Exception{
        MainActivity a=harness.launch();
        a.data.reduceMotion=false;
        HomebrewBrowseUi.Session s=new HomebrewBrowseUi.Session();
        s.rows=harness.cards(HomebrewBrowseIndex.Kind.SCRIPTS);
        HomebrewBrowseUi.SCRIPTS.put(a,s);
        a.data.exploreView=0;a.currentHomeTab=1;a.scriptsSaved=false;a.scriptsHomebrew=true;a.showHome();frames(a);
        View first=find(a,"Open Fixture 00");View second=find(a,"Open Fixture 02");
        Assert.assertSame("Grid cards share a row",first.getParent(),second.getParent());
        find(a,"Script view: Two-column cards").performClick();frames(a);
        Assert.assertEquals(1,a.data.exploreView);first=find(a,"Open Fixture 00");
        Assert.assertEquals(LinearLayout.HORIZONTAL,((LinearLayout)first).getOrientation());
        find(a,"Script view: Horizontal rows").performClick();frames(a);
        Assert.assertEquals(2,a.data.exploreView);first=find(a,"Open Fixture 00");
        Assert.assertEquals(LinearLayout.VERTICAL,((LinearLayout)first).getOrientation());
        JSONArray script=new JSONArray(a.data.publicScript.toString());
        script.getJSONObject(0).put("name","Fixture 00");
        s.selectedSource=s.rows.get(0).page;s.selectedScript=script;
        first.performClick();frames(a);
        Assert.assertNotNull("Script detail",a.activePage);
        Assert.assertEquals("Script",a.activePage.caption);
        Assert.assertTrue("Loading sheet cannot remain in history",a.sheetHistory.isEmpty());
        a.dismissUserSheet();frames(a);
        Assert.assertNull("Close returns to directory",a.activePage);
        find(a,"Open Fixture 00");
    }
    @Test public void savedDensitiesRemainListAndPersist()throws Exception{
        MainActivity a=harness.launch();a.getSharedPreferences("nocturne_catalogue_views",0).edit().clear().commit();
        a.currentHomeTab=1;a.scriptsSaved=true;a.showHome();frames(a);
        View card=find(a,"Open Trouble Brewing");int standard=card.getHeight();
        Assert.assertEquals(1,logos(card));find(a,"Saved script view: Standard list").performClick();frames(a);
        card=find(a,"Open Trouble Brewing");int large=card.getHeight();Assert.assertTrue(large>standard);
        find(a,"Saved script view: Large list").performClick();frames(a);
        card=find(a,"Open Trouble Brewing");Assert.assertTrue(card.getHeight()<standard);Assert.assertEquals(0,logos(card));
        Assert.assertEquals(LinearLayout.HORIZONTAL,((LinearLayout)card).getOrientation());
        a.showHome();frames(a);find(a,"Saved script view: Compact list");Assert.assertEquals(0,logos(find(a,"Open Trouble Brewing")));
    }
    @Test public void glossaryViewAtGroupedTopKeepsHeader(){
        MainActivity a=harness.launch();a.data.reduceMotion=false;a.currentHomeTab=6;a.showHome();frames(a);
        CharactersUi ui=a.glossaryPage;ui.state.glossary.grouping=0;ui.renderMode();frames(a);
        GlossaryVirtualList list=(GlossaryVirtualList)harness.type(harness.layout(a),GlossaryVirtualList.class);
        Assert.assertNotNull(list);Assert.assertEquals(0,list.getFirstVisiblePosition());
        float fraction=ui.headerFraction;int top=list.getChildAt(0).getTop();
        find(a,"Character view:").performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(220));
        Dialog popup=org.robolectric.shadows.ShadowDialog.getLatestDialog();
        Assert.assertTrue(popup.isShowing());
        View option=harness.desc(popup.getWindow().getDecorView(),"Two Columns");
        Assert.assertNotNull(option);option.performClick();frames(a);popup.dismiss();frames(a);
        Assert.assertEquals(0,list.getFirstVisiblePosition());
        Assert.assertEquals(top,list.getChildAt(0).getTop());
        Assert.assertEquals(fraction,ui.headerFraction,.015f);
        // Both controls use the same view refresh; switching info is a real
        // mounted height change, which used to scroll past the group heading.
        View info=harness.desc(harness.layout(a),"Show character abilities");if(info==null)info=find(a,"Hide character abilities");
        for(int i=0;i<3;i++){
            info.performClick();frames(a);
            Assert.assertEquals(0,list.getFirstVisiblePosition());
            Assert.assertEquals(top,list.getChildAt(0).getTop());
            Assert.assertEquals(fraction,ui.headerFraction,.015f);
        }
    }

    private void offline(MainActivity a){
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)a.getSystemService(Context.CONNECTIVITY_SERVICE);
        Shadows.shadowOf(cm).setActiveNetworkInfo(null);
        Assert.assertTrue(ScriptTools.definitelyOffline(a));
    }
    private View assertOfflineLayout(MainActivity a,String saved){
        frames(a);
        View root=harness.layout(a);
        View viewport=harness.tag(root,"catalogue-offline");
        View content=harness.tag(root,"catalogue-offline-content");
        Assert.assertNotNull("Shared offline surface",viewport);Assert.assertNotNull(content);
        android.graphics.Rect outer=new android.graphics.Rect(),inner=new android.graphics.Rect();
        Assert.assertTrue(viewport.getGlobalVisibleRect(outer));
        Assert.assertTrue(content.getGlobalVisibleRect(inner));
        Assert.assertEquals("Vertically centered in available catalogue area",outer.centerY(),inner.centerY(),3);
        Assert.assertEquals("Horizontally centered in pane",outer.centerX(),inner.centerX(),3);
        View retry=harness.text(content,"Retry"),open=harness.text(content,saved);
        Assert.assertNotNull(retry);Assert.assertNotNull(open);
        Assert.assertEquals("Identical action widths",retry.getWidth(),open.getWidth());
        Assert.assertTrue(retry.getWidth()>0);
        for(View v:new View[]{retry,open}){
            TextView t=(TextView)v;
            Assert.assertTrue(t.getHeight()>=ScriptTools.touch(a));
            Assert.assertNotNull(t.getLayout());
            for(int line=0;line<t.getLayout().getLineCount();line++)
                Assert.assertEquals("Full action label",0,t.getLayout().getEllipsisCount(line));
        }
        return open;
    }
    private void checkOfflineRoutes(){
        MainActivity a=harness.launch();offline(a);
        // A fresh offline Scripts tab defaults to its durable library.
        a.navigateHomeTab(1);frames(a);Assert.assertTrue(a.scriptsSaved);
        a.scriptsSaved=false;a.scriptsHomebrew=false;a.showHome();
        assertOfflineLayout(a,"Open Saved Scripts").performClick();frames(a);Assert.assertTrue(a.scriptsSaved);
        HomebrewBrowseUi.SCRIPTS.remove(a);
        a.scriptsSaved=false;a.scriptsHomebrew=true;a.showHome();
        assertOfflineLayout(a,"Open Saved Scripts").performClick();frames(a);
        Assert.assertTrue(a.scriptsSaved);Assert.assertFalse(a.scriptsHomebrew);
        a.currentHomeTab=6;a.showHome();frames(a);
        CharactersUi ui=a.glossaryPage;
        ui.state.tab=1;ui.state.homebrewTab=0;ui.state.discovery.directory=null;ui.renderMode();
        assertOfflineLayout(a,"Open Saved Characters").performClick();frames(a);
        Assert.assertEquals(2,ui.state.homebrewTab);
        ui.state.homebrewTab=1;ui.state.collections.rows=null;ui.renderMode();
        assertOfflineLayout(a,"Open Saved Characters").performClick();frames(a);
        Assert.assertEquals(2,ui.state.homebrewTab);
    }
    @Test public void offlineRoutesShareCenteredActions(){checkOfflineRoutes();}
    @Test @Config(qualifiers="w960dp-h600dp-land-mdpi") public void tabletOfflineRoutesShareCenteredActions(){checkOfflineRoutes();}

    private int glyphFingerprint(View v){
        CharSequence s=((TextView)v).getText();
        Assert.assertTrue(s instanceof android.text.Spanned);
        android.text.style.ImageSpan[] images=((android.text.Spanned)s).getSpans(0,s.length(),android.text.style.ImageSpan.class);
        Assert.assertEquals("A real mounted vector, not a missing icon",1,images.length);
        android.graphics.drawable.Drawable d=images[0].getDrawable();
        android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(d.getBounds().width(),d.getBounds().height(),android.graphics.Bitmap.Config.ARGB_8888);
        d.draw(new android.graphics.Canvas(b));
        int[] pixels=new int[b.getWidth()*b.getHeight()];b.getPixels(pixels,0,b.getWidth(),0,0,b.getWidth(),b.getHeight());b.recycle();
        return java.util.Arrays.hashCode(pixels);
    }
    @Test public void compactSavedHasReadableColorAndEveryDensityARealGlyph(){
        MainActivity a=harness.launch();a.getSharedPreferences("nocturne_catalogue_views",0).edit().putInt("saved_density",1).commit();
        a.currentHomeTab=1;a.scriptsSaved=true;a.showHome();frames(a);
        View card=find(a,"Open Trouble Brewing");
        View share=harness.desc(card,"Share Trouble Brewing"),save=harness.desc(card,"Unsave script");
        Assert.assertNotNull(share);Assert.assertNotNull(save);
        Assert.assertTrue("Share and bookmark controls have a visible gap",save.getLeft()>share.getRight());
        View standard=find(a,"Saved script view: Standard list");int icon1=glyphFingerprint(standard);
        standard.performClick();frames(a);View large=find(a,"Saved script view: Large list");int icon2=glyphFingerprint(large);
        large.performClick();frames(a);View compact=find(a,"Saved script view: Compact list");int icon3=glyphFingerprint(compact);
        Assert.assertNotEquals(icon1,icon2);Assert.assertNotEquals(icon1,icon3);Assert.assertNotEquals(icon2,icon3);
        TextView title=(TextView)harness.text(find(a,"Open Trouble Brewing"),"Trouble Brewing");
        Assert.assertNotNull(title);Assert.assertNotEquals(MainActivity.TEXT,title.getCurrentTextColor());
        Assert.assertTrue(ScriptIdentity.contrast(title.getCurrentTextColor(),MainActivity.SURFACE)>=4.8);
        for(int surface:new int[]{0xff191321,0xff000000,0xffece3d1}){
            int foreground=surface==0xffece3d1?0xff291f29:0xfff7f0fa;
            for(String name:new String[]{"Trouble Brewing","Bad Moon Rising","Sects & Violets","Sea of Blood","Fixture"}){
                int ink=SavedScriptsController.compactInk(name,surface,foreground);
                Assert.assertTrue("Readable on dark, AMOLED and light palettes",ScriptIdentity.contrast(ink,surface)>=4.8);
            }
        }
    }
}
