package com.pocketgrimoire.v2.nativeapp;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import static com.pocketgrimoire.v2.nativeapp.ScriptTools.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class CatalogueExplorerParity06 {
    private void idle(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    private MainActivity app(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;
        ConnectivityManager cm=(ConnectivityManager)a.getSystemService(Context.CONNECTIVITY_SERVICE);
        Network net=cm.getActiveNetwork();
        if(net!=null){NetworkCapabilities caps=new NetworkCapabilities();org.robolectric.util.ReflectionHelpers.callInstanceMethod(caps,"addCapability",org.robolectric.util.ReflectionHelpers.ClassParameter.from(int.class,NetworkCapabilities.NET_CAPABILITY_INTERNET));Shadows.shadowOf(cm).setNetworkCapabilities(net,caps);}
        Assert.assertFalse("Fixture catalogue online",definitelyOffline(a));
        return a;
    }
    private View layout(MainActivity a){
        View v=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();idle(33);return v;
    }
    private void waitFor(MainActivity a,BooleanSupplier f,String what)throws Exception{
        long max=System.nanoTime()+20_000_000_000L;
        while(!f.getAsBoolean()&&System.nanoTime()<max){layout(a);Thread.sleep(30);}
        Assert.assertTrue(what,f.getAsBoolean());
    }
    private View desc(View v,String d){if(v.getContentDescription()!=null&&v.getContentDescription().toString().startsWith(d))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=desc(g.getChildAt(i),d);if(r!=null)return r;}return null;}
    private TextView text(View v,String d){if(v instanceof TextView t&&t.getText().toString().replaceFirst("^[\\uFFFC\\s\\u2009]+","").startsWith(d))return t;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){TextView r=text(g.getChildAt(i),d);if(r!=null)return r;}return null;}
    private EditText search(View v,String hint){if(v instanceof EditText e&&e.getHint()!=null&&e.getHint().toString().equals(hint))return e;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){EditText r=search(g.getChildAt(i),hint);if(r!=null)return r;}return null;}
    private ScriptCard ready(View v){if(v instanceof ScriptCard c&&c.bound&&c.interactive)return c;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){ScriptCard r=ready(g.getChildAt(i));if(r!=null)return r;}return null;}
    private void snap(View v,String name)throws Exception{
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File dir=new File(System.getProperty("probe.output"));dir.mkdirs();try(FileOutputStream f=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();
    }
    private JSONObject fixture(MainActivity a,String url)throws Exception{
        Uri u=Uri.parse(url);String page=u.getQueryParameter("page"),term=u.getQueryParameter("search"),author=u.getQueryParameter("author");
        String label=term!=null&&!term.isEmpty()?term:author!=null&&!author.isEmpty()?author:"Catalogue";
        JSONArray cards=new JSONArray();
        for(int i=0;i<4;i++){JSONArray script=officialScript(a.data,"tb");JSONObject m=meta(script);m.put("name",label+" fixture "+page+"-"+i);m.put("author","Fixture Author");
            JSONObject item=localItem(a.data,script);item.put("notes","A self contained test script.");cards.put(item);}
        // Public API duplicate identities should collapse, but metadata-only id=0 cards remain distinct.
        JSONObject duplicate=new JSONObject(cards.getJSONObject(3).toString()).put("script_id",72).put("version","v1");
        cards.put(duplicate).put(new JSONObject(duplicate.toString()));
        return new JSONObject().put("count",123).put("results",cards).put("previous","1".equals(page)?JSONObject.NULL:ORIGIN+"/api/scripts/?format=json&page=1")
            .put("next","3".equals(page)?JSONObject.NULL:ORIGIN+"/api/scripts/?format=json&page=2");
    }
    @Test public void paginationMathAndValidation(){
        Assert.assertEquals(1,Explorer.pagesFor(0));Assert.assertEquals(1,Explorer.pagesFor(50));Assert.assertEquals(2,Explorer.pagesFor(51));Assert.assertEquals(3,Explorer.pagesFor(123));Assert.assertEquals(42949673,Explorer.pagesFor(Integer.MAX_VALUE));
        Assert.assertArrayEquals(new int[]{1,2,3},Explorer.numberedPages(1,12,3));
        Assert.assertArrayEquals(new int[]{5,6,7},Explorer.numberedPages(6,12,3));
        Assert.assertArrayEquals(new int[]{10,11,12},Explorer.numberedPages(12,12,3));
        MainActivity a=app();Explorer e=new Explorer(a,a.data,s->{},s->{},null,null);
        String valid=ORIGIN+"/api/scripts/?page=2";Assert.assertEquals(valid,e.pageUrl(valid));
        for(String bad:new String[]{"http://www.botcscripts.com/api/scripts/","https://botcscripts.com/api/scripts/","https://www.botcscripts.com/wrong","https://www.botcscripts.com.evil/api/scripts/","https://evil@www.botcscripts.com.evil/api/scripts/","https://evil@www.botcscripts.com/api/scripts/","https://www.botcscripts.com:443/api/scripts/","https://www.botcscripts.com/api/scripts/#fragment",""})Assert.assertNull(e.pageUrl(bad));
        a.finish();
    }
    @Test public void scopedAuthorNeverLeaksOtherAuthors()throws Exception{
        MainActivity a=app();LinearLayout host=a.vertical();a.setContentView(host);layout(a);
        CopyOnWriteArrayList<String> requests=new CopyOnWriteArrayList<>();
        Explorer e=new Explorer(a,a.data,x->{},x->{},host,()->{},url->{
            requests.add(url);JSONArray cards=new JSONArray();
            String[] authors={"Alice Bob"," alice  bob ","Alice Bob Jr","Different Author"};
            for(int i=0;i<authors.length;i++){JSONArray script=officialScript(a.data,"tb");meta(script).put("name","Scoped fixture "+i).put("author",authors[i]);JSONObject o=localItem(a.data,script);cards.put(o);}
            return new JSONObject().put("count",123).put("results",cards).put("previous",JSONObject.NULL).put("next",ORIGIN+"/api/scripts/?author=Alice+Bob&page=2");
        });e.authorPage="Alice Bob";e.start();
        waitFor(a,()->text(host,"2 by Alice Bob on page 1 / 3")!=null,"Exact scoped author count");
        waitFor(a,()->ready(host)!=null,"Scoped actual cards");
        Assert.assertFalse(NativeCatalogueExplorer.exactAuthor("Alice Bob Jr","Alice Bob"));Assert.assertTrue(NativeCatalogueExplorer.exactAuthor(" alice  bob ","Alice Bob"));
        Assert.assertNull(desc(host,"Open Scoped fixture 2"));Assert.assertNull(desc(host,"Open Scoped fixture 3"));
        EditText query=search(host,"Search for Scripts or @Author");query.setText("@Different Author");idle(220);
        waitFor(a,()->requests.size()>=2,"Scoped query refreshed");
        Assert.assertTrue(requests.get(requests.size()-1).contains("author=Alice+Bob"));Assert.assertFalse(requests.get(requests.size()-1).contains("author=Different"));
        desc(host,"Next page").performClick();waitFor(a,()->text(host,"2 by Alice Bob on page 2 / 3")!=null,"Next server page remains exact");
        a.finish();
    }
    @Test public void actualDiscoverQueryPageLayoutAndOffline()throws Exception{
        MainActivity a=app();LinearLayout host=a.vertical();a.setContentView(host);layout(a);
        CopyOnWriteArrayList<String> calls=new CopyOnWriteArrayList<>();
        AtomicReference<CountDownLatch> gate=new AtomicReference<>();
        Explorer e=new Explorer(a,a.data,s->{},s->{},host,()->{},url->{calls.add(url);CountDownLatch latch=gate.getAndSet(null);if(latch!=null)latch.await(15,TimeUnit.SECONDS);return fixture(a,url);});
        e.start();waitFor(a,()->text(host,"123 results · Page 1 of 3")!=null,"Initial fixture data");
        waitFor(a,()->ready(host)!=null,"Actual bound and revealed script card");
        layout(a);
        View importControl=desc(host,"Import script");Assert.assertNotNull(importControl);
        Assert.assertTrue("Import is a labelled button",((TextView)importControl).getText().toString().contains("Import"));
        View jump=desc(host,"Jump to any page"),numbered=desc(host,"Page 1");
        Assert.assertNotNull(jump);Assert.assertNotNull(numbered);
        Assert.assertTrue("Ellipsis wider than page number",jump.getWidth()>numbered.getWidth());
        ViewGroup buttons=(ViewGroup)jump.getParent();
        for(int i=1;i<buttons.getChildCount();i++)Assert.assertTrue("Visible gap between pages",buttons.getChildAt(i).getLeft()>buttons.getChildAt(i-1).getRight());
        snap(layout(a),"discover-page-one");
        Assert.assertNotNull(desc(host,"Next page"));desc(host,"Next page").performClick();waitFor(a,()->text(host,"123 results · Page 2 of 3")!=null,"Page two");
        Assert.assertTrue(calls.stream().anyMatch(v->v.contains("page=2")));
        EditText search=search(host,"Search for Scripts or @Author");Assert.assertNotNull(search);search.setText("@Alice & Bob");idle(200);
        waitFor(a,()->calls.stream().anyMatch(v->v.contains("author=Alice+%26+Bob")),"Author encoded query");
        waitFor(a,()->text(host,"123 results · Page 1 of 3")!=null,"Author search results");
        waitFor(a,()->ready(host)!=null,"Author result cards ready");
        String same=calls.get(calls.size()-1);CountDownLatch latch=new CountDownLatch(1);gate.set(latch);
        e.load(same,1);waitFor(a,()->ready(host)!=null,"Warm cache row binds");ScriptCard warm=ready(host);
        latch.countDown();waitFor(a,()->calls.size()>=3&&text(host,"123 results · Page 1 of 3")!=null,"Fresh response");
        for(int i=0;i<20;i++){layout(a);Thread.sleep(20);}Assert.assertSame("Unchanged warm row retained across fresh response",warm,ready(host));
        int before=calls.size();desc(host,"Script view:").performClick();idle(220);waitFor(a,()->ready(host)!=null,"Layout rebind");
        Assert.assertEquals("Layout changes never reload network",before,calls.size());snap(layout(a),"discover-horizontal");
        // Page jump and validation are native interactive controls.
        desc(host,"Jump to any page").performClick();idle(100);
        Dialog d=ShadowDialog.getLatestDialog();Assert.assertNotNull(d);View panel=d.getWindow().getDecorView();EditText number=search(panel,"Page number");Assert.assertNotNull(number);number.setText("999");text(panel,"Go To Page").performClick();Assert.assertNotNull(number.getError());
        number.setText("3");text(panel,"Go To Page").performClick();waitFor(a,()->text(host,"123 results · Page 3 of 3")!=null,"Jump three");
        ConnectivityManager cm=(ConnectivityManager)a.getSystemService(Context.CONNECTIVITY_SERVICE);Shadows.shadowOf(cm).setActiveNetworkInfo(null);e.runSearch();idle(200);layout(a);
        Assert.assertNotNull(text(host,"Offline · Connect to the internet"));snap(layout(a),"discover-offline");
        a.finish();
    }
    @Test public void secureFailureKeepsStaleMatchingPageAndSavedEscape()throws Exception{
        MainActivity a=app();LinearLayout host=a.vertical();a.setContentView(host);layout(a);
        AtomicReference<String> request=new AtomicReference<>();AtomicReference<Exception> failure=new AtomicReference<>();
        Explorer e=new Explorer(a,a.data,s->{},s->{},host,()->{},url->{request.set(url);if(failure.get()!=null)throw failure.get();return fixture(a,url);});
        e.start();waitFor(a,()->request.get()!=null&&ready(host)!=null,"First page ready");String url=request.get();
        CataloguePage previous=CATALOGUE_CACHE.get(url,System.currentTimeMillis());Assert.assertNotNull(previous);
        CATALOGUE_CACHE.put(url,previous.page,previous.count,previous.previous,previous.next,previous.cards(),50,System.currentTimeMillis()-16*60_000L);
        failure.set(new javax.net.ssl.SSLHandshakeException("Trust path unavailable"));e.load(url,1);
        waitFor(a,()->text(host,"123 results \u00b7 Cached \u00b7 Couldn't establish a secure connection.")!=null,"Cached page with explicit TLS failure");
        waitFor(a,()->ready(host)!=null,"Cached cards remain ready");Assert.assertNotNull(text(host,"Retry Refresh"));Assert.assertNotNull(text(host,"Open Saved Scripts"));
        Assert.assertNull("A server TLS failure is not offline",text(host,"Offline - connect to the internet"));
        failure.set(null);text(host,"Retry Refresh").performClick();waitFor(a,()->text(host,"123 results \u00b7 Page 1 of 3")!=null&&text(host,"Retry Refresh")==null,"Refresh recovers");a.finish();
    }
}
