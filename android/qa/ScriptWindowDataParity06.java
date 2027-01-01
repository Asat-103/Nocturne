package com.pocketgrimoire.v2.nativeapp;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.util.*;
import java.time.Duration;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicInteger;
import static com.pocketgrimoire.v2.nativeapp.ScriptTools.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ScriptWindowDataParity06 {
  void idle(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
  MainActivity app(){
    Context c=RuntimeEnvironment.getApplication();for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
    new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;idle(200);return a;
  }
  void layout(Activity a,Dialog d){
    View v=d.getWindow().getDecorView();int w=a.getResources().getDisplayMetrics().widthPixels,h=a.getResources().getDisplayMetrics().heightPixels;WindowManager.LayoutParams p=d.getWindow().getAttributes();if(p.width>0)w=p.width;if(p.height>0)h=p.height;
    v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);idle(50);
  }
  int[] pixels(View v){Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));int[] p=new int[b.getWidth()*b.getHeight()];b.getPixels(p,0,b.getWidth(),0,0,b.getWidth(),b.getHeight());b.recycle();return p;}
  void snap(View v,String name)throws Exception{Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File dir=new File(System.getProperty("probe.output"));dir.mkdirs();try(FileOutputStream f=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();}
  void body(Activity a,LinearLayout body){for(int i=0;i<16;i++)add(body,t(a,"Native reference detail row "+i,15,MainActivity.TEXT,false),5);}
  void windows(String label)throws Exception{
    MainActivity a=app();
    for(boolean sheet:new boolean[]{false,true}){
      LegacyScriptWindowOracle.Window old=new LegacyScriptWindowOracle.Window(a,"Reference",sheet,450);body(a,old.body);if(!sheet)old.root.removeViewAt(0);layout(a,old.d);int[] before=pixels(old.root);int height=old.root.getHeight();old.dismiss();
      ScriptTools.Window now=new ScriptTools.Window(a,"Reference",sheet,450);body(a,now.body);layout(a,now.d);Assert.assertEquals(height,now.root.getHeight());Assert.assertArrayEquals(before,pixels(now.root));snap(now.root,label+"-"+sheet);
      Assert.assertTrue(now.showing());Assert.assertFalse(now.scroll.isVerticalScrollBarEnabled());AtomicInteger dismissed=new AtomicInteger();now.onDismiss(dismissed::incrementAndGet);
      now.scroll.scrollTo(0,100);idle(40);Assert.assertTrue(now.scroll.getScrollY()>=0);now.dismiss();idle(120);Assert.assertEquals(1,dismissed.get());
    }
    ScriptTools.Window one=new ScriptTools.Window(a,"One"),two=new ScriptTools.Window(a,"Two",true);dismissWindowsForNavigation(a);idle(80);Assert.assertFalse(one.showing());Assert.assertFalse(two.showing());a.finish();
  }
  @Test public void phoneWindow()throws Exception{windows("phone");}
  @Test @Config(sdk=34,qualifiers="w1000dp-h800dp-land-mdpi") public void tabletWindow()throws Exception{windows("tablet");}
  TextView findText(View v,String value){if(v instanceof TextView t&&t.getText().toString().replaceFirst("^[\\uFFFC\\s\\u2009]+","").equals(value))return t;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){TextView hit=findText(g.getChildAt(i),value);if(hit!=null)return hit;}return null;}
  @Test public void contextualCharacterAction()throws Exception{
    MainActivity a=app();AtomicInteger action=new AtomicInteger();CharacterPanel.showInWindow(a,a.data.official.get("chef"),"Add To Draft",action::incrementAndGet);
    Dialog d=org.robolectric.shadows.ShadowDialog.getLatestDialog();Assert.assertNotNull(d);layout(a,d);View root=d.getWindow().getDecorView();
    TextView add=findText(root,"Add To Draft");Assert.assertNotNull(add);Assert.assertNotNull(findText(root,"Almanac"));snap(root,"context-character");
    add.performClick();idle(100);Assert.assertEquals(1,action.get());Assert.assertFalse(d.isShowing());a.finish();
  }
  @Test public void catalogueModelParity()throws Exception{
    MainActivity a=app();
    for(String value:Arrays.asList("tb","Trouble Brewing","Sects & Violets","snv","BMR","bad moon rising","Unknown","","தமிழ்"))Assert.assertEquals(LegacyScriptWindowOracle.officialEdition(value),officialEdition(value));
    for(String edition:Arrays.asList("tb","snv","bmr")){
      JSONArray script=officialScript(a.data,edition),old=LegacyScriptWindowOracle.officialScript(a.data,edition);Assert.assertEquals(old.toString(),script.toString());
      Assert.assertEquals(LegacyScriptWindowOracle.sameOfficial(a.data,script,edition),sameOfficial(a.data,script,edition));
      JSONObject item=localItem(a.data,script);Assert.assertEquals(LegacyScriptWindowOracle.localItem(a.data,script).toString(),item.toString());
      Assert.assertEquals(LegacyScriptWindowOracle.catalogueScript(item).toString(),catalogueScript(item).toString());
      Assert.assertEquals(LegacyScriptWindowOracle.inferType(a.data,script),inferType(a.data,script));
      setOfficialSaved(a.data,edition,false);Assert.assertFalse(saved(a.data,script));setOfficialSaved(a.data,edition,true);Assert.assertTrue(saved(a.data,script));
    }
    JSONArray tags=new JSONArray().put("  one  ").put(new JSONObject().put("label","two")).put(7).put(JSONObject.NULL);
    Assert.assertEquals(LegacyScriptWindowOracle.tagLabels(tags).toString(),tagLabels(tags).toString());Assert.assertEquals(LegacyScriptWindowOracle.cleanNote("<b>Some note</b>"),cleanNote("<b>Some note</b>"));
    CatalogueCache cache=new CatalogueCache();List<JSONObject> cards=List.of(new JSONObject().put("name","First"),new JSONObject().put("name","Second"));
    cache.put("key",4,100,"prev","next",cards,2,1000);CataloguePage page=cache.get("key",1010);Assert.assertNotNull(page);Assert.assertEquals(4,page.page);Assert.assertEquals("First",page.cards().get(0).optString("name"));cards.get(0).put("name","mutated");Assert.assertEquals("First",page.cards().get(0).optString("name"));
    Assert.assertNull(cache.get("key",1000+15*60_000L+1));Assert.assertNotNull("Stale entry remains for server fallback",cache.stale("key",1000+15*60_000L+1));
    ScriptCatalogueDiskCache disk=new ScriptCatalogueDiskCache(a);disk.put(page);CataloguePage recovered=disk.get("key",1010);Assert.assertNotNull(recovered);Assert.assertEquals(page.storedAt,recovered.storedAt);Assert.assertEquals("First",recovered.cards().get(0).optString("name"));
    Assert.assertNull(disk.get("key",1000+7L*24*60*60_000L+1));Assert.assertNull(cache.stale("key",1000+7L*24*60*60_000L+1));
    for(int i=0;i<8;i++)cache.put("page"+i,1,1,null,null,cards,2,1000);Assert.assertNull(cache.get("page0",1000));Assert.assertNotNull(cache.get("page7",1000));
    a.finish();
  }
}

