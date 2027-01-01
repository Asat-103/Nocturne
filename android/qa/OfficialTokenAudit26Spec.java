package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class OfficialTokenAudit26Spec {
    @Test public void savedScriptThumbnailIsReadableBeforeWorkerCompletes() {
        Context c=RuntimeEnvironment.getApplication();
        AsyncCatalogueLogo logo=new AsyncCatalogueLogo(c,"Trouble Brewing",false,false,true,0);
        logo.useReadablePlaceholder();
        logo.measure(View.MeasureSpec.makeMeasureSpec(100,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(80,View.MeasureSpec.EXACTLY));
        logo.layout(0,0,100,80);
        Assert.assertFalse("Unattached worker has not provided a raster",logo.hasRaster());
        Bitmap b=Bitmap.createBitmap(100,80,Bitmap.Config.ARGB_8888);logo.draw(new Canvas(b));
        int ink=0,clear=0;for(int y=0;y<80;y++)for(int x=0;x<100;x++){if(Color.alpha(b.getPixel(x,y))>40)ink++;else clear++;}
        Assert.assertTrue("Title ink must be visible while artwork is pending",ink>20);
        Assert.assertTrue("Do not fill the saved script thumbnail with a blank skeleton",clear>4000);
        b.recycle();
    }
    @Test public void allBundledRolesHaveVisibleNativeTokenArtwork() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        GrimoireData d=new GrimoireData(c);
        List<GrimoireData.Role> roles=new ArrayList<>(d.official.values());
        Assert.assertEquals(181,roles.size());
        roles.sort(Comparator.comparing((GrimoireData.Role r)->r.team).thenComparing(r->r.name));
        int side=164,cell=182,columns=8,rows=6,batch=columns*rows,rendered=0;
        Paint label=new Paint(Paint.ANTI_ALIAS_FLAG);label.setColor(Color.WHITE);label.setTextSize(12);label.setTextAlign(Paint.Align.CENTER);
        for(int first=0;first<roles.size();first+=batch){
            Bitmap montage=Bitmap.createBitmap(cell*columns,cell*rows,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(montage);canvas.drawColor(0xff211a2a);
            for(int i=first;i<Math.min(first+batch,roles.size());i++){
                GrimoireData.Role role=roles.get(i);
                String align=role.team.equals("traveller")?"neutral":role.evil()?"evil":"good";
                Bitmap art=d.roleArtAt(role,align,side);
                Assert.assertNotNull(role.name+" art",art);
                Assert.assertTrue(role.name+" decoded art",art.getWidth()>8&&art.getHeight()>8);
                boolean visible=false;
                for(int y=0;y<art.getHeight()&&!visible;y+=Math.max(1,art.getHeight()/40))
                    for(int x=0;x<art.getWidth()&&!visible;x+=Math.max(1,art.getWidth()/40))
                        visible=Color.alpha(art.getPixel(x,y))>32;
                Assert.assertTrue(role.name+" transparent placeholder",visible);
                GrimoireBoard.TokenView token=new GrimoireBoard.TokenView(c,d,role,align,false,false,-1);
                token.measure(View.MeasureSpec.makeMeasureSpec(side,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(side,View.MeasureSpec.EXACTLY));
                token.layout(0,0,side,side);
                int x=(i-first)%columns*cell,y=(i-first)/columns*cell;
                canvas.save();canvas.translate(x+(cell-side)/2f,y);token.draw(canvas);canvas.restore();
                canvas.drawText(role.name,x+cell/2f,y+side+12,label);
                rendered++;
            }
            File dest=new File(System.getProperty("probe.output"),"official-token-audit-"+(first/batch+1)+".png");
            try(FileOutputStream out=new FileOutputStream(dest)){montage.compress(Bitmap.CompressFormat.PNG,100,out);}
            montage.recycle();
        }
        Assert.assertEquals(181,rendered);
        System.out.println("All "+rendered+" official native token faces rendered; bundled art decoded and nontransparent.");
    }
}
