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
}
