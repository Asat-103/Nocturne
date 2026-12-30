package com.pocketgrimoire.v2.nativeapp;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.view.View;
import android.os.SystemClock;
import android.widget.TextView;

/** Native ink-fit wordmark. A continuously drifting, low-contrast enchantment sheen while visible. */
final class NocturneWordmark extends TextView {
 private final MainActivity host;
 private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
 private final Rect measured=new Rect();private final Matrix shift=new Matrix();
 private int currentW=-1,currentH=-1,baseColor,baseSurface;private float travel,band,phase=-1f;private final Rect visible=new Rect();
 private LinearGradient shimmer;private long sweepStart=-1;private boolean launchMode,waitingForVisibility;private final android.view.ViewTreeObserver.OnPreDrawListener visibilityWake=()->{if(waitingForVisibility&&animatable()){waitingForVisibility=false;postInvalidateOnAnimation();}return true;};
 NocturneWordmark(MainActivity h){super(h);host=h;setText("Nocturne");setContentDescription("Nocturne");setTypeface(ScriptIdentity.typeface(h));setFocusable(false);ink.setTypeface(getTypeface());setSingleLine(true);setEllipsize(null);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);}
 void setLaunchMode(boolean value){launchMode=value;invalidate();}
 private boolean animatable(){if(host==null||host.data==null||host.data.reduceMotion||!ValueAnimator.areAnimatorsEnabled()||!isAttachedToWindow()||!isShown()||getWindowVisibility()!=VISIBLE||host.isFinishing()||!getGlobalVisibleRect(visible))return false;for(View v=this;v!=null;v=v.getParent() instanceof View?(View)v.getParent():null)if(v.getAlpha()<=.01f)return false;return true;}
 private void fit(){int color=MainActivity.GOLD,surface=MainActivity.PANEL,w=getWidth(),h=getHeight();if(w==currentW&&h==currentH&&color==baseColor&&surface==baseSurface&&!measured.isEmpty())return;currentW=w;currentH=h;baseColor=color;baseSurface=surface;ink.setShader(null);ink.setTextSize(100);ink.getTextBounds("Nocturne",0,8,measured);float sx=Math.max(1,w-host.dp(8))/(float)Math.max(1,measured.width()),sy=Math.max(1,h-host.dp(10))/(float)Math.max(1,measured.height());ink.setTextSize(Math.max(1,100*Math.min(sx,sy)));ink.getTextBounds("Nocturne",0,8,measured);band=Math.max(2,measured.width()*.65f);travel=Math.max(1,band);// Light and dark facets are derived from the actual ink, not a fixed gold pigment.
  float luminance=Color.luminance(baseColor),sur=Color.luminance(baseSurface);boolean bright=luminance>.56f;
  float lightMix=bright?.12f:.24f,darkMix=bright?.22f:.15f;
  // Keep the strongest facet away from the background when the ink is low contrast.
  if(luminance<sur){lightMix*=.64f;darkMix=Math.max(darkMix,.22f);}else if(luminance-sur<.20f){darkMix*=.64f;lightMix=Math.max(lightMix,.23f);}
  int hi=MainActivity.blend(baseColor,Color.WHITE,lightMix),low=MainActivity.blend(baseColor,Color.BLACK,darkMix);
  int crest=bright?low:hi,shoulder=bright?hi:low;shimmer=new LinearGradient(0,0,band,band*.35f,new int[]{baseColor,shoulder,crest,shoulder,baseColor},new float[]{0,.27f,.5f,.73f,1},Shader.TileMode.REPEAT);}
 float inkWidth(){fit();return measured.width();}float inkHeight(){fit();return measured.height();}
 boolean shimmerRunning(){return sweepStart>=0&&animatable();}
 // A REPEAT diagonal gradient must be translated along its complete period vector.
 // Translating only along X leaves a visible discontinuity at the modulo boundary.
 static float phaseAt(long elapsed,long period){return Math.floorMod(elapsed,period)/(float)period;}
 private void stop(){sweepStart=-1;phase=-1f;waitingForVisibility=false;}
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();getViewTreeObserver().addOnPreDrawListener(visibilityWake);invalidate();}
 @Override protected void onDetachedFromWindow(){android.view.ViewTreeObserver tree=getViewTreeObserver();if(tree.isAlive())tree.removeOnPreDrawListener(visibilityWake);stop();super.onDetachedFromWindow();}
 @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(host!=null){if(visibility==VISIBLE)invalidate();else stop();}}
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(host!=null&&getWindowVisibility()==VISIBLE)invalidate();}
 @Override public void onVisibilityAggregated(boolean visible){super.onVisibilityAggregated(visible);if(host!=null){if(visible)invalidate();else stop();}}
 @Override protected void onDraw(Canvas canvas){boolean moving=animatable();if(moving){long now=SystemClock.uptimeMillis();if(sweepStart<0)sweepStart=now;long duration=launchMode?360:2550;phase=phaseAt(now,duration);waitingForVisibility=false;postInvalidateOnAnimation();}else{sweepStart=-1;phase=-1;waitingForVisibility=isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE&&host.data!=null&&!host.data.reduceMotion&&ValueAnimator.areAnimatorsEnabled();}fit();ink.setColor(baseColor);if(moving&&shimmer!=null){shift.setTranslate(travel*phase,travel*.35f*phase);shimmer.setLocalMatrix(shift);ink.setShader(shimmer);}else ink.setShader(null);float x=(getWidth()-measured.width())*.5f-measured.left,y=(getHeight()-measured.height())*.5f-measured.top;canvas.drawText("Nocturne",x,y,ink);}
}
