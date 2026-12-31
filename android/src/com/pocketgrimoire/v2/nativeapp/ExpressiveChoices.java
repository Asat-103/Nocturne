package com.pocketgrimoire.v2.nativeapp;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.util.Arrays;
import java.util.function.IntConsumer;

/** Consistent native Nocturne selection panel. No platform PopupMenu/radio visuals.
 * Icon-only groups retain descriptions, check states and 48dp physical targets. */
final class ExpressiveChoices {
 private ExpressiveChoices(){}
 static int next(int selected,int count){return count<=0?0:(Math.max(0,selected)+1)%count;}
 static int touch(Activity a){return Math.max(1,Math.round(48*a.getResources().getDisplayMetrics().density));}
 static ScriptTools.Window open(Activity a,String title,int heightDp){
  ScriptTools.Window w=new ScriptTools.Window(a,title,true,heightDp);
  w.scroll.setFillViewport(false);
  w.body.setPadding(ScriptTools.dp(a,12),ScriptTools.dp(a,7),ScriptTools.dp(a,12),ScriptTools.dp(a,12));
  // The same selector is also reachable from Storyteller-only surfaces.
  if(w.d.getWindow()!=null&&(a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0)w.d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  return w;
 }
 /** Shared custom floating selection window directly adjacent to its trigger. */
 static final class Floating {
  final Activity a;final View anchor;final LinearLayout body;final Dialog dialog;final int desiredWidth;
  Floating(Activity a,View anchor,int width,String title){
   this.a=a;this.anchor=anchor;desiredWidth=width;body=ScriptTools.column(a);
   body.setPadding(dp(10),dp(8),dp(10),dp(8));body.setBackground(ScriptTools.shape(a,MainActivity.PANEL,MainActivity.LINE,15));if(android.os.Build.VERSION.SDK_INT>=28)body.setAccessibilityPaneTitle(title);
   dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);dialog.setCancelable(true);dialog.setCanceledOnTouchOutside(true);dialog.setContentView(body);
   Window window=dialog.getWindow();if(window==null)return;window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
   boolean secure=(a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0;ViewGroup.LayoutParams root=anchor.getRootView().getLayoutParams();if(root instanceof WindowManager.LayoutParams)secure|=(((WindowManager.LayoutParams)root).flags&WindowManager.LayoutParams.FLAG_SECURE)!=0;if(secure)window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
   window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);window.setGravity(Gravity.TOP|Gravity.LEFT);window.setWindowAnimations(0);
   View.OnAttachStateChangeListener detach=new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){}public void onViewDetachedFromWindow(View v){if(dialog.isShowing())dialog.dismiss();}};
   anchor.addOnAttachStateChangeListener(detach);dialog.setOnDismissListener(d->{anchor.removeOnAttachStateChangeListener(detach);if(anchor.isAttachedToWindow())anchor.requestFocus();});
  }
  int dp(float n){return a instanceof MainActivity?((MainActivity)a).dp(n):Math.round(n*a.getResources().getDisplayMetrics().density);}
  void divider(){View rule=ScriptTools.sectionRule(a);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,Math.max(1,dp(1)));p.topMargin=dp(5);p.bottomMargin=dp(3);body.addView(rule,p);}
  void place(){
   Window window=dialog.getWindow();if(window==null)return;if(!anchor.isAttachedToWindow()&&dialog.isShowing()){dialog.dismiss();return;}
   Rect safe=new Rect();anchor.getWindowVisibleDisplayFrame(safe);if(safe.width()<=0||safe.height()<=0)safe.set(0,0,a.getResources().getDisplayMetrics().widthPixels,a.getResources().getDisplayMetrics().heightPixels);
   int margin=dp(6),gap=dp(5),width=Math.max(1,Math.min(desiredWidth,safe.width()-2*margin));
   body.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(Math.max(1,safe.height()-2*margin),View.MeasureSpec.AT_MOST));
   int height=Math.max(1,Math.min(safe.height()-2*margin,body.getMeasuredHeight()));int[] at=new int[2];anchor.getLocationOnScreen(at);int left=at[0],right=left+anchor.getWidth(),top=at[1],bottom=top+anchor.getHeight();
   int y=bottom+gap;if(y+height>safe.bottom-margin&&top-gap-height>=safe.top+margin)y=top-gap-height;else if(y+height>safe.bottom-margin&&top-safe.top>safe.bottom-bottom)y=top-gap-height;
   int x=Math.max(safe.left+margin,Math.min(right-width,safe.right-margin-width));y=Math.max(safe.top+margin,Math.min(y,safe.bottom-margin-height));
   WindowManager.LayoutParams p=window.getAttributes();p.gravity=Gravity.TOP|Gravity.LEFT;p.width=width;p.height=height;p.x=x;p.y=y;window.setAttributes(p);
  }
  void show(){
   place();dialog.show();if(a instanceof MainActivity)((MainActivity)a).registerBack(dialog.getWindow(),()->body,()->false,dialog::dismiss);place();body.post(this::place);
   if((!(a instanceof MainActivity)||!((MainActivity)a).data.reduceMotion)&&android.animation.ValueAnimator.areAnimatorsEnabled()){body.setAlpha(0);body.setScaleX(.96f);body.setScaleY(.96f);body.animate().alpha(1).scaleX(1).scaleY(1).setDuration(145).start();}
  }
 }
 /** Compact two-column options; selected state remains obvious. */
 static void floatingOptions(Floating f,String[] labels,String[] glyphs,int selected,IntConsumer changed){
  for(int i=0;i<labels.length;i+=2){LinearLayout row=ScriptTools.row(f.a);for(int j=i;j<Math.min(i+2,labels.length);j++){
   final int k=j;boolean active=k==selected;TextView option=ScriptTools.t(f.a,labels[k],13,active?MainActivity.ON_ACCENT:MainActivity.TEXT,true);option.setGravity(Gravity.CENTER);option.setMaxLines(2);option.setPadding(f.dp(3),0,f.dp(3),0);option.setBackground(ScriptTools.shape(f.a,active?MainActivity.GOLD:MainActivity.SURFACE,active?0:MainActivity.LINE,9));if(glyphs!=null&&glyphs.length==labels.length)IconGlyph.apply(option,glyphs[k],active?MainActivity.ON_ACCENT:MainActivity.TEXT,16,true);option.setSelected(active);option.setContentDescription(labels[k]+(active?", selected":""));option.setFocusable(true);option.setOnClickListener(v->{f.dialog.dismiss();if(changed!=null&&k!=selected)changed.accept(k);});ScriptTools.press(f.a,option);
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,touch(f.a),1);if(j>i)p.leftMargin=f.dp(4);row.addView(option,p);
  }if(i+1==labels.length)row.addView(new View(f.a),new LinearLayout.LayoutParams(0,1,1));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,touch(f.a));if(i>0)p.topMargin=f.dp(4);f.body.addView(row,p);}
 }
 static void chooseFloating(Activity a,View anchor,String title,String[] labels,String[] glyphs,int selected,IntConsumer changed){
  if(labels==null||labels.length==0)return;Floating f=new Floating(a,anchor,ScriptTools.dp(a,250),title);TextView heading=ScriptTools.t(a,title,13,MainActivity.MUTED,false);heading.setGravity(Gravity.CENTER);f.body.addView(heading,new LinearLayout.LayoutParams(-1,-2));f.divider();floatingOptions(f,labels,glyphs,selected,changed);f.show();
 }
 static AnimatedSegments iconGroup(Activity a,String[] labels,String[] glyphs,int selected,IntConsumer changed){
  String[] blank=new String[labels.length];Arrays.fill(blank,"");
  return new AnimatedSegments(a,blank,glyphs,selected,changed).setContentDescriptions(labels);
 }
 static void choose(Activity a,String title,String[] labels,String[] glyphs,int selected,boolean iconsOnly,IntConsumer changed){
  if(labels==null||labels.length==0)return;
  if(iconsOnly&&glyphs!=null&&labels.length>1){
   ScriptTools.Window w=open(a,title,210);
   AnimatedSegments group=iconGroup(a,labels,glyphs,selected,i->{w.d.dismiss();if(changed!=null)changed.accept(i);}).setSelectionActionAfterAnimation(true);
   ScriptTools.add(w.body,group,4);
   group.setLayoutParams(new LinearLayout.LayoutParams(-1,touch(a)));
   TextView current=ScriptTools.t(a,labels[Math.max(0,Math.min(labels.length-1,selected))],13,MainActivity.MUTED,false);current.setGravity(Gravity.CENTER);ScriptTools.add(w.body,current,7);return;
  }
  int cols=labels.length<3?labels.length:2,rows=(labels.length+cols-1)/cols;
  ScriptTools.Window w=open(a,title,Math.min(530,125+rows*58));
  for(int i=0;i<labels.length;i+=cols){
   LinearLayout row=ScriptTools.row(a);row.setGravity(Gravity.CENTER_VERTICAL);
   for(int j=0;j<cols;j++){
    if(i+j>=labels.length){row.addView(new View(a),new LinearLayout.LayoutParams(0,touch(a),1));continue;}
    final int k=i+j;boolean active=k==selected;
    TextView option=ScriptTools.t(a,labels[k],14,active?MainActivity.ON_ACCENT:MainActivity.TEXT,true);
    option.setGravity(Gravity.CENTER);option.setMinHeight(touch(a));option.setPadding(ScriptTools.dp(a,6),0,ScriptTools.dp(a,6),0);option.setMaxLines(2);
    option.setBackground(ScriptTools.shape(a,active?MainActivity.GOLD:MainActivity.PANEL,active?0:MainActivity.LINE,active?8:15));
    if(glyphs!=null&&glyphs.length==labels.length&&glyphs[k]!=null)IconGlyph.apply(option,glyphs[k],active?MainActivity.ON_ACCENT:MainActivity.TEXT,18,true);
    option.setSelected(active);option.setContentDescription(labels[k]+(active?", selected":""));option.setFocusable(true);
    option.setOnClickListener(v->{w.d.dismiss();if(changed!=null&&k!=selected)changed.accept(k);});ScriptTools.press(a,option);
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,touch(a),1);if(j>0)p.leftMargin=ScriptTools.space(a,5);row.addView(option,p);
   }
   ScriptTools.add(w.body,row,5);
  }
 }
}
