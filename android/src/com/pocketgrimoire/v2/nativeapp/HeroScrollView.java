package com.pocketgrimoire.v2.nativeapp;

import android.app.Activity;
import android.view.MotionEvent;
import android.widget.ScrollView;
import java.util.function.BooleanSupplier;

/** Native ScrollView with a shared partial-hero settle policy. */
final class HeroScrollView extends ScrollView {
 private final ScrollMomentum momentum;
 HeroScrollView(MainActivity host,int boundary){this(host,boundary,()->true,false);setTag("home-hero-scroll");}
 HeroScrollView(MainActivity host,int boundary,BooleanSupplier enabled,boolean userOnly){
  super(host);momentum=new ScrollMomentum(this,host,()->Math.max(1,boundary),this::getScrollY,y->scrollTo(0,y),enabled,userOnly);
  setTag("catalogue-momentum-scroll");
 }
 static ScrollView catalogue(Activity activity,boolean inline,boolean glossary){
  if(!(activity instanceof MainActivity)||!inline)return new ScrollView(activity);
  MainActivity a=(MainActivity)activity;
  return new HeroScrollView(a,CatalogueHeaderMorph.boundary(a),()->CatalogueHeaderMorph.canMorph(a,glossary),true);
 }
 @Override public boolean dispatchTouchEvent(MotionEvent event){
  int action=event.getActionMasked();
  if(action==MotionEvent.ACTION_DOWN)momentum.beginTouch();
  boolean handled=super.dispatchTouchEvent(event);
  if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)momentum.endTouch();
  return handled;
 }
 @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){super.onScrollChanged(x,y,oldX,oldY);if(momentum!=null&&y!=oldY)momentum.positionChanged();}
 void settleHero(){momentum.settle();}
 @Override protected void onDetachedFromWindow(){momentum.detach();super.onDetachedFromWindow();}
}
