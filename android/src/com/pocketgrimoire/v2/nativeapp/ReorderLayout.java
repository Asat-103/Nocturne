package com.pocketgrimoire.v2.nativeapp;
import android.content.ClipData;
import android.graphics.Rect;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;
import java.util.function.Consumer;
/** Stable views, native drag shadow and touch-position reflow. Never restarts an Activity during a drag. */
final class ReorderLayout extends ViewGroup {
 final MainActivity activity;final int columns,cellHeight,gap;final boolean movableLast;final Consumer<List<String>> committed;
 final ArrayList<String> order=new ArrayList<>();final HashMap<String,View> tiles=new HashMap<>();
 ArrayList<String> before;String dragged;boolean accepted;
 ReorderLayout(MainActivity a,int columns,int cellDp,boolean movableLast,Consumer<List<String>> commit){super(a);activity=a;this.columns=columns;this.cellHeight=a.dp(cellDp);this.gap=a.dp(6);this.movableLast=movableLast;committed=commit;setClipChildren(false);}
 void addTile(String key,View tile,View handle,boolean move){
  order.add(key);tiles.put(key,tile);addView(tile);activity.pressFeedback(tile);if(handle!=tile)activity.pressFeedback(handle);
  if(move){
   handle.setOnLongClickListener(v->{hapticFeedback();return tile.startDragAndDrop(ClipData.newPlainText("Script",key),new View.DragShadowBuilder(tile),key,0);});
   if(handle!=tile){if(handle.getContentDescription()==null||handle.getContentDescription().length()==0)handle.setContentDescription("Hold to reorder script");handle.setOnTouchListener(new View.OnTouchListener(){float startX,startY;boolean active;public boolean onTouch(View v,android.view.MotionEvent e){
    int action=e.getActionMasked();
    if(action==MotionEvent.ACTION_DOWN){startX=e.getRawX();startY=e.getRawY();active=false;v.getParent().requestDisallowInterceptTouchEvent(true);v.setPressed(true);return true;}
    if(action==MotionEvent.ACTION_MOVE&&!active&&Math.hypot(e.getRawX()-startX,e.getRawY()-startY)>activity.dp(5)){active=true;v.setPressed(false);hapticFeedback();if(!tile.startDragAndDrop(ClipData.newPlainText("Script",key),new View.DragShadowBuilder(tile),key,0)){active=false;v.getParent().requestDisallowInterceptTouchEvent(false);}return true;}
    if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){v.setPressed(false);v.getParent().requestDisallowInterceptTouchEvent(false);if(action==MotionEvent.ACTION_UP&&!active)v.performClick();return true;}
    return true;
   }});}
   View.AccessibilityDelegate moveDelegate=new View.AccessibilityDelegate(){
    @Override public void onInitializeAccessibilityNodeInfo(View host,AccessibilityNodeInfo i){super.onInitializeAccessibilityNodeInfo(host,i);i.addAction(new AccessibilityNodeInfo.AccessibilityAction(0x1021020,"Move earlier"));i.addAction(new AccessibilityNodeInfo.AccessibilityAction(0x1021021,"Move later"));}
    @Override public boolean performAccessibilityAction(View host,int action,android.os.Bundle args){if(action==0x1021020||action==0x1021021){int i=order.indexOf(key),j=i+(action==0x1021020?-1:1);if(j>=0&&j<moveLimit()){reflow(i,j);commit();return true;}return false;}return super.performAccessibilityAction(host,action,args);}
   };tile.setAccessibilityDelegate(moveDelegate);if(handle!=tile)handle.setAccessibilityDelegate(moveDelegate);
  }
 }
 void hapticFeedback(){if(activity.data.haptics)performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);}
 int moveLimit(){return movableLast?order.size():Math.max(0,order.size()-1);}
 void commit(){ArrayList<String> out=new ArrayList<>(order);out.remove("@manage");committed.accept(out);}
 int widthCell(){return Math.max(1,(getMeasuredWidth()-gap*(columns-1))/columns);}
 int leftAt(int i){return (i%columns)*(widthCell()+gap);}
 int topAt(int i){return (i/columns)*(cellHeight+gap);}
 @Override protected void onMeasure(int w,int h){int width=MeasureSpec.getSize(w);int rows=(order.size()+columns-1)/columns;setMeasuredDimension(width,Math.max(0,rows*(cellHeight+gap)-gap));int sizeW=MeasureSpec.makeMeasureSpec(widthCell(),MeasureSpec.EXACTLY),sizeH=MeasureSpec.makeMeasureSpec(cellHeight,MeasureSpec.EXACTLY);for(View child:tiles.values())child.measure(sizeW,sizeH);}
 @Override protected void onLayout(boolean b,int l,int t,int r,int bottom){for(int i=0;i<order.size();i++){View child=tiles.get(order.get(i));int x=leftAt(i),y=topAt(i);child.layout(x,y,x+widthCell(),y+cellHeight);}}
 void reflow(int i,int j){if(i==j||i<0||j<0||i>=order.size()||j>=moveLimit())return;
  HashMap<String,float[]> old=new HashMap<>();for(String key:order){View v=tiles.get(key);old.put(key,new float[]{v.getX(),v.getY()});v.animate().cancel();}
  String key=order.remove(i);order.add(j,key);
  // Give space instantly in layout, then smoothly animate the old positions to the new positions.
  onLayout(false,getLeft(),getTop(),getRight(),getBottom());
  for(String k:order){View v=tiles.get(k);float[] pos=old.get(k);v.setTranslationX(activity.data.reduceMotion?0:pos[0]-v.getLeft());v.setTranslationY(activity.data.reduceMotion?0:pos[1]-v.getTop());if(!activity.data.reduceMotion)v.animate().translationX(0).translationY(0).setDuration(175).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}
 }
 @Override public boolean onDragEvent(DragEvent e){if(!(e.getLocalState() instanceof String)||!tiles.containsKey((String)e.getLocalState())||"@manage".equals(e.getLocalState()))return false;
  String key=(String)e.getLocalState();switch(e.getAction()){
   case DragEvent.ACTION_DRAG_STARTED:dragged=key;before=new ArrayList<>(order);accepted=false;tiles.get(key).setAlpha(.22f);return true;
   case DragEvent.ACTION_DRAG_LOCATION:
     if(!key.equals(dragged)||moveLimit()==0)return true;
     int col=Math.max(0,Math.min(columns-1,(int)(e.getX()/(widthCell()+gap)))),row=Math.max(0,(int)(e.getY()/(cellHeight+gap)));
     int to=Math.min(moveLimit()-1,row*columns+col),from=order.indexOf(key);if(from!=to){reflow(from,to);hapticFeedback();}return true;
   case DragEvent.ACTION_DROP:accepted=true;commit();return true;
   case DragEvent.ACTION_DRAG_ENDED:
     if(!accepted&&before!=null){order.clear();order.addAll(before);for(View v:tiles.values()){v.animate().cancel();v.setTranslationX(0);v.setTranslationY(0);}requestLayout();}
     tiles.get(key).setAlpha(1);if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);dragged=null;before=null;accepted=false;return true;
   default:return true;
  }
 }
}
