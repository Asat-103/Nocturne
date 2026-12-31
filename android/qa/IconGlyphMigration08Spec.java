package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.widget.TextView;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class IconGlyphMigration08Spec {
 private static final String[] CUSTOM={"arrow-up","arrow-down","arrow-left-right","external-link","chat","heart","heart-check","heart-crack","layers","shield-alert","wifi","tag","move","circle-x","grip-horizontal","sort","sort-by-alpha","trending-up","save","book-stack","grid-dense","grimoire-book"};
 private static int[] draw(Drawable d,int width,int height){
  Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);d.draw(new Canvas(b));int[] pixels=new int[width*height];
  b.getPixels(pixels,0,width,0,0,width,height);b.recycle();return pixels;
 }
 private static void assertImage(Drawable old,Drawable now,int size,String name){
  Assert.assertEquals(name,old==null,now==null);if(old==null)return;
  Assert.assertEquals(old.getIntrinsicWidth(),now.getIntrinsicWidth());Assert.assertEquals(old.getIntrinsicHeight(),now.getIntrinsicHeight());
  Assert.assertEquals(old.getOpacity(),now.getOpacity());
  Assert.assertArrayEquals(name,draw(old,size,size),draw(now,size,size));
 }
 @Test public void exactCustomPathsAndAlpha(){
  int n=0;
  for(String name:CUSTOM)for(int size:new int[]{13,24,49,73})for(int color:new int[]{0xfff1cc77,0xfff4efec,0xa73baa99}){
   Drawable old=LegacyOutlineUiGlyph.create(name,color,size),now=OutlineUiGlyph.create(name,color,size);
   old.setBounds(2,3,size-1,size-3);now.setBounds(2,3,size-1,size-3);
   for(int a:new int[]{255,1,64,127,221}){
    old.setAlpha(a);now.setAlpha(a);
    Assert.assertEquals(old.getAlpha(),now.getAlpha());assertImage(old,now,size,name);n++;
   }
   ColorStateList tint=new ColorStateList(new int[][]{{android.R.attr.state_pressed},{}},new int[]{0xfffef190,0x99555eff});
   old.setTintList(tint);now.setTintList(tint);Assert.assertEquals(old.isStateful(),now.isStateful());
   old.setState(new int[]{android.R.attr.state_pressed});now.setState(new int[]{android.R.attr.state_pressed});assertImage(old,now,size,name);n++;
  }
  Assert.assertEquals(1584,n);
 }
 @Test public void resolvedDrawableAliasesAndInlineText(){
  Context c=RuntimeEnvironment.getApplication();
  String[] aliases={"bookmark-border","shroud","favorite-border","favorite","heart-filled","share","delete","add","close","arrow-back","arrow-upward","arrow-downward","open-in-new","visibility","heart-broken","swap-horiz","gpp-maybe","filter-list","library-books","drag-handle","grip","material:bookmark","material:favorite","material:bookmark_border","check","file-text","book-open","chevron-right","unavailable-fixture",null};
  for(String name:aliases){
   Drawable old=LegacyIconGlyph.drawable(c,name,0xffeac98c,23),now=IconGlyph.drawable(c,name,0xffeac98c,23);
   assertImage(old,now,40,String.valueOf(name));
   for(boolean visible:new boolean[]{true,false}){
    TextView a=new TextView(c),b=new TextView(c);a.setText("  \uFFFC\u2009 Label");b.setText("  \uFFFC\u2009 Label");
    LegacyIconGlyph.apply(a,name,0xff091119,23,visible);IconGlyph.apply(b,name,0xff091119,23,visible);
    Assert.assertEquals(a.getText().toString(),b.getText().toString());Assert.assertEquals(a.getContentDescription(),b.getContentDescription());Assert.assertEquals(a.getGravity(),b.getGravity());
   }
  }
 }
}
