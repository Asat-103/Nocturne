package com.pocketgrimoire.v2.nativeapp;

import android.content.ClipData;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;
import java.util.function.Consumer;

/** Responsive mixed-span script art grid. Local drag preserves exact order and restores on cancellation. */
final class HomeScriptGrid extends ViewGroup {
    final MainActivity activity;final int columns,cellHeight,gap;
    final Consumer<List<String>> committed;
    final ArrayList<String> order=new ArrayList<>();
    final HashMap<String,View> tiles=new HashMap<>();
    final HashMap<String,Integer> sizes=new HashMap<>();
    private HomeGridPacking.Layout layout;
    private ArrayList<String> before;
    private String dragged;
    private boolean accepted;
    private final Paint resizePaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private RectF resizingOutline;
    HomeScriptGrid(MainActivity h,int columns,int cellDp,Consumer<List<String>> commit){super(h);activity=h;this.columns=Math.max(1,columns);cellHeight=h.dp(cellDp);gap=h.dp(6);committed=commit;setClipChildren(false);}
    void addTile(String key,View tile,View handle,boolean move,int size){
        if(tiles.containsKey(key))throw new IllegalArgumentException("Duplicate script tile");
        order.add(key);tiles.put(key,tile);sizes.put(key,Math.max(1,Math.min(6,size)));addView(tile);activity.pressFeedback(tile);
        if(!move)return;
        View dragHandle=handle==null?tile:handle;
        dragHandle.setOnLongClickListener(v->{haptic();return tile.startDragAndDrop(ClipData.newPlainText("Script",""),new View.DragShadowBuilder(tile),key,0);});
        if(dragHandle!=tile){
            dragHandle.setOnTouchListener(new View.OnTouchListener(){
                float x,y;boolean active;
                public boolean onTouch(View v,android.view.MotionEvent e){
                    switch(e.getActionMasked()){
                        case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();active=false;v.getParent().requestDisallowInterceptTouchEvent(true);v.setPressed(true);return true;
                        case MotionEvent.ACTION_MOVE:if(!active&&Math.hypot(e.getRawX()-x,e.getRawY()-y)>activity.dp(5)){active=true;v.setPressed(false);haptic();if(!tile.startDragAndDrop(ClipData.newPlainText("Script",""),new View.DragShadowBuilder(tile),key,0)){active=false;v.getParent().requestDisallowInterceptTouchEvent(false);}}return true;
                        case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:v.setPressed(false);v.getParent().requestDisallowInterceptTouchEvent(false);if(e.getActionMasked()==MotionEvent.ACTION_UP&&!active)v.performClick();return true;
                        default:return true;
                    }
                }
            });
        }
        tile.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View v,AccessibilityNodeInfo i){super.onInitializeAccessibilityNodeInfo(v,i);i.addAction(new AccessibilityNodeInfo.AccessibilityAction(0x1021020,"Move earlier"));i.addAction(new AccessibilityNodeInfo.AccessibilityAction(0x1021021,"Move later"));}
            @Override public boolean performAccessibilityAction(View v,int action,android.os.Bundle args){if(action==0x1021020||action==0x1021021){int from=order.indexOf(key),to=from+(action==0x1021020?-1:1);if(to>=0&&to<moveLimit()){reflow(from,to);commit();return true;}return false;}return super.performAccessibilityAction(v,action,args);}
        });
    }
    void setSpan(String key,int size){
        if(!tiles.containsKey(key)||"@manage".equals(key)||size<1||size>6||Objects.equals(sizes.get(key),size))return;
        Map<String,float[]> old=new HashMap<>();for(String k:order){View v=tiles.get(k);old.put(k,new float[]{v.getX(),v.getY(),v.getWidth(),v.getHeight()});v.animate().cancel();}
        sizes.put(key,size);layout=pack();
        if(!isLaidOut()||getMeasuredWidth()==0){requestLayout();return;}
        for(String k:order){HomeGridPacking.Cell c=layout.cells.get(k);View v=tiles.get(k);v.measure(MeasureSpec.makeMeasureSpec(width(c),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(height(c),MeasureSpec.EXACTLY));}
        onLayout(false,getLeft(),getTop(),getRight(),getBottom());requestLayout();
        if(!activity.data.reduceMotion){for(String k:order){View v=tiles.get(k);float[] p=old.get(k);v.setScaleX(1);v.setScaleY(1);v.setTranslationX(p[0]-v.getLeft());v.setTranslationY(p[1]-v.getTop());v.animate().translationX(0).translationY(0).setDuration(180).start();}}
    }
    void setTileSize(String key,int size){setSpan(key,size);}
    static String sizeLabel(int size){return HomeGridPacking.sizeLabel(size);}
    /** A dedicated corner handle previews resizing without persisting until release. Click remains an accessible discrete action. */
    void bindResizeHandle(String key,View handle,java.util.function.IntConsumer onCommit){
        if(!tiles.containsKey(key)||"@manage".equals(key)||handle==null)throw new IllegalArgumentException("Invalid resize handle");
        handle.setOnTouchListener(new View.OnTouchListener(){
            float rawX,rawY,originX,originY,startW,startH;int original,preview;boolean moving;
            private void showOutline(float w,float h){resizingOutline=new RectF(originX,originY,originX+w,originY+h);invalidate();}
            private int closest(float w,float h){
                // Distances are in actual grid units, not screen pixels, so tall/short shapes behave consistently.
                float unitW=widthCell()+gap,unitH=cellHeight+gap;
                float x=(w+gap)/unitW,y=(h+gap)/unitH;
                int best=preview;float score=Float.MAX_VALUE;
                for(int n=1;n<=6;n++){if(HomeGridPacking.spanWidth(n)>columns)continue;float dx=x-HomeGridPacking.spanWidth(n),dy=y-HomeGridPacking.spanHeight(n),d=dx*dx+dy*dy;
                    if(n==preview)d-=.12f; // slight hysteresis prevents flickering across a boundary
                    if(d<score){best=n;score=d;}}
                return best;
            }
            @Override public boolean onTouch(View v,MotionEvent e){
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        if(!isLaidOut()||layout==null)return false;
                        rawX=e.getRawX();rawY=e.getRawY();original=preview=sizes.getOrDefault(key,1);moving=false;
                        HomeGridPacking.Cell c=layout.cells.get(key);originX=left(c);originY=top(c);startW=width(c);startH=height(c);
                        v.getParent().requestDisallowInterceptTouchEvent(true);v.setPressed(true);return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx=e.getRawX()-rawX,dy=e.getRawY()-rawY;
                        if(!moving&&Math.hypot(dx,dy)<activity.dp(4))return true;
                        moving=true;v.setPressed(false);
                        float w=Math.max(widthCell(),Math.min(widthCell()*(float)Math.min(3,columns)+gap*(Math.min(3,columns)-1),startW+dx)),h=Math.max(cellHeight,Math.min(cellHeight*2f+gap,startH+dy));
                        int next=closest(w,h);if(next!=preview){preview=next;setSpan(key,next);haptic();}
                        // Follow raw movement continuously while actual legal bounds snap/reflow underneath.
                        HomeGridPacking.Cell q=layout.cells.get(key);originX=left(q);originY=top(q);showOutline(w,h);return true;
                    case MotionEvent.ACTION_UP:
                        v.setPressed(false);v.getParent().requestDisallowInterceptTouchEvent(false);resizingOutline=null;invalidate();
                        if(!moving){v.performClick();return true;}
                        if(preview!=original){try{onCommit.accept(preview);}catch(RuntimeException failure){setSpan(key,original);activity.toast("Script size could not be saved");}}return true;
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);v.getParent().requestDisallowInterceptTouchEvent(false);resizingOutline=null;invalidate();if(preview!=original)setSpan(key,original);return true;
                    default:return true;
                }
            }
        });
    }
    @Override protected void dispatchDraw(Canvas canvas){super.dispatchDraw(canvas);if(resizingOutline!=null){resizePaint.setStyle(Paint.Style.FILL);resizePaint.setColor((MainActivity.GOLD&0x00ffffff)|0x17000000);canvas.drawRoundRect(resizingOutline,activity.dp(10),activity.dp(10),resizePaint);resizePaint.setStyle(Paint.Style.STROKE);resizePaint.setStrokeWidth(activity.dp(2));resizePaint.setColor(MainActivity.GOLD);canvas.drawRoundRect(resizingOutline,activity.dp(10),activity.dp(10),resizePaint);}}

    int moveLimit(){return order.contains("@manage")?order.size()-1:order.size();}
    void commit(){ArrayList<String> out=new ArrayList<>(order);out.remove("@manage");committed.accept(out);}
    void haptic(){if(activity.data.haptics)performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);}
    private int widthCell(){return Math.max(1,(getMeasuredWidth()-gap*(columns-1))/columns);}
    private int left(HomeGridPacking.Cell c){return c.col*(widthCell()+gap);}
    private int top(HomeGridPacking.Cell c){return c.row*(cellHeight+gap);}
    private int width(HomeGridPacking.Cell c){return c.width*widthCell()+(c.width-1)*gap;}
    private int height(HomeGridPacking.Cell c){return c.height*cellHeight+(c.height-1)*gap;}
    private HomeGridPacking.Layout pack(){return HomeGridPacking.pack(order,sizes,columns);}
    @Override protected void onMeasure(int w,int h){layout=pack();int height=Math.max(0,layout.rows*(cellHeight+gap)-gap);setMeasuredDimension(MeasureSpec.getSize(w),height);for(String key:order){HomeGridPacking.Cell c=layout.cells.get(key);tiles.get(key).measure(MeasureSpec.makeMeasureSpec(width(c),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(height(c),MeasureSpec.EXACTLY));}}
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){if(layout==null)layout=pack();for(String key:order){HomeGridPacking.Cell c=layout.cells.get(key);int x=left(c),y=top(c);tiles.get(key).layout(x,y,x+width(c),y+height(c));}}
    void reflow(int from,int to){
        if(from==to||from<0||to<0||from>=moveLimit()||to>=moveLimit())return;
        Map<String,float[]> old=new HashMap<>();for(String key:order){View v=tiles.get(key);old.put(key,new float[]{v.getX(),v.getY()});v.animate().cancel();}
        String key=order.remove(from);order.add(to,key);layout=pack();onLayout(false,getLeft(),getTop(),getRight(),getBottom());requestLayout();
        for(String k:order){View v=tiles.get(k);float[] p=old.get(k);v.setTranslationX(activity.data.reduceMotion?0:p[0]-v.getLeft());v.setTranslationY(activity.data.reduceMotion?0:p[1]-v.getTop());if(!activity.data.reduceMotion)v.animate().translationX(0).translationY(0).setDuration(180).start();}
    }
    private int hit(float x,float y){
        if(layout==null)return -1;int nearest=-1;float best=Float.MAX_VALUE;
        for(int i=0;i<moveLimit();i++){HomeGridPacking.Cell c=layout.cells.get(order.get(i));int l=left(c),t=top(c),r=l+width(c),b=t+height(c);if(x>=l&&x<r&&y>=t&&y<b)return i;float dx=x-(l+r)/2f,dy=y-(t+b)/2f,d=dx*dx+dy*dy;if(d<best){best=d;nearest=i;}}
        return nearest;
    }
    @Override public boolean onDragEvent(DragEvent e){
        if(!(e.getLocalState() instanceof String))return false;String key=(String)e.getLocalState();if(!tiles.containsKey(key)||"@manage".equals(key))return false;
        switch(e.getAction()){
            case DragEvent.ACTION_DRAG_STARTED:dragged=key;before=new ArrayList<>(order);accepted=false;tiles.get(key).setAlpha(.22f);return true;
            case DragEvent.ACTION_DRAG_LOCATION:if(key.equals(dragged)){int from=order.indexOf(key),to=hit(e.getX(),e.getY());if(to>=0&&from!=to){reflow(from,to);haptic();}}return true;
            case DragEvent.ACTION_DROP:accepted=true;commit();return true;
            case DragEvent.ACTION_DRAG_ENDED:if(!accepted&&before!=null){order.clear();order.addAll(before);layout=pack();for(View v:tiles.values()){v.animate().cancel();v.setTranslationX(0);v.setTranslationY(0);}requestLayout();}tiles.get(key).setAlpha(1);if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);dragged=null;before=null;accepted=false;return true;
            default:return true;
        }
    }
}
