package com.pocketgrimoire.v2.nativeapp;
import org.json.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;
import java.io.*;import java.net.*;import java.security.*;import java.security.cert.Certificate;import java.nio.*;import java.nio.charset.StandardCharsets;import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Exact old/new catalogue reducer and transport-policy fixture. No public
 * requests are issued; data and HTTP responses are synthetic. */
@RunWith(RobolectricTestRunner.class) @Config(sdk=34)
public class HomebrewCatalogueKotlinSpec {
    MessageDigest hash;int cases;
    void number(int n){hash.update(ByteBuffer.allocate(4).putInt(n).array());}
    void text(String v){if(v==null){number(-1);return;}byte[] b=v.getBytes(StandardCharsets.UTF_8);number(b.length);hash.update(b);}
    void check(boolean ok,String note){cases++;Assert.assertTrue(note,ok);}
    JSONArray characters()throws Exception{
        JSONArray rows=new JSONArray();
        String[] teams=HomebrewIndex.TEAMS;
        for(int i=0;i<132;i++){
            JSONObject x=new JSONObject().put("page","c/fixture/role"+i)
                .put("name",i%11==0?"  Éclair "+i+"  ":i%7==0?"İris "+i:"Role "+i)
                .put("slug",i==1||i==2?"duplicate":"slug"+i)
                .put("team",teams[i%teams.length]).put("ability",i%3==0?"Each night, learn the truth.":"Choose a player "+i)
                .put("creator",i%2==0?"Ada":"Basil").put("appearsIn","Set "+i%4)
                .put("classification",i%6==1?"Partial":"complete").put("curata",i%3==0)
                .put("tags",i%2==0?"Night, Social":"Social, Day").put("art",i%5==0?"../unsafe.png":"art/token"+i+".png").put("v","fixture_1");
            rows.put(x);
        }
        rows.put(new JSONObject(rows.getJSONObject(1).toString()));
        rows.put(new JSONObject().put("page","https://example.invalid/c/a/b").put("name","bad").put("team","townsfolk"));
        rows.put(new JSONObject().put("page","c/fixture/badteam").put("name","bad").put("team","unknown"));
        rows.put(JSONObject.NULL);
        return rows;
    }
    JSONArray browse(HomebrewBrowseIndex.Kind kind)throws Exception{
        JSONArray rows=new JSONArray();
        for(int i=0;i<79;i++){
            JSONArray roster=new JSONArray();
            for(int j=0;j<i%44;j++)roster.put("slug"+((i*3+j)%132));
            if(i==3){roster.put("duplicate");roster.put("duplicate");roster.put("invalid/slug");}
            String folder=kind==HomebrewBrowseIndex.Kind.SCRIPTS?"scripts":"collections";
            JSONObject x=new JSONObject().put(kind==HomebrewBrowseIndex.Kind.SCRIPTS?"slug":"id","card"+i)
                .put(kind==HomebrewBrowseIndex.Kind.SCRIPTS?"name":"displayName","Directory "+i)
                .put("author",i%2==0?"Ada":"Basil").put("description","Night "+i)
                .put("logo",i%4==0?"../x.png":folder+"/logo"+i+".png").put("v","rev")
                .put("characters",roster).put("curata",i%2==0).put("classification","complete")
                .put("tags",i%2==0?new JSONArray().put("Night").put("Puzzle"):"Social, Mystery");
            rows.put(x);
        }
        rows.put(new JSONObject(rows.getJSONObject(0).toString()));
        rows.put(new JSONObject().put("id","bad/path").put("slug","bad/path").put("name","bad").put("displayName","bad"));
        return rows;
    }
    void charDigest(HomebrewIndex.Card c){text(c.page);text(c.name);text(c.team);text(c.ability);text(c.creator);text(c.collection);text(c.classification);text(c.thumb);text(c.slug);number(c.ordinal);number(c.curata?1:0);number(c.partial?1:0);number(c.scriptListings);text(c.search);for(String t:c.tags)text(t);}
    void browseDigest(HomebrewBrowseIndex.Card c){text(c.kind.name());text(c.id);text(c.page);text(c.name);text(c.author);text(c.description);text(c.art);text(c.version);text(c.classification);number(c.curata?1:0);number(c.ordinal);for(String id:c.characters)text(id);for(String tag:c.tags)text(tag);}
    @Test public void exactReducerParity()throws Exception{
        hash=MessageDigest.getInstance("SHA-256");cases=0;
        HomebrewIndex.Directory d=HomebrewIndex.parse(characters().toString());
        check(d.cards.size()==132&&d.omitted==4,"invalid and duplicate role exclusion");
        for(HomebrewIndex.Card c:d.cards)charDigest(c);
        for(String tag:d.tags)text(tag);
        List<HomebrewBrowseIndex.Card> scripts=HomebrewBrowseIndex.parse(browse(HomebrewBrowseIndex.Kind.SCRIPTS).toString(),HomebrewBrowseIndex.Kind.SCRIPTS);
        List<HomebrewBrowseIndex.Card> collections=HomebrewBrowseIndex.parse(browse(HomebrewBrowseIndex.Kind.COLLECTIONS).toString(),HomebrewBrowseIndex.Kind.COLLECTIONS);
        check(scripts.size()==79&&collections.size()==79,"directory duplicate exclusion");
        for(HomebrewBrowseIndex.Card c:scripts)browseDigest(c);
        for(HomebrewBrowseIndex.Card c:collections)browseDigest(c);
        HomebrewIndex.withUsage(d,scripts);
        check(d.usageAvailable,"real distinct roster usage available");
        check(d.cards.get(1).scriptListings==0&&d.cards.get(2).scriptListings==0,"ambiguous slug not ranked");
        for(HomebrewIndex.Card c:d.cards)number(c.scriptListings);
        HomebrewIndex.Filter f=new HomebrewIndex.Filter();
        check(f.status==0&&f.sort==0,"Curata/default sort preserved");
        for(int scope=0;scope<3;scope++)for(int sort=0;sort<7;sort++)for(String q:new String[]{"","role","night","ada truth","İRIS"," Éclair  "})
         for(int tag=0;tag<3;tag++){
            f.reset();f.status=scope;f.sort=sort;f.search=q;
            if(tag==1){f.tags.add("nIGht");f.creator="ada";}
            if(tag==2){f.collection="set 2";f.teams.remove("other");}
            List<HomebrewIndex.Card> filtered=HomebrewIndex.select(d,f);
            number(filtered.size());for(HomebrewIndex.Card card:filtered){text(card.page);check(scope!=0||card.curata,"Curata only");check(scope!=2||card.partial,"Partial only");}
            int pages=HomebrewIndex.pages(filtered.size());number(pages);
            for(int page:new int[]{-1,0,1,2,3,1000}){List<HomebrewIndex.Card> slice=HomebrewIndex.page(filtered,page);number(slice.size());for(HomebrewIndex.Card card:slice)text(card.page);check(slice.size()<=HomebrewIndex.PAGE_SIZE,"character page cap");}
         }
        // Fallback sort must be alphabetical when usage unavailable, not fabricated.
        d.usageAvailable=false;f.reset();f.status=1;for(HomebrewIndex.Card c:HomebrewIndex.select(d,f))text(c.page);
        for(List<HomebrewBrowseIndex.Card> source:List.of(scripts,collections)){
            HomebrewBrowseIndex.Filter b=new HomebrewBrowseIndex.Filter();check(b.curated,"Curata default directory");
            for(boolean curated:new boolean[]{true,false})for(int sort=0;sort<4;sort++)for(int size=0;size<4;size++)for(String query:new String[]{"","directory","night ada","Basil Mystery"}){
                b.curated=curated;b.sort=sort;b.size=size;b.query=query;
                List<HomebrewBrowseIndex.Card> rows=HomebrewBrowseIndex.select(source,b);number(rows.size());for(HomebrewBrowseIndex.Card c:rows){text(c.id);check(!curated||c.curata,"browse Curata");}
                number(HomebrewBrowseIndex.pages(rows.size()));for(int p:new int[]{0,1,2,1000}){List<HomebrewBrowseIndex.Card> page=HomebrewBrowseIndex.page(rows,p);number(page.size());for(HomebrewBrowseIndex.Card c:page)text(c.id);check(page.size()<=HomebrewBrowseIndex.PAGE_SIZE,"directory page cap");}
            }
        }
        String digest=HexFormat.of().formatHex(hash.digest());
        Assert.assertEquals("Frozen Java query and pagination digest","319cd053c704b91332ff29b8905115c284cadc8ceb1eae193a1bb56eca4f0791",digest);
        System.out.println("CATALOGUE_PARITY_SHA256="+digest+"; "+cases+" assertions");
    }
    private static class MockHttps extends HttpsURLConnection {
        final byte[] body;final int code;final String mime;final long length;
        MockHttps(byte[] b,int code,String mime,long length)throws Exception{super(new URL("https://www.botchomebrew.wiki/characters.json"));this.body=b;this.code=code;this.mime=mime;this.length=length;}
        public int getResponseCode(){return code;} public String getContentType(){return mime;}public long getContentLengthLong(){return length;}public InputStream getInputStream(){return new ByteArrayInputStream(body);}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}
    }
    @Test public void transportBounds()throws Exception{
        for(String input:new String[]{"http://www.botchomebrew.wiki/characters.json?fields=grid","https://example.invalid/characters.json?fields=grid","https://www.botchomebrew.wiki:443/characters.json?fields=grid","https://evil@www.botchomebrew.wiki/characters.json?fields=grid","https://www.botchomebrew.wiki/assets/../a.png","https://www.botchomebrew.wiki/private","https://www.botchomebrew.wiki/assets/a.png?unlisted=x"}){
            try{HomebrewIndex.connect(input,"image/",1000);Assert.fail("unsafe URI accepted");}catch(IOException expected){}
        }
        byte[] bytes={1,2,3};
        Assert.assertArrayEquals(bytes,HomebrewIndex.read(new MockHttps(bytes,200,"application/json",3),3,"application/json"));
        for(MockHttps c:List.of(new MockHttps(bytes,503,"application/json",3),new MockHttps(bytes,200,"text/html",3),new MockHttps(bytes,200,"application/json",5),new MockHttps(new byte[]{1,2,3,4},200,"application/json",-1))){
            try{HomebrewIndex.read(c,3,"application/json");Assert.fail("unsafe response accepted");}catch(IOException expected){}
        }
        Assert.assertEquals("https://www.botchomebrew.wiki/assets/art/a.png?v=ok",HomebrewIndex.originalThumb("https://www.botchomebrew.wiki/assets/thumb/a.png.webp?v=ok"));
        for(String input:new String[]{"https://example.invalid/assets/thumb/a.png.webp","https://www.botchomebrew.wiki/assets/thumb/a.png.webp?x=y","https://www.botchomebrew.wiki/assets/thumb/../a.png.webp","https://www.botchomebrew.wiki/assets/thumb/a.txt.webp"})
            Assert.assertEquals("",HomebrewIndex.originalThumb(input));
    }
}
