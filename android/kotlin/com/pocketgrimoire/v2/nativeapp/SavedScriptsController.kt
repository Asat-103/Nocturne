package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Layout
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import java.util.Locale
import java.util.WeakHashMap
import java.util.function.Consumer
import com.pocketgrimoire.v2.nativeapp.ScriptTools.dp
import com.pocketgrimoire.v2.nativeapp.ScriptTools.touch
import com.pocketgrimoire.v2.nativeapp.ScriptTools.space
import com.pocketgrimoire.v2.nativeapp.ScriptTools.narrowCard
import com.pocketgrimoire.v2.nativeapp.ScriptTools.shape
import com.pocketgrimoire.v2.nativeapp.ScriptTools.press
import com.pocketgrimoire.v2.nativeapp.ScriptTools.t
import com.pocketgrimoire.v2.nativeapp.ScriptTools.iconAction
import com.pocketgrimoire.v2.nativeapp.ScriptTools.watchText
import com.pocketgrimoire.v2.nativeapp.ScriptTools.clearableField
import com.pocketgrimoire.v2.nativeapp.ScriptTools.compactText
import com.pocketgrimoire.v2.nativeapp.ScriptTools.authorLink
import com.pocketgrimoire.v2.nativeapp.ScriptTools.officialEdition
import com.pocketgrimoire.v2.nativeapp.ScriptTools.officialScript
import com.pocketgrimoire.v2.nativeapp.ScriptTools.sameOfficial
import com.pocketgrimoire.v2.nativeapp.ScriptTools.officialSaved
import com.pocketgrimoire.v2.nativeapp.ScriptTools.saved
import com.pocketgrimoire.v2.nativeapp.ScriptTools.saveIcon
import com.pocketgrimoire.v2.nativeapp.ScriptTools.localItem
import com.pocketgrimoire.v2.nativeapp.ScriptTools.inferType
import com.pocketgrimoire.v2.nativeapp.ScriptTools.column
import com.pocketgrimoire.v2.nativeapp.ScriptTools.row
import com.pocketgrimoire.v2.nativeapp.ScriptTools.add
import com.pocketgrimoire.v2.nativeapp.ScriptTools.field
import com.pocketgrimoire.v2.nativeapp.ScriptTools.get
import com.pocketgrimoire.v2.nativeapp.ScriptTools.saveAdaptiveState
import com.pocketgrimoire.v2.nativeapp.ScriptTools.restoreAdaptiveState
import com.pocketgrimoire.v2.nativeapp.ScriptTools.catalogueDetail
import com.pocketgrimoire.v2.nativeapp.ScriptTools.detail
import com.pocketgrimoire.v2.nativeapp.ScriptTools.SavedCatalogueRow
import com.pocketgrimoire.v2.nativeapp.ScriptTools.meta
import com.pocketgrimoire.v2.nativeapp.ScriptTools.share

