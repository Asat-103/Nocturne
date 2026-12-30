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
    static String title(String value){
        if(value==null)return null;String s=value.replace('_',' ').trim().replaceAll(" +"," ");
        if(s.isEmpty()||s.length()>160||s.contains(":")||s.contains("/")||s.contains("\\")||s.contains("?")||s.contains("#")||s.contains("%")||s.contains("<")||s.contains(">")||s.equals(".")||s.equals(".."))return null;
        for(int i=0;i<s.length();i++)if(Character.isISOControl(s.charAt(i)))return null;
        return s;
    }
    static String query(String value){if(value==null)return "";String s=value.trim();if(s.length()>160)s=s.substring(0,160);for(int i=0;i<s.length();i++)if(Character.isISOControl(s.charAt(i)))return "";return s;}
    static String enc(String s){try{return URLEncoder.encode(s,"UTF-8").replace("+","%20");}catch(Exception e){throw new IllegalStateException(e);}}
    static String original(String value){String t=title(value);return t==null?ORIGIN+"/Main_Page":ORIGIN+"/"+enc(t.replace(' ','_'));}
    static String articleUrl(String value){String t=title(value);if(t==null)throw new IllegalArgumentException("Invalid article title");return API+"?action=parse&page="+enc(t)+"&prop=text%7Csections%7Crevid%7Cdisplaytitle&redirects=1&format=json&formatversion=2";}
    static String searchUrl(String value){String q=query(value);if(q.isEmpty())throw new IllegalArgumentException("Empty search");return API+"?action=query&list=search&srsearch="+enc(q)+"&srnamespace=0&srlimit="+MAX_RESULTS+"&srprop=&format=json&formatversion=2";}
    /** Only a normal namespace-zero article link on the exact official HTTPS origin. */
    static String titleFromHref(String href){
        if(href==null||href.trim().isEmpty()||href.startsWith("#")||href.startsWith("//"))return null;
        try{
            URI u=URI.create(href.trim());
            if(u.isAbsolute()){if(!"https".equals(u.getScheme())||!"wiki.bloodontheclocktower.com".equalsIgnoreCase(u.getHost())||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443))return null;}
            else if(u.getRawAuthority()!=null)return null;
            if(u.getRawQuery()!=null)return null;String p=u.getPath();if(p==null)return null;
            if(p.startsWith("./"))p=p.substring(2);else if(p.startsWith("/"))p=p.substring(1);else return null;
            if(p.equalsIgnoreCase("api.php")||p.equalsIgnoreCase("index.php")||p.equalsIgnoreCase("robots.txt")||p.contains("/"))return null;
            return title(p);
        }catch(Exception e){return null;}
    }
    @Override public Article article(String t)throws Exception{return parseArticle(request(articleUrl(t)));}
    @Override public List<Result> search(String q)throws Exception{return parseSearch(request(searchUrl(q)));}
    static boolean allowedApiAddress(String address){
        try{
            URI u=URI.create(address);if(!"https".equals(u.getScheme())||!"wiki.bloodontheclocktower.com".equals(u.getHost())||u.getUserInfo()!=null||u.getPort()!=-1||!"/api.php".equals(u.getPath())||u.getFragment()!=null||u.getRawQuery()==null||u.getRawQuery().length()>2400)return false;
            Map<String,String> p=new HashMap<>();for(String pair:u.getRawQuery().split("&",-1)){int i=pair.indexOf('=');if(i<=0)return false;String k=URLDecoder.decode(pair.substring(0,i),"UTF-8"),v=URLDecoder.decode(pair.substring(i+1),"UTF-8");if(p.put(k,v)!=null)return false;}
            if("parse".equals(p.get("action")))return title(p.get("page"))!=null&&address.equals(articleUrl(p.get("page")));
            if("query".equals(p.get("action"))&&"search".equals(p.get("list")))return !query(p.get("srsearch")).isEmpty()&&address.equals(searchUrl(p.get("srsearch")));
            return false;
        }catch(Exception e){return false;}
    }
    static JSONObject request(String address)throws Exception{
        if(!allowedApiAddress(address))throw new IOException("Invalid wiki endpoint");URL u=new URL(address);
        HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(10000);c.setRequestMethod("GET");c.setUseCaches(false);
        c.setRequestProperty("Accept","application/json");c.setRequestProperty("User-Agent","Nocturne/8.5.3 (personal, interactive Wiki reader)");c.setRequestProperty("Cookie","");
        try{
            if(c.getResponseCode()!=200)throw new IOException("Wiki unavailable");
            String type=c.getContentType();if(type==null||!type.toLowerCase(Locale.ROOT).startsWith("application/json"))throw new IOException("Unexpected Wiki response");
            int length=c.getContentLength();if(length>MAX_BYTES)throw new IOException("Wiki page is too large");
            ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] b=new byte[8192];for(int n;(n=in.read(b))!=-1;){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();if(out.size()+n>MAX_BYTES)throw new IOException("Wiki page is too large");out.write(b,0,n);}}
            JSONObject reply=new JSONObject(out.toString("UTF-8"));if(reply.has("error")||reply.has("errors"))throw new IOException("Wiki rejected request");return reply;
        }finally{c.disconnect();}
    }
    static List<Result> parseSearch(JSONObject json)throws Exception{
        if(json==null||json.has("error")||json.has("errors"))throw new IOException("Search unavailable");JSONObject q=json.optJSONObject("query");JSONArray a=q==null?null:q.optJSONArray("search");if(a==null)throw new IOException("Unexpected search response");
        List<Result> out=new ArrayList<>();Set<String> seen=new HashSet<>();for(int i=0;i<a.length()&&out.size()<MAX_RESULTS;i++){JSONObject row=a.optJSONObject(i);if(row==null||row.optInt("ns",-1)!=0)continue;String t=title(row.optString("title"));if(t!=null&&seen.add(t))out.add(new Result(t));}return Collections.unmodifiableList(out);
    }
    private static final int MAX_NODES=50_000,MAX_RUNS=8192,MAX_SECTIONS=128,MAX_MEDIA=256,MAX_CELLS=32;
    static Article parseArticle(JSONObject json)throws Exception{
        if(json==null||json.has("error")||json.has("errors"))throw new IOException("Wiki unavailable");JSONObject p=json.optJSONObject("parse");if(p==null)throw new IOException("Unexpected Wiki article");String t=title(p.optString("title"));long rev=p.optLong("revid",0);String html=p.optString("text","");
        if(t==null||rev<=0||html.isEmpty()||html.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)throw new IOException("Unsupported article");
        Element body=Jsoup.parseBodyFragment(html).body();guardDom(body);boolean images=!body.select("img,figure").isEmpty();
        // No executable markup, control surface, remote styles or navigation widgets survive.
        body.select("script,style,noscript,iframe,object,embed,svg,canvas,video,audio,form,input,button,select,textarea,nav,.mw-editsection,.toc,.mw-references-wrap,.reference,.noprint,.printfooter,.mw-indicators,.mw-jump-link,.html5audio,.mw-cite-backlink").remove();
        Element main=body.selectFirst(".mw-parser-output");if(main==null)main=body;
        Parser parser=new Parser(t,p.optJSONArray("sections"),main.selectFirst("#character-details,.infobox")!=null);parser.visit(main,0,Semantic.BODY,0);if(parser.blocks.isEmpty()||parser.chars==0&&parser.media.isEmpty())throw new IOException("This page has no readable native text");
        return new Article(t,rev,parser.blocks,images,parser.sections,parser.media);
    }
    private record Depth(Node node,int depth){}
    private static void guardDom(Node root)throws IOException{ArrayDeque<Depth> stack=new ArrayDeque<>();stack.push(new Depth(root,0));int count=0;while(!stack.isEmpty()){Depth d=stack.pop();if(++count>MAX_NODES||d.depth>80||stack.size()+d.node.childNodeSize()>MAX_NODES)throw new IOException("Page too complex for native reader");for(Node n:d.node.childNodes())stack.push(new Depth(n,d.depth+1));}}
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
    private static String normalized(String value){return value==null?"":value.toLowerCase(Locale.ROOT).trim().replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    static Semantic headingSemantic(String text){String s=normalized(text);if(s.isEmpty())return Semantic.BODY;if(s.equals("summary")||s.equals("overview")||s.equals("introduction"))return Semantic.SUMMARY;if(s.equals("ability")||s.equals("character ability"))return Semantic.ABILITY;if(s.equals("how to run")||s.startsWith("how to run ")||s.equals("storyteller instructions")||s.equals("storyteller advice"))return Semantic.HOW_TO_RUN;if(s.equals("example")||s.equals("examples")||s.startsWith("example ")||s.endsWith(" examples"))return Semantic.EXAMPLE;if(s.contains("tips")||s.contains("strategy")||s.startsWith("bluffing")||s.equals("tricks"))return Semantic.STRATEGY;if(s.equals("rule")||s.equals("rules")||s.endsWith(" rules")||s.startsWith("rules ")||s.startsWith("before the ")||s.equals("setup")||s.contains("rulebook"))return Semantic.RULE;return Semantic.BODY;}
    static Semantic elementSemantic(Element e){String tag=e.normalName();Set<String> cls=e.classNames();String id=e.id();if("character-details".equals(id)||cls.contains("infobox")||cls.contains("character-details"))return Semantic.INFOBOX;if(cls.contains("flavour")||cls.contains("flavor")||cls.contains("quote")||tag.equals("blockquote"))return Semantic.QUOTE;if(cls.contains("ability")||cls.contains("character-ability"))return Semantic.ABILITY;if(cls.contains("example")||cls.contains("examples"))return Semantic.EXAMPLE;if(cls.contains("rule")||cls.contains("rulebox"))return Semantic.RULE;if(tag.equals("aside")||cls.contains("note")||cls.contains("warning")||cls.contains("callout")||cls.contains("aside"))return Semantic.ASIDE;if(tag.equals("figcaption"))return Semantic.CAPTION;return Semantic.BODY;}
    private static String boundedPlain(String raw,int max){if(raw==null)return "";StringBuilder s=new StringBuilder();for(int i=0;i<raw.length()&&s.length()<max;i++){char c=raw.charAt(i);if(!Character.isISOControl(c))s.append(c);}return s.toString().trim();}
    private static int span(Element e,String key){try{int x=Integer.parseInt(e.attr(key));return x>0&&x<=MAX_CELLS?x:1;}catch(Exception ignored){return 1;}}
    static final class Parser {
        final ArrayList<Block> blocks=new ArrayList<>();final ArrayList<Section> sections=new ArrayList<>();final ArrayList<MediaRef> media=new ArrayList<>();final ArrayDeque<Section> headings=new ArrayDeque<>();final Set<String> anchors=new HashSet<>();final Map<String,ArrayDeque<String>> apiAnchors=new HashMap<>();final String articleTitle;final boolean characterPage;int chars,runs,nextGroup=1;boolean summaryFirst;
        Parser(String articleTitle,JSONArray supplied,boolean characterPage){this.articleTitle=articleTitle;this.characterPage=characterPage;if(supplied!=null)for(int i=0;i<Math.min(supplied.length(),MAX_SECTIONS);i++){JSONObject row=supplied.optJSONObject(i);if(row!=null){String line=row.optString("line");if(line.length()>512)continue;String label=normalized(Jsoup.parseBodyFragment(line).text()),anchor=safeAnchor(row.optString("anchor"));if(!label.isEmpty()&&!anchor.isEmpty())apiAnchors.computeIfAbsent(label,k->new ArrayDeque<>()).add(anchor);}}}
        private String safeAnchor(String value){String s=boundedPlain(value,180);if(s.isEmpty()||s.contains("/")||s.contains("\\")||s.contains("?")||s.contains("#")||s.contains(":")||s.contains("%")||s.contains("<")||s.contains(">"))return "";return s;}
        Semantic section(){return headings.isEmpty()?Semantic.BODY:headings.peek().semantic;}String sectionTitle(){return headings.isEmpty()?"":headings.peek().title;}
        int group(){return nextGroup++;}
        void add(Block b)throws IOException{if(b==null)return;int n=b.runs.size();for(Cell c:b.cells)n+=c.runs.size();if(blocks.size()>=MAX_BLOCKS||chars+b.text.length()>MAX_TEXT||runs+n>MAX_RUNS)throw new IOException("Page too complex for native reader");blocks.add(b);chars+=b.text.length();runs+=n;}
        Block inline(Element e,Kind kind,int level)throws IOException{Inline i=new Inline();i.add(e);return i.block(kind,level);}
        Block enrich(Block b,Semantic semantic,int group,boolean ordered,int ordinal,boolean continuation,String anchor,List<Cell> cells,MediaRef ref){if(b==null)return null;Semantic actual=semantic==Semantic.BODY?section():semantic;return new Block(b.kind,b.level,b.text,b.runs,actual,section(),group,ordered,ordinal,continuation,anchor,sectionTitle(),cells,ref);}
        private Semantic paragraphSemantic(Block b,Semantic explicit){if(explicit!=Semantic.BODY)return explicit;if(section()==Semantic.SUMMARY&&summaryFirst&&characterPage){String s=b.text.trim();boolean quoted=s.length()>2&&((s.startsWith("\"")&&s.endsWith("\""))||(s.startsWith("“")&&s.endsWith("”"))||(s.startsWith("‘")&&s.endsWith("’")));boolean bold=b.runs.stream().anyMatch(r->r.style==Style.BOLD&&r.start==0&&r.end>=b.text.length()-1);summaryFirst=false;if(quoted||bold)return Semantic.ABILITY;}return section();}
        private void paragraph(Block b,Semantic semantic,int group)throws IOException{if(b==null)return;Semantic actual=paragraphSemantic(b,semantic);if(section()==Semantic.SUMMARY)summaryFirst=false;add(enrich(b,actual,group,false,0,false,"",Collections.emptyList(),null));}
        private void heading(Element e,int level)throws IOException{Block b=inline(e,Kind.HEADING,level);if(b==null)return;if(sections.size()>=MAX_SECTIONS)throw new IOException("Page too complex for native reader");while(!headings.isEmpty()&&headings.peek().level>=level)headings.pop();Semantic semantic=headingSemantic(b.text);if(semantic==Semantic.BODY&&!headings.isEmpty())semantic=headings.peek().semantic;String anchor="";Element headline=e.selectFirst(".mw-headline[id]");if(headline!=null)anchor=safeAnchor(headline.id());if(anchor.isEmpty())anchor=safeAnchor(e.id());ArrayDeque<String> api=apiAnchors.get(normalized(b.text));if(api!=null&&!api.isEmpty()){String supplied=api.removeFirst();if(anchor.isEmpty())anchor=supplied;}if(anchor.isEmpty())anchor="section-"+(sections.size()+1);String base=anchor;for(int n=2;!anchors.add(anchor);n++)anchor=base+"-"+n;Section section=new Section(b.text,anchor,level,blocks.size(),semantic);sections.add(section);headings.push(section);summaryFirst=semantic==Semantic.SUMMARY;add(enrich(b,semantic,0,false,0,false,anchor,Collections.emptyList(),null));}
        private boolean meaningful(Node child){if(child instanceof TextNode)return !((TextNode)child).isBlank();return child instanceof Element;}
        private boolean structural(Node n){if(!(n instanceof Element))return false;Element e=(Element)n;return STRUCTURAL.contains(e.normalName())||elementSemantic(e)!=Semantic.BODY||e.selectFirst("p,div,section,article,h1,h2,h3,h4,h5,h6,ul,ol,dl,table,blockquote,figure,aside,hr,img")!=null;}
        private void media(Element img,String caption,Semantic inherited,int group)throws IOException{media(img,caption==null||caption.isEmpty()?null:new Block(Kind.PARAGRAPH,0,caption,Collections.emptyList()),inherited,group);}
        private MediaRef mediaRef(Element img,String caption)throws IOException{String alt=boundedPlain(img.attr("alt"),240),target="";Element parent=img.parent();for(int i=0;parent!=null&&i<4;i++,parent=parent.parent()){if(parent.normalName().equals("a")){String found=titleFromHref(parent.attr("href"));if(found!=null)target=found;break;}if(parent.normalName().equals("td")||parent.normalName().equals("th")||parent.normalName().equals("p"))break;}if(target.isEmpty()&&characterPage&&normalized(alt).equals(normalized(articleTitle)))target=articleTitle;if(media.size()>=MAX_MEDIA)throw new IOException("Page too complex for native reader");MediaRef ref=new MediaRef(alt,target,caption==null?"":caption);media.add(ref);return ref;}
        private void media(Element img,Block caption,Semantic inherited,int group)throws IOException{MediaRef ref=mediaRef(img,caption==null?"":caption.text);if(ref.alt.isEmpty()&&ref.characterTitle.isEmpty()&&ref.caption.isEmpty())return;Block b=caption!=null?caption:new Block(Kind.PARAGRAPH,0,ref.alt,Collections.emptyList());add(enrich(b,Semantic.MEDIA,group,false,0,false,"",Collections.emptyList(),ref));}
        private void figure(Element e,int depth,Semantic inherited,int group)throws IOException{Element cap=e.selectFirst("figcaption");Block caption=cap==null?null:inline(cap,Kind.PARAGRAPH,0);boolean first=true;for(Element img:e.select("img")){media(img,first?caption:null,inherited,group);first=false;}if(first&&caption!=null)paragraph(caption,Semantic.CAPTION,group);}
        private void mixedParagraph(Element e,int depth,Semantic inherited,int group)throws IOException{Inline pending=new Inline();for(Node child:e.childNodes()){if(child instanceof Element){Element c=(Element)child;if(c.normalName().equals("img")||c.selectFirst("img")!=null){paragraph(pending.block(Kind.PARAGRAPH,0),inherited,group);pending=new Inline();if(c.normalName().equals("img"))media(c,"",inherited,group);else{for(Element img:c.select("img"))media(img,"",inherited,group);pending.add(c);}continue;}}pending.add(child);}paragraph(pending.block(Kind.PARAGRAPH,0),inherited,group);}
        private void table(Element e,Semantic inherited,int group)throws IOException{
            int g=group==0?group():group;Element caption=null;for(Element c:e.children())if(c.normalName().equals("caption")){caption=c;break;}if(caption!=null){Block b=inline(caption,Kind.PARAGRAPH,0);add(enrich(b,Semantic.CAPTION,g,false,0,false,"",Collections.emptyList(),null));}
            for(Element tr:e.select("tr")){if(tr.closest("table")!=e)continue;ArrayList<Cell> cells=new ArrayList<>();Inline joined=new Inline();boolean first=true,hasContent=false;
                for(Element cell:tr.children())if(cell.normalName().equals("td")||cell.normalName().equals("th")){
                    if(cells.size()>=MAX_CELLS)throw new IOException("Page too complex for native reader");Inline rich=new Inline();rich.addCell(cell,0);Block b=rich.block(Kind.PARAGRAPH,0);boolean header=cell.normalName().equals("th")||inherited==Semantic.INFOBOX&&first;
                    ArrayList<MediaRef> cellMedia=new ArrayList<>();for(Element img:cell.select("img"))cellMedia.add(mediaRef(img,""));
                    cells.add(new Cell(b==null?"":b.text,b==null?Collections.emptyList():b.runs,header,span(cell,"colspan"),span(cell,"rowspan"),cellMedia));
                    if(!first)joined.append(" · ");joined.join(b);hasContent|=b!=null||!cellMedia.isEmpty();first=false;
                }
                if(hasContent){Block b=joined.block(Kind.TABLE,0);if(b==null)b=new Block(Kind.TABLE,0,"",Collections.emptyList());add(enrich(b,inherited,g,false,0,false,"",cells,null));}
            }
        }
        private int number(String value,int fallback){try{int n=Integer.parseInt(value);return n>=-100000&&n<=100000?n:fallback;}catch(Exception e){return fallback;}}
        private static final class ListState {Inline pending=new Inline();boolean continuation;final String marker;ListState(String marker)throws IOException{this.marker=marker;pending.append(marker+" ");}boolean hasContent(){String x=pending.text.toString().trim();return !x.isEmpty()&&!x.equals(marker);}}
        private void flushList(ListState state,Semantic semantic,int group,boolean ordered,int ordinal,int level)throws IOException{if(state.hasContent()){Block b=state.pending.block(Kind.LIST,Math.min(6,level));add(enrich(b,semantic,group,ordered,ordinal,state.continuation,"",Collections.emptyList(),null));}state.pending=new Inline();state.continuation=true;}
        private void listNode(Node child,ListState state,int depth,Semantic semantic,int group,boolean ordered,int ordinal,int level)throws IOException{if(depth>40)throw new IOException("Page too complex for native reader");if(child instanceof Element){Element sub=(Element)child;String tag=sub.normalName();if(tag.equals("ul")||tag.equals("ol")||tag.equals("table")||tag.equals("blockquote")||tag.equals("figure")||tag.equals("img")){flushList(state,semantic,group,ordered,ordinal,level);if(tag.equals("ul")||tag.equals("ol"))list(sub,depth+1,semantic,group,level+1);else visit(sub,depth+1,semantic,group);return;}if(tag.equals("p")||tag.equals("div")||tag.equals("section")||tag.equals("article")){if(state.hasContent())state.pending.breakLine();boolean nested=false;for(Node n:sub.childNodes())if(structural(n)){nested=true;break;}if(nested){for(Node n:sub.childNodes())listNode(n,state,depth+1,semantic,group,ordered,ordinal,level);return;}}}
            state.pending.add(child);
        }
        private void list(Element e,int depth,Semantic inherited,int group,int level)throws IOException{int g=group==0?group():group;boolean ordered=e.normalName().equals("ol"),reverse=e.hasAttr("reversed");int total=0;for(Element c:e.children())if(c.normalName().equals("li"))total++;int n=number(e.attr("start"),reverse?total:1),step=reverse?-1:1;for(Element li:e.children())if(li.normalName().equals("li")){if(ordered&&li.hasAttr("value"))n=number(li.attr("value"),n);int ordinal=ordered?n:0;ListState state=new ListState(ordered?ordinal+".":"•");for(Node child:li.childNodes())listNode(child,state,depth+1,inherited,g,ordered,ordinal,level);flushList(state,inherited,g,ordered,ordinal,level);if(ordered)n+=step;}}
        void visit(Element e,int depth,Semantic inherited,int inheritedGroup)throws IOException{
            if(depth>40)throw new IOException("Page too complex for native reader");String tag=e.normalName();Semantic local=elementSemantic(e),semantic=local==Semantic.BODY?inherited:local;int group=inheritedGroup;if(local==Semantic.EXAMPLE||local==Semantic.QUOTE||local==Semantic.INFOBOX||local==Semantic.ASIDE||local==Semantic.RULE)group=group();
            if(tag.matches("h[1-6]")){heading(e,Integer.parseInt(tag.substring(1)));return;}
            if(tag.equals("p")||tag.equals("pre")||tag.equals("figcaption")||tag.equals("summary")){if(e.selectFirst("img")!=null)mixedParagraph(e,depth,semantic,group);else paragraph(inline(e,Kind.PARAGRAPH,0),semantic,group);return;}
            if(tag.equals("ul")||tag.equals("ol")){list(e,depth,semantic,group,0);return;}
            if(tag.equals("dl")){int g=group==0?group():group;for(Element child:e.children()){String ct=child.normalName();boolean nested=false;for(Node n:child.childNodes())if(structural(n)){nested=true;break;}if(nested)visit(child,depth+1,Semantic.DEFINITION,g);else{Block b=inline(child,Kind.PARAGRAPH,ct.equals("dt")?4:0);add(enrich(b,Semantic.DEFINITION,g,false,0,false,"",Collections.emptyList(),null));}}return;}
            if(tag.equals("table")){table(e,semantic,group);return;}
            if(tag.equals("figure")){figure(e,depth,semantic,group==0?group():group);return;}
            if(tag.equals("img")){media(e,"",semantic,group);return;}
            if(tag.equals("hr")){add(enrich(new Block(Kind.PARAGRAPH,0,"",Collections.emptyList()),Semantic.DIVIDER,group,false,0,false,"",Collections.emptyList(),null));return;}
            boolean childrenBlock=false;for(Node child:e.childNodes())if(structural(child)){childrenBlock=true;break;}
            if(!childrenBlock){paragraph(inline(e,Kind.PARAGRAPH,0),semantic,group);return;}
            // Ordered block traversal; retain inline text between structural children and do
            // not flatten an unknown wrapper into script/HTML or accidentally drop its prose.
            Inline pending=new Inline();int adjacentListGroup=0;String adjacentListTag="";for(Node child:e.childNodes()){
                if(structural(child)){Block text=pending.block(Kind.PARAGRAPH,0);if(text!=null){paragraph(text,semantic,group);adjacentListGroup=0;adjacentListTag="";}pending=new Inline();Element c=(Element)child;String ct=c.normalName();if(ct.equals("ul")||ct.equals("ol")){if(group!=0)adjacentListGroup=group;else if(adjacentListGroup==0||!adjacentListTag.equals(ct))adjacentListGroup=group();adjacentListTag=ct;visit(c,depth+1,semantic,adjacentListGroup);}else{adjacentListGroup=0;adjacentListTag="";visit(c,depth+1,semantic,group);}}
                else{pending.add(child);if(meaningful(child)){adjacentListGroup=0;adjacentListTag="";}}
            }paragraph(pending.block(Kind.PARAGRAPH,0),semantic,group);
        }
    }

}
/** Explicit provider seam for deterministic renderer tests; production uses WikiClient. */
interface WikiClientSource {
    WikiClient.Article article(String title)throws Exception;
    List<WikiClient.Result> search(String query)throws Exception;
}
