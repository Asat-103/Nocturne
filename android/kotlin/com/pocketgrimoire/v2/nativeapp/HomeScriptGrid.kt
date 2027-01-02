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
import android.widget.ScrollView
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
    // Packing can leave a different-sized tile over the same pointer after a
    // reorder. Require genuine pointer/scroll movement before accepting another
    // destination rather than oscillating at a stationary hover.
    private class ReflowGate {
        private var pointX=Float.NaN;private var pointY=Float.NaN
        private val hover=RectF()
        fun accept(x:Float,y:Float,target:RectF,threshold:Float):Boolean{
            if(!pointX.isNaN()&&(hover.contains(x,y)||Math.hypot((x-pointX).toDouble(),(y-pointY).toDouble())<threshold))return false
            pointX=x;pointY=y;hover.set(target)
            // Keep the last occupied destination locked until the finger has
            // really crossed out of it, including a narrow edge dead zone.
            hover.inset(-threshold*.25f,-threshold*.25f);hover.union(x,y)
            return true
        }
        fun reset(){pointX=Float.NaN;pointY=Float.NaN;hover.setEmpty()}
    }
    private val nativeGate=ReflowGate()
    // Home uses a local gesture so its originating View remains the touch target
    // when editing starts. Other editors retain their native drag-and-drop flow.
    private data class HomeDrag(val key:String,val original:ArrayList<String>,val anchorX:Float,val anchorY:Float,
        var rawX:Float,var rawY:Float,var moved:Boolean=false,val gate:ReflowGate=ReflowGate())
    private var homeDrag:HomeDrag?=null
    private val location=IntArray(2)
    private val autoScroll=Runnable{advanceHomeScroll()}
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
        bindMoveAccessibility(key,tile)
    }
    fun bindMoveAccessibility(key:String,tile:View){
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
    /** Remove only the Manage tile during hold-to-edit. Never detach the
     * held script View: Android continues delivering the same pointer. */
    fun removeManageTile(){
        val manage=tiles.remove("@manage")?:return
        order.remove("@manage");sizes.remove("@manage");removeView(manage);packing=pack();requestLayout()
    }

    fun bindHomeDrag(key:String,tile:View,enterEdit:()->Unit){
        var touching=false;var rawX=0f;var rawY=0f
        tile.setOnLongClickListener{
            if(homeDrag!=null)return@setOnLongClickListener false
            enterEdit()
            if(touching&&tile.isAttachedToWindow&&tile.width>0){
                tile.isPressed=false;tile.stateListAnimator=null;tile.animate().cancel()
                tile.scaleX=1f;tile.scaleY=1f
                tile.getLocationOnScreen(location)
                val anchorX=(rawX-location[0]).coerceIn(0f,tile.width.toFloat())
                val anchorY=(rawY-location[1]).coerceIn(0f,tile.height.toFloat())
                homeDrag=HomeDrag(key,ArrayList(order),anchorX,anchorY,rawX,rawY)
                tile.translationZ=activity.dp(12f).toFloat()
                tile.parent?.requestDisallowInterceptTouchEvent(true)
                positionHomeDrag();haptic()
            }
            true
        }
        tile.setOnTouchListener{v,e->
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{touching=true;rawX=e.rawX;rawY=e.rawY;false}
                MotionEvent.ACTION_MOVE->{
                    rawX=e.rawX;rawY=e.rawY
                    val drag=homeDrag
                    if(drag?.key!=key)false else{
                        drag.rawX=rawX;drag.rawY=rawY;drag.moved=true
                        moveHomeDrag();removeCallbacks(autoScroll);postOnAnimation(autoScroll);true
                    }
                }
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL,MotionEvent.ACTION_POINTER_DOWN->{
                    touching=false
                    val drag=homeDrag
                    if(drag?.key!=key)false else{
                        if(e.actionMasked==MotionEvent.ACTION_UP){drag.rawX=e.rawX;drag.rawY=e.rawY;if(drag.moved)moveHomeDrag()}
                        finishHomeDrag(e.actionMasked==MotionEvent.ACTION_UP&&insideHomeGrid(drag));v.isPressed=false;true
                    }
                }
                else->homeDrag?.key==key
            }
        }
    }
    private fun homeScroll():ScrollView?{
        var ancestor=parent
        while(ancestor is View){if(ancestor is ScrollView)return ancestor;ancestor=(ancestor as View).parent}
        return null
    }
    private fun insideHomeGrid(drag:HomeDrag):Boolean{
        getLocationOnScreen(location)
        val x=drag.rawX-location[0];val y=drag.rawY-location[1]
        if(x<0||x>=width||y<0||y>=height)return false
        homeScroll()?.let{sc->sc.getLocationOnScreen(location);if(drag.rawY<location[1]||drag.rawY>=location[1]+sc.height)return false}
        return true
    }
    private fun positionHomeDrag(){
        val drag=homeDrag?:return;val tile=tiles[drag.key]?:return
        getLocationOnScreen(location)
        tile.translationX=drag.rawX-location[0]-drag.anchorX-tile.left
        tile.translationY=drag.rawY-location[1]-drag.anchorY-tile.top
    }
    private fun moveHomeDrag(){
        val drag=homeDrag?:return;val tile=tiles[drag.key]?:return
        getLocationOnScreen(location)
        val from=order.indexOf(drag.key)
        val x=drag.rawX-location[0]-drag.anchorX+tile.width*.5f
        val y=drag.rawY-location[1]-drag.anchorY+tile.height*.5f
        val to=hit(x,y)
        if(from>=0&&to>=0&&from!=to&&drag.gate.accept(x,y,slotBounds(to),reflowThreshold())){reflow(from,to);haptic()}
        positionHomeDrag()
    }
    private fun advanceHomeScroll(){
        val drag=homeDrag?:return
        if(!drag.moved)return
        val sc=homeScroll()?:return;sc.getLocationOnScreen(location)
        val edge=activity.dp(46f).toFloat();val y=drag.rawY-location[1]
        val direction=when{y<edge->-1;y>sc.height-edge->1;else->0}
        if(direction==0||!sc.canScrollVertically(direction))return
        sc.scrollBy(0,direction*maxOf(1,activity.dp(7f)));moveHomeDrag();postOnAnimation(autoScroll)
    }
    private fun finishHomeDrag(drop:Boolean){
        val drag=homeDrag?:return;val tile=tiles[drag.key]?:return
        val oldX=tile.x;val oldY=tile.y;homeDrag=null;removeCallbacks(autoScroll)
        if(!drop){order.clear();order.addAll(drag.original);packing=pack()
            for(v in tiles.values){v.animate().cancel();v.translationX=0f;v.translationY=0f}
            onLayout(false,left,top,right,bottom);requestLayout()
        }else if(order!=drag.original)commit()
        tile.translationZ=0f;activity.pressFeedback(tile)
        tile.translationX=if(activity.data.reduceMotion)0f else oldX-tile.left
        tile.translationY=if(activity.data.reduceMotion)0f else oldY-tile.top
        if(!activity.data.reduceMotion)tile.animate().translationX(0f).translationY(0f).setDuration(180).start()
        parent?.requestDisallowInterceptTouchEvent(false)
    }
    override fun onDetachedFromWindow(){finishHomeDrag(false);removeCallbacks(autoScroll);super.onDetachedFromWindow()}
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
    private fun reflowThreshold()=maxOf(1f,minOf(activity.dp(14f).toFloat(),widthCell()*.18f,cellHeight*.18f))
    private fun leftOf(c:HomeGridPacking.Cell)=c.col*(widthCell()+gap)
    private fun topOf(c:HomeGridPacking.Cell)=c.row*(cellHeight+gap)
    private fun widthOf(c:HomeGridPacking.Cell)=c.width*widthCell()+(c.width-1)*gap
    private fun heightOf(c:HomeGridPacking.Cell)=c.height*cellHeight+(c.height-1)*gap
    private fun pack()=HomeGridPacking.pack(order,sizes,columns)
    private fun slotBounds(index:Int):RectF{
        val c=packing?.cells?.get(order[index])?:return RectF()
        val x=leftOf(c);val y=topOf(c)
        return RectF(x.toFloat(),y.toFloat(),(x+widthOf(c)).toFloat(),(y+heightOf(c)).toFloat())
    }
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
        positionHomeDrag()
    }
    fun reflow(from:Int,to:Int){
        if(from==to||from<0||to<0||from>=moveLimit()||to>=moveLimit())return
        val old=positions();val key=order.removeAt(from);order.add(to,key);packing=pack()
        onLayout(false,left,top,right,bottom);requestLayout()
        for(k in order){if(k==homeDrag?.key)continue;val v=tiles.getValue(k);val p=old.getValue(k)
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
            DragEvent.ACTION_DRAG_STARTED->{dragged=key;before=ArrayList(order);accepted=false;nativeGate.reset();tiles.getValue(key).alpha=.22f}
            DragEvent.ACTION_DRAG_LOCATION->{if(key==dragged){val from=order.indexOf(key);val to=hit(e.x,e.y);if(to>=0&&from!=to&&nativeGate.accept(e.x,e.y,slotBounds(to),reflowThreshold())){reflow(from,to);haptic()}}}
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
