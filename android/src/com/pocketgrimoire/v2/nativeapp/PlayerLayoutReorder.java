package com.pocketgrimoire.v2.nativeapp;
import android.content.ClipData;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ScrollView;
import java.util.*;
import java.util.function.Consumer;

/** Variable-height native control preview: measured row heights, no unused fixed-cell space. */
final class PlayerLayoutReorder extends ViewGroup {
    final MainActivity activity;final int gap;final Consumer<List<String>> changed;
    final ArrayList<String> order=new ArrayList<>();
    private final Map<String,View> tiles=new LinkedHashMap<>();
    private ArrayList<String> before;
    private boolean accepted;
    PlayerLayoutReorder(MainActivity h,Consumer<List<String>> change){super(h);activity=h;gap=h.dp(6);changed=change;setClipChildren(false);}
    void addTile(String key,View tile,View handle,boolean move){
        order.add(key);tiles.put(key,tile);addView(tile);activity.pressFeedback(tile);
        if(!move)return;
        handle.setOnLongClickListener(v->{buzz();return tile.startDragAndDrop(ClipData.newPlainText("Control",""),new View.DragShadowBuilder(tile),key,0);});
        if(handle!=tile)handle.setOnTouchListener(new View.OnTouchListener(){float x,y;boolean active;
            public boolean onTouch(View v,MotionEvent e){
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();active=false;v.getParent().requestDisallowInterceptTouchEvent(true);v.setPressed(true);return true;
                    case MotionEvent.ACTION_MOVE:if(!active&&Math.hypot(e.getRawX()-x,e.getRawY()-y)>activity.dp(5)){active=true;v.setPressed(false);buzz();if(!tile.startDragAndDrop(ClipData.newPlainText("Control",""),new View.DragShadowBuilder(tile),key,0)){active=false;v.getParent().requestDisallowInterceptTouchEvent(false);}}return true;
                    case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:v.setPressed(false);v.getParent().requestDisallowInterceptTouchEvent(false);if(e.getActionMasked()==MotionEvent.ACTION_UP&&!active)v.performClick();return true;
                    default:return true;
                }
            }});
        tile.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View v,AccessibilityNodeInfo i){super.onInitializeAccessibilityNodeInfo(v,i);i.addAction(new AccessibilityNodeInfo.AccessibilityAction(0x1021020,"Move earlier"));i.addAction(new AccessibilityNodeInfo.AccessibilityAction(0x1021021,"Move later"));}
            @Override public boolean performAccessibilityAction(View v,int action,android.os.Bundle args){if(action==0x1021020||action==0x1021021){int from=order.indexOf(key),to=from+(action==0x1021020?-1:1);if(to>=0&&to<order.size()){reflow(from,to);commit();return true;}return false;}return super.performAccessibilityAction(v,action,args);}
        });
    }
    private void buzz(){if(activity.data.haptics)performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);}
    @Override protected void onMeasure(int width,int height){int w=MeasureSpec.getSize(width),sum=0;for(String key:order){View tile=tiles.get(key);tile.measure(MeasureSpec.makeMeasureSpec(w,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));sum+=tile.getMeasuredHeight()+gap;}setMeasuredDimension(w,Math.max(0,sum-gap));}
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){int y=0;for(String key:order){View tile=tiles.get(key);int h=tile.getMeasuredHeight();tile.layout(0,y,getMeasuredWidth(),y+h);y+=h+gap;}}
    void commit(){changed.accept(new ArrayList<>(order));}
    void reflow(int from,int to){
        if(from==to||from<0||to<0||from>=order.size()||to>=order.size())return;
        Map<String,Float> previous=new HashMap<>();for(String key:order){View tile=tiles.get(key);previous.put(key,tile.getY());tile.animate().cancel();}
        String key=order.remove(from);order.add(to,key);onLayout(false,getLeft(),getTop(),getRight(),getBottom());
        for(String k:order){View tile=tiles.get(k);tile.setTranslationY(activity.data.reduceMotion?0:previous.get(k)-tile.getTop());if(!activity.data.reduceMotion)tile.animate().translationY(0).setDuration(180).start();}
    }
    private int hit(float y){for(int i=0;i<order.size();i++){View tile=tiles.get(order.get(i));if(y<tile.getBottom()+gap/2f)return i;}return order.size()-1;}
    private void edgeScroll(float y){
        ViewParent p=getParent();while(p!=null&&!(p instanceof ScrollView))p=p.getParent();if(!(p instanceof ScrollView))return;
        ScrollView sc=(ScrollView)p;int[] gridLoc=new int[2],scrollLoc=new int[2];getLocationOnScreen(gridLoc);sc.getLocationOnScreen(scrollLoc);
        float local=gridLoc[1]+y-scrollLoc[1],edge=activity.dp(50);
        if(local<edge)sc.scrollBy(0,-activity.dp(12));else if(local>sc.getHeight()-edge)sc.scrollBy(0,activity.dp(12));
    }
    @Override public boolean onDragEvent(DragEvent e){
        if(!(e.getLocalState() instanceof String)||!tiles.containsKey((String)e.getLocalState()))return false;String key=(String)e.getLocalState();View tile=tiles.get(key);
        switch(e.getAction()){
            case DragEvent.ACTION_DRAG_STARTED:before=new ArrayList<>(order);accepted=false;tile.setAlpha(.2f);return true;
            case DragEvent.ACTION_DRAG_LOCATION:edgeScroll(e.getY());int from=order.indexOf(key),to=hit(e.getY());if(to>=0&&from!=to){reflow(from,to);buzz();}return true;
            case DragEvent.ACTION_DROP:accepted=true;commit();return true;
            case DragEvent.ACTION_DRAG_ENDED:if(!accepted&&before!=null){order.clear();order.addAll(before);for(View v:tiles.values()){v.animate().cancel();v.setTranslationY(0);}requestLayout();}tile.setAlpha(1);if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);before=null;accepted=false;return true;
            default:return true;
        }
    }
}
