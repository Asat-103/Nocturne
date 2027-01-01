package com.pocketgrimoire.v2.nativeapp;
import android.app.*;import android.content.*;import android.graphics.*;import android.graphics.drawable.*;import android.os.*;import android.view.*;import android.widget.*;
import java.io.*;import java.time.Duration;import java.util.*;import java.util.concurrent.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class CatalogueRecycleSpec {
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40));}
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();
        for(String k:new String[]{"pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","character-viewer"})c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        a.data.homebrewDiscovery=true;a.data.reduceMotion=true;a.currentHomeTab=6;a.showHome();layout(a);return a;
    }
    View layout(MainActivity a){View r=a.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;r.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));r.layout(0,0,w,h);r.getViewTreeObserver().dispatchOnPreDraw();idle();return r;}
    View find(View v,Class<?> cls){if(cls.isInstance(v))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=find(g.getChildAt(i),cls);if(r!=null)return r;}return null;}
    View byDesc(View v,String desc){if(v.getContentDescription()!=null&&v.getContentDescription().toString().equals(desc))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=byDesc(g.getChildAt(i),desc);if(r!=null)return r;}return null;}
    void screenshot(MainActivity a,String name)throws Exception{View v=layout(a);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File d=new File(System.getProperty("probe.output"));d.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(d,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
    static byte[] color(int c)throws Exception{Bitmap b=Bitmap.createBitmap(20,20,Bitmap.Config.ARGB_8888);b.eraseColor(c);ByteArrayOutputStream out=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.PNG,100,out);b.recycle();return out.toByteArray();}
    @Test public void glossaryActualAdapterReusesNativeCardAndActions()throws Exception{
        MainActivity a=launch();CharactersUi ui=a.glossaryPage;
        ListView list=(ListView)find(layout(a),CharactersUi.CatalogueList.class);Assert.assertNotNull(list);
        CharactersUi.CatalogAdapter adapter=(CharactersUi.CatalogAdapter)list.getAdapter();
        View row=null;Set<View> cells=Collections.newSetFromMap(new IdentityHashMap<>());Set<View> arts=Collections.newSetFromMap(new IdentityHashMap<>());
        int bound=0;
        for(int i=0;i<adapter.getCount();i++){
            CharactersUi.Entry entry=(CharactersUi.Entry)adapter.getItem(i);if(entry.header!=null)continue;
            row=adapter.getView(i,row,list);View card=((ViewGroup)row).getChildAt(0);cells.add(card);View art=find(card,ImageView.class);Assert.assertNotNull(art);arts.add(art);
            Assert.assertTrue(card.getContentDescription().toString().startsWith(entry.roles.get(0).name+","));
            bound++;
        }
        Assert.assertTrue(bound>=100);Assert.assertEquals("one reused tree for single-column virtual rows",1,cells.size());Assert.assertEquals(1,arts.size());
        System.out.println("Glossary "+bound+" binds, "+cells.size()+" card and "+arts.size()+" image allocations");
        ArrayList<GrimoireData.Role> roles=new ArrayList<>(a.data.official.values());
        CharacterViewer viewer=new CharacterViewer(a,"recycle-test",CharacterViewer.SINGLE,false);String[] action={""},reference={""};
        GrimoireData.Role r1=roles.get(0),r2=roles.get(1);
        CharacterViewer.Card tile=viewer.card(r1,true,()->action[0]=r1.id,()->reference[0]=r1.id,true);
        View image=tile.art;viewer.rebindBare(tile,r2,()->action[0]=r2.id,()->reference[0]=r2.id,false,r2.name+" ✓",true,"second action");
        Assert.assertSame(image,tile.art);Assert.assertEquals(r2.name+" ✓",tile.name.getText().toString());Assert.assertEquals(View.GONE,tile.ability.getVisibility());Assert.assertTrue(tile.view.isSelected());
        tile.view.performClick();tile.view.performLongClick();Assert.assertEquals(r2.id,action[0]);Assert.assertEquals(r2.id,reference[0]);
        viewer.rebindBare(tile,r1,()->action[0]=r1.id,null,true,r1.name,false,"first action");Assert.assertFalse(tile.view.isSelected());Assert.assertFalse(tile.view.isLongClickable());Assert.assertEquals(View.VISIBLE,tile.ability.getVisibility());tile.view.performClick();Assert.assertEquals(r1.id,action[0]);
        for(int i=0;i<15;i++){list.scrollListBy(a.dp(120));layout(a);}screenshot(a,"glossary-scrolled");
        for(int i=0;i<15;i++){list.scrollListBy(-a.dp(120));layout(a);}screenshot(a,"glossary-return");
    }
    @Test public void homebrewReusesRowAndLateArtworkCannotOverwriteNewBinding()throws Exception{
        MainActivity a=launch();CharactersUi ui=a.glossaryPage;
        String u1="https://www.botchomebrew.wiki/assets/recycle-one.png",u2="https://www.botchomebrew.wiki/assets/recycle-two.png";
        byte[] red=color(Color.RED),blue=color(Color.BLUE);CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1);
        HomebrewArtCache cache=new HomebrewArtCache(new File(a.getCacheDir(),"recycle-art"),url->{if(url.equals(u1)){started.countDown();release.await(8,TimeUnit.SECONDS);return red;}return blue;});
        HomebrewDiscovery.Session s=new HomebrewDiscovery.Session();
        ArrayList<HomebrewIndex.Card> roles=new ArrayList<>();
        for(int i=0;i<24;i++)roles.add(new HomebrewIndex.Card("https://www.botchomebrew.wiki/c/recycle/role"+i,"Fixture role "+i,"townsfolk","Ability "+i,"Creator","Collection","complete",i==0?u1:u2,List.of(),true,i));
        s.directory=new HomebrewIndex.Directory(roles,0);s.filter.status=0;
        LinearLayout host=a.vertical();ui.body.addView(host,new LinearLayout.LayoutParams(-1,0,1));
        HomebrewDiscovery d=new HomebrewDiscovery(ui,host,s,()->s.directory,cache);d.pageRows=roles;d.art.activate();d.art.pageKeys(List.of(u1,u2),true);
        ListView list=d.getList();HomebrewDiscovery.PageAdapter adapter=d.getAdapter();
        View first=adapter.getView(0,null,list);View cell=((ViewGroup)first).getChildAt(0);
        HomebrewArtCache.Preview art=(HomebrewArtCache.Preview)find(cell,HomebrewArtCache.Preview.class);Assert.assertNotNull(art);
        Assert.assertTrue(started.await(3,TimeUnit.SECONDS));
        Set<View> rows=Collections.newSetFromMap(new IdentityHashMap<>()),cells=Collections.newSetFromMap(new IdentityHashMap<>());
        rows.add(first);cells.add(cell);
        for(int i=1;i<roles.size();i++){first=adapter.getView(i,first,list);rows.add(first);View next=((ViewGroup)first).getChildAt(0);cells.add(next);Assert.assertSame(art,find(next,HomebrewArtCache.Preview.class));Assert.assertNotNull(byDesc(next,"View "+roles.get(i).name+", Townsfolk"));Assert.assertNotNull(byDesc(next,"Save "+roles.get(i).name));}
        Assert.assertEquals(1,rows.size());Assert.assertEquals(1,cells.size());Assert.assertEquals(u2,art.url);
        for(int i=0;i<40&&!"ready".equals(art.state);i++){Thread.sleep(10);idle();}
        Assert.assertEquals("ready",art.state);Assert.assertEquals(Color.BLUE,((BitmapDrawable)art.image.getDrawable()).getBitmap().getPixel(5,5));
        release.countDown();for(int i=0;i<40;i++){Thread.sleep(10);idle();}
        Assert.assertEquals(u2,art.url);Assert.assertEquals(Color.BLUE,((BitmapDrawable)art.image.getDrawable()).getBitmap().getPixel(5,5));
        s.grid=true;View grid=adapter.getView(0,first,list);Assert.assertNotSame(first,grid);Assert.assertTrue(((ViewGroup)grid).getChildCount()>=2);
        System.out.println("Homebrew "+roles.size()+" binds, "+rows.size()+" row and "+cells.size()+" card allocations; stale red artwork did not overwrite current blue");
    }
}
