package com.pocketgrimoire.v2.nativeapp

import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.net.URI
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.function.Consumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE

/** Native selected Homebrew reference. Public read only, source-aware save, bounded image page. */
internal class HomebrewArticleUi(@JvmField val ui:CharactersUi,@JvmField val loader:Loader){
    fun interface Loader{fun load(source:String):CompletableFuture<HomebrewArticle>}
    @JvmField val a=ui.a
    @JvmField val store=ui.homebrew
    constructor(ui:CharactersUi):this(ui,Loader(ui.homebrew::fetchArticle))
    fun dp(v:Float)=a.dp(v)
    private fun dp(v:Int)=dp(v.toFloat())
    fun add(l:LinearLayout,v:View,h:Int,margin:Int)=ui.add(l,v,h,margin)
    fun text(value:String,size:Int,color:Int,bold:Boolean):TextView=ui.text(value,size.toFloat(),color,bold).apply{setLineSpacing(dp(2).toFloat(),1.06f)}
    fun card():LinearLayout=ui.column().apply{setPadding(dp(12),dp(9),dp(12),dp(10));background=a.bg(SURFACE,LINE,14f)}
    fun sectionIcon(title:String):String{
        val k=title.lowercase(Locale.ROOT)
        return when{ k.contains("summary")->"book-open";k.contains("run")->"list";k.contains("example")->"layers"
            k.contains("tip")||k.contains("strategy")->"lightbulb";k.contains("bluff")->"eye-off";k.contains("jinx")->"link"
            k.contains("night")->"moon";k.contains("remind")->"bookmark";k.contains("comment")->"message-square";else->"file-text"}
    }
    fun heading(root:LinearLayout,title:String){
        val h=text(title,19,GOLD,true);IconGlyph.apply(h,sectionIcon(title),GOLD,18,true);h.gravity=Gravity.CENTER_VERTICAL;add(root,h,-2,13)
    }
    fun entry(article:HomebrewArticle?):HomebrewCatalog.Entry?=article?.preview?.entries()?.singleOrNull()
    fun saved(source:String):Boolean {
        for(e in ui.importedById.values)try{if(URI.create(e.sourceUrl()).path==URI.create(source).path)return true}catch(_:Exception){}
        return false
    }
    fun open(c:HomebrewIndex.Card,art:HomebrewArtCache.Page?,changed:Runnable?){
        open(c.page,c.name,c.team,c.ability,c.creator,c.thumb,null,art,changed)
    }
    fun openImported(local:HomebrewCatalog.Entry?,changed:Runnable?){
        if(local!=null)open(local.sourceUrl(),local.name(),local.team(),local.ability(),local.creator(),local.previewArtwork(),local,null,changed)
    }
    fun open(source:String,title:String,team:String,ability:String,creator:String,thumb:String,local:HomebrewCatalog.Entry?,art:HomebrewArtCache.Page?,changed:Runnable?){
        val url=try{HomebrewCatalog.pageUri(source).toString()}catch(_:RuntimeException){return}
        val target=ui.pane?.takeIf{it.root.isAttachedToWindow}
        val detailKey="article:"+URI.create(url).path
        val channel=if(ui.state.homebrewTab==0&&a.data.homebrewDiscovery)"glossary:discover" else "glossary:saved"
        val ticket=AdaptiveCataloguePane.compactTicket(a,channel,detailKey)
        val builder=Consumer<LinearLayout>{l->
            val scroll=ScrollView(a)
            // Existing Alpha05 native scrollbar policy intentionally retained.
            scroll.isVerticalScrollBarEnabled=false
            val page=ui.column();scroll.addView(page,FrameLayout.LayoutParams(-1,-2));l.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
            val footer=ui.row()
            val original=ui.icon("external-link","Open original on botchomebrew.wiki"){a.openSite(url)}
            footer.addView(original,LinearLayout.LayoutParams(ui.touch(),ui.touch()))
            val save=ui.action(if(saved(url))"Saved" else "Save character","bookmark",true,Runnable{})
            footer.addView(save,LinearLayout.LayoutParams(0,ui.touch(),1f).apply{leftMargin=dp(6)})
            add(l,footer,ui.touch(),6);save.isEnabled=!saved(url);save.contentDescription=if(saved(url))"Character saved" else "Save selected character"
            val own=HomebrewArtCache.Page(HomebrewArtCache.get(a));own.activate()
            l.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
                override fun onViewAttachedToWindow(v:View){own.activate()}
                override fun onViewDetachedFromWindow(v:View){own.detach()}
            })
            var loaded:HomebrewArticle?=null;var request=false;var generation=0
            val paint=Consumer<HomebrewArticle?>{article->
                loaded=article;page.removeAllViews();render(page,article,title,team,ability,creator,thumb,local,own,true,changed)
            }
            lateinit var refresh:Runnable
            refresh=Runnable{
                if(request||!a.data.homebrewDiscovery||ScriptTools.definitelyOffline(a))return@Runnable
                request=true;val token=++generation
                val status=text("Loading public almanac…",13,MUTED,false);add(page,status,-2,8)
                loader.load(url).whenComplete{result,error->a.runOnUiThread{
                    if(token!=generation||!l.isAttachedToWindow)return@runOnUiThread
                    request=false
                    if(!a.data.homebrewDiscovery)return@runOnUiThread
                    if(error!=null||result==null){
                        status.text="Full almanac unavailable · Local details are retained"
                        add(page,ui.action("Retry","rotate-cw",false){page.removeView(status);refresh.run()},ui.touch(),5)
                    }else paint.accept(result)
                }}
            }
            l.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener{
                override fun onViewAttachedToWindow(v:View)=Unit
                override fun onViewDetachedFromWindow(v:View){generation++;if(target==null)AdaptiveCataloguePane.closeCompact(a,channel,detailKey,ticket)}
            })
            save.setOnClickListener{
                if(saved(url)||!a.data.homebrewDiscovery)return@setOnClickListener
                val article=loaded
                if(entry(article)==null){a.toast("Load the public character export first");return@setOnClickListener}
                save.isEnabled=false;save.text="Saving…"
                store.saveArticle(article).whenComplete{result,error->a.runOnUiThread{
                    if(!l.isAttachedToWindow)return@runOnUiThread
                    if(error==null&&result!=null){
                        ui.reloadCatalogue();save.text=if(saved(url))"Saved" else "Save character";save.isEnabled=!saved(url)
                        a.toast(when{result.errors().isNotEmpty()->"Role saved; some offline content unavailable";result.imported().isEmpty()->"Character already saved or ID conflict";else->"Homebrew character saved offline"})
                        changed?.run()
                    }else{save.isEnabled=true;save.text="Save character";a.toast("Public character could not be saved")}
                }}
            }
            var cached=HomebrewArticle.CACHE.get(url)
            if(cached==null&&local!=null)cached=store.savedArticle(local)
            paint.accept(cached)
            if(!saved(url)&&!a.data.homebrewDiscovery)save.isEnabled=false
            if(cached==null){
                if(a.data.homebrewDiscovery&&!ScriptTools.definitelyOffline(a))l.post(refresh)
                else add(page,text("Offline/local character details",12,MUTED,false),-2,8)
            }
        }
        if(target!=null)target.page(detailKey,title,builder)else a.openBottom(title,720,builder)
    }
    fun render(page:LinearLayout,article:HomebrewArticle?,title:String,team:String,ability:String,creator:String,thumb:String,local:HomebrewCatalog.Entry?,art:HomebrewArtCache.Page,ownArt:Boolean,changed:Runnable?){
        val selected=entry(article)?:local;val role=selected?.role()
        val nameValue=role?.name?:title
        val teamValue=role?.team?:team
        val abilityValue=role?.ability?:article?.ability?.takeIf{it.isNotEmpty()}?:ability
        val creatorValue=selected?.creator()?.takeIf{it.isNotEmpty()}?:creator
        val thumbValue=if(thumb.isEmpty()&&selected!=null)selected.previewArtwork()else thumb
        val horizontal=ScriptTools.shortLandscape(a)||AdaptiveCataloguePane.width(page,a,dp(300))>=dp(490)
        val hero=card();val main=if(horizontal)ui.row()else hero;val words=if(horizontal)ui.column()else hero
        if(horizontal){main.gravity=Gravity.CENTER_VERTICAL;add(hero,main,-2,0)}
        val icon=HomebrewArtCache.Preview(a)
        main.addView(icon,LinearLayout.LayoutParams(if(horizontal)dp(80)else dp(125),if(horizontal)dp(80)else dp(115)).apply{gravity=Gravity.CENTER})
        if(horizontal)main.addView(words,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(10)})
        icon.onState{
            val height=if(icon.state=="unavailable")dp(36)else if(horizontal)dp(80)else dp(115)
            val params=icon.layoutParams
            if(params!=null&&params.height!=height){params.height=height;icon.layoutParams=params}
        }
        val savedIcon=role?.let{HomebrewCatalog.cachedArt(a,it.raw)}
        if(savedIcon!=null){if(ownArt)art.pageKeys(emptyList(),false);icon.ready(savedIcon,false)}
        else{
            if(ownArt)art.pageKeys(listOf(thumbValue),a.data.homebrewDiscovery&&!ScriptTools.definitelyOffline(a))
            art.bind(icon,thumbValue);if(role!=null&&thumbValue.isEmpty())RoleArtwork.watch(icon,a.data,role)
        }
        val name=text(nameValue,if(horizontal)21 else 25,if(teamValue=="loric")TravellerInk.loricColor() else GOLD,true).apply{gravity=if(horizontal)Gravity.START else Gravity.CENTER;text=TravellerInk.text(nameValue,teamValue)}
        if(!ScriptTools.shortLandscape(a))add(words,name,-2,3)
        val meta=(if(teamValue.isEmpty())"Homebrew" else CharactersUi.teamLabel(teamValue))+(if(creatorValue.isNotEmpty())" · "+creatorValue else "")
        add(words,text(meta,13,MUTED,false).apply{gravity=if(horizontal)Gravity.START else Gravity.CENTER},-2,4)
        add(words,text(abilityValue,if(horizontal)15 else 17,TEXT,true),-2,8)
        if(article!=null&&article.quote.isNotEmpty()){
            val quote=text(article.quote,13,MUTED,false).apply{setTypeface(typeface,Typeface.ITALIC);gravity=Gravity.CENTER}
            add(hero,quote,-2,8)
        }
        add(page,hero,-2,4)
        add(page,text("botchomebrew.wiki · Community-created character",11,MUTED,false).apply{gravity=Gravity.CENTER},-2,6)
        val shown=HashSet<String>()
        if(article!=null){
            if(article.sections.isEmpty())add(page,text("Full almanac unavailable; public role definition retained",13,MUTED,false),-2,8)
            for(section in article.sections){
                val label=section.title()
                if(label.isNotEmpty()){heading(page,label);shown.add(label.lowercase(Locale.ROOT))}
                val box=card();section.blocks().forEach{renderBlock(box,it,changed)};add(page,box,-2,5)
            }
        }
        if(role!=null){
            if(role.first.isNotEmpty()&&!shown.contains("first night"))detail(page,"First night",role.first)
            if(role.other.isNotEmpty()&&!shown.contains("other nights"))detail(page,"Other nights",role.other)
            if(role.reminders.isNotEmpty()&&!shown.contains("reminders")){
                heading(page,"Reminders");val box=card()
                for(reminder in role.reminders){val row=text(reminder,14,TEXT,true);IconGlyph.apply(row,"bookmark",GOLD,16,true);add(box,row,-2,5)}
                add(page,box,-2,5)
            }
            val j=role.raw.optJSONArray("jinxes")
            if(j!=null&&j.length()>0&&!shown.contains("jinxes")){
                heading(page,"Jinxes");val box=card()
                for(i in 0 until minOf(80,j.length())){
                    val x=j.optJSONObject(i)?:continue;val id=x.optString("id");val reason=x.optString("reason")
                    if(reason.isEmpty())continue
                    val other=a.data.official[id];val row=ui.row().apply{gravity=Gravity.CENTER_VERTICAL}
                    if(other!=null){val image=ImageView(a);CharacterPanel.bindArt(a,other,image,dp(42));row.addView(image,LinearLayout.LayoutParams(dp(44),dp(44)))}
                    val copy=ui.column()
                    add(copy,text(other?.name?:id,14,GOLD,true),-2,0);add(copy,text(reason,13,TEXT,false),-2,4)
                    row.addView(copy,LinearLayout.LayoutParams(0,-2,1f))
                    if(other!=null)row.setOnClickListener{WikiUi.open(a,other.name)}
                    add(box,row,-2,6)
                }
                add(page,box,-2,5)
            }
        }
        if(article!=null&&!article.fields.isEmpty()){
            heading(page,"Information");val box=card()
            for(f in article.fields){add(box,text(f.title(),12,GOLD,true),-2,6);add(box,rich(f.text(),emptyList(),emptyList(),f.links(),changed),-2,2)}
            add(page,box,-2,5)
        }
        if(article!=null)comments(page,article)
    }
    private fun comments(page:LinearLayout,article:HomebrewArticle){
        heading(page,"Comments");val box=card()
        if(article.commentsKnown){
            if(article.comments.isEmpty())add(box,text("No comments yet",14,MUTED,false),-2,2)
            for(c in article.comments){
                val comment=card();val author=c.author()+(if(c.date().isEmpty())"" else " · "+c.date())
                if(author.isNotEmpty())add(comment,text(author,12,GOLD,true),-2,0)
                add(comment,text(c.text(),14,TEXT,false),-2,5)
                box.addView(comment,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(5);leftMargin=dp(minOf(20,c.depth()*9))})
            }
        }else{
            add(box,text("Live discussion is not available to the native reader yet.",13,MUTED,false),-2,2)
            add(box,ui.action("Read discussion on source","external-link",false){a.openSite(article.source+"#sec-comments")},ui.touch(),7)
        }
        add(page,box,-2,5)
    }
    fun detail(page:LinearLayout,title:String,value:String){heading(page,title);val box=card();add(box,text(value,14,TEXT,false),-2,0);add(page,box,-2,5)}
    fun renderBlock(root:LinearLayout,b:HomebrewArticle.Block,changed:Runnable?){
        val t=rich(b.text(),b.bold(),b.italic(),b.links(),changed)
        when(b.kind()){
            HomebrewArticle.Kind.EXAMPLE,HomebrewArticle.Kind.TABLE,HomebrewArticle.Kind.QUOTE->{
                val example=card().apply{background=a.bg(PANEL,LINE,a.innerRadius(14f,7f))}
                var related:GrimoireData.Role?=null
                if(b.kind()==HomebrewArticle.Kind.TABLE){
                    for(link in b.links()){
                        val wiki=WikiClient.titleFromHref(link.url())
                        if(wiki!=null)related=a.data.official.values.firstOrNull{it.name.equals(wiki,ignoreCase=true)}
                        if(related!=null)break
                    }
                }
                if(related!=null){val row=ui.row().apply{gravity=Gravity.CENTER_VERTICAL};val icon=ImageView(a)
                    CharacterPanel.bindArt(a,related,icon,dp(42));row.addView(icon,LinearLayout.LayoutParams(dp(48),dp(48)))
                    row.addView(t,LinearLayout.LayoutParams(0,-2,1f));add(example,row,-2,0)
                }else add(example,t,-2,0)
                add(root,example,-2,7)
            }
            HomebrewArticle.Kind.BULLET->{val row=ui.row();row.addView(text("•",15,GOLD,true),LinearLayout.LayoutParams(dp(16),-2));row.addView(t,LinearLayout.LayoutParams(0,-2,1f));add(root,row,-2,6)}
            else->add(root,t,-2,6)
        }
    }
    fun rich(value:String,bold:List<String>,italic:List<String>,links:List<HomebrewArticle.Link>,changed:Runnable?):TextView{
        val t=text(value,14,TEXT,false);val s=SpannableString(value)
        bold.forEach{span(s,it,StyleSpan(Typeface.BOLD))}
        italic.forEach{span(s,it,StyleSpan(Typeface.ITALIC))}
        links.forEach{link->span(s,link.label(),ArticleLinkSpan{openLink(link,changed)})}
        t.text=s;if(links.isNotEmpty())t.movementMethod=LinkMovementMethod.getInstance();return t
    }
    private fun span(s:SpannableString,term:String,style:Any){val at=s.toString().indexOf(term);if(at>=0&&term.isNotEmpty())s.setSpan(style,at,at+term.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)}
    fun openLink(link:HomebrewArticle.Link,changed:Runnable?){
        val official=WikiClient.titleFromHref(link.url())
        if(official!=null){WikiUi.open(a,official);return}
        try{
            val uri=HomebrewCatalog.exportUri(link.url())
            if(uri.path.startsWith("/c/")){if(a.data.homebrewDiscovery)open(uri.toString(),link.label(),"","","","",null,null,changed)}
            else a.openSite(uri.toString())
        }catch(_:RuntimeException){}
    }
}
