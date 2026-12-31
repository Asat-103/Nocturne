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
    static String clean(String s,int max){return HomebrewArticleParser.clean(s,max);}
    static boolean hidden(Element e){return HomebrewArticleParser.hidden(e);}
    static String link(String raw,URI base){return HomebrewArticleParser.link(raw,base);}
    static List<Link> links(Element e,URI base){return HomebrewArticleParser.links(e,base);}
    static List<String> emphasis(Element e,String selector){return HomebrewArticleParser.emphasis(e,selector);}
    static HomebrewArticle parse(String html,String url,HomebrewCatalog.Preview preview){return HomebrewArticleParser.parse(html,url,preview);}
}
