package com.pocketgrimoire.v2.nativeapp;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import java.util.function.BooleanSupplier;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class SetupShare07 {
  void idle(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
  MainActivity app(){
    Context c=RuntimeEnvironment.getApplication();for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();new GrimoireData(c);
    c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;a.data.resetGame();a.showBoard();idle(150);surface(a);return a;
  }
  View surface(MainActivity a){
    Dialog d=a.sheet!=null&&a.sheet.isShowing()?a.sheet:null;View v=d==null?a.getWindow().getDecorView():d.getWindow().getDecorView();
    int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;
    if(d!=null){WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;}
    v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle(60);return v;
  }
  View tag(MainActivity a,String name){View result=surface(a).findViewWithTag(name);Assert.assertNotNull(name,result);return result;}
  void snap(MainActivity a,String name)throws Exception{View v=surface(a);Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File dir=new File(System.getProperty("probe.output"));dir.mkdirs();try(FileOutputStream f=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();}
  void waitFor(MainActivity a,BooleanSupplier cond,String what)throws Exception{long deadline=System.nanoTime()+30_000_000_000L;while(!cond.getAsBoolean()&&System.nanoTime()<deadline){idle(60);Thread.sleep(30);}Assert.assertTrue(what,cond.getAsBoolean());}
  @Test public void floatingSetupRuleAndTallEditions()throws Exception{
    MainActivity a=app();a.showSetup(0);surface(a);
    Assert.assertTrue("Editions start tall enough",SetupEditions.height(a)>=520);
    View grid=tag(a,"setup-editions-grid"),sc=tag(a,"setup-editions-scroll");
    Assert.assertTrue("First script row visible",sc.getHeight()>=((ViewGroup)grid).getChildAt(0).getHeight());
    a.data.bag.clear();a.data.bag.add("baron");a.showSetup(1);surface(a);
    View viewport=tag(a,"setup-role-viewport"),host=tag(a,"setup-warning-floating"),chip=tag(a,"setup-warning-chip");
    Assert.assertSame(viewport,host.getParent());Assert.assertTrue(chip.getWidth()<viewport.getWidth()*0.8f);Assert.assertTrue(chip.getHeight()>=a.touchSize());
    Assert.assertTrue("Last role scrolls above chip",a.roleRows.getPaddingBottom()>=chip.getHeight());
    chip.performClick();surface(a);Assert.assertEquals("Setup warnings",a.activePage.caption);
    a.dismissUserSheet();surface(a);Assert.assertSame(host,tag(a,"setup-warning-floating"));a.finish();
  }
  @Test public void scriptReferenceVirtualRowsAndShareLifecycle(){
    MainActivity a=app();
    a.data.publicScript=ScriptTools.officialScript(a.data,"tb");
    a.data.reduceMotion=false;
    a.moreMenu();idle(280);surface(a);
    a.reference();idle(280);surface(a);
    ListView list=(ListView)tag(a,"grim-script-reference-list");
    Assert.assertTrue("Roster has more adapter rows than mounted views",list.getCount()>list.getChildCount());
    Assert.assertFalse("Reference stays scrollbar-free",list.isVerticalScrollBarEnabled());
    EditText search=(EditText)tag(a,"grim-script-reference-search");
    search.setText("imp");idle(120);surface(a);
    Assert.assertTrue("Matching role and heading",list.getCount()>=2);
    Assert.assertTrue("Search narrowed the roster",list.getCount()<10);
    search.setText("");idle(120);surface(a);
    Assert.assertTrue(list.getCount()>10);
    View action=tag(a,"grim-script-reference-share");
    Assert.assertTrue(action.performClick());idle(280);surface(a);
    Assert.assertEquals("Share script",a.activePage.caption);
    View json=tag(a,"share-json-action");
    a.dismissUserSheet();
    // Neither the outgoing share action nor the hidden retained reference
    // can launch an external chooser or duplicate the share route.
    json.performClick();action.performClick();
    Assert.assertNull(Shadows.shadowOf(a).getNextStartedActivity());
    idle(280);surface(a);
    Assert.assertSame(action,tag(a,"grim-script-reference-share"));
    Assert.assertSame(list,tag(a,"grim-script-reference-list"));
    action.performClick();idle(280);surface(a);
    Assert.assertEquals("Share script",a.activePage.caption);
    a.dismissUserSheet();idle(280);surface(a);
    Assert.assertSame(action,tag(a,"grim-script-reference-share"));
    a.closeSheet();a.finish();
  }
  @Test public void sourceMatchedOfficialTitlePalette(){
    Assert.assertEquals(0xff8e0413,ScriptIdentity.color("Trouble Brewing"));
    Assert.assertEquals(0xffe5872e,ScriptIdentity.color("Bad Moon Rising"));
    Assert.assertEquals(0xff5f408c,ScriptIdentity.color("Sects & Violets"));
    int[] snv=ScriptIdentity.officialInkRamp("snv");Assert.assertEquals(3,snv.length);
    Assert.assertTrue("SNV top is cooler and darker than lower violet",Color.red(snv[0])<Color.red(snv[2]));
    Assert.assertEquals(0,ScriptIdentity.gradientDirection("snv"));Assert.assertNull(ScriptIdentity.officialInkRamp("Other script"));
  }
  @Test public void retainedEditionSelection()throws Exception{
    MainActivity a=app();a.emptyBoardAction.performClick();idle(140);
    View tray=tag(a,"setup-public-actions"),pages=tag(a,"setup-pages"),grid=tag(a,"setup-editions-grid");View initial=tag(a,"setup-edition-tb");
    String first=a.data.edition;String next=first.equals("bmr")?"snv":"bmr";
    int oneRow=SetupEditions.height(a);
    tag(a,"setup-edition-"+next).performClick();idle(180);
    Assert.assertEquals(next,a.data.edition);Assert.assertSame(tray,tag(a,"setup-public-actions"));Assert.assertSame(pages,tag(a,"setup-pages"));Assert.assertSame(grid,tag(a,"setup-editions-grid"));Assert.assertSame(initial,tag(a,"setup-edition-tb"));Assert.assertTrue(tag(a,"setup-edition-"+next).isSelected());
    Assert.assertEquals("Selected script: "+a.data.scriptName,tag(a,"setup-edition-title").getContentDescription());Rect tileBounds=new Rect();View selectedTile=tag(a,"setup-edition-"+next);Assert.assertTrue(selectedTile.getGlobalVisibleRect(tileBounds));Assert.assertEquals("Entire selected tile border visible",selectedTile.getHeight(),tileBounds.height());snap(a,"setup-retained");
    a.showSetup(1);idle(150);Assert.assertSame(tray,tag(a,"setup-public-actions"));a.showSetup(0);idle(150);Assert.assertSame(grid,tag(a,"setup-editions-grid"));
    for(int i=0;i<7;i++){JSONArray s=ScriptTools.officialScript(a.data,"tb");ScriptTools.meta(s).put("name","Fixture "+i);a.data.library.put(s);}
    Assert.assertTrue("Larger library increases desired height",SetupEditions.height(a)>oneRow);a.closeSheet();a.finish();
  }
  private View findHomeTile(View v,String title){
    CharSequence d=v.getContentDescription();
    if(d!=null&&d.toString().startsWith(title+", ")&&v.isClickable())return v;
    if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View hit=findHomeTile(g.getChildAt(i),title);if(hit!=null)return hit;}
    return null;
  }
  void adaptiveEditionGridAndHomeSelection()throws Exception{
    MainActivity a=app();
    for(int i=0;i<24;i++){JSONArray s=ScriptTools.officialScript(a.data,"tb");ScriptTools.meta(s).put("name","Setup Fixture "+i);a.data.library.put(s);}
    a.data.scriptOrder.clear();a.data.scriptOrder.addAll(a.homeScriptMap().keySet());
    int cap=SetupEditions.height(a);
    for(int i=24;i<30;i++){JSONArray s=ScriptTools.officialScript(a.data,"tb");ScriptTools.meta(s).put("name","Setup Fixture "+i);a.data.library.put(s);}
    if(!a.adaptiveGrim())Assert.assertEquals("Phone initial height does not grow with an already long library",cap,SetupEditions.height(a));
    else Assert.assertTrue("Large displays can reveal additional rows as the library grows",SetupEditions.height(a)>=cap);
    a.data.scriptOrder.clear();a.data.scriptOrder.addAll(a.homeScriptMap().keySet());
    String lastTitle="Setup Fixture 29";
    String lastKey=a.homeScriptMap().keySet().stream().reduce((x,y)->y).orElseThrow();
    a.currentHomeTab=0;a.showHome();idle(150);
    View homeTile=findHomeTile(surface(a),lastTitle);Assert.assertNotNull("Actual Home entry",homeTile);homeTile.performClick();idle(200);
    Assert.assertEquals(lastTitle,a.data.scriptName);Assert.assertEquals("Setup",a.activePage.caption);
    LinearLayout grid=(LinearLayout)tag(a,"setup-editions-grid");ScrollView scroll=(ScrollView)tag(a,"setup-editions-scroll");
    View tile=tag(a,"setup-edition-"+lastKey);View row=(View)tile.getParent();
    int rowH=grid.getChildAt(0).getHeight(),stride=grid.getChildAt(1).getTop()-grid.getChildAt(0).getTop();
    Assert.assertTrue("Enough rows to scroll",grid.getChildCount()>4);
    if(!a.adaptiveGrim())Assert.assertTrue("Phone starts near 3.5 rows, rather than opening fully",scroll.getHeight()<=3*stride+rowH/2+a.dp(8));
    if(a.adaptiveGrim()&&a.getResources().getConfiguration().screenHeightDp>=900)Assert.assertTrue("Tall tablet fills its inspector with more than 3.5 rows",scroll.getHeight()>3*stride+rowH/2);
    Assert.assertTrue("Viewport does not collapse",scroll.getHeight()>=rowH);
    Assert.assertTrue("Whole selected row automatically in view",row.getTop()>=scroll.getScrollY()&&row.getBottom()<=scroll.getScrollY()+scroll.getHeight());
    Assert.assertTrue("Home selection scrolled to late script",scroll.getScrollY()>0);
    Assert.assertTrue(tile.isSelected());
    View footer=tag(a,"setup-edition-next");
    Assert.assertTrue("Select Characters stays accessible",footer.getHeight()>=a.touchSize()&&footer.getGlobalVisibleRect(new Rect()));
    scroll.scrollTo(0,0);surface(a);Assert.assertEquals("Manual scroll must not be yanked back to selection",0,scroll.getScrollY());
    assertEditionFooterAtBottom(a);
    int before=a.sheetSurface.getHeight();
    tag(a,"setup-edition-bmr").performClick();surface(a);
    Assert.assertEquals("Selecting a different edition never refits the enclosing sheet",before,a.sheetSurface.getHeight());
    Assert.assertSame(scroll,tag(a,"setup-editions-scroll"));
    assertEditionFooterAtBottom(a);
    if(a.sheet!=null){
      int initialHeight=scroll.getHeight();
      View handle=byDescription(surface(a),"Drag to expand, collapse or dismiss panel");
      Assert.assertNotNull("Actual sheet drag handle",handle);
      float x=handle.getWidth()/2f,y=handle.getHeight()/2f,travel=a.dp(150);
      gesture(handle,MotionEvent.ACTION_DOWN,x,y);
      gesture(handle,MotionEvent.ACTION_MOVE,x,y-travel);surface(a);
      gesture(handle,MotionEvent.ACTION_UP,x,y-travel);surface(a);
      Assert.assertTrue("Dragging expands the script viewport, revealing more rows",scroll.getHeight()>initialHeight+a.dp(20));
      Assert.assertSame(scroll,tag(a,"setup-editions-scroll"));
      assertEditionFooterAtBottom(a);
      int expanded=a.sheetSurface.getHeight();
      tag(a,"setup-edition-snv").performClick();surface(a);
      Assert.assertEquals("Selecting after expanding retains the sheet height",expanded,a.sheetSurface.getHeight());
      assertEditionFooterAtBottom(a);
      a.showSetup(1);surface(a);a.showSetup(0);surface(a);
      Assert.assertEquals("Tab round trip retains expanded sheet height",expanded,a.sheetSurface.getHeight());
      Assert.assertSame(scroll,tag(a,"setup-editions-scroll"));
      assertEditionFooterAtBottom(a);
    }
    a.closeSheet();a.finish();
  }
  private void assertEditionFooterAtBottom(MainActivity a){
    View scroll=tag(a,"setup-editions-scroll"),title=tag(a,"setup-edition-title"),next=tag(a,"setup-edition-next");
    ViewGroup page=(ViewGroup)scroll.getParent();
    LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)next.getLayoutParams();
    Assert.assertEquals("Select Characters is anchored to the bottom",page.getHeight()-page.getPaddingBottom()-lp.bottomMargin,next.getBottom(),1);
    Assert.assertTrue("Selected script title follows the scroll viewport",title.getTop()>=scroll.getBottom()&&next.getTop()>=title.getBottom());
  }
  private View byDescription(View v,String s){
    if(s.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
    if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=byDescription(g.getChildAt(i),s);if(found!=null)return found;}
    return null;
  }
  private void gesture(View v,int action,float x,float y){
    MotionEvent e=MotionEvent.obtain(10,20,action,x,y,0);
    Assert.assertTrue("Sheet drag event handled",v.dispatchTouchEvent(e));e.recycle();
  }
  @Test public void editionGridExpandsPhoneAndRetainsSelection()throws Exception{adaptiveEditionGridAndHomeSelection();}
  @Test @Config(qualifiers="w960dp-h600dp-mdpi") public void editionGridAdaptsLandscapeTabletAndSelectedHomeTile()throws Exception{adaptiveEditionGridAndHomeSelection();}
  @Test @Config(qualifiers="w800dp-h1200dp-mdpi") public void editionGridAdaptsPortraitTabletAndSelectedHomeTile()throws Exception{adaptiveEditionGridAndHomeSelection();}
  @Test public void printImagesMultiShare()throws Exception{
    MainActivity a=app();JSONArray source=ScriptTools.officialScript(a.data,"tb");
    List<Uri> pages=ScriptImageExport.INSTANCE.prepare(a,ScriptTools.roleLines(a.data,source),ScriptTools.meta(source),new PdfExportOptions.Selection("dark","simple","print"),"Trouble Brewing");
    Assert.assertEquals("Default print export has one Player and one Storyteller sheet",2,pages.size());Assert.assertEquals(pages.size(),new HashSet<>(pages).size());
    ShareProvider.shareUris(a,"image/png",pages,"Share script images");
    Intent chosen=Shadows.shadowOf(a).getNextStartedActivity();Assert.assertEquals(Intent.ACTION_CHOOSER,chosen.getAction());
    Intent send=chosen.getParcelableExtra(Intent.EXTRA_INTENT);Assert.assertEquals(Intent.ACTION_SEND_MULTIPLE,send.getAction());Assert.assertEquals(pages.size(),send.getClipData().getItemCount());Assert.assertEquals(pages,send.getParcelableArrayListExtra(Intent.EXTRA_STREAM));Assert.assertEquals("image/png",send.getType());
    for(Uri uri:pages)Assert.assertTrue(uri.getLastPathSegment().endsWith(".png"));
    a.finish();
  }
  @Test public void sharePdfQrAndPng()throws Exception{
    MainActivity a=app();a.emptyBoardAction.performClick();idle(150);View tray=tag(a,"setup-public-actions");tray.findViewWithTag("setup-public-share").performClick();idle(160);
    TextView pdf=(TextView)tag(a,"share-pdf-action");Assert.assertTrue(pdf.getText().toString().contains("Share PDF"));
    View qr=tag(a,"share-qr");qr.performClick();idle(120);Assert.assertEquals(View.VISIBLE,tag(a,"share-inline-qr").getVisibility());Assert.assertTrue(((ViewGroup)tag(a,"share-inline-qr")).getChildAt(0) instanceof ImageView);snap(a,"share-inline-qr");qr.performClick();idle(120);Assert.assertEquals(View.GONE,tag(a,"share-inline-qr").getVisibility());
    ViewGroup format=(ViewGroup)tag(a,"share-export-format");Assert.assertEquals("Export Format PDF, selected",format.getChildAt(0).getContentDescription());
    format.getChildAt(1).performClick();surface(a);Assert.assertEquals("Share PNG",pdf.getContentDescription());Assert.assertEquals("Preview PNG",tag(a,"share-preview").getContentDescription());
    View group=tag(a,"share-json-group");Assert.assertSame(group,tag(a,"share-copy-json").getParent());Assert.assertSame(group,tag(a,"share-json-action").getParent());Assert.assertSame(group,tag(a,"share-json-divider").getParent());
    View summary=tag(a,"share-pdf-summary");summary.performClick();surface(a);
    Assert.assertNotNull(byDescription(surface(a),"PNG output Print"));
    MainActivity.NativeToggle first=(MainActivity.NativeToggle)byDescription(surface(a),"First Night Order"),others=(MainActivity.NativeToggle)byDescription(surface(a),"Other Nights Order");
    Assert.assertNotNull(first);Assert.assertNotNull(others);Assert.assertFalse(first.checked);Assert.assertFalse(others.checked);
    Assert.assertNull("Player split is built into Storyteller sheet",byDescription(surface(a),"Player split table"));
    first.requestRectangleOnScreen(new Rect(0,0,first.getWidth(),first.getHeight()),true);surface(a);Assert.assertTrue(first.getGlobalVisibleRect(new Rect()));
    first.performClick();surface(a);Assert.assertTrue(first.checked);Assert.assertFalse(others.checked);
    summary.performClick();surface(a);snap(a,"share-format-png");
    pdf.performClick();final Intent[] chooser={null};waitFor(a,()->{Intent i=Shadows.shadowOf(a).getNextStartedActivity();if(i!=null&&Intent.ACTION_CHOOSER.equals(i.getAction()))chooser[0]=i;return chooser[0]!=null;},"Real PNG share chooser");
    Intent send=chooser[0].getParcelableExtra(Intent.EXTRA_INTENT);Assert.assertEquals("image/png",send.getType());Assert.assertTrue((send.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);Assert.assertNotNull(send.getClipData());
    ArrayList<Uri> uris=new ArrayList<>();if(Intent.ACTION_SEND_MULTIPLE.equals(send.getAction())){uris.addAll(send.getParcelableArrayListExtra(Intent.EXTRA_STREAM));}else uris.add(send.getParcelableExtra(Intent.EXTRA_STREAM));
    Assert.assertEquals("Two script sheets plus only the chosen detailed First Night sheet",3,uris.size());for(Uri uri:uris){Assert.assertEquals(ShareProvider.AUTHORITY,uri.getAuthority());File f=new File(new File(new File(a.getCacheDir(),"script_share"),uri.getPathSegments().get(0)),uri.getPathSegments().get(1));Bitmap b=BitmapFactory.decodeFile(f.getPath());Assert.assertNotNull("Real decoded PNG",b);Assert.assertEquals(ScriptImageExport.WIDTH,b.getWidth());Assert.assertEquals(ScriptImageExport.HEIGHT,b.getHeight());b.recycle();}
    try{ShareProvider.create(a,"image/png","bad.png",new byte[]{1,2,3,4});Assert.fail("Invalid PNG accepted");}catch(IOException expected){}
    format.getChildAt(0).performClick();surface(a);Assert.assertEquals("Share PDF",pdf.getContentDescription());Assert.assertEquals("Preview PDF",tag(a,"share-preview").getContentDescription());
    summary.performClick();surface(a);Assert.assertTrue(first.checked);Assert.assertFalse(others.checked);first.performClick();surface(a);summary.performClick();surface(a);
    pdf.performClick();chooser[0]=null;waitFor(a,()->{Intent i=Shadows.shadowOf(a).getNextStartedActivity();if(i!=null&&Intent.ACTION_CHOOSER.equals(i.getAction()))chooser[0]=i;return chooser[0]!=null;},"Real PDF share chooser");
    Intent pdfSend=chooser[0].getParcelableExtra(Intent.EXTRA_INTENT);Assert.assertEquals("application/pdf",pdfSend.getType());Assert.assertEquals(Intent.ACTION_SEND,pdfSend.getAction());
    Uri pdfUri=pdfSend.getParcelableExtra(Intent.EXTRA_STREAM);Assert.assertEquals(ShareProvider.AUTHORITY,pdfUri.getAuthority());
    File pdfFile=new File(new File(new File(a.getCacheDir(),"script_share"),pdfUri.getPathSegments().get(0)),pdfUri.getPathSegments().get(1));
    try(InputStream file=new FileInputStream(pdfFile)){Assert.assertEquals("%PDF",new String(file.readNBytes(4),java.nio.charset.StandardCharsets.US_ASCII));}
    Assert.assertEquals("digital",a.data.pdfOutput);a.dismissUserSheet();idle(180);Assert.assertSame(tray,tag(a,"setup-public-actions"));a.closeSheet();a.finish();
  }
}
