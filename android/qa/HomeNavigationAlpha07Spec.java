package com.pocketgrimoire.v2.nativeapp;
import android.app.*;import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;import java.io.*;import java.time.Duration;import java.util.*;import org.json.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class HomeNavigationAlpha07Spec {
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));}
    MainActivity launch(){
        Context c=RuntimeEnvironment.getApplication();for(String k:List.of("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization","character-viewer"))c.getSharedPreferences(k,0).edit().clear().commit();
        new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.currentHomeTab=0;a.showHome();layout(a);return a;
    }
    void measure(View v,int w,int h){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();idle();}
    View layout(MainActivity a){View v=a.getWindow().getDecorView();measure(v,a.getResources().getDisplayMetrics().widthPixels,a.getResources().getDisplayMetrics().heightPixels);return v;}
    View sheet(MainActivity a){Assert.assertNotNull(a.sheet);return dialog(a,a.sheet);}
    View dialog(MainActivity a,Dialog d){View v=d.getWindow().getDecorView();WindowManager.LayoutParams p=d.getWindow().getAttributes();measure(v,p.width>0?p.width:a.getResources().getDisplayMetrics().widthPixels,p.height>0?p.height:a.dp(550));return v;}
    View byDesc(View v,String key){CharSequence d=v.getContentDescription();if(d!=null&&d.toString().startsWith(key))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=byDesc(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    View text(View v,String key){if(v instanceof TextView t&&t.getText().toString().replace("\uFFFC","").replace("\u2009","").trim().equals(key))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=text(g.getChildAt(i),key);if(r!=null)return r;}return null;}
    void snap(MainActivity a,String name)throws Exception{View v=layout(a);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File d=new File(System.getProperty("probe.output"));d.mkdirs();try(FileOutputStream out=new FileOutputStream(new File(d,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}b.recycle();}
    HomeScriptGrid grid(MainActivity a){return (HomeScriptGrid)layout(a).findViewWithTag("home-script-grid");}
    void clickText(View v,String key){View button=text(v,key);Assert.assertNotNull(key,button);while(!button.isClickable()&&button.getParent() instanceof View parent)button=parent;Assert.assertTrue(key,button.performClick());}
    @Test public void actualHomeEditAndSettingsColumnsPersistTransactionally()throws Exception{
        MainActivity a=launch();HomeScriptGrid viewing=grid(a);Assert.assertNotNull(viewing);int initial=viewing.columns;
        Assert.assertTrue(viewing.order.contains("@manage"));clickText(layout(a),"Edit tiles");
        HomeScriptGrid editor=grid(a);Assert.assertEquals(initial,editor.columns);Assert.assertFalse(editor.order.contains("@manage"));
        String key=editor.order.get(0);editor.setSpan(key,6);layout(a);Assert.assertEquals(6,(int)editor.sizes.get(key));
        View chooser=byDesc(layout(a),"Home script columns:");Assert.assertNotNull(chooser);chooser.performClick();clickText(sheet(a),"2 columns");Assert.assertEquals(2,grid(a).columns);
        Assert.assertEquals(0,a.uiPersonalization.homeColumns());clickText(layout(a),"Discard");Assert.assertEquals(initial,grid(a).columns);
        clickText(layout(a),"Edit tiles");byDesc(layout(a),"Home script columns:").performClick();clickText(sheet(a),"5 columns");Assert.assertEquals(5,grid(a).columns);clickText(layout(a),"Done");Assert.assertEquals(5,a.uiPersonalization.homeColumns());Assert.assertEquals(5,grid(a).columns);
        JSONObject backup=new JSONObject(a.uiPersonalization.toJson());Assert.assertEquals(8,backup.getInt("version"));Assert.assertEquals(5,backup.getInt("homeColumns"));Assert.assertFalse(backup.getBoolean("reminderAddRight"));Assert.assertTrue(backup.getBoolean("automaticTokenScale"));Assert.assertEquals(15,backup.length());UiPersonalization.validateJson(backup.toString());
        snap(a,"home-five");
        a.navigateHomeTab(4);layout(a);a.settingsHub.gotoPage("personalization",1);layout(a);View setting=byDesc(layout(a),"Home script columns");
        if(setting==null)setting=text(layout(a),"Home script columns");Assert.assertNotNull(setting);while(!setting.isClickable()&&setting.getParent() instanceof View parent)setting=parent;setting.performClick();clickText(sheet(a),"3 columns");Assert.assertEquals(3,a.uiPersonalization.homeColumns());
        a.navigateHomeTab(0);Assert.assertEquals(3,grid(a).columns);
        a.uiPersonalization.setHomeColumns(0);JSONObject old=new JSONObject(a.uiPersonalization.toJson());Assert.assertEquals(7,old.getInt("version"));Assert.assertFalse(old.has("homeColumns"));UiPersonalization.validateJson(old.toString());
    }
    @Test public void anchoredActualNavigationAndAttachedActiveChip()throws Exception{
        MainActivity a=launch();a.data.homeTabOrder=new ArrayList<>(List.of("8","7","5","1","6","2"));a.data.hiddenHomeTabs.remove("7");a.showHome();layout(a);
        List<Integer> routes=a.visibleHomeRoutes();Assert.assertEquals(0,(int)routes.get(0));Assert.assertEquals(8,(int)routes.get(routes.size()-1));Assert.assertTrue(routes.contains(7));
        View nav=layout(a).findViewWithTag("home-nav-tabs");View home=nav.findViewWithTag("route-0"),grim=nav.findViewWithTag("route-8"),movable=nav.findViewWithTag("route-1");
        Assert.assertFalse(home.isLongClickable());Assert.assertFalse(grim.isLongClickable());Assert.assertTrue(movable.isLongClickable());
        Assert.assertTrue(movable.performAccessibilityAction(0x1021040,null));List<Integer> moved=a.visibleHomeRoutes();Assert.assertEquals(0,(int)moved.get(0));Assert.assertEquals(8,(int)moved.get(moved.size()-1));Assert.assertEquals(routes.indexOf(1)-1,moved.indexOf(1));
        a.data.players.add(new GrimoireData.Player("Ada","chef","chef",false));a.showHome();View surface=layout(a);
        View chip=surface.findViewWithTag("grimoire-in-game-chip"),outline=surface.findViewWithTag("grimoire-tab-outline"),tab=surface.findViewWithTag("route-8");
        Assert.assertNotNull(chip);Assert.assertNotNull(outline);Assert.assertEquals(tab.getWidth(),chip.getWidth());Assert.assertEquals(tab.getWidth(),outline.getWidth());
        Assert.assertEquals(tab.getHeight(),outline.getHeight());Assert.assertNotNull(chip.getBackground());Assert.assertNotNull(outline.getBackground());int[] c=new int[2],o=new int[2],t=new int[2];chip.getLocationOnScreen(c);outline.getLocationOnScreen(o);tab.getLocationOnScreen(t);
        Assert.assertEquals(c[0],o[0]);Assert.assertEquals(t[0],o[0]);Assert.assertEquals(t[1],o[1]);Assert.assertTrue("Separate chip overlaps behind tab outline",c[1]+chip.getHeight()>t[1]);int overlap=c[1]+chip.getHeight()-t[1];float radius=((android.graphics.drawable.GradientDrawable) outline.getBackground()).getCornerRadius();Assert.assertTrue("Chip reaches the curved edge without covering the tab",overlap>=Math.min(radius,tab.getHeight()/2f)-1&&overlap<=tab.getHeight()/2+1);Assert.assertTrue("Chip drawn behind the tab outline",((ViewGroup)chip.getParent()).indexOfChild(chip)<((ViewGroup)outline.getParent()).indexOfChild(outline));snap(a,"attached-status-chip");
    }
    @Test public void attachedChipFollowsCornerPresetAndKeepsOpenJoin()throws Exception{
        Assert.assertEquals(0f,HomeNavigationUi.attachedChipTopRadius("square",9f,70f,16f),.01);
        Assert.assertEquals(3.6f,HomeNavigationUi.attachedChipTopRadius("soft",9f,70f,16f),.01);
        Assert.assertEquals(9f,HomeNavigationUi.attachedChipTopRadius("rounded",9f,70f,16f),.01);
        Assert.assertEquals(16f,HomeNavigationUi.attachedChipTopRadius("pill",9f,70f,16f),.01);
        Assert.assertEquals(5f,HomeNavigationUi.attachedChipTopRadius("pill",9f,10f,16f),.01);
        MainActivity a=launch();a.data.players.add(new GrimoireData.Player("Ada","chef","chef",false));
        a.data.cornerStyle="pill";a.showHome();View v=layout(a);View chip=v.findViewWithTag("grimoire-in-game-chip");Assert.assertNotNull(chip);
        Bitmap bitmap=Bitmap.createBitmap(chip.getWidth(),chip.getHeight(),Bitmap.Config.ARGB_8888);chip.getBackground().setBounds(0,0,bitmap.getWidth(),bitmap.getHeight());chip.getBackground().draw(new Canvas(bitmap));
        Assert.assertEquals(0,Color.alpha(bitmap.getPixel(0,0)));Assert.assertTrue(Color.alpha(bitmap.getPixel(bitmap.getWidth()/2,1))>100);
        Assert.assertTrue(Color.alpha(bitmap.getPixel(bitmap.getWidth()/2,bitmap.getHeight()-2))>100);
        snap(a,"attached-status-chip-pill");a.finish();
    }
    @Test public void homeScriptActionsBrowseWithoutOpeningImport()throws Exception{
        MainActivity a=launch();
        View manage=layout(a).findViewWithTag("home-manage-scripts");Assert.assertNotNull(manage);Assert.assertEquals("Manage scripts",manage.getContentDescription());Assert.assertTrue(manage.performClick());
        Assert.assertEquals(0,a.currentHomeTab);Assert.assertTrue(a.hasActiveSheet());
        View add=byDesc(sheet(a),"Add script");Assert.assertNotNull(add);Assert.assertTrue(add.performClick());
        Assert.assertEquals(1,a.currentHomeTab);Assert.assertFalse(a.hasActiveSheet());
    }
    @Test public void resumeDeleteUsesOneClippedRoundedTrack()throws Exception{
        MainActivity a=launch();a.data.players.add(new GrimoireData.Player("Ada","chef","chef",false));a.showHome();
        View current=byDesc(layout(a),"Current game");Assert.assertNotNull(current);Assert.assertTrue(current.performAccessibilityAction(0x1085601,null));
        View card=(View)current.getParent();Assert.assertTrue(card.getClipToOutline());
        View delete=byDesc(card,"Delete current game");Assert.assertNotNull(delete);Assert.assertEquals(View.VISIBLE,delete.getVisibility());
        Assert.assertTrue(delete.getBackground() instanceof android.graphics.drawable.ColorDrawable);Assert.assertEquals(Color.TRANSPARENT,((android.graphics.drawable.ColorDrawable)delete.getBackground()).getColor());
        snap(a,"resume-delete");
    }
    @Test public void settingsPredictiveBackLogicalDirectionBothEdges()throws Exception{
        MainActivity a=launch();a.navigateHomeTab(4);layout(a);a.settingsHub.gotoPage("appearance",1);layout(a);a.settingsHub.gotoPage("appearance/colours",1);layout(a);a.data.reduceMotion=false;
        ScrollView target=a.settingsHub.scroller();Assert.assertNotNull(target);View current=target.getChildAt(0);
        for(int edge:new int[]{android.window.BackEvent.EDGE_LEFT,android.window.BackEvent.EDGE_RIGHT}){
            android.window.OnBackAnimationCallback cb=(android.window.OnBackAnimationCallback)a.registerBack(a.getWindow(),()->target,()->false,a::onBackPressed);
            cb.onBackStarted(new android.window.BackEvent(0,100,0,edge));cb.onBackProgressed(new android.window.BackEvent(120,100,.55f,edge));
            Assert.assertTrue("logical back moves current page right for edge "+edge,current.getTranslationX()>0);snap(a,"settings-back-"+edge);
            cb.onBackCancelled();idle();Assert.assertEquals(0f,current.getTranslationX(),.01f);a.getWindow().getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(cb);
        }
        Assert.assertTrue(a.settingsHub.back());Assert.assertEquals("appearance",a.settingsRoute);
    }
    void glossary(boolean hb){
        MainActivity a=launch();a.data.homebrewDiscovery=hb;a.currentHomeTab=6;a.showHome();layout(a);CharactersUi ui=a.glossaryPage;
        CharactersUi.CatalogueList list=(CharactersUi.CatalogueList)findType(layout(a),CharactersUi.CatalogueList.class);CharactersUi.CatalogAdapter adapter=(CharactersUi.CatalogAdapter)list.getAdapter();
        for(int i=0;i<12;i++){list.scrollListBy(a.dp(48));layout(a);}int first=list.getFirstVisiblePosition();System.out.println("hb="+hb+" initial="+first+" entries="+adapter.getCount()+" childCount="+list.getChildCount()+" top="+list.getChildAt(0).getTop());Assert.assertTrue("initial scroll",first>0);String anchor=adapter.entries.get(first).roles.get(0).id;
        View menu=byDesc(layout(a),"Character view:");Assert.assertNotNull(menu);menu.performClick();Dialog popup=org.robolectric.shadows.ShadowDialog.getLatestDialog();View panel=dialog(a,popup);View doubleColumn=byDesc(panel,"Two columns");Assert.assertNotNull(doubleColumn);doubleColumn.performClick();for(int i=0;i<4;i++)layout(a);
        int newFirst=list.getFirstVisiblePosition();System.out.println("after="+newFirst+" anchor="+anchor+" header="+ui.headerFraction);Assert.assertTrue("after mode selection",newFirst>0);int target=-1;for(int i=0;i<adapter.entries.size();i++)if(adapter.entries.get(i).roles.stream().anyMatch(r->r.id.equals(anchor))){target=i;break;}System.out.println("anchor row="+target+" firstTop="+list.getChildAt(0).getTop()+" targetTop="+(target>=newFirst&&target-newFirst<list.getChildCount()?list.getChildAt(target-newFirst).getTop():-999));Assert.assertTrue("semantic anchor visible",target>=newFirst&&target<=list.getLastVisiblePosition());Assert.assertTrue("anchor within one row",target-newFirst<=1);Assert.assertTrue("semantic anchor at original viewport edge",Math.abs(list.getChildAt(target-newFirst).getTop())<=a.dp(4));
        if(hb)Assert.assertEquals(1f,ui.headerFraction,.03f);else{Assert.assertEquals(View.GONE,ui.topTabs.getVisibility());Assert.assertEquals("Disabled homebrew never reopens the hidden header lane",ui.touch(),ui.headerMorph.getHeight());}
    }
    View findType(View v,Class<?> cls){if(cls.isInstance(v))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View r=findType(g.getChildAt(i),cls);if(r!=null)return r;}return null;}
    @Test public void glossaryViewRetainsAnchorWithAndWithoutHomebrew(){glossary(false);glossary(true);}
    Map<String,int[]> legacyPacking(List<String> keys,Map<String,Integer> sizes,int columns){
        ArrayList<boolean[]> used=new ArrayList<>();LinkedHashMap<String,int[]> result=new LinkedHashMap<>();int start=0;
        for(String key:keys){int size=sizes.getOrDefault(key,1),w=Math.min(columns,size==2||size==3?2:size==4||size==6?3:1),h=size==3||size==5||size==6?2:1;
            for(int i=start;;i++){int row=i/columns,col=i%columns;if(col+w>columns)continue;while(used.size()<row+h)used.add(new boolean[columns]);boolean fits=true;
                for(int y=row;y<row+h;y++)for(int x=col;x<col+w;x++)if(used.get(y)[x])fits=false;
                if(!fits)continue;for(int y=row;y<row+h;y++)for(int x=col;x<col+w;x++)used.get(y)[x]=true;result.put(key,new int[]{col,row,w,h});start=i+1;break;}
        }return result;
    }
    @Test public void deterministicPackingAllColumnCounts(){
        Random rng=new Random(802);int assertions=0;
        for(int columns=2;columns<=5;columns++)for(int run=0;run<250;run++){
            List<String> keys=new ArrayList<>();Map<String,Integer> sizes=new HashMap<>();for(int i=0;i<20;i++){String k="k"+i;keys.add(k);sizes.put(k,1+rng.nextInt(6));}
            HomeGridPacking.Layout pack=HomeGridPacking.pack(keys,sizes,columns);Map<String,int[]> legacy=legacyPacking(keys,sizes,columns);boolean[][] occupied=new boolean[pack.rows][columns];int prior=-1;
            for(String k:keys){HomeGridPacking.Cell c=pack.cells.get(k);Assert.assertArrayEquals(legacy.get(k),new int[]{c.col,c.row,c.width,c.height});Assert.assertTrue(c.width<=columns);Assert.assertTrue(c.row*columns+c.col>prior);prior=c.row*columns+c.col;
                for(int y=c.row;y<c.row+c.height;y++)for(int x=c.col;x<c.col+c.width;x++){Assert.assertFalse(occupied[y][x]);occupied[y][x]=true;assertions++;}}
        }System.out.println("Home packing no-overlap "+assertions+" occupied cells across 1000 mixed grids");
    }
}
