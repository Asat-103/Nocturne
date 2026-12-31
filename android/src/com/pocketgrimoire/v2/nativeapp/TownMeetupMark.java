package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Historical village church etching (Augustin Hirschvogel, 1545), bundled ink-only plate. See
 * assets/historical-ink/SOURCES.txt for source, rights and image preparation. */
final class TownMeetupMark extends View {
 private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 private final Bitmap plate;
 private final RectF target=new RectF();
 TownMeetupMark(Context c,int color){
  super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setWillNotDraw(false);
  Bitmap found=null;
  try {
   if(c instanceof MainActivity h)found=h.data.image("historical-ink/town.webp");
   else try(java.io.InputStream in=c.getAssets().open("historical-ink/town.webp")){found=BitmapFactory.decodeStream(in);}
  }catch(Exception ignored){}
  plate=found;
  ink.setColorFilter(new PorterDuffColorFilter(color|0xff000000,PorterDuff.Mode.SRC_IN));
  ink.setAlpha(200);
 }
 @Override protected void onDraw(Canvas c){
  super.onDraw(c);
  if(plate==null||getWidth()<=0||getHeight()<=0)return;
  float scale=Math.min(getWidth()*.97f/plate.getWidth(),getHeight()*.96f/plate.getHeight());
  float w=plate.getWidth()*scale,h=plate.getHeight()*scale;
  target.set((getWidth()-w)*.5f,(getHeight()-h)*.5f,(getWidth()+w)*.5f,(getHeight()+h)*.5f);
  c.drawBitmap(plate,null,target,ink);
 }
}
