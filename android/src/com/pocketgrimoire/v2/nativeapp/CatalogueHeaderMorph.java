package com.pocketgrimoire.v2.nativeapp;
import android.view.*;import android.widget.*;import android.graphics.Paint;import android.graphics.Rect;import java.util.*;import java.util.function.IntConsumer;
/** Shared in-place collapse geometry for Scripts and Glossary: no remount and
 * reduced-motion hysteresis is wider than the viewport-height change. */
final class CatalogueHeaderMorph {
 private CatalogueHeaderMorph(){}
 private static final Set<AnimatedSegments> FITTED=Collections.newSetFromMap(new WeakHashMap<>());
 static void fitSourceTabs(MainActivity a,AnimatedSegments tabs){if(tabs.labels.length!=3)return;for(String glyph:tabs.glyphs)if(glyph!=null&&!glyph.isEmpty())return;if(!FITTED.add(tabs))return;tabs.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol)fitText(a,tabs);});fitText(a,tabs);}
 static int boundary(MainActivity a){return Math.max(1,a.dp(110));}
 static boolean canMorph(MainActivity a,boolean glossary){AdaptiveWindow w=AdaptiveWindow.of(a);return (!glossary||a.data.homebrewDiscovery)&&w.separatingHinge()==null&&!w.cataloguePane()&&!(w.widthDp>=600&&w.heightDp<480);}
 // Coalesce native scrolling and the consequent layout callbacks into one frame.
 private static final WeakHashMap<FrameLayout,Pending> PENDING=new WeakHashMap<>();
 private static final class Pending{int y;IntConsumer update;}
 static void queue(FrameLayout morph,int y,IntConsumer update){
   if(morph==null||update==null)return;Pending existing=PENDING.get(morph);
   if(existing!=null){existing.y=y;existing.update=update;return;}
   Pending value=new Pending();value.y=y;value.update=update;PENDING.put(morph,value);
   morph.postOnAnimation(()->{Pending p=PENDING.remove(morph);if(p!=null&&morph.isAttachedToWindow())p.update.accept(p.y);});
 }
 private static void fitText(MainActivity a,AnimatedSegments tabs){float limit=13*a.getResources().getDisplayMetrics().density*a.uiScale(),fit=limit;for(int n=0;n<tabs.getChildCount();n++){TextView label=(TextView)tabs.getChildAt(n);int width=label.getWidth()-label.getCompoundPaddingLeft()-label.getCompoundPaddingRight()-3;if(width<=0)return;Paint p=new Paint(label.getPaint());p.setTextSize(limit);Rect ink=new Rect();String text=tabs.labels[n];p.getTextBounds(text,0,text.length(),ink);float full=Math.max(p.measureText(text),ink.right)-Math.min(0,ink.left);fit=Math.min(fit,limit*width/Math.max(1,full));}for(int n=0;n<tabs.getChildCount();n++){TextView label=(TextView)tabs.getChildAt(n);if(label.getAutoSizeTextType()!=TextView.AUTO_SIZE_TEXT_TYPE_NONE)label.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);if(Math.abs(label.getTextSize()-fit)>.15f)label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,fit);}}

 static float fraction(MainActivity a,int y,boolean compact){if(a.data.reduceMotion)return compact?(y<=a.dp(24)?0f:1f):(y>=a.dp(82)?1f:0f);return Math.max(0,Math.min(1,y/(float)boundary(a)));}
 private static float smooth(float value){float t=Math.max(0,Math.min(1,value));return t*t*(3-2*t);}
 // Fit the narrow endpoint once rather than resizing every label as the
 // track narrows. The same readable glyphs survive the whole transition.
 private static final WeakHashMap<AnimatedSegments,Integer> MORPH_WIDTH=new WeakHashMap<>();
 private static void fitMorphText(MainActivity a,AnimatedSegments tabs,int width){
   if(tabs.labels.length!=3)return;for(String glyph:tabs.glyphs)if(glyph!=null&&!glyph.isEmpty())return;
   if(Objects.equals(MORPH_WIDTH.get(tabs),width))return;MORPH_WIDTH.put(tabs,width);
   float limit=13*a.getResources().getDisplayMetrics().density*a.uiScale(),fit=limit;
   for(int n=0;n<tabs.getChildCount();n++){TextView label=(TextView)tabs.getChildAt(n);int available=(width-tabs.getPaddingLeft()-tabs.getPaddingRight())/tabs.getChildCount()-label.getCompoundPaddingLeft()-label.getCompoundPaddingRight()-3;Paint p=new Paint(label.getPaint());p.setTextSize(limit);Rect ink=new Rect();String text=tabs.labels[n];p.getTextBounds(text,0,text.length(),ink);float full=Math.max(p.measureText(text),ink.right)-Math.min(0,ink.left);fit=Math.min(fit,limit*Math.max(1,available)/Math.max(1,full));}
   for(int n=0;n<tabs.getChildCount();n++){TextView label=(TextView)tabs.getChildAt(n);if(label.getAutoSizeTextType()!=TextView.AUTO_SIZE_TEXT_TYPE_NONE)label.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);if(Math.abs(label.getTextSize()-fit)>.15f)label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,fit);}
 }
 static void apply(MainActivity a,FrameLayout morph,TextView title,AnimatedSegments tabs,float f){if(morph==null||title==null||tabs==null)return;int full=Math.max(1,morph.getWidth()),target=Math.max(1,title.getWidth());if(full<=1||target<=1)return;fitMorphText(a,tabs,target);// Shrink within the lower lane first. Only then rise beside Settings, so the two touch surfaces never overlap.
 float shrink=smooth(f/.30f),rise=smooth((f-.30f)/.70f);int width=Math.max(1,Math.round(full+(target-full)*shrink)),top=Math.round(a.catalogueHeaderTopPx()*(1-rise)),left=Math.round(title.getLeft()*shrink);FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)tabs.getLayoutParams();int controlHeight=a.catalogueControlHeightPx();boolean geometryChanged=p.width!=width||p.topMargin!=top||p.leftMargin!=left;
 // Resize only the small segmented control during the shrink lane. Do not
 // requestLayout through the catalogue body merely because the track width
 // changes. The rising lane needs a different viewport height; let Android
 // resize it only once per frame and keep the gesture anchored to DOWN.
 if(geometryChanged){p.width=width;p.topMargin=top;p.leftMargin=left;if(tabs.getWidth()!=width||tabs.getHeight()!=controlHeight)tabs.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(controlHeight,View.MeasureSpec.EXACTLY));tabs.layout(left,top,left+width,top+controlHeight);}
 LinearLayout.LayoutParams shell=(LinearLayout.LayoutParams)morph.getLayoutParams();int height=controlHeight+top;if(shell.height!=height){shell.height=height;morph.setLayoutParams(shell);}title.setAlpha(1-shrink);title.setImportantForAccessibility(shrink>=.9f?View.IMPORTANT_FOR_ACCESSIBILITY_NO:View.IMPORTANT_FOR_ACCESSIBILITY_YES);tabs.setAlpha(1);tabs.setTranslationY(0);}
}
