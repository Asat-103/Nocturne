package com.pocketgrimoire.v2.nativeapp

import android.graphics.Typeface
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.content.res.ColorStateList
import android.text.TextUtils
import android.text.SpannableString
import android.text.Spanned
import android.text.method.LinkMovementMethod
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.BLUE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEAL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.DEMON
import com.pocketgrimoire.v2.nativeapp.WikiClient.*
import com.pocketgrimoire.v2.nativeapp.WikiClient.Companion.ATTRIBUTION
import com.pocketgrimoire.v2.nativeapp.WikiUi.Reader

/** Native Wiki article presentation; the Java facade owns lifecycle, data and existing
 * horizontal table/role rails. Both the public Wiki and offline Almanac share this renderer. */
internal class WikiReaderPresentation(private val ui:WikiUi,private val reader:Reader){
    private val a get()=ui.a
    private val data get()=ui.data
    private val window get()=reader.window
    private val almanacHost get()=reader.almanacHost
    private fun dp(n:Int)=ui.dp(n.toFloat())
    private fun touch()=ui.touch()
    private fun column()=ui.column()
    private fun row()=ui.row()
    private fun add(host:LinearLayout,child:View,h:Int,gap:Int)=ui.add(host,child,h,gap)
    private fun text(value:CharSequence,size:Int,color:Int,bold:Boolean)=ui.text(value,size,color,bold)
    private fun glyph(name:String,color:Int,size:Int)=reader.glyph(name,color,size)

