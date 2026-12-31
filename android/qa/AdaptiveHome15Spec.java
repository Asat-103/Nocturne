package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Rect;
import android.view.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w960dp-h600dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class AdaptiveHome15Spec extends AdaptiveHome12Spec {
    private void assertCentered(MainActivity a, boolean allVisible){
        View root=layout(a),rail=tagged(root,"home-nav-tabs");
        AdaptiveWindow w=AdaptiveWindow.of(a);
        java.util.List<Integer> order=a.visibleHomeRoutes();
        Rect first=null,previous=null,last=null;
        for(int id:order){
            View route=tagged(rail,"route-"+id);Rect box=bounds(route);
            Assert.assertTrue("48dp+ route touch target "+id,route.getHeight()>=Math.round(48*w.density)&&route.getWidth()>=Math.round(48*w.density));
            if(first==null)first=box;
            if(previous!=null)Assert.assertEquals("consistent compact 4dp route gap",HomeNavigationUi.railGapPx(w),box.top-previous.bottom);
            previous=last=box;
        }
        if(allVisible){
            Assert.assertTrue(bounds(rail).contains(first));Assert.assertTrue(bounds(rail).contains(last));
            Assert.assertEquals("route group center equals rail center",bounds(rail).centerY(),(first.top+last.bottom)/2,Math.round(2*w.density));
            Rect screen=bounds(a.root);
            Assert.assertEquals("computed last-cell anchor for board round trip",screen.top+HomeNavigationUi.railLastCenterPx(w,order.size()),last.centerY(),Math.round(2*w.density));
        }
    }
    @Test public void centeredShortTabletRailAndExtraWikiRoute()throws Exception{
        MainActivity a=launch();assertCentered(a,true);
        a.data.hiddenHomeTabs.remove("7");a.showHome();assertCentered(a,true);snap(a,"alpha15-home-centered-six");
    }
    @Test @Config(qualifiers="w1280dp-h800dp-land-mdpi")public void largeTabletCenteredRailAndFourBalancedStarterTiles()throws Exception{
        MainActivity a=launch();assertCentered(a,true);
        HomeScriptGrid grid=(HomeScriptGrid)tagged(layout(a),"home-script-grid");
        Assert.assertEquals(4,grid.columns);Assert.assertEquals(4,grid.order.size());
        for(int i=0;i<grid.getChildCount();i++)Assert.assertTrue("square-ish large tablet artwork",Math.abs(grid.getChildAt(i).getWidth()-grid.getChildAt(i).getHeight())<=a.dp(24));
        snap(a,"alpha15-home-large");
    }
    @Test @Config(qualifiers="w720dp-h390dp-land-mdpi")public void shortLandscapeRailRetainsFullTouchTargets()throws Exception{
        MainActivity a=launch();assertCentered(a,true);snap(a,"alpha15-home-short");
    }
}
