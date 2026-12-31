package com.pocketgrimoire.v2.nativeapp

import android.content.ClipData
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.DragEvent
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import java.util.function.Consumer
import java.util.function.IntConsumer

/** Responsive, local native mixed-span layout. Resize preview and drag state
 * never write preferences until release; cancellation restores prior geometry. */
internal class HomeScriptGrid(
    @JvmField val activity:MainActivity,columns:Int,cellDp:Int,@JvmField val committed:Consumer<List<String>>
):ViewGroup(activity){
    companion object { @JvmStatic fun sizeLabel(size:Int)=HomeGridPacking.sizeLabel(size) }
    @JvmField val columns=maxOf(1,columns)
    @JvmField val cellHeight=activity.dp(cellDp.toFloat())
    @JvmField val gap=activity.dp(6f)
    @JvmField val order=ArrayList<String>()
    @JvmField val tiles=HashMap<String,View>()
    @JvmField val sizes=HashMap<String,Int>()
    private var packing:HomeGridPacking.Layout?=null
    private var before:ArrayList<String>?=null
    private var dragged:String?=null
    private var accepted=false
    private val resizePaint=Paint(Paint.ANTI_ALIAS_FLAG)
    private var resizingOutline:RectF?=null
    init{clipChildren=false}

    fun addTile(key:String,tile:View,handle:View?,move:Boolean,size:Int){
        require(!tiles.containsKey(key)){"Duplicate script tile"}
        order.add(key);tiles[key]=tile;sizes[key]=size.coerceIn(1,6);addView(tile);activity.pressFeedback(tile)
        if(!move)return
        val dragHandle=handle?:tile
        fun start():Boolean=tile.startDragAndDrop(ClipData.newPlainText("Script",""),View.DragShadowBuilder(tile),key,0)
        dragHandle.setOnLongClickListener{haptic();start()}
        if(dragHandle!==tile)dragHandle.setOnTouchListener(object:View.OnTouchListener{
            var x=0f;var y=0f;var active=false
            override fun onTouch(v:View,e:MotionEvent):Boolean{
                when(e.actionMasked){
                    MotionEvent.ACTION_DOWN->{x=e.rawX;y=e.rawY;active=false;v.parent?.requestDisallowInterceptTouchEvent(true);v.isPressed=true}
                    MotionEvent.ACTION_MOVE->{
                        if(!active&&Math.hypot((e.rawX-x).toDouble(),(e.rawY-y).toDouble())>activity.dp(5f)){
                            active=true;v.isPressed=false;haptic()
                            if(!start()){active=false;v.parent?.requestDisallowInterceptTouchEvent(false)}
                        }
                    }
                    MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{v.isPressed=false;v.parent?.requestDisallowInterceptTouchEvent(false);if(e.actionMasked==MotionEvent.ACTION_UP&&!active)v.performClick()}
                };return true
            }
        })
        tile.accessibilityDelegate=object:View.AccessibilityDelegate(){
            override fun onInitializeAccessibilityNodeInfo(v:View,i:AccessibilityNodeInfo){
                super.onInitializeAccessibilityNodeInfo(v,i)
                i.addAction(AccessibilityNodeInfo.AccessibilityAction(0x1021020,"Move earlier"));i.addAction(AccessibilityNodeInfo.AccessibilityAction(0x1021021,"Move later"))
            }
            override fun performAccessibilityAction(v:View,action:Int,args:Bundle?):Boolean{
                if(action==0x1021020||action==0x1021021){
                    val from=order.indexOf(key);val to=from+if(action==0x1021020)-1 else 1
                    if(to>=0&&to<moveLimit()){reflow(from,to);commit();return true}
                    return false
                }
                return super.performAccessibilityAction(v,action,args)
            }
        }
    }
    fun setSpan(key:String,size:Int){
        if(!tiles.containsKey(key)||key=="@manage"||size !in 1..6||sizes[key]==size)return
        val old=positions();sizes[key]=size;packing=pack()
        if(!isLaidOut||measuredWidth==0){requestLayout();return}
        measureTiles();onLayout(false,left,top,right,bottom);requestLayout()
        if(!activity.data.reduceMotion){
            for(k in order){
                val v=tiles.getValue(k);val p=old.getValue(k)
                v.scaleX=1f;v.scaleY=1f;v.translationX=p[0]-v.left;v.translationY=p[1]-v.top
                v.animate().translationX(0f).translationY(0f).setDuration(180).start()
            }
        }
    }
    fun setTileSize(key:String,size:Int)=setSpan(key,size)
    private fun positions():Map<String,FloatArray>{
        val out=HashMap<String,FloatArray>()
        for(k in order){val v=tiles.getValue(k);out[k]=floatArrayOf(v.x,v.y);v.animate().cancel()}
        return out
    }
    fun bindResizeHandle(key:String,handle:View?,onCommit:IntConsumer){
        require(tiles.containsKey(key)&&key!="@manage"&&handle!=null){"Invalid resize handle"}
        handle.setOnTouchListener(object:View.OnTouchListener{
            var rawX=0f;var rawY=0f;var originX=0f;var originY=0f;var startW=0f;var startH=0f
            var original=0;var preview=0;var moving=false
            fun showOutline(w:Float,h:Float){resizingOutline=RectF(originX,originY,originX+w,originY+h);invalidate()}
            fun closest(w:Float,h:Float):Int{
                val unitW=widthCell()+gap;val unitH=cellHeight+gap
                val x=(w+gap)/unitW;val y=(h+gap)/unitH
                var best=preview;var score=Float.MAX_VALUE
                for(n in 1..6){
                    if(HomeGridPacking.spanWidth(n)>columns)continue
                    val dx=x-HomeGridPacking.spanWidth(n);val dy=y-HomeGridPacking.spanHeight(n)
                    val d=dx*dx+dy*dy-if(n==preview).12f else 0f
                    if(d<score){best=n;score=d}
                }
                return best
            }
            override fun onTouch(v:View,e:MotionEvent):Boolean{
                when(e.actionMasked){
                    MotionEvent.ACTION_DOWN->{
                        if(!isLaidOut||packing==null)return false
                        rawX=e.rawX;rawY=e.rawY;original=sizes[key]?:1;preview=original;moving=false
                        val c=packing!!.cells.getValue(key)
                        originX=leftOf(c).toFloat();originY=topOf(c).toFloat();startW=widthOf(c).toFloat();startH=heightOf(c).toFloat()
                        v.parent?.requestDisallowInterceptTouchEvent(true);v.isPressed=true
                    }
                    MotionEvent.ACTION_MOVE->{
                        val dx=e.rawX-rawX;val dy=e.rawY-rawY
                        if(!moving&&Math.hypot(dx.toDouble(),dy.toDouble())<activity.dp(4f))return true
                        moving=true;v.isPressed=false
                        val w=maxOf(widthCell().toFloat(),minOf(widthCell()*minOf(3,columns).toFloat()+gap*(minOf(3,columns)-1),startW+dx))
                        val h=maxOf(cellHeight.toFloat(),minOf(cellHeight*2f+gap,startH+dy))
                        val next=closest(w,h);if(next!=preview){preview=next;setSpan(key,next);haptic()}
                        val q=packing!!.cells.getValue(key);originX=leftOf(q).toFloat();originY=topOf(q).toFloat();showOutline(w,h)
                    }
                    MotionEvent.ACTION_UP->{
                        v.isPressed=false;v.parent?.requestDisallowInterceptTouchEvent(false);resizingOutline=null;invalidate()
                        if(!moving){v.performClick();return true}
                        if(preview!=original){try{onCommit.accept(preview)}catch(_:RuntimeException){setSpan(key,original);activity.toast("Script size could not be saved")}}
                    }
                    MotionEvent.ACTION_CANCEL->{
                        v.isPressed=false;v.parent?.requestDisallowInterceptTouchEvent(false);resizingOutline=null;invalidate();if(preview!=original)setSpan(key,original)
                    }
                };return true
            }
        })
    }
    override fun dispatchDraw(canvas:Canvas){
        super.dispatchDraw(canvas);resizingOutline?.let{outline->
            val radius=activity.dp(10f).toFloat()
            resizePaint.style=Paint.Style.FILL;resizePaint.color=(MainActivity.GOLD and 0x00ffffff) or 0x17000000;canvas.drawRoundRect(outline,radius,radius,resizePaint)
            resizePaint.style=Paint.Style.STROKE;resizePaint.strokeWidth=activity.dp(2f).toFloat();resizePaint.color=MainActivity.GOLD
            canvas.drawRoundRect(outline,radius,radius,resizePaint)
        }
    }
    fun moveLimit()=if("@manage" in order)order.size-1 else order.size
    fun commit(){val out=ArrayList(order);out.remove("@manage");committed.accept(out)}
    fun haptic(){if(activity.data.haptics)performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)}
    private fun widthCell()=maxOf(1,(measuredWidth-gap*(columns-1))/columns)
    private fun leftOf(c:HomeGridPacking.Cell)=c.col*(widthCell()+gap)
    private fun topOf(c:HomeGridPacking.Cell)=c.row*(cellHeight+gap)
    private fun widthOf(c:HomeGridPacking.Cell)=c.width*widthCell()+(c.width-1)*gap
    private fun heightOf(c:HomeGridPacking.Cell)=c.height*cellHeight+(c.height-1)*gap
    private fun pack()=HomeGridPacking.pack(order,sizes,columns)
    private fun measureTiles(){
        val layout=packing?:return
        for(k in order){val c=layout.cells.getValue(k);tiles.getValue(k).measure(MeasureSpec.makeMeasureSpec(widthOf(c),MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(heightOf(c),MeasureSpec.EXACTLY))}
    }
    override fun onMeasure(w:Int,h:Int){
        val layout=pack();packing=layout
        val height=maxOf(0,layout.rows*(cellHeight+gap)-gap);setMeasuredDimension(MeasureSpec.getSize(w),height);measureTiles()
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        val layout=packing?:pack().also{packing=it}
        for(k in order){val c=layout.cells.getValue(k);val x=leftOf(c);val y=topOf(c);tiles.getValue(k).layout(x,y,x+widthOf(c),y+heightOf(c))}
    }
    fun reflow(from:Int,to:Int){
        if(from==to||from<0||to<0||from>=moveLimit()||to>=moveLimit())return
        val old=positions();val key=order.removeAt(from);order.add(to,key);packing=pack()
        onLayout(false,left,top,right,bottom);requestLayout()
        for(k in order){val v=tiles.getValue(k);val p=old.getValue(k)
            v.translationX=if(activity.data.reduceMotion)0f else p[0]-v.left;v.translationY=if(activity.data.reduceMotion)0f else p[1]-v.top
            if(!activity.data.reduceMotion)v.animate().translationX(0f).translationY(0f).setDuration(180).start()
        }
    }
    private fun hit(x:Float,y:Float):Int{
        val layout=packing?:return -1
        var nearest=-1;var best=Float.MAX_VALUE
        for(i in 0 until moveLimit()){
            val c=layout.cells.getValue(order[i]);val l=leftOf(c);val t=topOf(c);val r=l+widthOf(c);val b=t+heightOf(c)
            if(x>=l&&x<r&&y>=t&&y<b)return i
            val dx=x-(l+r)/2f;val dy=y-(t+b)/2f;val d=dx*dx+dy*dy
            if(d<best){best=d;nearest=i}
        };return nearest
    }
    override fun onDragEvent(e:DragEvent):Boolean{
        val key=e.localState as? String?:return false
        if(!tiles.containsKey(key)||key=="@manage")return false
        when(e.action){
            DragEvent.ACTION_DRAG_STARTED->{dragged=key;before=ArrayList(order);accepted=false;tiles.getValue(key).alpha=.22f}
            DragEvent.ACTION_DRAG_LOCATION->{if(key==dragged){val from=order.indexOf(key);val to=hit(e.x,e.y);if(to>=0&&from!=to){reflow(from,to);haptic()}}}
            DragEvent.ACTION_DROP->{accepted=true;commit()}
            DragEvent.ACTION_DRAG_ENDED->{
                val prior=before
                if(!accepted&&prior!=null){order.clear();order.addAll(prior);packing=pack();for(v in tiles.values){v.animate().cancel();v.translationX=0f;v.translationY=0f};requestLayout()}
                tiles.getValue(key).alpha=1f;parent?.requestDisallowInterceptTouchEvent(false);dragged=null;before=null;accepted=false
            }
        }
        return true
    }
}