    fun render(article:Article,sessionCopy:Boolean,fetchedAt:Long?=null,offline:Boolean=false){
        reader.requested=article.title
        window.title.text=article.title;window.body.removeAllViews();window.scroll.scrollTo(0,0)
        reader.sectionViews.clear();reader.linkedArtBudget=30;reader.shownRelated.clear()
        val role=officialRole(article.title);val edition=reader.officialEdition(article.title)
        role?.let{TravellerInk.name(window.title,it,article.title)}
        if(article.title.length>65)add(window.body,text(article.title,22,GOLD,true).apply{role?.let{TravellerInk.name(this,it,article.title)}},-2,0)
        if(role!=null)add(window.body,reader.characterHero(role),-2,if(article.title.length>65)8 else 0)
        else if(edition!=null)add(window.body,reader.editionHero(edition,article.title),-2,if(article.title.length>65)8 else 0)
        AlmanacPresentation.attribution(a,window.body,article.revision,if(offline)"Available offline" else if(sessionCopy)"Cached this session" else "Online reference",fetchedAt)
        buildContents(article)
        var sectionBody=column();var hasSections=false;var sectionName="BODY"
        val links=LinkedHashMap<String,GrimoireData.Role>()
        val blocks=article.blocks
        var i=0
        while(i<blocks.size){
            val b=blocks[i]
            if(b.kind==Kind.HEADING){
                addRelated(sectionBody,links,role);links.clear()
                val semantic=if(b.section==Semantic.BODY)b.semantic.name else b.section.name
                sectionBody=AlmanacPresentation.section(a,window.body,b.text,semantic,semanticGlyph(semantic))
                reader.sectionViews[i]=AlmanacPresentation.sectionAnchor(sectionBody)
                sectionName=semantic;hasSections=true;i++;continue
            }
            if(!hasSections&&sectionBody.parent==null)add(window.body,sectionBody,-2,10)
            val sequence=roleSequence(blocks,i)
            if(sequence!=null){
                sequence.items.forEach{reader.shownRelated.add(it.role.id);links.remove(it.role.id)}
                add(sectionBody,reader.roleGrid(sequence.items,0),-2,10);i=sequence.end;continue
            }
            val terms=definitionRun(blocks,i)
            if(terms>=3){
                val definitions=column()
                for(j in i until i+terms){
                    val term=blocks[j];collectLinks(term.runs,links,role)
                    if(j>i)add(definitions,View(a).apply{setBackgroundColor(LINE)},dp(1),8)
                    val value=paragraph(term,14);val styled=spans(term.text,term.runs);val prefix=definitionPrefix(term)
                    styled.setSpan(ForegroundColorSpan(GOLD),0,prefix+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    styled.setSpan(StyleSpan(Typeface.BOLD),0,prefix+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    value.text=styled;add(definitions,value,-2,if(j==i)0 else 8)
                }
                add(sectionBody,definitions,-2,10);i+=terms;continue
            }
            collectLinks(b.runs,links,role)
            val local=b.semantic.name;val effective=if(local=="BODY")sectionName else local
            if(b.kind==Kind.TABLE&&!b.cells.isNullOrEmpty()){
                val tables=ArrayList<Block>();tables.add(b);var j=i+1
                while(j<blocks.size){
                    val next=blocks[j];if(next.kind!=Kind.TABLE||next.group!=b.group||next.cells.isNullOrEmpty())break
                    tables.add(next);collectLinks(next.runs,links,role);j++
                }
                add(sectionBody,reader.table(tables),-2,10);i=j;continue
            }
            if(b.kind==Kind.LIST){
                val list=column().apply{setPadding(dp(9),dp(5),dp(9),dp(5));background=a.bg(SURFACE,0,10f)}
                var j=i
                while(j<blocks.size){
                    val item=blocks[j];if(item.kind!=Kind.LIST||(j>i&&item.group!=b.group))break
                    collectLinks(item.runs,links,role);add(list,listItem(item),-2,if(j==i)0 else 4);j++
                }
                add(sectionBody,list,-2,9);i=j;continue
            }
            if(local=="DEFINITION"){
                val defs=column().apply{setPadding(dp(11),dp(9),dp(11),dp(10));background=a.bg(SURFACE,LINE,10f)}
                var j=i
                while(j<blocks.size){
                    val item=blocks[j];if(item.semantic!=Semantic.DEFINITION||item.group!=b.group||item.kind==Kind.HEADING)break
                    collectLinks(item.runs,links,role)
                    val term=item.level>=4;val v=paragraph(item,if(term)15 else 14)
                    if(term){v.typeface=AppTypography.bold(a,data.bodyFont);v.setTextColor(GOLD)}
                    add(defs,v,-2,if(j==i)0 else if(term)11 else 4);j++
                }
                if(j>i){add(sectionBody,defs,-2,10);i=j;continue}
            }
            when {
                local=="DIVIDER" -> add(sectionBody,View(a).apply{setBackgroundColor(LINE)},dp(1),12)
                local=="MEDIA" -> reader.media(b,role)?.let{add(sectionBody,it,-2,10)}
                effective=="ABILITY"||local=="QUOTE"||local=="ASIDE"||local=="INFOBOX" -> add(sectionBody,callout(b,effective),-2,10)
                local=="RULE"&&b.section!=Semantic.RULE -> add(sectionBody,callout(b,effective),-2,10)
                effective=="EXAMPLE" -> add(sectionBody,example(b),-2,10)
                b.kind==Kind.TABLE -> add(sectionBody,paragraph(b,13).apply{setPadding(dp(10),dp(8),dp(10),dp(8));background=a.bg(SURFACE,LINE,8f)},-2,7)
                local=="CAPTION" -> add(sectionBody,paragraph(b,12).apply{setTextColor(MUTED);gravity=Gravity.CENTER_HORIZONTAL},-2,6)
                else -> add(sectionBody,paragraph(b,if(effective=="SUMMARY")16 else 14),-2,if(sectionBody.childCount==0)8 else 10)
            }
            i++
        }
        addRelated(sectionBody,links,role)
        val externalArt=(article.images&&article.media.isEmpty())||article.media.any{officialRole(it.characterTitle)==null}
        if(externalArt)add(window.body,text("Illustrations: see original article.",12,MUTED,false),-2,14)
        window.scroll.post{window.scroll.scrollTo(0,0)}
    }

    fun buildContents(article:Article){
        val indices=article.blocks.indices.filter{article.blocks[it].kind==Kind.HEADING}
        if(indices.size<2)return
        val toc=column().apply{setPadding(dp(8),dp(2),dp(8),dp(7));background=a.bg(SURFACE,LINE,12f)}
        val header=row()
        header.addView(glyph("list",GOLD,20),LinearLayout.LayoutParams(dp(32),touch()))
        header.addView(text("In This Page",14,TEXT,true),LinearLayout.LayoutParams(0,-2,1f))
        val toggle=glyph("chevron-down",MUTED,20);header.addView(toggle,LinearLayout.LayoutParams(dp(38),touch()))
        header.contentDescription="Show article contents";header.isFocusable=true;add(toc,header,-2,0)
        reader.contents=column().apply{visibility=View.GONE}
        val contents=reader.contents
        for(index in indices){
            val heading=article.blocks[index]
            val jump=row().apply{setPadding(dp(8+(heading.level-2).coerceIn(0,3)*9),dp(7),dp(7),dp(7))}
            jump.addView(text(heading.text,13,TEXT,false),LinearLayout.LayoutParams(0,-2,1f))
            jump.addView(glyph("chevron-right",MUTED,16),LinearLayout.LayoutParams(dp(22),dp(30)))
            jump.minimumHeight=touch();jump.isFocusable=true;jump.contentDescription="Jump to "+heading.text
            jump.setOnClickListener{
                val target=reader.sectionViews[index]?:return@setOnClickListener
                if(contents.parent==toc)toc.removeView(contents)
                contents.visibility=View.GONE;toggle.rotation=0f;header.contentDescription="Show article contents"
                window.body.viewTreeObserver.addOnGlobalLayoutListener(object:ViewTreeObserver.OnGlobalLayoutListener{
                    override fun onGlobalLayout(){
                        if(window.body.viewTreeObserver.isAlive)window.body.viewTreeObserver.removeOnGlobalLayoutListener(this)
                        AlmanacPresentation.jump(a,target)
                    }
                })
                window.body.requestLayout()
            }
            a.pressFeedback(jump);add(contents,jump,-2,0)
        }
        val toggleContents=View.OnClickListener{
            val show=contents.parent==null
            if(show){contents.visibility=View.VISIBLE;add(toc,contents,-2,0)}
            else{toc.removeView(contents);contents.visibility=View.GONE}
            header.contentDescription=if(show)"Hide article contents" else "Show article contents"
            val rotation=if(show)180f else 0f
            if(data.reduceMotion)toggle.rotation=rotation else toggle.animate().rotation(rotation).setDuration(150).start()
        }
        header.setOnClickListener(toggleContents);toc.setOnClickListener(toggleContents);toc.isFocusable=false;toc.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        a.pressFeedback(header);add(window.body,toc,-2,10)
    }

    fun semanticGlyph(semantic:String)=when(semantic){
        "ABILITY"->"sparkles";"HOW_TO_RUN"->"list";"EXAMPLE"->"book-open";"STRATEGY"->"badge-check";"RULE"->"shield";"INFOBOX","ASIDE"->"info";else->"book-open-text"
    }
    fun sectionHeading(b:Block,semantic:String):View{
        if(b.level>2)return text(b.text,16,GOLD,true).apply{text=spans(b.text,b.runs);enableLinks(this,b.runs);setPadding(0,dp(2),0,dp(3))}
        val heading=row().apply{setPadding(dp(9),dp(8),dp(9),dp(8));background=a.bg(PANEL,0,8f)}
        heading.addView(glyph(semanticGlyph(semantic),GOLD,23),LinearLayout.LayoutParams(dp(34),dp(33)))
        val label=text(b.text,19,GOLD,true).apply{typeface=AppTypography.secondary(a,data.secondaryFont);text=spans(b.text,b.runs);enableLinks(this,b.runs)}
        heading.addView(label,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(7)})
        return heading
    }
    fun paragraph(b:Block,size:Int):TextView=text(b.text,size,TEXT,false).apply{
        text=spans(b.text,b.runs);setLineSpacing(dp(2).toFloat(),1.06f);setTextIsSelectable(false);enableLinks(this,b.runs)
    }
    fun enableLinks(v:TextView,runs:List<Run>){
        if(runs.any{it.style==Style.LINK}){v.movementMethod=LinkMovementMethod.getInstance();v.setHighlightColor(0x337f7f7f)}
    }
    fun callout(b:Block,semantic:String):LinearLayout {
        val card=row().apply{gravity=Gravity.TOP;setPadding(dp(0),dp(0),dp(9),dp(0));background=a.bg(SURFACE,LINE,10f);clipToOutline=true}
        card.addView(View(a).apply{setBackgroundColor(GOLD)},LinearLayout.LayoutParams(dp(3),-1).apply{rightMargin=dp(9)})
        val body=column().apply{setPadding(0,dp(10),0,dp(11))}
        val copy=paragraph(b,if(semantic=="ABILITY")16 else 14)
        if(semantic=="QUOTE")copy.typeface=AppTypography.secondary(a,data.secondaryFont)
        add(body,copy,-2,0);card.addView(body,LinearLayout.LayoutParams(0,-2,1f));return card
    }
    fun example(b:Block):View{
        val card=column()
        if(almanacHost!=null){
            card.background=a.bg(PANEL,LINE,11f);card.setPadding(dp(10),dp(10),dp(11),dp(11))
            val copy=paragraph(b,15).apply{
                isSingleLine=false;maxLines=Int.MAX_VALUE
                setCompoundDrawablesRelativeWithIntrinsicBounds(IconGlyph.drawable(a,"book-open",BLUE,19),null,null,null)
                compoundDrawablePadding=dp(9);gravity=Gravity.TOP or Gravity.START
            }
            add(card,copy,-2,0)
        }else{
            card.setPadding(dp(12),dp(10),dp(12),dp(10));card.background=a.bg(SURFACE,0,10f);add(card,paragraph(b,14),-2,0)
        }
        return card
    }
    fun listItem(b:Block):View{
        val line=row().apply{gravity=Gravity.TOP;setPadding(dp(b.level.coerceIn(0,4)*9),dp(5),0,dp(5))}
        val txt=paragraph(b,if(almanacHost!=null)15 else 14)
        if(!b.continuation){
            val prefix=if(b.ordered)b.ordinal.toString()+". " else "• "
            if(b.text.startsWith(prefix)){
                val value=spans(b.text,b.runs)
                value.setSpan(ForegroundColorSpan(GOLD),0,prefix.length-1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                value.setSpan(StyleSpan(Typeface.BOLD),0,prefix.length-1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);txt.text=value
            }
        }
        line.addView(txt,LinearLayout.LayoutParams(0,-2,1f));return line
    }
    fun separators(text:String?)=text==null||text.all{Character.isWhitespace(it)||it in "•·,;/|–—"}
    fun pureRoles(text:String,runs:List<Run>):List<Reader.RoleItem>{
        val links=runs.filter{it.style==Style.LINK}.sortedBy{it.start}
        if(links.isEmpty())return emptyList()
        val items=ArrayList<Reader.RoleItem>();var offset=0
        for(r in links){
            if(r.start<offset||r.end<=r.start||r.end>text.length||!separators(text.substring(offset,r.start)))return emptyList()
            val role=officialRole(r.target)?:return emptyList()
            val label=text.substring(r.start,r.end).trim{it<=' '}
            if(label.isEmpty()||WikiUi.fold(label)!=WikiUi.fold(role.name))return emptyList()
            items.add(Reader.RoleItem(role,label,r.target));offset=r.end
        }
        return if(separators(text.substring(offset)))items else emptyList()
    }
    fun blockRoles(b:Block):List<Reader.RoleItem>{
        if(b.kind==Kind.HEADING||b.kind==Kind.TABLE||b.ordered||b.continuation||b.level>0)return emptyList()
        if(b.semantic==Semantic.MEDIA&&b.media!=null){
            val r=officialRole(b.media.characterTitle)?:return emptyList()
            val label=b.text.trim{it<=' '}
            if(label.isNotEmpty()&&WikiUi.fold(label)!=WikiUi.fold(r.name))return emptyList()
            return listOf(Reader.RoleItem(r,label.ifEmpty{r.name},b.media.characterTitle))
        }
        if(b.kind!=Kind.PARAGRAPH&&b.kind!=Kind.LIST)return emptyList()
        return pureRoles(b.text,b.runs)
    }
    fun roleSequence(blocks:List<Block>,start:Int):Reader.RoleSequence?{
        val items=ArrayList<Reader.RoleItem>();var j=start;var priorMedia=false
        while(j<blocks.size){
            val b=blocks[j];val found=blockRoles(b);if(found.isEmpty())break
            val media=b.semantic==Semantic.MEDIA
            if(priorMedia&&!media&&found.size==1&&items.isNotEmpty()&&items.last().role.id==found[0].role.id)items[items.lastIndex]=found[0]
            else items.addAll(found)
            priorMedia=media;j++
        }
        return if(items.isEmpty())null else Reader.RoleSequence(items,j)
    }
    fun definitionPrefix(b:Block):Int{
        if(b.kind!=Kind.PARAGRAPH||b.semantic!=Semantic.BODY||b.text.length<5)return -1
        val c=b.text.indexOf(':');if(c<1||c>72||c>=b.text.length-2)return -1
        val name=b.text.substring(0,c)
        if(name.contains('.')||name.contains('!')||name.contains('?')||name.contains('\n')||java.util.regex.Pattern.compile("\\s+").split(name).size>12)return -1
        return c
    }
    fun definitionRun(blocks:List<Block>,i:Int):Int{
        var j=i;while(j<blocks.size&&definitionPrefix(blocks[j])>=0)j++;return j-i
    }
    fun spans(value:String,runs:List<Run>):SpannableString{
        val result=SpannableString(value)
        for(r in runs){
            if(r.start<0||r.end>value.length||r.start>=r.end)continue
            val span=when(r.style){
                Style.BOLD->StyleSpan(Typeface.BOLD)
                Style.ITALIC->StyleSpan(Typeface.ITALIC)
                else->{val target=WikiClient.title(r.target)?:continue;ArticleLinkSpan{ui.openArticle(target)}}
            }
            result.setSpan(span,r.start,r.end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return result
    }

    fun fitSingleWord(v:TextView,name:String,width:Int){
        if(name.matches(Regex(".*\\s.*")))return
        val measured=v.paint.measureText(name)
        if(measured>width)v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,maxOf(1f,v.textSize*width/measured))
    }
    /** Preserve the exact responsive width policy shared by native Wiki and offline Almanac. */
    private fun availableWidth(min:Int,screenInset:Int):Int{
        val host=almanacHost
        if(host!=null)return maxOf(dp(180),AdaptiveCataloguePane.width(host,a,dp(300))-dp(24))
        val pane=ui.pane
        val fallback=when{
            pane!=null -> AdaptiveCataloguePane.width(window.body,a,minOf(pane.detailWidth,dp(760))-dp(28))
            AdaptiveWindow.of(a).widthDp>=600 -> AdaptiveCataloguePane.width(window.body,a,a.adaptiveDialogWidthPx()-dp(32))
            else -> a.resources.displayMetrics.widthPixels-dp(screenInset)
        }
        return maxOf(dp(min),fallback)
    }
    fun roleGrid(items:List<Reader.RoleItem>,widthPx:Int):View{
        val grid=column();val usable=if(widthPx>0)widthPx else availableWidth(180,40)
        var cols=(usable/maxOf(dp(76),dp(52))).coerceIn(2,7)
        if(items.size==1)cols=minOf(cols,3)
        for(i in items.indices step cols){
            val line=row().apply{gravity=Gravity.TOP}
            for(j in 0 until cols){
                val p=LinearLayout.LayoutParams(0,-2,1f).apply{if(j>0)leftMargin=dp(5)}
                if(i+j>=items.size){line.addView(View(a),p);continue}
                val item=items[i+j]
                val tile=column().apply{
                    gravity=Gravity.CENTER_HORIZONTAL;setPadding(dp(3),dp(5),dp(3),dp(6));background=a.bg(SURFACE,0,8f)
                }
                tile.addView(reader.roleImage(item.role,46),LinearLayout.LayoutParams(dp(46),dp(46)))
                val label=text(item.label,11,TEXT,true).apply{gravity=Gravity.CENTER;TravellerInk.name(this,item.role,item.label)}
                fitSingleWord(label,item.label,maxOf(dp(44),(usable-dp(5)*(cols-1))/cols-dp(12)))
                add(tile,label,-2,3);tile.minimumHeight=touch();tile.isFocusable=true
                tile.contentDescription="Open character reference: "+item.role.name
                tile.setOnClickListener{CharacterPanel.showInWindow(a,item.role,"Read wiki article"){ui.openArticle(item.target)}}
                a.pressFeedback(tile);line.addView(tile,p)
            }
            add(grid,line,-2,if(i==0)0 else 5)
        }
        return grid
    }
    private data class Placement(val cell:Cell,val row:Int,val col:Int,val rs:Int,val cs:Int)
    fun table(rows:List<Block>):View{
        var roleIndex=rows.isNotEmpty();val teams=ArrayList<List<Reader.RoleItem>>()
        for(b in rows){
            if(b.cells.size!=2){roleIndex=false;break}
            val category=b.cells[0];val members=b.cells[1]
            val items=pureRoles(members.text,members.runs)
            val unfamiliarMedia=members.media.any{ref->
                val known=officialRole(ref.characterTitle)
                known==null||ref.caption.isNotEmpty()||(ref.alt.isNotEmpty()&&WikiUi.fold(ref.alt)!=WikiUi.fold(known.name))
            }
            if(category.text.trim{it<=' '}.isEmpty()||category.text.length>32||category.media.isNotEmpty()||unfamiliarMedia||
                category.columnSpan!=1||category.rowSpan!=1||members.columnSpan!=1||members.rowSpan!=1||items.isEmpty()){
                roleIndex=false;break
            }
            teams.add(items)
        }
        if(roleIndex){
            val roster=column()
            for(ri in rows.indices){
                val category=rows[ri].cells[0]
                val label=text(category.text,13,GOLD,true).apply{text=spans(category.text,category.runs);enableLinks(this,category.runs)}
                add(roster,label,-2,if(ri==0)0 else 11)
                teams[ri].forEach{reader.shownRelated.add(it.role.id)}
                add(roster,roleGrid(teams[ri],0),-2,5)
            }
            return roster
        }
        // Most character metadata and jinx tables are ordinary label/value rows.
        // Use one rounded native surface and unobtrusive horizontal rules, not a boxed grid.
        if(rows.isNotEmpty()&&rows.all{b->b.cells.size==2&&b.cells.all{it.columnSpan==1&&it.rowSpan==1}}){
            val card=column().apply{
                tag="wiki-native-table";setPadding(dp(8),dp(3),dp(8),dp(3));background=a.bg(SURFACE,LINE,12f);clipToOutline=true
            }
            val iconColumn=rows.all{it.cells[0].text.trim{c->c<=' '}.isEmpty()&&it.cells[0].media.isNotEmpty()}
            val lineColor=Color.rgb((Color.red(SURFACE)*3+Color.red(LINE))/4,(Color.green(SURFACE)*3+Color.green(LINE))/4,(Color.blue(SURFACE)*3+Color.blue(LINE))/4)
            for((i,b) in rows.withIndex()){
                if(i>0)add(card,View(a).apply{setBackgroundColor(lineColor)},dp(1),0)
                val line=row().apply{gravity=Gravity.CENTER_VERTICAL}
                val left=tableCellView(b.cells[0]).apply{background=null}
                val right=tableCellView(b.cells[1]).apply{background=null}
                line.addView(left,if(iconColumn)LinearLayout.LayoutParams(maxOf(dp(64),touch()),-2)else LinearLayout.LayoutParams(0,-2,1f))
                line.addView(right,LinearLayout.LayoutParams(0,-2,if(iconColumn)1f else 1.7f))
                add(card,line,-2,0)
            }
            return card
        }
        val busyUntil=IntArray(64);val placements=ArrayList<Placement>();var count=1;var overflow=false
        for(r in rows.indices){
            if(overflow)break
            var col=0
            for(cell in rows[r].cells){
                val cs=cell.columnSpan.coerceIn(1,32);val rs=cell.rowSpan.coerceIn(1,rows.size-r)
                while(col+cs<=busyUntil.size){
                    var free=true
                    for(k in col until col+cs){if(busyUntil[k]>r){free=false;break}}
                    if(free)break
                    col++
                }
                if(col+cs>busyUntil.size){overflow=true;break}
                placements.add(Placement(cell,r,col,rs,cs))
                for(k in col until col+cs)busyUntil[k]=r+rs
                col+=cs;count=maxOf(count,col)
            }
        }
        if(overflow){
            val fallback=column().apply{setPadding(dp(9),dp(5),dp(9),dp(5));background=a.bg(SURFACE,LINE,10f)}
            rows.forEach{b->b.cells.forEach{cell->add(fallback,tableCellView(cell),-2,5)}}
            return fallback
        }
        val scroll=HorizontalScrollView(a).apply{isFillViewport=true;isHorizontalScrollBarEnabled=false;background=a.bg(SURFACE,LINE,12f);clipToOutline=true}
        fun soften(base:Int,line:Int):Int = Color.rgb((Color.red(base)*3+Color.red(line))/4,(Color.green(base)*3+Color.green(line))/4,(Color.blue(base)*3+Color.blue(line))/4)
        val matrix=GridLayout(a).apply{rowCount=rows.size;columnCount=count;setPadding(dp(1),dp(1),dp(1),dp(1));setBackgroundColor(soften(SURFACE,LINE))}
        val usable=availableWidth(200,48)
        val imageOnly=BooleanArray(count){true};val hasArt=BooleanArray(count)
        for(p in placements)if(p.cs==1){
            if(p.cell.text.trim{it<=' '}.isNotEmpty())imageOnly[p.col]=false
            if(p.cell.media.any{officialRole(it.characterTitle)!=null})hasArt[p.col]=true
        }
        val mediaCols=(0 until count).count{imageOnly[it]&&hasArt[it]}
        val remaining=maxOf(dp(120),usable-mediaCols*dp(64));val ordinary=maxOf(1,count-mediaCols)
        val widths=IntArray(count){c->if(imageOnly[c]&&hasArt[c])dp(64)else maxOf(dp(if(count==1)200 else if(count==2)98 else 112),remaining/minOf(3,ordinary))}
        for(placement in placements){
            val v=tableCellView(placement.cell)
            var width=0;for(c in placement.col until placement.col+placement.cs)width+=widths[c]
            val p=GridLayout.LayoutParams(GridLayout.spec(placement.row,placement.rs,GridLayout.FILL),GridLayout.spec(placement.col,placement.cs,GridLayout.FILL))
            p.width=maxOf(dp(48),width-dp(1));p.height=-2;p.setMargins(0,0,dp(1),dp(1));matrix.addView(v,p)
        }
        scroll.addView(matrix,FrameLayout.LayoutParams(-2,-2));return scroll
    }
    fun tableCellView(cell:Cell):View{
        val box=row().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(dp(8),dp(8),dp(8),dp(8));background=a.bg(if(cell.header)PANEL else SURFACE,0,0f)}
        val pure=if(cell.header)emptyList()else pureRoles(cell.text,cell.runs)
        val art=LinkedHashMap<String,GrimoireData.Role>();val alternatives=ArrayList<String>()
        for(ref in cell.media){
            val r=officialRole(ref.characterTitle)
            if(r!=null){art.putIfAbsent(r.id,r);reader.shownRelated.add(r.id)}
            else if(ref.alt.isNotEmpty()&&!cell.text.contains(ref.alt))alternatives.add(ref.alt)
        }
        for(item in pure){art.putIfAbsent(item.role.id,item.role);reader.shownRelated.add(item.role.id)}
        val pureCell=pure.isNotEmpty()
        if(pureCell){box.orientation=LinearLayout.VERTICAL;box.gravity=Gravity.CENTER_HORIZONTAL}
        val icons=column().apply{gravity=Gravity.CENTER_HORIZONTAL}
        for(r in art.values){
            val icon=reader.roleImage(r,48).apply{
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES;contentDescription="Open character reference: "+r.name
                isFocusable=true;setOnClickListener{CharacterPanel.showInWindow(a,r,"Read wiki article"){ui.openArticle(r.name)}}
            }
            a.pressFeedback(icon);icons.addView(icon,LinearLayout.LayoutParams(touch(),touch()))
        }
        val hasText=cell.text.isNotEmpty()||alternatives.isNotEmpty()
        if(icons.childCount>0){
            val ip=if(pureCell)LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(3)}
                else LinearLayout.LayoutParams(if(hasText)touch()else 0,-2,if(hasText)0f else 1f).apply{if(hasText)rightMargin=dp(5)}
            box.addView(icons,ip)
        }
        if(hasText){
            val copy=column()
            if(cell.text.isNotEmpty()){
                val v=text(cell.text,if(almanacHost!=null)13 else 12,if(cell.header)GOLD else TEXT,cell.header)
                v.text=spans(cell.text,cell.runs);enableLinks(v,cell.runs)
                if(pureCell){v.gravity=Gravity.CENTER;if(pure.size==1){TravellerInk.name(v,pure[0].role,v.text);fitSingleWord(v,pure[0].label,dp(84))}}
                v.setLineSpacing(dp(1).toFloat(),1.03f);add(copy,v,-2,0)
            }
            alternatives.forEach{add(copy,text(it,11,MUTED,false),-2,3)}
            box.addView(copy,if(pureCell)LinearLayout.LayoutParams(-1,-2)else LinearLayout.LayoutParams(0,-2,1f))
        }else if(icons.childCount==0&&cell.media.isNotEmpty()){
            box.addView(text("Illustration",11,MUTED,false).apply{gravity=Gravity.CENTER},LinearLayout.LayoutParams(0,-2,1f))
        }
        return box
    }
    fun media(b:Block,hero:GrimoireData.Role?):View?{
        val ref=b.media?:return if(b.text.isEmpty())null else paragraph(b,12)
        val role=officialRole(ref.characterTitle)
        val media=column().apply{gravity=Gravity.CENTER_HORIZONTAL}
        if(role!=null&&(hero==null||hero.id!=role.id))media.addView(reader.roleImage(role,82),LinearLayout.LayoutParams(dp(82),dp(82)))
        if(b.text.isNotEmpty())add(media,paragraph(b,12),-2,3)
        return if(media.childCount==0)null else media
    }
    fun addRelated(target:LinearLayout,links:LinkedHashMap<String,GrimoireData.Role>,own:GrimoireData.Role?){
        if(links.isEmpty()||reader.linkedArtBudget<=0)return
        val rail=HorizontalScrollView(a).apply{isHorizontalScrollBarEnabled=false}
        val cards=row().apply{gravity=Gravity.TOP}
        for(role in links.values){
            if(reader.shownRelated.contains(role.id))continue
            if(reader.linkedArtBudget--<=0)break
            reader.shownRelated.add(role.id)
            val card=column().apply{gravity=Gravity.CENTER_HORIZONTAL;setPadding(dp(5),dp(6),dp(5),dp(7));background=a.bg(SURFACE,LINE,9f)}
            card.addView(reader.roleImage(role,51),LinearLayout.LayoutParams(dp(51),dp(51)))
            val name=text(role.name,11,TEXT,true).apply{gravity=Gravity.CENTER;maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END;TravellerInk.name(this,role,role.name)}
            add(card,name,-2,4);card.minimumHeight=dp(86);card.contentDescription="Open character reference: "+role.name;card.isFocusable=true
            card.setOnClickListener{CharacterPanel.showInWindow(a,role,"Read wiki article"){ui.openArticle(role.name)}}
            a.pressFeedback(card);cards.addView(card,LinearLayout.LayoutParams(dp(83),-2).apply{rightMargin=dp(6)})
        }
        if(cards.childCount>0){rail.addView(cards,FrameLayout.LayoutParams(-2,-2));add(target,rail,-2,12)}
    }

    fun open(){
        val requested=reader.requested;val pane=ui.pane
        reader.window=if(pane!=null&&pane.root.isAttachedToWindow)ScriptTools.Window(a,requested,pane,"wiki:"+requested)else ScriptTools.Window(a,requested)
        window.title.maxLines=2;window.title.ellipsize=TextUtils.TruncateAt.END
        window.title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(20).toFloat())
        val footer=column().apply{setPadding(dp(14),dp(6),dp(14),dp(9));background=a.bg(SURFACE,0,0f)}
        reader.original=ui.action("Open original","external-link",false){a.openSite(WikiClient.original(reader.requested))}
        add(footer,reader.original,touch(),0);window.root.addView(footer,LinearLayout.LayoutParams(-1,-2))
        val selectedKey="wiki:"+requested;val ticket=AdaptiveCataloguePane.compactTicket(a,"wiki",selectedKey)
        window.onDismiss{
            reader.token++;reader.job?.cancel(true);reader.job=null
            if(ui.pane==null)AdaptiveCataloguePane.closeCompact(a,"wiki",selectedKey,ticket)
        }
        val cached=ui.cache.entry(requested,System.currentTimeMillis())
        if(cached!=null)render(cached.article,true,cached.fetchedAt.takeIf{it>0L},cached.offline)else fetch()
    }
    private data class Fetched(val article:Article,val fetchedAt:Long?,val offline:Boolean)
    fun fetch(){
        val current=++reader.token;reader.job?.cancel(true);window.body.removeAllViews()
        add(window.body,text(ATTRIBUTION,12,MUTED,false),-2,0)
        val loading=row();val spinner=ProgressBar(a).apply{indeterminateTintList=ColorStateList.valueOf(GOLD)}
        loading.addView(spinner,LinearLayout.LayoutParams(dp(28),dp(28)))
        loading.addView(text("Loading Wiki article…",14,TEXT,false),LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(12)})
        add(window.body,loading,-2,16)
        reader.job=WikiUi.IO.submit{
            val result=try{
                val local=officialRole(reader.requested)
                if(local!=null&&ui.source is WikiClient){val store=OfficialAlmanacs.Store(a);store.load(local.name,OfficialAlmanacs.LIVE);store.readSnapshot(local.name)?.let{Fetched(it.article,it.fetchedAt,true)}}else Fetched(ui.source.article(reader.requested),System.currentTimeMillis(),false)
            }catch(_:Exception){null}
            a.runOnUiThread{
                if(current!=reader.token||!window.showing())return@runOnUiThread
                reader.job=null
                if(result==null)unavailable()else{ui.cache.put(reader.requested,result.article,System.currentTimeMillis(),result.fetchedAt ?: 0L,result.offline);render(result.article,false,result.fetchedAt,result.offline)}
            }
        }
    }
    fun unavailable(){
        window.body.removeAllViews()
        add(window.body,text(ATTRIBUTION,12,MUTED,false),-2,0)
        add(window.body,text("Article unavailable",18,TEXT,true),-2,18)
        add(window.body,text("Read this page on the official Wiki.",14,MUTED,false),-2,5)
        add(window.body,ui.action("Retry","rotate-cw",true,Runnable(::fetch)),touch(),12)
    }
    fun officialRole(title:String?):GrimoireData.Role?{
        val f=WikiUi.fold(title)
        return if(f.isEmpty())null else data.official.values.firstOrNull{WikiUi.fold(it.name)==f}
    }
    fun officialEdition(title:String?):String?=GrimoireData.EDITIONS.entries.firstOrNull{it.key!="custom"&&WikiUi.fold(it.value)==WikiUi.fold(title)}?.key
    fun teamColor(role:GrimoireData.Role)=when(role.team){"townsfolk"->BLUE;"outsider"->TEAL;"minion"->RED;"demon"->DEMON;"loric"->TravellerInk.loricColor();else->GOLD}
    fun roleImage(role:GrimoireData.Role,size:Int):ImageView{
        val bitmap=data.roleArtAt(role,if(role.evil())"evil" else "good",dp(size))
        val v=ImageView(a).apply{scaleType=ImageView.ScaleType.FIT_CENTER;if(bitmap!=null)setImageBitmap(bitmap)}
        if(bitmap==null)RoleArtwork.watch(v,data,role)
        (v.drawable as? BitmapDrawable)?.isFilterBitmap=true
        ArtworkDesaturation.apply(v,data.grayscaleIcons)
        v.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        return v
    }
    fun characterHero(r:GrimoireData.Role):View{
        val hero=row().apply{setPadding(dp(10),dp(9),dp(12),dp(9));background=a.bg(PANEL,teamColor(r),14f)}
        hero.addView(GrimoireBoard.TokenView(a,data,r,if(r.evil())"evil" else "good",false,false,0),LinearLayout.LayoutParams(dp(102),dp(102)))
        val copy=column()
        val team=text(WikiUi.teamLabel(r.team),20,teamColor(r),true).apply{typeface=AppTypography.secondary(a,data.secondaryFont)}
        add(copy,team,-2,0)
        val edition=GrimoireData.EDITIONS[r.edition]
        if(edition!=null&&r.edition!="custom")add(copy,text(edition,14,TEXT,false),-2,6)
        hero.addView(copy,LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(10)})
        hero.contentDescription="Open character reference: "+r.name;hero.isFocusable=true
        hero.setOnClickListener{CharacterPanel.showInWindow(a,r,null,null,false)};a.pressFeedback(hero)
        val shell=FrameLayout(a);shell.addView(hero,FrameLayout.LayoutParams(-1,-2))
        shell.addView(glyph("info",MUTED,17),FrameLayout.LayoutParams(dp(23),dp(23),Gravity.TOP or Gravity.RIGHT).apply{topMargin=dp(3);rightMargin=dp(5)})
        return shell
    }
    fun editionHero(code:String,title:String):View{
        val hero=column().apply{setPadding(dp(10),dp(10),dp(10),dp(10));background=a.bg(SURFACE,LINE,12f)}
        val logo=ScriptIdentity.logo(a,title).apply{contentDescription=title}
        add(hero,logo,dp(120),0);return hero
    }
    fun collectLinks(runs:List<Run>,links:LinkedHashMap<String,GrimoireData.Role>,role:GrimoireData.Role?){
        for(run in runs)if(run.style==Style.LINK&&links.size<6){
            val r=officialRole(run.target)
            if(r!=null&&!reader.shownRelated.contains(r.id)&&(role==null||role.id!=r.id))links.putIfAbsent(r.id,r)
        }
    }
}
