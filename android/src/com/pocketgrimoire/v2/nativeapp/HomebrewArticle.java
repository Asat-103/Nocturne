package com.pocketgrimoire.v2.nativeapp;

import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import java.net.URI;
import java.util.*;
import org.json.*;

/** Semantic, selected public almanac page. No markup executing, no image URLs
 * except source-validated export, no recursive fetch, bounded session cache. */
final class HomebrewArticle {
    enum Kind {PARAGRAPH,BULLET,NUMBER,EXAMPLE,QUOTE,TABLE}
    record Link(String label,String url){}
    record Block(Kind kind,String text,List<String> bold,List<String> italic,List<Link> links){}
    record Section(String title,List<Block> blocks){}
    record Field(String title,String text,List<Link> links){}
    record Comment(String author,String date,String text,int depth){}
    final String source,title,ability,quote;
    final List<Section> sections;final List<Field> fields;final List<Comment> comments;
    final boolean commentsKnown,commentsLazy;final HomebrewCatalog.Preview preview;
    static final int MAX_HTML=512*1024,MAX_TEXT=64_000,MAX_BLOCKS=180,MAX_SECTIONS=32;
    HomebrewArticle(String source,String title,String ability,String quote,List<Section> sections,List<Field> fields,List<Comment> comments,boolean known,boolean lazy,HomebrewCatalog.Preview preview){
        this.source=source;this.title=title;this.ability=ability;this.quote=quote;this.sections=List.copyOf(sections);this.fields=List.copyOf(fields);this.comments=List.copyOf(comments);commentsKnown=known;commentsLazy=lazy;this.preview=preview;
    }
    static final class Cache{
        private record Item(HomebrewArticle article,long at){}
        final LinkedHashMap<String,Item> values=new LinkedHashMap<>(6,.75f,true);
        synchronized HomebrewArticle get(String source){Item item=values.get(source);if(item==null)return null;long age=System.currentTimeMillis()-item.at;if(age<0||age>15*60_000L){values.remove(source);return null;}return item.article;}
        synchronized void put(HomebrewArticle a){values.put(a.source,new Item(a,System.currentTimeMillis()));while(values.size()>4)values.remove(values.keySet().iterator().next());}
    }
    static final Cache CACHE=new Cache();
    static String clean(String s,int max){if(s==null)return "";s=s.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]","").replaceAll("\\s+"," ").trim();return s.length()>max?s.substring(0,max):s;}
    static boolean hidden(Element e){String style=e.attr("style").replaceAll("\\s+","").toLowerCase(Locale.ROOT);return e.hasAttr("hidden")||"true".equalsIgnoreCase(e.attr("aria-hidden"))||style.contains("display:none")||style.contains("visibility:hidden")||e.hasClass("hidden")||e.hasClass("sr-only");}
    static String link(String raw,URI base){
        try{if(raw==null||raw.isEmpty()||raw.startsWith("#")||raw.startsWith("//"))return "";URI u=base.resolve(raw);if(!"https".equals(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getPort()!=-1||u.getRawFragment()!=null)return "";String official=WikiClient.titleFromHref(u.toString());if(official!=null&&"wiki.bloodontheclocktower.com".equalsIgnoreCase(u.getHost()))return WikiClient.original(official);return HomebrewCatalog.exportUri(u.toString()).toString();}catch(RuntimeException e){return "";}
    }
    static List<Link> links(Element e,URI base){ArrayList<Link> out=new ArrayList<>();Set<String> seen=new HashSet<>();for(Element a:e.select("a[href]")){String href=link(a.attr("href"),base),label=clean(a.text(),160);if(!href.isEmpty()&&!label.isEmpty()&&seen.add(href)&&out.size()<12)out.add(new Link(label,href));}return List.copyOf(out);}
    static List<String> emphasis(Element e,String selector){ArrayList<String> out=new ArrayList<>();for(Element tag:e.select(selector)){String label=clean(tag.text(),160);if(!label.isEmpty()&&out.size()<24)out.add(label);}return List.copyOf(out);}
    static HomebrewArticle parse(String html,String url,HomebrewCatalog.Preview preview){
        URI source=HomebrewCatalog.pageUri(url);if(html==null||html.length()>MAX_HTML)throw new IllegalArgumentException("Character page exceeds limits");
        Document doc=Jsoup.parse(html,source.toString());Element main=doc.selectFirst("main#content");if(main==null)throw new IllegalArgumentException("Public character layout unavailable");
        if(main.getAllElements().size()>14000)throw new IllegalArgumentException("Character page too complex");
        boolean lazy=main.selectFirst("#sec-comments")!=null;main.select("script,style,template,noscript,iframe,object,embed,form,button,.json-box,.card-actions,.gen-sech-anchor,.snap-page-btn,.sec-anchor").remove();
        for(Element e:new ArrayList<>(main.getAllElements()))if(e!=main&&hidden(e))e.remove();
        Element h=main.selectFirst("h1");String title=h==null?"":clean(h.text(),240);if(title.isEmpty())throw new IllegalArgumentException("Missing public character title");
        Element body=main.selectFirst(".char-parchment");if(body==null)body=main.selectFirst("article");if(body==null)throw new IllegalArgumentException("Public almanac body unavailable");
        Parser p=new Parser(source);p.walk(body,0,0);Set<Element> visited=new HashSet<>();visited.add(body);for(Element section:main.select("section,#sec-jinxes.card"))if(!visited.contains(section)&&!section.parents().stream().anyMatch(visited::contains)&&!body.parents().contains(section)&&section.selectFirst("h2")!=null&&section.selectFirst("#sec-comments,.comments-section") == null){visited.add(section);p.walk(section,0,0);}p.finish();
        Element ability=body.selectFirst("p.ability");String abilityText=ability==null?"":clean(ability.text(),4000);
        Element info=main.selectFirst(".char-infocard"),quote=info==null?null:info.selectFirst(".quote");List<Field> fields=new ArrayList<>();
        if(info!=null)for(Element term:info.select("dl.info dt,dl dt")){Element value=term.nextElementSibling();if(value==null||!"dd".equals(value.tagName())||fields.size()>=24)continue;String label=clean(term.text(),80).replaceFirst(":$",""),v=clean(value.text(),800);if(!label.isEmpty()&&!v.isEmpty())fields.add(new Field(label,v,links(value,source)));}
        ArrayList<Comment> comments=new ArrayList<>();Element section=main.selectFirst(".comments-section,section.comments,#comments.comments,[aria-label=comments],.comments");boolean known=false;
        if(section!=null){known=section.text().toLowerCase(Locale.ROOT).contains("no comments yet");for(Element item:section.select(".cmt,.comment,.comment-item,article.comment")){if(comments.size()>=50)break;Element text=item.selectFirst(".cmt-body,.comment-body,.comment-text,.comment-content");if(text==null)continue;String value=clean(text.text(),4000);if(value.isEmpty())continue;Element author=item.selectFirst(".cmt-who,.comment-author,.author"),date=item.selectFirst(".cmt-when,time,.comment-date,.date");int depth=0;for(Element ancestor:item.parents())if(ancestor.hasClass("cmt")||ancestor.hasClass("comment"))depth++;comments.add(new Comment(author==null?"":clean(author.text(),160),date==null?"":clean(date.text(),100),value,Math.min(3,depth)));known=true;}}
        return new HomebrewArticle(source.toString(),title,abilityText,quote==null?"":clean(quote.text(),1200),p.sections,fields,comments,known,lazy,preview);
    }
    private static final class Parser{
        final URI base;List<Section> sections=new ArrayList<>();List<Block> blocks=new ArrayList<>();String title="";int count=0,chars=0;
        Parser(URI base){this.base=base;}
        void finish(){if(!blocks.isEmpty()&&sections.size()<MAX_SECTIONS){sections.add(new Section(title,List.copyOf(blocks)));blocks.clear();}}
        void heading(String name){finish();title=clean(name,160).replaceFirst("\\s*#$","");}
        void block(Element e,Kind kind,String prefix){if(count>=MAX_BLOCKS||chars>=MAX_TEXT||sections.size()>=MAX_SECTIONS)return;String value=clean(e.text(),Math.min(6000,MAX_TEXT-chars));if(!value.isEmpty()){chars+=value.length();count++;blocks.add(new Block(kind,prefix+value,emphasis(e,"strong,b"),emphasis(e,"em,i"),links(e,base)));}}
        void walk(Element e,int depth,int number){if(depth>32||count>=MAX_BLOCKS||sections.size()>=MAX_SECTIONS||hidden(e))return;String tag=e.tagName();
            if(tag.matches("h[2-6]")){heading(e.text());return;}
            if(e.hasClass("ability"))return;
            if(e.hasClass("ex")){block(e,Kind.EXAMPLE,"");return;}if(e.hasClass("jinx")){block(e,Kind.TABLE,"");return;}
            if(tag.equals("p")){block(e,Kind.PARAGRAPH,"");return;}
            if(tag.equals("blockquote")){block(e,Kind.QUOTE,"");return;}
            if(tag.equals("li")){block(e,number>0?Kind.NUMBER:Kind.BULLET,number>0?number+". ":"");return;}
            if(tag.equals("table")){for(Element row:e.select("tr"))block(row,Kind.TABLE,"");return;}
            if(tag.equals("dt")||tag.equals("dd")){block(e,Kind.PARAGRAPH,"");return;}
            if(tag.equals("div")||tag.equals("section")||tag.equals("article")||tag.equals("ul")||tag.equals("ol")||tag.equals("dl")||tag.equals("aside")){
                int i=0;for(Element child:e.children())walk(child,depth+1,tag.equals("ol")?++i:0);
                if(e.childrenSize()==0&&!e.text().trim().isEmpty())block(e,Kind.PARAGRAPH,"");
            }
        }
    }
}