internal object SavedScriptsController{
    private val query=WeakHashMap<MainActivity,String>()
    private val scroll=WeakHashMap<MainActivity,Int>()
    private val heights=intArrayOf(48,84,112)
    private val labels=arrayOf("Compact list","Standard list","Large list")
    private val glyphs=arrayOf("list","saved-list-standard","saved-list-large")
    @JvmStatic fun compactInk(title:String,surface:Int,foreground:Int):Int{
        val base=ScriptIdentity.color(title)
        for(step in 0..20){
            val tint=ScriptIdentity.mix(base,foreground,step*.05f)
            if(ScriptIdentity.contrast(tint,surface)>=4.8)return tint
        }
        return foreground
    }
    private fun mode(a:Activity)=a.getSharedPreferences("nocturne_catalogue_views",Activity.MODE_PRIVATE).getInt("saved_density",1).coerceIn(0,2)
    @JvmStatic fun saveAdaptiveState(a:MainActivity,out:Bundle){
        if(query.containsKey(a)){out.putString("nocturne.catalogue.saved.query",query[a]);out.putInt("nocturne.catalogue.saved.scroll",scroll[a]?:0)}
    }
    @JvmStatic fun restoreAdaptiveState(a:MainActivity,state:Bundle){
        if(state.containsKey("nocturne.catalogue.saved.query")){query[a]=state.getString("nocturne.catalogue.saved.query","");scroll[a]=state.getInt("nocturne.catalogue.saved.scroll",0)}
    }
    @JvmStatic fun render(a:Activity,data:GrimoireData,host:LinearLayout,use:Consumer<JSONArray>,save:Consumer<JSONArray>,manage:Runnable){
        val pane=if(a is MainActivity)AdaptiveCataloguePane.mount(a,host,"scripts:saved","Saved script reference")else null
        val target=pane?.list?:host
        val tablet=a is MainActivity&&AdaptiveCataloguePane.tablet(a)
        val search=field(a,if(tablet)"Search saved scripts" else "Search Saved Scripts");search.setSingleLine(true)
        if(tablet){search.setCompoundDrawables(IconGlyph.drawable(a,"search",MainActivity.MUTED,19),null,null,null);search.compoundDrawablePadding=dp(a,7f)}
        if(a is MainActivity)search.setText(query[a]?:"")
        var density=mode(a)
        lateinit var refresh:Runnable
        val controls=row(a);controls.addView(clearableField(a,search),LinearLayout.LayoutParams(0,touch(a),1f))
        val view=iconAction(a,glyphs[density],"Saved script view: "+labels[density]){} as TextView
        fun paintDensity(){
            IconGlyph.apply(view,glyphs[density],MainActivity.TEXT,21,false)
            view.contentDescription="Saved script view: "+labels[density]+", tap to cycle"
        }
        paintDensity()
        controls.addView(view,LinearLayout.LayoutParams(touch(a),touch(a)).apply{leftMargin=space(a,6f)})
        controls.addView(iconAction(a,"material:drag_handle","Manage saved scripts",manage),LinearLayout.LayoutParams(touch(a),touch(a)).apply{leftMargin=space(a,6f)})
        if(!tablet)add(target,controls,2)
        val summary=t(a,"",12,MainActivity.MUTED,false);add(target,summary,4)
        val sc=HeroScrollView.catalogue(a,true,false);PanelScrollbars.style(sc)
        val list=column(a);sc.addView(list,FrameLayout.LayoutParams(-1,-2));target.addView(sc,LinearLayout.LayoutParams(-1,0,1f).apply{topMargin=dp(a,if(tablet)5f else 9f)})
        if(tablet&&a is MainActivity)AdaptiveCataloguePane.controlRow(a,target,controls,560,4)
        if(a is MainActivity)sc.setOnScrollChangeListener{_,_,y,_,_->a.scriptsScrollOffset(y);scroll[a]=y}
        view.setOnClickListener{
            val oldHeight=dp(a,heights[density].toFloat())+space(a,6f)
            val first=sc.scrollY/maxOf(1,oldHeight)
            density=ExpressiveChoices.next(density,heights.size)
            a.getSharedPreferences("nocturne_catalogue_views",Activity.MODE_PRIVATE).edit().putInt("saved_density",density).apply()
            paintDensity();refresh.run()
            sc.post{sc.scrollTo(0,first*(dp(a,heights[density].toFloat())+space(a,6f)))}
        }
        refresh=Runnable{
            list.removeAllViews();val scripts=ArrayList<JSONArray>()
            for(ed in arrayOf("tb","bmr","snv"))if(officialSaved(data,ed))scripts.add(officialScript(data,ed))
            for(i in 0 until data.library.length()){
                val script=data.library.optJSONArray(i)
                if(script!=null&&!sameOfficial(data,script,officialEdition(meta(script).optString("name"))))scripts.add(script)
            }
            scripts.sortBy{script->val ed=officialEdition(meta(script).optString("name"));val key=if(sameOfficial(data,script,ed))ed else "saved:"+GrimoireData.scriptIdentity(script);val i=data.scriptOrder.indexOf(key);if(i<0)Int.MAX_VALUE else i}
            val total=scripts.size;val filter=get(search).lowercase(Locale.ROOT)
            if(filter.isNotEmpty())scripts.removeIf{script->!(meta(script).optString("name")+" "+meta(script).optString("author")).lowercase(Locale.ROOT).contains(filter)}
            summary.text="${scripts.size} / $total saved"+if(filter.isEmpty())" · Hold to reorder" else ""
            if(scripts.isEmpty())add(list,t(a,if(total==0)"No saved scripts. Save a script from Discover." else "No scripts match your search",16,MainActivity.MUTED,false),12)
            val reorder=if(a is MainActivity&&filter.isEmpty()&&scripts.isNotEmpty())ReorderLayout(a,1,heights[density],true,a::commitVisibleOrder)else null
            if(reorder!=null)add(list,reorder,0)
            for(script in scripts){
                val item=localItem(data,script);val title=meta(script).optString("name","Untitled");val edition=officialEdition(title);val official=if(sameOfficial(data,script,edition))edition.orEmpty() else ""
                val card=SavedCatalogueRow(a);card.inlineList=pane!=null;card.gravity=Gravity.CENTER_VERTICAL;card.setPadding(dp(a,8f),dp(a,5f),dp(a,8f),dp(a,5f));card.background=RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,MainActivity.SURFACE,MainActivity.LINE,14),null);card.isFocusable=true;card.contentDescription="Open $title, hold to reorder"
                if(density>0){
                    val logo=AsyncCatalogueLogo(a,title,false,Color.red(MainActivity.BG)>160,data.reduceMotion,0);logo.setContainerCorner(14f,8f);logo.setVisibilityAnchor(card);logo.useReadablePlaceholder()
                    card.addView(logo,LinearLayout.LayoutParams(dp(a,if(narrowCard(a))58f else if(density==1)88f else 104f),-1))
                }else card.setPadding(dp(a,8f),0,dp(a,8f),0)
                val info=column(a);info.gravity=Gravity.CENTER_VERTICAL
                card.addView(info,LinearLayout.LayoutParams(0,-1,1f).apply{leftMargin=space(a,8f);rightMargin=space(a,8f)})
                val name=compactText(a,title,14,if(density==0)compactInk(title,MainActivity.SURFACE,MainActivity.TEXT)else MainActivity.TEXT,true).apply{setSingleLine(density==0);maxLines=if(density==0)1 else 2;ellipsize=android.text.TextUtils.TruncateAt.END;breakStrategy=Layout.BREAK_STRATEGY_SIMPLE;hyphenationFrequency=Layout.HYPHENATION_FREQUENCY_NONE};add(info,name,0)
                var author=item.optString("author");if(author.isEmpty()&&official.isNotEmpty())author="The Pandemonium Institute"
                if(density>0&&author.isNotEmpty()){val byline=compactText(a,author,11,MainActivity.MUTED,false);ScriptDetailController.authorLink(byline,author,a,data,use,save);add(info,byline,2)}
                val version=item.optString("version");if(density>0)add(info,compactText(a,inferType(data,script)+(if(version.isEmpty())"" else " · v$version"),10,MainActivity.MUTED,false),2)
                if(pane==null&&density>0){card.addView(iconAction(a,"material:share","Share $title"){share(a,data,script)},LinearLayout.LayoutParams(touch(a),touch(a)));card.addView(saveIcon(a,data,script,save,refresh),LinearLayout.LayoutParams(touch(a),touch(a)).apply{leftMargin=space(a,5f)})}
                val detail=Runnable{catalogueDetail(card,a,data,item,script,official,use,save,refresh,null)}
                card.setOnClickListener{detail.run()}
                val selection=GrimoireData.scriptIdentity(script)
                if(pane!=null){pane.register(selection,card);pane.restore(selection,detail)}
                else if(a is MainActivity)AdaptiveCataloguePane.restoreCompact(a,card,"scripts:saved",selection,detail)
                press(a,card)
                if(reorder!=null){val key=if(official.isNotEmpty())official else "saved:"+GrimoireData.scriptIdentity(script);reorder.addTile(key,card,card,true)}
                else list.addView(card,LinearLayout.LayoutParams(-1,dp(a,heights[density].toFloat())).apply{topMargin=space(a,6f)})
            }
        };refresh.run()
        if(a is MainActivity){val restoreY=scroll[a]?:0;sc.post{sc.scrollTo(0,restoreY)}}
        val savedUi=Handler(Looper.getMainLooper());watchText(search){if(a is MainActivity)query[a]=get(search);savedUi.removeCallbacks(refresh);savedUi.postDelayed(refresh,100)}
    }
}
