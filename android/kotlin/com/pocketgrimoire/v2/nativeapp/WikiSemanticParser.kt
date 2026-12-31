package com.pocketgrimoire.v2.nativeapp

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.io.IOException
import java.util.ArrayDeque
import java.util.Locale
import com.pocketgrimoire.v2.nativeapp.WikiClient.*
import com.pocketgrimoire.v2.nativeapp.WikiClient.Companion.MAX_BLOCKS
import com.pocketgrimoire.v2.nativeapp.WikiClient.Companion.MAX_TEXT
import com.pocketgrimoire.v2.nativeapp.WikiClient.Companion.MAX_BYTES
import com.pocketgrimoire.v2.nativeapp.WikiClient.Companion.STRUCTURAL

/** Bounded, ordered DOM-to-native semantic records. The public Java record ABI is retained. */
internal open class WikiSemanticParser(@JvmField val articleTitle:String,supplied:JSONArray?,@JvmField val characterPage:Boolean){
    @JvmField val blocks=ArrayList<Block>()
    @JvmField val sections=ArrayList<Section>()
    @JvmField val media=ArrayList<MediaRef>()
    @JvmField val headings=ArrayDeque<Section>()
    @JvmField val anchors=HashSet<String>()
    @JvmField val apiAnchors=HashMap<String,ArrayDeque<String>>()
    @JvmField var chars=0
    @JvmField var runs=0
    @JvmField var nextGroup=1
    @JvmField var summaryFirst=false
    init {
        if(supplied!=null)for(i in 0 until minOf(supplied.length(),MAX_SECTIONS)){
            val row=supplied.optJSONObject(i)?:continue
            val line=row.optString("line");if(line.length>512)continue
            val label=normalized(Jsoup.parseBodyFragment(line).text())
            val anchor=safeAnchor(row.optString("anchor"))
            if(label.isNotEmpty()&&anchor.isNotEmpty())apiAnchors.getOrPut(label){ArrayDeque()}.add(anchor)
        }
    }
    private fun safeAnchor(value:String):String{
        val s=boundedPlain(value,180)
        return if(s.isEmpty()||s.any{it in "/\\?#:%<>"})"" else s
    }
    fun section():Semantic=headings.peek()?.semantic?:Semantic.BODY
    fun sectionTitle():String=headings.peek()?.title?:""
    fun group():Int=nextGroup++
    @Throws(IOException::class) fun add(b:Block?){
        if(b==null)return
        val n=b.runs.size+b.cells.sumOf{it.runs.size}
        if(blocks.size>=MAX_BLOCKS||chars+b.text.length>MAX_TEXT||runs+n>MAX_RUNS)tooComplex()
        blocks.add(b);chars+=b.text.length;runs+=n
    }
    @Throws(IOException::class) fun inline(e:Element,kind:Kind,level:Int):Block?=Inline().let{it.add(e);it.block(kind,level)}
    fun enrich(b:Block?,semantic:Semantic,group:Int,ordered:Boolean,ordinal:Int,continuation:Boolean,anchor:String,cells:List<Cell>,ref:MediaRef?):Block?{
        if(b==null)return null
        val actual=if(semantic==Semantic.BODY)section()else semantic
        return Block(b.kind,b.level,b.text,b.runs,actual,section(),group,ordered,ordinal,continuation,anchor,sectionTitle(),cells,ref)
    }
    private fun paragraphSemantic(b:Block,explicit:Semantic):Semantic{
        if(explicit!=Semantic.BODY)return explicit
        if(section()==Semantic.SUMMARY&&summaryFirst&&characterPage){
            val s=b.text.trim{it<=' '}
            val quoted=s.length>2&&((s.startsWith("\"")&&s.endsWith("\""))||(s.startsWith("“")&&s.endsWith("”"))||(s.startsWith("‘")&&s.endsWith("’")))
            val bold=b.runs.any{it.style==Style.BOLD&&it.start==0&&it.end>=b.text.length-1}
            summaryFirst=false
            if(quoted||bold)return Semantic.ABILITY
        }
        return section()
    }
    private fun paragraph(b:Block?,semantic:Semantic,group:Int){
        if(b==null)return
        val actual=paragraphSemantic(b,semantic)
        if(section()==Semantic.SUMMARY)summaryFirst=false
        add(enrich(b,actual,group,false,0,false,"",emptyList(),null))
    }
    private fun heading(e:Element,level:Int){
        val b=inline(e,Kind.HEADING,level)?:return
        if(sections.size>=MAX_SECTIONS)tooComplex()
        while(headings.isNotEmpty()&&headings.peek().level>=level)headings.pop()
        var semantic=headingSemantic(b.text)
        if(semantic==Semantic.BODY&&headings.isNotEmpty())semantic=headings.peek().semantic
        var anchor=e.selectFirst(".mw-headline[id]")?.let{safeAnchor(it.id())}?:""
        if(anchor.isEmpty())anchor=safeAnchor(e.id())
        val api=apiAnchors[normalized(b.text)]
        if(api!=null&&api.isNotEmpty()){val next=api.removeFirst();if(anchor.isEmpty())anchor=next}
        if(anchor.isEmpty())anchor="section-"+(sections.size+1)
        val base=anchor;var n=2
        while(!anchors.add(anchor)){anchor=base+"-"+n;n++}
        val section=Section(b.text,anchor,level,blocks.size,semantic)
        sections.add(section);headings.push(section);summaryFirst=semantic==Semantic.SUMMARY
        add(enrich(b,semantic,0,false,0,false,anchor,emptyList(),null))
    }
    private fun meaningful(child:Node)=if(child is TextNode)!child.isBlank else child is Element
    private fun structural(n:Node):Boolean{
        if(n !is Element)return false
        return STRUCTURAL.contains(n.normalName())||elementSemantic(n)!=Semantic.BODY||n.selectFirst("p,div,section,article,h1,h2,h3,h4,h5,h6,ul,ol,dl,table,blockquote,figure,aside,hr,img")!=null
    }
    private fun media(img:Element,caption:String?,inherited:Semantic,group:Int){
        media(img,if(caption.isNullOrEmpty())null else Block(Kind.PARAGRAPH,0,caption,emptyList()),inherited,group)
    }
    private fun mediaRef(img:Element,caption:String?):MediaRef{
        val alt=boundedPlain(img.attr("alt"),240);var target=""
        var parent:Element?=img.parent()
        var i=0
        while(parent!=null&&i<4){
            val tag=parent.normalName()
            if(tag=="a"){val found=WikiClient.titleFromHref(parent.attr("href"));if(found!=null)target=found;break}
            if(tag=="td"||tag=="th"||tag=="p")break
            parent=parent.parent();i++
        }
        if(target.isEmpty()&&characterPage&&normalized(alt)==normalized(articleTitle))target=articleTitle
        if(media.size>=MAX_MEDIA)tooComplex()
        val ref=MediaRef(alt,target,caption?:"");media.add(ref);return ref
    }
    private fun media(img:Element,caption:Block?,inherited:Semantic,group:Int){
        val ref=mediaRef(img,caption?.text?:"")
        if(ref.alt.isEmpty()&&ref.characterTitle.isEmpty()&&ref.caption.isEmpty())return
        val b=caption?:Block(Kind.PARAGRAPH,0,ref.alt,emptyList())
        add(enrich(b,Semantic.MEDIA,group,false,0,false,"",emptyList(),ref))
    }
    private fun figure(e:Element,depth:Int,inherited:Semantic,group:Int){
        val caption=e.selectFirst("figcaption")?.let{inline(it,Kind.PARAGRAPH,0)}
        var first=true
        for(img in e.select("img")){media(img,if(first)caption else null,inherited,group);first=false}
        if(first&&caption!=null)paragraph(caption,Semantic.CAPTION,group)
    }
    private fun mixedParagraph(e:Element,depth:Int,inherited:Semantic,group:Int){
        var pending=Inline()
        for(child in e.childNodes()){
            if(child is Element&&(child.normalName()=="img"||child.selectFirst("img")!=null)){
                paragraph(pending.block(Kind.PARAGRAPH,0),inherited,group);pending=Inline()
                if(child.normalName()=="img")media(child,"",inherited,group)
                else{for(img in child.select("img"))media(img,"",inherited,group);pending.add(child)}
                continue
            }
            pending.add(child)
        }
        paragraph(pending.block(Kind.PARAGRAPH,0),inherited,group)
    }
    private fun table(e:Element,inherited:Semantic,group:Int){
        val g=if(group==0)this.group()else group
        val caption=e.children().firstOrNull{it.normalName()=="caption"}
        if(caption!=null)add(enrich(inline(caption,Kind.PARAGRAPH,0),Semantic.CAPTION,g,false,0,false,"",emptyList(),null))
        for(tr in e.select("tr")){
            if(tr.closest("table")!==e)continue
            val cells=ArrayList<Cell>();val joined=Inline();var first=true;var hasContent=false
            for(cell in tr.children()){
                if(cell.normalName()!="td"&&cell.normalName()!="th")continue
                if(cells.size>=MAX_CELLS)tooComplex()
                val rich=Inline();rich.addCell(cell,0);val b=rich.block(Kind.PARAGRAPH,0)
                val header=cell.normalName()=="th"||(inherited==Semantic.INFOBOX&&first)
                val cellMedia=ArrayList<MediaRef>();for(img in cell.select("img"))cellMedia.add(mediaRef(img,""))
                cells.add(Cell(b?.text?:"",b?.runs?:emptyList(),header,span(cell,"colspan"),span(cell,"rowspan"),cellMedia))
                if(!first)joined.append(" · ");joined.join(b)
                hasContent=hasContent||b!=null||cellMedia.isNotEmpty();first=false
            }
            if(hasContent){val b=joined.block(Kind.TABLE,0)?:Block(Kind.TABLE,0,"",emptyList());add(enrich(b,inherited,g,false,0,false,"",cells,null))}
        }
    }
    private fun number(value:String,fallback:Int):Int=try{Integer.parseInt(value).let{if(it in -100000..100000)it else fallback}}catch(_:Exception){fallback}
    private class ListState(val marker:String){
        var pending=Inline();var continuation=false
        init{pending.append(marker+" ")}
        fun hasContent():Boolean {val x=pending.text.toString().trim{it<=' '};return x.isNotEmpty()&&x!=marker}
    }
    private fun flushList(state:ListState,semantic:Semantic,group:Int,ordered:Boolean,ordinal:Int,level:Int){
        if(state.hasContent())add(enrich(state.pending.block(Kind.LIST,minOf(6,level)),semantic,group,ordered,ordinal,state.continuation,"",emptyList(),null))
        state.pending=Inline();state.continuation=true
    }
    private fun listNode(child:Node,state:ListState,depth:Int,semantic:Semantic,group:Int,ordered:Boolean,ordinal:Int,level:Int){
        if(depth>40)tooComplex()
        if(child is Element){
            val tag=child.normalName()
            if(tag in setOf("ul","ol","table","blockquote","figure","img")){
                flushList(state,semantic,group,ordered,ordinal,level)
                if(tag=="ul"||tag=="ol")list(child,depth+1,semantic,group,level+1)else visit(child,depth+1,semantic,group)
                return
            }
            if(tag in setOf("p","div","section","article")){
                if(state.hasContent())state.pending.breakLine()
                if(child.childNodes().any(::structural)){
                    for(n in child.childNodes())listNode(n,state,depth+1,semantic,group,ordered,ordinal,level)
                    return
                }
            }
        }
        state.pending.add(child)
    }
    private fun list(e:Element,depth:Int,inherited:Semantic,group:Int,level:Int){
        val g=if(group==0)this.group()else group
        val ordered=e.normalName()=="ol";val reverse=e.hasAttr("reversed")
        val total=e.children().count{it.normalName()=="li"}
        var n=number(e.attr("start"),if(reverse)total else 1);val step=if(reverse)-1 else 1
        for(li in e.children()){
            if(li.normalName()!="li")continue
            if(ordered&&li.hasAttr("value"))n=number(li.attr("value"),n)
            val ordinal=if(ordered)n else 0
            val state=ListState(if(ordered)"$ordinal." else "•")
            for(child in li.childNodes())listNode(child,state,depth+1,inherited,g,ordered,ordinal,level)
            flushList(state,inherited,g,ordered,ordinal,level)
            if(ordered)n+=step
        }
    }
    @Throws(IOException::class) fun visit(e:Element,depth:Int,inherited:Semantic,inheritedGroup:Int){
        if(depth>40)tooComplex()
        val tag=e.normalName();val local=elementSemantic(e)
        val semantic=if(local==Semantic.BODY)inherited else local
        var group=inheritedGroup
        if(local in setOf(Semantic.EXAMPLE,Semantic.QUOTE,Semantic.INFOBOX,Semantic.ASIDE,Semantic.RULE))group=this.group()
        when{
            tag.matches(Regex("h[1-6]"))->{heading(e,Integer.parseInt(tag.substring(1)));return}
            tag in setOf("p","pre","figcaption","summary")->{if(e.selectFirst("img")!=null)mixedParagraph(e,depth,semantic,group)else paragraph(inline(e,Kind.PARAGRAPH,0),semantic,group);return}
            tag=="ul"||tag=="ol"->{list(e,depth,semantic,group,0);return}
            tag=="dl"->{
                val g=if(group==0)this.group()else group
                for(child in e.children()){
                    if(child.childNodes().any(::structural))visit(child,depth+1,Semantic.DEFINITION,g)
                    else add(enrich(inline(child,Kind.PARAGRAPH,if(child.normalName()=="dt")4 else 0),Semantic.DEFINITION,g,false,0,false,"",emptyList(),null))
                }
                return
            }
            tag=="table"->{table(e,semantic,group);return}
            tag=="figure"->{figure(e,depth,semantic,if(group==0)this.group()else group);return}
            tag=="img"->{media(e,"",semantic,group);return}
            tag=="hr"->{add(enrich(Block(Kind.PARAGRAPH,0,"",emptyList()),Semantic.DIVIDER,group,false,0,false,"",emptyList(),null));return}
        }
        if(!e.childNodes().any(::structural)){paragraph(inline(e,Kind.PARAGRAPH,0),semantic,group);return}
        var pending=Inline();var adjacentListGroup=0;var adjacentListTag=""
        for(child in e.childNodes()){
            if(structural(child)){
                val text=pending.block(Kind.PARAGRAPH,0)
                if(text!=null){paragraph(text,semantic,group);adjacentListGroup=0;adjacentListTag=""}
                pending=Inline();val c=child as Element;val ct=c.normalName()
                if(ct=="ul"||ct=="ol"){
                    if(group!=0)adjacentListGroup=group
                    else if(adjacentListGroup==0||adjacentListTag!=ct)adjacentListGroup=this.group()
                    adjacentListTag=ct;visit(c,depth+1,semantic,adjacentListGroup)
                }else{adjacentListGroup=0;adjacentListTag="";visit(c,depth+1,semantic,group)}
            }else{pending.add(child);if(meaningful(child)){adjacentListGroup=0;adjacentListTag=""}}
        }
        paragraph(pending.block(Kind.PARAGRAPH,0),semantic,group)
    }
    companion object {
        private const val MAX_NODES=50_000
        private const val MAX_RUNS=8192
        private const val MAX_SECTIONS=128
        private const val MAX_MEDIA=256
        private const val MAX_CELLS=32
        private fun tooComplex():Nothing=throw IOException("Page too complex for native reader")
        private fun normalized(value:String?):String=(value?:"").lowercase(Locale.ROOT).trim{it<=' '}.replace(Regex("[^\\p{L}\\p{N}]+")," ").trim{it<=' '}
        @JvmStatic fun headingSemantic(text:String?):Semantic{
            val s=normalized(text)
            return when{
                s.isEmpty()->Semantic.BODY
                s in setOf("summary","overview","introduction")->Semantic.SUMMARY
                s=="ability"||s=="character ability"->Semantic.ABILITY
                s=="how to run"||s.startsWith("how to run ")||s=="storyteller instructions"||s=="storyteller advice"->Semantic.HOW_TO_RUN
                s=="example"||s=="examples"||s.startsWith("example ")||s.endsWith(" examples")->Semantic.EXAMPLE
                s.contains("tips")||s.contains("strategy")||s.startsWith("bluffing")||s=="tricks"->Semantic.STRATEGY
                s=="rule"||s=="rules"||s.endsWith(" rules")||s.startsWith("rules ")||s.startsWith("before the ")||s=="setup"||s.contains("rulebook")->Semantic.RULE
                else->Semantic.BODY
            }
        }
        @JvmStatic fun elementSemantic(e:Element):Semantic{
            val tag=e.normalName();val cls=e.classNames();val id=e.id()
            return when{
                id=="character-details"||cls.contains("infobox")||cls.contains("character-details")->Semantic.INFOBOX
                cls.contains("flavour")||cls.contains("flavor")||cls.contains("quote")||tag=="blockquote"->Semantic.QUOTE
                cls.contains("ability")||cls.contains("character-ability")->Semantic.ABILITY
                cls.contains("example")||cls.contains("examples")->Semantic.EXAMPLE
                cls.contains("rule")||cls.contains("rulebox")->Semantic.RULE
                tag=="aside"||cls.contains("note")||cls.contains("warning")||cls.contains("callout")||cls.contains("aside")->Semantic.ASIDE
                tag=="figcaption"->Semantic.CAPTION
                else->Semantic.BODY
            }
        }
        private fun boundedPlain(raw:String?,max:Int):String{
            if(raw==null)return ""
            val s=StringBuilder()
            for(c in raw){if(s.length>=max)break;if(!Character.isISOControl(c))s.append(c)}
            return s.toString().trim{it<=' '}
        }
        private fun span(e:Element,key:String):Int=try{Integer.parseInt(e.attr(key)).let{if(it in 1..MAX_CELLS)it else 1}}catch(_:Exception){1}
        private data class Depth(val node:Node,val depth:Int)
        private fun guardDom(root:Node){
            val stack=ArrayDeque<Depth>();stack.push(Depth(root,0));var count=0
            while(stack.isNotEmpty()){
                val d=stack.pop();if(++count>MAX_NODES||d.depth>80||stack.size+d.node.childNodeSize()>MAX_NODES)tooComplex()
                for(n in d.node.childNodes())stack.push(Depth(n,d.depth+1))
            }
        }
        @JvmStatic @Throws(Exception::class) fun parseArticle(json:JSONObject?):Article{
            if(json==null||json.has("error")||json.has("errors"))throw IOException("Wiki unavailable")
            val p=json.optJSONObject("parse")?:throw IOException("Unexpected Wiki article")
            val t=WikiClient.title(p.optString("title"));val rev=p.optLong("revid",0);val html=p.optString("text","")
            if(t==null||rev<=0||html.isEmpty()||html.toByteArray(Charsets.UTF_8).size>MAX_BYTES)throw IOException("Unsupported article")
            val body=Jsoup.parseBodyFragment(html).body();guardDom(body);val images=body.select("img,figure").isNotEmpty()
            body.select("script,style,noscript,iframe,object,embed,svg,canvas,video,audio,form,input,button,select,textarea,nav,.mw-editsection,.toc,.mw-references-wrap,.reference,.noprint,.printfooter,.mw-indicators,.mw-jump-link,.html5audio,.mw-cite-backlink").remove()
            val main=body.selectFirst(".mw-parser-output")?:body
            val parser=WikiSemanticParser(t,p.optJSONArray("sections"),main.selectFirst("#character-details,.infobox")!=null)
            parser.visit(main,0,Semantic.BODY,0)
            if(parser.blocks.isEmpty()||(parser.chars==0&&parser.media.isEmpty()))throw IOException("This page has no readable native text")
            return Article(t,rev,parser.blocks,images,parser.sections,parser.media)
        }
    }
}