final class LegacyScriptWindowOracle{
static final Set<Window> WINDOWS=Collections.newSetFromMap(new WeakHashMap<>());
static void bindSheetGesture(Activity a,Dialog d,View panel,View handle){bindSheetGesture(a,d,panel,handle,true);}
  static String cleanNote(String text){if(text==null)return "";String raw=text.length()>20000?text.substring(0,20000):text;return android.text.Html.fromHtml(raw,android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim();}
  static JSONArray tagLabels(Object value){JSONArray out=new JSONArray();if(value instanceof JSONArray){JSONArray tags=(JSONArray)value;for(int i=0;i<Math.min(100,tags.length());i++){Object tag=tags.opt(i);String label=tag instanceof JSONObject?((JSONObject)tag).optString("name",((JSONObject)tag).optString("label")):tag instanceof String?(String)tag:"";if(!label.trim().isEmpty())out.put(label.trim());}}else if(value instanceof String&&!((String)value).trim().isEmpty())out.put(((String)value).trim());return out;}
  static String canonicalSource(JSONObject m){
    int id=m.optInt("catalogue_id",0);String version=m.optString("catalogue_version");if(id<=0||!version.matches("[A-Za-z0-9._-]{1,64}"))return "";return ORIGIN+"/script/"+id+"/"+version;
  }
  static JSONArray catalogueScript(JSONObject item){
    JSONArray content=item.optJSONArray("content");if(content==null)return null;JSONArray script=publicOnly(content);JSONObject m=meta(script);
    try{
      if(m.optString("name").isEmpty())m.put("name",item.optString("name","Untitled"));
      if(m.optString("author").isEmpty())m.put("author",item.optString("author",""));
      String kind=item.optString("script_type");if(kind.equals("Full")||kind.equals("Teensyville"))m.put("script_type",kind);
      String notes=item.optString("notes",item.optString("description",m.optString("notes")));if(!notes.isEmpty())m.put("notes",cleanNote(notes));
      JSONArray tags=tagLabels(item.has("tags")?item.opt("tags"):m.opt("tags"));if(tags.length()>0)m.put("tags",tags);
      int id=item.optInt("script_id",m.optInt("catalogue_id",0));String version=item.optString("version",m.optString("catalogue_version"));
      if(id>0&&version.matches("[A-Za-z0-9._-]{1,64}")){m.put("catalogue_id",id);m.put("catalogue_version",version);}
      if(item.has("score"))m.put("score",item.optInt("score"));
      return prependMeta(script,m);
    }catch(Exception e){return script;}
  }

  /** Official editions are intrinsic saved scripts, not mutable duplicate library entries. */
  static String officialEdition(String title){
    String clean=title==null?"":title.toLowerCase(Locale.ROOT).replace("&","and").replaceAll("[^a-z0-9]","");
    if(clean.equals("troublebrewing")||clean.equals("tb"))return "tb";
    if(clean.equals("badmoonrising")||clean.equals("bmr"))return "bmr";
    if(clean.equals("sectsandviolets")||clean.equals("sectsviolets")||clean.equals("snv"))return "snv";
    return null;
  }
  static JSONArray officialScript(GrimoireData data,String edition){
    JSONArray a=new JSONArray();JSONObject m=new JSONObject();GrimoireData.put(m,"id","_meta");GrimoireData.put(m,"name",GrimoireData.EDITIONS.get(edition));GrimoireData.put(m,"author","The Pandemonium Institute");GrimoireData.put(m,"script_type","Full");a.put(m);
    for(GrimoireData.Role r:data.official.values())if(edition.equals(r.edition)&&!r.team.equals("traveller"))a.put(r.id);return a;
  }
  static boolean sameOfficial(GrimoireData data,JSONArray script,String edition){
    if(script==null||edition==null)return false;JSONObject m=meta(script);if((m.optJSONArray("firstNight")!=null&&m.optJSONArray("firstNight").length()>0)||(m.optJSONArray("otherNight")!=null&&m.optJSONArray("otherNight").length()>0)||(m.optJSONArray("bootlegger")!=null&&m.optJSONArray("bootlegger").length()>0))return false;
    Set<String> ids=new HashSet<>(),expected=new HashSet<>();for(int i=0;i<script.length();i++){Object e=script.opt(i);String id=GrimoireData.idOf(e);if(id.equals("_meta"))continue;GrimoireData.Role r=data.official.get(id);if(r!=null&&r.team.equals("traveller"))continue;if(e instanceof JSONObject&&((JSONObject)e).length()>1)return false;ids.add(id);}
    JSONArray official=officialScript(data,edition);for(int i=1;i<official.length();i++)expected.add(GrimoireData.idOf(official.opt(i)));return ids.equals(expected);
  }
  static boolean officialSaved(GrimoireData data,String edition){return "tb".equals(edition)?!data.hideOfficialTb:"bmr".equals(edition)?!data.hideOfficialBmr:"snv".equals(edition)&&!data.hideOfficialSnv;}
  static void setOfficialSaved(GrimoireData data,String edition,boolean saved){if("tb".equals(edition))data.hideOfficialTb=!saved;else if("bmr".equals(edition))data.hideOfficialBmr=!saved;else if("snv".equals(edition))data.hideOfficialSnv=!saved;data.save();}
  static boolean saved(GrimoireData data,JSONArray script){if(script==null)return false;String name=meta(script).optString("name");String edition=officialEdition(name);if(sameOfficial(data,script,edition))return officialSaved(data,edition);for(int i=0;i<data.library.length();i++){JSONArray item=data.library.optJSONArray(i);if(item!=null&&GrimoireData.sameScript(item,script))return true;}return false;}
  static void unsave(GrimoireData data,JSONArray script){
    String name=meta(script).optString("name"),edition=officialEdition(name);
    if(sameOfficial(data,script,edition)){setOfficialSaved(data,edition,false);return;}
    for(int i=data.library.length()-1;i>=0;i--){JSONArray entry=data.library.optJSONArray(i);if(entry!=null&&GrimoireData.sameScript(entry,script)){String key="saved:"+GrimoireData.scriptIdentity(entry);data.scriptOrder.remove(key);data.hiddenScripts.remove(key);data.library.remove(i);}}data.save();
  }
  static void styleSave(TextView v,boolean state){IconGlyph.apply(v,state?"material:bookmark":"material:bookmark_border",MainActivity.GOLD,24,false);v.setSelected(state);v.setContentDescription(state?"Unsave script (saved)":"Save script (not saved)");}
  static View saveIcon(Activity a,GrimoireData data,JSONArray script,Consumer<JSONArray> save,Runnable after){
    TextView v=(TextView)iconAction(a,"material:bookmark_border","Save script",()->{});v.setTag(script);v.setEnabled(script!=null);styleSave(v,saved(data,script));
    v.setOnClickListener(w->{if(script==null)return;boolean old=saved(data,script);if(old)unsave(data,script);else{String official=officialEdition(meta(script).optString("name"));if(sameOfficial(data,script,official))setOfficialSaved(data,official,true);else save.accept(script);}styleSave(v,saved(data,script));if(after!=null)after.run();});return v;
  }
  static JSONObject localItem(GrimoireData data,JSONArray script){
    JSONObject m=meta(script),item=new JSONObject();String title=m.optString("name","Untitled"),edition=officialEdition(title);
    GrimoireData.put(item,"name",title);String author=m.optString("author");/* Keep raw author for script identity; fallback labels belong to display views only. */GrimoireData.put(item,"author",author);
    GrimoireData.put(item,"script_type",m.optString("script_type",inferType(data,script)));GrimoireData.put(item,"content",script);GrimoireData.put(item,"version",m.optString("catalogue_version"));GrimoireData.put(item,"script_id",m.optInt("catalogue_id"));if(m.has("score"))GrimoireData.put(item,"score",m.optInt("score"));if(m.has("notes"))GrimoireData.put(item,"notes",m.optString("notes"));if(m.has("tags"))GrimoireData.put(item,"tags",m.opt("tags"));return item;
  }
  static String inferType(GrimoireData data,JSONArray script){String known=meta(script).optString("script_type");if(known.equals("Full")||known.equals("Teensyville"))return known;int count=0;for(RoleLine r:roleLines(data,script))if(Arrays.asList("townsfolk","outsider","minion","demon").contains(r.team))count++;return count>0&&count<=13?"Teensyville":"Full";}


  static void bindSheetGesture(Activity a,Dialog d,View panel,View handle,boolean registerBack){
    if(registerBack&&a instanceof MainActivity&&d.getWindow()!=null)((MainActivity)a).registerBack(d.getWindow(),()->panel,()->false,d::dismiss);
    handle.setContentDescription("Swipe down to dismiss");handle.setFocusable(true);handle.setOnClickListener(v->d.dismiss());
    handle.setOnTouchListener(new View.OnTouchListener(){float y;public boolean onTouch(View v,MotionEvent e){switch(e.getActionMasked()){
      case MotionEvent.ACTION_DOWN:y=e.getRawY();v.getParent().requestDisallowInterceptTouchEvent(true);panel.animate().cancel();panel.setAlpha(1f);return true;
      case MotionEvent.ACTION_MOVE:panel.setTranslationY(Math.max(0,e.getRawY()-y));return true;
      case MotionEvent.ACTION_UP:v.getParent().requestDisallowInterceptTouchEvent(false);if(e.getRawY()-y>dp(a,90)){if(a instanceof MainActivity&&((MainActivity)a).data.reduceMotion)d.dismiss();else panel.animate().translationY(panel.getHeight()).setDuration(160).withEndAction(d::dismiss).start();}else{panel.animate().translationY(0).setDuration(a instanceof MainActivity&&((MainActivity)a).data.reduceMotion?0:150).start();if(Math.abs(e.getRawY()-y)<dp(a,6))v.performClick();}return true;
      case MotionEvent.ACTION_CANCEL:v.getParent().requestDisallowInterceptTouchEvent(false);panel.animate().translationY(0).alpha(1f).setDuration(a instanceof MainActivity&&((MainActivity)a).data.reduceMotion?0:150).start();return true;
      default:return true;}}});
  }

  static void transparentScriptWindow(android.view.Window w){
    if(w==null)return;
    w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    w.getDecorView().setBackgroundColor(Color.TRANSPARENT);
    w.setFormat(PixelFormat.TRANSLUCENT);
    w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
    w.setDimAmount(0f);
    w.setWindowAnimations(0);
  }
  static class Window {
    final Activity a;final Dialog d;final LinearLayout root,head,body;final ScrollView scroll;final TextView title;final AdaptiveCataloguePane pane;Runnable inlineDismiss;
    Window(Activity a,String heading){this(a,heading,false);}
    Window(Activity a,String heading,boolean sheet){this(a,heading,sheet,620);}
    Window(MainActivity a,String heading,AdaptiveCataloguePane pane,String key){this.a=a;this.pane=pane;d=null;root=column(a);root.setBackground(a.bg(MainActivity.SURFACE,0,16));head=row(a);head.setPadding(dp(a,14),dp(a,7),dp(a,10),dp(a,7));head.setBackground(shape(a,MainActivity.SURFACE,0,0));title=t(a,heading,23,MainActivity.GOLD,true);title.setTypeface(AppTypography.secondary(a,a.data.secondaryFont));title.setMaxLines(2);head.addView(title,new LinearLayout.LayoutParams(0,-2,1));placeIcon(head,iconAction(a,"x","Close detail",pane::clear));root.addView(head);scroll=PanelScrollbars.create(a);scroll.setFillViewport(true);body=column(a);body.setPadding(dp(a,14),dp(a,7),dp(a,14),dp(a,12));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));pane.attach(key,root,()->{if(inlineDismiss!=null)inlineDismiss.run();});}
    boolean showing(){return pane==null?d.isShowing():root.isAttachedToWindow()&&pane.contains(root);}
    void dismiss(){if(pane==null)d.dismiss();else pane.clear();}
    void onDismiss(Runnable action){if(pane==null)d.setOnDismissListener(v->action.run());else inlineDismiss=action;}
    Window(Activity a,String heading,boolean sheet,int maxSheetDp){
      this.a=a;pane=null;d=new Dialog(a,android.R.style.Theme_Material_NoActionBar);root=column(a);root.setBackground(a instanceof MainActivity?((MainActivity)a).gradFelt():new ColorDrawable(MainActivity.BG));
      View handle=dragHandle(a);LinearLayout.LayoutParams handleParams=new LinearLayout.LayoutParams(dp(a,64),shortLandscape(a)?Math.round(12*a.getResources().getDisplayMetrics().density):dp(a,24));handleParams.gravity=Gravity.CENTER_HORIZONTAL;root.addView(handle,handleParams);
      head=row(a);head.setPadding(dp(a,14),shortLandscape(a)?0:dp(a,3),dp(a,14),shortLandscape(a)?0:dp(a,9));head.setBackground(shape(a,MainActivity.SURFACE,0,0));
      LinearLayout text=column(a);
      title=t(a,heading,24,MainActivity.GOLD,true);if(a instanceof MainActivity)title.setTypeface(AppTypography.secondary(a,((MainActivity)a).data.secondaryFont));title.setPadding(0,dp(a,3),0,0);text.addView(title);
      head.addView(text,new LinearLayout.LayoutParams(0,-2,1));View close=iconAction(a,"x","Close",d::dismiss);placeIcon(head,close);root.addView(head);
      scroll=PanelScrollbars.create(a);scroll.setFillViewport(true);body=column(a);body.setPadding(dp(a,16),shortLandscape(a)?dp(a,3):dp(a,14),dp(a,16),dp(a,22));scroll.addView(body);
      root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));d.setContentView(root);transparentScriptWindow(d.getWindow());d.show();WINDOWS.add(this);android.view.Window w=d.getWindow();if(w!=null){transparentScriptWindow(w);w.setLayout(-1,sheet?Math.min(dp(a,maxSheetDp),(int)(a.getResources().getDisplayMetrics().heightPixels*.76f)):-1);if(sheet)w.setGravity(Gravity.BOTTOM);w.setStatusBarColor(MainActivity.BG);w.setNavigationBarColor(MainActivity.BG);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);if(a instanceof MainActivity&&AdaptiveWindow.of((MainActivity)a).widthDp>=600){MainActivity h=(MainActivity)a;h.positionAdaptiveDialog(d,sheet?Math.min(dp(a,maxSheetDp),(int)(AdaptiveWindow.of(h).heightPx*.76f)):AdaptiveWindow.of(h).heightPx);AdaptiveCataloguePane.hint(body,h.adaptiveDialogWidthPx()-dp(a,32));}}
      bindSheetGesture(a,d,root,handle,Build.VERSION.SDK_INT<34);
      if(Build.VERSION.SDK_INT>=34&&w!=null){android.window.OnBackAnimationCallback cb=new android.window.OnBackAnimationCallback(){int direction=1;public void onBackStarted(android.window.BackEvent e){direction=e.getSwipeEdge()==android.window.BackEvent.EDGE_RIGHT?-1:1;root.animate().cancel();root.setTranslationX(0);root.setTranslationY(0);root.setAlpha(1);transparentScriptWindow(w);}
      public void onBackProgressed(android.window.BackEvent e){if(!(a instanceof MainActivity)||!((MainActivity)a).data.reduceMotion){if(sheet)root.setTranslationY(root.getHeight()*e.getProgress());else root.setTranslationX(direction*root.getWidth()*e.getProgress());}}
      public void onBackCancelled(){root.animate().translationX(0).translationY(0).setDuration(a instanceof MainActivity&&((MainActivity)a).data.reduceMotion?0:160).start();}
      public void onBackInvoked(){if(a instanceof MainActivity&&((MainActivity)a).data.reduceMotion)d.dismiss();else {android.view.ViewPropertyAnimator animator=root.animate();if(sheet)animator.translationY(root.getHeight());else animator.translationX(direction*root.getWidth());animator.setDuration(150).withEndAction(d::dismiss).start();}}};root.setTag(cb);w.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY,cb);}
      if(a instanceof MainActivity&&!((MainActivity)a).data.reduceMotion){if(sheet){root.setTranslationY(Math.min(dp(a,maxSheetDp),(int)(a.getResources().getDisplayMetrics().heightPixels*.76f)));root.animate().translationY(0).setDuration(230).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}else{root.setTranslationX(a.getResources().getDisplayMetrics().widthPixels);root.animate().translationX(0).setDuration(190).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}}
    }
  }

}
