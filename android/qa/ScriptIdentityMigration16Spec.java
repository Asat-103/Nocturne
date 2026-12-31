package com.pocketgrimoire.v2.nativeapp;
import android.graphics.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.util.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;

/** Native optical-render migration parity: compare per-title pixel hashes across
 * compact/header and card geometries, both themes, no shimmer or network. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScriptIdentityMigration16Spec {
    @Test public void exactLogoPixels() throws Exception {
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.expressiveLogo=true;a.data.skullArtwork=true;a.data.reduceMotion=true;
        List<String> hashes=new ArrayList<>();
        for(String title:List.of("Trouble Brewing","Bad Moon Rising","Sects & Violets",
            "Everyone Can Play","Sea of Blood","All Hands on Deck","Social Strings v2.2")) {
            for(int[] dims:new int[][]{{110,110},{320,200},{580,82}}) {
                for(boolean light:new boolean[]{false,true}){
                    boolean header=dims[0]>dims[1]*4;
                    ScriptIdentity.LogoSpec spec=new ScriptIdentity.LogoSpec(a,title,header,header,0);
                    Bitmap raster=Bitmap.createBitmap(dims[0],dims[1],Bitmap.Config.ARGB_8888);
                    new ScriptIdentity.Renderer(a,spec).draw(new Canvas(raster),dims[0],dims[1],light);
                    int[] p=new int[dims[0]*dims[1]];raster.getPixels(p,0,dims[0],0,0,dims[0],dims[1]);
                    ByteBuffer bytes=ByteBuffer.allocate(4*p.length);
                    int opaque=0;for(int c:p){bytes.putInt(c);if(Color.alpha(c)>0)opaque++;}
                    Assert.assertTrue(title,opaque>25);
                    hashes.add(title+" "+dims[0]+"x"+dims[1]+" "+light+" "+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.array())));
                    raster.recycle();
                }
            }
        }
        Assert.assertEquals(42,hashes.size());
        File out=new File(System.getProperty("probe.output"),"script-identity-pixel-sha256.txt");
        try(PrintWriter p=new PrintWriter(out,StandardCharsets.UTF_8)){for(String row:hashes)p.println(row);}
        a.finish();
    }
}
