package com.pocketgrimoire.v2.nativeapp;
/** Concentric radii independent of view/density, preserving a square preference and asymmetric insets. */
final class CornerMath {
 private CornerMath(){}
 static float safe(float n){return Float.isFinite(n)?Math.max(0,n):0;}
 static float nominalInner(float outer,float inset,float factor){outer=safe(outer);inset=safe(inset);factor=safe(factor);return factor==0?0:Math.max(0,outer*factor-inset)/factor;}
 static float[] insetRadii(float[] outer,float left,float top,float right,float bottom,float factor,float density){
  if(outer==null||outer.length!=4)throw new IllegalArgumentException("Four outer corner radii required");
  float[] h={safe(left),safe(right),safe(right),safe(left)},v={safe(top),safe(top),safe(bottom),safe(bottom)},out=new float[8];
  factor=safe(factor);density=safe(density);for(int i=0;i<4;i++){float r=safe(outer[i])*factor;out[2*i]=Math.max(0,r-h[i])*density;out[2*i+1]=Math.max(0,r-v[i])*density;}return out;
 }
 /** Fit radii to a physical rectangle without distorting the relative corner shapes. */
 static float[] limitRadii(float[] radii,float width,float height){
  if(radii==null||radii.length!=8)throw new IllegalArgumentException("Eight radius components required");
  float[] out=radii.clone();for(int i=0;i<8;i++)out[i]=safe(out[i]);width=safe(width);height=safe(height);
  float f=1;float[] sums={out[0]+out[2],out[6]+out[4],out[1]+out[7],out[3]+out[5]};
  for(int i=0;i<4;i++)if(sums[i]>0)f=Math.min(f,(i<2?width:height)/sums[i]);for(int i=0;i<8;i++)out[i]*=f;return out;
 }
}

