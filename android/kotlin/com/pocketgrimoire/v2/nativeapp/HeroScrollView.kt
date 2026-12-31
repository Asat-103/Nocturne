package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.view.MotionEvent
import android.widget.ScrollView
import java.util.function.BooleanSupplier

/** Native ScrollView with one partial-hero settle policy and stable touch coordinates. */
internal class HeroScrollView(
    host:MainActivity, boundary:Int, enabled:BooleanSupplier, userOnly:Boolean
):ScrollView(host){
    // The framework may deliver onScrollChanged before construction completes.
    private var momentum:ScrollMomentum?=null
    private val steadyTouch=StableScrollTouch(this)
    init{
        PanelScrollbars.style(this)
        momentum=ScrollMomentum(this,host,{maxOf(1,boundary)},{scrollY},{y->scrollTo(0,y)},enabled,userOnly)
        tag="catalogue-momentum-scroll"
    }
    constructor(host:MainActivity,boundary:Int):this(host,boundary,BooleanSupplier{true},false){tag="home-hero-scroll"}

    companion object{
        @JvmStatic fun catalogue(activity:Activity,inline:Boolean,glossary:Boolean):ScrollView{
            if(activity !is MainActivity||!inline)return PanelScrollbars.create(activity)
            return HeroScrollView(activity,CatalogueHeaderMorph.boundary(activity),
                BooleanSupplier{CatalogueHeaderMorph.canMorph(activity,glossary)},true)
        }
    }

    override fun dispatchTouchEvent(event:MotionEvent):Boolean{
        val action=event.actionMasked
        if(action==MotionEvent.ACTION_DOWN)momentum?.beginTouch()
        val stable=steadyTouch.event(event)
        val handled=try{super.dispatchTouchEvent(stable)}finally{if(stable!==event)stable.recycle()}
        when(action){
            MotionEvent.ACTION_UP->momentum?.endTouch()
            MotionEvent.ACTION_CANCEL->momentum?.cancelTouch()
        }
        return handled
    }
    override fun onScrollChanged(x:Int,y:Int,oldX:Int,oldY:Int){
        super.onScrollChanged(x,y,oldX,oldY)
        if(y!=oldY)momentum?.positionChanged()
    }
    fun settleHero(){momentum?.settle()}
    override fun onDetachedFromWindow(){momentum?.detach();steadyTouch.reset();super.onDetachedFromWindow()}
}
