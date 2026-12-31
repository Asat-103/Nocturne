package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Rect;
import org.junit.Test;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class AdaptiveTransient12Spec {
    @Test public void screenSpecificGeometry(){
        AdaptiveWindow tablet=AdaptiveWindow.geometry(1920,1200,2f,null,true,true);
        assertEquals(1536,AdaptiveTransient.width(tablet,"Setup"));
        assertEquals(1360,AdaptiveTransient.width(tablet,"Character"));
        assertEquals(880,AdaptiveTransient.width(tablet,"Confirm"));
        assertEquals(1152,AdaptiveTransient.height(tablet));
        assertTrue(AdaptiveTransient.splitSetup(768,600));
        AdaptiveWindow portrait=AdaptiveWindow.geometry(1200,1920,2f,null,true,true);
        assertEquals(1136,AdaptiveTransient.width(portrait,"Setup"));
        assertFalse(AdaptiveTransient.splitSetup(568,960));
        AdaptiveWindow phone=AdaptiveWindow.geometry(360,800,1f,null,true,true);
        assertFalse(AdaptiveTransient.floating(phone));
        assertEquals(-1,AdaptiveTransient.width(phone,"Setup"));
        assertFalse(AdaptiveTransient.splitSetup(360,800));
        AdaptiveWindow shortLandscape=AdaptiveWindow.geometry(840,360,1f,null,true,true);
        assertEquals(360,AdaptiveTransient.height(shortLandscape));
        assertFalse(AdaptiveTransient.splitSetup(768,360));
        int[] dense=AdaptiveTransient.drawGrid(804,600,20);
        assertTrue(dense[0]>=5 && dense[1]>=100);
    }
    @Test public void hingeSafeContent(){
        AdaptiveWindow fold=AdaptiveWindow.geometry(1800,1400,2f,new Rect(880,0,920,1400),true,true);
        Rect pane=AdaptiveTransient.pane(fold);
        assertEquals(new Rect(0,0,880,1400),pane);
        assertEquals(816,AdaptiveTransient.width(fold,"Setup"));
        assertFalse(Rect.intersects(pane,new Rect(880,0,920,1400)));
        AdaptiveWindow tabletop=AdaptiveWindow.geometry(1600,2000,2f,new Rect(0,1080,1600,1120),true,false);
        assertEquals(new Rect(0,0,1600,1080),AdaptiveTransient.pane(tabletop));
        assertEquals(1032,AdaptiveTransient.height(tabletop));
    }
}
