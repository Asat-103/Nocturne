package com.pocketgrimoire.v2.nativeapp;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;

/** Read-only version-specific public BotC Scripts page details. Never executes HTML. */
final class BotcPublicDetails {
    private static final int MAX_BYTES=1_500_000, MAX_NOTES=20_000, MAX_COMMENT=10_000, MAX_COMMENTS=200;
    private static final Map<String,BotcPublicDetails> CACHE=new LinkedHashMap<String,BotcPublicDetails>(24,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,BotcPublicDetails> e){return size()>24;}
    };
    final String notes;
    final List<String> comments;
    final List<Comment> entries;
    static final class Comment { final String author,body; final int depth;
        Comment(String author,String body,int depth){this.author=author==null?"":author.trim();this.body=body;this.depth=Math.max(0,Math.min(3,depth));}}
    private BotcPublicDetails(String notes,List<Comment> entries){this.notes=notes;this.entries=Collections.unmodifiableList(new ArrayList<>(entries));ArrayList<String> bodies=new ArrayList<>();for(Comment c:entries)bodies.add(c.body);this.comments=Collections.unmodifiableList(bodies);}

    static BotcPublicDetails fetch(String source,String version)throws IOException {
        URL url=validate(source,version);synchronized(CACHE){BotcPublicDetails cached=CACHE.get(source);if(cached!=null)return cached;}
        HttpURLConnection c=(HttpURLConnection)url.openConnection();c.setConnectTimeout(8000);c.setReadTimeout(12000);c.setInstanceFollowRedirects(false);c.setRequestMethod("GET");c.setRequestProperty("Accept","text/html");c.setRequestProperty("User-Agent","Nocturne/8 native public-script companion");
        try{
            if(c.getResponseCode()!=200)throw new IOException("Public script page unavailable");
            String contentType=c.getContentType();if(contentType==null||!contentType.toLowerCase(Locale.ROOT).contains("text/html"))throw new IOException("Unexpected public script format");
            ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(out.size()+n>MAX_BYTES)throw new IOException("Public script page too large");out.write(buf,0,n);}}
            BotcPublicDetails page=parse(out.toString(StandardCharsets.UTF_8.name()),version);synchronized(CACHE){CACHE.put(source,page);}return page;
        }finally{c.disconnect();}
    }
    private static URL validate(String source,String version)throws IOException{
        if(version==null||!version.matches("[A-Za-z0-9._-]{1,64}")||version.equals(".")||version.equals(".."))throw new IOException("Unknown script version");
        try{URI uri=URI.create(source);String path=uri.getPath();if(!"https".equals(uri.getScheme())||!"www.botcscripts.com".equals(uri.getHost())||uri.getPort()!=-1||uri.getRawUserInfo()!=null||uri.getRawQuery()!=null||uri.getRawFragment()!=null||path==null||!path.matches("/script/[1-9][0-9]*/[A-Za-z0-9._-]+")||!path.endsWith("/"+version))throw new IOException("Unexpected public script address");return uri.toURL();}
        catch(IllegalArgumentException e){throw new IOException("Unexpected public script address",e);}
    }
    /** Parser tested against actual server HTML, and accepts no substituted version. */
    static BotcPublicDetails parse(String html,String version)throws IOException{
        Document doc=Jsoup.parse(html);Element selected=doc.selectFirst("select[name=selected_version] option[selected]");
        if(selected==null||!version.equals(selected.text().trim())||doc.selectFirst("#characters")==null)throw new IOException("Public script version mismatch");
        Element notes=doc.getElementById("notes"),comments=doc.getElementById("comments");
        if(comments==null)throw new IOException("Public comments section not found");
        String description=notes==null?"":blocks(notes,MAX_NOTES);
        ArrayList<Comment> messages=new ArrayList<>();
        // Actual site renders each public comment as a direct .row with body in .col.
        for(Element row:comments.children()){
            if(!row.hasClass("row"))continue;
            Element body=row.selectFirst(".col");if(body==null)continue;
            String author=author(row,body);Element clean=body.clone();clean.select(".comment-author,.comment-username,.comment-user,.author-name,.username").remove();
            String text=blocks(clean,MAX_COMMENT);if(!text.isEmpty()&&messages.size()<MAX_COMMENTS){int depth=0;try{depth=Integer.parseInt(row.attr("data-depth"));}catch(Exception ignored){}messages.add(new Comment(author,text,depth));}
        }
        return new BotcPublicDetails(description,messages);
    }
    static String author(Element row,Element body){
        for(Element el:new Element[]{row,body})for(String attr:new String[]{"data-comment-author","data-username","data-author"})if(el.hasAttr(attr)&&!el.attr(attr).trim().isEmpty())return el.attr(attr).trim();
        for(Element el:row.select(".comment-author,.comment-username,.comment-user,.author-name,.username,a[href^=/user/],a[href^=/users/],a[href^=/profile/]")){
            if(el.closest("p,blockquote")!=null)continue;String value=el.text().trim();if(!value.isEmpty())return value;
        }
        return "";
    }
    private static String blocks(Element container,int max){
        Element clean=container.clone();clean.select("script,style,form,button,iframe,svg,object,embed,template,noscript,input,select").remove();ArrayList<String> chunks=new ArrayList<>();
        for(org.jsoup.nodes.Node node:clean.childNodes()){
            String text=node instanceof Element?((Element)node).text():node instanceof TextNode?((TextNode)node).text():"";
            text=text.trim();if(!text.isEmpty())chunks.add(text);
        }
        String text=String.join("\n\n",chunks).trim();if(text.length()>max)text=text.substring(0,max)+"…";return text;
    }
}
