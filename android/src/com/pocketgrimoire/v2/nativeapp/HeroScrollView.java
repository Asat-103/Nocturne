package com.pocketgrimoire.v2.nativeapp;

import android.animation.ValueAnimator;
import android.view.MotionEvent;
import android.view.animation.DecelerateInterpolator;
import android.widget.ScrollView;

/** Lets the platform fling settle before snapping only the partial hero region. */
final class HeroScrollView extends ScrollView {
 private final MainActivity host;
 private final int boundary;
 private boolean touching,snapping;
 private ValueAnimator snap;
 private final Runnable settle=this::settleHero;
 HeroScrollView(MainActivity host,int boundary){super(host);this.host=host;this.boundary=Math.max(1,boundary);setTag("home-hero-scroll");}
 @Override public boolean dispatchTouchEvent(MotionEvent event){int action=event.getActionMasked();if(action==MotionEvent.ACTION_DOWN){touching=true;removeCallbacks(settle);cancelSnap();}boolean handled=super.dispatchTouchEvent(event);if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){touching=false;queueSettle();}return handled;}
 @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){super.onScrollChanged(x,y,oldX,oldY);if(!touching&&!snapping&&y!=oldY)queueSettle();}
 private void queueSettle(){removeCallbacks(settle);if(isAttachedToWindow()&&getScrollY()>0&&getScrollY()<boundary&&!snapping&&!touching)postDelayed(settle,95);}
 void settleHero(){int y=getScrollY();if(touching||snapping||y<=0||y>=boundary||!isAttachedToWindow())return;int target=y*2<boundary?0:boundary;if(host.data.reduceMotion||!ValueAnimator.areAnimatorsEnabled()){scrollTo(0,target);return;}snapping=true;snap=ValueAnimator.ofInt(y,target);snap.setDuration(Math.min(280,160+Math.abs(target-y)));snap.setInterpolator(new DecelerateInterpolator(1.6f));snap.addUpdateListener(a->scrollTo(0,(int)a.getAnimatedValue()));snap.addListener(new android.animation.AnimatorListenerAdapter(){@Override public void onAnimationEnd(android.animation.Animator a){snapping=false;snap=null;}});snap.start();}
 private void cancelSnap(){if(snap!=null){ValueAnimator a=snap;snap=null;a.cancel();}snapping=false;}
 @Override protected void onDetachedFromWindow(){removeCallbacks(settle);cancelSnap();super.onDetachedFromWindow();}
}
