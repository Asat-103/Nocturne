package com.pocketgrimoire.v2.nativeapp

import android.graphics.Canvas
import android.util.SparseIntArray
import android.view.MotionEvent
import android.widget.AbsListView
import android.widget.ListView
import java.util.function.BooleanSupplier
import java.util.function.IntConsumer
import java.util.function.IntSupplier

/** Native list's actual child positions drive the same header momentum policy
 * for official, saved and public Homebrew catalogues, with original nested
 * CatalogueList name retained at the Java ABI boundary. */
internal open class GlossaryVirtualList(@JvmField val owner:CharactersUi):ListView(owner.a){
    @JvmField val spans=SparseIntArray()
    @JvmField val momentum=ScrollMomentum(this,owner.a,IntSupplier{CatalogueHeaderMorph.boundary(owner.a)},IntSupplier(::headerOffset),
        IntConsumer{target->val delta=target-headerOffset();if(delta!=0)super.scrollListBy(delta);report()},
        BooleanSupplier(owner::headerMotionEnabled),true)
    @JvmField val steadyTouch=StableScrollTouch(this)
    @JvmField var lastOffset=Int.MIN_VALUE
    fun measurePrefix(){
        val first=firstVisiblePosition
        for(i in 0 until childCount){
            if(first+i>=12)break
            val child=getChildAt(i)
            val span=if(i+1<childCount)getChildAt(i+1).top-child.top else child.height+dividerHeight
            if(span>0)spans.put(first+i,span)
        }
    }
    fun headerOffset():Int{
        if(childCount==0)return 0
        val first=maxOf(0,firstVisiblePosition);var y=paddingTop-getChildAt(0).top
        val boundary=CatalogueHeaderMorph.boundary(owner.a)
        if(first>=12)return boundary
        for(i in 0 until first){y+=spans.get(i,owner.dp(48f));if(y>=boundary)return boundary}
        return maxOf(0,y)
    }
    fun resetMotionMetrics(){spans.clear();lastOffset=Int.MIN_VALUE}
    fun report(){
        // ListView may dispatch callbacks during super-construction.
        @Suppress("SENSELESS_COMPARISON")
        if(momentum==null||childCount==0)return
        measurePrefix();val y=headerOffset();if(y==lastOffset)return
        lastOffset=y;owner.queueCatalogueOffset(this,y);momentum.positionChanged()
    }
    override fun setOnScrollListener(listener:AbsListView.OnScrollListener?){
        super.setOnScrollListener(object:AbsListView.OnScrollListener{
            override fun onScrollStateChanged(view:AbsListView,state:Int){
                @Suppress("SENSELESS_COMPARISON")
                if(momentum!=null)momentum.nativeFling(state==AbsListView.OnScrollListener.SCROLL_STATE_FLING)
                listener?.onScrollStateChanged(view,state)
            }
            override fun onScroll(view:AbsListView,first:Int,visible:Int,total:Int){listener?.onScroll(view,first,visible,total)}
        })
    }
    override fun dispatchTouchEvent(e:MotionEvent):Boolean{
        val action=e.actionMasked
        if(action==MotionEvent.ACTION_DOWN)momentum.beginTouch()
        val stable=steadyTouch.event(e)
        val handled=try{super.dispatchTouchEvent(stable)}finally{if(stable!==e)stable.recycle()}
        if(action==MotionEvent.ACTION_UP)momentum.endTouch() else if(action==MotionEvent.ACTION_CANCEL)momentum.cancelTouch()
        return handled
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){super.onLayout(changed,l,t,r,b);report()}
    override fun dispatchDraw(canvas:Canvas){report();super.dispatchDraw(canvas)}
    override fun scrollListBy(y:Int){super.scrollListBy(y);report()}
    override fun onDetachedFromWindow(){momentum.detach();steadyTouch.reset();super.onDetachedFromWindow()}
}
