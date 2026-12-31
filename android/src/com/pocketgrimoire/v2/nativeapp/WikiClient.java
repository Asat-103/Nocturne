package com.pocketgrimoire.v2.nativeapp;

import org.json.JSONArray;
import org.json.JSONObject;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** User-initiated read-only client for the documented, public MediaWiki API.
 * No site HTML scraping, recursive fetching, remote markup execution, accounts,
 * images downloads, persistent article copies, or hidden/internal endpoint use. */
final class WikiClient implements WikiClientSource {
    static final String ORIGIN="https://wiki.bloodontheclocktower.com";
    static final String API=ORIGIN+"/api.php";
    static final String ATTRIBUTION="Blood on the Clocktower Wiki · The Pandemonium Institute";
    static final int MAX_BYTES=1_500_000,MAX_TEXT=64_000,MAX_BLOCKS=360,MAX_RESULTS=20;
    static final long CACHE_TTL=15*60_000L;
    static final int CACHE_SIZE=4;
    static final class Result {final String title;Result(String t){title=t;}}
    enum Kind {HEADING,PARAGRAPH,LIST,TABLE}
    enum Style {BOLD,ITALIC,LINK}
    /** Semantic role of a block and its containing section; no article-specific text templates. */
    enum Semantic {BODY,SUMMARY,ABILITY,HOW_TO_RUN,EXAMPLE,STRATEGY,RULE,INFOBOX,QUOTE,ASIDE,DEFINITION,CAPTION,MEDIA,DIVIDER}
    static final class Run {final int start,end;final Style style;final String target;Run(int a,int b,Style s,String t){start=a;end=b;style=s;target=t;}}
    static final class Cell {final String text;final List<Run> runs;final boolean header;final int columnSpan,rowSpan;final List<MediaRef> media;Cell(String text,List<Run> runs,boolean header,int columnSpan,int rowSpan){this(text,runs,header,columnSpan,rowSpan,Collections.emptyList());}Cell(String text,List<Run> runs,boolean header,int columnSpan,int rowSpan,List<MediaRef> media){this.text=text;this.runs=Collections.unmodifiableList(new ArrayList<>(runs));this.header=header;this.columnSpan=columnSpan;this.rowSpan=rowSpan;this.media=Collections.unmodifiableList(new ArrayList<>(media));}}
    /** A verified local identity suggestion, never a remote image URI or fetch instruction. */
    static final class MediaRef {final String alt,characterTitle,caption;MediaRef(String alt,String characterTitle,String caption){this.alt=alt;this.characterTitle=characterTitle;this.caption=caption;}}
    static final class Section {final String title,anchor;final int level,blockIndex;final Semantic semantic;Section(String title,String anchor,int level,int blockIndex,Semantic semantic){this.title=title;this.anchor=anchor;this.level=level;this.blockIndex=blockIndex;this.semantic=semantic;}}
    static final class Block {
        final Kind kind;final int level;final String text;final List<Run> runs;
        final Semantic semantic,section;final int group,ordinal;final boolean ordered,continuation;final String anchor,sectionTitle;final List<Cell> cells;final MediaRef media;
        Block(Kind k,int l,String t,List<Run> r){this(k,l,t,r,Semantic.BODY,Semantic.BODY,0,false,0,false,"","",Collections.emptyList(),null);}
        Block(Kind k,int l,String t,List<Run> r,Semantic semantic,Semantic section,int group,boolean ordered,int ordinal,boolean continuation,String anchor,String sectionTitle,List<Cell> cells,MediaRef media){kind=k;level=l;text=t;runs=Collections.unmodifiableList(new ArrayList<>(r));this.semantic=semantic;this.section=section;this.group=group;this.ordered=ordered;this.ordinal=ordinal;this.continuation=continuation;this.anchor=anchor;this.sectionTitle=sectionTitle;this.cells=Collections.unmodifiableList(new ArrayList<>(cells));this.media=media;}
    }
    static final class Article {
        final String title,originalUrl,revisionUrl;final long revision;final List<Block> blocks;final boolean images;final List<Section> sections;final List<MediaRef> media;
        Article(String t,long revision,List<Block> b,boolean images){this(t,revision,b,images,legacySections(b),Collections.emptyList());}
        Article(String t,long revision,List<Block> b,boolean images,List<Section> sections,List<MediaRef> media){title=t;this.revision=revision;blocks=Collections.unmodifiableList(new ArrayList<>(b));this.images=images;this.sections=Collections.unmodifiableList(new ArrayList<>(sections));this.media=Collections.unmodifiableList(new ArrayList<>(media));originalUrl=original(t);revisionUrl=ORIGIN+"/index.php?title="+enc(t.replace(' ','_'))+"&oldid="+revision;}
        private static List<Section> legacySections(List<Block> blocks){ArrayList<Section> out=new ArrayList<>();for(int i=0;i<blocks.size();i++){Block b=blocks.get(i);if(b.kind==Kind.HEADING)out.add(new Section(b.text,b.anchor.isEmpty()?"section-"+i:b.anchor,b.level,i,b.semantic));}return out;}
    }
    static final class Cached {final Article article;final long time;Cached(Article a,long t){article=a;time=t;}}
    /** Only articles the user explicitly opened, process-memory only, bounded count/size/TTL. */
    static final class Cache {
        private final LinkedHashMap<String,Cached> values=new LinkedHashMap<>(8,.75f,true);
        synchronized Article get(String title,long now){Cached c=values.get(title);if(c==null)return null;if(now<c.time||now-c.time>CACHE_TTL){values.remove(title);return null;}return c.article;}
        synchronized void put(String title,Article article,long now){values.put(title,new Cached(article,now));while(values.size()>CACHE_SIZE)values.remove(values.keySet().iterator().next());}
        synchronized int size(){return values.size();}
    }
    static final Cache CACHE=new Cache();
    static String title(String value){return WikiProtocol.title(value);}
    static String query(String value){return WikiProtocol.query(value);}
    static String enc(String s){return WikiProtocol.enc(s);}
    static String original(String value){return WikiProtocol.original(value);}
    static String articleUrl(String value){return WikiProtocol.articleUrl(value);}
    static String searchUrl(String value){return WikiProtocol.searchUrl(value);}
    static String titleFromHref(String href){return WikiProtocol.titleFromHref(href);}
    @Override public Article article(String t)throws Exception{return parseArticle(request(articleUrl(t)));}
    @Override public List<Result> search(String q)throws Exception{return parseSearch(request(searchUrl(q)));}
    static boolean allowedApiAddress(String address){return WikiProtocol.allowedApiAddress(address);}
    static JSONObject request(String address)throws Exception{return WikiProtocol.request(address);}
    static List<Result> parseSearch(JSONObject json)throws Exception{return WikiProtocol.parseSearch(json);}
    static Article parseArticle(JSONObject json)throws Exception{return WikiSemanticParser.parseArticle(json);}
    static final Set<String> STRUCTURAL=new HashSet<>(Arrays.asList("p","div","section","article","h1","h2","h3","h4","h5","h6","ul","ol","dl","table","blockquote","figure","figcaption","pre","hr","aside","details","summary","img"));
    static final Set<String> SKIP_INLINE=new HashSet<>(Arrays.asList("img","script","style","svg","figure","ul","ol","dl","table","input","iframe","object","embed","video","audio"));
    static final class Inline {
        final StringBuilder text=new StringBuilder();final ArrayList<Run> runs=new ArrayList<>();
        void append(String raw)throws IOException{if(raw==null)return;for(int i=0;i<raw.length();i++){char ch=raw.charAt(i);if(Character.isWhitespace(ch)||ch=='\u00a0'){if(text.length()>0&&text.charAt(text.length()-1)!=' '&&text.charAt(text.length()-1)!='\n')text.append(' ');}else if(!Character.isISOControl(ch))text.append(ch);if(text.length()>MAX_TEXT)throw new IOException("Page too complex for native reader");}}
        void breakLine()throws IOException{while(text.length()>0&&text.charAt(text.length()-1)==' ')text.setLength(text.length()-1);if(text.length()>0&&text.charAt(text.length()-1)!='\n')text.append('\n');if(text.length()>MAX_TEXT)throw new IOException("Page too complex for native reader");}
        void run(int start,Style style,String target)throws IOException{int end=text.length();if(end>start){if(runs.size()>=4096)throw new IOException("Page too complex for native reader");runs.add(new Run(start,end,style,target));}}
        void add(Node n)throws IOException{add(n,0);}
        void add(Node n,int depth)throws IOException{if(depth>64)throw new IOException("Page too complex for native reader");if(n instanceof TextNode){append(((TextNode)n).getWholeText());return;}if(!(n instanceof Element))return;Element e=(Element)n;String tag=e.normalName();if(SKIP_INLINE.contains(tag))return;if(tag.equals("br")){breakLine();return;}int start=text.length();for(Node c:e.childNodes())add(c,depth+1);
            if(tag.equals("b")||tag.equals("strong")||tag.equals("th"))run(start,Style.BOLD,null);else if(tag.equals("i")||tag.equals("em")||tag.equals("cite"))run(start,Style.ITALIC,null);else if(tag.equals("a")){String target=titleFromHref(e.attr("href"));if(target!=null)run(start,Style.LINK,target);}}
        void addCell(Node n,int depth)throws IOException{if(depth>64)throw new IOException("Page too complex for native reader");if(n instanceof TextNode){append(((TextNode)n).getWholeText());return;}if(!(n instanceof Element))return;Element e=(Element)n;String tag=e.normalName();if(tag.equals("br")){breakLine();return;}if(tag.equals("img")||tag.equals("figure"))return;if(tag.equals("table")){for(Element c:e.children())if(c.normalName().equals("caption")){breakLine();addCell(c,depth+1);}for(Element row:e.select("tr")){if(row.closest("table")!=e)continue;breakLine();boolean first=true;for(Element c:row.children())if(c.normalName().equals("td")||c.normalName().equals("th")){if(!first)append(" · ");addCell(c,depth+1);first=false;}}breakLine();return;}if(tag.equals("ul")||tag.equals("ol")||tag.equals("dl")){int nitem=1;if(tag.equals("ol"))try{nitem=Integer.parseInt(e.attr("start"));}catch(Exception ignored){}for(Element c:e.children()){breakLine();if(c.normalName().equals("li"))append(tag.equals("ol")?(nitem++)+". ":"• ");addCell(c,depth+1);}breakLine();return;}if(SKIP_INLINE.contains(tag))return;boolean block=tag.equals("p")||tag.equals("div")||tag.equals("blockquote")||tag.equals("dt")||tag.equals("dd");if(block)breakLine();int start=text.length();for(Node c:e.childNodes())addCell(c,depth+1);if(tag.equals("b")||tag.equals("strong")||tag.equals("th"))run(start,Style.BOLD,null);else if(tag.equals("i")||tag.equals("em")||tag.equals("cite"))run(start,Style.ITALIC,null);else if(tag.equals("a")){String target=titleFromHref(e.attr("href"));if(target!=null)run(start,Style.LINK,target);}if(block)breakLine();}
        Block block(Kind kind,int level){int length=text.length();while(length>0&&(text.charAt(length-1)==' '||text.charAt(length-1)=='\n'))length--;if(length<=0)return null;ArrayList<Run> clean=new ArrayList<>();for(Run r:runs){int a=Math.max(0,Math.min(length,r.start)),b=Math.max(a,Math.min(length,r.end));if(b>a)clean.add(new Run(a,b,r.style,r.target));}return new Block(kind,level,text.substring(0,length),clean);}
        void join(Block b)throws IOException{if(b==null)return;int offset=text.length();text.append(b.text);if(text.length()>MAX_TEXT)throw new IOException("Page too complex for native reader");for(Run r:b.runs)runs.add(new Run(offset+r.start,offset+r.end,r.style,r.target));}
    }
    static Semantic headingSemantic(String text){return WikiSemanticParser.headingSemantic(text);}
    static Semantic elementSemantic(Element e){return WikiSemanticParser.elementSemantic(e);}
    /** Compatibility facade for package callers; traversal implementation is Kotlin. */
    static final class Parser extends WikiSemanticParser {
        Parser(String articleTitle,JSONArray supplied,boolean characterPage){super(articleTitle,supplied,characterPage);}
    }

}
/** Explicit provider seam for deterministic renderer tests; production uses WikiClient. */
interface WikiClientSource {
    WikiClient.Article article(String title)throws Exception;
    List<WikiClient.Result> search(String query)throws Exception;
}
