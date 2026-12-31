package com.pocketgrimoire.v2.nativeapp;

import android.graphics.*;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;

/** Renders the real script logo generator for the public visual guide. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w960dp-h600dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class LogoShowcaseSpec {
  @Test public void renderTransparentWordmark() throws Exception {
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
    a.data.reduceMotion=true;
    View logo=new NocturneWordmark(a);
    int w=1080,h=440;
    logo.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
    logo.layout(0,0,w,h);
    Bitmap image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
    logo.draw(new Canvas(image));
    org.junit.Assert.assertEquals(0,Color.alpha(image.getPixel(0,0)));
    File out=new File(System.getProperty("probe.output"));out.mkdirs();
    try(FileOutputStream f=new FileOutputStream(new File(out,"nocturne-wordmark.png"))){image.compress(Bitmap.CompressFormat.PNG,100,f);}
    image.recycle();a.finish();
  }

  @Test public void renderShowcase() throws Exception {
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
    String[] titles={"Trouble Brewing","Sects & Violets","Everyone Can Play","Sea of Blood"};
    int size=320, gap=16, cols=4, rows=1, width=cols*size+(cols+1)*gap, height=rows*size+(rows+1)*gap;
    Bitmap sheet=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
    Canvas c=new Canvas(sheet);
    Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xff261d30);
    Paint edge=new Paint(Paint.ANTI_ALIAS_FLAG);edge.setColor(0xff5d465f);edge.setStyle(Paint.Style.STROKE);edge.setStrokeWidth(1.5f);
    for(int i=0;i<titles.length;i++){
      View logo=ScriptIdentity.logoForTheme(a,titles[i],false);
      logo.measure(View.MeasureSpec.makeMeasureSpec(size-28,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(size-28,View.MeasureSpec.EXACTLY));
      logo.layout(0,0,size-28,size-28);
      float x=gap+(i%cols)*(size+gap),y=gap+(i/cols)*(size+gap);
      RectF r=new RectF(x,y,x+size,y+size);c.drawRoundRect(r,20,20,p);c.drawRoundRect(r,20,20,edge);
      c.save();c.translate(x+14,y+14);logo.draw(c);c.restore();
    }
    File out=new File(System.getProperty("probe.output"));out.mkdirs();
    try(FileOutputStream f=new FileOutputStream(new File(out,"script-logo-showcase.png"))){sheet.compress(Bitmap.CompressFormat.PNG,100,f);}
    sheet.recycle();a.finish();
  }

  @Test public void renderTokenAndIconShowcase() throws Exception {
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
    a.data.reduceMotion=true;
    String[] roles={"fortuneteller","soldier","drunk","spy","imp","leviathan"};
    int w=1328,h=450;
    Bitmap sheet=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
    Canvas c=new Canvas(sheet);c.drawColor(0xff15101d);
    Paint plate=new Paint(Paint.ANTI_ALIAS_FLAG);plate.setColor(0xff261d30);
    Paint border=new Paint(Paint.ANTI_ALIAS_FLAG);border.setColor(0xff5d465f);border.setStyle(Paint.Style.STROKE);border.setStrokeWidth(1.5f);
    for(int i=0;i<roles.length;i++){
      GrimoireData.Role role=a.data.official.get(roles[i]);org.junit.Assert.assertNotNull(role);
      View token=new GrimoireBoard.TokenView(a,a.data,role,role.evil()?"evil":"good",false,false,0);
      int side=180;token.measure(View.MeasureSpec.makeMeasureSpec(side,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(side,View.MeasureSpec.EXACTLY));token.layout(0,0,side,side);
      float x=16+i*218;
      RectF r=new RectF(x,16,x+208,224);c.drawRoundRect(r,20,20,plate);c.drawRoundRect(r,20,20,border);
      c.save();c.translate(x+14,30);token.draw(c);c.restore();
    }
    String[] icons={a.homeTabIcon(0),a.homeTabIcon(1),a.homeTabIcon(6),a.homeTabIcon(5),a.homeTabIcon(8),"moon-star","eye","bookmark","plus","settings"};
    Paint gold=new Paint(Paint.ANTI_ALIAS_FLAG);gold.setColor(0xffe5c17b);
    for(int i=0;i<icons.length;i++){
      float x=16+i*131;RectF r=new RectF(x,253,x+117,370);c.drawRoundRect(r,20,20,plate);c.drawRoundRect(r,20,20,border);
      android.graphics.drawable.Drawable icon=IconGlyph.drawable(a,icons[i],0xffe5c17b,52);
      org.junit.Assert.assertNotNull(icons[i],icon);icon.setBounds((int)x+29,282,(int)x+88,341);icon.draw(c);
    }
    Paint label=new Paint(Paint.ANTI_ALIAS_FLAG);label.setColor(0xffd8c5e8);label.setTypeface(Typeface.create("serif",Typeface.NORMAL));label.setTextSize(24);label.setTextAlign(Paint.Align.CENTER);
    c.drawText("Native token faces and interface glyphs",w/2f,421,label);
    File out=new File(System.getProperty("probe.output"));out.mkdirs();
    try(FileOutputStream f=new FileOutputStream(new File(out,"token-icon-showcase.png"))){sheet.compress(Bitmap.CompressFormat.PNG,100,f);}sheet.recycle();a.finish();
  }
  @Test public void renderResponsiveLogo() throws Exception {
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
    Bitmap sheet=Bitmap.createBitmap(1328,340,Bitmap.Config.ARGB_8888);
    Canvas c=new Canvas(sheet);c.drawColor(0xff15101d);
    Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xff261d30);
    Paint edge=new Paint(Paint.ANTI_ALIAS_FLAG);edge.setColor(0xff5d465f);edge.setStyle(Paint.Style.STROKE);edge.setStrokeWidth(1.5f);
    int[] widths={306,430,520};int[] heights={306,228,140};int x=16;
    for(int i=0;i<3;i++){
      int w=widths[i],h=heights[i],y=(340-h)/2;RectF r=new RectF(x,y,x+w,y+h);c.drawRoundRect(r,20,20,p);c.drawRoundRect(r,20,20,edge);
      View logo=i==2?ScriptIdentity.headerLogoForTheme(a,"Social Strings v2.2",false):ScriptIdentity.logoForTheme(a,"Social Strings v2.2",false);
      logo.measure(View.MeasureSpec.makeMeasureSpec(w-24,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h-24,View.MeasureSpec.EXACTLY));logo.layout(0,0,w-24,h-24);
      c.save();c.translate(x+12,y+12);logo.draw(c);c.restore();x+=w+16;
    }
    File out=new File(System.getProperty("probe.output"));out.mkdirs();
    try(FileOutputStream f=new FileOutputStream(new File(out,"responsive-logo-showcase.png"))){sheet.compress(Bitmap.CompressFormat.PNG,100,f);}sheet.recycle();a.finish();
  }
}
