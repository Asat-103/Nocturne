package com.pocketgrimoire.v2.nativeapp

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Path
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import kotlin.math.abs
import kotlin.math.hypot

/** Owns the four-edge rail layout, gold clipping geometry and long-press reorder state.
 * A pane's content and privacy lifecycle remain in the activity. */
internal class PullRailGeometry(private val h:MainActivity){
    private val removal=PullRemovalTarget(h)
    companion object {
        fun positionsFor(h:MainActivity):Map<String,Int>{
            val saved=h.uiPersonalization.pullPositions()
            val current=AdaptiveWindow.of(h)
            if(!current.workspace()||current.widthDp<=current.heightDp)return saved
            // Landscape's supporting pane is on the right, so new/default
            // pull handles live on the board's unobstructed left edge.
            val defaults=LinkedHashMap(saved)
            for((index,id) in h.visiblePullOrder().withIndex())if(!defaults.containsKey(id))
                defaults[id]=FourEdgePacking.pack(FourEdgePacking.LEFT,(index*230).coerceAtMost(1000))
            return defaults
        }
    }
    fun railHeight():Int=with(h){
        folderRail?.height?.takeIf{it>0}?:maxOf(folderTouchHeight(),(boardFrame?.height?.takeIf{it>0}?:resources.displayMetrics.heightPixels-dp(68f))-canvasTop()-canvasBottom())
    }
    fun railWidth():Int=with(h){
        folderRail?.width?.takeIf{it>0}?:maxOf(folderTouchWidth(),(boardFrame?.width?.takeIf{it>0}?:resources.displayMetrics.widthPixels)-canvasLeft()-canvasRight())
    }
    fun strokeInset():Int=with(h){
        val d=resources.displayMetrics.density;GrimoireBoard.outlineInset(d)+maxOf(1,kotlin.math.ceil(GrimoireBoard.outlineStroke(d)*.5f).toInt())
    }
    fun canvasLeft()=h.dp(5f)+strokeInset()
    fun canvasTop()=h.dp(5f)+strokeInset()
    fun boardRightMargin()=h.dp(if(h.grimBoardSideDock())97f else 5f)
    fun canvasRight()=boardRightMargin()+strokeInset()
    fun canvasBottom()=h.folderPanelBottomMargin()+strokeInset()
    fun closeClearance(label:String)=h.edgeSlots[label]?.let{maxOf(0,it.size-h.dp(6f))}?:0
    fun canvasCorner():Float=with(h){
        val d=resources.displayMetrics.density;maxOf(0f,GrimoireBoard.outlineRadius(data,d)-(strokeInset()-GrimoireBoard.outlineInset(d)))
    }
    fun clipToCanvas(c:Canvas,v:View,path:Path){
        val board=h.boardFrame?:return
        if(v.parent!==board||board.width<=0||board.height<=0)return
        val x=v.x;val y=v.y;val r=canvasCorner()
        path.reset();path.addRoundRect(canvasLeft()-x,canvasTop()-y,board.width-canvasRight()-x,board.height-canvasBottom()-y,r,r,Path.Direction.CW);c.clipPath(path)
    }
    fun clipCorners(v:View){
        v.outlineProvider=object:ViewOutlineProvider(){
            override fun getOutline(child:View,out:Outline){
                out.setRoundRect(0,0,child.width,child.height,minOf(canvasCorner(),minOf(child.width,child.height)*.5f))
                // Alpha zero suppresses hardware shadow without disabling the clipping outline.
                out.alpha=0f
            }
        };v.clipToOutline=true
    }
    fun panelFrame(edge:Int,w:Int,height:Int):FrameLayout.LayoutParams{
        val gravity=when(edge){
            FourEdgePacking.RIGHT->Gravity.RIGHT or Gravity.TOP
            FourEdgePacking.LEFT->Gravity.LEFT or Gravity.TOP
            FourEdgePacking.TOP->Gravity.TOP or Gravity.LEFT
            else->Gravity.BOTTOM or Gravity.LEFT
        }
        return FrameLayout.LayoutParams(w,height,gravity).apply{
            leftMargin=canvasLeft();rightMargin=canvasRight()
            if(edge!=FourEdgePacking.BOTTOM)topMargin=canvasTop()else bottomMargin=canvasBottom()
        }
    }
    fun extent()=maxOf(h.folderTouchWidth(),h.folderTouchHeight())
    fun layout(moving:String?,packed:Int?):Map<String,FourEdgePacking.Slot> =
        FourEdgePacking.layout(h.visiblePullOrder(),positionsFor(h),railWidth(),railHeight(),extent(),h.dp(4f),moving,packed)
    fun edgeFor(id:String)=h.edgeSlots[id]?.side?:FourEdgePacking.edge(positionsFor(h)[id]?:0)
    fun vertical(id:String)=FourEdgePacking.vertical(edgeFor(id))
    fun sign(id:String)=if(edgeFor(id)==FourEdgePacking.LEFT||edgeFor(id)==FourEdgePacking.TOP)-1 else 1
    fun arrow(id:String,close:Boolean)=when(edgeFor(id)){
        FourEdgePacking.RIGHT->if(close)"chevron-right" else "chevron-left"
        FourEdgePacking.LEFT->if(close)"chevron-left" else "chevron-right"
        FourEdgePacking.TOP->if(close)"chevron-up" else "chevron-down"
        else->if(close)"chevron-down" else "chevron-up"
    }
    fun refresh(animate:Boolean)=place(layout(null,null),animate)
    fun resizeBounds(){
        for((key,q) in h.edgeSlots){
            for(v in arrayOf(h.tabFor(key),h.closeFor(key)))if(v!=null){
                val exact=View.MeasureSpec.makeMeasureSpec(q.size,View.MeasureSpec.EXACTLY);v.measure(exact,exact);v.layout(q.x,q.y,q.x+q.size,q.y+q.size)
            }
        }
    }
    fun place(slots:Map<String,FourEdgePacking.Slot>,animate:Boolean)=with(h){
        val rail=folderRail?:return@with;edgeSlots.clear();edgeSlots.putAll(slots)
        for(id in visiblePullOrder()){
            val tab=tabFor(id)?:continue
            val q=slots[id]
            if(q==null){tab.visibility=View.GONE;continue}
            val ox=tab.x;val oy=tab.y
            tab.visibility=if(id=="Cover"&&coverDrawer!=null&&board!=null&&board?.visibility!=View.VISIBLE)View.INVISIBLE else View.VISIBLE
            tab.elevation=0f;tab.animate().cancel()
            val f=FrameLayout.LayoutParams(q.size,q.size,Gravity.TOP or Gravity.LEFT).apply{leftMargin=q.x;topMargin=q.y}
            tab.layoutParams=f;closeFor(id)?.let{it.layoutParams=FrameLayout.LayoutParams(f);it.translationX=0f;it.translationY=0f}
            tab.translationX=0f;tab.translationY=0f;decorateFolder(tab,id,tab.isSelected)
            tab.background=if(tab.isSelected)folderCloseSurface()else folderTabSurface(id,false)
            if(animate&&!data.reduceMotion&&tab.isLaidOut){
                tab.translationX=ox-q.x;tab.translationY=oy-q.y
                tab.post{if(tab.parent===rail)tab.animate().translationX(0f).translationY(0f).setDuration(150).start()}
            }
        }
    }
    private fun draggedAnchor(id:String,x:Float,y:Float):Int{
        val at=IntArray(2);h.folderRail?.getLocationOnScreen(at) ?: return 0
        return FourEdgePacking.point(x-at[0],y-at[1],railWidth(),railHeight(),extent(),h.dp(4f),edgeFor(id))
    }
    fun preview(id:String,rawX:Float,rawY:Float)=with(h){
        val rail=folderRail?:return@with;val removing=removal.update(rawX,rawY);place(layout(id,draggedAnchor(id,rawX,rawY)),true)
        tabFor(id)?.let{tab->
            val at=IntArray(2);rail.getLocationOnScreen(at);tab.animate().cancel()
            val e=extent();val p=FrameLayout.LayoutParams(e,e,Gravity.TOP or Gravity.LEFT)
            p.leftMargin=Math.round(maxOf(0f,minOf((railWidth()-e).toFloat(),rawX-at[0]-e/2f)))
            p.topMargin=Math.round(maxOf(0f,minOf((railHeight()-e).toFloat(),rawY-at[1]-e/2f)))
            tab.layoutParams=p;tab.translationX=0f;tab.translationY=0f;tab.background=bg(PANEL,if(removing)RED else GOLD,12f);tab.elevation=dp(17f).toFloat()
        }
        moveHint(id,rawX,rawY)
    }
    fun move(id:String,rawX:Float,rawY:Float)=with(h){
        if(folderRail==null)return@with
        if(removal.contains(rawX,rawY)){
            try{uiPersonalization.setPullEnabled(id,false);clearHint();haptic();showBoard();toast("Pull tab removed")}
            catch(_:Exception){clearHint();refresh(true);toast("Could not remove pull tab")};return@with
        }
        val slots=layout(id,draggedAnchor(id,rawX,rawY));val next=LinkedHashMap<String,Int>(uiPersonalization.pullPositions())
        for((key,slot) in slots)next[key]=slot.packed
        try{uiPersonalization.applyPullLayout(uiPersonalization.pullOrder(),next,true);haptic()}
        catch(_:Exception){toast("Could not save pull tab position")}
        clearHint();refresh(true);animateSnap(id);board?.requestLayout()
    }
    private fun animateSnap(id:String)=with(h){
        val tab=tabFor(id)?:return@with;if(data.reduceMotion)return@with
        val surface=bg(PANEL,LINE,10f);tab.background=surface;val radius=dp(corner(10f)).toFloat();val edge=edgeFor(id)
        ValueAnimator.ofFloat(radius,0f).apply{duration=155;addUpdateListener{
            if(tabFor(id)!==tab||tab.background!==surface)return@addUpdateListener
            val r=it.animatedValue as Float
            surface.cornerRadii=when(edge){
                FourEdgePacking.RIGHT->floatArrayOf(radius,radius,r,r,r,r,radius,radius)
                FourEdgePacking.LEFT->floatArrayOf(r,r,radius,radius,radius,radius,r,r)
                FourEdgePacking.TOP->floatArrayOf(r,r,r,r,radius,radius,radius,radius)
                else->floatArrayOf(radius,radius,radius,radius,r,r,r,r)
            }
        };start()}
    }
    fun showHint(id:String,rawX:Float,rawY:Float)=with(h){
        val rail=folderRail?:return@with;clearHint();val margin=dp(8f)
        val w=maxOf(1,minOf(dp(148f),railWidth()-2*margin));val height=maxOf(1,minOf(dp(36f),railHeight()-2*margin))
        val hint=text("Move Pull Tab",11f,TEXT,false);movingPullHint=hint
        hint.setSingleLine(true);fitLine(hint,9f,11f);IconGlyph.apply(hint,"grip-vertical",GOLD,17,true)
        hint.gravity=Gravity.CENTER;hint.setPadding(dp(8f),dp(2f),dp(8f),dp(2f));hint.background=bg(SURFACE,GOLD,10f)
        hint.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO;hint.isClickable=false;hint.rotation=0f
        rail.addView(hint,FrameLayout.LayoutParams(w,height,Gravity.TOP or Gravity.LEFT));hint.elevation=dp(18f).toFloat()
        removal.show(rail);moveHint(id,rawX,rawY)
    }
    private fun clamp(position:Float,low:Float,high:Float)=maxOf(low,minOf(maxOf(low,high),position))
    private fun moveHint(id:String,rawX:Float,rawY:Float)=with(h){
        val hint=movingPullHint?:return@with;val rail=folderRail?:return@with;val at=IntArray(2);rail.getLocationOnScreen(at)
        val width=railWidth().toFloat();val height=railHeight().toFloat();val margin=dp(8f).toFloat()
        val x=clamp(rawX-at[0],0f,width);val y=clamp(rawY-at[1],0f,height);val w=hint.layoutParams.width.toFloat();val rh=hint.layoutParams.height.toFloat()
        val prior=if(movingPullHintEdge<0)edgeFor(id)else movingPullHintEdge
        val edge=if(movingPullHintEdge<0)edgeFor(id)else FourEdgePacking.nearestEdge(x,y,width.toInt(),height.toInt(),prior)
        val clearance=maxOf(dp(38f).toFloat(),extent()*.5f+dp(18f));var tx:Float;var ty:Float
        if(edge==FourEdgePacking.RIGHT||edge==FourEdgePacking.LEFT){tx=if(edge==FourEdgePacking.RIGHT)x-clearance-w else x+clearance;ty=y-rh/2f}
        else{tx=x-w/2f;ty=if(edge==FourEdgePacking.BOTTOM)y-clearance-rh else y+clearance}
        tx=clamp(tx,margin,width-w-margin);ty=clamp(ty,margin,height-rh-margin)
        val thumb=RectF(x-dp(18f),y-dp(18f),x+dp(18f),y+dp(18f))
        if(RectF.intersects(RectF(tx,ty,tx+w,ty+rh),thumb)){
            if(FourEdgePacking.vertical(edge))ty=clamp(if(y>height/2)y-clearance-rh else y+clearance,margin,height-rh-margin)
            else tx=clamp(if(x>width/2)x-clearance-w else x+clearance,margin,width-w-margin)
        }
        hint.x=clamp(tx,margin,width-w-margin);hint.y=clamp(ty,margin,height-rh-margin);hint.bringToFront()
        if(edge!=movingPullHintEdge&&!data.reduceMotion){hint.animate().cancel();hint.alpha=.8f;hint.animate().alpha(1f).setDuration(125).start()}
        movingPullHintEdge=edge
    }
    fun clearHint()=with(h){
        removal.clear();movingPullHint?.let{it.animate().cancel();(it.parent as? ViewGroup)?.removeView(it)}
        movingPullHint=null;movingPullHintEdge=-1
    }
    fun bindHandle(handle:View,label:String,toggle:Runnable){
        handle.setOnTouchListener(object:View.OnTouchListener{
            private var x=0f;private var y=0f;private var width=0f
            private var dragged=false;private var opening=false;private var reordering=false;private var hold:Runnable?=null
            override fun onTouch(v:View,event:MotionEvent):Boolean=with(h){
                val action=event.actionMasked
                if(action==MotionEvent.ACTION_DOWN){
                    x=event.rawX;y=event.rawY;dragged=false;reordering=false;opening=folderFor(label)==null;width=folderTravel(label,folderFor(label))
                    if(v===tabFor(label)&&currentFolder()==null){
                        val delayed=Runnable{if(!dragged&&currentFolder()==null&&!hasActiveSheet()){markPullUsed();reordering=true;haptic();v.scaleX=.94f;v.scaleY=.94f;v.parent?.requestDisallowInterceptTouchEvent(true);showHint(label,x,y)}}
                        hold=delayed;v.postDelayed(delayed,450)
                    }
                    return@with true
                }
                val dx=event.rawX-x;val dy=event.rawY-y
                val along=(if(vertical(label))dx else dy)*sign(label);val cross=if(vertical(label))dy else dx
                if(action==MotionEvent.ACTION_MOVE){
                    if(reordering){preview(label,event.rawX,event.rawY);return@with true}
                    if(hold!=null&&hypot(dx,dy)>dp(8f)){v.removeCallbacks(hold);hold=null}
                    if(!dragged&&abs(along)>dp(9f)&&abs(along)>abs(cross)*1.25f&&(if(opening)along<0 else along>0)){
                        markPullUsed();dragged=true;setPanelFolderDragging(true);v.parent?.requestDisallowInterceptTouchEvent(true);if(opening)toggle.run()
                    }
                    if(dragged)setFolderMotion(label,if(opening)width+along else along)
                    return@with true
                }
                if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP){
                    hold?.let{v.removeCallbacks(it)};hold=null
                    if(reordering){
                        v.scaleX=1f;v.scaleY=1f;v.parent?.requestDisallowInterceptTouchEvent(false)
                        if(action==MotionEvent.ACTION_UP)move(label,event.rawX,event.rawY)else{clearHint();refresh(true)}
                        return@with true
                    }
                    setPanelFolderDragging(false);v.parent?.requestDisallowInterceptTouchEvent(false)
                    if(!dragged){if(action==MotionEvent.ACTION_UP&&hypot(dx,dy)<dp(12f))v.performClick();return@with true}
                    val commit=action==MotionEvent.ACTION_UP&&(if(opening)-along else along)>minOf(width*.40f,dp(105f).toFloat())
                    if(opening){if(commit)settleFolder(label)else if(folderFor(label)!=null)toggle.run()}else{if(commit)toggle.run()else settleFolder(label)}
                }
                true
            }
        })
    }
}
