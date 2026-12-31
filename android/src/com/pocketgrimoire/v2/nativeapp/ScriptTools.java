package com.pocketgrimoire.v2.nativeapp;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Native Android public-script catalogue and share utilities, no WebView or private game state. */
public final class ScriptTools {
  static final String ORIGIN="https://www.botcscripts.com";
  static final ExecutorService IO=Executors.newFixedThreadPool(2);
  /** Distinguish a known missing network from a public API outage. An unvalidated
   * connected network is not assumed offline (local hotspot/captive portal). */
  static boolean definitelyOffline(Context a){return ScriptCatalogueData.definitelyOffline(a);}
  static final String[] TEAMS={"townsfolk","outsider","minion","demon","traveller","fabled","loric","other"};
  static final String[] LABELS={"Townsfolk","Outsiders","Minions","Demons","Travellers","Fabled","Loric","Other"};
  static int dp(Context a,float x){return a instanceof MainActivity?((MainActivity)a).dp(x):Math.round(x*a.getResources().getDisplayMetrics().density);}
  static int touch(Context a){int physical=Math.max(1,Math.round(48*a.getResources().getDisplayMetrics().density));android.content.res.Configuration c=a.getResources().getConfiguration();return c.screenWidthDp>=600&&c.screenHeightDp<480?physical:Math.max(physical,dp(a,48));}
  static boolean shortLandscape(Context a){android.content.res.Configuration c=a.getResources().getConfiguration();return c.screenWidthDp>=600&&c.screenHeightDp<480;}
  static int space(Context a,float x){return Math.max(1,Math.min(dp(a,x),Math.round(a.getResources().getDisplayMetrics().density*x*1.12f)));}
  static boolean narrowCard(Context a){return a.getResources().getDisplayMetrics().widthPixels/(float)Math.max(1,dp(a,100))*100<420;}
  static int cardLogicalWidth(Context a,int mode){float d=Math.max(.01f,dp(a,100)/100f);int w=Math.round(a.getResources().getDisplayMetrics().widthPixels/d)-28;return Math.max(100,mode==0?(w-7)/2:w);}
  static int logoHeight(Context a){return logoHeight(a,0);}
  static int logoHeight(Context a,int mode){return logoHeightForWidth(mode,cardLogicalWidth(a,mode));}
  static int logoHeightForWidth(int mode,int width){return mode==1?Math.max(60,Math.min(94,Math.round(width*.23f))):mode==2?Math.max(150,Math.min(270,Math.round(width*.79f))):Math.max(92,Math.min(186,width-10));}
  static int footerHeight(Context a){return Math.max(48,(int)Math.ceil(100d*touch(a)/Math.max(1,dp(a,100))));}
  static float concentric(Context a,float outer,float inset){if(a instanceof MainActivity)return ((MainActivity)a).innerRadius(outer,inset);return Math.max(0,outer-inset);}
  static Drawable shape(Context a,int fill,int stroke,int radius){
    if(a instanceof MainActivity&&((MainActivity)a).data!=null)return ((MainActivity)a).bg(fill,stroke,radius);
    GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(a,radius));if(stroke!=0)g.setStroke(dp(a,1),stroke);return g;
  }
  static void press(Activity a,View v){if(a instanceof MainActivity)((MainActivity)a).pressFeedback(v);}
  static void animateSheetIn(Activity a,View v){if(a instanceof MainActivity&&!((MainActivity)a).data.reduceMotion){v.setTranslationY(dp(a,30));v.setAlpha(1);v.animate().translationY(0).setDuration(200).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}}
  static TextView t(Activity a,String text,int size,int color,boolean bold){
    TextView v=new TextView(a);v.setText(text);v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(a,size));v.setTextColor(color);if(a instanceof MainActivity)v.setTypeface(bold?AppTypography.bold(a,((MainActivity)a).data.bodyFont):AppTypography.body(a,((MainActivity)a).data.bodyFont));else if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return v;
  }
  static Button button(Activity a,String text,boolean primary,Runnable fn){
    Button b=new Button(a);b.setText(text);b.setAllCaps(false);b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(a,14));b.setTypeface(a instanceof MainActivity?AppTypography.bold(a,((MainActivity)a).data.bodyFont):Typeface.create("sans-serif-medium",0));
    b.setTextColor(primary?MainActivity.ON_ACCENT:MainActivity.TEXT);b.setMinHeight(touch(a));b.setPadding(dp(a,8),dp(a,7),dp(a,8),dp(a,7));
    b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,primary?MainActivity.GOLD:MainActivity.PANEL,primary?0:MainActivity.LINE,12),null));
    String glyph=IconGlyph.buttonIcon(text);if(glyph!=null)IconGlyph.apply(b,glyph,primary?MainActivity.ON_ACCENT:MainActivity.TEXT,18,true);
    b.setOnClickListener(v->fn.run());press(a,b);return b;
  }
  static View iconAction(Activity a,String icon,String label,Runnable fn){
    TextView v=t(a,"",14,MainActivity.GOLD,false);v.setGravity(Gravity.CENTER);v.setContentDescription(label);v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,MainActivity.PANEL,MainActivity.LINE,12),null));IconGlyph.apply(v,icon,MainActivity.GOLD,22,false);v.setOnClickListener(w->fn.run());v.setFocusable(true);press(a,v);return v;
  }
  static void watchText(EditText field,Runnable changed){field.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){changed.run();}public void afterTextChanged(android.text.Editable e){}});}
  static FrameLayout clearableField(Activity a,EditText field){
    FrameLayout shell=new FrameLayout(a);Drawable old=field.getBackground();field.setBackgroundColor(Color.TRANSPARENT);shell.setBackground(old);int leftPad=field.getPaddingLeft(),topPad=field.getPaddingTop(),rightPad=field.getPaddingRight(),bottomPad=field.getPaddingBottom();
    shell.addView(field,new FrameLayout.LayoutParams(-1,-1));TextView clear=compactText(a,"",13,MainActivity.MUTED,true);clear.setGravity(Gravity.CENTER);IconGlyph.apply(clear,"x",MainActivity.MUTED,20,false);clear.setContentDescription("Clear search");clear.setFocusable(true);clear.setOnClickListener(v->{field.setText("");field.requestFocus();});FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(touch(a),-1,Gravity.END|Gravity.CENTER_VERTICAL);shell.addView(clear,cp);Runnable paint=()->{boolean has=field.length()>0;clear.setVisibility(has?View.VISIBLE:View.GONE);int right=has?touch(a)+dp(a,2):rightPad;if(field.getPaddingRight()!=right)field.setPadding(leftPad,topPad,right,bottomPad);};watchText(field,paint);paint.run();return shell;
  }
  static void placeIcon(LinearLayout row,View v){row.addView(v,new LinearLayout.LayoutParams(touch(row.getContext()),touch(row.getContext())));}
  // Every catalogue slot, including its shimmer, has the exact same measured card bounds.
  static final int CARD_LOGO=92,CARD_TITLE=30,CARD_FOOTER=48,CARD_PAD=7,CARD_GAP=2,CARD_ROW_GAP=8;
  // Preserve two whole lines even with selectable body fonts, while removing excess baseline leading.
  static int cardTitleHeight(Context a){android.text.TextPaint p=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);p.setTextSize(dp(a,13));p.setTypeface(a instanceof MainActivity?AppTypography.bold(a,((MainActivity)a).data.bodyFont):Typeface.create("sans-serif-medium",Typeface.NORMAL));Paint.FontMetricsInt fm=p.getFontMetricsInt();return Math.max(dp(a,CARD_TITLE),2*(fm.descent-fm.ascent)-dp(a,1)+dp(a,1));}
  static int titleHeight(Context a,int mode){return mode==1?Math.max(dp(a,18),cardTitleHeight(a)/2):cardTitleHeight(a);}
  static int cardHeight(Context a){return cardHeight(a,0);}
  static int cardHeight(Context a,int mode){return dp(a,CARD_PAD)*2+dp(a,logoHeight(a,mode))+titleHeight(a,mode)+dp(a,footerHeight(a))+dp(a,CARD_GAP)*2;}
  static TextView compactText(Activity a,String text,int size,int color,boolean bold){
    TextView t=t(a,text,size,color,bold);t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);return t;
  }
  static final class CardShimmer extends ScriptCardSkeleton {
    CardShimmer(Activity a,boolean still){this(a,still,0);}
    CardShimmer(Activity a,boolean still,int mode){super(a,still,mode);}
  }
  static void authorLink(TextView label,String raw,Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save){ScriptDetailController.authorLink(label,raw,a,data,use,save);}
  static final class ScriptCard extends NativeScriptCard {
    ScriptCard(Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse){this(a,data,use,save,refresh,onUse,0);}
    ScriptCard(Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse,int mode){super(a,data,use,save,refresh,onUse,mode);}
  }
  static String cleanNote(String text){return ScriptCatalogueData.cleanNote(text);}
  static JSONArray tagLabels(Object value){return ScriptCatalogueData.tagLabels(value);}
  static String canonicalSource(JSONObject m){return ScriptCatalogueData.canonicalSource(m);}
  static JSONArray catalogueScript(JSONObject item){return ScriptCatalogueData.catalogueScript(item);}
  static String officialEdition(String title){return ScriptCatalogueData.officialEdition(title);}
  static JSONArray officialScript(GrimoireData data,String edition){return ScriptCatalogueData.officialScript(data,edition);}
  static boolean sameOfficial(GrimoireData data,JSONArray script,String edition){return ScriptCatalogueData.sameOfficial(data,script,edition);}
  static boolean officialSaved(GrimoireData data,String edition){return ScriptCatalogueData.officialSaved(data,edition);}
  static void setOfficialSaved(GrimoireData data,String edition,boolean saved){ScriptCatalogueData.setOfficialSaved(data,edition,saved);}
  static boolean saved(GrimoireData data,JSONArray script){return ScriptCatalogueData.saved(data,script);}
  static void unsave(GrimoireData data,JSONArray script){ScriptCatalogueData.unsave(data,script);}
  static void styleSave(TextView v,boolean state){ScriptCatalogueData.styleSave(v,state);}
  static View saveIcon(Activity a,GrimoireData data,JSONArray script,Consumer<JSONArray> save,Runnable after){return ScriptCatalogueData.saveIcon(a,data,script,save,after);}
  static JSONObject localItem(GrimoireData data,JSONArray script){return ScriptCatalogueData.localItem(data,script);}
  static String inferType(GrimoireData data,JSONArray script){return ScriptCatalogueData.inferType(data,script);}

  static Bitmap roleArt(Activity a,RoleLine r){boolean evil=r.team.equals("demon")||r.team.equals("minion");for(String suffix:new String[]{evil?"_e.webp":"_g.webp",evil?"_g.webp":"_e.webp",".webp",".png"})try(InputStream in=a.getAssets().open("characters/"+r.id+suffix)){Bitmap b=BitmapFactory.decodeStream(in);if(b!=null)return b;}catch(Exception ignored){}return null;}
  static Bitmap sampledRoleArt(Activity a,RoleLine role,int width,int height){boolean evil=role.team.equals("demon")||role.team.equals("minion");if(a instanceof MainActivity&&((MainActivity)a).data!=null)return ((MainActivity)a).data.scriptRoleArtAt(role.id,evil,width,height,role.raw);Bitmap original=roleArt(a,role);Bitmap sampled=RoleArtSampler.fit(original,width,height,true);if(original!=null&&original!=sampled&&!original.isRecycled())original.recycle();return sampled;}
  static View detailRole(Activity a,RoleLine role){LinearLayout row=row(a);row.setGravity(Gravity.TOP);ImageView icon=new ImageView(a);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setImageBitmap(sampledRoleArt(a,role,dp(a,48),dp(a,52)));if(icon.getDrawable()==null&&a instanceof MainActivity host)RoleArtwork.bind(icon,host.data,role.raw);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(icon,new LinearLayout.LayoutParams(dp(a,48),dp(a,52)));LinearLayout text=column(a);text.setPadding(dp(a,5),0,dp(a,2),0);boolean light=Color.red(MainActivity.BG)>160;int color=role.team.equals("minion")||role.team.equals("demon")?(light?0xff972b35:0xffef9da4):(light?0xff245b85:0xffa7caff);add(text,t(a,role.name,13,color,true),0);add(text,t(a,role.ability,12,MainActivity.TEXT,false),2);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));if(a instanceof MainActivity){MainActivity h=(MainActivity)a;row.setFocusable(true);row.setClickable(true);row.setContentDescription("Read "+role.name+" character");row.setOnClickListener(v->CharacterPanel.show(h,publicRole(h.data,role),null,null));}return row;}
  static LinearLayout column(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;}
  static LinearLayout row(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
  /** Compact semantic section marker shared by the catalogue and creator.
   * A single label/icon and quiet trailing rule separate groups without boxing
   * every paragraph. Native text remains accessible at every theme/scale. */
  static final class SectionHeading extends LinearLayout {
    final Activity activity;final TextView label,count;final View rule;
    SectionHeading(Activity a){super(a);activity=a;setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);label=t(a,"",15,MainActivity.GOLD,true);label.setMaxLines(2);label.setIncludeFontPadding(false);if(Build.VERSION.SDK_INT>=28)label.setAccessibilityHeading(true);addView(label,new LinearLayout.LayoutParams(-2,-2));rule=new View(a);rule.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,Math.max(1,dp(a,1)),1);rp.leftMargin=dp(a,8);rp.rightMargin=dp(a,6);addView(rule,rp);count=compactText(a,"",12,MainActivity.MUTED,false);count.setGravity(Gravity.CENTER_VERTICAL);addView(count,new LinearLayout.LayoutParams(-2,-2));}
    void bind(String title,String glyph,String trailing,int color){label.setText(title);label.setTextColor(color);label.setCompoundDrawables(null,null,null,null);if(glyph!=null&&!glyph.isEmpty())IconGlyph.apply(label,glyph,color,18,true);label.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);label.setContentDescription(title);rule.setBackgroundColor(MainActivity.LINE);count.setText(trailing==null?"":trailing);count.setVisibility(trailing==null||trailing.isEmpty()?View.GONE:View.VISIBLE);}
  }
  static SectionHeading sectionHeading(Activity a,String label,String glyph,String trailing,int color){SectionHeading view=new SectionHeading(a);view.bind(label,glyph,trailing,color);return view;}
  static View sectionRule(Activity a){View v=new View(a);v.setBackgroundColor(MainActivity.LINE);v.setLayoutParams(new LinearLayout.LayoutParams(-1,Math.max(1,dp(a,1))));v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;}

  static void add(LinearLayout l,View v,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(l.getContext(),margin);l.addView(v,p);}
  static void pair(LinearLayout r,View left,View right){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.rightMargin=dp(r.getContext(),7);r.addView(left,p);r.addView(right,new LinearLayout.LayoutParams(0,-2,1));}
  static EditText field(Activity a,String hint){EditText e=new EditText(a);e.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(a,15));if(a instanceof MainActivity)e.setTypeface(AppTypography.body(a,((MainActivity)a).data.bodyFont));e.setSingleLine(true);e.setHint(hint);e.setHintTextColor(MainActivity.MUTED);e.setTextColor(MainActivity.TEXT);e.setPadding(dp(a,13),dp(a,10),dp(a,13),dp(a,10));e.setMinHeight(touch(a));e.setBackground(shape(a,MainActivity.PANEL,MainActivity.LINE,12));return e;}
  static void restyle(Activity a,Button b,boolean selected){b.setTextColor(selected?MainActivity.ON_ACCENT:MainActivity.TEXT);b.setSelected(selected);b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,selected?MainActivity.GOLD:MainActivity.PANEL,selected?0:MainActivity.LINE,12),null));}
  static View dragHandle(Activity a){FrameLayout target=new FrameLayout(a);View mark=new View(a);mark.setBackground(shape(a,MainActivity.GOLD,0,4));target.addView(mark,new FrameLayout.LayoutParams(dp(a,36),dp(a,4),Gravity.CENTER));return target;}
  static void bindSheetGesture(Activity a,Dialog d,View panel,View handle){bindSheetGesture(a,d,panel,handle,true);}
  static void bindSheetGesture(Activity a,Dialog d,View panel,View handle,boolean registerBack){ScriptWindows.bindGesture(a,d,panel,handle,registerBack);}
  /** A native custom selection sheet, with custom rows. */
  static final class Choice {
    final Activity a;final String caption;final String[] vals;final Button view;int index;
    Choice(Activity a,String caption,String... vals){this.a=a;this.caption=caption;this.vals=vals;view=button(a,"",false,this::open);refresh();}
    void refresh(){view.setText(vals[index]);IconGlyph.apply(view,vals.length<=3?"refresh-cw":"chevron-down",MainActivity.TEXT,16,true);view.setContentDescription(caption+": "+vals[index]+(vals.length<=3?", tap to cycle":""));}
    int getSelectedItemPosition(){return index;}
    void open(){if(vals.length<=3){index=ExpressiveChoices.next(index,vals.length);refresh();}else ExpressiveChoices.chooseFloating(a,view,caption,vals,null,index,i->{index=i;refresh();});
    }
  }
  static final class Toggle {
    final Activity a;final String text;final View view;boolean state;final MainActivity.NativeToggle custom;final Switch platform;
    Toggle(Activity a,String text){this.a=a;this.text=text;if(a instanceof MainActivity){MainActivity h=(MainActivity)a;custom=h.new NativeToggle(h,text,false,checked->{state=checked;});platform=null;view=custom;}else{custom=null;platform=new Switch(a);platform.setMinHeight(touch(a));platform.setTextColor(MainActivity.TEXT);platform.setPadding(space(a,12),0,space(a,12),0);platform.setBackground(shape(a,MainActivity.PANEL,MainActivity.LINE,12));platform.setOnCheckedChangeListener((v,checked)->state=checked);view=platform;}refresh();}
    void refresh(){if(custom!=null){custom.checked=state;custom.track.animateTo(state);custom.setContentDescription(text+(state?", enabled":", disabled"));custom.invalidate();}else{platform.setText(text);platform.setChecked(state);platform.setContentDescription(text+(state?", enabled":", disabled"));}}
    void viewAlphaPulse(){view.setAlpha(.86f);view.animate().alpha(1).setDuration(145).start();}
    boolean isChecked(){return state;}
  }

  static String enc(String s){try{return URLEncoder.encode(s,"UTF-8");}catch(Exception e){return "";}}
  static String get(EditText v){return v.getText().toString().trim();}
  static void toast(Activity a,String s){if(a instanceof MainActivity)((MainActivity)a).toast(s);else Toast.makeText(a,s,Toast.LENGTH_SHORT).show();}
  static void open(Activity a,String url){try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){toast(a,"No browser is available.");}}
  static void dismissWindowsForNavigation(Activity a){ScriptWindows.dismissForNavigation(a);}
  static float detailLogicalWidth(Activity a){
    float scale=a instanceof MainActivity?((MainActivity)a).uiScale():1f;
    return a.getResources().getDisplayMetrics().widthPixels/Math.max(.01f,a.getResources().getDisplayMetrics().density*scale);
  }
  static void transparentScriptWindow(android.view.Window w){ScriptWindows.transparent(w);}
  /** Java facade retains platform-typed fields for existing Kotlin/Java consumers. */
  static class Window {
    final Activity a;final Dialog d;final LinearLayout root,head,body;final ScrollView scroll;final TextView title;final AdaptiveCataloguePane pane;
    private final ScriptWindowShell shell;
    Window(Activity a,String heading){this(a,heading,false);}
    Window(Activity a,String heading,boolean sheet){this(a,heading,sheet,620);}
    Window(Activity a,String heading,boolean sheet,int maxSheetDp){this(a,heading,sheet,maxSheetDp,null,null);}
    Window(MainActivity a,String heading,AdaptiveCataloguePane pane,String key){this(a,heading,false,620,pane,key);}
    private Window(Activity a,String heading,boolean sheet,int maxSheetDp,AdaptiveCataloguePane pane,String key){
      this.a=a;this.pane=pane;shell=new ScriptWindowShell(a,heading,sheet,maxSheetDp,pane,key);
      d=shell.dialog;root=shell.rootLayout;head=shell.headerLayout;body=shell.bodyLayout;scroll=shell.scrollView;title=shell.titleView;
    }
    boolean showing(){return shell.showing();}
    void dismiss(){shell.dismiss();}
    void onDismiss(Runnable action){shell.onDismiss(action);}
  }
  public static void explore(Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save){
    new Explorer(a,data,use,save,null,null).start();
  }
  /** Actual Scripts tab content. The parent home surface retains the bottom navigation. */
  public static void exploreInline(Activity a,GrimoireData data,LinearLayout host,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable importAction){
    AdaptiveCataloguePane pane=a instanceof MainActivity?AdaptiveCataloguePane.mount((MainActivity)a,host,"scripts:discover","Script reference"):null;new Explorer(a,data,use,save,pane==null?host:pane.list,importAction).start();
  }
  /** Session-only catalogue cache: public JSON data, never a View or Activity. */
  static final class CataloguePage extends NativeCataloguePage {
    CataloguePage(String key,int page,int count,String previous,String next,List<String> prefix,long storedAt){super(key,page,count,previous,next,prefix,storedAt);}
  }
  static final class CatalogueCache extends NativeCatalogueCache {
    static int capacity(int viewport,int rowHeight){return NativeCatalogueCache.Companion.capacity(viewport,rowHeight);}
  }
  static final CatalogueCache CATALOGUE_CACHE=new CatalogueCache();
  static final class ExplorerState extends NativeExplorerState {
    ExplorerState(String search,String author,String include,String exclude,boolean mono,boolean homebrew,int type,int sort,String query,String url,int page,int scroll){super(search,author,include,exclude,mono,homebrew,type,sort,query,url,page,scroll);}
  }
  // Keep the last committed controls/page when leaving and returning to the native Scripts tab.
  static ExplorerState recentInlineExplorer;
  static void saveAdaptiveState(MainActivity a,Bundle out){SavedScriptsController.saveAdaptiveState(a,out);}
  static void restoreAdaptiveState(MainActivity a,Bundle in){SavedScriptsController.restoreAdaptiveState(a,in);}

  interface CatalogueLoader { JSONObject load(String url)throws Exception; }
  static final class Explorer extends NativeCatalogueExplorer {
    Explorer(Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save,LinearLayout host,Runnable importAction){this(a,data,use,save,host,importAction,null);}
    Explorer(Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save,LinearLayout host,Runnable importAction,CatalogueLoader loader){super(a,data,use,save,host,importAction,loader);}
    static int pagesFor(int count){return NativeCatalogueExplorer.Companion.pagesFor(count);}
    static int[] numberedPages(int page,int total,int capacity){return NativeCatalogueExplorer.Companion.numberedPages(page,total,capacity);}
  }
  static View catalogueLogo(Activity a,String title,String edition){String identity=edition==null||edition.isEmpty()?title:ScriptIdentity.officialTitle(edition);return ScriptIdentity.logoForTheme(a,identity,Color.red(MainActivity.BG)>160);}
  static View scriptLogo(Activity a,String title,String edition){String identity=edition==null||edition.isEmpty()?title:ScriptIdentity.officialTitle(edition);return ScriptIdentity.logo(a,identity);}
  /** Give the title artwork the full useful width and its natural proportions. */
  static int detailHeroHeight(Activity a,View logo,LinearLayout body){
    int width=Math.max(1,a.getResources().getDisplayMetrics().widthPixels-body.getPaddingLeft()-body.getPaddingRight());
    int height=Math.round(width*.78f);
    if(logo instanceof ImageView){
      Drawable art=((ImageView)logo).getDrawable();
      if(art!=null&&art.getIntrinsicWidth()>0&&art.getIntrinsicHeight()>0)
        height=Math.round(width*(art.getIntrinsicHeight()/(float)art.getIntrinsicWidth()));
    }
    int floor=dp(a,160),ceiling=Math.min(dp(a,300),Math.round(a.getResources().getDisplayMetrics().heightPixels*.34f));
    return Math.max(1,Math.min(Math.max(floor,height),Math.max(dp(a,128),ceiling)));
  }
  /** Notes are secondary to the character reference, with a measured compact preview. */
  /** Pure native measured wrapping, read-only tags. Every tag remains full text. */
  static final class TagWrap extends NativeTagWrap {TagWrap(Activity a){super(a);}}
  static final class DescriptionBlock extends NativeDescriptionBlock {DescriptionBlock(Activity a){super(a);}}
  static final class SheetPageView extends NativeSheetPageView {SheetPageView(Activity a,boolean interactive){super(a,interactive);}}
  static final class SheetViewer extends NativeSheetViewer {SheetViewer(Activity a,boolean interactive){super(a,interactive);}}
  static void openSheetZoom(Activity a,List<Picture> pages,int page){if(pages.isEmpty())return;Window w=new Window(a,"Script preview");w.root.removeView(w.scroll);SheetViewer viewer=new SheetViewer(a,true);w.root.addView(viewer,new LinearLayout.LayoutParams(-1,0,1));viewer.setPages(pages,page,true);}
  /** Same native viewer used by setup, Glossary and script reference. */
  static void renderViewerRoles(MainActivity h,LinearLayout parent,List<RoleLine> lines,CharacterViewer viewer){ScriptDetailController.renderViewerRoles(h,parent,lines,viewer);}
  static void showCharacterReference(Activity a,List<RoleLine> lines){ScriptDetailController.showCharacterReference(a,lines);}
  static final class RosterOverview extends NativeRosterOverview {
    RosterOverview(Activity a,List<RoleLine> lines,int initialCap){this(a,lines,initialCap,true);}
    RosterOverview(Activity a,List<RoleLine> lines,int initialCap,boolean abilities){super(a,lines,initialCap,abilities);}
  }
  static View overviewRole(Activity a,RoleLine role){return overviewRole(a,role,true);}
  static View overviewRole(Activity a,RoleLine role,boolean abilities){return ScriptDetailController.overviewRole(a,role,abilities);}
  static void catalogueDetail(View source,Activity a,GrimoireData data,JSONObject item,JSONArray result,String edition,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse){AdaptiveCataloguePane pane=AdaptiveCataloguePane.of(source);detail(a,data,item,result,edition,use,save,refresh,onUse,pane);}
  static void detail(Activity a,GrimoireData data,JSONObject item,JSONArray result,String edition,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse){detail(a,data,item,result,edition,use,save,refresh,onUse,null);}
  static void detail(Activity a,GrimoireData data,JSONObject item,JSONArray result,String edition,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse,AdaptiveCataloguePane pane){detail(a,data,item,result,edition,use,save,refresh,onUse,pane,GrimoireData.scriptIdentity(result));}
  static void detail(Activity a,GrimoireData data,JSONObject item,JSONArray result,String edition,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse,AdaptiveCataloguePane pane,String paneKey){ScriptDetailController.detail(a,data,item,result,edition,use,save,refresh,onUse,pane,paneKey);}
  static void showComments(Activity a,String source,String version,BotcPublicDetails cached,JSONArray inline){ScriptDetailController.showComments(a,source,version,cached,inline);}
  // Text and actions are local. Only the artwork should wait for a bitmap.
  static final class SavedCatalogueRow extends LinearLayout {
    boolean inlineList;
    SavedCatalogueRow(Activity a){super(a);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);}
  }
  public static void savedInline(Activity a,GrimoireData data,LinearLayout host,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable manage){SavedScriptsController.render(a,data,host,use,save,manage);}
  /** Native Kotlin exporter/controller delegates; keep existing call sites stable. */
  static void openSetupSheet(MainActivity a,GrimoireData data,JSONArray script){ScriptExportController.openSetupSheet(a,data,script);}
  static void openPdfPreview(Activity a,GrimoireData data,JSONArray source,PdfExportOptions.Selection options){ScriptExportController.openPdfPreview(a,data,source,options);}
  static void openPdfPreview(Activity a,GrimoireData data,JSONArray source,PdfExportOptions.Selection options,String caption){ScriptExportController.openPdfPreview(a,data,source,options,caption);}
  static void openScript(Activity a,GrimoireData data,JSONArray script){ScriptExportController.openScript(a,data,script);}
  static void showPdfFallback(Activity a,Window view,Uri uri,byte[] bytes,String filename){ScriptExportController.showPdfFallback(a,view,uri,bytes,filename);}
  static final Set<String> META_KEYS=ScriptExportCodec.META_KEYS,ROLE_KEYS=ScriptExportCodec.ROLE_KEYS;
  static JSONObject meta(JSONArray arr){return ScriptExportCodec.meta(arr);}
  static JSONArray prependMeta(JSONArray arr,JSONObject m){return ScriptExportCodec.prependMeta(arr,m);}
  static JSONArray cleanStrings(JSONArray a){return ScriptExportCodec.cleanStrings(a);}
  static Object cleanField(String k,Object v,boolean isMeta){return ScriptExportCodec.cleanField(k,v,isMeta);}
  public static JSONArray publicOnly(JSONArray source){return ScriptExportCodec.publicOnly(source);}
  static JSONArray exportScript(JSONArray source){return ScriptExportCodec.exportScript(source);}
  static String safe(String name){return ScriptExportCodec.safe(name);}
  public static void share(Activity a,GrimoireData data,JSONArray source){ScriptExportController.share(a,data,source);}
  public static void qr(MainActivity h,GrimoireData data,JSONArray source){ScriptExportController.qr(h,data,source,false);}
  public static void qrFromSetup(MainActivity h,GrimoireData data,JSONArray source){ScriptExportController.qr(h,data,source,true);}
  public static void exportGame(MainActivity h,GrimoireData data){ScriptExportController.exportGame(h,data);}
  static JSONObject grimExport(GrimoireData data){return ScriptExportCodec.grimExport(data);}
  static final class RoleLine{final String id,name,team,ability;final JSONObject raw;RoleLine(String id,String n,String t,String a){this(id,n,t,a,new JSONObject());}RoleLine(String id,String n,String t,String a,JSONObject raw){this.id=id;name=n;team=t;ability=a;this.raw=GrimoireData.cloneObj(raw);}}
  static GrimoireData.Role publicRole(GrimoireData data,RoleLine line){return ScriptExportCodec.publicRole(data,line);}
  static List<RoleLine> roleLines(GrimoireData data,JSONArray script){return ScriptExportCodec.roleLines(data,script);}
  static byte[] pdfDocument(Activity a,List<RoleLine> roles,JSONObject meta)throws IOException{return ScriptExportController.pdfDocument(a,roles,meta);}
  static byte[] pdfDocument(Activity a,List<RoleLine> roles,JSONObject meta,String theme,String style)throws IOException{return ScriptExportController.pdfDocument(a,roles,meta,theme,style);}
  static byte[] pdfDocument(Activity a,List<RoleLine> roles,JSONObject meta,String theme,String style,boolean print)throws IOException{return ScriptExportController.pdfDocument(a,roles,meta,theme,style,print);}
}
