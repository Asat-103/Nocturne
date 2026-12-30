package com.pocketgrimoire.v2.nativeapp;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** The same public, non-draft card index fetched by Homebrew Wiki's ordinary
 * directory. A single bounded request on entering/refreshing Discover; no
 * persistent catalogue, bulk character-page crawling, account, or credentials. */
final class HomebrewIndex {
    static final String ORIGIN="https://www.botchomebrew.wiki";
    static final String GRID=ORIGIN+"/characters.json?fields=grid";
    static final int PAGE_SIZE=48, MAX_BYTES=8*1024*1024, MAX_ROWS=20000;
    static final String[] TEAMS={"townsfolk","outsider","minion","demon","traveller","fabled","loric","other"};
    static final Set<String> TEAM_SET=new HashSet<>(Arrays.asList(TEAMS));
    static final class Card {
        final String page,name,team,ability,creator,collection,classification,thumb,search;String slug="";int scriptListings;
        final List<String> tags;final boolean curata,partial;final int ordinal;
        Card(String page,String name,String team,String ability,String creator,String collection,String classification,String thumb,List<String> tags,boolean curata,int ordinal){
            this.page=page;this.name=name;this.team=team;this.ability=ability;this.creator=creator;this.collection=collection;this.classification=classification;this.thumb=thumb;this.tags=Collections.unmodifiableList(tags);this.curata=curata;this.partial="partial".equalsIgnoreCase(classification);this.ordinal=ordinal;search=fold(name+" "+creator+" "+collection+" "+team+" "+ability+" "+String.join(" ",tags));
        }
    }
    static final class Directory {final List<Card> cards;final List<String> tags;final int omitted;boolean usageAvailable;Directory(List<Card> cards,int omitted){this.cards=Collections.unmodifiableList(cards);this.omitted=omitted;TreeSet<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);for(Card c:cards)for(String tag:c.tags)if(names.size()<256)names.add(tag);tags=Collections.unmodifiableList(new ArrayList<>(names));}}
    static final class Filter {
        int status=0,sort=0;String search="",creator="",collection="";final Set<String> teams=new LinkedHashSet<>(Arrays.asList(TEAMS));final Set<String> tags=new LinkedHashSet<>();
        void reset(){status=sort=0;search=creator=collection="";teams.clear();teams.addAll(Arrays.asList(TEAMS));tags.clear();}
    }
    static final String[] SORTS={"Most listed in scripts","Newest","Oldest","Name A–Z","Name Z–A","Shorter abilities","Longer abilities"};
    static String fold(String x){return x==null?"":x.trim().toLowerCase(Locale.ROOT);}
    private static String field(JSONObject o,String key,int limit){Object value=o.opt(key);if(!(value instanceof String))return "";String s=((String)value).trim();return s.length()<=limit?s:s.substring(0,limit);}
    static String page(String value){if(value==null)return "";String v=value.trim();if(v.startsWith("c/"))v=ORIGIN+"/"+v;else if(v.startsWith("/c/"))v=ORIGIN+v;try{return HomebrewCatalog.pageUri(v).toString();}catch(RuntimeException bad){return "";}}
    // Mirror the source-owned display thumbnail mapping for same-origin safe
    // art only. External image references remain inert until explicit export save.
    static String thumb(JSONObject o){
        String art=field(o,"art",240),v=field(o,"v",64);if(art.contains(".."))return "";
        String path;if(art.matches("art/[A-Za-z0-9_.-]{1,200}"))path="/assets/thumb/"+art.substring(4)+".webp";
        else if(art.matches("[A-Za-z0-9_.-]{1,200}\\.(?i:png|webp|jpg|jpeg)"))path="/assets/"+art;
        else return "";
        return ORIGIN+path+(v.matches("[A-Za-z0-9_-]{1,64}")?"?v="+v:"");
    }
    // The site's own original is a narrow same-origin fallback for missing thumbnail files.
    static String originalThumb(String url){try{URI u=URI.create(url);String p=u.getRawPath();if(!"https".equals(u.getScheme())||!"www.botchomebrew.wiki".equals(u.getHost())||u.getPort()!=-1||u.getUserInfo()!=null||u.getFragment()!=null||p.contains("..")||!p.matches("/assets/thumb/[A-Za-z0-9_.-]{1,200}\\.(?i:png|webp|jpg|jpeg)\\.webp"))return "";String q=u.getRawQuery();if(q!=null&&!q.matches("v=[A-Za-z0-9_-]{1,64}"))return "";return ORIGIN+"/assets/art/"+p.substring("/assets/thumb/".length(),p.length()-5)+(q==null?"":"?"+q);}catch(RuntimeException bad){return "";}}
    static Directory parse(String json)throws JSONException,IOException{
        if(json==null||json.length()>MAX_BYTES)throw new IOException("Public index exceeds bounds");
        JSONArray arr=new JSONArray(json);if(arr.length()>MAX_ROWS)throw new IOException("Public index exceeds row limit");
        ArrayList<Card> rows=new ArrayList<>();HashSet<String> seen=new HashSet<>();int omitted=0;
        for(int i=0;i<arr.length();i++){JSONObject x=arr.optJSONObject(i);if(x==null){omitted++;continue;}String source=page(field(x,"page",500)),name=field(x,"name",240),team=field(x,"team",32),ability=field(x,"ability",12000);
            if(source.isEmpty()||name.isEmpty()||!TEAM_SET.contains(team)||!seen.add(URI.create(source).getPath())){omitted++;continue;}
            ArrayList<String> tags=new ArrayList<>();for(String tag:field(x,"tags",4000).split(",")){tag=tag.trim();if(!tag.isEmpty()&&tag.length()<=80&&tags.size()<100)tags.add(tag);}
            Card card=new Card(source,name,team,ability,field(x,"creator",240),field(x,"appearsIn",240),field(x,"classification",32),thumb(x),tags,x.optBoolean("curata",false),i);card.slug=field(x,"slug",160);rows.add(card);
        }
        if(!rows.isEmpty()||arr.length()==0)return new Directory(rows,omitted);throw new IOException("Public directory schema changed");
    }
    static List<Card> select(Directory data,Filter f){
        ArrayList<Card> out=new ArrayList<>();String q=fold(f.search),creator=fold(f.creator),collection=fold(f.collection);
        for(Card c:data.cards){if(!f.teams.contains(c.team)||f.status==0&&!c.curata||f.status==2&&!c.partial||!fold(c.creator).contains(creator)||!fold(c.collection).contains(collection))continue;
            boolean match=true;for(String word:q.split("\\s+"))if(!c.search.contains(word)){match=false;break;}if(!match)continue;
            for(String tag:f.tags)if(c.tags.stream().noneMatch(t->t.equalsIgnoreCase(tag))){match=false;break;}if(match)out.add(c);
        }
        Comparator<Card> name=Comparator.comparing(c->fold(c.name));
        if(f.sort==0)out.sort(data.usageAvailable?Comparator.<Card>comparingInt(c->c.scriptListings).reversed().thenComparing(name):name);else if(f.sort==1)out.sort(Comparator.<Card>comparingInt(c->c.ordinal).reversed());else if(f.sort==2)out.sort(Comparator.comparingInt(c->c.ordinal));else if(f.sort==3)out.sort(name);else if(f.sort==4)out.sort(name.reversed());else if(f.sort==5)out.sort(Comparator.<Card>comparingInt(c->c.ability.length()).thenComparing(name));else out.sort(Comparator.<Card>comparingInt(c->c.ability.length()).reversed().thenComparing(name));
        return out;
    }
    static int pages(int n){return Math.max(1,(n+PAGE_SIZE-1)/PAGE_SIZE);}
    static List<Card> page(List<Card> rows,int page){int p=Math.max(1,Math.min(pages(rows.size()),page)),start=(p-1)*PAGE_SIZE;return new ArrayList<>(rows.subList(Math.min(rows.size(),start),Math.min(rows.size(),start+PAGE_SIZE)));}
    static HttpsURLConnection connect(String url,String accept,int limit)throws IOException{
        URI u=URI.create(url);if(!"https".equals(u.getScheme())||!"www.botchomebrew.wiki".equals(u.getHost())||u.getPort()!=-1||u.getUserInfo()!=null||u.getFragment()!=null||u.getRawPath().contains(".."))throw new IOException("Unexpected public origin");
        String path=u.getRawPath(),query=u.getRawQuery();boolean grid=GRID.equals(url)||HomebrewBrowseIndex.COLLECTIONS.equals(url)||HomebrewBrowseIndex.SCRIPTS.equals(url),image=path.matches("/assets/(?:(?:thumb|art|collections|scripts)/)?[A-Za-z0-9_.-]{1,210}\\.(?i:png|webp|jpg|jpeg)")&&(query==null||query.matches("v=[A-Za-z0-9_-]{1,64}"));if(!grid&&!image)throw new IOException("Unapproved public resource");
        for(InetAddress address:InetAddress.getAllByName(u.getHost())){byte[] raw=address.getAddress();if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isSiteLocalAddress()||address.isMulticastAddress()||(raw.length==16&&(raw[0]&0xfe)==0xfc))throw new IOException("Non-public address rejected");}
        HttpsURLConnection c=(HttpsURLConnection)u.toURL().openConnection(Proxy.NO_PROXY);c.setConnectTimeout(7000);c.setReadTimeout(10000);c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setRequestProperty("Accept",accept);c.setRequestProperty("Accept-Encoding","identity");c.setRequestProperty("User-Agent","Nocturne public Homebrew directory");return c;
    }
    static byte[] read(HttpsURLConnection c,int limit,String mimePrefix)throws IOException{
        if(c.getResponseCode()!=200)throw new IOException("Public directory unavailable");String type=c.getContentType();if(type==null||!type.toLowerCase(Locale.ROOT).startsWith(mimePrefix))throw new IOException("Unexpected public response type");if(c.getContentLengthLong()>limit)throw new IOException("Public response exceeds limit");
        ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] buf=new byte[8192];for(int n;(n=in.read(buf))!=-1;){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();if(out.size()+n>limit)throw new IOException("Public response exceeds limit");out.write(buf,0,n);}}return out.toByteArray();
    }
    // The only popularity proxy is actual presence in distinct public script rosters.
    // Match exact unique source slugs only; no fuzzy title/creator matching or guessed usage.
    static Directory withUsage(Directory directory,List<HomebrewBrowseIndex.Card> scripts){Map<String,Integer> occurrences=new HashMap<>(),ids=new HashMap<>();for(Card c:directory.cards)if(!c.slug.isEmpty())ids.merge(c.slug,1,Integer::sum);for(HomebrewBrowseIndex.Card script:scripts)if(script.kind==HomebrewBrowseIndex.Kind.SCRIPTS)for(String id:script.characters)occurrences.merge(id,1,Integer::sum);int matched=0;for(Card c:directory.cards){c.scriptListings=ids.getOrDefault(c.slug,0)==1?occurrences.getOrDefault(c.slug,0):0;if(c.scriptListings>0)matched++;}directory.usageAvailable=matched>=5&&matched*4>=occurrences.size();return directory;}
    static Directory fetchWithUsage()throws IOException,JSONException{Directory directory=fetch();try{return withUsage(directory,HomebrewBrowseIndex.fetch(HomebrewBrowseIndex.Kind.SCRIPTS));}catch(Exception unavailable){return directory;}}
    static Directory fetch()throws IOException,JSONException{HttpsURLConnection c=connect(GRID,"application/json",MAX_BYTES);try{return parse(new String(read(c,MAX_BYTES,"application/json"),StandardCharsets.UTF_8));}finally{c.disconnect();}}
}
