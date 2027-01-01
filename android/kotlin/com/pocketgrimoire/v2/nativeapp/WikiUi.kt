package com.pocketgrimoire.v2.nativeapp

import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.text.SpannableString
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Future
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** Native offline official Wiki index and explicit public article reader. */
internal class WikiUi @JvmOverloads constructor(
    @JvmField val a: MainActivity,
    @JvmField val source: WikiClientSource = WikiClient(),
    @JvmField val cache: WikiClient.Cache = WikiClient.CACHE
) {
    class State {
        @JvmField var query = ""
        @JvmField var first = 0
        @JvmField var offset = 0
        @JvmField var remote: List<WikiClient.Result>? = null
    }
    class Topic @JvmOverloads constructor(@JvmField val group:String,@JvmField val title:String,
        @JvmField val subtitle:String,@JvmField val role:GrimoireData.Role?=null)

    @JvmField val data = a.data
    @JvmField val state = STATES.getOrPut(a){State()}
    @JvmField var pane:AdaptiveCataloguePane? = null
    lateinit var root:LinearLayout
    lateinit var search:EditText
    lateinit var status:TextView
    lateinit var list:ListView
    lateinit var adapter:TopicAdapter
    @JvmField var pending:Future<*>?=null
    @JvmField var generation=0
    @JvmField var compactIndex=false
    private val indexController = WikiIndexController(this)

    fun hasSearch() = ::search.isInitialized
    fun hasRoot() = ::root.isInitialized
    fun dp(n:Float)=a.dp(n)
    fun dp(n:Int)=a.dp(n.toFloat())
    fun touch()=ScriptTools.touch(a)
    fun column()=LinearLayout(a).apply{orientation=LinearLayout.VERTICAL}
    fun row()=LinearLayout(a).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    fun add(host:LinearLayout,child:View,h:Int,gap:Int){
        host.addView(child,LinearLayout.LayoutParams(-1,h).apply{topMargin=dp(gap)})
    }
    fun text(s:CharSequence?,size:Int,color:Int,bold:Boolean):TextView = a.text(s?.toString().orEmpty(),size.toFloat(),color,false).apply {
        text=s
        if(bold)typeface=AppTypography.bold(a,data.bodyFont)
        includeFontPadding=false
    }
    fun action(title:String,glyph:String?,primary:Boolean,fn:Runnable):TextView = a.pill(title,primary,fn).apply{
        minHeight=touch();isSingleLine=true;ellipsize=TextUtils.TruncateAt.END
        setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(13).toFloat());setPadding(dp(6),0,dp(6),0)
        if(glyph!=null)IconGlyph.apply(this,glyph,if(primary)ON_ACCENT else TEXT,18,true)
    }
    fun icon(glyph:String,description:String,primary:Boolean,fn:Runnable):TextView = a.vectorButton(glyph,description,fn).apply{
        minWidth=touch();minHeight=touch()
        if(primary){background=a.bg(GOLD,0,10f);IconGlyph.apply(this,glyph,ON_ACCENT,22,false)}
    }
    @JvmOverloads fun content(adaptive:Boolean=true)=indexController.content(adaptive)
    fun hideKeyboard()=indexController.hideKeyboard()
    fun cancelSearch()=indexController.cancelSearch()
    fun renderLocal(restore:Boolean)=indexController.renderLocal(restore)
    fun searchOnline()=indexController.searchOnline()
    fun renderRemote(results:List<WikiClient.Result>,restore:Boolean)=indexController.renderRemote(results,restore)
    fun openArticle(title:String?)=indexController.openArticle(title)
    fun reader(title:String)=Reader(this,title)

    class Entry {
        @JvmField val header:String?
        @JvmField val topic:Topic?
        constructor(s:String){header=s;topic=null}
        constructor(t:Topic){header=null;topic=t}
    }

    inner class TopicAdapter:BaseAdapter(){
        @JvmField val entries=ArrayList<Entry>()
        fun replace(topics:List<Topic>){
            entries.clear()
            var group:String?=null
            for(t in topics){
                if(group!=t.group){group=t.group;entries.add(Entry(group))}
                entries.add(Entry(t))
            }
            if(entries.isEmpty())entries.add(Entry("No matches"))
            notifyDataSetChanged()
        }
        override fun getCount()=entries.size
        override fun getItem(i:Int):Any=entries[i]
        override fun getItemId(i:Int)=i.toLong()
        override fun getViewTypeCount()=2
        override fun getItemViewType(i:Int)=if(entries[i].topic==null)0 else 1
        override fun areAllItemsEnabled()=false
        override fun isEnabled(i:Int)=entries[i].topic!=null
        override fun getView(i:Int,old:View?,parent:ViewGroup):View{
            val e=entries[i]
            if(e.topic==null){
                val view=old as? TextView ?: text("",14,GOLD,true)
                view.text=e.header
                view.setPadding(dp(2),dp(8),dp(2),dp(6))
                view.layoutParams=AbsListView.LayoutParams(-1,-2)
                return view
            }
            return (old as? TopicRow ?: TopicRow()).apply{bind(e.topic)}
        }
    }

    inner class TopicRow:LinearLayout(a){
        @JvmField val card=row()
        @JvmField val lead=FrameLayout(a)
        @JvmField val art=ImageView(a)
        @JvmField val glyph=text("",14,GOLD,false)
        @JvmField val title=text("",14,TEXT,true)
        @JvmField val subtitle=text("",12,MUTED,false)
        @JvmField val arrow=text("",13,MUTED,false)
        @JvmField var bound:Topic?=null
        init {
            orientation=VERTICAL;setPadding(0,0,0,dp(5));layoutParams=AbsListView.LayoutParams(-1,-2)
            card.setPadding(dp(9),dp(7),dp(8),dp(7));card.minimumHeight=touch();card.background=a.bg(SURFACE,LINE,12f)
            addView(card,LayoutParams(-1,-2))
            glyph.gravity=Gravity.CENTER;IconGlyph.apply(glyph,"book-open-text",GOLD,22,false)
            lead.addView(glyph,FrameLayout.LayoutParams(-1,-1))
            art.scaleType=ImageView.ScaleType.FIT_CENTER;art.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
            lead.addView(art,FrameLayout.LayoutParams(-1,-1));card.addView(lead,LayoutParams(dp(38),dp(38)))
            val copy=column()
            title.maxLines=2;title.ellipsize=TextUtils.TruncateAt.END
            subtitle.maxLines=2;subtitle.ellipsize=TextUtils.TruncateAt.END
            add(copy,title,-2,0);add(copy,subtitle,-2,3)
            card.addView(copy,LayoutParams(0,-2,1f).apply{leftMargin=dp(8);rightMargin=dp(4)})
            arrow.gravity=Gravity.CENTER;IconGlyph.apply(arrow,"chevron-right",MUTED,18,false)
            card.addView(arrow,LayoutParams(dp(23),dp(32)))
            card.isClickable=true;card.isFocusable=true
            card.setOnClickListener{bound?.let{openArticle(it.title)}}
            a.pressFeedback(card)
        }
        fun bind(t:Topic){
            bound=t;title.text=t.title;title.paint.shader=null;subtitle.text=t.subtitle
            subtitle.visibility=if(t.subtitle.isEmpty())GONE else VISIBLE
            val role=t.role
            if(role!=null){
                TravellerInk.name(title,role,t.title)
                art.setImageBitmap(data.roleArtAt(role,if(role.evil())"evil" else "good",dp(38)))
                (art.drawable as? BitmapDrawable)?.isFilterBitmap=true
                ArtworkDesaturation.apply(art,data.grayscaleIcons)
                glyph.visibility=GONE;art.visibility=VISIBLE
            }else{
                art.setImageDrawable(null);art.visibility=GONE;glyph.visibility=VISIBLE
                val icon=when(t.group){
                    "Getting started"->"book-open";"Rulebook"->"shield";"At the table"->"users"
                    "Editions & characters"->"book-marked";"Updates"->"refresh-cw";else->"book-open-text"
                }
                IconGlyph.apply(glyph,icon,GOLD,22,false)
            }
            card.contentDescription="Open Wiki article: "+t.title
            pane?.register("wiki:"+t.title,card)
        }
    }

    class Reader(private val ui:WikiUi,@JvmField var requested:String){
        private val presentation=WikiReaderPresentation(ui,this)
        @JvmField var almanacHost:LinearLayout?=null
        lateinit var window:ScriptTools.Window
        @JvmField var job:Future<*>?=null
        @JvmField var token=0
        lateinit var original:TextView
        @JvmField val sectionViews=LinkedHashMap<Int,View>()
        lateinit var contents:LinearLayout
        @JvmField var linkedArtBudget=0
        @JvmField val shownRelated=HashSet<String>()

        fun open()=presentation.open()
        fun fetch()=presentation.fetch()
        fun unavailable()=presentation.unavailable()
        fun render(article:WikiClient.Article,sessionCopy:Boolean)=presentation.render(article,sessionCopy)
        fun officialRole(title:String?)=presentation.officialRole(title)
        fun officialEdition(title:String?)=presentation.officialEdition(title)
        fun teamColor(r:GrimoireData.Role)=presentation.teamColor(r)
        fun glyph(name:String,color:Int,size:Int)=ui.text("",13,color,false).apply{
            gravity=Gravity.CENTER;IconGlyph.apply(this,name,color,size,false);importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        fun roleImage(role:GrimoireData.Role,size:Int)=presentation.roleImage(role,size)
        fun characterHero(r:GrimoireData.Role)=presentation.characterHero(r)
        fun editionHero(code:String,title:String)=presentation.editionHero(code,title)
        fun buildContents(article:WikiClient.Article)=presentation.buildContents(article)
        fun semanticGlyph(semantic:String)=presentation.semanticGlyph(semantic)
        fun sectionHeading(b:WikiClient.Block,semantic:String)=presentation.sectionHeading(b,semantic)
        fun paragraph(b:WikiClient.Block,size:Int)=presentation.paragraph(b,size)
        fun enableLinks(v:TextView,runs:List<WikiClient.Run>)=presentation.enableLinks(v,runs)
        fun callout(b:WikiClient.Block,semantic:String)=presentation.callout(b,semantic)
        fun example(b:WikiClient.Block)=presentation.example(b)
        fun listItem(b:WikiClient.Block)=presentation.listItem(b)
        class RoleItem(@JvmField val role:GrimoireData.Role,@JvmField val label:String,@JvmField val target:String?)
        class RoleSequence(@JvmField val items:List<RoleItem>,@JvmField val end:Int)
        fun separators(text:String)=presentation.separators(text)
        fun pureRoles(text:String,runs:List<WikiClient.Run>)=presentation.pureRoles(text,runs)
        fun blockRoles(b:WikiClient.Block)=presentation.blockRoles(b)
        fun roleSequence(blocks:List<WikiClient.Block>,start:Int)=presentation.roleSequence(blocks,start)
        fun fitSingleWord(v:TextView,name:String,width:Int)=presentation.fitSingleWord(v,name,width)
        fun roleGrid(items:List<RoleItem>,widthPx:Int)=presentation.roleGrid(items,widthPx)
        fun definitionPrefix(b:WikiClient.Block)=presentation.definitionPrefix(b)
        fun definitionRun(blocks:List<WikiClient.Block>,i:Int)=presentation.definitionRun(blocks,i)
        class Placement(@JvmField val cell:WikiClient.Cell,@JvmField val row:Int,@JvmField val col:Int,
                        @JvmField val rs:Int,@JvmField val cs:Int)
        fun table(rows:List<WikiClient.Block>)=presentation.table(rows)
        fun tableCellView(cell:WikiClient.Cell)=presentation.tableCellView(cell)
        fun media(b:WikiClient.Block,hero:GrimoireData.Role?)=presentation.media(b,hero)
        fun collectLinks(runs:List<WikiClient.Run>,links:LinkedHashMap<String,GrimoireData.Role>,own:GrimoireData.Role?)=presentation.collectLinks(runs,links,own)
        fun addRelated(target:LinearLayout,links:LinkedHashMap<String,GrimoireData.Role>,own:GrimoireData.Role?)=presentation.addRelated(target,links,own)
        fun spans(b:WikiClient.Block)=spans(b.text,b.runs)
        fun spans(value:String,runs:List<WikiClient.Run>):SpannableString=presentation.spans(value,runs)
    }

    companion object {
        @JvmField val IO=Executors.newSingleThreadExecutor{r->Thread(r,"wiki-public-reader").apply{isDaemon=true}}
        private val STATES=WeakHashMap<MainActivity,State>()
        @JvmField val INDEX=arrayOf(
            Topic("Getting started","Rules Explanation","Player briefing and game flow"),
            Topic("Getting started","Setup","Prepare the table and choose the characters"),
            Topic("Getting started","Glossary","Terms used during play"),
            Topic("Rulebook","Abilities","Ability timing and interactions"),
            Topic("Rulebook","States","Alive, dead, drunk and poisoned"),
            Topic("Rulebook","Teensyville","Small-player games"),
            Topic("At the table","Storyteller Advice","Running games and adjudicating"),
            Topic("At the table","Player Strategy","Advice for good and evil players"),
            Topic("At the table","Script Tool","Custom character lists"),
            Topic("Editions & characters","Trouble Brewing","Core edition"),
            Topic("Editions & characters","Bad Moon Rising","Core edition"),
            Topic("Editions & characters","Sects & Violets","Core edition"),
            Topic("Editions & characters","Travellers","Players who join and leave"),
            Topic("Editions & characters","Fabled","Storyteller-selected modifiers"),
            Topic("Editions & characters","Loric","Special rules and characters"),
            Topic("Editions & characters","Experimental","Additional released characters"),
            Topic("Updates","Changelog","Official Wiki changes")
        )
        @JvmStatic fun saveAdaptiveState(a:MainActivity,out:Bundle){
            val state=STATES[a]?:return
            val b=Bundle().apply{putString("query",state.query);putInt("first",state.first);putInt("offset",state.offset)}
            out.putBundle("nocturne.catalogue.wiki",b)
        }
        @JvmStatic fun restoreAdaptiveState(a:MainActivity,source:Bundle){
            val b=source.getBundle("nocturne.catalogue.wiki")?:return
            val state=STATES.getOrPut(a){State()}
            state.query=b.getString("query","")
            state.first=maxOf(0,b.getInt("first"));state.offset=b.getInt("offset")
        }
        @JvmStatic fun open(a:MainActivity,title:String?)=WikiUi(a).openArticle(title)
        @JvmStatic fun editionTitle(edition:String?)=
            if(edition in listOf("tb","bmr","snv","taf")) GrimoireData.EDITIONS[edition] else null
        @JvmStatic fun openIndex(a:MainActivity){
            val ui=WikiUi(a);val window=ScriptTools.Window(a,"Wiki")
            window.root.removeView(window.scroll)
            val content=ui.content(false)
            content.setPadding(a.dp(16f),a.dp(8f),a.dp(16f),a.dp(12f))
            window.root.addView(content,LinearLayout.LayoutParams(-1,0,1f))
            window.onDismiss{ui.cancelSearch()}
        }
        @JvmStatic fun fold(s:String?)=s?.lowercase(Locale.ROOT)?.trim{it<=' '}.orEmpty()
        @JvmStatic fun teamLabel(team:String?)=when(team){
            "townsfolk"->"Townsfolk";"outsider"->"Outsider";"minion"->"Minion";"demon"->"Demon"
            "traveller"->"Traveller";"fabled"->"Fabled";"loric"->"Loric";else->"Character"
        }
        @JvmStatic fun renderAlmanac(a:MainActivity,role:GrimoireData.Role,article:WikiClient.Article,
                                     host:LinearLayout,contents:LinearLayout,referenceAnchor:View){
            AlmanacArticleRenderer.render(a,role,article,host,contents,referenceAnchor)
        }
        @JvmStatic fun renderFlavour(a:MainActivity,article:WikiClient.Article,host:LinearLayout){
            val ui=WikiUi(a);val reader=ui.reader(article.title)
            for(b in article.blocks)if(b.semantic==WikiClient.Semantic.QUOTE&&b.section==WikiClient.Semantic.BODY&&b.text.isNotEmpty())
                ui.add(host,reader.callout(b,"QUOTE"),-2,5)
        }
    }
}
