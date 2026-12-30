package com.pocketgrimoire.v2.nativeapp;
import java.nio.*;
import java.util.*;
/** Baseline-relative horizontal silhouette kerning from bundled font. The worker
 * uses a bounded immutable font profile, not Android Paint, RNG, or title rules. */
final class OpticalWordKerning {
 private static final int N=224;private static final float MIN=-1.2f,STEP=.008f;
 private static final float TOP_PAD=.003f,FACE_GAP=.026f;
 private static final HashMap<Integer,short[]> GLYPHS=new HashMap<>();
 static {for(String s:SkullHorizontalGlyphs.DATA){ByteBuffer buf=ByteBuffer.wrap(Base64.getDecoder().decode(s));short[] row=new short[buf.remaining()/2];for(int i=0;i<row.length;i++)row[i]=buf.getShort();GLYPHS.put((int)row[0],row);}}
 static final class Contour {
  final float width,factor;final float[] left=new float[N],right=new float[N];final boolean known;
  Contour(SkullLayout.Metric metric,float scale){factor=scale;width=metric.w*scale;Arrays.fill(left,Float.POSITIVE_INFINITY);Arrays.fill(right,Float.NEGATIVE_INFINITY);
   int cursor=0,minX=Integer.MAX_VALUE;boolean all=true;ArrayList<short[]> glyphs=new ArrayList<>();for(int i=0;i<metric.text.length();){int cp=metric.text.codePointAt(i);i+=Character.charCount(cp);short[] g=GLYPHS.get(cp);if(g==null){all=false;break;}minX=Math.min(minX,cursor+g[2]);cursor+=g[1];glyphs.add(g);}known=all&&!glyphs.isEmpty();
   if(!known){stamp(-metric.top*scale,(metric.h-metric.top)*scale,0,width);return;}
   cursor=0;float unit=scale/SkullLayoutData.EM;for(short[] g:glyphs){for(int k=0;k<g[4];k++){int l=g[5+k*2],r=g[6+k*2];if(l>r)continue;float y=-(g[3]+k+1)*SkullHorizontalGlyphs.STEP*unit,b=-(g[3]+k)*SkullHorizontalGlyphs.STEP*unit;stamp(y,b,(cursor+l-minX)*unit,(cursor+r-minX)*unit);}cursor+=g[1];}
  }
  private void stamp(float y,float b,float l,float r){int from=Math.max(0,(int)Math.floor((y-TOP_PAD-MIN)/STEP)),to=Math.min(N-1,(int)Math.floor((b+TOP_PAD-MIN)/STEP));for(int k=from;k<=to;k++){left[k]=Math.min(left[k],l);right[k]=Math.max(right[k],r);}}
 }
 /** Actual facing contours bound the safe shift, including the .0122em bevel (still below half the .026em conservative contour gap);
  * the median contour gap avoids excessive space caused by isolated swashes.
  * Never advance past 30% overlap of the smaller em; unknown glyphs stay safe. */
 static float advance(Contour a,Contour b){float scale=Math.min(a.factor,b.factor),large=Math.max(a.factor,b.factor);if(!a.known||!b.known)return a.width+.052f*large;
  float safety=Float.NEGATIVE_INFINITY;float[] facing=new float[N];int count=0;
  for(int k=0;k<N;k++){if(!Float.isFinite(a.right[k])||!Float.isFinite(b.left[k]))continue;float d=a.right[k]-b.left[k];facing[count++]=d;safety=Math.max(safety,d+FACE_GAP*large);}
  if(count==0)return a.width+.045f*large;
  Arrays.sort(facing,0,count);float typical=facing[(int)((count-1)*.55f)];float optical=typical+.10f*scale;
  return Math.max(.06f,Math.max(a.width-.30f*scale,Math.max(safety,optical)));
 }
 /** Penalty only for genuinely extreme body-to-body empty space that the
  * swashes prevent kerning away. Give the layout solver a chance to wrap at
  * this boundary, not cut or recolor the font. Forced headers remain one line. */
 static float residualGap(Contour a,Contour b,float advance){if(!a.known||!b.known)return 0;float[] gap=new float[N];int count=0;for(int k=0;k<N;k++)if(Float.isFinite(a.right[k])&&Float.isFinite(b.left[k]))gap[count++]=advance+b.left[k]-a.right[k];if(count==0)return 0;Arrays.sort(gap,0,count);return gap[count/2]/Math.max(.01f,Math.min(a.factor,b.factor));}
 static float clearance(Contour a,Contour b){float req=Float.NEGATIVE_INFINITY,margin=FACE_GAP*Math.max(a.factor,b.factor);for(int k=0;k<N;k++)if(Float.isFinite(a.right[k])&&Float.isFinite(b.left[k]))req=Math.max(req,a.right[k]-b.left[k]+margin);return req;}
}
