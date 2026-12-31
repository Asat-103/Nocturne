package com.pocketgrimoire.v2.nativeapp

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.function.Consumer

/** Canonical native list/detail workspace, shared by Scripts, Glossary, Wiki
 * and Homebrew. Compact never mounts a second pane. Semantic selection keys
 * survive configuration reflows while stale dialog tickets cannot clear the
 * newly selected detail. */
internal class AdaptiveCataloguePane private constructor(
    @JvmField val a:MainActivity,parent:LinearLayout,@JvmField val channel:String,
    @JvmField val placeholder:String,width:Int,gap:Int,minList:Int,minDetail:Int,hingeLeft:Int
){
    internal data class Mark(val key:String,val alias:String,val foreground:Drawable?)
    private data class CompactMark(val key:String,val ticket:Long)
    companion object{
        private val selections=WeakHashMap<MainActivity,MutableMap<String,String>>()
        private val widthHints=WeakHashMap<View,Int>()
        private val activePanes=WeakHashMap<MainActivity,WeakReference<AdaptiveCataloguePane>>()
        private val compactActive=WeakHashMap<MainActivity,MutableMap<String,CompactMark>>()
        private var compactEpoch=0L

        @JvmStatic fun mount(a:MainActivity,parent:LinearLayout,channel:String,placeholder:String):AdaptiveCataloguePane?{
            val window=AdaptiveWindow.of(a)
            if(!window.cataloguePane())return null
            fun physical(dp:Int)=Math.round(dp*window.density)
            val width=maxOf(0,window.contentWidthPx()-physical(28))
            var gap=physical(14);val minList=physical(276);val minDetail=physical(340)
            if(window.separatingHinge()!=null){
                val safety=maxOf(4,Math.round(window.density*8))
                val left=window.leftPanePx()-window.railWidthPx()-physical(14)-safety
                gap=window.hingeGapPx()+2*safety
                return AdaptiveCataloguePane(a,parent,channel,placeholder,width,gap,maxOf(1,left),1,left)
            }
            if(width<minList+minDetail+gap)return null
            return AdaptiveCataloguePane(a,parent,channel,placeholder,width,gap,minList,minDetail,0)
        }
        @JvmStatic fun saveState(a:MainActivity,out:Bundle?){
            if(out==null)return
            val keys=Bundle()
            selections[a]?.forEach{(channel,key)->if(channel.length<80&&key.length<512)keys.putString(channel,key)}
            out.putBundle("nocturne.catalogue.selection",keys)
            CharactersUi.saveAdaptiveState(a,out);WikiUi.saveAdaptiveState(a,out);ScriptTools.saveAdaptiveState(a,out);HomebrewBrowseUi.saveAdaptiveState(a,out)
        }
        @JvmStatic fun restoreState(a:MainActivity,input:Bundle?){
            if(input==null)return
            input.getBundle("nocturne.catalogue.selection")?.let{keys->
                val values=selections.getOrPut(a){HashMap()}
                for(channel in keys.keySet()){
                    val key=keys.getString(channel,"")
                    if(channel.length<80&&key.length<512&&key.isNotEmpty())values[channel]=key
                }
            }
            CharactersUi.restoreAdaptiveState(a,input);WikiUi.restoreAdaptiveState(a,input);ScriptTools.restoreAdaptiveState(a,input);HomebrewBrowseUi.restoreAdaptiveState(a,input)
        }
        @JvmStatic fun remembered(a:MainActivity,channel:String)=selections[a]?.get(channel)?:""
        @JvmStatic fun compactRestored(a:MainActivity,channel:String,key:String)=compactTicket(a,channel,key)>0
        @JvmStatic fun compactTicket(a:MainActivity,channel:String,key:String):Long{
            val mark=compactActive[a]?.get(channel)
            return if(mark!=null&&key==mark.key)mark.ticket else 0L
        }
        @JvmStatic fun beginReflow(a:MainActivity){compactActive.remove(a)}
        @JvmStatic fun restoreCompact(a:MainActivity,host:View,channel:String,key:String?,action:Runnable){
            if(key.isNullOrEmpty()||key!=remembered(a,channel)||compactRestored(a,channel,key))return
            host.post{
                val active=active(a)
                if(!host.isAttachedToWindow||active?.root?.isAttachedToWindow==true||key!=remembered(a,channel)||compactRestored(a,channel,key))return@post
                compactActive.getOrPut(a){HashMap()}[channel]=CompactMark(key,++compactEpoch)
                action.run()
            }
        }
        @JvmStatic fun closeCompact(a:MainActivity,channel:String,key:String,ticket:Long){
            if(ticket<=0||compactTicket(a,channel,key)!=ticket)return
            compactActive[a]?.remove(channel)
            if(!a.isChangingConfigurations&&!AdaptiveWindow.of(a).cataloguePane()){
                selections[a]?.let{values->if(key==values[channel])values.remove(channel)}
            }
        }
        @JvmStatic fun active(a:MainActivity)=activePanes[a]?.get()
        @JvmStatic fun of(v:View?):AdaptiveCataloguePane?{
            var x=v
            while(x!=null){val tag=x.tag;if(tag is AdaptiveCataloguePane)return tag;x=x.parent as? View}
            return null
        }
        @JvmStatic fun hint(host:View?,width:Int){if(host!=null&&width>0)widthHints[host]=width}
        @JvmStatic fun tablet(a:MainActivity)=AdaptiveWindow.of(a).widthDp>=600
        /** A control row is never wider than its available parent and a readable hand-scale cap. */
        @JvmStatic fun controlRow(a:MainActivity,host:LinearLayout,child:View,maxDp:Int,topGap:Int=0){
            // Measure against the actual pane after rotation/resizing, not a stale window estimate.
            // Clipping here keeps the last partially visible row beneath its own scroll bounds.
            host.clipChildren=true
            val wrapper=object:FrameLayout(a){
                override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
                    val max=a.dp(maxDp.toFloat())
                    val available=View.MeasureSpec.getSize(widthMeasureSpec)
                    val desired=if(View.MeasureSpec.getMode(widthMeasureSpec)==View.MeasureSpec.UNSPECIFIED)max else minOf(available,max)
                    super.onMeasure(View.MeasureSpec.makeMeasureSpec(desired,View.MeasureSpec.EXACTLY),heightMeasureSpec)
                }
            }
            wrapper.addView(child,FrameLayout.LayoutParams(-1,-2))
            host.addView(wrapper,LinearLayout.LayoutParams(-1,-2).apply{gravity=Gravity.CENTER_HORIZONTAL;topMargin=a.dp(topGap.toFloat())})
        }
        @JvmStatic fun width(v:View?,a:MainActivity,fallback:Int):Int {
            if(v!=null&&v.width>0)return v.width-v.paddingLeft-v.paddingRight
            var x=v
            while(x!=null){widthHints[x]?.let{return it};x=x.parent as? View}
            val pane=of(v)
            if(pane!=null){
                x=v
                while(x!=null){
                    if(x===pane.list)return pane.listWidth
                    if(x===pane.detail)return minOf(pane.detailWidth,a.dp(760f))
                    x=x.parent as? View
                }
            }
            return fallback
        }
    }
    @JvmField val root=a.row()
    @JvmField val list=a.vertical()
    @JvmField val detail=FrameLayout(a)
    @JvmField val listWidth:Int
    @JvmField val detailWidth:Int
    @JvmField val cards:MutableMap<View,Mark> = WeakHashMap()
    @JvmField var shown=""
    @JvmField var generation=0L
    @JvmField var dismiss:Runnable?=null

    init{
        compactActive.getOrPut(a){HashMap()}.remove(channel)
        root.gravity=Gravity.TOP;root.tag=this;root.clipChildren=false
        val estimate=maxOf(minList,minOf(Math.round(416*a.resources.displayMetrics.density),Math.round(width*.43f)))
        listWidth=if(hingeLeft>0)hingeLeft else maxOf(minList,minOf(estimate,width-gap-minDetail))
        detailWidth=maxOf(minDetail,width-listWidth-gap)
        list.tag=this;list.clipChildren=false;root.addView(list,LinearLayout.LayoutParams(listWidth,-1))
        detail.tag=this;detail.clipChildren=true;detail.background=a.bg(MainActivity.SURFACE,MainActivity.LINE,18f)
        root.addView(detail,LinearLayout.LayoutParams(0,-1,1f).apply{leftMargin=gap})
        parent.addView(root,LinearLayout.LayoutParams(-1,0,1f));activePanes[a]=WeakReference(this)
        root.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View){activePanes[a]=WeakReference(this@AdaptiveCataloguePane)}
            override fun onViewDetachedFromWindow(v:View){
                if(active(a)===this@AdaptiveCataloguePane)activePanes.remove(a)
                dismiss?.run();dismiss=null;cards.clear()
            }
        })
        empty()
    }
    fun selected()=selections.getOrPut(a){HashMap()}[channel]?:""
    fun selected(key:String?)=key!=null&&key==selected()
    fun select(key:String){selections.getOrPut(a){HashMap()}[channel]=key;shown=key;paintCards()}
    fun register(key:String,card:View)=register(key,"",card)
    fun register(key:String,alias:String,card:View){
        val prior=cards[card]
        val foreground=if(prior==null)card.foreground else prior.foreground
        val mark=Mark(key,alias,foreground);cards[card]=mark;paint(card,mark)
    }
    fun paintCards(){for((card,mark) in ArrayList(cards.entries)){if(card!=null)paint(card,mark)}}
    fun paint(card:View,mark:Mark){
        val on=selected(mark.key)||mark.alias.isNotEmpty()&&selected(mark.alias)
        card.isSelected=on;card.isActivated=on;card.foreground=if(on)outline()else mark.foreground
    }
    fun outline():Drawable=GradientDrawable().apply{
        setColor(Color.TRANSPARENT);setStroke(maxOf(1,a.dp(2f)),MainActivity.GOLD)
        cornerRadius=a.dp(a.corner(12f)).toFloat()
    }
    fun restore(key:String,action:Runnable){
        if(!selected(key)||shown.isNotEmpty())return
        val epoch=generation
        root.post{if(epoch==generation&&root.isAttachedToWindow&&selected(key)&&shown.isEmpty())action.run()}
    }
    fun attach(key:String,content:LinearLayout,onDismiss:Runnable?){
        dismiss?.run();generation++;select(key);detail.removeAllViews();dismiss=onDismiss
        val cap=a.dp(760f);detail.addView(content,FrameLayout.LayoutParams(if(detailWidth>cap)cap else -1,-1,Gravity.CENTER))
    }
    fun contains(v:View?):Boolean{
        var x=v
        while(x!=null){if(x===detail)return true;x=x.parent as? View}
        return false
    }
    fun clear(){
        selections.getOrPut(a){HashMap()}.remove(channel);shown="";generation++
        dismiss?.run();dismiss=null;paintCards();empty()
    }
    fun empty(){
        detail.removeAllViews();val message=a.vertical().apply{gravity=Gravity.CENTER;setPadding(a.dp(24f),a.dp(24f),a.dp(24f),a.dp(24f))}
        val icon=a.text("",16f,MainActivity.GOLD,false);IconGlyph.apply(icon,"book-open",MainActivity.GOLD,42,false);icon.gravity=Gravity.CENTER
        message.addView(icon,LinearLayout.LayoutParams(a.dp(64f),a.dp(64f)))
        val title=a.text(placeholder,18f,MainActivity.GOLD,true).apply{gravity=Gravity.CENTER};a.add(message,title,-1,-2,12)
        val sub=a.text("Choose an item from the list",13f,MainActivity.MUTED,false).apply{gravity=Gravity.CENTER};a.add(message,sub,-1,-2,4)
        detail.addView(message,FrameLayout.LayoutParams(-1,-1))
    }
    fun page(key:String,title:String,builder:Consumer<LinearLayout>){
        val root=a.vertical();val head=a.row().apply{setPadding(a.dp(12f),a.dp(5f),a.dp(8f),a.dp(5f))}
        val caption=a.title(title,18f).apply{maxLines=2};head.addView(caption,LinearLayout.LayoutParams(0,-2,1f))
        head.addView(a.vectorButton("x","Close detail",::clear),LinearLayout.LayoutParams(a.dp(48f),a.dp(48f)))
        a.add(root,head,-1,-2,3);val body=a.vertical().apply{setPadding(a.dp(12f),0,a.dp(12f),a.dp(10f))}
        root.addView(body,LinearLayout.LayoutParams(-1,0,1f));attach(key,root,null);builder.accept(body)
    }
}
