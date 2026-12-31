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
  static boolean definitelyOffline(Context a){try{android.net.ConnectivityManager cm=(android.net.ConnectivityManager)a.getSystemService(Context.CONNECTIVITY_SERVICE);if(cm==null)return false;android.net.Network n=cm.getActiveNetwork();if(n==null)return true;android.net.NetworkCapabilities cap=cm.getNetworkCapabilities(n);return cap!=null&&!cap.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);}catch(RuntimeException e){return false;}}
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
  static final class CardShimmer extends View {
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final Rect visible=new Rect();final boolean still;final int mode;final RectF rect=new RectF();int plannedLogoHeight;
    CardShimmer(Activity a,boolean still){this(a,still,0);}
    CardShimmer(Activity a,boolean still,int mode){super(a);this.still=still;this.mode=mode;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);setClickable(false);}
    void block(Canvas c,float l,float t,float r,float b,float radius,Shader highlight){if(r<=l||b<=t)return;if(getContext() instanceof MainActivity){MainActivity owner=(MainActivity)getContext();float density=getResources().getDisplayMetrics().density;radius=owner.corner(radius/Math.max(.01f,density))*density;}rect.set(l,t,r,b);paint.setShader(null);paint.setColor(MainActivity.LINE);c.drawRoundRect(rect,radius,radius,paint);if(highlight!=null){paint.setShader(highlight);c.drawRoundRect(rect,radius,radius,paint);paint.setShader(null);}}
    @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),p=dp(getContext(),CARD_PAD),g=dp(getContext(),CARD_GAP),logo=dp(getContext(),plannedLogoHeight>0?plannedLogoHeight:logoHeight(getContext(),mode)),title=titleHeight(getContext(),mode),foot=dp(getContext(),footerHeight(getContext())),x=((android.os.SystemClock.uptimeMillis()%1300)/1300f)*(w*2)-w;int rad=dp(getContext(),4);Shader h=still?null:new LinearGradient(x,0,x+w*.65f,0,new int[]{0x00ffffff,0x2affffff,0x00ffffff},null,Shader.TileMode.CLAMP);
      block(c,p,p,w-p,p+logo,dp(getContext(),concentric(getContext(),16,CARD_PAD)),h);float y=p+logo+g;
      block(c,p,y+dp(getContext(),2),w-p-dp(getContext(),10),y+Math.min(title-dp(getContext(),2),dp(getContext(),14)),rad,h);
      if(mode!=1)block(c,p,y+dp(getContext(),17),Math.max(p+dp(getContext(),6),w-p-dp(getContext(),24)),y+title-dp(getContext(),2),rad,h);
      y+=title+g;float save=dp(getContext(),48),gap=space(getContext(),4),statsRight=Math.max(p+dp(getContext(),6),w-p-save-gap);
      if(mode==0){block(c,p,y+dp(getContext(),4),statsRight,y+dp(getContext(),14),rad,h);
      block(c,p,y+dp(getContext(),18),Math.max(p+dp(getContext(),6),statsRight-dp(getContext(),6)),y+dp(getContext(),28),rad,h);
      block(c,p,y+dp(getContext(),32),Math.max(p+dp(getContext(),6),statsRight-dp(getContext(),12)),y+dp(getContext(),42),rad,h);}
      else{block(c,p,y+dp(getContext(),2),Math.max(p+dp(getContext(),8),statsRight-dp(getContext(),45)),y+dp(getContext(),12),rad,h);
      block(c,p,y+dp(getContext(),15),Math.max(p+dp(getContext(),8),statsRight-dp(getContext(),56)),y+dp(getContext(),25),rad,h);
      block(c,statsRight-dp(getContext(),38),y+dp(getContext(),15),statsRight,y+dp(getContext(),25),rad,h);}
      block(c,w-p-save/2-dp(getContext(),9),y+foot/2-dp(getContext(),11),w-p-save/2+dp(getContext(),9),y+foot/2+dp(getContext(),11),dp(getContext(),3),h);
      if(!still&&isAttachedToWindow()&&isShown()&&getAlpha()>.01f&&getLocalVisibleRect(visible))postInvalidateOnAnimation();
    }
  }
  static void authorLink(TextView label,String raw,Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save){
    String name=raw.trim();
    boolean enabled=!name.isEmpty()&&!"Unknown author".equalsIgnoreCase(name);
    label.setOnClickListener(enabled?v->{
      Explorer page=new Explorer(a,data,use,save,null,null);
      page.authorPage=name;
      page.start();
    }:null);
    label.setClickable(enabled);label.setFocusable(enabled);
    label.setContentDescription(enabled?"Scripts by "+name:null);
    label.setTextColor(enabled?MainActivity.GOLD:MainActivity.MUTED);
  }
  static final class ScriptCard extends FrameLayout {
    final Activity a;final GrimoireData data;final int mode;final Consumer<JSONArray> use,save;final Runnable refresh,onUse;
    LinearLayout content,titleRow,footer,stats;FrameLayout logoBox;TextView heading,by,details,likes;
    final CardShimmer shimmer;FrameLayout bookmarkBox;boolean bound=false,revealed=false,interactive=false;String boundJson="",fullTitle="";
    AsyncCatalogueLogo raster;Runnable rowReady;private long bindTicket;int plannedLogoHeight;
    ScriptCard(Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse){this(a,data,use,save,refresh,onUse,0);}
    ScriptCard(Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse,int mode){super(a);this.a=a;this.data=data;this.mode=mode;this.use=use;this.save=save;this.refresh=refresh;this.onUse=onUse;
      setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,MainActivity.SURFACE,MainActivity.LINE,16),null));setClipChildren(true);setFocusable(false);setClickable(false);
      shimmer=new CardShimmer(a,data.reduceMotion,mode);addView(shimmer,new FrameLayout.LayoutParams(-1,-1));
    }
    /** Placeholders reserve identical native bounds; build heavy text/button descendants only when binding. */
    private void ensureContent(){if(content!=null)return;
      content=column(a);int pad=dp(a,CARD_PAD);content.setPadding(pad,pad,pad,pad);addView(content,0,new FrameLayout.LayoutParams(-1,-1));
      logoBox=new FrameLayout(a);content.addView(logoBox,new LinearLayout.LayoutParams(-1,dp(a,plannedLogoHeight>0?plannedLogoHeight:logoHeight(a,mode))));logoBox.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
      titleRow=row(a);titleRow.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(-1,titleHeight(a,mode));titleParams.topMargin=dp(a,CARD_GAP);content.addView(titleRow,titleParams);
      heading=compactText(a,"",13,MainActivity.TEXT,true);heading.setSingleLine(false);heading.setMaxLines(mode==1?1:2);heading.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);heading.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);heading.setGravity((mode==1?Gravity.CENTER_VERTICAL:Gravity.BOTTOM)|Gravity.START);heading.setLineSpacing(-dp(a,1),1f);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
      titleRow.addView(heading,new LinearLayout.LayoutParams(0,-1,1));heading.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->fitHeading());
      likes=compactText(a,"",10,MainActivity.MUTED,false);likes.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);likes.setCompoundDrawablePadding(dp(a,3));
      footer=row(a);footer.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,dp(a,footerHeight(a)));fp.topMargin=dp(a,CARD_GAP);content.addView(footer,fp);
      stats=column(a);stats.setGravity(mode==0?Gravity.CENTER_VERTICAL:Gravity.TOP);stats.setPadding(0,mode==0?0:dp(a,1),0,0);by=compactText(a,"",11,MainActivity.MUTED,false);by.setSingleLine(false);by.setLineSpacing(-dp(a,.65f),1f);by.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);by.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);details=compactText(a,"",10,MainActivity.MUTED,false);
      Paint.FontMetricsInt af=by.getPaint().getFontMetricsInt(),df=details.getPaint().getFontMetricsInt();by.setSingleLine(true);by.setMaxLines(1);
      stats.addView(by,new LinearLayout.LayoutParams(-1,-2));LinearLayout.LayoutParams detailParams=new LinearLayout.LayoutParams(-1,-2);detailParams.topMargin=dp(a,1);if(mode==0){stats.addView(details,detailParams);stats.addView(likes,new LinearLayout.LayoutParams(-1,-2));}
      else{LinearLayout metrics=row(a);metrics.setGravity(Gravity.CENTER_VERTICAL);metrics.addView(details,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.leftMargin=space(a,6);metrics.addView(likes,lp);stats.addView(metrics,detailParams);}footer.addView(stats,new LinearLayout.LayoutParams(0,-1,1));
      bookmarkBox=new FrameLayout(a);LinearLayout.LayoutParams bookmarkParams=new LinearLayout.LayoutParams(touch(a),touch(a));bookmarkParams.leftMargin=space(a,4);footer.addView(bookmarkBox,bookmarkParams);
      content.setVisibility(View.INVISIBLE);content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
      setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
    }
    int titleLines(String text,int width){return android.text.StaticLayout.Builder.obtain(text,0,text.length(),heading.getPaint(),Math.max(1,width)).setIncludePad(false).setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE).setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE).build().getLineCount();}
    void fitHeading(){if(mode==1){if(!heading.getText().toString().equals(fullTitle))heading.setText(fullTitle);return;}int width=heading.getWidth()-heading.getPaddingLeft()-heading.getPaddingRight();if(width<=0||fullTitle.isEmpty())return;String candidate=fullTitle;if(titleLines(candidate,width)>(mode==1?1:2)){
      // Truncate only between whole words; the hero and accessibility label retain the complete title.
      while(titleLines(candidate+"…",width)>(mode==1?1:2)){int cut=candidate.lastIndexOf(' ');if(cut<=0){candidate=fullTitle;break;}candidate=candidate.substring(0,cut).trim();}
      candidate=candidate.equals(fullTitle)?fullTitle:candidate+"…";
    }if(!heading.getText().toString().equals(candidate))heading.setText(candidate);}
    String compactLikes(int score){if(score<1000)return String.valueOf(score);if(score<10000)return String.format(Locale.ROOT,"%.1fk",score/1000f);if(score<1000000)return Math.round(score/1000f)+"k";return String.format(Locale.ROOT,"%.1fM",score/1000000f);}
    void prepare(JSONObject item){prepare(item,false);}
    void prepare(JSONObject item,boolean force){if(!bound||(!force&&boundJson.equals(item.toString())))return;
      ++bindTicket;bound=false;revealed=false;interactive=false;boundJson="";raster=null;
      if(content!=null){content.animate().cancel();content.setAlpha(0);content.setScaleX(1);content.setScaleY(1);content.setVisibility(View.INVISIBLE);content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);logoBox.removeAllViews();}
      shimmer.animate().cancel();shimmer.setAlpha(1);shimmer.setVisibility(View.VISIBLE);setClickable(false);setFocusable(false);setContentDescription(null);setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
    }
    boolean complete(){return bound&&raster!=null&&raster.isReady();}
    void suspendReveal(){if(!bound||content==null)return;revealed=false;interactive=false;content.animate().cancel();content.setAlpha(0);content.setScaleX(1);content.setScaleY(1);content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);shimmer.animate().cancel();shimmer.setAlpha(1);shimmer.setVisibility(View.VISIBLE);setFocusable(false);setClickable(false);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);}
    @Override protected void onDetachedFromWindow(){suspendReveal();super.onDetachedFromWindow();}
    @Override public boolean onInterceptTouchEvent(MotionEvent event){return !interactive||super.onInterceptTouchEvent(event);}
    void reveal(long delay,boolean animate){
      if(revealed||!complete())return;revealed=true;long ticket=bindTicket;content.animate().cancel();shimmer.animate().cancel();
      Runnable enable=()->{if(ticket!=bindTicket||!bound||!revealed)return;shimmer.setVisibility(View.GONE);shimmer.setAlpha(0);content.setAlpha(1);content.setScaleX(1);content.setScaleY(1);content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);interactive=true;setFocusable(true);setClickable(true);};
      if(!animate||data.reduceMotion||!android.animation.ValueAnimator.areAnimatorsEnabled()){enable.run();return;}
      // One complete row appears as a unit. Metadata and logo never fade separately.
      content.setPivotX(getWidth()/2f);content.setPivotY(getHeight()/2f);content.setAlpha(0);content.setScaleX(.965f);content.setScaleY(.965f);
      shimmer.animate().alpha(0).setStartDelay(delay).setDuration(160).start();
      content.animate().alpha(1).scaleX(1).scaleY(1).setStartDelay(delay).setDuration(220).setInterpolator(new android.view.animation.PathInterpolator(.2f,0,.1f,1)).withEndAction(enable).start();
    }
    void bind(JSONObject item,int rowIndex,boolean animate){
      ensureContent();final long ticket=++bindTicket;revealed=false;interactive=false;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);boundJson=item.toString();JSONArray script=catalogueScript(item);String title=script==null?item.optString("name","Untitled"):meta(script).optString("name","Untitled");String edition=officialEdition(title),official=sameOfficial(data,script,edition)?edition:"";
      logoBox.removeAllViews();String logoTitle=mode==1?title:official.isEmpty()?title:ScriptIdentity.officialTitle(official);raster=new AsyncCatalogueLogo(a,logoTitle,mode==1,Color.red(MainActivity.BG)>160,data.reduceMotion,rowIndex);raster.setVisibilityAnchor(this);logoBox.addView(raster,new FrameLayout.LayoutParams(-1,-1));fullTitle=title.replaceAll("\\s+"," ").trim();heading.setText(fullTitle);heading.post(this::fitHeading);
      String author=item.optString("author",script==null?"Unknown author":meta(script).optString("author","Unknown author"));if(author.trim().isEmpty())author=official.isEmpty()?"Unknown author":"The Pandemonium Institute";by.setText(author);authorLink(by,author,a,data,use,save);
      String type=item.optString("script_type"),version=item.optString("version");if(type.isEmpty()&&script!=null)type=inferType(data,script);if(mode==0&&type.equalsIgnoreCase("Teensyville")&&cardLogicalWidth(a,mode)<175)type="Teensy";details.setText(type+(version.isEmpty()?"":" · v"+version));
      likes.setVisibility(item.has("score")?View.VISIBLE:View.GONE);if(item.has("score")){likes.setText(compactLikes(item.optInt("score")));likes.setContentDescription(item.optInt("score")+" likes");likes.setCompoundDrawables(IconGlyph.drawable(a,"material:favorite",MainActivity.MUTED,11),null,null,null);likes.setMaxLines(1);}
      bookmarkBox.removeAllViews();View bookmark=saveIcon(a,data,script,save,refresh);bookmark.setBackground(new RippleDrawable(ColorStateList.valueOf(0x227f7f7f),null,shape(a,Color.WHITE,0,Math.round(concentric(a,16,CARD_PAD)))));bookmarkBox.addView(bookmark,new FrameLayout.LayoutParams(-1,-1));setContentDescription("Open "+title+", by "+author);setOnClickListener(v->{if(script==null){toast(a,"This script has no JSON content.");return;}catalogueDetail(this,a,data,item,script,official,use,save,refresh,onUse);});if(script!=null){AdaptiveCataloguePane pane=AdaptiveCataloguePane.of(this);if(pane!=null){String key=GrimoireData.scriptIdentity(script);pane.register(key,this);pane.restore(key,()->catalogueDetail(this,a,data,item,script,official,use,save,refresh,onUse));}else if(a instanceof MainActivity&&"home".equals(((MainActivity)a).screen)&&((MainActivity)a).currentHomeTab==1&&!((MainActivity)a).scriptsSaved){MainActivity h=(MainActivity)a;String key=GrimoireData.scriptIdentity(script);AdaptiveCataloguePane.restoreCompact(h,this,"scripts:discover",key,()->catalogueDetail(this,a,data,item,script,official,use,save,refresh,onUse));}}setFocusable(false);setClickable(false);press(a,this);bound=true;
      content.animate().cancel();content.setVisibility(View.VISIBLE);content.setAlpha(0);content.setScaleX(1);content.setScaleY(1);content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
      shimmer.animate().cancel();shimmer.setAlpha(1);shimmer.setVisibility(View.VISIBLE);
      String openLabel=getContentDescription().toString();AsyncCatalogueLogo own=raster;own.setReadyListener(()->{if(ticket!=bindTicket||own!=raster||!bound)return;setContentDescription(openLabel+(own.isFallback()?", text logo fallback":""));if(rowReady!=null)rowReady.run();else reveal(Math.min(5,rowIndex)*44L,animate);});
      if(complete()){if(rowReady!=null)rowReady.run();else reveal(0,animate);}

    }
  }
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

  static Bitmap roleArt(Activity a,RoleLine r){boolean evil=r.team.equals("demon")||r.team.equals("minion");for(String suffix:new String[]{evil?"_e.webp":"_g.webp",evil?"_g.webp":"_e.webp",".webp",".png"})try(InputStream in=a.getAssets().open("characters/"+r.id+suffix)){Bitmap b=BitmapFactory.decodeStream(in);if(b!=null)return b;}catch(Exception ignored){}return null;}
  static Bitmap sampledRoleArt(Activity a,RoleLine role,int width,int height){boolean evil=role.team.equals("demon")||role.team.equals("minion");if(a instanceof MainActivity&&((MainActivity)a).data!=null)return ((MainActivity)a).data.scriptRoleArtAt(role.id,evil,width,height,role.raw);Bitmap original=roleArt(a,role);Bitmap sampled=RoleArtSampler.fit(original,width,height,true);if(original!=null&&original!=sampled&&!original.isRecycled())original.recycle();return sampled;}
  static View detailRole(Activity a,RoleLine role){LinearLayout row=row(a);row.setGravity(Gravity.TOP);ImageView icon=new ImageView(a);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setImageBitmap(sampledRoleArt(a,role,dp(a,48),dp(a,52)));if(icon.getDrawable()==null&&a instanceof MainActivity host)RoleArtwork.bind(icon,host.data,role.raw);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(icon,new LinearLayout.LayoutParams(dp(a,48),dp(a,52)));LinearLayout text=column(a);text.setPadding(dp(a,5),0,dp(a,2),0);boolean light=Color.red(MainActivity.BG)>160;int color=role.team.equals("minion")||role.team.equals("demon")?(light?0xff972b35:0xffef9da4):(light?0xff245b85:0xffa7caff);add(text,t(a,role.name,13,color,true),0);add(text,t(a,role.ability,12,MainActivity.TEXT,false),2);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));if(a instanceof MainActivity){MainActivity h=(MainActivity)a;row.setFocusable(true);row.setClickable(true);row.setContentDescription("Read "+role.name+" character");row.setOnClickListener(v->CharacterPanel.showInWindow(h,publicRole(h.data,role),null,null));}return row;}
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
  static final java.util.Set<Window> WINDOWS=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
  static void dismissWindowsForNavigation(Activity a){for(Window win:new ArrayList<>(WINDOWS))if(win.a==a&&win.d.isShowing())win.d.dismiss();}
  static float detailLogicalWidth(Activity a){
    float scale=a instanceof MainActivity?((MainActivity)a).uiScale():1f;
    return a.getResources().getDisplayMetrics().widthPixels/Math.max(.01f,a.getResources().getDisplayMetrics().density*scale);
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
  public static void explore(Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save){
    new Explorer(a,data,use,save,null,null).start();
  }
  /** Actual Scripts tab content. The parent home surface retains the bottom navigation. */
  public static void exploreInline(Activity a,GrimoireData data,LinearLayout host,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable importAction){
    AdaptiveCataloguePane pane=a instanceof MainActivity?AdaptiveCataloguePane.mount((MainActivity)a,host,"scripts:discover","Script reference"):null;new Explorer(a,data,use,save,pane==null?host:pane.list,importAction).start();
  }
  /** Session-only catalogue cache: public JSON data, never a View or Activity. */
  static final class CataloguePage {
    final String key,previous,next;final int page,count;final long storedAt;final List<String> prefix;
    CataloguePage(String key,int page,int count,String previous,String next,List<String> prefix,long storedAt){this.key=key;this.page=page;this.count=count;this.previous=previous;this.next=next;this.prefix=Collections.unmodifiableList(new ArrayList<>(prefix));this.storedAt=storedAt;}
    List<JSONObject> cards(){ArrayList<JSONObject> cards=new ArrayList<>();for(String json:prefix)try{cards.add(new JSONObject(json));}catch(JSONException ignored){}return cards;}
  }
  static final class CatalogueCache {
    static final int MAX_ENTRIES=6,MAX_PAGE_CHARS=2_000_000;static final long TTL_MS=15*60_000L;
    final LinkedHashMap<String,CataloguePage> entries=new LinkedHashMap<>(8,.75f,true);
    static int capacity(int viewport,int rowHeight){return Math.max(4,Math.min(50,4*(int)Math.ceil(Math.max(1,viewport)/(double)Math.max(1,rowHeight))));}
    synchronized CataloguePage get(String key,long now){CataloguePage page=entries.get(key);if(page!=null&&(now-page.storedAt>TTL_MS||now<page.storedAt)){entries.remove(key);return null;}return page;}
    synchronized void put(String key,int page,int count,String previous,String next,List<JSONObject> cards,int limit,long now){ArrayList<String> prefix=new ArrayList<>();int chars=0;for(JSONObject card:cards){if(prefix.size()>=Math.min(50,Math.max(0,limit)))break;String json=card.toString();if(chars+json.length()>MAX_PAGE_CHARS)break;prefix.add(json);chars+=json.length();}if(!cards.isEmpty()&&prefix.isEmpty())return;entries.put(key,new CataloguePage(key,page,count,previous,next,prefix,now));while(entries.size()>MAX_ENTRIES)entries.remove(entries.keySet().iterator().next());}
  }
  static final CatalogueCache CATALOGUE_CACHE=new CatalogueCache();
  static final class ExplorerState {
    final String search,author,include,exclude,query,url;final boolean mono,homebrew;final int type,sort,page,scroll;
    ExplorerState(String search,String author,String include,String exclude,boolean mono,boolean homebrew,int type,int sort,String query,String url,int page,int scroll){this.search=search;this.author=author;this.include=include;this.exclude=exclude;this.mono=mono;this.homebrew=homebrew;this.type=type;this.sort=sort;this.query=query;this.url=url;this.page=page;this.scroll=scroll;}
    ExplorerState position(String url,int page,int scroll){return new ExplorerState(search,author,include,exclude,mono,homebrew,type,sort,query,url,page,Math.max(0,scroll));}
  }
  // Keep the last committed controls/page when leaving and returning to the native Scripts tab.
  static ExplorerState recentInlineExplorer;
  private static final WeakHashMap<MainActivity,String> SAVED_QUERY=new WeakHashMap<>();private static final WeakHashMap<MainActivity,Integer> SAVED_SCROLL=new WeakHashMap<>();
  static void saveAdaptiveState(MainActivity a,Bundle out){if(SAVED_QUERY.containsKey(a)){out.putString("nocturne.catalogue.saved.query",SAVED_QUERY.get(a));out.putInt("nocturne.catalogue.saved.scroll",SAVED_SCROLL.getOrDefault(a,0));}}
  static void restoreAdaptiveState(MainActivity a,Bundle in){if(in.containsKey("nocturne.catalogue.saved.query")){SAVED_QUERY.put(a,in.getString("nocturne.catalogue.saved.query",""));SAVED_SCROLL.put(a,in.getInt("nocturne.catalogue.saved.scroll"));}}

  interface CatalogueLoader { JSONObject load(String url)throws Exception; }
  static final class Explorer{
    final Activity a;final GrimoireData data;final Consumer<JSONArray> use,save;final CatalogueLoader loader;
    Window w;final LinearLayout host;LinearLayout body;final Runnable importAction;EditText search,author,include,exclude;Toggle mono,homebrew;LinearLayout filters,results,defaults;ScrollView catalogueScroll;final Set<String> visibleDefaults=new HashSet<>();final Set<String> visibleSaved=new HashSet<>();
    Button prev,next,filterButton;TextView status,pageText;LinearLayout offlinePanel;TextView layoutButton,typeButton,sortButton;LinearLayout pageNumbers;int totalPages=1;AnimatedSegments layoutSelector,typeSelector;int layoutEpoch=0,bindEpoch=0;List<JSONObject> displayed=Collections.emptyList();int generation=0,page=1,typeIndex=0,sortIndex=0;String previousUrl,nextUrl;String query="",currentUrl="";ExplorerState committed,restoreOnStart;int requestedScroll=0;boolean touchedDuringLoad=false;final Handler ui=new Handler(Looper.getMainLooper());final Runnable scheduledSearch=()->runSearch();Future<?> pendingRequest;final String[] typeLabels={"All scripts","Full","Teensy"},sortLabels={"Best match","Most voted","Newest","Oldest"};
    String authorPage;
    Explorer(Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save,LinearLayout host,Runnable importAction){this(a,data,use,save,host,importAction,null);}
    Explorer(Activity a,GrimoireData data,Consumer<JSONArray> use,Consumer<JSONArray> save,LinearLayout host,Runnable importAction,CatalogueLoader loader){this.a=a;this.data=data;this.use=use;this.save=save;this.sortIndex=data.exploreSort;this.host=host;this.importAction=importAction;this.loader=loader==null?this::downloadCatalogue:loader;}
    boolean active(){return w!=null?w.d.isShowing():body!=null&&body.isAttachedToWindow();}
    void start(){
      restoreOnStart=host==null?null:recentInlineExplorer;if(restoreOnStart!=null){typeIndex=restoreOnStart.type;sortIndex=data.exploreSort;}
      if(host==null){w=new Window(a,authorPage==null?"botcscripts.com":authorPage);w.root.removeView(w.scroll);body=column(a);body.setPadding(dp(a,12),dp(a,6),dp(a,12),dp(a,8));w.root.addView(body,new LinearLayout.LayoutParams(-1,0,1));}else body=host;
      typeSelector=new AnimatedSegments(a,new String[]{"All","Full","Teensy"},null,typeIndex,i->{typeIndex=i;scheduleSearch();});
      int touch=touch(a);int physical=Math.round(a.getResources().getConfiguration().screenWidthDp*a.getResources().getDisplayMetrics().density);int available=physical-dp(a,host==null?36:28);if(a instanceof MainActivity&&host!=null&&AdaptiveWindow.of((MainActivity)a).widthDp>=600)available=AdaptiveCataloguePane.width(host,(MainActivity)a,AdaptiveWindow.of((MainActivity)a).contentWidthPx()-dp(a,28));boolean oneLine=available>=6*touch+dp(a,32);
      LinearLayout toolbar=row(a);toolbar.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);LinearLayout grouped=row(a);grouped.setPadding(dp(a,2),dp(a,2),dp(a,2),dp(a,2));grouped.setBackground(shape(a,MainActivity.SURFACE,MainActivity.LINE,12));
      layoutButton=(TextView)iconAction(a,"layout-grid","Script view",()->chooseLayout(ExpressiveChoices.next(data.exploreView,3)));grouped.addView(layoutButton,new LinearLayout.LayoutParams(touch,touch));styleLayouts(false);
      sortButton=(TextView)iconAction(a,"sort-relevance","Sort scripts",()->ExpressiveChoices.chooseFloating(a,sortButton,"Sort scripts",sortLabels,new String[]{"sort-relevance","material:trending_up","material:arrow_downward","material:arrow_upward"},sortIndex,j->{sortIndex=j;data.exploreSort=sortIndex;data.save();paintSort();scheduleSearch();}));LinearLayout.LayoutParams sortP=new LinearLayout.LayoutParams(touch,touch);sortP.leftMargin=space(a,3);grouped.addView(sortButton,sortP);paintSort();
      if(oneLine){LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(0,touch,1);tp.rightMargin=dp(a,6);toolbar.addView(typeSelector,tp);}else{body.addView(typeSelector,new LinearLayout.LayoutParams(-1,touch));}toolbar.addView(grouped,new LinearLayout.LayoutParams(-2,-2));
      filterButton=button(a,"Filters",false,this::openFilters);filterButton.setPadding(dp(a,5),0,dp(a,5),0);filterButton.setContentDescription("Filters");IconGlyph.apply(filterButton,"filter-funnel",MainActivity.TEXT,20,false);LinearLayout.LayoutParams filterP=new LinearLayout.LayoutParams(touch,touch);filterP.leftMargin=space(a,5);toolbar.addView(filterButton,filterP);add(body,toolbar,4);
      filters=column(a);author=field(a,"Author");include=field(a,"Include characters (IDs)");exclude=field(a,"Exclude characters (IDs)");add(filters,author,5);add(filters,sectionHeading(a,"Characters","users","",MainActivity.GOLD),12);add(filters,include,6);add(filters,exclude,6);add(filters,sectionHeading(a,"Script rules","sliders-horizontal","",MainActivity.GOLD),12);mono=new Toggle(a,"Single Demon");homebrew=new Toggle(a,"Include hybrid / homebrew");add(filters,mono.view,5);if(data.homebrewDiscovery)add(filters,homebrew.view,5);else homebrew.state=false;
      // Results alone scroll. Footer participates in layout, never covers the last result.
      catalogueScroll=HeroScrollView.catalogue(a,host!=null,false);PanelScrollbars.style(catalogueScroll);catalogueScroll.setFillViewport(false);catalogueScroll.setClipToPadding(false);LinearLayout content=column(a);content.setPadding(0,dp(a,5),0,dp(a,10));catalogueScroll.addView(content,new ScrollView.LayoutParams(-1,-2));body.addView(catalogueScroll,new LinearLayout.LayoutParams(-1,0,1));
      LinearLayout searchRow=row(a);searchRow.setPadding(0,space(a,4),0,space(a,4));search=field(a,"Script or @author");search.setMinHeight(0);search.setMinimumHeight(0);search.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(a,13));search.setPadding(dp(a,10),dp(a,5),dp(a,10),dp(a,5));search.setGravity(Gravity.CENTER_VERTICAL);search.setBackground(shape(a,MainActivity.PANEL,MainActivity.GOLD,12));searchRow.addView(clearableField(a,search),new LinearLayout.LayoutParams(0,touch(a),1));
      View importButton=iconAction(a,"file-up","Import script",()->{if(importAction!=null){importAction.run();return;}if(a instanceof MainActivity){((MainActivity)a).importScriptMenu(()->{});}});LinearLayout.LayoutParams importParams=new LinearLayout.LayoutParams(touch(a),touch(a));importParams.leftMargin=space(a,6);searchRow.addView(importButton,importParams);add(body,searchRow,5);
      search.setOnEditorActionListener((v,i,event)->{((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);runSearch();return true;});
      catalogueScroll.setOnTouchListener((v,event)->{if(event.getActionMasked()==MotionEvent.ACTION_DOWN||event.getActionMasked()==MotionEvent.ACTION_MOVE)touchedDuringLoad=true;return false;});catalogueScroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{scheduleVisibleBinding();releaseReadyRows();if(a instanceof MainActivity&&host!=null)((MainActivity)a).scriptsScrollOffset(y);});
      if(restoreOnStart!=null){search.setText(restoreOnStart.search);author.setText(restoreOnStart.author);include.setText(restoreOnStart.include);exclude.setText(restoreOnStart.exclude);mono.state=restoreOnStart.mono;homebrew.state=data.homebrewDiscovery&&restoreOnStart.homebrew;mono.refresh();homebrew.refresh();}
      defaults=column(a);add(content,defaults,5);status=t(a,"",12,MainActivity.MUTED,false);
      status.setPadding(dp(a,3),dp(a,2),dp(a,3),0);add(content,status,2);
      results=column(a);add(content,results,5);
      LinearLayout nav=row(a);nav.setGravity(Gravity.CENTER_VERTICAL);
      prev=button(a,"",false,()->{if(previousUrl!=null)load(previousUrl,page-1);});prev.setContentDescription("Previous page");prev.setPadding(0,0,0,0);IconGlyph.apply(prev,"chevron-left",MainActivity.TEXT,20,false);
      next=button(a,"",false,()->{if(nextUrl!=null)load(nextUrl,page+1);});next.setContentDescription("Next page");next.setPadding(0,0,0,0);IconGlyph.apply(next,"chevron-right",MainActivity.TEXT,20,false);
      nav.addView(prev,new LinearLayout.LayoutParams(touch(a),touch(a)));pageNumbers=row(a);pageNumbers.setGravity(Gravity.CENTER);nav.addView(pageNumbers,new LinearLayout.LayoutParams(0,touch(a),1));nav.addView(next,new LinearLayout.LayoutParams(touch(a),touch(a)));add(content,nav,10);
      pageText=t(a,"",12,MainActivity.MUTED,false);pageText.setGravity(Gravity.CENTER);add(content,pageText,5);renderPageNumbers();
      if(authorPage!=null)author.setText(authorPage);
      watchText(search,()->{restoreOnStart=null;scheduleSearch();});
      add(content,button(a,"Visit BotC Scripts",false,()->open(a,ORIGIN+"/")),10);
      catalogueScroll.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{if(r>l&&b>t)scheduleVisibleBinding();});
      if(w!=null)w.d.setOnDismissListener(x->stopRequests());else body.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){scheduleVisibleBinding();}public void onViewDetachedFromWindow(View v){stopRequests();}});runSearch();
    }
    void placeToolbarIcon(LinearLayout row,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(touch(a),touch(a));p.leftMargin=space(a,5);row.addView(v,p);}
    void paintSort(){if(sortButton==null)return;IconGlyph.apply(sortButton,new String[]{"sort-relevance","material:trending_up","material:arrow_downward","material:arrow_upward"}[sortIndex],MainActivity.TEXT,20,false);sortButton.setContentDescription("Sort scripts: "+sortLabels[sortIndex]);}
    void openFilters(){
      Dialog dialog=new Dialog(a);dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);LinearLayout panel=column(a);panel.setPadding(dp(a,16),dp(a,12),dp(a,16),dp(a,12));panel.setBackground(shape(a,MainActivity.SURFACE,MainActivity.LINE,20));View handle=dragHandle(a);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(a,60),dp(a,28));hp.gravity=Gravity.CENTER_HORIZONTAL;panel.addView(handle,hp);add(panel,t(a,"Filters",20,MainActivity.TEXT,true),0);ScrollView sc=PanelScrollbars.create(a);if(filters.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)filters.getParent()).removeView(filters);sc.addView(filters,new ScrollView.LayoutParams(-1,-2));panel.addView(sc,new LinearLayout.LayoutParams(-1,0,1));LinearLayout actions=row(a);pair(actions,button(a,"Reset",false,()->{author.setText("");include.setText("");exclude.setText("");mono.state=false;mono.refresh();homebrew.state=false;homebrew.refresh();}),button(a,"Apply",true,()->{dialog.dismiss();runSearch();}));add(panel,actions,8);dialog.setContentView(panel);dialog.show();animateSheetIn(a,panel);android.view.Window win=dialog.getWindow();if(win!=null){win.setBackgroundDrawableResource(android.R.color.transparent);win.setGravity(Gravity.BOTTOM);win.setLayout(-1,Math.min(dp(a,500),(int)(a.getResources().getDisplayMetrics().heightPixels*.85f)));win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);if(a instanceof MainActivity){MainActivity h=(MainActivity)a;h.applyWindowPrivacy(win);if(AdaptiveWindow.of(h).widthDp>=600)h.positionAdaptiveDialog(dialog,Math.min(dp(a,500),(int)(AdaptiveWindow.of(h).heightPx*.85f)));}}bindSheetGesture(a,dialog,panel,handle);
    }
    String localType(JSONArray script){
      String known=meta(script).optString("script_type");if(known.equals("Full")||known.equals("Teensyville"))return known;int count=0;for(RoleLine role:roleLines(data,script))if(Arrays.asList("townsfolk","outsider","minion","demon").contains(role.team))count++;return count>0&&count<=13?"Teensyville":"Full";
    }
    boolean localPass(JSONArray script){
      JSONObject m=meta(script);String title=m.optString("name","").toLowerCase(Locale.ROOT),q=titleTerm().toLowerCase(Locale.ROOT);String authorQuery=authorTerm().toLowerCase(Locale.ROOT);if(!q.isEmpty()&&!title.contains(q)&&!(officialEdition(q)!=null&&officialEdition(q).equals(officialEdition(title))))return false;
      if(!authorQuery.isEmpty()&&!m.optString("author","").toLowerCase(Locale.ROOT).contains(authorQuery))return false;
      if(typeIndex==1&&!localType(script).equals("Full")||typeIndex==2&&!localType(script).equals("Teensyville"))return false;
      if(!homebrew.isChecked())for(int i=0;i<script.length();i++){Object entry=script.opt(i);String id=GrimoireData.idOf(entry);if(id.equals("_meta"))continue;GrimoireData.Role known=data.official.get(id);if(known==null)return false;if(entry instanceof JSONObject){JSONObject obj=(JSONObject)entry;for(String field:new String[]{"name","team","ability","setup","firstNightReminder","otherNightReminder","reminders","remindersGlobal","special"})if(obj.has(field)&&!Objects.equals(String.valueOf(obj.opt(field)),String.valueOf(known.raw.opt(field))))return false;}}
      Set<String> ids=new HashSet<>();int demons=0;for(RoleLine role:roleLines(data,script)){ids.add(role.id);if(role.team.equals("demon"))demons++;}if(mono.isChecked()&&demons!=1)return false;
      for(String id:get(include).toLowerCase(Locale.ROOT).split(",")){if(!id.trim().isEmpty()&&!ids.contains(id.trim()))return false;}for(String id:get(exclude).toLowerCase(Locale.ROOT).split(",")){if(!id.trim().isEmpty()&&ids.contains(id.trim()))return false;}return true;
    }
    void renderDefaults(){defaults.removeAllViews();defaults.setVisibility(View.GONE);}
    ArrayList<JSONObject> offlineItems(){
      ArrayList<JSONObject> list=new ArrayList<>();
      for(String ed:new String[]{"tb","bmr","snv"}){JSONArray script=officialScript(data,ed);if(localPass(script))list.add(localItem(data,script));}
      for(int i=0;i<data.library.length();i++){JSONArray script=data.library.optJSONArray(i);if(script!=null&&localPass(script)&&!sameOfficial(data,script,officialEdition(meta(script).optString("name"))))list.add(localItem(data,script));}
      if(sortIndex==0)list.sort(Comparator.comparing(x->x.optString("name").toLowerCase(Locale.ROOT)));
      else if(sortIndex==1)list.sort((x,y)->Integer.compare(y.optInt("score"),x.optInt("score")));
      else if(sortIndex==2)list.sort((x,y)->Integer.compare(y.optInt("script_id"),x.optInt("script_id")));
      else list.sort(Comparator.comparingInt(x->x.optInt("script_id")));
      return list;
    }
    final ArrayList<ScriptCard> slots=new ArrayList<>();boolean loading=false;
    int localLogicalWidth(){if(a instanceof MainActivity&&host!=null&&AdaptiveWindow.of((MainActivity)a).widthDp>=600){int px=AdaptiveCataloguePane.width(host,(MainActivity)a,AdaptiveWindow.of((MainActivity)a).contentWidthPx()-dp(a,28));return Math.max(180,Math.round(px*100f/Math.max(1,dp(a,100))));}return -1;}
    int columns(){if(data.exploreView!=0)return 1;int w=localLogicalWidth();return w>=810?4:w>=570?3:2;}
    int plannedLogo(){int width=localLogicalWidth();return width<0?0:logoHeightForWidth(data.exploreView,Math.max(100,(width-(columns()-1)*7)/columns()));}
    int slotHeight(){int logo=plannedLogo();return logo==0?cardHeight(a,data.exploreView):dp(a,CARD_PAD)*2+dp(a,logo)+titleHeight(a,data.exploreView)+dp(a,footerHeight(a))+dp(a,CARD_GAP)*2;}
    void styleLayouts(boolean motion){if(layoutSelector!=null)layoutSelector.setSelectedIndex(data.exploreView,motion);if(layoutButton!=null){IconGlyph.apply(layoutButton,new String[]{"layout-grid","list","image"}[data.exploreView],MainActivity.TEXT,21,false);layoutButton.setContentDescription("Script view: "+new String[]{"Two-column cards","Horizontal rows","Logo gallery"}[data.exploreView]+", tap to cycle");}}
    void chooseLayout(int mode){if(mode==data.exploreView||mode<0||mode>2)return;int oldCols=columns(),oldRow=slotHeight()+dp(a,CARD_ROW_GAP),first=Math.max(0,(catalogueScroll.getScrollY()-Math.max(0,results.getTop()))/Math.max(1,oldRow)*oldCols);ArrayList<View> extra=new ArrayList<>();for(int i=(slots.size()+oldCols-1)/oldCols;i<results.getChildCount();i++)extra.add(results.getChildAt(i));
      data.exploreView=mode;data.save();styleLayouts(true);
      cancelVisibleBinding();layoutEpoch++;results.removeAllViews();slots.clear();if(!displayed.isEmpty())renderCached(displayed,first);else if(loading)skeletons(generation);
      for(View v:extra)results.addView(v);int target=first/columns()*(slotHeight()+dp(a,CARD_ROW_GAP))+(first>0?Math.max(0,results.getTop()):0);requestedScroll=target;touchedDuringLoad=true;final int restoreEpoch=layoutEpoch;catalogueScroll.post(()->{if(restoreEpoch==layoutEpoch&&active())catalogueScroll.scrollTo(0,target);});if(!data.reduceMotion){results.setAlpha(.72f);results.animate().alpha(1f).setDuration(140).start();}
    }
    int viewportHeight(){int viewport=catalogueScroll.getHeight();return viewport>0?viewport:Math.max(slotHeight(),a.getResources().getDisplayMetrics().heightPixels-dp(a,320));}
    // Cache the largest useful prefix across layouts (not a separate query per layout).
    int cacheCapacity(){return 50;}
    int skeletonRows(){return Math.max(2,Math.min(25,(int)Math.ceil(viewportHeight()/(double)(slotHeight()+dp(a,CARD_ROW_GAP)))+1));}
    void appendRow(){LinearLayout rr=row(a);rr.setGravity(Gravity.TOP);int cols=columns();for(int i=0;i<cols;i++){ScriptCard card=new ScriptCard(a,data,use,save,()->refreshSaved(results),()->{if(w!=null)w.d.dismiss();},data.exploreView);card.plannedLogoHeight=plannedLogo();card.shimmer.plannedLogoHeight=card.plannedLogoHeight;card.rowReady=this::releaseReadyRows;LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,slotHeight(),1);if(i+1<cols)lp.rightMargin=dp(a,7);rr.addView(card,lp);slots.add(card);}add(results,rr,CARD_ROW_GAP);}
    void skeletons(int g){if(g!=generation||!loading)return;if(!displayed.isEmpty())return;int needed=skeletonRows()*columns();while(slots.size()<needed)appendRow();}
    void resizeGrid(int cardCount){int cols=columns(),need=(cardCount+cols-1)/cols;while(slots.size()<need*cols)appendRow();while(slots.size()>need*cols){results.removeViewAt((slots.size()/cols)-1);for(int i=0;i<cols;i++)slots.remove(slots.size()-1);}for(int i=0;i<slots.size();i++)slots.get(i).setVisibility(i<cardCount?View.VISIBLE:View.INVISIBLE);}
    // All positions have exact lightweight skeletons. Inflate only the visible rows (+ one row overscan),
    // at most two cards per animation frame. Scroll/paging/layout changes always bind the current data.
    private boolean visibleBindScheduled=false;private int bindAnchor=-1;
    private final Runnable visibleBinder=()->{visibleBindScheduled=false;bindVisible();};
    void scheduleVisibleBinding(){if(visibleBindScheduled||catalogueScroll==null||displayed.isEmpty())return;visibleBindScheduled=true;catalogueScroll.postOnAnimation(visibleBinder);}
    void cancelVisibleBinding(){if(catalogueScroll!=null)catalogueScroll.removeCallbacks(visibleBinder);visibleBindScheduled=false;bindAnchor=-1;}
    void prepareVisibleData(List<JSONObject> cards,int anchor){
      cancelVisibleBinding();displayed=new ArrayList<>(cards);++bindEpoch;resizeGrid(cards.size());int cols=columns();
      // Fresh response changes an entire row atomically; unchanged warm rows stay in place.
      for(int i=0;i<cards.size();i+=cols){int end=Math.min(cards.size(),i+cols);boolean changed=false;for(int j=i;j<end;j++){ScriptCard c=slots.get(j);if(!c.bound||!c.boundJson.equals(cards.get(j).toString())){changed=true;break;}}if(changed)for(int j=i;j<end;j++)slots.get(j).prepare(cards.get(j),true);}
      bindAnchor=anchor;scheduleVisibleBinding();
    }
    void releaseReadyRows(){
      if(!active()||displayed.isEmpty())return;int cols=columns(),first=-1;Rect visible=new Rect();
      // Only intersecting rows can block one another. An offscreen cancelled raster is not
      // a reason to hold back visible content after a fast scroll.
      for(int i=0;i<displayed.size();i+=cols){
        ScriptCard head=slots.get(i);boolean intersects=head.isShown()&&head.getLocalVisibleRect(visible);if(!intersects){int stop=Math.min(displayed.size(),i+cols);boolean done=true;for(int j=i;j<stop;j++)done&=slots.get(j).complete();if(done)for(int j=i;j<stop;j++)slots.get(j).reveal(0,false);continue;}
        if(first<0)first=i/cols;int end=Math.min(displayed.size(),i+cols);boolean ready=true;
        for(int j=i;j<end;j++)if(!slots.get(j).complete()){ready=false;break;}
        if(!ready)break;long delay=Math.min(5,Math.max(0,i/cols-first))*55L;
        for(int j=i;j<end;j++)slots.get(j).reveal(delay,true);
      }
    }
    void renderCached(List<JSONObject> cards){renderCached(cards,0);}
    void renderCached(List<JSONObject> cards,int anchor){prepareVisibleData(cards,anchor);}
    void renderGrid(LinearLayout parent,List<JSONObject> cards){prepareVisibleData(cards,-1);}
    private void bindVisible(){
      if(!active()||displayed.isEmpty())return;int cols=columns(),rowHeight=Math.max(1,slotHeight()+dp(a,CARD_ROW_GAP));
      int first=bindAnchor>=0?Math.min(displayed.size()-1,bindAnchor)/cols*cols:Math.max(0,(catalogueScroll.getScrollY()-Math.max(0,results.getTop()))/rowHeight*cols);bindAnchor=-1;
      int end=Math.min(displayed.size(),first+(Math.max(1,(int)Math.ceil(viewportHeight()/(double)rowHeight))+1)*cols);
      int start=Math.max(0,first-cols),budget=2;boolean more=false;
      // Top visible row first; then remaining visible/next row, then one preceding row.
      for(int pass=0;pass<3;pass++){int l=pass==0?first:pass==1?0:end,r=pass==0?end:pass==1?first:displayed.size();for(int i=l;i<r;i++){ScriptCard slot=slots.get(i);JSONObject item=displayed.get(i);if(slot.bound&&slot.boundJson.equals(item.toString()))continue;if(slot.bound)slot.prepare(item);if(budget<=0){more=true;continue;}slot.bind(item,i/cols,true);slot.raster.prewarmPage(displayed.size());budget--;}}
      releaseReadyRows();if(more)scheduleVisibleBinding();
    }
    void restoreScroll(int position,int g){if(position<=0)return;Runnable r=()->{if(g==generation&&active()&&!touchedDuringLoad)catalogueScroll.scrollTo(0,position);};catalogueScroll.post(r);catalogueScroll.postOnAnimation(r);}
    void rememberPosition(){if(host!=null&&committed!=null&&!currentUrl.isEmpty()){int scroll=catalogueScroll.getScrollY();if(!touchedDuringLoad)scroll=Math.max(scroll,requestedScroll);recentInlineExplorer=committed.position(currentUrl,page,scroll);}}
    void stopRequests(){rememberPosition();cancelVisibleBinding();loading=false;generation++;ui.removeCallbacks(scheduledSearch);if(pendingRequest!=null)pendingRequest.cancel(true);}

    void scheduleSearch(){generation++;ui.removeCallbacks(scheduledSearch);if(pendingRequest!=null)pendingRequest.cancel(true);ui.postDelayed(scheduledSearch,140);}
    void showOffline(){stopRequests();if(results!=null){results.removeAllViews();slots.clear();displayed=Collections.emptyList();}if(offlinePanel==null){offlinePanel=column(a);offlinePanel.setGravity(Gravity.CENTER);TextView msg=t(a,"Offline — connect to the internet",17,MainActivity.TEXT,true);msg.setGravity(Gravity.CENTER);add(offlinePanel,msg,0);TextView retry=button(a,"Retry",false,this::runSearch);LinearLayout.LayoutParams retryP=new LinearLayout.LayoutParams(dp(a,126),touch(a));retryP.gravity=Gravity.CENTER_HORIZONTAL;retryP.topMargin=dp(a,12);offlinePanel.addView(retry,retryP);body.addView(offlinePanel,new LinearLayout.LayoutParams(-1,0,1));}for(int i=0;i<body.getChildCount();i++){View child=body.getChildAt(i);child.setVisibility(child==offlinePanel?View.VISIBLE:View.GONE);}}
    void hideOffline(){if(offlinePanel==null)return;for(int i=0;i<body.getChildCount();i++){View child=body.getChildAt(i);child.setVisibility(child==offlinePanel?View.GONE:View.VISIBLE);}}
    String titleTerm(){String q=get(search);return q.startsWith("@")?"":q;}
    String authorTerm(){String q=get(search);return q.startsWith("@")?q.substring(1).trim():get(author);}
    void runSearch(){
      if(definitelyOffline(a)){showOffline();return;}hideOffline();
      ui.removeCallbacks(scheduledSearch);int activeFilters=(get(author).isEmpty()?0:1)+(get(include).isEmpty()?0:1)+(get(exclude).isEmpty()?0:1)+(mono.isChecked()?1:0)+(homebrew.isChecked()?1:0);filterButton.setText("Filters");filterButton.setContentDescription(activeFilters>0?"Filters ("+activeFilters+" active)":"Filters");IconGlyph.apply(filterButton,"filter-funnel",activeFilters>0?MainActivity.GOLD:MainActivity.TEXT,20,false);
      if(defaults!=null)renderDefaults();String[] orders={"","-score","-pk","pk"};String[] types={"","Full","Teensyville"};
      query="format=json&all_scripts=false&include_homebrew="+homebrew.isChecked()+"&include_hybrid="+homebrew.isChecked();
      String[] ks={"search","author","script_type","ordering","include","exclude"};
      String[] vals={titleTerm(),authorTerm(),types[typeIndex],orders[sortIndex],get(include).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9,_-]",""),get(exclude).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9,_-]","")};
      for(int i=0;i<ks.length;i++)if(!vals[i].isEmpty())query+="&"+ks[i]+"="+enc(vals[i]);if(mono.isChecked())query+="&mono_demon=true";
      String first=ORIGIN+"/api/scripts/?"+query+"&page=1";ExplorerState restore=restoreOnStart;restoreOnStart=null;committed=new ExplorerState(get(search),get(author),get(include),get(exclude),mono.isChecked(),homebrew.isChecked(),typeIndex,sortIndex,query,first,1,0);
      if(restore!=null&&query.equals(restore.query)&&pageUrl(restore.url)!=null)load(restore.url,restore.page,restore.scroll);else load(first,1,0);
    }
    String pageUrl(String u){try{URI parsed=URI.create(u);return "https".equals(parsed.getScheme())&&"www.botcscripts.com".equals(parsed.getHost())&&"/api/scripts/".equals(parsed.getPath())?u:null;}catch(Exception e){return null;}}
    static int pagesFor(int count){return (int)Math.max(1,((long)Math.max(0,count)+49L)/50L);}
    static int[] numberedPages(int page,int total,int capacity){
      int n=Math.min(Math.max(1,capacity),Math.max(1,total)),start=Math.max(1,Math.min(page-n/2,total-n+1));int[] result=new int[n];for(int i=0;i<n;i++)result[i]=start+i;return result;
    }
    void pageControls(int n,int count,String previous,String next){page=n;totalPages=pagesFor(count);previousUrl=previous;nextUrl=next;prev.setEnabled(previousUrl!=null);this.next.setEnabled(nextUrl!=null);renderPageNumbers();status.setText(String.format(Locale.getDefault(),"%,d results · Page %d of %d",count,page,totalPages));}
    void jumpPage(int wanted){int target=Math.max(1,Math.min(totalPages,wanted));if(!loading&&target!=page)load(ORIGIN+"/api/scripts/?"+query+"&page="+target,target);}
    void renderPageNumbers(){if(pageNumbers==null)return;pageNumbers.removeAllViews();int width=pageNumbers.getWidth()>0?pageNumbers.getWidth():host!=null&&a instanceof MainActivity?AdaptiveCataloguePane.width(host,(MainActivity)a,a.getResources().getDisplayMetrics().widthPixels-dp(a,28))-2*touch(a):a.getResources().getDisplayMetrics().widthPixels-dp(a,36)-2*touch(a);int capacity=Math.max(1,Math.min(3,(width-(totalPages>1?touch(a):0))/Math.max(1,touch(a))));for(int n:numberedPages(page,totalPages,capacity)){Button b=button(a,String.valueOf(n),n==page,()->jumpPage(n));b.setPadding(0,0,0,0);b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(a,12));b.setContentDescription("Page "+n+(page==n?", current":""));b.setEnabled(n!=page&&!loading);pageNumbers.addView(b,new LinearLayout.LayoutParams(0,touch(a),1));}
      if(totalPages>1){View ellipsis=iconAction(a,"ellipsis","Jump to any page",this::pageJumpPanel);pageNumbers.addView(ellipsis,new LinearLayout.LayoutParams(touch(a),touch(a)));ellipsis.setEnabled(!loading);}
      if(pageText!=null)pageText.setText("Page "+page+" / "+totalPages);
    }
    void pageJumpPanel(){if(totalPages<2)return;Window dialog=new Window(a,"Jump to page",true,328);dialog.scroll.setFillViewport(false);TextView hint=t(a,"Choose any page from 1 to "+totalPages,13,MainActivity.MUTED,false);add(dialog.body,hint,4);EditText number=field(a,"Page number");number.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);number.setText(Integer.toString(page));add(dialog.body,number,8);SeekBar slider=a instanceof MainActivity?((MainActivity)a).expressiveSlider():new SeekBar(a);slider.setMax(totalPages-1);slider.setProgress(Math.max(0,page-1));slider.setContentDescription("Choose page number");add(dialog.body,slider,9);
      slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean fromUser){if(fromUser)number.setText(Integer.toString(n+1));}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
      add(dialog.body,button(a,"Go to page",true,()->{try{int n=Integer.parseInt(get(number));if(n<1||n>totalPages){number.setError("Use 1–"+totalPages);return;}dialog.d.dismiss();jumpPage(n);}catch(NumberFormatException ex){number.setError("Enter a page number");}}),12);
    }
    void load(String url,int n){load(url,n,0);}
    void load(String url,int n,int restorePosition){
      if(definitelyOffline(a)){showOffline();return;}hideOffline();
      if(pendingRequest!=null)pendingRequest.cancel(true);int g=++generation;currentUrl=url;page=n;requestedScroll=restorePosition;touchedDuringLoad=false;catalogueScroll.scrollTo(0,0);previousUrl=nextUrl=null;prev.setEnabled(false);next.setEnabled(false);if(pageText!=null)pageText.setText("Page "+n);results.setAlpha(1);cancelVisibleBinding();results.removeAllViews();slots.clear();displayed=Collections.emptyList();layoutEpoch++;loading=true;renderPageNumbers();
      CataloguePage cached=CATALOGUE_CACHE.get(url,System.currentTimeMillis());boolean warm=cached!=null;
      if(warm){pageControls(cached.page,cached.count,cached.previous,cached.next);renderCached(cached.cards(),restorePosition/Math.max(1,slotHeight()+dp(a,CARD_ROW_GAP))*columns());restoreScroll(restorePosition,g);}else{status.setText("Loading scripts…");skeletons(g);catalogueScroll.post(()->skeletons(g));}
      // The public API is paginated, so the fresh response also contains the prefix. Never reset/re-shimmer that prefix: compare and reuse slots, bind only changed or new items.
      pendingRequest=IO.submit(()->{
        JSONObject response=null;String failure=null;
        try{if(pageUrl(url)==null)throw new IOException("Unexpected catalogue address");response=loader.load(url);if(response==null||response.optJSONArray("results")==null)throw new IOException("Unexpected response");}catch(Exception e){failure=e.getMessage();}
        final JSONObject value=response;final String error=failure;a.runOnUiThread(()->{
          if(g!=generation||!active())return;loading=false;
          if(error!=null||value==null){if(definitelyOffline(a)){showOffline();return;}renderPageNumbers();if(warm){status.setText(String.format(Locale.getDefault(),"%,d results · Cached · Refresh unavailable",cached.count));add(results,button(a,"Retry refresh",false,()->load(url,n,catalogueScroll.getScrollY())),8);}else{status.setText("Catalogue unavailable — try again");cancelVisibleBinding();results.removeAllViews();slots.clear();displayed=Collections.emptyList();add(results,button(a,"Retry",false,this::runSearch),8);}return;}
          String previous=pageUrl(value.optString("previous")),next=pageUrl(value.optString("next"));int count=value.optInt("count");pageControls(n,count,previous,next);
          JSONArray list=value.optJSONArray("results");ArrayList<JSONObject> cards=new ArrayList<>();Set<String> identities=new HashSet<>();for(int i=0;i<Math.min(50,list.length());i++){JSONObject item=list.optJSONObject(i);if(item!=null){String identity=item.optString("script_id")+":"+item.optString("version");if(item.optInt("script_id",0)<=0||item.optString("version").isEmpty()||identities.add(identity))cards.add(item);}}
          CATALOGUE_CACHE.put(url,n,count,previous,next,cards,cacheCapacity(),System.currentTimeMillis());renderGrid(results,cards);if(cards.isEmpty())add(results,t(a,"No matches. Try fewer filters.",15,MainActivity.MUTED,false),9);restoreScroll(restorePosition,g);
        });
      });
    }

    private JSONObject downloadCatalogue(String url)throws Exception{HttpURLConnection c=null;try{c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(6000);c.setReadTimeout(9000);c.setInstanceFollowRedirects(false);c.setRequestProperty("Accept","application/json");int code=c.getResponseCode();if(code!=200)throw new IOException("HTTP "+code);ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] b=new byte[4096];int len;while((len=in.read(b))>=0){if(out.size()+len>2_000_000)throw new IOException("Response too large");out.write(b,0,len);}}return new JSONObject(out.toString("UTF-8"));}finally{if(c!=null)c.disconnect();}}
    void refreshSaved(View root){if(root==null)return;
      Object tag=root.getTag();if(root instanceof TextView&&tag instanceof JSONArray)styleSave((TextView)root,saved(data,(JSONArray)tag));
      if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++)refreshSaved(group.getChildAt(i));}
    }

    void preview(JSONObject item){preview(item,"");}
    void preview(JSONObject item,String edition){
      final JSONArray result=catalogueScript(item);if(result==null){toast(a,"This script has no JSON content.");return;}
      detail(a,data,item,result,edition,use,save,()->{refreshSaved(results);},()->{if(w!=null)w.d.dismiss();});
    }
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
  static final class TagWrap extends ViewGroup {
    final Activity activity;final int gap;
    TagWrap(Activity a){super(a);activity=a;gap=dp(a,5);}
    void append(String value){TextView chip=t(activity,value,12,MainActivity.TEXT,true);chip.setPadding(dp(activity,8),dp(activity,5),dp(activity,8),dp(activity,5));chip.setBackground(shape(activity,MainActivity.SURFACE,MainActivity.LINE,7));addView(chip,new ViewGroup.LayoutParams(-2,-2));}
    @Override protected void onMeasure(int w,int h){int width=Math.max(1,MeasureSpec.getSize(w));int x=0,y=0,line=0;for(int i=0;i<getChildCount();i++){View child=getChildAt(i);child.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.AT_MOST),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));int cw=child.getMeasuredWidth(),ch=child.getMeasuredHeight();if(x>0&&x+cw>width){y+=line+gap;x=0;line=0;}x+=cw+gap;line=Math.max(line,ch);}setMeasuredDimension(resolveSize(width,w),resolveSize(y+line,h));}
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){int width=getWidth(),x=0,y=0,line=0;for(int i=0;i<getChildCount();i++){View child=getChildAt(i);int cw=child.getMeasuredWidth(),ch=child.getMeasuredHeight();if(x>0&&x+cw>width){y+=line+gap;x=0;line=0;}child.layout(x,y,x+cw,y+ch);x+=cw+gap;line=Math.max(line,ch);}}
  }
  static final class DescriptionBlock extends LinearLayout {
    final Activity a;final TextView description;final Button toggle;boolean expanded=true,hasNotes;
    DescriptionBlock(Activity a){super(a);this.a=a;setOrientation(VERTICAL);
      LinearLayout heading=row(a);SectionHeading title=sectionHeading(a,"Description","file-text","",MainActivity.GOLD);heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
      toggle=button(a,"Collapse",false,()->{expanded=!expanded;applyState();});LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-2,touch(a));tp.leftMargin=space(a,6);heading.addView(toggle,tp);toggle.setVisibility(View.GONE);add(this,heading,2);
      description=t(a,"",14,MainActivity.TEXT,false);description.setLineSpacing(dp(a,2),1f);description.setMaxLines(Integer.MAX_VALUE);description.setEllipsize(null);add(this,description,5);
    }
    void applyState(){
      // Keep the entire text in the same native view; collapse hides it rather than truncating it.
      description.setMaxLines(Integer.MAX_VALUE);description.setEllipsize(null);description.setVisibility(!hasNotes||expanded?View.VISIBLE:View.GONE);
      toggle.setText(expanded?"Collapse":"Expand");IconGlyph.apply(toggle,expanded?"chevron-up":"chevron-down",MainActivity.TEXT,17,true);toggle.setContentDescription(expanded?"Collapse description":"Expand description");toggle.setVisibility(hasNotes?View.VISIBLE:View.GONE);
    }
    void setNotes(String text){boolean wasNotes=hasNotes;hasNotes=text!=null&&!text.trim().isEmpty();if(!wasNotes)expanded=true;
      description.setOnClickListener(null);description.setText(hasNotes?text:"No notes for this version.");applyState();setVisibility(VISIBLE);
    }
    void setStatus(String text,Runnable retry){hasNotes=false;expanded=true;description.setText(text);description.setOnClickListener(retry==null?null:v->retry.run());applyState();setVisibility(VISIBLE);}
  }
  /** Native vector A4 page, fit by default. Zoom is a separate deliberate full-screen action. */
  static final class SheetPageView extends View {
    Picture picture;float zoom=1,panX=0,panY=0,downX,downY,lastX,lastY;boolean dragging,scaled;final boolean interactive;final ScaleGestureDetector pinch;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    SheetPageView(Activity a,boolean interactive){super(a);this.interactive=interactive;setContentDescription("Script sheet. "+(interactive?"Pinch to zoom, drag to pan, tap to fit.":"Tap to enlarge."));setFocusable(true);
      pinch=new ScaleGestureDetector(a,new ScaleGestureDetector.SimpleOnScaleGestureListener(){public boolean onScale(ScaleGestureDetector detector){scaled=true;float old=zoom;zoom=Math.max(1,Math.min(5,zoom*detector.getScaleFactor()));float f=zoom/old;panX=(panX+getWidth()/2f-detector.getFocusX())*f-getWidth()/2f+detector.getFocusX();panY=(panY+getHeight()/2f-detector.getFocusY())*f-getHeight()/2f+detector.getFocusY();clamp();invalidate();return true;}});
    }
    float fit(){return Math.min((getWidth()-2f)/ScriptSheetPdf.W,(getHeight()-2f)/ScriptSheetPdf.H);}
    void clamp(){float f=Math.max(.001f,fit())*zoom;float maxX=Math.max(0,(ScriptSheetPdf.W*f-getWidth())/2),maxY=Math.max(0,(ScriptSheetPdf.H*f-getHeight())/2);panX=Math.max(-maxX,Math.min(maxX,panX));panY=Math.max(-maxY,Math.min(maxY,panY));}
    void setPage(Picture p){picture=p;zoom=1;panX=panY=0;invalidate();}
    void zoomBy(float factor){zoom=Math.max(1,Math.min(5,zoom*factor));clamp();invalidate();}
    void reset(){zoom=1;panX=panY=0;invalidate();}
    @Override protected void onDraw(Canvas c){super.onDraw(c);float f=Math.max(.001f,fit())*zoom,w=f*ScriptSheetPdf.W,h=f*ScriptSheetPdf.H,x=(getWidth()-w)/2+panX,y=(getHeight()-h)/2+panY;
      if(picture==null){paint.setColor(MainActivity.SURFACE);c.drawRoundRect(new RectF(x,y,x+w,y+h),dp(getContext(),7),dp(getContext(),7),paint);paint.setColor(MainActivity.LINE);float pad=w*.07f;for(int i=0;i<12;i++){float yy=y+h*.10f+i*h*.063f;c.drawRoundRect(new RectF(x+pad,yy,x+w-pad,yy+h*.024f),3,3,paint);}return;}
      c.save();c.clipRect(0,0,getWidth(),getHeight());c.translate(x,y);c.scale(f,f);c.clipRect(0,0,ScriptSheetPdf.W,ScriptSheetPdf.H);c.drawPicture(picture);c.restore();
    }
    @Override public boolean onTouchEvent(android.view.MotionEvent e){if(!interactive)return super.onTouchEvent(e);pinch.onTouchEvent(e);switch(e.getActionMasked()){
      case MotionEvent.ACTION_DOWN:downX=lastX=e.getX();downY=lastY=e.getY();dragging=scaled=false;return true;
      case MotionEvent.ACTION_MOVE:if(!pinch.isInProgress()&&!scaled){if(Math.hypot(e.getX()-downX,e.getY()-downY)>dp(getContext(),5))dragging=true;if(dragging&&zoom>1){panX+=e.getX()-lastX;panY+=e.getY()-lastY;clamp();invalidate();}}lastX=e.getX();lastY=e.getY();return true;
      case MotionEvent.ACTION_UP:if(!dragging&&!scaled){if(zoom>1)reset();else zoomBy(2.5f);performClick();}return true;
      case MotionEvent.ACTION_CANCEL:return true;default:return true;
    }}
    @Override public boolean performClick(){super.performClick();return true;}
  }
  static final class SheetViewer extends LinearLayout {
    final Activity a;final SheetPageView pageView;final LinearLayout nav;final TextView counter;final View previous,next;List<Picture> pages=Collections.emptyList();int current;boolean printOutput;
    SheetViewer(Activity a,boolean interactive){super(a);this.a=a;setOrientation(VERTICAL);pageView=new SheetPageView(a,interactive);addView(pageView,new LinearLayout.LayoutParams(-1,0,1));nav=row(a);previous=iconAction(a,"chevron-left","Previous sheet page",()->select(current-1));next=iconAction(a,"chevron-right","Next sheet page",()->select(current+1));counter=compactText(a,"",12,MainActivity.MUTED,true);counter.setGravity(Gravity.CENTER);placeIcon(nav,previous);nav.addView(counter,new LinearLayout.LayoutParams(0,touch(a),1));placeIcon(nav,next);if(interactive){View fit=button(a,"Fit",false,pageView::reset);fit.setContentDescription("Fit whole sheet");LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(touch(a),touch(a));lp.leftMargin=space(a,6);nav.addView(fit,lp);View plus=iconAction(a,"plus","Zoom in",()->pageView.zoomBy(1.5f));LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(touch(a),touch(a));pp.leftMargin=space(a,6);nav.addView(plus,pp);}addView(nav,new LinearLayout.LayoutParams(-1,touch(a)));nav.setVisibility(interactive?VISIBLE:GONE);}
    void setPages(List<Picture> pages,int index,boolean zoomReader){this.pages=pages;current=Math.max(0,Math.min(index,pages.size()-1));nav.setVisibility(zoomReader||pages.size()>1?VISIBLE:GONE);select(current);}
    void select(int idx){if(pages.isEmpty())return;current=Math.max(0,Math.min(idx,pages.size()-1));pageView.setPage(pages.get(current));counter.setText((current+1)+" / "+pages.size());counter.setContentDescription("Page "+(current+1)+" of "+pages.size()+(printOutput&&current==pages.size()-1?", reverse logo cover":""));previous.setEnabled(current>0);next.setEnabled(current<pages.size()-1);previous.setAlpha(current>0?1:.42f);next.setAlpha(current<pages.size()-1?1:.42f);}
  }
  static void openSheetZoom(Activity a,List<Picture> pages,int page){if(pages.isEmpty())return;Window w=new Window(a,"Script preview");w.root.removeView(w.scroll);SheetViewer viewer=new SheetViewer(a,true);w.root.addView(viewer,new LinearLayout.LayoutParams(-1,0,1));viewer.setPages(pages,page,true);}
  /** Same native viewer used by setup, Glossary and script reference. */
  static void renderViewerRoles(MainActivity h,LinearLayout parent,List<RoleLine> lines,CharacterViewer viewer){
    for(int k=0;k<TEAMS.length;k++){ArrayList<GrimoireData.Role> group=new ArrayList<>();for(RoleLine line:lines)if(line.team.equals(TEAMS[k]))group.add(publicRole(h.data,line));if(group.isEmpty())continue;add(parent,sectionHeading(h,LABELS[k],k>=5?"sparkles":"users",String.valueOf(group.size()),MainActivity.GOLD),shortLandscape(h)?3:12);viewer.rows(parent,group,true,viewer.abilities,r->CharacterPanel.showInWindow(h,r,null,null),null,null);}
  }
  static void showCharacterReference(Activity a,List<RoleLine> lines){
    Window win=new Window(a,"Character reference");if(a instanceof MainActivity){MainActivity h=(MainActivity)a;CharacterViewer viewer=new CharacterViewer(h,"reference",CharacterViewer.SINGLE,false);LinearLayout roster=column(a);Runnable redraw=()->{roster.removeAllViews();renderViewerRoles(h,roster,lines,viewer);viewer.animate(roster);};add(win.body,viewer.controls(redraw),0);add(win.body,roster,5);redraw.run();return;}
    for(int k=0;k<TEAMS.length;k++){ArrayList<RoleLine> group=new ArrayList<>();for(RoleLine line:lines)if(line.team.equals(TEAMS[k]))group.add(line);if(group.isEmpty())continue;add(win.body,sectionHeading(a,LABELS[k],k>=5?"sparkles":"users",String.valueOf(group.size()),MainActivity.GOLD),16);for(RoleLine role:group)add(win.body,detailRole(a,role),10);}
  }
  /** A real native team/role hierarchy, scaled as a whole to present an ordinary roster at a glance. */
  static final class RosterOverview extends ViewGroup {
    final Activity a;final LinearLayout roster;final int roleCount;int capHeight;float fittedScale=1f;int childW,childH,lastWidth=-1,lastCap=-1;
    RosterOverview(Activity a,List<RoleLine> lines,int initialCap){this(a,lines,initialCap,true);}
    RosterOverview(Activity a,List<RoleLine> lines,int initialCap,boolean abilities){super(a);this.a=a;roleCount=lines.size();capHeight=initialCap;roster=column(a);setClipChildren(false);setClipToPadding(false);roster.setClipChildren(false);addView(roster,new ViewGroup.LayoutParams(-1,-2));
      for(int k=0;k<TEAMS.length;k++){ArrayList<RoleLine> group=new ArrayList<>();for(RoleLine role:lines)if(TEAMS[k].equals(role.team))group.add(role);if(group.isEmpty())continue;
        LinearLayout headingRow=row(a);TextView heading=compactText(a,LABELS[k].toUpperCase(Locale.ROOT),11,MainActivity.GOLD,true);headingRow.addView(heading,new LinearLayout.LayoutParams(-2,dp(a,16)));View rule=new View(a);rule.setBackgroundColor(MainActivity.LINE);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,Math.max(1,dp(a,1)),1);rp.leftMargin=dp(a,7);headingRow.addView(rule,rp);TextView count=compactText(a,String.valueOf(group.size()),10,MainActivity.MUTED,false);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,dp(a,16));cp.leftMargin=dp(a,6);headingRow.addView(count,cp);add(roster,headingRow,k==0?0:4);
        LinearLayout left=column(a),right=column(a),pair=row(a);pair.setGravity(Gravity.TOP);int split=(group.size()+1)/2;for(int j=0;j<group.size();j++){LinearLayout col=j<split?left:right;add(col,overviewRole(a,group.get(j),abilities),1);}LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(a,7);pair.addView(left,lp);pair.addView(right,new LinearLayout.LayoutParams(0,-2,1));add(roster,pair,1);
      }
      setFocusable(true);setClickable(true);setContentDescription(roleCount+" character script overview. Open readable character reference.");setOnClickListener(v->showCharacterReference(a,lines));
    }
    void setCapHeight(int cap){cap=Math.max(dp(a,140),cap);if(cap!=capHeight){capHeight=cap;requestLayout();}}
    @Override protected void onMeasure(int ws,int hs){int width=MeasureSpec.getSize(ws);
      if(width!=lastWidth||capHeight!=lastCap||roster.isLayoutRequested()||childW<=0){int base=Math.max(width,dp(a,430));roster.measure(MeasureSpec.makeMeasureSpec(base,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));int baseH=Math.max(1,roster.getMeasuredHeight());boolean unusual=roleCount>32||baseH>dp(a,1050);
        int bestW=base,bestH=baseH;float bestFit=Math.min(1f,Math.min(width/(float)base,capHeight/(float)baseH)),bestScore=-1;
        if(!unusual){for(int candidate=base;candidate<=Math.max(base,dp(a,900));candidate+=Math.max(1,dp(a,40))){roster.measure(MeasureSpec.makeMeasureSpec(candidate,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));int h=Math.max(1,roster.getMeasuredHeight());float fit=Math.min(1f,Math.min(width/(float)candidate,capHeight/(float)h));float occupancy=candidate*fit/Math.max(1,width);float score=fit*(.85f+.15f*occupancy);if(score>bestScore){bestScore=score;bestFit=fit;bestW=candidate;bestH=h;}}}
        else bestFit=Math.min(1f,width/(float)base);
        childW=bestW;roster.measure(MeasureSpec.makeMeasureSpec(childW,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));childH=Math.max(1,roster.getMeasuredHeight());fittedScale=Math.max(.05f,Math.min(bestFit,unusual?width/(float)childW:capHeight/(float)childH));lastWidth=width;lastCap=capHeight;
      }setMeasuredDimension(resolveSize(width,ws),resolveSize(Math.max(1,(int)Math.ceil(childH*fittedScale)),hs));}
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){int left=Math.max(0,Math.round((getWidth()-childW*fittedScale)/2));roster.setPivotX(0);roster.setPivotY(0);roster.setScaleX(fittedScale);roster.setScaleY(fittedScale);roster.layout(left,0,left+childW,childH);}
  }
  static View overviewRole(Activity a,RoleLine role){return overviewRole(a,role,true);}
  static View overviewRole(Activity a,RoleLine role,boolean abilities){LinearLayout row=row(a);row.setGravity(Gravity.TOP);ImageView icon=new ImageView(a);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setImageBitmap(sampledRoleArt(a,role,dp(a,30),dp(a,30)));if(icon.getDrawable()==null&&a instanceof MainActivity host)RoleArtwork.bind(icon,host.data,role.raw);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(icon,new LinearLayout.LayoutParams(dp(a,30),dp(a,32)));
    LinearLayout text=column(a);text.setPadding(dp(a,4),0,0,0);boolean light=Color.red(MainActivity.BG)>160;int color=role.team.equals("minion")||role.team.equals("demon")?(light?0xff972b35:0xffffa1aa):role.team.equals("fabled")?(light?0xff87602b:0xffe8c27a):role.team.equals("loric")?(light?0xff477044:0xffacd498):role.team.equals("traveller")?(light?0xff76528b:0xffc9a5eb):(light?0xff245b85:0xffa7caff);
    TextView name=t(a,role.name,11,color,true);name.setIncludeFontPadding(false);name.setLineSpacing(0,1f);add(text,name,0);TextView ability=t(a,role.ability,10,MainActivity.TEXT,false);ability.setIncludeFontPadding(false);ability.setLineSpacing(0,1f);if(abilities)add(text,ability,0);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));if(a instanceof MainActivity){MainActivity h=(MainActivity)a;row.setFocusable(true);row.setClickable(true);row.setContentDescription("Read "+role.name+" character");row.setOnClickListener(v->CharacterPanel.showInWindow(h,publicRole(h.data,role),null,null));}return row;}
  static void catalogueDetail(View source,Activity a,GrimoireData data,JSONObject item,JSONArray result,String edition,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse){AdaptiveCataloguePane pane=AdaptiveCataloguePane.of(source);detail(a,data,item,result,edition,use,save,refresh,onUse,pane);}
  static void detail(Activity a,GrimoireData data,JSONObject item,JSONArray result,String edition,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse){detail(a,data,item,result,edition,use,save,refresh,onUse,null);}
  static void detail(Activity a,GrimoireData data,JSONObject item,JSONArray result,String edition,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse,AdaptiveCataloguePane pane){detail(a,data,item,result,edition,use,save,refresh,onUse,pane,GrimoireData.scriptIdentity(result));}
  static void detail(Activity a,GrimoireData data,JSONObject item,JSONArray result,String edition,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable refresh,Runnable onUse,AdaptiveCataloguePane pane,String paneKey){
    JSONObject metadata=meta(result);String name=metadata.optString("name",item.optString("name","Script"));Window p=pane!=null&&a instanceof MainActivity?new Window((MainActivity)a,"Script reference",pane,paneKey):new Window(a,"Script");if(pane==null&&a instanceof MainActivity){MainActivity h=(MainActivity)a;String channel=h.scriptsSaved?"scripts:saved":h.scriptsHomebrew?"scripts:homebrew":"scripts:discover";long ticket=AdaptiveCataloguePane.compactTicket(h,channel,paneKey);if(ticket>0)p.onDismiss(()->AdaptiveCataloguePane.closeCompact(h,channel,paneKey,ticket));}
    List<RoleLine> lines=roleLines(data,result);
    View primaryLogo=scriptLogo(a,name,edition);primaryLogo.setContentDescription(name);int heroH=Math.min(detailHeroHeight(a,primaryLogo,p.body),dp(a,pane!=null?122:Math.min(175,Math.max(128,a.getResources().getConfiguration().screenHeightDp*.20f))));if(shortLandscape(a))heroH=Math.min(heroH,Math.round(64*a.getResources().getDisplayMetrics().density));if(!shortLandscape(a))p.body.addView(primaryLogo,new LinearLayout.LayoutParams(-1,heroH));
    String author=item.optString("author",metadata.optString("author",""));if(author.trim().isEmpty()&&edition!=null&&!edition.isEmpty())author="The Pandemonium Institute";String version=metadata.optString("catalogue_version");String info=(author.isEmpty()?"":author+"  ·  ")+inferType(data,result)+(version.isEmpty()?"":" · v"+version);TextView details=compactText(a,info,12,MainActivity.MUTED,false);details.setSingleLine(false);details.setMaxLines(3);details.setGravity(Gravity.CENTER);authorLink(details,author,a,data,use,save);
    int initialCap=Math.max(dp(a,170),a.getResources().getDisplayMetrics().heightPixels-dp(a,180)-heroH);LinearLayout viewerHeader=row(a),viewerBody=column(a);viewerHeader.setGravity(Gravity.CENTER_VERTICAL);viewerHeader.addView(details,new LinearLayout.LayoutParams(0,-2,1));final RosterOverview[] fitted={null};final Runnable[] redrawRoster={null};
    if(a instanceof MainActivity){MainActivity h=(MainActivity)a;CharacterViewer viewer=new CharacterViewer(h,shortLandscape(a)?"script-short-landscape":pane!=null?"script-tablet":"script",pane!=null||shortLandscape(a)?CharacterViewer.DOUBLE:CharacterViewer.FITTED,true);
      Runnable redraw=()->{viewerBody.removeAllViews();fitted[0]=null;if(viewer.mode==CharacterViewer.FITTED){fitted[0]=new RosterOverview(a,lines,initialCap,viewer.abilities);add(viewerBody,fitted[0],0);}else renderViewerRoles(h,viewerBody,lines,viewer);viewer.animate(viewerBody);};
      redrawRoster[0]=redraw;LinearLayout controls=viewer.controls(redraw);LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(CharacterViewer.compactWidth(h),touch(a));vp.leftMargin=dp(a,6);viewerHeader.addView(controls,vp);redraw.run();
    }else{fitted[0]=new RosterOverview(a,lines,initialCap);add(viewerBody,fitted[0],0);}
    if(shortLandscape(a)){LinearLayout heroStrip=row(a);heroStrip.setGravity(Gravity.CENTER_VERTICAL);heroStrip.addView(primaryLogo,new LinearLayout.LayoutParams(0,heroH,1.05f));LinearLayout.LayoutParams infoParams=new LinearLayout.LayoutParams(0,-2,1.6f);infoParams.leftMargin=dp(a,6);heroStrip.addView(viewerHeader,infoParams);add(p.body,heroStrip,0);}else add(p.body,viewerHeader,2);add(p.body,viewerBody,shortLandscape(a)?3:7);
    Runnable fitRoster=()->{int viewport=p.scroll.getHeight();RosterOverview overview=fitted[0];if(viewport>0&&overview!=null){int chrome=shortLandscape(a)?Math.max(primaryLogo.getMeasuredHeight(),viewerHeader.getMeasuredHeight()):primaryLogo.getMeasuredHeight()+viewerHeader.getMeasuredHeight();int available=viewport-p.body.getPaddingTop()-chrome-dp(a,13);overview.setCapHeight(available);}};p.scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->fitRoster.run());viewerBody.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->fitRoster.run());p.scroll.post(fitRoster);
    if(a instanceof MainActivity&&saved(data,result)){HomebrewCatalog localArt=new HomebrewCatalog(data);int missing=localArt.missingScriptArt(result);if(missing>0){final TextView[] retry={null};retry[0]=button(a,"Retain "+missing+" character icons offline",false,()->{retry[0].setEnabled(false);retry[0].setText("Retaining artwork…");localArt.retainScriptArt(result).whenComplete((failed,error)->a.runOnUiThread(()->{if(!p.showing())return;if(redrawRoster[0]!=null)redrawRoster[0].run();int left=localArt.missingScriptArt(result);retry[0].setText(left==0?"Artwork saved offline":left+" icons unavailable · Retry");retry[0].setEnabled(left>0); }));});IconGlyph.apply(retry[0],"download",MainActivity.TEXT,18,true);add(p.body,retry[0],7);}}
    String source=canonicalSource(metadata),notes=metadata.optString("notes");DescriptionBlock noteSection=new DescriptionBlock(a);
    if(notes.isEmpty()&&source.isEmpty())noteSection.setVisibility(View.GONE);else if(notes.isEmpty())noteSection.setStatus(definitelyOffline(a)?"No saved notes":"Loading script notes…",null);else noteSection.setNotes(notes);
    JSONArray tags=tagLabels(metadata.opt("tags"));if(tags.length()>0){add(p.body,sectionHeading(a,"Tags","bookmark","",MainActivity.GOLD),14);TagWrap chips=new TagWrap(a);for(int i=0;i<tags.length();i++){String tag=tags.optString(i);if(!tag.isEmpty())chips.append(tag);}add(p.body,chips,7);}
    final BotcPublicDetails[] remote={null};
    JSONArray rules=metadata.optJSONArray("bootlegger");if(rules!=null&&rules.length()>0){add(p.body,sectionHeading(a,"Custom setup","triangle-alert","",MainActivity.GOLD),14);LinearLayout ruleGroup=column(a);ruleGroup.setPadding(dp(a,10),dp(a,7),dp(a,10),dp(a,8));ruleGroup.setBackground(shape(a,MainActivity.SURFACE,MainActivity.LINE,10));for(int i=0;i<rules.length();i++){if(i>0){ruleGroup.addView(sectionRule(a));}TextView rule=t(a,"• "+rules.optString(i),13,MainActivity.TEXT,false);rule.setPadding(0,dp(a,6),0,dp(a,6));add(ruleGroup,rule,0);}add(p.body,ruleGroup,7);}
    add(p.body,noteSection,20);
    if(a instanceof MainActivity){try{java.net.URI homebrew=HomebrewCatalog.exportUri(metadata.optString("catalogue_url"));if(homebrew.getPath().startsWith("/s/")){TextView credit=button(a,"botchomebrew.wiki · Source",false,()->((MainActivity)a).openSite(homebrew.toString()));IconGlyph.apply(credit,"external-link",MainActivity.TEXT,18,true);add(p.body,credit,8);}}catch(RuntimeException ignored){}}
    String wikiEdition=WikiUi.editionTitle(edition);if(a instanceof MainActivity&&wikiEdition!=null){TextView wiki=button(a,"Open in Wiki",false,()->WikiUi.open((MainActivity)a,wikiEdition));IconGlyph.apply(wiki,"book-open",MainActivity.TEXT,18,true);add(p.body,wiki,12);}
    if(!source.isEmpty()||item.optJSONArray("comments")!=null){TextView comments=compactText(a,"View comments",12,MainActivity.MUTED,false);comments.setGravity(Gravity.CENTER);IconGlyph.apply(comments,"material:chat",MainActivity.MUTED,16,true);comments.setContentDescription("View public script comments");comments.setPadding(dp(a,6),dp(a,6),dp(a,6),dp(a,6));comments.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,MainActivity.PANEL,MainActivity.LINE,8),null));comments.setFocusable(true);comments.setOnClickListener(v->showComments(a,source,metadata.optString("catalogue_version"),remote[0],item.optJSONArray("comments")));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,touch(a));cp.topMargin=dp(a,18);p.body.addView(comments,cp);
      if(!source.isEmpty()&&!definitelyOffline(a)){
        Runnable[] loadNotes=new Runnable[1];loadNotes[0]=()->{if(metadata.optString("notes").isEmpty())noteSection.setStatus("Loading script notes…",null);String versionWanted=metadata.optString("catalogue_version");IO.execute(()->{try{BotcPublicDetails page=BotcPublicDetails.fetch(source,versionWanted);a.runOnUiThread(()->{if(!p.showing())return;remote[0]=page;if(!page.notes.isEmpty()){noteSection.setNotes(page.notes);GrimoireData.put(metadata,"notes",page.notes);}else if(metadata.optString("notes").isEmpty()){noteSection.setStatus("No notes for this version.",null);}noteSection.setVisibility(View.VISIBLE);comments.setText("View comments ("+page.comments.size()+")");IconGlyph.apply(comments,"material:chat",MainActivity.MUTED,16,true);});}catch(Exception e){a.runOnUiThread(()->{if(!p.showing())return;if(metadata.optString("notes").isEmpty()){noteSection.setStatus("Notes unavailable · Tap to retry",()->loadNotes[0].run());} });}});};loadNotes[0].run();
      }
    }
    boolean narrowDetail=pane!=null&&pane.detailWidth<dp(a,350);LinearLayout footer=narrowDetail?column(a):row(a);footer.setPadding(dp(a,8),dp(a,7),dp(a,8),dp(a,7));footer.setBackground(shape(a,MainActivity.SURFACE,MainActivity.LINE,16));footer.setElevation(dp(a,8));if(pane!=null)footer.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
    Button useScript=button(a,"Use script",true,()->{if(!(a instanceof MainActivity)){p.dismiss();if(onUse!=null)onUse.run();}if(edition!=null&&!edition.isEmpty()&&a instanceof MainActivity)((MainActivity)a).useOfficialEdition(edition);else use.accept(result);});
    useScript.setPadding(space(a,4),0,space(a,4),0);footer.addView(useScript,narrowDetail?new LinearLayout.LayoutParams(-1,touch(a)):pane!=null?new LinearLayout.LayoutParams(dp(a,176),touch(a)):new LinearLayout.LayoutParams(0,touch(a),2));LinearLayout detailActions=narrowDetail?row(a):footer;if(narrowDetail){detailActions.setGravity(Gravity.END);LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,touch(a));ap.topMargin=dp(a,4);footer.addView(detailActions,ap);}for(View action:new View[]{saveIcon(a,data,result,save,refresh),iconAction(a,"material:share","Share script",()->share(a,data,result)),iconAction(a,"material:open_in_new","Open script",()->openScript(a,data,result))}){LinearLayout.LayoutParams ap=pane!=null?new LinearLayout.LayoutParams(touch(a),touch(a)):new LinearLayout.LayoutParams(0,touch(a),1);ap.leftMargin=space(a,8);detailActions.addView(action,ap);}

    LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,-2);fp.setMargins(dp(a,12),shortLandscape(a)?dp(a,2):dp(a,5),dp(a,12),shortLandscape(a)?dp(a,3):dp(a,9));p.root.addView(footer,fp);
  }
  static void showComments(Activity a,String source,String version,BotcPublicDetails cached,JSONArray inline){
    Window w=new Window(a,"Comments",true);TextView status=t(a,"Loading public comments…",13,MainActivity.MUTED,false);add(w.body,status,2);
    Consumer<List<BotcPublicDetails.Comment>> show=messages->{if(!w.d.isShowing())return;w.body.removeAllViews();if(messages.isEmpty()){add(w.body,t(a,"No public comments for this version.",15,MainActivity.MUTED,false),6);return;}for(BotcPublicDetails.Comment message:messages){LinearLayout card=column(a);card.setPadding(dp(a,12),dp(a,10),dp(a,12),dp(a,10));card.setBackground(shape(a,MainActivity.SURFACE,MainActivity.LINE,12));boolean hasAuthor=!message.author.trim().isEmpty();if(hasAuthor)add(card,t(a,message.author,13,MainActivity.GOLD,true),0);TextView text=t(a,message.body,15,MainActivity.TEXT,false);text.setTextIsSelectable(true);add(card,text,hasAuthor?5:0);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.topMargin=space(a,8);cp.leftMargin=space(a,8)*message.depth;w.body.addView(card,cp);}};
    ArrayList<BotcPublicDetails.Comment> localComments=new ArrayList<>();if(inline!=null)for(int i=0;i<Math.min(inline.length(),200);i++){Object obj=inline.opt(i);String message=obj instanceof JSONObject?((JSONObject)obj).optString("text",((JSONObject)obj).optString("body")):obj instanceof String?(String)obj:"";String author="";int depth=0;if(obj instanceof JSONObject){JSONObject j=(JSONObject)obj;author=j.optString("username");Object user=j.opt("author");if(user instanceof JSONObject)author=((JSONObject)user).optString("username",((JSONObject)user).optString("name",author));else if(user instanceof String)author=(String)user;depth=j.optInt("depth");}if(!message.isEmpty())localComments.add(new BotcPublicDetails.Comment(author,cleanNote(message),depth));}
    if(cached!=null){show.accept(cached.entries);return;}if(source.isEmpty()){show.accept(localComments);return;}
    Runnable[] task=new Runnable[1];task[0]=()->{status.setText("Loading public comments…");IO.execute(()->{try{BotcPublicDetails page=BotcPublicDetails.fetch(source,version);a.runOnUiThread(()->show.accept(page.entries));}catch(Exception e){a.runOnUiThread(()->{if(!w.d.isShowing())return;if(!localComments.isEmpty()){show.accept(localComments);add(w.body,t(a,"Showing available comments · Live refresh unavailable",12,MainActivity.MUTED,false),6);return;}w.body.removeAllViews();add(w.body,t(a,"Public comments are unavailable. Check your connection and retry.",14,MainActivity.MUTED,false),6);add(w.body,button(a,"Retry",false,()->{w.body.removeAllViews();add(w.body,status,2);task[0].run();}),10);});}});};task[0].run();
  }
  // Text and actions are local. Only the artwork should wait for a bitmap.
  static final class SavedCatalogueRow extends LinearLayout {
    boolean inlineList;
    SavedCatalogueRow(Activity a){super(a);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);}
  }
  public static void savedInline(Activity a,GrimoireData data,LinearLayout host,Consumer<JSONArray> use,Consumer<JSONArray> save,Runnable manage){
    AdaptiveCataloguePane pane=a instanceof MainActivity?AdaptiveCataloguePane.mount((MainActivity)a,host,"scripts:saved","Saved script reference"):null;if(pane!=null)host=pane.list;
    EditText search=field(a,"Search your saved scripts");search.setSingleLine(true);boolean adaptiveSaved=a instanceof MainActivity;if(adaptiveSaved)search.setText(SAVED_QUERY.getOrDefault((MainActivity)a,""));LinearLayout controls=row(a);controls.addView(clearableField(a,search),new LinearLayout.LayoutParams(0,touch(a),1));View m=iconAction(a,"material:drag_handle","Manage saved scripts",manage);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(touch(a),touch(a));mp.leftMargin=space(a,6);controls.addView(m,mp);add(host,controls,2);
    TextView summary=t(a,"",12,MainActivity.MUTED,false);add(host,summary,4);
    ScrollView sc=HeroScrollView.catalogue(a,true,false);PanelScrollbars.style(sc);LinearLayout list=column(a);sc.addView(list,new ScrollView.LayoutParams(-1,-2));LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,0,1);sp.topMargin=dp(a,9);host.addView(sc,sp);if(a instanceof MainActivity)sc.setOnScrollChangeListener((v,x,y,ox,oy)->{((MainActivity)a).scriptsScrollOffset(y);if(adaptiveSaved)SAVED_SCROLL.put((MainActivity)a,y);});
    Runnable[] refresh=new Runnable[1];refresh[0]=()->{list.removeAllViews();ArrayList<JSONArray> scripts=new ArrayList<>();for(String ed:new String[]{"tb","bmr","snv"})if(officialSaved(data,ed))scripts.add(officialScript(data,ed));for(int i=0;i<data.library.length();i++){JSONArray script=data.library.optJSONArray(i);if(script!=null&&!sameOfficial(data,script,officialEdition(meta(script).optString("name"))))scripts.add(script);}
      scripts.sort(Comparator.comparingInt(script->{String ed=officialEdition(meta(script).optString("name"));String key=sameOfficial(data,script,ed)?ed:"saved:"+GrimoireData.scriptIdentity(script);int i=data.scriptOrder.indexOf(key);return i<0?Integer.MAX_VALUE:i;}));
      int total=scripts.size();String filter=get(search).toLowerCase(Locale.ROOT);if(!filter.isEmpty())scripts.removeIf(script->!(meta(script).optString("name")+" "+meta(script).optString("author")).toLowerCase(Locale.ROOT).contains(filter));summary.setText(scripts.size()+" / "+total+" saved"+(filter.isEmpty()?" · Hold to reorder":""));if(scripts.isEmpty())add(list,t(a,total==0?"No saved scripts. Save favourites in Discover.":"No scripts match your search",16,MainActivity.MUTED,false),12);
      ReorderLayout reorder=a instanceof MainActivity&&filter.isEmpty()&&!scripts.isEmpty()?new ReorderLayout((MainActivity)a,1,84,true,((MainActivity)a)::commitVisibleOrder):null;
      if(reorder!=null)add(list,reorder,0);
      for(JSONArray script:scripts){JSONObject item=localItem(data,script);String title=meta(script).optString("name","Untitled"),edition=officialEdition(title),official=sameOfficial(data,script,edition)?edition:"";SavedCatalogueRow card=new SavedCatalogueRow(a);card.inlineList=pane!=null;card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(a,8),dp(a,5),dp(a,8),dp(a,5));card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff),shape(a,MainActivity.SURFACE,MainActivity.LINE,14),null));card.setFocusable(true);card.setContentDescription("Open "+title+", hold to reorder");
        AsyncCatalogueLogo logo=new AsyncCatalogueLogo(a,title,false,Color.red(MainActivity.BG)>160,data.reduceMotion,0);logo.setContainerCorner(14,8);logo.setVisibilityAnchor(card);card.addView(logo,new LinearLayout.LayoutParams(dp(a,narrowCard(a)?58:88),-1));LinearLayout info=column(a);info.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(0,-1,1);ip.leftMargin=space(a,8);ip.rightMargin=space(a,8);card.addView(info,ip);
        TextView name=compactText(a,title,14,MainActivity.TEXT,true);name.setSingleLine(false);name.setMaxLines(2);name.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);name.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);add(info,name,0);String author=item.optString("author");if(author.isEmpty()&&!official.isEmpty())author="The Pandemonium Institute";if(!author.isEmpty()){TextView byline=compactText(a,author,11,MainActivity.MUTED,false);authorLink(byline,author,a,data,use,save);add(info,byline,2);}String version=item.optString("version");add(info,compactText(a,inferType(data,script)+(version.isEmpty()?"":" · v"+version),10,MainActivity.MUTED,false),2);
        if(pane==null){card.addView(iconAction(a,"material:share","Share "+title,()->share(a,data,script)),new LinearLayout.LayoutParams(touch(a),touch(a)));card.addView(saveIcon(a,data,script,save,refresh[0]),new LinearLayout.LayoutParams(touch(a),touch(a)));}card.setOnClickListener(v->catalogueDetail(card,a,data,item,script,official,use,save,refresh[0],null));if(pane!=null){String selection=GrimoireData.scriptIdentity(script);pane.register(selection,card);pane.restore(selection,()->catalogueDetail(card,a,data,item,script,official,use,save,refresh[0],null));}else if(a instanceof MainActivity){MainActivity h=(MainActivity)a;String selection=GrimoireData.scriptIdentity(script);AdaptiveCataloguePane.restoreCompact(h,card,"scripts:saved",selection,()->catalogueDetail(card,a,data,item,script,official,use,save,refresh[0],null));}press(a,card);

        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(a,84));cp.topMargin=space(a,8);if(reorder!=null){String key=!official.isEmpty()?official:"saved:"+GrimoireData.scriptIdentity(script);reorder.addTile(key,card,card,true);}else list.addView(card,cp);
      }

    };refresh[0].run();if(adaptiveSaved){MainActivity h=(MainActivity)a;int restoreY=SAVED_SCROLL.getOrDefault(h,0);sc.post(()->sc.scrollTo(0,restoreY));}Handler savedUi=new Handler(Looper.getMainLooper());watchText(search,()->{if(adaptiveSaved)SAVED_QUERY.put((MainActivity)a,get(search));savedUi.removeCallbacks(refresh[0]);savedUi.postDelayed(refresh[0],100);});
  }
  /** Public native A4 preview. Same page/zoom viewer, no PDF byte encoding required to inspect the print cover. */
  static void openSetupSheet(MainActivity a,GrimoireData data,JSONArray script){openPdfPreview(a,data,script,PdfExportOptions.digital(data),"Script sheet");}
  static void openPdfPreview(Activity a,GrimoireData data,JSONArray source,PdfExportOptions.Selection options){openPdfPreview(a,data,source,options,options.print()?"Print preview":"PDF preview");}
  static void openPdfPreview(Activity a,GrimoireData data,JSONArray source,PdfExportOptions.Selection options,String caption){
    Window w=new Window(a,caption);TextView status=t(a,"Preparing sheet…",15,MainActivity.MUTED,false);add(w.body,status,0);
    JSONArray snapshot=exportScript(source);List<RoleLine> roles=roleLines(data,snapshot);JSONObject metadata=GrimoireData.cloneObj(meta(snapshot));
    IO.execute(()->{try{List<Picture> pages=ScriptSheetPdf.preview(a,roles,metadata,options.theme,options.style,options.print());a.runOnUiThread(()->{if(!w.d.isShowing())return;if(pages.isEmpty()){status.setText("No sheet to display.");return;}w.root.removeView(w.scroll);SheetViewer viewer=new SheetViewer(a,true);viewer.printOutput=options.print();w.root.addView(viewer,new LinearLayout.LayoutParams(-1,0,1));viewer.setPages(pages,0,true);});}catch(Exception e){a.runOnUiThread(()->{if(w.d.isShowing())status.setText("Could not prepare sheet. Close and retry.");});}});
  }
  static void openScript(Activity a,GrimoireData data,JSONArray script){
    Window view=new Window(a,"Open script");TextView status=t(a,"Preparing script…",15,MainActivity.MUTED,false);add(view.body,status,0);String filename=safe(meta(script).optString("name","Script"));List<RoleLine> roles=roleLines(data,script);JSONObject metadata=meta(script);
    IO.execute(()->{try{byte[] bytes=pdfDocument(a,roles,metadata,data.pdfTheme,data.pdfStyle);Uri uri=ShareProvider.create(a,"application/pdf",filename+".pdf",bytes);a.runOnUiThread(()->{if(!view.d.isShowing())return;showPdfFallback(a,view,uri,bytes,filename);});}catch(Exception e){a.runOnUiThread(()->status.setText("Could not prepare script. Please retry."));}});
  }
  static void showPdfFallback(Activity a,Window view,Uri uri,byte[] bytes,String filename){
    view.body.removeAllViews();try{
      android.os.ParcelFileDescriptor fd=a.getContentResolver().openFileDescriptor(uri,"r");android.graphics.pdf.PdfRenderer renderer=new android.graphics.pdf.PdfRenderer(fd);int count=renderer.getPageCount();ImageView art=new ImageView(a);art.setAdjustViewBounds(true);art.setScaleType(ImageView.ScaleType.FIT_CENTER);add(view.body,art,0);TextView page=t(a,"",13,MainActivity.MUTED,false);page.setGravity(Gravity.CENTER);add(view.body,page,6);int[] current={0};Runnable redraw=()->{try(android.graphics.pdf.PdfRenderer.Page p=renderer.openPage(current[0])){int width=Math.min(1440,Math.max(500,a.getResources().getDisplayMetrics().widthPixels));Bitmap b=Bitmap.createBitmap(width,Math.round(width*(p.getHeight()/(float)p.getWidth())),Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE);p.render(b,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);art.setImageBitmap(b);page.setText((current[0]+1)+" / "+count);view.scroll.scrollTo(0,0);}catch(Exception e){page.setText("Page could not load");}};
      LinearLayout nav=row(a);pair(nav,button(a,"Previous",false,()->{if(current[0]>0){current[0]--;redraw.run();}}),button(a,"Next",false,()->{if(current[0]+1<count){current[0]++;redraw.run();}}));add(view.body,nav,6);add(view.body,button(a,"Share script",false,()->ShareProvider.share(a,"application/pdf",filename+".pdf",bytes)),8);view.d.setOnDismissListener(d->renderer.close());redraw.run();
    }catch(Exception e){add(view.body,t(a,"No PDF reader installed. You may still share the script.",14,MainActivity.TEXT,false),0);add(view.body,button(a,"Share script",true,()->ShareProvider.share(a,"application/pdf",filename+".pdf",bytes)),8);}
  }

  static final Set<String> META_KEYS=new HashSet<>(Arrays.asList("id","name","author","logo","hideTitle","background","almanac","bootlegger","firstNight","otherNight","script_type","notes","tags","catalogue_id","catalogue_version","score"));
  static final Set<String> ROLE_KEYS=new HashSet<>(Arrays.asList("id","name","team","ability","image","edition","flavor","reminders","remindersGlobal","globalReminders","firstNight","otherNight","firstNightReminder","otherNightReminder","setup","jinxes","special","creator","source_url","icon_credit"));
  static JSONObject meta(JSONArray arr){for(int i=0;i<arr.length();i++){JSONObject o=arr.optJSONObject(i);if(o!=null&&"_meta".equals(o.optString("id")))return o;}return new JSONObject();}
  static JSONArray prependMeta(JSONArray arr,JSONObject m){JSONArray out=new JSONArray();try{m.put("id","_meta");}catch(Exception ignored){}out.put(m);for(int i=0;i<arr.length();i++)if(!"_meta".equals(GrimoireData.idOf(arr.opt(i))))out.put(arr.opt(i));return out;}
  static JSONArray cleanStrings(JSONArray a){JSONArray b=new JSONArray();if(a!=null)for(int i=0;i<Math.min(a.length(),250);i++)if(a.opt(i) instanceof String)b.put(a.opt(i));return b;}
  static Object cleanField(String k,Object v,boolean isMeta){
    if(k.equals("script_type"))return v instanceof String&&(v.equals("Full")||v.equals("Teensyville"))?v:null;
    if(v instanceof String||v instanceof Boolean||v instanceof Number)return v;
    if(!(v instanceof JSONArray))return null;JSONArray a=(JSONArray)v;
    if((k.equals("jinxes")||k.equals("special"))&&!isMeta){
      JSONArray out=new JSONArray();Set<String> keys=k.equals("jinxes")?new HashSet<>(Arrays.asList("id","reason")):new HashSet<>(Arrays.asList("name","type","time","value","global"));
      for(int i=0;i<Math.min(a.length(),250);i++){JSONObject x=a.optJSONObject(i);if(x==null)continue;JSONObject y=new JSONObject();for(String field:keys){Object val=x.opt(field);if(val instanceof String||val instanceof Number||val instanceof Boolean)try{y.put(field,val);}catch(Exception ignored){}}out.put(y);}return out;
    }
    if(Arrays.asList("tags","image","bootlegger","firstNight","otherNight","reminders","remindersGlobal","globalReminders").contains(k))return cleanStrings(a);return null;
  }
  public static JSONArray publicOnly(JSONArray source){
    JSONArray out=new JSONArray();if(source==null)return out;
    for(int i=0;i<Math.min(source.length(),250);i++){Object e=source.opt(i);if(e instanceof String){out.put(e);continue;}if(!(e instanceof JSONObject))continue;JSONObject o=(JSONObject)e;if(!(o.opt("id") instanceof String))continue;boolean isMeta="_meta".equals(o.optString("id"));
      JSONObject clean=new JSONObject();for(String k:isMeta?META_KEYS:ROLE_KEYS){Object value=cleanField(k,o.opt(k),isMeta);if(value!=null)try{clean.put(k,value);}catch(Exception ignored){}}
      out.put(clean);
    }return out;
  }
  static JSONArray exportScript(JSONArray source){JSONArray result=publicOnly(source);JSONObject m=meta(result);for(String key:new String[]{"catalogue_id","catalogue_version","score","tags"})m.remove(key);return result;}
  static String safe(String name){String s=name.replaceAll("[^A-Za-z0-9 ._()\u002D]","").trim();if(s.isEmpty())s="Clocktower script";return s.substring(0,Math.min(75,s.length()));}
  public static void share(Activity a,GrimoireData data,JSONArray source){
    JSONArray script=exportScript(source);JSONObject m=meta(script);String name=m.optString("name","Clocktower script"),filename=safe(name);
    MainActivity host=(MainActivity)a;
    host.openBottom("Share script",680,container->{
      LinearLayout body=column(a);body.setPadding(0,dp(a,4),0,dp(a,8));
      ScrollView scroll=host.scroll(body);scroll.setFillViewport(false);
      container.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
      TextView scriptTitle=t(a,name,16,MainActivity.TEXT,true);scriptTitle.setMaxLines(1);scriptTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);add(body,scriptTitle,0);
      final byte[] json=script.toString().getBytes(StandardCharsets.UTF_8);
      PdfExportOptions options=new PdfExportOptions(data);
      LinearLayout customize=column(a);customize.setTag("share-pdf-options");customize.setBackground(host.bg(MainActivity.PANEL,MainActivity.LINE,12));customize.setPadding(dp(a,8),dp(a,7),dp(a,8),dp(a,8));customize.setVisibility(View.GONE);
      final Runnable[] repaint={()->{}};
      SharePdfSummary summary=new SharePdfSummary(host,()->{
        boolean expand=customize.getVisibility()!=View.VISIBLE;customize.setVisibility(expand?View.VISIBLE:View.GONE);
        host.refitActiveSheet(body);repaint[0].run();
      });
      repaint[0]=()->{summary.update(options.selection(),customize.getVisibility()==View.VISIBLE);if(customize.isShown())host.refitActiveSheet(body);};
      repaint[0].run();add(body,summary,7);add(customize,options.content(a,repaint[0]),0);add(body,customize,5);

      // Preview and the official tool are secondary destinations, independent of the JSON/PDF action strip.
      LinearLayout secondary=host.row();TextView preview=host.pill("Preview PDF",false,()->openPdfPreview(a,data,script,options.selection()));preview.setContentDescription("Preview PDF");preview.setTag("share-preview");
      TextView tool=host.pill("Open Script Tool",false,()->open(a,"https://script.bloodontheclocktower.com/"));tool.setContentDescription("Open official Script Tool");tool.setTag("share-script-tool");IconGlyph.apply(tool,"external-link",MainActivity.TEXT,17,true);
      for(TextView action:new TextView[]{preview,tool}){action.setPadding(dp(a,3),0,dp(a,3),0);host.fitLine(action,9,13);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,touch(a),1);if(secondary.getChildCount()>0)p.leftMargin=dp(a,6);secondary.addView(action,p);}
      add(body,secondary,8);
      TextView info=t(a,"",13,MainActivity.MUTED,false);info.setVisibility(View.GONE);add(body,info,4);

      TextView pdf=host.pill("Share",true,()->{});pdf.setTag("share-pdf-action");pdf.setContentDescription("Share PDF");IconGlyph.apply(pdf,"share-2",MainActivity.ON_ACCENT,20,true);host.fitLine(pdf,11,15);
      pdf.setOnClickListener(v->{host.haptic();PdfExportOptions.Selection selected=options.selection();pdf.setEnabled(false);info.setVisibility(View.VISIBLE);host.refitActiveSheet(body);info.setText(selected.print()?"Preparing duplex print sheet…":"Preparing PDF…");
        // Snapshot only public roles and choices before worker dispatch; never access current game secrets.
        List<RoleLine> roles=roleLines(data,script);JSONObject metadata=GrimoireData.cloneObj(meta(script));String output=filename+selected.suffix()+".pdf";
        IO.execute(()->{try{byte[] bytes=pdfDocument(a,roles,metadata,selected.theme,selected.style,selected.print());a.runOnUiThread(()->{if(container.isAttachedToWindow()){pdf.setEnabled(true);info.setText("PDF ready");ShareProvider.share(a,"application/pdf",output,bytes);}});}catch(Exception e){a.runOnUiThread(()->{if(container.isAttachedToWindow()){pdf.setEnabled(true);info.setText("Could not generate PDF.");}});}});
      });
      TextView copy=ShareActions.json(host,"Copy JSON","Copy JSON text","copy",()->{ClipboardManager cm=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);if(cm==null){toast(a,"Clipboard unavailable");return;}cm.setPrimaryClip(ClipData.newPlainText(name+" · public script",script.toString()));toast(a,"Public JSON copied");});
      copy.setTag("share-copy-json");
      TextView shareJson=ShareActions.json(host,"Share JSON","Share JSON file","file-up",()->ShareProvider.share(a,"application/json",filename+".json",json));shareJson.setTag("share-json-action");
      // Fixed, always reachable primary action row. Only the configuration body scrolls.
      LinearLayout footer=host.row();footer.setTag("share-action-strip");footer.setPaddingRelative(0,dp(a,6),PanelScrollbars.gutterPx(footer),dp(a,6));
      int barHeight=shortLandscape(a)?host.touchSize():Math.max(touch(a),dp(a,54));
      int compactWidth=Math.max(host.touchSize(),Math.min(dp(a,82),dp(a,Math.max(48,(host.sheetWidthEstimateDp()-108)/2))));
      footer.addView(copy,new LinearLayout.LayoutParams(compactWidth,barHeight));
      LinearLayout.LayoutParams jsonSize=new LinearLayout.LayoutParams(compactWidth,barHeight);jsonSize.leftMargin=dp(a,5);footer.addView(shareJson,jsonSize);
      LinearLayout.LayoutParams primary=new LinearLayout.LayoutParams(0,barHeight,1);primary.leftMargin=dp(a,7);footer.addView(pdf,primary);
      container.addView(footer);
    });
  }
  /**
   * Public sheet QR. Only script name and official IDs leave the device (in the
   * QR text). Scripts containing public mechanics overrides must use JSON/PDF.
   */
  public static void qr(MainActivity h,GrimoireData data,JSONArray source){qr(h,data,source,false);}
  public static void qrFromSetup(MainActivity h,GrimoireData data,JSONArray source){qr(h,data,source,true);}
  private static void qr(MainActivity h,GrimoireData data,JSONArray source,boolean fromSetup){
    JSONArray script=publicOnly(source);JSONObject meta=meta(script);
    ArrayList<String> ids=new ArrayList<>();boolean representable=true;
    JSONArray boot=meta.optJSONArray("bootlegger");
    if(boot!=null&&boot.length()>0)representable=false;
    if(meta.has("firstNight")||meta.has("otherNight"))representable=false;
    for(int i=0;i<script.length();i++){
      Object x=script.opt(i);String id=GrimoireData.idOf(x);
      if(id.isEmpty()||id.equals("_meta"))continue;
      GrimoireData.Role known=data.official.get(id);
      if(known==null){representable=false;break;}
      if(x instanceof JSONObject&&((JSONObject)x).length()>1){representable=false;break;}
      if(!ids.contains(id))ids.add(id);
    }
    if(!representable||ids.isEmpty()){
      qrFallback(h,data,script,"Custom characters or rules need JSON / PDF.",fromSetup);return;
    }
    final ImageView qr;
    try{qr=ThemedQr.image(h,PublicSheetQR.url(meta.optString("name","Clocktower script"),ids),720,"Public character-sheet QR");}
    catch(Exception e){qrFallback(h,data,script,"This script is too large to encode.",fromSetup);return;}
    if(fromSetup){h.showPrivateOverlay((frame,done)->renderQrPage(h,frame,qr,meta,ids.size(),done,true));return;}
    data.covered=true;data.save();h.resetRoot("private");h.root.setBackgroundColor(MainActivity.BG);
    renderQrPage(h,h.root,qr,meta,ids.size(),h::returnToGrimoire,false);
  }
  private static void renderQrPage(MainActivity h,FrameLayout frame,ImageView qr,JSONObject meta,int count,Runnable done,boolean fromSetup){
    LinearLayout base=h.vertical();base.setGravity(Gravity.CENTER_HORIZONTAL);
    base.setPadding(h.dp(16),h.dp(15),h.dp(16),h.dp(12));frame.addView(base,new FrameLayout.LayoutParams(-1,-1));
    TextView eye=h.text("PUBLIC SCRIPT",11,MainActivity.GOLD,false);eye.setLetterSpacing(.13f);eye.setGravity(Gravity.CENTER);h.add(base,eye,-1,24,6);
    TextView title=h.title(meta.optString("name","Character sheet"),23);title.setGravity(Gravity.CENTER);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);h.add(base,title,-1,-2,10);
    FrameLayout well=new FrameLayout(h);well.addView(qr,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));base.addView(well,new LinearLayout.LayoutParams(-1,0,1));
    TextView detail=h.text(count+" characters · Scan to open the role sheet",12,MainActivity.MUTED,false);detail.setGravity(Gravity.CENTER);h.add(base,detail,-1,-2,11);
    h.add(base,h.pill(fromSetup?"Done":"Return to grimoire",true,done),-1,48,fromSetup?0:3);
    if(!fromSetup)h.add(base,h.pill("Cover",false,()->{h.returnFromShow=null;h.data.covered=true;h.data.save();h.showCover();}),-1,48,0);
  }
  /**
   * Local-only representation of Skateside/pocket-grimoire upstream export.js schema.
   * The upstream hosted QR endpoint transmits live game state; intentionally not used.
   * Since The Grim importer has not been exercised, this is explicitly a JSON export,
   * not a claimed interoperable player QR or full Pocket Grimoire backup.
   */
  public static void exportGame(MainActivity h,GrimoireData data){
    if(data.players.isEmpty()){h.toast("No active game");return;}
    h.openBottom("Private game export",430,root->{LinearLayout detail=h.vertical();root.addView(h.scroll(detail),new LinearLayout.LayoutParams(-1,0,1));
      h.add(detail,h.text("The Grim format",18,MainActivity.GOLD,true),-1,-2,7);h.add(detail,h.text("Contains script name, player names, deaths and visible character tokens. No notes or reminders. Import not verified.",14,MainActivity.TEXT,false),-1,-2,12);
      h.add(detail,h.pill("Share private JSON",true,()->{
        JSONObject export=grimExport(data);byte[] bytes=export.toString().getBytes(StandardCharsets.UTF_8);
        h.closeSheet();data.covered=true;data.save();h.showCover();ShareProvider.share(h,"application/json",safe(data.scriptName)+"-grim.json",bytes);
      }),-1,48,8);
      h.add(detail,h.pill("Cancel",false,h::closeSheet),-1,48,0);
    });
  }
  static JSONObject grimExport(GrimoireData data){
    JSONObject game=new JSONObject();JSONArray players=new JSONArray();
    GrimoireData.put(game,"script",data.scriptName);GrimoireData.put(game,"date",java.time.Instant.now().toString());GrimoireData.put(game,"day",Math.max(1,data.day));
    for(GrimoireData.Player p:data.players){JSONObject item=new JSONObject(),role=new JSONObject();GrimoireData.Role shown=data.displayRole(p);GrimoireData.put(role,"id",shown==null?p.perceived:shown.id);
      GrimoireData.put(item,"tokens",new JSONArray());GrimoireData.put(item,"name",p.name);GrimoireData.put(item,"me",false);GrimoireData.put(item,"dead",p.dead);GrimoireData.put(item,"id",p.uid);GrimoireData.put(item,"suspectedRole",role);players.put(item);}
    GrimoireData.put(game,"players",players);return game;
  }
  private static void qrFallback(MainActivity h,GrimoireData data,JSONArray script,String reason,boolean fromSetup){
    Runnable dismiss=fromSetup?h::dismissUserSheet:h::closeSheet;
    h.openBottom("Script QR unavailable",300,root->{h.add(root,h.text(reason,16,MainActivity.TEXT,false),-1,-2,12);h.add(root,h.pill("Share JSON / PDF",true,()->{dismiss.run();share(h,data,script);}),-1,48,8);h.add(root,h.pill("Cancel",false,dismiss),-1,48,0);});
  }
  static final class RoleLine{final String id,name,team,ability;final JSONObject raw;RoleLine(String id,String n,String t,String a){this(id,n,t,a,new JSONObject());}RoleLine(String id,String n,String t,String a,JSONObject raw){this.id=id;name=n;team=t;ability=a;this.raw=GrimoireData.cloneObj(raw);}}
  static GrimoireData.Role publicRole(GrimoireData data,RoleLine line){GrimoireData.Role known=data.official.get(line.id);JSONObject raw=known==null?new JSONObject():GrimoireData.cloneObj(known.raw);Iterator<String> it=line.raw.keys();while(it.hasNext()){String k=it.next();GrimoireData.put(raw,k,line.raw.opt(k));}GrimoireData.put(raw,"id",line.id);GrimoireData.put(raw,"name",line.name);GrimoireData.put(raw,"team",line.team);GrimoireData.put(raw,"ability",line.ability);return new GrimoireData.Role(raw);}
  static List<RoleLine> roleLines(GrimoireData data,JSONArray script){
    List<RoleLine> out=new ArrayList<>();for(int i=0;i<script.length();i++){
      Object x=script.opt(i);String id=GrimoireData.idOf(x);if(id.isEmpty()||id.equals("_meta"))continue;
      // Only the official public catalogue plus explicit script override, never data.roles (which can contain current session overrides).
      GrimoireData.Role r=data.official.get(id);JSONObject o=x instanceof JSONObject?(JSONObject)x:new JSONObject();
      String name=o.optString("name",r==null?id:r.name),team=o.optString("team",r==null?"other":r.team),ability=o.optString("ability",r==null?"Refer to the script character definition.":r.ability);
      if(!Arrays.asList(TEAMS).contains(team))team="other";
      out.add(new RoleLine(id,name,team,ability,o));
    }return out;
  }
  static byte[] pdfDocument(Activity a,List<RoleLine> roles,JSONObject meta)throws IOException{
    if(a instanceof MainActivity){GrimoireData data=((MainActivity)a).data;return pdfDocument(a,roles,meta,data.pdfTheme,data.pdfStyle);}return pdfDocument(a,roles,meta,"light","simple");
  }
  static byte[] pdfDocument(Activity a,List<RoleLine> roles,JSONObject meta,String theme,String style)throws IOException{return ScriptSheetPdf.render(a,roles,meta,theme,style);}
  static byte[] pdfDocument(Activity a,List<RoleLine> roles,JSONObject meta,String theme,String style,boolean print)throws IOException{return ScriptSheetPdf.render(a,roles,meta,theme,style,print);}

}

/** Pure Java QR construction, independently round-trip tested with ZXing. */
final class PublicSheetQR {
 static String url(String name,List<String> ids)throws UnsupportedEncodingException{
   return "https://www.pocketgrimoire.co.uk/en_GB/sheet?name="+URLEncoder.encode(name,"UTF-8")+"&characters="+URLEncoder.encode(String.join(",",ids),"UTF-8");
 }
 static com.google.zxing.common.BitMatrix matrix(String payload,int size)throws com.google.zxing.WriterException{
   java.util.Map<com.google.zxing.EncodeHintType,Object> hints=new java.util.EnumMap<>(com.google.zxing.EncodeHintType.class);
   hints.put(com.google.zxing.EncodeHintType.ERROR_CORRECTION,com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M);
   hints.put(com.google.zxing.EncodeHintType.CHARACTER_SET,"UTF-8");
   hints.put(com.google.zxing.EncodeHintType.MARGIN,4);
   return new com.google.zxing.qrcode.QRCodeWriter().encode(payload,com.google.zxing.BarcodeFormat.QR_CODE,size,size,hints);
 }
}
