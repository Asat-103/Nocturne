package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED

/** Offline index plus explicit online search. The bridge exposes existing package-level fields to Java callers. */
internal class WikiIndexController(private val ui:WikiUi){
    private val a get()=ui.a
    private val root get()=ui.root
    private val state get()=ui.state
    private val search get()=ui.search
    private val status get()=ui.status
    private val list get()=ui.list
    private val adapter get()=ui.adapter
    private fun dp(n:Int)=ui.dp(n.toFloat())
    private fun touch()=ui.touch()
    private fun column()=ui.column()
    private fun row()=ui.row()
    private fun add(host:LinearLayout,child:View,h:Int,gap:Int)=ui.add(host,child,h,gap)
    private fun text(value:String,size:Int,color:Int,bold:Boolean)=ui.text(value,size,color,bold)
    fun content(adaptive:Boolean):View{
        val outer=column()
        ui.pane=if(adaptive&&a.currentHomeTab==7)AdaptiveCataloguePane.mount(a,outer,"wiki","Official Wiki reader")else null
        ui.root=ui.pane?.list?:outer
        root.isFocusableInTouchMode=true;root.setPadding(0,dp(2),0,0)
        val config=a.resources.configuration
        val tablet=AdaptiveCataloguePane.tablet(a)
        ui.compactIndex=config.screenHeightDp<500&&config.screenWidthDp>config.screenHeightDp
        val sourceRow=row();val credit=column()
        add(credit,text(if(ui.compactIndex)"BOTC Wiki" else "Blood on the Clocktower Wiki",14,GOLD,true),-2,0)
        add(credit,text("The Pandemonium Institute",if(ui.compactIndex)10 else 11,MUTED,false),-2,3)
        sourceRow.addView(credit,LinearLayout.LayoutParams(0,-2,1f))
        sourceRow.addView(ui.icon("external-link","Open official Wiki",false){a.openSite(WikiClient.original("Main Page"))},LinearLayout.LayoutParams(touch(),touch()))
        sourceRow.addView(ui.icon("rotate-cw","Check for updated official almanacs",false){OfficialAlmanacs.showDownload(a)},LinearLayout.LayoutParams(touch(),touch()))
        if(!ui.compactIndex)add(root,sourceRow,-2,0)
        val find=row()
        ui.search=a.edit("Search the Wiki",state.query).apply{
            isSingleLine=true;setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(13).toFloat());setPadding(dp(10),0,dp(10),0)
            background=a.bg(PANEL,GOLD,10f);filters=arrayOf(InputFilter.LengthFilter(160));imeOptions=EditorInfo.IME_ACTION_SEARCH
            contentDescription="Search the Wiki"
        }
        find.addView(if(tablet)ScriptTools.clearableField(a,search)else search,LinearLayout.LayoutParams(0,touch(),1f))
        find.addView(ui.icon("search","Search official Wiki online",true,Runnable(::searchOnline)),LinearLayout.LayoutParams(touch(),touch()).apply{leftMargin=dp(6)})
        if(ui.compactIndex){
            val toolbar=row();toolbar.addView(sourceRow,LinearLayout.LayoutParams(0,-2,1.1f))
            toolbar.addView(find,LinearLayout.LayoutParams(0,-2,2f).apply{leftMargin=dp(7)})
            add(root,toolbar,-2,0)
        }else if(!tablet)add(root,find,-2,7)
        ui.status=text("",12,MUTED,false).apply{setPadding(dp(2),dp(1),dp(2),0)}
        add(root,status,-2,6)
        ui.list=ListView(a).apply{
            divider=null;dividerHeight=0;selector=ColorDrawable(Color.TRANSPARENT);isVerticalScrollBarEnabled=false;clipToPadding=false;setPadding(0,dp(2),0,dp(5))
        }
        ui.adapter=ui.TopicAdapter();list.adapter=adapter
        root.addView(list,LinearLayout.LayoutParams(-1,0,1f).apply{topMargin=dp(2)})
        if(tablet&&!ui.compactIndex)AdaptiveCataloguePane.controlRow(a,root,find,560,4)
        search.addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence,start:Int,count:Int,after:Int)=Unit
            override fun onTextChanged(s:CharSequence,start:Int,before:Int,count:Int){
                state.query=s.toString();state.remote=null;state.first=0;state.offset=0;cancelSearch();renderLocal(false)
            }
            override fun afterTextChanged(s:Editable)=Unit
        })
        search.setOnEditorActionListener{_,_,_->searchOnline();true}
        list.setOnScrollListener(object:AbsListView.OnScrollListener{
            override fun onScrollStateChanged(v:AbsListView,s:Int)=Unit
            override fun onScroll(v:AbsListView,first:Int,count:Int,total:Int){
                if(total>0){state.first=first;state.offset=list.getChildAt(0)?.top?:0}
            }
        })
        root.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
            override fun onViewAttachedToWindow(v:View)=Unit
            override fun onViewDetachedFromWindow(v:View){cancelSearch()}
        })
        val remote=state.remote
        if(remote!=null&&WikiUi.fold(state.query).isNotEmpty())renderRemote(remote,true)else renderLocal(true)
        root.requestFocus()
        if(adaptive&&a.currentHomeTab==7){
            val pane=ui.pane
            val key=if(pane!=null)pane.selected()else AdaptiveCataloguePane.remembered(a,"wiki")
            if(key.startsWith("wiki:")){
                val title=key.substring(5)
                if(pane!=null)pane.restore(key){ui.openArticle(title)}else AdaptiveCataloguePane.restoreCompact(a,root,"wiki",key){ui.openArticle(title)}
            }
        }
        return outer
    }
    fun hideKeyboard(){
        if(ui.hasSearch())try{(a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(search.windowToken,0)}catch(_:Exception){}
    }
    fun cancelSearch(){ui.generation++;ui.pending?.cancel(true);ui.pending=null}
    private fun select(restore:Boolean){
        if(restore&&adapter.count>0)list.setSelectionFromTop(minOf(state.first,adapter.count-1),state.offset)else list.setSelection(0)
    }
    fun renderLocal(restore:Boolean){
        val q=WikiUi.fold(state.query);val entries=ArrayList<WikiUi.Topic>()
        for(topic in WikiUi.INDEX)if(q.isEmpty()||WikiUi.fold(topic.title+" "+topic.subtitle+" "+topic.group).contains(q))entries.add(topic)
        if(q.isNotEmpty()){
            val matches=ui.data.official.values.filter{WikiUi.fold(it.name+" "+it.id).contains(q)}.sortedBy{WikiUi.fold(it.name)}
            matches.forEach{entries.add(WikiUi.Topic("Character articles",it.name,WikiUi.teamLabel(it.team),it))}
        }
        status.text=if(q.isEmpty())"Wiki index" else "${entries.size} local matches · search online for more"
        status.visibility=if(ui.compactIndex&&q.isEmpty())View.GONE else View.VISIBLE
        adapter.replace(entries);select(restore)
    }
    fun searchOnline(){
        val q=WikiClient.query(state.query)
        if(q.isEmpty()){cancelSearch();renderLocal(false);return}
        hideKeyboard();cancelSearch();val token=ui.generation;status.visibility=View.VISIBLE;status.text="Searching official Wiki…"
        ui.pending=WikiUi.IO.submit{
            val answer=try{ui.source.search(q)}catch(_:Exception){null}
            a.runOnUiThread{
                if(token!=ui.generation||!ui.hasRoot()||!root.isAttachedToWindow)return@runOnUiThread
                ui.pending=null
                if(answer==null){renderLocal(false);status.text="Wiki unavailable · local index"}
                else{state.remote=answer;state.first=0;state.offset=0;renderRemote(answer,false)}
            }
        }
    }
    fun renderRemote(results:List<WikiClient.Result>,restore:Boolean){
        val rows=results.map{r->
            val role=ui.data.official.values.firstOrNull{WikiUi.fold(it.name)==WikiUi.fold(r.title)}
            WikiUi.Topic("Wiki results",r.title,if(role==null)"" else WikiUi.teamLabel(role.team),role)
        }
        status.visibility=View.VISIBLE;status.text="${results.size} Wiki "+(if(results.size==1)"result" else "results")
        adapter.replace(rows);select(restore)
    }
    fun openArticle(title:String?){val safe=WikiClient.title(title)?:return;hideKeyboard();cancelSearch();ui.reader(safe).open()}
}
