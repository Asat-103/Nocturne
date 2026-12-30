package com.pocketgrimoire.v2.nativeapp;

import android.app.Activity;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ImageSpan;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.IntConsumer;

/** Native single-selection control. One continuous inset indicator, not independently recolored buttons. */
final class AnimatedSegments extends LinearLayout {
 final Activity owner;
 final MainActivity app;
 final String[] labels, glyphs;
 final Segment[] segments;
 final IntConsumer changed;
 final Paint indicatorPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
 final RectF indicator=new RectF();
 private ValueAnimator motion;
 private float position;
 private int selected;
 private boolean afterAnimation;
 private int generation;
 private int queued=-1;
 private String[] descriptions;
 private final int inset, gap;private float trackRadius=12;
 AnimatedSegments(Activity a,String[] labels,String[] glyphs,int initial,IntConsumer callback){
  super(a);owner=a;app=a instanceof MainActivity?(MainActivity)a:null;
  if(labels==null||labels.length<2||glyphs!=null&&glyphs.length!=labels.length)throw new IllegalArgumentException("segments");
  this.labels=labels.clone();this.glyphs=glyphs==null?new String[labels.length]:glyphs.clone();changed=callback;selected=Math.max(0,Math.min(labels.length-1,initial));position=selected;
  float density=getResources().getDisplayMetrics().density;inset=Math.max(2,Math.round(4*density));gap=Math.max(1,Math.round(density));
  setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);setPadding(inset,0,inset,0);setMinimumHeight(Math.round(48*density));setClipChildren(false);setClipToPadding(false);
  if(app!=null)setBackground(app.bg(MainActivity.BG,MainActivity.LINE,12));
  else{android.graphics.drawable.GradientDrawable track=new android.graphics.drawable.GradientDrawable();track.setColor(MainActivity.BG);track.setCornerRadius(12*density);track.setStroke(gap,MainActivity.LINE);setBackground(track);}
  setWillNotDraw(false);segments=new Segment[labels.length];
  for(int i=0;i<labels.length;i++){
   Segment child=new Segment(i);segments[i]=child;LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,LayoutParams.MATCH_PARENT,1);addView(child,p);
  }
  updateSelection();updateColors();
 }
 AnimatedSegments setTrackRadius(float radius){trackRadius=Math.max(0,radius);if(app!=null)setBackground(app.bg(MainActivity.BG,MainActivity.LINE,trackRadius));else if(getBackground() instanceof android.graphics.drawable.GradientDrawable)((android.graphics.drawable.GradientDrawable)getBackground()).setCornerRadius(trackRadius*getResources().getDisplayMetrics().density);invalidate();return this;}
 AnimatedSegments setSelectionActionAfterAnimation(boolean value){afterAnimation=value;return this;}
 AnimatedSegments setContentDescriptions(String[] names){if(names!=null&&names.length==segments.length){descriptions=names.clone();updateSelection();}return this;}
 /** Render semantic font previews as the actual face, not the interface font. */
 AnimatedSegments setOptionTypefaces(android.graphics.Typeface[] faces){if(faces==null||faces.length!=segments.length)throw new IllegalArgumentException("option fonts");float density=getResources().getDisplayMetrics().density;for(int i=0;i<faces.length;i++){Segment segment=segments[i];if(faces[i]!=null)segment.setTypeface(faces[i]);float ink=segment.getPaint().measureText(labels[i]);LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)segment.getLayoutParams();lp.weight=Math.max(54*density,ink+segment.getPaddingLeft()+segment.getPaddingRight()+2*gap);segment.setLayoutParams(lp);}requestLayout();return this;}
 int selectedIndex(){return selected;}
 float indicatorPosition(){return position;}
 RectF indicatorBounds(){return new RectF(indicator);}
 private boolean reduced(){return app!=null&&app.data!=null&&app.data.reduceMotion||android.os.Build.VERSION.SDK_INT>=26&&!ValueAnimator.areAnimatorsEnabled();}
 private static int mix(int a,int b,float f){f=Math.max(0,Math.min(1,f));return android.graphics.Color.argb(Math.round(android.graphics.Color.alpha(a)+(android.graphics.Color.alpha(b)-android.graphics.Color.alpha(a))*f),Math.round(android.graphics.Color.red(a)+(android.graphics.Color.red(b)-android.graphics.Color.red(a))*f),Math.round(android.graphics.Color.green(a)+(android.graphics.Color.green(b)-android.graphics.Color.green(a))*f),Math.round(android.graphics.Color.blue(a)+(android.graphics.Color.blue(b)-android.graphics.Color.blue(a))*f));}
 private void updateColors(){for(int i=0;i<segments.length;i++){float active=Math.max(0,1-Math.abs(position-i));int color=mix(MainActivity.TEXT,MainActivity.ON_ACCENT,active);segments[i].setTextColor(color);if(segments[i].glyph!=null)segments[i].glyph.setTint(color);segments[i].invalidate();}invalidate();}
 private void updateSelection(){for(int i=0;i<segments.length;i++){View child=segments[i];boolean active=i==selected;child.setSelected(active);String desc=descriptions!=null?descriptions[i]:labels[i].isEmpty()?glyphs[i]:labels[i];child.setContentDescription(desc+(active?", selected":""));}}
 void setSelectedIndex(int index,boolean animate){select(index,animate,false);}
 void setLabel(int index,String label){if(index<0||index>=labels.length||label==null||label.equals(labels[index]))return;labels[index]=label;Segment seg=segments[index];if(seg.glyph==null)seg.setText(label);else{SpannableString display=new SpannableString(label.isEmpty()?"\uFFFC":"\uFFFC\u2009 "+label);display.setSpan(new ImageSpan(seg.glyph,ImageSpan.ALIGN_CENTER),0,1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);seg.setText(display);}updateSelection();requestLayout();}
 private void select(int index,boolean animate,boolean notify){
  if(index<0||index>=segments.length||index==selected)return;
  int ticket=++generation;if(motion!=null)motion.cancel();queued=-1;selected=index;updateSelection();
  if(notify&&afterAnimation)queued=index;
  if(!animate||reduced()||!isLaidOut()){position=index;updateColors();finish(ticket);}
  else{motion=ValueAnimator.ofFloat(position,index);motion.setDuration(210);motion.setInterpolator(new PathInterpolator(.2f,.0f,.0f,1f));motion.addUpdateListener(a->{position=(float)a.getAnimatedValue();updateColors();});motion.addListener(new android.animation.AnimatorListenerAdapter(){@Override public void onAnimationEnd(android.animation.Animator a){if(ticket==generation){position=selected;updateColors();finish(ticket);}}});motion.start();}
  if(notify&&!afterAnimation&&changed!=null)changed.accept(index);
 }
 private void finish(int ticket){if(ticket!=generation)return;int next=queued;queued=-1;if(next>=0&&changed!=null)changed.accept(next);}
 @Override protected void dispatchDraw(Canvas c){
  int i=Math.max(0,Math.min(segments.length-1,(int)Math.floor(position))),j=Math.min(segments.length-1,i+1);float f=Math.max(0,Math.min(1,position-i));Segment from=segments[i],to=segments[j];
  float l=from.getLeft()+(to.getLeft()-from.getLeft())*f+gap,r=from.getRight()+(to.getRight()-from.getRight())*f-gap;float top=inset,bottom=getHeight()-inset;
  if(r>l&&bottom>top){indicator.set(l,top,r,bottom);float outer=app==null?trackRadius*getResources().getDisplayMetrics().density:app.dp(app.corner(trackRadius));float radius=Math.min((bottom-top)/2,Math.min((r-l)/2,Math.max(0,outer-inset-gap)));indicatorPaint.setColor(MainActivity.GOLD);c.drawRoundRect(indicator,radius,radius,indicatorPaint);if(app!=null)app.textureRound(c,indicator,radius,MainActivity.GOLD);}
  super.dispatchDraw(c);
 }
 @Override protected void onDetachedFromWindow(){generation++;queued=-1;if(motion!=null)motion.cancel();motion=null;position=selected;updateColors();super.onDetachedFromWindow();}
 private final class Segment extends TextView {
  final int index;final Drawable glyph;
  Segment(int i){super(owner);index=i;setGravity(Gravity.CENTER);setSingleLine(true);setEllipsize(TextUtils.TruncateAt.END);setPadding(gap*2,0,gap*2,0);setIncludeFontPadding(false);setTextSize(13);if(app!=null){setTypeface(AppTypography.bold(app,app.data.bodyFont));setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,13*getResources().getDisplayMetrics().density*app.uiScale());}
   float density=getResources().getDisplayMetrics().density,scale=app==null?1:app.uiScale();setAutoSizeTextTypeUniformWithConfiguration(Math.max(1,Math.round(9*density*scale)),Math.max(2,Math.round(13*density*scale)),1,android.util.TypedValue.COMPLEX_UNIT_PX);
   glyph=glyphs[i]==null||glyphs[i].isEmpty()?null:IconGlyph.drawable(owner,glyphs[i],MainActivity.TEXT,labels[i].isEmpty()?20:15);
   if(glyph==null)setText(labels[i]);else{SpannableString s=new SpannableString(labels[i].isEmpty()?"\uFFFC":"\uFFFC\u2009 "+labels[i]);s.setSpan(new ImageSpan(glyph,ImageSpan.ALIGN_CENTER),0,1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);setText(s);}
   setFocusable(true);setClickable(true);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);setOnClickListener(v->{if(index!=selected){if(app!=null)app.haptic();select(index,true,true);sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SELECTED);}});
  }
  @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);info.setClassName("android.widget.RadioButton");info.setCheckable(true);info.setChecked(index==selected);info.setSelected(index==selected);}
 }
}
