package com.pocketgrimoire.v2.nativeapp

import android.content.ClipData
import android.os.Bundle
import android.view.DragEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.max
import kotlin.math.min

/** Stable-identity, native drag grid. Like HomeScriptGrid, siblings translate to
 * preview slots immediately as the pointer crosses them. Persistence occurs
 * only on drop; a canceled gesture restores the previous placement. */
internal class InfoCatalogueGrid(
    private val h:MainActivity,
    private val vertical:Boolean,
    private val columnCount:Int,
    private val rows:Int,
    columnDp:Int,
    heightDp:Int,
    private val committed:(List<String>)->Unit
):ViewGroup(h){
    private val gap=h.dp(6f)
    private var cellWidth=h.dp(columnDp.toFloat())
    private val cellHeight=h.dp(heightDp.toFloat())
    private val order=ArrayList<String>()
    private val tiles=LinkedHashMap<String,View>()
    private data class Carry(val owner:InfoCatalogueGrid,val key:String)
    private var dragged:String?=null
    private var before:List<String>?=null
    private var accepted=false
    init{clipChildren=false}
    fun addTile(key:String,tile:View,handle:View,flip:(()->Unit)?=null,onStart:()->Unit){
        require(!tiles.containsKey(key))
        order.add(key);tiles[key]=tile;addView(tile)
        handle.setOnLongClickListener{
            onStart();h.haptic()
            tile.startDragAndDrop(ClipData.newPlainText("Information Token",key),View.DragShadowBuilder(tile),Carry(this,key),0)
        }
        handle.accessibilityDelegate=object:View.AccessibilityDelegate(){
            override fun onInitializeAccessibilityNodeInfo(v:View,node:AccessibilityNodeInfo){
                super.onInitializeAccessibilityNodeInfo(v,node)
                node.addAction(AccessibilityNodeInfo.AccessibilityAction(0x1021070,"Move Earlier"))
                node.addAction(AccessibilityNodeInfo.AccessibilityAction(0x1021071,"Move Later"))
                if(flip!=null)node.addAction(AccessibilityNodeInfo.AccessibilityAction(0x1021072,"Turn Over"))
            }
            override fun performAccessibilityAction(v:View,action:Int,args:Bundle?):Boolean{
                if(action==0x1021072&&flip!=null){flip();return true}
                if(action==0x1021070||action==0x1021071){
                    val from=order.indexOf(key);val to=from+if(action==0x1021070)-1 else 1
                    if(to !in order.indices)return false
                    reflow(from,to);committed(ArrayList(order));return true
                }
                return super.performAccessibilityAction(v,action,args)
            }
        }
    }
    private fun x(i:Int)=if(vertical)i%columnCount else i/rows
    private fun y(i:Int)=if(vertical)i/columnCount else i%rows
    private fun left(i:Int)=x(i)*(cellWidth+gap)
    private fun top(i:Int)=y(i)*(cellHeight+gap)
    override fun onMeasure(w:Int,ht:Int){
        val count=order.size
        val usedCols=if(vertical)columnCount else (count+rows-1)/rows
        val usedRows=if(vertical)(count+columnCount-1)/columnCount else min(rows,count)
        if(vertical)cellWidth=max(1,(MeasureSpec.getSize(w)-gap*(columnCount-1))/columnCount)
        val width=if(vertical)MeasureSpec.getSize(w) else max(0,usedCols*(cellWidth+gap)-gap)
        setMeasuredDimension(width,max(0,usedRows*(cellHeight+gap)-gap))
        for(v in tiles.values)v.measure(MeasureSpec.makeMeasureSpec(cellWidth,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(cellHeight,MeasureSpec.EXACTLY))
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        for((i,key) in order.withIndex())tiles.getValue(key).layout(left(i),top(i),left(i)+cellWidth,top(i)+cellHeight)
    }
    private fun hit(x:Float,y:Float):Int{
        var closest=-1;var best=Float.MAX_VALUE
        for(i in order.indices){
            val l=left(i);val t=top(i);val r=l+cellWidth;val b=t+cellHeight
            if(x>=l&&x<r&&y>=t&&y<b)return i
            val dx=x-(l+r)/2f;val dy=y-(t+b)/2f
            val dist=dx*dx+dy*dy
            if(dist<best){closest=i;best=dist}
        }
        return closest
    }
    private fun reflow(from:Int,to:Int){
        if(from==to||from !in order.indices||to !in order.indices)return
        val old=tiles.mapValues{(_,v)->floatArrayOf(v.x,v.y).also{v.animate().cancel()}}
        order.add(to,order.removeAt(from))
        if(!isLaidOut){requestLayout();return}
        onLayout(false,left,top,right,bottom)
        for((key,v) in tiles){
            val prior=old.getValue(key)
            v.translationX=if(h.data.reduceMotion)0f else prior[0]-v.left
            v.translationY=if(h.data.reduceMotion)0f else prior[1]-v.top
            if(!h.data.reduceMotion)v.animate().translationX(0f).translationY(0f).setDuration(180).start()
        }
    }
    override fun onDragEvent(e:DragEvent):Boolean{
        val carry=e.localState as? Carry?:return false
        if(carry.owner!==this||carry.key !in tiles)return false
        when(e.action){
            DragEvent.ACTION_DRAG_STARTED->{dragged=carry.key;before=ArrayList(order);accepted=false;tiles.getValue(carry.key).alpha=.22f}
            DragEvent.ACTION_DRAG_LOCATION->{
                if(dragged==carry.key){
                    val from=order.indexOf(carry.key);val to=hit(e.x,e.y)
                    if(to>=0&&from!=to){reflow(from,to);h.haptic()}
                }
            }
            DragEvent.ACTION_DROP->{accepted=true;committed(ArrayList(order))}
            DragEvent.ACTION_DRAG_ENDED->{
                if(!accepted)before?.let{
                    order.clear();order.addAll(it)
                    for(v in tiles.values){v.animate().cancel();v.translationX=0f;v.translationY=0f}
                    requestLayout()
                }
                tiles.getValue(carry.key).alpha=1f
                dragged=null;before=null;accepted=false
            }
        }
        return true
    }
}
