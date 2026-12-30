package com.pocketgrimoire.v2.nativeapp;

import android.graphics.*;

/** Alpha-aware prefilter for small native artwork slots. Never modifies or recycles the source. */
final class RoleArtSampler {
  private RoleArtSampler(){}
  static Bitmap fit(Bitmap original,int targetWidth,int targetHeight,boolean trimTransparent){
    if(original==null||targetWidth<1||targetHeight<1)return original;
    int ow=original.getWidth(),oh=original.getHeight();if(ow<1||oh<1)return original;
    Rect crop=new Rect(0,0,ow,oh);
    if(trimTransparent&&original.hasAlpha()){
      try{int l=ow,t=oh,r=-1,b=-1;int[] row=new int[ow];for(int y=0;y<oh;y++){original.getPixels(row,0,ow,0,y,ow,1);for(int x=0;x<ow;x++)if((row[x]>>>24)>8){l=Math.min(l,x);r=Math.max(r,x);t=Math.min(t,y);b=Math.max(b,y);}}if(r>=l&&b>=t)crop.set(Math.max(0,l-2),Math.max(0,t-2),Math.min(ow,r+3),Math.min(oh,b+3));}catch(RuntimeException ignored){}
    }
    int inset=trimTransparent?Math.max(1,Math.round(Math.min(targetWidth,targetHeight)*.04f)):0;float factor=Math.min((targetWidth-inset*2f)/Math.max(1,crop.width()),(targetHeight-inset*2f)/Math.max(1,crop.height()));int destW=Math.max(1,Math.round(crop.width()*factor)),destH=Math.max(1,Math.round(crop.height()*factor));
    Bitmap current=Bitmap.createBitmap(original,crop.left,crop.top,crop.width(),crop.height());
    // Repeated 2:1 downsampling preserves detailed alpha edges much better than a single 400→40px shrink.
    while(current.getWidth()>destW*2||current.getHeight()>destH*2){int nw=Math.max(destW,(current.getWidth()+1)/2),nh=Math.max(destH,(current.getHeight()+1)/2);Bitmap next=Bitmap.createScaledBitmap(current,nw,nh,true);if(next!=current&&current!=original)current.recycle();current=next;}
    Bitmap reduced=Bitmap.createScaledBitmap(current,destW,destH,true);if(reduced!=current&&current!=original)current.recycle();
    Bitmap output=Bitmap.createBitmap(targetWidth,targetHeight,Bitmap.Config.ARGB_8888);output.eraseColor(Color.TRANSPARENT);Canvas c=new Canvas(output);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);int x=(targetWidth-destW)/2,y=(targetHeight-destH)/2;c.drawBitmap(reduced,null,new Rect(x,y,x+destW,y+destH),p);if(reduced!=original)reduced.recycle();return output;
  }
}
