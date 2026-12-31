package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import java.util.Arrays;

/** Retains requested radii separately from bounds-limited Android draw radii.
 * Resizing never compounds a previous cap; asymmetric joined corners scale
 * together so narrow cards cannot overlap their outer inset. */
class CornerSurface extends GradientDrawable {
 private float uniform=0f;
 private float[] corners;
 CornerSurface(){super();}
 CornerSurface(Orientation orientation,int[] colors){super(orientation,colors);}
 @Override public void setCornerRadius(float radius){uniform=CornerMath.safe(radius);corners=null;applyShape();}
 @Override public void setCornerRadii(float[] radii){if(radii==null){corners=null;uniform=0f;}else{corners=radii.clone();uniform=0f;}applyShape();}
 @Override protected void onBoundsChange(Rect bounds){super.onBoundsChange(bounds);applyShape();}
 private void applyShape(){
  Rect b=getBounds();boolean measured=b.width()>0&&b.height()>0;
  // Preserve the nominal shape while GradientDrawable is being composed into
  // a LayerDrawable/RippleDrawable; those may request ConstantState before layout.
  if(corners!=null){
   float[] target=measured?CornerMath.limitRadii(corners,b.width(),b.height()):corners.clone();
   if(!Arrays.equals(target,getCornerRadii()))super.setCornerRadii(target);
  }else{
   float radius=measured?CornerStyles.cap(uniform,b.width(),b.height()):uniform;
   if(getCornerRadii()!=null||Float.compare(radius,getCornerRadius())!=0)super.setCornerRadius(radius);
  }
 }
}
