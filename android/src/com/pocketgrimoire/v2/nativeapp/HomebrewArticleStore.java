package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.net.URI;
import java.util.*;

/** Durable, bounded semantic almanac of SAVED roles only. This is deliberately
 * separate from preview raster/index caches and never stores raw website HTML. */
final class HomebrewArticleStore {
    private static final int MAX_BYTES=384*1024;
    private static final Object LOCK=new Object();
    private final Context context;
    HomebrewArticleStore(Context c){context=c.getApplicationContext();}
    private File file(String id){try{byte[] b=MessageDigest.getInstance("SHA-256").digest(id.getBytes(StandardCharsets.UTF_8));StringBuilder key=new StringBuilder();for(byte x:b)key.append(String.format(Locale.ROOT,"%02x",x&255));return new File(new File(context.getFilesDir(),"saved-homebrew-almanac"),key+".json");}catch(Exception e){throw new IllegalStateException(e);}}
    boolean has(String id){synchronized(LOCK){return file(id).isFile();}}
    void remove(String id){synchronized(LOCK){new AtomicFile(file(id)).delete();}}
    boolean put(String id,HomebrewArticle article){if(article==null)return false;synchronized(LOCK){try{File f=file(id);if(!f.getParentFile().isDirectory()&&!f.getParentFile().mkdirs())return false;byte[] bytes=encode(article).toString().getBytes(StandardCharsets.UTF_8);if(bytes.length>MAX_BYTES)return false;AtomicFile atomic=new AtomicFile(f);FileOutputStream out=null;try{out=atomic.startWrite();out.write(bytes);atomic.finishWrite(out);return true;}catch(Exception fail){if(out!=null)atomic.failWrite(out);return false;}}catch(Exception e){return false;}}}
    HomebrewArticle get(String id,String expectedSource){synchronized(LOCK){try{File f=file(id);if(!f.isFile()||f.length()<=0||f.length()>MAX_BYTES)return null;byte[] data=new AtomicFile(f).readFully();HomebrewArticle a=decode(new JSONObject(new String(data,StandardCharsets.UTF_8)));return URI.create(a.source).getPath().equals(URI.create(expectedSource).getPath())?a:null;}catch(Exception bad){return null;}}}
    static JSONObject encode(HomebrewArticle a)throws JSONException{JSONObject root=new JSONObject().put("source",a.source).put("title",a.title).put("ability",a.ability).put("quote",a.quote).put("commentsKnown",a.commentsKnown).put("commentsLazy",a.commentsLazy);JSONArray sections=new JSONArray(),fields=new JSONArray(),comments=new JSONArray();for(HomebrewArticle.Section s:a.sections){JSONArray blocks=new JSONArray();for(HomebrewArticle.Block b:s.blocks())blocks.put(new JSONObject().put("kind",b.kind().name()).put("text",b.text()).put("bold",new JSONArray(b.bold())).put("italic",new JSONArray(b.italic())).put("links",encodeLinks(b.links())));sections.put(new JSONObject().put("title",s.title()).put("blocks",blocks));}for(HomebrewArticle.Field f:a.fields)fields.put(new JSONObject().put("title",f.title()).put("text",f.text()).put("links",encodeLinks(f.links())));for(HomebrewArticle.Comment c:a.comments)comments.put(new JSONObject().put("author",c.author()).put("date",c.date()).put("text",c.text()).put("depth",c.depth()));return root.put("sections",sections).put("fields",fields).put("comments",comments);}
    static JSONArray encodeLinks(List<HomebrewArticle.Link> links)throws JSONException{JSONArray ar=new JSONArray();for(HomebrewArticle.Link l:links)ar.put(new JSONObject().put("label",l.label()).put("url",l.url()));return ar;}
    static List<String> strs(JSONArray a){ArrayList<String> out=new ArrayList<>();if(a!=null)for(int i=0;i<Math.min(24,a.length());i++){String s=HomebrewArticle.clean(a.optString(i),160);if(!s.isEmpty())out.add(s);}return List.copyOf(out);}
    static List<HomebrewArticle.Link> readLinks(JSONArray a,URI source){ArrayList<HomebrewArticle.Link> out=new ArrayList<>();if(a!=null)for(int i=0;i<Math.min(12,a.length());i++){JSONObject x=a.optJSONObject(i);if(x==null)continue;String url=HomebrewArticle.link(x.optString("url"),source),label=HomebrewArticle.clean(x.optString("label"),160);if(!url.isEmpty()&&!label.isEmpty())out.add(new HomebrewArticle.Link(label,url));}return List.copyOf(out);}
    static HomebrewArticle decode(JSONObject root)throws JSONException{URI uri=HomebrewCatalog.pageUri(root.getString("source"));JSONArray secs=root.optJSONArray("sections"),fs=root.optJSONArray("fields"),cs=root.optJSONArray("comments");ArrayList<HomebrewArticle.Section> sections=new ArrayList<>();ArrayList<HomebrewArticle.Field> fields=new ArrayList<>();ArrayList<HomebrewArticle.Comment> comments=new ArrayList<>();int count=0,chars=0;
        if(secs!=null)for(int i=0;i<Math.min(HomebrewArticle.MAX_SECTIONS,secs.length());i++){JSONObject s=secs.optJSONObject(i);if(s==null)continue;JSONArray bs=s.optJSONArray("blocks");ArrayList<HomebrewArticle.Block> blocks=new ArrayList<>();if(bs!=null)for(int n=0;n<bs.length()&&count<HomebrewArticle.MAX_BLOCKS&&chars<HomebrewArticle.MAX_TEXT;n++){JSONObject b=bs.optJSONObject(n);if(b==null)continue;String value=HomebrewArticle.clean(b.optString("text"),Math.min(6000,HomebrewArticle.MAX_TEXT-chars));if(value.isEmpty())continue;HomebrewArticle.Kind kind;try{kind=HomebrewArticle.Kind.valueOf(b.optString("kind"));}catch(Exception bad){continue;}chars+=value.length();count++;blocks.add(new HomebrewArticle.Block(kind,value,strs(b.optJSONArray("bold")),strs(b.optJSONArray("italic")),readLinks(b.optJSONArray("links"),uri)));}if(!blocks.isEmpty())sections.add(new HomebrewArticle.Section(HomebrewArticle.clean(s.optString("title"),160),List.copyOf(blocks)));}
        if(fs!=null)for(int i=0;i<Math.min(24,fs.length());i++){JSONObject f=fs.optJSONObject(i);if(f!=null)fields.add(new HomebrewArticle.Field(HomebrewArticle.clean(f.optString("title"),80),HomebrewArticle.clean(f.optString("text"),800),readLinks(f.optJSONArray("links"),uri)));}
        if(cs!=null)for(int i=0;i<Math.min(50,cs.length());i++){JSONObject c=cs.optJSONObject(i);if(c!=null)comments.add(new HomebrewArticle.Comment(HomebrewArticle.clean(c.optString("author"),160),HomebrewArticle.clean(c.optString("date"),100),HomebrewArticle.clean(c.optString("text"),4000),Math.max(0,Math.min(3,c.optInt("depth")))));}
        return new HomebrewArticle(uri.toString(),HomebrewArticle.clean(root.optString("title"),240),HomebrewArticle.clean(root.optString("ability"),4000),HomebrewArticle.clean(root.optString("quote"),1200),sections,fields,comments,root.optBoolean("commentsKnown"),root.optBoolean("commentsLazy"),null);
    }
}
