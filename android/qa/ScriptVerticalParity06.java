package com.pocketgrimoire.v2.nativeapp;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import static com.pocketgrimoire.v2.nativeapp.ScriptTools.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w411dp-h820dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
public class ScriptVerticalParity06 {
  void idle(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
  MainActivity app(){
    Context c=RuntimeEnvironment.getApplication();
    for(String k:Arrays.asList("pg_native_v2","nocturne_first_game_help","nocturne_ui_personalization"))c.getSharedPreferences(k,0).edit().clear().commit();
    new GrimoireData(c);c.getSharedPreferences("nocturne_first_game_help",0).edit().putBoolean("intro_seen",true).putBoolean("context_hints_enabled",false).putBoolean("known_install",true).commit();
    MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.data.reduceMotion=true;
    idle(200);return a;
  }
  void layout(View v,int w,int h){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),h<0?View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED):View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,v.getMeasuredWidth(),v.getMeasuredHeight());}
  int[] pixels(View v){Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));int[] p=new int[b.getWidth()*b.getHeight()];b.getPixels(p,0,b.getWidth(),0,0,b.getWidth(),b.getHeight());b.recycle();return p;}
  void snap(View v,String name)throws Exception{Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));File dir=new File(System.getProperty("probe.output"));dir.mkdirs();try(FileOutputStream f=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();}
  void pair(View old,View now,int w,int h,String name){
    layout(old,w,h);layout(now,w,h);Assert.assertEquals(name,old.getHeight(),now.getHeight());Assert.assertArrayEquals(name,pixels(old),pixels(now));
  }
  @Test public void skeletonAndTags()throws Exception{
    MainActivity a=app();
    for(int mode=0;mode<3;mode++)for(int w:new int[]{a.dp(160),a.dp(250),a.dp(360)}){
      LegacyNativeScriptViews.CardShimmer old=new LegacyNativeScriptViews.CardShimmer(a,true,mode);CardShimmer now=new CardShimmer(a,true,mode);
      old.plannedLogoHeight=now.plannedLogoHeight=logoHeightForWidth(mode,w);pair(old,now,w,a.dp(280),"skeleton mode "+mode);if(w==a.dp(250))snap(now,"skeleton-"+mode);
    }
    for(int w:new int[]{a.dp(180),a.dp(360),a.dp(650)}){
      LegacyNativeScriptViews.TagWrap old=new LegacyNativeScriptViews.TagWrap(a);TagWrap now=new TagWrap(a);
      for(String str:Arrays.asList("Curated","A longer category label","Teensyville","தமிழ்","Night","Hidden information")){old.append(str);now.append(str);}
      pair(old,now,w,-1,"tag wrapping");if(w==a.dp(360))snap(now,"tags");
    }
    a.finish();
  }
  @Test public void descriptionAndRoster()throws Exception{
    MainActivity a=app();
    LegacyNativeScriptViews.DescriptionBlock old=new LegacyNativeScriptViews.DescriptionBlock(a);DescriptionBlock now=new DescriptionBlock(a);
    String text="An entire description with multiple lines. ".repeat(12);
    old.setNotes(text);now.setNotes(text);pair(old,now,a.dp(360),-1,"notes expanded");snap(now,"notes-expanded");
    old.toggle.performClick();now.toggle.performClick();pair(old,now,a.dp(360),-1,"notes collapsed");
    old.toggle.performClick();now.toggle.performClick();pair(old,now,a.dp(360),-1,"notes reopened");
    List<RoleLine> roles=roleLines(a.data,officialScript(a.data,"tb"));
    for(boolean info:new boolean[]{false,true})for(int w:new int[]{a.dp(250),a.dp(410),a.dp(650)}){
      LegacyNativeScriptViews.RosterOverview before=new LegacyNativeScriptViews.RosterOverview(a,roles,a.dp(480),info);RosterOverview after=new RosterOverview(a,roles,a.dp(480),info);
      pair(before,after,w,-1,"fitted roster");if(w==a.dp(410))snap(after,"roster-"+info);Assert.assertEquals(before.fittedScale,after.fittedScale,0);
      before.setCapHeight(a.dp(320));after.setCapHeight(a.dp(320));pair(before,after,w,-1,"resized roster");
    };a.finish();
  }
  @Test public void sheetReaderParity()throws Exception{
    MainActivity a=app();JSONArray script=officialScript(a.data,"tb");
    List<Picture> pages=ScriptSheetPdf.preview(a,roleLines(a.data,script),meta(script),"light","simple",true);
    LegacyNativeScriptViews.SheetViewer old=new LegacyNativeScriptViews.SheetViewer(a,true);SheetViewer now=new SheetViewer(a,true);
    old.printOutput=now.printOutput=true;old.setPages(pages,0,true);now.setPages(pages,0,true);
    for(int index=0;index<pages.size();index++){
      old.select(index);now.select(index);pair(old,now,a.dp(380),a.dp(600),"page fit");
      old.pageView.zoomBy(2.5f);now.pageView.zoomBy(2.5f);pair(old,now,a.dp(380),a.dp(600),"page zoom");if(index==0)snap(now,"sheet-zoom");
      old.pageView.panX=now.pageView.panX=10000;old.pageView.panY=now.pageView.panY=-10000;old.pageView.clamp();now.pageView.clamp();pair(old,now,a.dp(380),a.dp(600),"page clamps");
      old.pageView.reset();now.pageView.reset();Assert.assertEquals(1f,now.pageView.zoom,0);
      Assert.assertEquals(old.counter.getContentDescription(),now.counter.getContentDescription());
    };a.finish();
  }
  View byDesc(View v,String prefix){CharSequence d=v.getContentDescription();if(d!=null&&d.toString().startsWith(prefix))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View hit=byDesc(g.getChildAt(i),prefix);if(hit!=null)return hit;}return null;}
  View type(View v,Class<?> c){if(c.isInstance(v))return v;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View hit=type(g.getChildAt(i),c);if(hit!=null)return hit;}return null;}
  @Test public void savedScriptAndDetailFlow()throws Exception{
    MainActivity a=app();JSONArray script=officialScript(a.data,"tb");
    JSONObject item=localItem(a.data,script);
    ScriptCard card=new ScriptCard(a,a.data,s->{},s->{},()->{},()->{},0);
    LegacyNativeScriptViews.ScriptCard old=new LegacyNativeScriptViews.ScriptCard(a,a.data,s->{},s->{},()->{},()->{},0);
    for(int score:new int[]{0,999,1000,9999,10000,1000000})Assert.assertEquals(old.compactLikes(score),card.compactLikes(score));
    a.currentHomeTab=1;a.scriptsSaved=true;a.showHome();idle(200);
    View root=a.getWindow().getDecorView();layout(root,a.getResources().getDisplayMetrics().widthPixels,a.getResources().getDisplayMetrics().heightPixels);
    View saved=type(root,SavedCatalogueRow.class);Assert.assertNotNull(saved);saved.performClick();idle(300);
    Dialog detail=ShadowDialog.getLatestDialog();Assert.assertNotNull(detail);Assert.assertTrue(detail.isShowing());
    View body=detail.getWindow().getDecorView();layout(body,a.getResources().getDisplayMetrics().widthPixels,a.getResources().getDisplayMetrics().heightPixels);
    snap(body,"saved-detail");Assert.assertNotNull(byDesc(body,"Share script"));Assert.assertNotNull(byDesc(body,"Open script"));
    Assert.assertNotNull(byDesc(body,"Scripts by The Pandemonium Institute"));
    detail.dismiss();idle(200);
    Bundle state=new Bundle();saveAdaptiveState(a,state);restoreAdaptiveState(a,state);
    card.prepare(item,true);Assert.assertFalse(card.bound);Assert.assertFalse(card.complete());
    a.finish();
  }
}

/** Frozen Alpha05 Java visual components for native parity only. */
final class LegacyNativeScriptViews {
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
}
