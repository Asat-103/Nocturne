@file:Suppress("EXPOSED_PARAMETER_TYPE")

package com.pocketgrimoire.v2.nativeapp

import android.content.ClipData
import android.os.Bundle
import android.view.DragEvent
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import java.util.function.Consumer
import kotlin.math.hypot

/** Stable native drag/reorder view for equal-size script and tab controls.
 * The committed state, accessibility actions and cancellation semantics are
 * shared by every host; a drag never restarts the Activity. */
class ReorderLayout(
    @JvmField val activity:MainActivity,
    @JvmField val columns:Int,cellDp:Int,
    @JvmField val movableLast:Boolean,
    @JvmField val committed:Consumer<List<String>>
):ViewGroup(activity){
    @JvmField val cellHeight=activity.dp(cellDp.toFloat())
    @JvmField val gap=activity.dp(6f)
    @JvmField val order=ArrayList<String>()
    @JvmField val tiles=HashMap<String,View>()
    @JvmField var before:ArrayList<String>?=null
    @JvmField var dragged:String?=null
    @JvmField var accepted=false
    init{clipChildren=false}
    fun addTile(key:String,tile:View,handle:View,move:Boolean){
        order.add(key);tiles[key]=tile;addView(tile);activity.pressFeedback(tile)
        if(handle!==tile)activity.pressFeedback(handle)
        if(!move)return
        fun start()=tile.startDragAndDrop(ClipData.newPlainText("Script",key),View.DragShadowBuilder(tile),key,0)
        handle.setOnLongClickListener{hapticFeedback();start()}
        if(handle!==tile){
            if(handle.contentDescription.isNullOrEmpty())handle.contentDescription="Hold to reorder script"
            handle.setOnTouchListener(object:View.OnTouchListener{
                var startX=0f;var startY=0f;var active=false
                override fun onTouch(v:View,e:MotionEvent):Boolean{
                    when(e.actionMasked){
                        MotionEvent.ACTION_DOWN->{startX=e.rawX;startY=e.rawY;active=false;v.parent?.requestDisallowInterceptTouchEvent(true);v.isPressed=true}
                        MotionEvent.ACTION_MOVE->if(!active&&hypot((e.rawX-startX).toDouble(),(e.rawY-startY).toDouble())>activity.dp(5f)){
                            active=true;v.isPressed=false;hapticFeedback()
                            if(!start()){active=false;v.parent?.requestDisallowInterceptTouchEvent(false)}
                        }
                        MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{
                            v.isPressed=false;v.parent?.requestDisallowInterceptTouchEvent(false)
                            if(e.actionMasked==MotionEvent.ACTION_UP&&!active)v.performClick()
                        }
                    }
                    return true
                }
            })
        }
        val delegate=object:View.AccessibilityDelegate(){
            override fun onInitializeAccessibilityNodeInfo(host:View,i:AccessibilityNodeInfo){
                super.onInitializeAccessibilityNodeInfo(host,i)
                i.addAction(AccessibilityNodeInfo.AccessibilityAction(0x1021020,"Move earlier"))
                i.addAction(AccessibilityNodeInfo.AccessibilityAction(0x1021021,"Move later"))
            }
            override fun performAccessibilityAction(host:View,action:Int,args:Bundle?):Boolean{
                if(action==0x1021020||action==0x1021021){
                    val i=order.indexOf(key);val j=i+if(action==0x1021020)-1 else 1
                    if(j in 0 until moveLimit()){reflow(i,j);commit();return true}
                    return false
                }
                return super.performAccessibilityAction(host,action,args)
            }
        }
        tile.accessibilityDelegate=delegate;if(handle!==tile)handle.accessibilityDelegate=delegate
    }
    fun hapticFeedback(){if(activity.data.haptics)performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)}
    fun moveLimit()=if(movableLast)order.size else maxOf(0,order.size-1)
    fun commit(){val out=ArrayList(order);out.remove("@manage");committed.accept(out)}
    fun widthCell()=maxOf(1,(measuredWidth-gap*(columns-1))/columns)
    fun leftAt(i:Int)=i%columns*(widthCell()+gap)
    fun topAt(i:Int)=i/columns*(cellHeight+gap)
    override fun onMeasure(w:Int,h:Int){
        val width=MeasureSpec.getSize(w);val rows=(order.size+columns-1)/columns
        setMeasuredDimension(width,maxOf(0,rows*(cellHeight+gap)-gap))
        val sizeW=MeasureSpec.makeMeasureSpec(widthCell(),MeasureSpec.EXACTLY)
        val sizeH=MeasureSpec.makeMeasureSpec(cellHeight,MeasureSpec.EXACTLY)
        for(child in tiles.values)child.measure(sizeW,sizeH)
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        for(i in order.indices){val child=tiles.getValue(order[i]);val x=leftAt(i);val y=topAt(i);child.layout(x,y,x+widthCell(),y+cellHeight)}
    }
    fun reflow(i:Int,j:Int){
        if(i==j||i<0||j<0||i>=order.size||j>=moveLimit())return
        val old=HashMap<String,FloatArray>()
        for(key in order){val v=tiles.getValue(key);old[key]=floatArrayOf(v.x,v.y);v.animate().cancel()}
        val key=order.removeAt(i);order.add(j,key)
        onLayout(false,left,top,right,bottom)
        for(k in order){
            val v=tiles.getValue(k);val pos=old.getValue(k)
            v.translationX=if(activity.data.reduceMotion)0f else pos[0]-v.left
            v.translationY=if(activity.data.reduceMotion)0f else pos[1]-v.top
            if(!activity.data.reduceMotion)v.animate().translationX(0f).translationY(0f).setDuration(175).setInterpolator(DecelerateInterpolator()).start()
        }
    }
    override fun onDragEvent(e:DragEvent):Boolean{
        val key=e.localState as? String?:return false
        if(!tiles.containsKey(key)||key=="@manage")return false
        when(e.action){
            DragEvent.ACTION_DRAG_STARTED->{dragged=key;before=ArrayList(order);accepted=false;tiles.getValue(key).alpha=.22f}
            DragEvent.ACTION_DRAG_LOCATION->{
                if(key!=dragged||moveLimit()==0)return true
                val col=(e.x/(widthCell()+gap)).toInt().coerceIn(0,columns-1)
                val row=maxOf(0,(e.y/(cellHeight+gap)).toInt())
                val to=minOf(moveLimit()-1,row*columns+col);val from=order.indexOf(key)
                if(from!=to){reflow(from,to);hapticFeedback()}
            }
            DragEvent.ACTION_DROP->{accepted=true;commit()}
            DragEvent.ACTION_DRAG_ENDED->{
                val prior=before
                if(!accepted&&prior!=null){order.clear();order.addAll(prior);for(v in tiles.values){v.animate().cancel();v.translationX=0f;v.translationY=0f};requestLayout()}
                tiles.getValue(key).alpha=1f;parent?.requestDisallowInterceptTouchEvent(false);dragged=null;before=null;accepted=false
            }
        }
        return true
    }
}
