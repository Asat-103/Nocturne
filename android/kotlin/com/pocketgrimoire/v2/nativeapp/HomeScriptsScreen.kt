package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/** Native Scripts screen, owning its measured subtab header and collapse state. */
internal class HomeScriptsScreen(private val h:MainActivity) {
    private var headerRow:LinearLayout?=null
    private var headerTitle:TextView?=null
    private var slot:FrameLayout?=null
    private var tabs:AnimatedSegments?=null
    private var compact=false
    private var fraction=0f

    class Snapshot internal constructor(
        internal val header:LinearLayout?,internal val title:TextView?,
        internal val slot:FrameLayout?,internal val tabs:AnimatedSegments?,
        internal val compact:Boolean,internal val fraction:Float
    )
    fun snapshot()=Snapshot(headerRow,headerTitle,slot,tabs,compact,fraction)
    fun restore(s:Snapshot){headerRow=s.header;headerTitle=s.title;slot=s.slot;tabs=s.tabs;compact=s.compact;fraction=s.fraction}
    fun reset(){headerRow=null;headerTitle=null;slot=null;tabs=null;compact=false;fraction=0f}
    fun bind(row:LinearLayout,title:TextView){headerRow=row;headerTitle=title}

    fun mount(base:LinearLayout)=with(h){
        val hb=data.homebrewDiscovery
        val chosen=if(scriptsSaved){if(hb)2 else 1}else if(scriptsHomebrew&&hb)1 else 0
        val segments=AnimatedSegments(h,if(hb)arrayOf("Discover","Homebrew","Saved")else arrayOf("Discover","Saved"),
            if(hb)null else arrayOf("search","bookmark"),chosen){index->
            val nextSaved=index==if(hb)2 else 1
            val nextHomebrew=hb&&index==1
            if(scriptsSaved!=nextSaved||scriptsHomebrew!=nextHomebrew){
                scriptsSaved=nextSaved;scriptsHomebrew=nextHomebrew;showHome()
            }
        }.setSelectionActionAfterAnimation(true)
        val header=checkNotNull(headerRow)
        val aw=AdaptiveWindow.of(h)
        if(aw.cataloguePane()&&aw.separatingHinge()==null){
            val sp=LinearLayout.LayoutParams(minOf(Math.round(360*aw.density),Math.round((aw.contentWidthPx()-dp(28f))*.46f)),catalogueControlHeightPx())
            sp.rightMargin=dp(8f);header.addView(segments,1,sp);tabs=segments
            CatalogueHeaderMorph.fitSourceTabs(h,segments)
        }else{
            val index=base.indexOfChild(header)
            val previous=header.layoutParams
            base.removeView(header)
            val morph=FrameLayout(h).apply{tag="stationary-header-group";clipChildren=true;clipToPadding=true}
            val shortHeader=aw.widthDp>=600&&aw.heightDp<480
            val area=LinearLayout.LayoutParams(-1,catalogueControlHeightPx()+(if(shortHeader)0 else catalogueHeaderTopPx()))
            if(previous is LinearLayout.LayoutParams)area.setMargins(previous.leftMargin,previous.topMargin,previous.rightMargin,previous.bottomMargin)
            base.addView(morph,maxOf(0,index),area)
            morph.addView(header,FrameLayout.LayoutParams(-1,catalogueControlHeightPx(),Gravity.TOP))
            val start=FrameLayout.LayoutParams(if(aw.separatingHinge()!=null)maxOf(dp(100f),aw.leftPanePx()-aw.railWidthPx()-dp(28f))else -1,
                catalogueControlHeightPx(),Gravity.TOP or Gravity.LEFT)
            start.topMargin=if(shortHeader)0 else catalogueHeaderTopPx()
            morph.addView(segments,start)
            if(shortHeader){fraction=1f;compact=true;headerTitle?.alpha=0f}
            tabs=segments;slot=morph
            morph.addOnLayoutChangeListener{_,l,_,r,_,ol,_,or,_->if(slot===morph&&r-l!=or-ol)applyCollapse()}
        }
        val content=vertical()
        base.addView(content,LinearLayout.LayoutParams(-1,0,1f))
        when{
            scriptsSaved->ScriptTools.savedInline(h,data,content,h::useCatalogueScript,h::savePublicScript,h::manageScripts)
            scriptsHomebrew&&data.homebrewDiscovery->HomebrewBrowseUi.scripts(h,content)
            else->ScriptTools.exploreInline(h,data,content,h::useCatalogueScript,h::savePublicScript){importScriptMenu(h::closeSheet)}
        }
    }

    fun scrollOffset(y:Int){
        val morph=slot?:return
        if(h.currentHomeTab!=1||headerRow==null||headerTitle==null||tabs==null)return
        CatalogueHeaderMorph.queue(morph,y){pixels->
            if(h.currentHomeTab!=1||slot!==morph)return@queue
            val w=AdaptiveWindow.of(h)
            val next=if(w.separatingHinge()!=null)0f else if(w.widthDp>=600&&w.heightDp<480)1f else CatalogueHeaderMorph.fraction(h,pixels,compact)
            if(abs(next-fraction)<.002f&&morph.width>0)return@queue
            fraction=next;compact=next>=.99f;applyCollapse()
        }
    }
    private fun applyCollapse(){
        if(AdaptiveWindow.of(h).separatingHinge()!=null){tabs?.let{CatalogueHeaderMorph.fitSourceTabs(h,it)};return}
        CatalogueHeaderMorph.apply(h,slot,headerTitle,tabs,fraction)
    }
}
