package com.pocketgrimoire.v2.nativeapp

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URI
import java.util.Collections
import java.util.Locale
import com.pocketgrimoire.v2.nativeapp.HomebrewArticle.*
import com.pocketgrimoire.v2.nativeapp.HomebrewArticle.Companion.MAX_HTML
import com.pocketgrimoire.v2.nativeapp.HomebrewArticle.Companion.MAX_SECTIONS
import com.pocketgrimoire.v2.nativeapp.HomebrewArticle.Companion.MAX_BLOCKS
import com.pocketgrimoire.v2.nativeapp.HomebrewArticle.Companion.MAX_TEXT

/** Public selected Homebrew page -> bounded immutable blocks, fields and comments. */
internal object HomebrewArticleParser {
 @JvmStatic fun clean(value:String?,max:Int):String{
  if(value==null)return ""
  val s=value.replace(Regex("[\\p{Cntrl}&&[^\\n\\t]]"),"").replace(Regex("\\s+")," ").trim{it<=' '}
  return if(s.length>max)s.substring(0,max)else s
 }
 @JvmStatic fun hidden(e:Element):Boolean{
  val style=e.attr("style").replace(Regex("\\s+"),"").lowercase(Locale.ROOT)
  return e.hasAttr("hidden")||e.attr("aria-hidden").equals("true",true)||style.contains("display:none")||style.contains("visibility:hidden")||e.hasClass("hidden")||e.hasClass("sr-only")
 }
 @JvmStatic fun link(raw:String?,base:URI):String{
  return try{
   if(raw.isNullOrEmpty()||raw.startsWith("#")||raw.startsWith("//"))return ""
   val u=base.resolve(raw)
   if(u.scheme!="https"||u.host==null||u.userInfo!=null||u.port!=-1||u.rawFragment!=null)return ""
   val official=WikiClient.titleFromHref(u.toString())
   if(official!=null&&u.host.equals("wiki.bloodontheclocktower.com",true))WikiClient.original(official)else HomebrewCatalog.exportUri(u.toString()).toString()
  }catch(_:RuntimeException){""}
 }
 @JvmStatic fun links(e:Element,base:URI):List<Link>{
  val out=ArrayList<Link>();val seen=HashSet<String>()
  for(a in e.select("a[href]")){val href=link(a.attr("href"),base);val label=clean(a.text(),160);if(href.isNotEmpty()&&label.isNotEmpty()&&seen.add(href)&&out.size<12)out.add(Link(label,href))}
  return Collections.unmodifiableList(ArrayList(out))
 }
 @JvmStatic fun emphasis(e:Element,selector:String):List<String>{
  val out=ArrayList<String>();for(tag in e.select(selector)){val l=clean(tag.text(),160);if(l.isNotEmpty()&&out.size<24)out.add(l)};return Collections.unmodifiableList(ArrayList(out))
 }
 @JvmStatic fun parse(html:String?,url:String,preview:HomebrewCatalog.Preview?):HomebrewArticle{
  val source=HomebrewCatalog.pageUri(url)
  if(html==null||html.length>MAX_HTML)throw IllegalArgumentException("Character page exceeds limits")
  val main=Jsoup.parse(html,source.toString()).selectFirst("main#content")?:throw IllegalArgumentException("Public character layout unavailable")
  if(main.allElements.size>14000)throw IllegalArgumentException("Character page too complex")
  val lazy=main.selectFirst("#sec-comments")!=null
  main.select("script,style,template,noscript,iframe,object,embed,form,button,.json-box,.card-actions,.gen-sech-anchor,.snap-page-btn,.sec-anchor").remove()
  for(e in ArrayList(main.allElements))if(e!==main&&hidden(e))e.remove()
  val title=main.selectFirst("h1")?.let{clean(it.text(),240)}?:""
  if(title.isEmpty())throw IllegalArgumentException("Missing public character title")
  val body=main.selectFirst(".char-parchment")?:main.selectFirst("article")?:throw IllegalArgumentException("Public almanac body unavailable")
  val p=Parser(source);p.walk(body,0,0);val visited=HashSet<Element>();visited.add(body)
  for(section in main.select("section,#sec-jinxes.card")){
   if(!visited.contains(section)&&section.parents().none{visited.contains(it)}&&!body.parents().contains(section)&&section.selectFirst("h2")!=null&&section.selectFirst("#sec-comments,.comments-section")==null){visited.add(section);p.walk(section,0,0)}
  }
  p.finish()
  val ability=body.selectFirst("p.ability")?.let{clean(it.text(),4000)}?:""
  val info=main.selectFirst(".char-infocard");val quote=info?.selectFirst(".quote")
  val fields=ArrayList<Field>()
  if(info!=null)for(term in info.select("dl.info dt,dl dt")){
   val value=term.nextElementSibling()
   if(value==null||value.tagName()!="dd"||fields.size>=24)continue
   val label=clean(term.text(),80).replaceFirst(Regex(":$"),"");val v=clean(value.text(),800)
   if(label.isNotEmpty()&&v.isNotEmpty())fields.add(Field(label,v,links(value,source)))
  }
  val comments=ArrayList<Comment>()
  val section=main.selectFirst(".comments-section,section.comments,#comments.comments,[aria-label=comments],.comments")
  var known=false
  if(section!=null){
   known=section.text().lowercase(Locale.ROOT).contains("no comments yet")
   for(item in section.select(".cmt,.comment,.comment-item,article.comment")){
    if(comments.size>=50)break
    val text=item.selectFirst(".cmt-body,.comment-body,.comment-text,.comment-content")?:continue
    val value=clean(text.text(),4000);if(value.isEmpty())continue
    val author=item.selectFirst(".cmt-who,.comment-author,.author");val date=item.selectFirst(".cmt-when,time,.comment-date,.date")
    val depth=item.parents().count{it.hasClass("cmt")||it.hasClass("comment")}
    comments.add(Comment(author?.let{clean(it.text(),160)}?:"",date?.let{clean(it.text(),100)}?:"",value,minOf(3,depth)));known=true
   }
  }
  return HomebrewArticle(source.toString(),title,ability,quote?.let{clean(it.text(),1200)}?:"",p.sections,fields,comments,known,lazy,preview)
 }
 private class Parser(val base:URI){
  val sections=ArrayList<Section>();val blocks=ArrayList<Block>();var title="";var count=0;var chars=0
  fun finish(){if(blocks.isNotEmpty()&&sections.size<MAX_SECTIONS){sections.add(Section(title,Collections.unmodifiableList(ArrayList(blocks))));blocks.clear()}}
  fun heading(name:String){finish();title=clean(name,160).replaceFirst(Regex("\\s*#$"),"")}
  fun block(e:Element,kind:Kind,prefix:String){if(count>=MAX_BLOCKS||chars>=MAX_TEXT||sections.size>=MAX_SECTIONS)return;val value=clean(e.text(),minOf(6000,MAX_TEXT-chars));if(value.isNotEmpty()){chars+=value.length;count++;blocks.add(Block(kind,prefix+value,emphasis(e,"strong,b"),emphasis(e,"em,i"),links(e,base)))}}
  fun walk(e:Element,depth:Int,number:Int){
   if(depth>32||count>=MAX_BLOCKS||sections.size>=MAX_SECTIONS||hidden(e))return
   val tag=e.tagName()
   when{
    tag.matches(Regex("h[2-6]"))->{heading(e.text());return}
    e.hasClass("ability")->return
    e.hasClass("ex")->{block(e,Kind.EXAMPLE,"");return}
    e.hasClass("jinx")->{block(e,Kind.TABLE,"");return}
    tag=="p"->{block(e,Kind.PARAGRAPH,"");return}
    tag=="blockquote"->{block(e,Kind.QUOTE,"");return}
    tag=="li"->{block(e,if(number>0)Kind.NUMBER else Kind.BULLET,if(number>0)"$number. " else "");return}
    tag=="table"->{e.select("tr").forEach{block(it,Kind.TABLE,"")};return}
    tag=="dt"||tag=="dd"->{block(e,Kind.PARAGRAPH,"");return}
    tag in setOf("div","section","article","ul","ol","dl","aside")->{var i=0;for(child in e.children())walk(child,depth+1,if(tag=="ol")++i else 0);if(e.childrenSize()==0&&e.text().trim{it<=' '}.isNotEmpty())block(e,Kind.PARAGRAPH,"")}
   }
  }
 }
}
