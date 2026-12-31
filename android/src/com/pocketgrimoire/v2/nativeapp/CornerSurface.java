package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.view.ViewParent;
import java.util.Arrays;

/** Retains nominal geometry across resize. When mounted within a rounded
 * surface, adjacent corners inherit the ancestor's measured radius minus the
 * actual x/y inset. Works for layer/ripple content and masks as well. */
class CornerSurface extends GradientDrawable {
 private float uniform=0f;
 private float[] corners;
 private boolean applying;
 private long geometryStamp=Long.MIN_VALUE;
 private int shapeEpoch;
 CornerSurface(){super();}
 CornerSurface(Orientation orientation,int[] colors){super(orientation,colors);}
 @Override public void setCornerRadius(float radius){uniform=CornerMath.safe(radius);corners=null;geometryStamp=Long.MIN_VALUE;applyShape();}
 @Override public void setCornerRadii(float[] radii){if(radii==null){corners=null;uniform=0f;}else{corners=radii.clone();uniform=0f;}geometryStamp=Long.MIN_VALUE;applyShape();}
 @Override protected void onBoundsChange(Rect bounds){super.onBoundsChange(bounds);applyShape();}
 @Override public void draw(Canvas canvas){applyShape();super.draw(canvas);}

 private static View owner(Drawable d){
  Drawable.Callback cb=d.getCallback();
  for(int i=0;i<8;i++){if(cb instanceof View v)return v;if(cb instanceof Drawable layer)cb=layer.getCallback();else break;}
  return null;
 }
 private static GradientDrawable surface(Drawable d){
  if(d instanceof CornerSurface c)return c;
  if(d instanceof GradientDrawable g&&g.getShape()==GradientDrawable.RECTANGLE)return g;
  if(d instanceof LayerDrawable layers){for(int i=0;i<layers.getNumberOfLayers();i++){if(layers.getId(i)==android.R.id.mask)continue;GradientDrawable g=surface(layers.getDrawable(i));if(g!=null)return g;}}
  return null;
 }
 private static float[] actual(GradientDrawable d,int w,int h){
  if(d instanceof CornerSurface c)c.applyShape();
  float[] mixed=d.getCornerRadii();return mixed!=null&&mixed.length==8?CornerMath.limitRadii(mixed,w,h):CornerMath.uniformRadii(CornerStyles.cap(d.getCornerRadius(),w,h));
 }
 private float[] insetFromParent(float[] target,Rect b){
  View v=owner(this);if(v==null||v.getWidth()<=0||v.getHeight()<=0)return target;
  // Insets/track drawables hosted inside larger widgets are not view surfaces.
  if(Math.abs(v.getWidth()-b.width())>2||Math.abs(v.getHeight()-b.height())>2)return target;
  float x=b.left,y=b.top;View child=v;float proximity=v.getResources().getDisplayMetrics().density*24;
  if(v.getContext() instanceof MainActivity h)proximity=h.dp(24);
  for(int depth=0;depth<12;depth++){
   ViewParent vp=child.getParent();if(!(vp instanceof View p))break;
   x+=child.getLeft()-p.getScrollX();y+=child.getTop()-p.getScrollY();
   int pw=p.getWidth(),ph=p.getHeight();GradientDrawable g=surface(p.getBackground());
   if(g!=null&&g!=this&&pw>0&&ph>0){
    Rect pb=g.getBounds();float left=x-pb.left,top=y-pb.top,right=pb.right-x-b.width(),bottom=pb.bottom-y-b.height();
    if(pb.width()>0&&pb.height()>0&&left>=-.5f&&top>=-.5f&&right>=-.5f&&bottom>=-.5f){
     float[] outer=actual(g,pb.width(),pb.height());boolean rounded=false;for(float r:outer)if(r>0){rounded=true;break;}
     // Flat root plates or transparent containers do not define nested arcs.
     if(rounded)
      return CornerMath.concentricRadii(outer,target,left,top,right,bottom,b.width(),b.height(),proximity);
    }
   }
   child=p;
  }
  return target;
 }
 private static long mix(long h,int value){return h*1099511628211L+value;}
 private long stamp(Rect b){
  long h=mix(mix(mix(mix(17,b.left),b.top),b.right),b.bottom);
  View child=owner(this);if(child==null)return h;
  for(int depth=0;depth<13;depth++){
   h=mix(h,System.identityHashCode(child));h=mix(h,child.getLeft());h=mix(h,child.getTop());h=mix(h,child.getWidth());h=mix(h,child.getHeight());h=mix(h,child.getScrollX());h=mix(h,child.getScrollY());
   Drawable bg=child.getBackground();h=mix(h,System.identityHashCode(bg));
   if(depth>0){GradientDrawable g=surface(bg);if(g!=null&&g!=this){Rect bounds=g.getBounds();h=mix(mix(mix(mix(h,bounds.left),bounds.top),bounds.right),bounds.bottom);if(g instanceof CornerSurface cs)h=mix(h,cs.shapeEpoch);else {h=mix(h,Float.floatToIntBits(g.getCornerRadius()));float[] rs=g.getCornerRadii();if(rs!=null)for(float r:rs)h=mix(h,Float.floatToIntBits(r));}}}
   ViewParent parent=child.getParent();if(!(parent instanceof View p))break;child=p;
  }
  return h;
 }
 private void applyShape(){
  if(applying)return;applying=true;
  try{
   Rect b=getBounds();long current=stamp(b);if(current==geometryStamp)return;geometryStamp=current;boolean measured=b.width()>0&&b.height()>0;
   // Preserve nominal shape while RippleDrawable/LayerDrawable is assembled.
   float[] target=corners==null?CornerMath.uniformRadii(measured?CornerStyles.cap(uniform,b.width(),b.height()):uniform):measured?CornerMath.limitRadii(corners,b.width(),b.height()):corners.clone();
   if(measured)target=insetFromParent(target,b);
   boolean same=true;for(int i=1;i<8;i++)if(Math.abs(target[i]-target[0])>.001f){same=false;break;}
   if(same){if(getCornerRadii()!=null||Float.compare(target[0],getCornerRadius())!=0){super.setCornerRadius(target[0]);shapeEpoch++;}}
   else if(!Arrays.equals(target,getCornerRadii())){super.setCornerRadii(target);shapeEpoch++;}
  }finally{applying=false;}
 }
}
