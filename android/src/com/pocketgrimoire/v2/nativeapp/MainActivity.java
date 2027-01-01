package com.pocketgrimoire.v2.nativeapp;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import android.net.Uri;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.*;

public final class MainActivity extends Activity implements GrimoireBoard.Host {
 static int BG=0xff12081c,SURFACE=0xff1b0f29,PANEL=0xff261638,RAISED=0xff341f4d,GOLD=0xffe5c17b, GOLD2=0xffcba352, TEXT=0xfff5f0fa,MUTED=0xffb8aacb,LINE=0x55c4b5fd;
 static int BLUE=0xff60a5fa,TEAL=0xff2dd4bf,RED=0xfff87171,DEMON=0xffef4444;
 static int ON_ACCENT=0xff261707;
 GrimoireData data; TownsUi townsUi;
 int adaptiveMeasuredWidthPx=0,adaptiveMeasuredHeightPx=0;boolean adaptiveAwaitingMetrics;int adaptiveConfigWidthPx,adaptiveConfigHeightPx;Rect adaptiveSeparatingHinge;Rect adaptiveWindowHinge;AdaptiveHingeTracker hingeTracker;String adaptiveRenderedTopology="";boolean adaptiveRefreshQueued;
 FrameLayout root,boardFrame; FrameLayout navigationHost,rootBackPreview,sheetBackPreview;View slideNavHidden,slideContent,slideIndicator;float slideIndicatorX,slideIndicatorTarget; final Map<Integer,FrameLayout> homeLayers=new LinkedHashMap<>();FrameLayout safePrivateLayer; int renderedHomeTab=-1,settingsReturnTab=0,gamesReturnTab=4; boolean settingsReturnCovered=false; String layerStyle=""; LinearLayout chrome,dockTabs,dockSurface; String dockTool=null; View sheetSurface; private android.window.OnBackInvokedCallback rootBack; boolean folderDragActive=false; int playerManagerSeat=-1;int playerTokenPreviewSeat=-1;GrimoireBoard.TokenView playerTokenPreview; boolean setupDistributionTouched=false; GrimoireBoard board;
 Dialog sheet; Runnable sheetBack=null; static final class SheetPage{final String caption;String edgePullKey;int height;final Consumer<LinearLayout> fill;Runnable back,restoreBindings;View retainedSurface,shield;LinearLayout retainedBody;Dialog retainedDialog;boolean retainedDock;int retainedHeight,managerSeat,fitHeight;SheetPage(String c,int h,Consumer<LinearLayout> f){caption=c;height=h;fill=f;}} SheetPage activePage; final ArrayDeque<SheetPage> sheetHistory=new ArrayDeque<>(); LinearLayout sheetBody,roleRows,bagSummary;
 Typeface titleFont; int currentHomeTab=0,setupStep=0; boolean scriptsSaved=false,scriptsHomebrew=false; final HomeScriptsScreen scriptsHome=new HomeScriptsScreen(this); Runnable homeEditDiscard; FrameLayout setupSwitcher;LinearLayout setupEditionPage,setupCharacterPage;AnimatedSegments setupSegment;View setupOwner; String filter="",screen="home"; boolean showAbilities=false;
 TextView bagButton,setupWarningButton; LinearLayout setupWarnings; TextView bagCount,summaryText; TextView[] splitCells; ScrollView roleScroll; LinearLayout pouch;
 HashMap<String,TextView> roleNames=new HashMap<>(),roleWarningBadges=new HashMap<>(); HashMap<String,View> roleTiles=new HashMap<>();
 View addStrip; TextView addAnchor;  final ArrayList<View> addStripTargets=new ArrayList<>(); boolean addStripPull;
 View nightDrawer,coverDrawer,notesDrawer,emptyBoardAction; TextView nightTab,coverTab,notesTab,nightClose,coverClose,notesClose,boardStatus; FrameLayout folderRail; final Map<String,FourEdgePacking.Slot> edgeSlots=new LinkedHashMap<>(); String pendingPullKey; TextView movingPullHint; int movingPullHintEdge=-1; boolean pullHintActive; final Map<String,TextView> extraPullTabs=new LinkedHashMap<>(); final Map<String,TextView> extraPullCloses=new LinkedHashMap<>(); final Map<String,View> closingFolders=new HashMap<>(); ScrollView nightScroll; boolean nightReferenceFirst=true,nightOnlyCurrent=true;
 LinearLayout townControls;TextView townPhaseState,townPhaseAction,townPromptAction;int importKind=0;boolean externalPending=false; private Handler handler=new Handler(Looper.getMainLooper());
 static final int IMPORT_SCRIPT=401,IMPORT_BACKUP=402,EXPORT_BACKUP=403;
 String exportText; Runnable returnFromShow=null; View privateOverlayView; Runnable privateOverlayBack;
 UiPersonalization uiPersonalization; final java.util.ArrayDeque<PrivateLayer> privateLayers=new java.util.ArrayDeque<>(); View snackbar; String layoutExportText; static final int IMPORT_LAYOUT=404,EXPORT_LAYOUT=405,NOTIFICATION_PERMISSION=406,EXPORT_DAMAGED=407;long lastGameNotification=0;boolean gameNotificationActive=false;
 private final ActivityLifecycle lifecycle=new ActivityLifecycle(this);
 @Override public void onCreate(Bundle state){super.onCreate(state);lifecycle.create(state);}
 @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);lifecycle.save(state);}
 @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);lifecycle.newIntent(intent);}
 @Override protected void onStart(){super.onStart();lifecycle.start();}
 @Override protected void onResume(){super.onResume();lifecycle.resume();}
 @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);lifecycle.configuration(c);}
 void observeAdaptiveWindow(int width,int height,int previousWidth,int previousHeight){lifecycle.observe(width,height,previousWidth,previousHeight);}
 void updateSeparatingHinge(Rect bounds){lifecycle.updateHinge(bounds);}
 void receiveWindowHinge(Rect bounds){lifecycle.receiveHinge(bounds);}
 @Override public void onPause(){lifecycle.pause();super.onPause();}
 @Override public void onStop(){lifecycle.stop();super.onStop();}
 @Override protected void onDestroy(){lifecycle.destroy();super.onDestroy();}
 @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){super.onRequestPermissionsResult(requestCode,permissions,grantResults);lifecycle.permission(requestCode,grantResults);}
 float uiScale(){return data==null?1f:data.uiScale/100f;}
 float layoutScale(){return Math.min(uiScale(),Math.max(1f,AdaptiveWindow.of(this).widthDp/360f));}
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density*layoutScale());}
 int touchSize(){return Math.round(48*getResources().getDisplayMetrics().density);}
 int catalogueControlHeightPx(){AdaptiveWindow w=AdaptiveWindow.of(this);return w.widthDp>=600&&w.heightDp<480?touchSize():Math.max(touchSize(),dp(48));}
 int catalogueHeaderTopPx(){return Math.max(dp(51),catalogueControlHeightPx()+Math.round(3*getResources().getDisplayMetrics().density));}
 private void addHomeAction(LinearLayout parent,View v,int width,int h,int margin,boolean physical){LinearLayout.LayoutParams p=lp(width,h);p.height=physical?Math.max(touchSize(),Math.round(h*getResources().getDisplayMetrics().density)):Math.max(touchSize(),dp(h));p.bottomMargin=dp(margin);parent.addView(v,p);}
 private final NativeChrome uiChrome=new NativeChrome(this);
 View.OnLayoutChangeListener fitMeasuredHeading(TextView v,float nominalSp){return uiChrome.fitMeasuredHeading(v,nominalSp);}
 void fitLine(TextView v,float min,float max){uiChrome.fitLine(v,min,max);}
 void fitTwoLines(TextView v,float min,float max){uiChrome.fitTwoLines(v,min,max);}
 void applyTheme(){uiChrome.applyTheme();}
 static int blend(int from,int to,float t){return NativeChrome.blend(from,to,t);}
 int color(int dark,int light){return uiChrome.color(dark,light);}
 static final float GENERAL_GRAIN_STRENGTH=.85f;
 static int grainAlpha(int original){return Math.round(original*GENERAL_GRAIN_STRENGTH);}
 int surfaceAlpha(int original){return uiChrome.surfaceAlpha(original);}
 BitmapShader settingsTextureShader(String type,int tone){return uiChrome.settingsTextureShader(type,tone);}
 final class MaterialSurface extends NativeChrome.Material{MaterialSurface(int a,int b,float r){super(uiChrome,a,b,r);}}
 float corner(float radiusDp){return uiChrome.corner(radiusDp);}
 float cornerPixels(float radius){return uiChrome.corner(radius);}
 float innerRadius(float outerDp,float insetDp){return uiChrome.innerRadius(outerDp,insetDp);}
 GradientDrawable innerBg(int color,int border,float outerDp,float insetDp){return CornerSurface.concentric(bg(color,border,innerRadius(outerDp,insetDp)));}
 GradientDrawable innerGradient(int a,int b,int border,float outerDp,float insetDp){return CornerSurface.concentric(gradient(a,b,innerRadius(outerDp,insetDp),border));}
 float[] innerCornerRadii(float[] outerDp,float left,float top,float right,float bottom){return uiChrome.innerCornerRadii(outerDp,left,top,right,bottom);}
 GradientDrawable bg(int color,int border,float radius){return uiChrome.bg(color,border,radius);}
 GradientDrawable gradient(int a,int b,float radius,int border){return uiChrome.gradient(a,b,radius,border);}
 Drawable tactileButton(){return uiChrome.tactileButton();}
 void textureRound(Canvas canvas,RectF box,float radius,int tone){uiChrome.textureRound(canvas,box,radius,tone);}
 void transitionSurface(View view,Drawable next){uiChrome.transitionSurface(view,next);}
 void pressFeedback(View view){uiChrome.pressFeedback(view);}
 TextView text(String s,float size,int color,boolean gothic){return uiChrome.text(s,size,color,gothic);}
 TextView title(String s,float n){return text(s,n,GOLD,true);}
 Drawable actionSurface(int face,int line,float radius,int ink){return uiChrome.actionSurface(face,line,radius,ink);}
 Drawable innerActionSurface(int face,int line,float outerDp,float insetDp,int ink){return uiChrome.innerActionSurface(face,line,outerDp,insetDp,ink);}
 TextView pill(String s,boolean filled,Runnable action){return uiChrome.pill(s,filled,action);}
 TextView icon(String s,String label,Runnable action){return uiChrome.icon(s,label,action);}
 TextView vectorButton(String glyph,String label,Runnable on){return uiChrome.vectorButton(glyph,label,on);}
 TextView bareIcon(String glyph,String label,Runnable on){return uiChrome.bareIcon(glyph,label,on);}

 private final NativeControls nativeControls=new NativeControls(this);
 LinearLayout vertical(){return nativeControls.vertical();}
 LinearLayout row(){return nativeControls.row();}
 LinearLayout.LayoutParams lp(int w,int h){return nativeControls.lp(w,h);}
 void appendControl(LinearLayout l,View v,int w,int h,int gap){nativeControls.appendControl(l,v,w,h,gap);}
 void add(LinearLayout l,View v,int w,int h,int margin){nativeControls.add(l,v,w,h,margin);}
 void weighted(LinearLayout l,View v,int margin){nativeControls.weighted(l,v,margin);}
 void space(LinearLayout l,int px){nativeControls.space(l,px);}
 ImageView image(String path,int n){return nativeControls.image(path,n);}
 EditText edit(String hint,String value){return nativeControls.styleEdit(nativeControls.searchHint(hint)?new ClearSearchField(hint):new EditText(this),hint,value);}
 final class ClearSearchField extends NativeControls.SearchField{ClearSearchField(String hint){super(MainActivity.this,hint);}}
 void watch(EditText e,Consumer<String> f){nativeControls.watch(e,f);}
 LinearLayout card(){return nativeControls.card();}
 void section(LinearLayout l,String s){nativeControls.section(l,s);}
 void sectionLine(LinearLayout parent,String label,String glyph,int gap){nativeControls.sectionLine(parent,label,glyph,gap);}
 void sectionSubheading(LinearLayout parent,String label){nativeControls.sectionSubheading(parent,label);}
 void insetDivider(LinearLayout parent,int gap){nativeControls.insetDivider(parent,gap);}
 void toast(String s){Window w=!privateLayers.isEmpty()?privateLayers.peek().dialog.getWindow():sheet!=null&&sheet.isShowing()?sheet.getWindow():null;nativeControls.toast(s,w);}
 /** Screenshot and Recents privacy is an explicit preference. Role scrub and
  * one-shot reveal lifetime remain independent of this cosmetic protection. */
 private final NavigationScenes navigationScenes=new NavigationScenes(this);
 void applyWindowPrivacy(Window window){navigationScenes.applyWindowPrivacy(window);}
 void applyPrivacyProtection(){navigationScenes.applyPrivacyProtection();}
 static final class PrivateLayer {final Dialog dialog;final FrameLayout frame;final View owner;final int access;final Window ownerWindow;final boolean ownerSecure,activitySecure;PrivateLayer(Dialog d,FrameLayout f,View o,int a,Window ow,boolean os,boolean as){dialog=d;frame=f;owner=o;access=a;ownerWindow=ow;ownerSecure=os;activitySecure=as;}}
 /** A complete opaque native Window retains the exact prior modal/dock. Never animate its background away. */
 void showPrivateOverlay(java.util.function.BiConsumer<FrameLayout,Runnable> content){navigationScenes.showPrivate(content);}
 void closePrivateOverlay(){navigationScenes.closePrivate();}
 void clearPrivateOverlays(){navigationScenes.clearPrivate();}
 void resetRoot(String which){navigationScenes.resetRoot(which);}
 String homeLayerStyle(){return AdaptiveWindow.of(this).topology()+"|"+data.theme+"|"+data.accent+"|"+data.surfaceTexture+"|"+data.backgroundPalette+"|"+data.textureIntensity+"|"+data.uiScale+"|"+data.secondaryFont+"|"+data.bodyFont+"|"+data.townsEnabled+"|"+data.homebrewDiscovery+"|"+data.homeTabOrder+"|"+data.hiddenHomeTabs+"|"+uiPersonalization.homeColumns();}
 int homeBackTab(){return currentHomeTab==4?(data.homeTabVisible(settingsReturnTab)?settingsReturnTab:0):currentHomeTab==3?(data.homeTabVisible(gamesReturnTab)?gamesReturnTab:0):0;}
 /** Settings is a transient destination; its close action never sends a user to an unrelated tab. */
 void closeSettings(){closeSettings(true);}
 private void closeSettings(boolean animate){navigationScenes.closeSettings(animate);}
 FrameLayout makeSafeHomeLayer(int tab){return navigationScenes.makeSafeHomeLayer(tab);}
 View liveHomeNav(FrameLayout layer){return navigationScenes.liveHomeNav(layer);}
 void prepareRootBackLayer(){navigationScenes.prepareRootBackLayer();}
 void prepareSheetBackLayer(){navigationScenes.prepareSheetBackLayer();}
 void layoutBackLayer(View layer,View host){if(host.getWidth()>0&&host.getHeight()>0){layer.measure(View.MeasureSpec.makeMeasureSpec(host.getWidth(),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(host.getHeight(),View.MeasureSpec.EXACTLY));layer.layout(0,0,host.getWidth(),host.getHeight());}}
 View mainContent(FrameLayout layer){return navigationScenes.mainContent(layer);}
 /** The visual tab order, used by both layout and navigation motion. */
 ArrayList<Integer> visibleHomeRoutes(){ArrayList<Integer> routes=new ArrayList<>();routes.add(0);for(String key:GrimoireData.normalizeHomeTabs(data.homeTabOrder)){int n=Integer.parseInt(key);if(n!=2&&data.homeTabVisible(n))routes.add(n);}return routes;}
 int homeSlideDirection(int from,int to){if(from==to)return 0;ArrayList<Integer> routes=visibleHomeRoutes();int a=routes.indexOf(from),b=routes.indexOf(to);if(a>=0&&b>=0)return Integer.compare(b,a);if(to==4||to==3)return 1;if(from==4||from==3)return -1;return to==0?-1:1;}
 void navigateHomeTab(int target){navigationScenes.navigateHomeTab(target);}
 void clearBackLayers(){navigationScenes.clearBackLayers();}
 ScrollView scroll(LinearLayout content){ScrollView sc=PanelScrollbars.create(this);sc.setFillViewport(false);sc.setClipToPadding(false);sc.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);sc.addView(content,new ScrollView.LayoutParams(-1,-2));return sc;}
 void ensureTownsUi(){if(townsUi==null){townsUi=new TownsUi(this);data.onSaved=townsUi::onGrimSaved;}}
 /** Shared native adaptive navigation surfaces live in Kotlin. */
 private void renderAdaptiveRail(ArrayList<Integer> routes,boolean inGame){HomeNavigationUi.mountRail(this,routes,inGame);}
 private void renderFoldNavigation(ArrayList<Integer> routes,boolean inGame,AdaptiveWindow w){HomeNavigationUi.mountFold(this,routes,inGame,w);}

 void homeTabs(){
  View prior=liveHomeNav(root);if(prior!=null&&prior.getParent()==root)root.removeView(prior);
  ArrayList<Integer> routes=visibleHomeRoutes();final boolean inGame=data.hasActiveSession();AdaptiveWindow window=AdaptiveWindow.of(this);
  if(window.rail()){renderAdaptiveRail(routes,inGame);return;}
  if(window.separatingHinge()!=null){renderFoldNavigation(routes,inGame,window);return;}
  HomeNavigationUi.mountPhone(this,routes,inGame,window);
 }
 boolean isSlidingHomeIndicator(View indicator){return slideIndicator==indicator;}
 void commitHomeNavigationOrder(List<Integer> visible){data.homeTabOrder=HomeNavigationPolicy.mergeVisible(data.homeTabOrder,visible);homeLayers.clear();data.save();homeTabs();}
 /** Outline has no lower stroke: it sits behind the rounded tab's own top edge. */
 static final class GameStatusChip extends Drawable{
  final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final Path contour=new Path();final int fill,stroke;final float radius,width;
  GameStatusChip(int fill,int stroke,float radius,float width){this.fill=fill;this.stroke=stroke;this.radius=radius;this.width=width;}
  @Override public void draw(Canvas c){Rect b=getBounds();float l=b.left+width/2f,r=b.right-width/2f,t=b.top+width/2f,bottom=b.bottom+width/2f,rr=Math.min(radius,Math.max(0,(r-l)/2f));contour.reset();contour.moveTo(l,bottom);contour.lineTo(l,t+rr);contour.quadTo(l,t,l+rr,t);contour.lineTo(r-rr,t);contour.quadTo(r,t,r,t+rr);contour.lineTo(r,bottom);paint.setStyle(Paint.Style.FILL);paint.setColor(fill);c.drawPath(contour,paint);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(width);paint.setColor(stroke);c.drawPath(contour,paint);}
  @Override public void setAlpha(int alpha){} @Override public void setColorFilter(ColorFilter filter){} @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
 String homeTabLabel(int id){return id==0?"Home":id==8?"Grimoire":id==1?"Scripts":id==2?"Saved":id==5?"Towns":id==6?"Glossary":"Wiki";}
 String homeTabIcon(int id){return id==0?"material:home":id==8?"grimoire-book":id==1?"material:library_books":id==2?"material:bookmark_border":id==5?"users":id==6?"book-closed-marked":"book-open-text";}
 static final class NavGlyph extends View{final int type,color;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);NavGlyph(Context c,int t,int color){super(c);type=t;this.color=color;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}protected void onDraw(Canvas canvas){canvas.save();canvas.scale(getWidth()/24f,getHeight()/24f);p.setColor(color);p.setStrokeWidth(1.65f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);Path q=new Path();if(type==0){q.moveTo(4,3);q.lineTo(20,12);q.lineTo(4,21);q.close();canvas.drawPath(q,p);}else if(type==1){canvas.drawRoundRect(5,3,19,21,2,2,p);canvas.drawLine(8,7,16,7,p);canvas.drawLine(8,11,16,11,p);canvas.drawLine(8,15,13,15,p);}else if(type==2){canvas.drawCircle(12,12,9,p);canvas.drawCircle(12,12,5,p);canvas.drawLine(12,2.8f,12,6,p);canvas.drawLine(12,18,12,21.2f,p);}else{canvas.drawRoundRect(3,6,21,20,2,2,p);canvas.drawLine(3,10,21,10,p);canvas.drawLine(9,3,15,3,p);canvas.drawLine(9,14,15,14,p);}canvas.restore();}}
 void refreshGameNotification(boolean ask){if(data==null)return;boolean active=!data.players.isEmpty()&&!data.drawActive;if(!active){if(gameNotificationActive)GameNotifier.cancel(this);else if(lastGameNotification==0)GameNotifier.cancel(this);gameNotificationActive=false;lastGameNotification=0;return;}if(ask&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&!getSharedPreferences("game_notification",MODE_PRIVATE).getBoolean("asked",false)){getSharedPreferences("game_notification",MODE_PRIVATE).edit().putBoolean("asked",true).apply();requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},NOTIFICATION_PERMISSION);return;}long now=android.os.SystemClock.elapsedRealtime();if(gameNotificationActive&&now-lastGameNotification<15000)return;GameNotifier.update(this,data);gameNotificationActive=GameNotifier.permitted(this);lastGameNotification=now;}
 void handleNotificationIntent(Intent intent){if(intent==null)return;String action=intent.getAction();if(GameNotifier.RETURN.equals(action)){if(data.hasActiveSession()){showCover();}else showHome();}else if(GameNotifier.HOME.equals(action))showHome();}
 public void showHome(){
  data.covered=false;data.save();resetRoot("home");renderHomeFrame();refreshGameNotification(false);}
 /** Cold-start restoration already loaded an atomic saved snapshot. Do not rewrite it on first frame. */
 void showInitialHome(){if(data.covered){data.covered=false;data.save();}resetRoot("home");renderHomeFrame();}
 void resumeExistingGame(){if(townsUi!=null&&townsUi.linked()&&data.players.isEmpty()){townsUi.openLinkedTown();return;}showBoard();if(data.drawActive){if(data.manualDraw)manualSheet();else showDrawHandover();}else if(data.players.isEmpty())showSetup(1);}
 void renderHomeFrame(){if(currentHomeTab==2){currentHomeTab=1;scriptsSaved=true;scriptsHomebrew=false;}if(!data.homebrewDiscovery)scriptsHomebrew=false;if(!data.homeTabVisible(currentHomeTab))currentHomeTab=0;homeEditDiscard=null;scriptsHome.reset();titleFont=AppTypography.secondary(this,data.secondaryFont);root.setBackground(gradFelt());
  new Workspace(this,AdaptiveWindow.of(this)).mount();
 }
 void bindScriptHeader(LinearLayout row,TextView title){scriptsHome.bind(row,title);}
 boolean adaptiveHomeDesk(AdaptiveWindow w){return w.workspace()&&(w.separatingHinge()!=null||w.widthDp>=w.heightDp)||(w.rail()&&w.contentWidthDp()>=495&&w.heightDp<480&&w.separatingHinge()==null);}
 int adaptiveHomeLeftPx(AdaptiveWindow w){if(!w.workspace())return Math.round(Math.max(212,Math.min(270,w.contentWidthDp()*.42f))*w.density);if(w.separatingHinge()!=null)return Math.max(1,w.leftPanePx()-w.railWidthPx());return Math.max(Math.round(250*w.density),Math.min(Math.round(350*w.density),Math.round(w.contentWidthPx()*.30f)));}
 int adaptiveHomeRightRegion(AdaptiveWindow w){return Math.max(1,w.separatingHinge()!=null?w.rightPanePx():w.contentWidthPx()-adaptiveHomeLeftPx(w)-dp(16));}
 int adaptiveHomeScriptPaneWidth(AdaptiveWindow w){return Math.max(1,Math.min(adaptiveHomeRightRegion(w),Math.round(840*w.density)));}
 View homeResumeCard(){return HomeResumeCard.create(this);}

  private final IdentityHashMap<Bitmap,Integer> fabricMeanCache=new IdentityHashMap<>();
 private int fabricMean(Bitmap bitmap){Integer cached=fabricMeanCache.get(bitmap);if(cached!=null)return cached;long r=0,g=0,b=0,n=0;for(int y=0;y<bitmap.getHeight();y+=4)for(int x=0;x<bitmap.getWidth();x+=4){int c=bitmap.getPixel(x,y);r+=Color.red(c);g+=Color.green(c);b+=Color.blue(c);n++;}int tone=n==0?0xff141414:Color.rgb((int)(r/n),(int)(g/n),(int)(b/n));fabricMeanCache.put(bitmap,tone);return tone;}
 android.graphics.drawable.Drawable softenedFabric(Bitmap bitmap,Drawable shade){BitmapDrawable fabric=new BitmapDrawable(getResources(),bitmap);fabric.setTileModeXY(Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);fabric.setAlpha(surfaceAlpha(255));ColorDrawable tone=new ColorDrawable(fabricMean(bitmap));return shade==null?new LayerDrawable(new Drawable[]{tone,fabric}):new LayerDrawable(new Drawable[]{tone,fabric,shade});}
 android.graphics.drawable.Drawable gradFelt(){if("midnight".equals(data.theme))return new ColorDrawable(0xff000000);if(!"grain".equals(data.surfaceTexture)||data.textureIntensity==0)return gradient(BG,PANEL,0,0);boolean light="light".equals(data.theme);Bitmap pattern=data.image(light?"token/background-img.webp":"token/background-img3.webp");GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{(BG&0xffffff)|0x88000000,(PANEL&0xffffff)|0xbb000000});if(pattern==null)return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{BG,PANEL});return softenedFabric(pattern,shade);}
 LinkedHashMap<String,JSONArray> homeScriptMap(){return HomeLibraryController.map(data);}
 ArrayList<String> homeScriptKeys(){return HomeLibraryController.homeKeys(data);}
 ArrayList<String> allScriptKeys(){return HomeLibraryController.allKeys(data);}
 String migrateScriptKey(String old,Map<String,JSONArray> map){return HomeLibraryController.migrateKey(old,map);}
 void commitVisibleOrder(List<String> moved){HomeLibraryController.commitVisibleOrder(data,moved);}
 String homeScriptName(String key,JSONArray script){return HomeLibraryController.name(key,script);}
 String tileSizeLabel(int size){switch(size){case 2:return "2 × 1";case 3:return "2 × 2";case 4:return "3 × 1";case 5:return "1 × 2";case 6:return "3 × 2";default:return "1 × 1";}}

 void renderHomeScripts(LinearLayout base){new HomeGridEditor(this,base).mount();}
 void setHomeGridDiscard(Runnable discard){homeEditDiscard=discard;updateBackRegistration();}
 void openHomeScript(String key,JSONArray script){if(script!=null)applyPublicScript(script,true,true);else useOfficialEdition(key,true);}
 void openScriptCatalogue(){boolean offline=ScriptTools.definitelyOffline(this);scriptsSaved=offline;scriptsHomebrew=false;if(currentHomeTab==1){showHome();}else navigateHomeTab(1);}
 void manageScripts(){HomeLibraryController.manage(this);}

 void renderScripts(LinearLayout base){scriptsHome.mount(base);}
 void scriptsScrollOffset(int y){scriptsHome.scrollOffset(y);}

 void refreshIconPrivacy(View v){if(v==null)return;if(v instanceof GrimoireBoard.TokenView||v instanceof GrimoireBoard.Chip)v.invalidate();if(v instanceof ImageView&&"v8-role-art".equals(v.getTag()))((ImageView)v).setColorFilter(data.grayscaleIcons?GrimoireBoard.MONO:null);if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++)refreshIconPrivacy(group.getChildAt(i));}}
 TextView grayscaleButton(Runnable refresh){TextView b=vectorButton("grayscale","Character icons: "+(data.grayscaleIcons?"grayscale":"color"),()->{});b.setSelected(data.grayscaleIcons);b.setBackground(bg(data.grayscaleIcons?GOLD:RAISED,LINE,10));IconGlyph.apply(b,"grayscale",data.grayscaleIcons?ON_ACCENT:TEXT,21,false);b.setOnClickListener(v->{data.grayscaleIcons=!data.grayscaleIcons;data.save();b.setSelected(data.grayscaleIcons);transitionSurface(b,bg(data.grayscaleIcons?GOLD:RAISED,LINE,10));IconGlyph.apply(b,"grayscale",data.grayscaleIcons?ON_ACCENT:TEXT,21,false);b.setContentDescription("Character icons: "+(data.grayscaleIcons?"grayscale":"color"));haptic();refresh.run();refreshIconPrivacy(root);if(sheet!=null&&sheet.isShowing())refreshIconPrivacy(sheet.getWindow().getDecorView());});return b;}
 void renderTypographySettings(LinearLayout base){
  LinearLayout panel=card();add(panel,title("Typography",15),-1,-2,8);sectionSubheading(panel,"Secondary · headings");
  TextView heading=pill(data.secondaryFont,false,()->fontOptions(true));heading.setTypeface(AppTypography.secondary(this,data.secondaryFont));add(panel,heading,-1,48,9);
  insetDivider(panel,6);sectionSubheading(panel,"Tertiary · interface and body");add(panel,pill(data.bodyFont,false,()->fontOptions(false)),-1,48,9);
  add(base,panel,-1,-2,12);
 }
 void fontOptions(boolean secondary){
  String[] options=secondary?new String[]{"Metamorphous","Vinque","Literata"}:AppearanceDesign.BODY_FONTS;
  openBottom(secondary?"Heading font":"Interface font",secondary?340:460,l->{
   for(int i=0;i<options.length;i+=2){LinearLayout group=row();for(int j=i;j<Math.min(i+2,options.length);j++){String option=options[j];boolean selected=option.equals(secondary?data.secondaryFont:data.bodyFont);LinearLayout tile=vertical();tile.setGravity(Gravity.CENTER);tile.setPadding(dp(8),dp(8),dp(8),dp(8));tile.setBackground(bg(selected?PANEL:SURFACE,selected?GOLD:LINE,14));TextView sample=text("Nocturne",19,selected?GOLD:TEXT,false);sample.setTypeface(secondary?AppTypography.secondary(this,option):AppTypography.body(this,option));fitLine(sample,13,19);sample.setGravity(Gravity.CENTER);add(tile,sample,-1,34,3);TextView name=text(option+(selected?"  ✓":""),12,MUTED,false);fitTwoLines(name,10,12);name.setGravity(Gravity.CENTER);add(tile,name,-1,30,0);tile.setContentDescription(option+(selected?", selected":""));tile.setSelected(selected);tile.setFocusable(true);tile.setOnClickListener(v->{if(secondary){data.secondaryFont=option;titleFont=AppTypography.secondary(this,option);}else data.bodyFont=option;data.save();closeSheet();refreshSettingsContent();});pressFeedback(tile);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(82),1);if(j>i)p.leftMargin=dp(8);group.addView(tile,p);}if(i+1>=options.length)group.addView(new View(this),new LinearLayout.LayoutParams(0,dp(82),1));add(l,group,-1,82,7);}
  });sheetBack=null;
 }

 void renderTokenLibrary(LinearLayout base){LinearLayout c=card();section(c,"Custom reminder tokens");EditText e=edit("Reminder label","");add(c,e,-1,-2,8);add(c,pill("Save reminder",true,()->{if(e.getText().toString().trim().isEmpty())return;JSONObject r=new JSONObject();GrimoireData.put(r,"text",e.getText().toString());data.customReminders.put(r);data.save();showHome();}),-1,48,8);for(int i=0;i<data.customReminders.length();i++){JSONObject r=data.customReminders.optJSONObject(i);if(r==null)continue;final int k=i;LinearLayout rr=row();TextView tx=text(r.optString("text"),14,TEXT,false);rr.addView(tx,new LinearLayout.LayoutParams(0,-2,1));rr.addView(icon("×","Remove reminder",()->{data.customReminders.remove(k);data.save();showHome();}),lp(48,48));add(c,rr,-1,-2,4);}add(base,c,-1,-2,10);LinearLayout info=card();section(info,"Custom information tokens");EditText front=edit("Front",""),back=edit("Back","");add(info,front,-1,-2,7);add(info,back,-1,-2,7);add(info,pill("Save two-sided token",true,()->{String f=front.getText().toString().trim(),b=back.getText().toString().trim();if(f.isEmpty()||b.isEmpty()){toast("Enter both sides.");return;}JSONArray pair=new JSONArray();pair.put(f);pair.put(b);data.customInfo.put(pair);data.save();showHome();}),-1,48,8);for(int i=0;i<data.customInfo.length();i++){JSONArray a=data.customInfo.optJSONArray(i);if(a==null)continue;final int k=i;LinearLayout rr=row();TextView t=text(a.optString(0)+" / "+a.optString(1),13,TEXT,false);rr.addView(t,new LinearLayout.LayoutParams(0,-2,1));rr.addView(icon("×","Remove information token",()->{data.customInfo.remove(k);data.save();showHome();}),lp(48,48));add(info,rr,-1,-2,4);}add(base,info,-1,-2,8);}
 void renderGames(LinearLayout base){
  if(!data.hasActiveSession()&&data.archives.length()==0){
   LinearLayout empty=card();
   add(empty,title("No saved games yet",19),-1,-2,4);
   add(empty,text("Save a snapshot during a game to return to it here.",14,MUTED,false),-1,-2,8);
   add(empty,pill("New game",true,()->showSetup(0)),-1,52,14);
   add(base,empty,-1,-2,12);return;
  }
  if(data.hasActiveSession())add(base,pill("Save current snapshot",true,()->{if(!data.hasActiveSession()){toast("No active game yet");return;}if(!data.archiveCurrent(false)){toast("Saved games full. Delete a snapshot first.");return;}data.save();showHome();}),-1,48,10);for(int i=0;i<data.archives.length();i++){JSONObject a=data.archives.optJSONObject(i);if(a==null)continue;final int k=i;LinearLayout c=card();add(c,title(a.optString("scriptName","Grimoire"),16),-1,-2,6);add(c,text("Night / Day "+a.optInt("day")+" • "+(a.optJSONArray("players")==null?0:a.optJSONArray("players").length())+" players"+(GrimoireData.savedDurationMillis(a)>=0?" · "+GrimoireData.durationLabel(GrimoireData.savedDurationMillis(a))+" · "+(GrimoireData.savedGameEnded(a)?"Ended":"Snapshot"):""),13,MUTED,false),-1,-2,8);LinearLayout rr=row();weighted(rr,pill("Restore",true,()->confirm("Restore this snapshot?",()->{if(townsUi!=null&&townsUi.linked()){toast("End the town game before restoring another Grimoire");return;}if(!tryArchiveCurrent())return;data.loadGame(a);data.clearBoardHistory();data.save();if(data.drawActive&&!data.manualDraw)showDrawHandover();else{showBoard();if(data.drawActive&&data.manualDraw)manualSheet();}})),3);weighted(rr,pill("Delete",false,()->confirm("Delete saved snapshot?",()->{data.archives.remove(k);data.save();showHome();})),3);add(c,rr,-1,-2,0);add(base,c,-1,-2,8);}}
 void switchRow(LinearLayout l,String label,boolean value,Consumer<Boolean> on){NativeToggle toggle=new NativeToggle(this,label,value,on);add(l,toggle,-1,52,1);}
 final class NativeToggle extends LinearLayout {boolean checked;final String label;final Consumer<Boolean> on;final ToggleTrack track;NativeToggle(Context ctx,String title,boolean initial,Consumer<Boolean> on){super(ctx);label=title;checked=initial;this.on=on;setGravity(Gravity.CENTER_VERTICAL);setPadding(dp(5),0,dp(5),0);TextView text=text(title,14,TEXT,false);text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);addView(text,new LinearLayout.LayoutParams(0,-2,1));track=new ToggleTrack(ctx);addView(track,lp(54,34));setFocusable(true);setClickable(true);setContentDescription(title);setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);pressFeedback(this);setOnClickListener(v->{checked=!checked;track.animateTo(checked);sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);haptic();on.accept(checked);data.save();});}
 @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);info.setClassName("android.widget.Switch");info.setCheckable(true);info.setChecked(checked);}
 final class ToggleTrack extends View{final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);float position;android.animation.ValueAnimator animator;ToggleTrack(Context c){super(c);position=checked?1:0;setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}void animateTo(boolean value){if(animator!=null)animator.cancel();float target=value?1:0;if(data.reduceMotion||android.os.Build.VERSION.SDK_INT>=26&&!android.animation.ValueAnimator.areAnimatorsEnabled()){position=target;invalidate();return;}animator=android.animation.ValueAnimator.ofFloat(position,target);animator.setDuration(200);animator.setInterpolator(new android.view.animation.PathInterpolator(.2f,0f,0f,1f));animator.addUpdateListener(a->{position=(float)a.getAnimatedValue();invalidate();});animator.start();}protected void onDraw(Canvas canvas){float h=getHeight(),w=getWidth(),rad=h*.46f,cornerRad=cornerPixels(rad);int trackTone=blend(LINE,GOLD,position);paint.setColor(trackTone);canvas.drawRoundRect(0,h*.08f,w,h*.92f,cornerRad,cornerRad,paint);textureRound(canvas,new RectF(0,h*.08f,w,h*.92f),cornerRad,trackTone);int knobTone=blend(MUTED,ON_ACCENT,position);paint.setColor(knobTone);float travel=getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?1-position:position;float cx=rad+(w-2*rad)*travel,kr=rad*(.55f+.17f*position);float knobCorner=cornerPixels(kr);RectF knob=new RectF(cx-kr,h*.5f-kr,cx+kr,h*.5f+kr);canvas.drawRoundRect(knob,knobCorner,knobCorner,paint);textureRound(canvas,knob,knobCorner,knobTone);if(position>.4f){paint.setColor(GOLD);paint.setAlpha(Math.round(255*Math.min(1,(position-.4f)/.6f)));paint.setStrokeWidth(dp(1.8f));paint.setStrokeCap(Paint.Cap.ROUND);canvas.drawLine(cx-dp(4),h*.5f,cx-dp(1),h*.5f+dp(3),paint);canvas.drawLine(cx-dp(1),h*.5f+dp(3),cx+dp(4),h*.5f-dp(3),paint);paint.setAlpha(255);}}}

 }
 LinearLayout actionRow(String glyph,String label,Runnable action){LinearLayout r=row();r.setPadding(dp(9),dp(6),dp(8),dp(6));r.setMinimumHeight(dp(50));r.setBackground(bg(SURFACE,0,9));ImageView icon=new ImageView(this);icon.setImageDrawable(IconGlyph.drawable(this,glyph,GOLD,22));r.addView(icon,lp(29,29));TextView title=text(label,15,TEXT,false);fitLine(title,10.5f,15);LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,-2,1);q.leftMargin=dp(9);r.addView(title,q);ImageView chevron=new ImageView(this);chevron.setImageDrawable(IconGlyph.drawable(this,"chevron-right",MUTED,18));r.addView(chevron,lp(24,24));r.setContentDescription(label);r.setFocusable(true);r.setOnClickListener(v->{haptic();action.run();});pressFeedback(r);return r;}
 void actionDivider(LinearLayout group){View v=new View(this);v.setBackgroundColor(LINE);add(group,v,-1,1,0);}
 void actionGroup(LinearLayout parent,String title,String[] icons,String[] labels,Runnable[] actions){sectionLine(parent,title,null,7);LinearLayout group=vertical();group.setBackground(bg(SURFACE,LINE,12));group.setClipToOutline(true);for(int i=0;i<labels.length;i++){if(i>0)actionDivider(group);LinearLayout control=actionRow(icons[i],labels[i],actions[i]);control.setBackground(actionSurface(Color.TRANSPARENT,0,0,TEXT));add(group,control,-1,50,0);}add(parent,group,-1,-2,10);}
 SeekBar expressiveSlider(){return SliderStyle.create(this);}
 void refreshCornerAppearance(){
  data.save();refreshSettingsContent();
 }
 String settingsRoute=""; SettingsHub settingsHub;
 final HashMap<String,Integer> settingsOffsets=new HashMap<>();
 private static final String[] SETTINGS_STATE_ROUTES={"","appearance","appearance/colours","appearance/surface","appearance/typography","personalization","grimoire","scripts","data","about"};
 void saveSettingsRouteState(Bundle out){if(currentHomeTab==4&&settingsHub!=null)settingsHub.remember();out.putString("nocturne-settings-route",settingsRoute);out.putFloat("nocturne-settings-density",getResources().getDisplayMetrics().density);for(String route:SETTINGS_STATE_ROUTES){Integer y=settingsOffsets.get(route);if(y!=null)out.putInt("nocturne-settings-scroll:"+route,Math.max(0,Math.min(100000,y)));}}
 void restoreSettingsRouteState(Bundle state){String route=state.getString("nocturne-settings-route","");if(Arrays.asList(SETTINGS_STATE_ROUTES).contains(route))settingsRoute=route;float old=Math.max(.5f,state.getFloat("nocturne-settings-density",getResources().getDisplayMetrics().density));float scale=getResources().getDisplayMetrics().density/old;for(String r:SETTINGS_STATE_ROUTES)if(state.containsKey("nocturne-settings-scroll:"+r))settingsOffsets.put(r,Math.max(0,Math.min(100000,Math.round(state.getInt("nocturne-settings-scroll:"+r)*scale))));}

 void resetSettingsRoute(){settingsRoute="";settingsOffsets.clear();settingsHub=null;}
 boolean hasSettingsSubpage(){return "home".equals(screen)&&currentHomeTab==4&&settingsHub!=null&&settingsHub.child();}
 private boolean completingPredictiveBack=false;
 boolean backSettingsPage(){return hasSettingsSubpage()&&settingsHub.back(!completingPredictiveBack);}
 void refreshSettingsContent(){if("home".equals(screen)&&currentHomeTab==4&&settingsHub!=null){settingsHub.repaint();homeLayers.clear();}else refreshSettingsPage();}
 void refreshSettingsPage(){if("home".equals(screen)&&currentHomeTab==4){if(settingsHub!=null)settingsHub.remember();homeLayers.clear();showHome();}else{homeLayers.clear();}}
 void repaintSettingsMaterials(boolean typeChanged){
  if(root==null)return;
  if(typeChanged||("grain".equals(data.surfaceTexture)&&!"midnight".equals(data.theme)&&((data.textureIntensity>0)!=(root.getBackground() instanceof LayerDrawable))))root.setBackground(gradFelt());
  else if(root.getBackground() instanceof LayerDrawable){LayerDrawable layers=(LayerDrawable)root.getBackground();for(int i=0;i<layers.getNumberOfLayers();i++){Drawable d=layers.getDrawable(i);if(d instanceof BitmapDrawable)d.setAlpha(surfaceAlpha(255));}}
  invalidateMaterialTree(root);
 }
 void invalidateMaterialTree(View v){v.invalidate();if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)invalidateMaterialTree(g.getChildAt(i));}}
 
 void renderPdfSettings(LinearLayout base){
  LinearLayout logos=card();add(logos,title("Script titles",15),-1,-2,6);SettingsHub.tactileToggle(this,logos,"Expressive script titles",data.expressiveLogo,on->{data.expressiveLogo=on;data.save();});actionDivider(logos);SettingsHub.tactileToggle(this,logos,"Skull artwork in script titles",data.skullArtwork,on->{data.skullArtwork=on;data.save();});actionDivider(logos);SettingsHub.tactileToggle(this,logos,"Script logo shimmer",data.scriptLogoShimmer,on->{data.scriptLogoShimmer=on;data.save();});add(base,logos,-1,-2,8);LinearLayout panel=card();add(panel,title("Script PDF",15),-1,-2,8);
  PdfExportOptions.defaultControls(this,panel);
  insetDivider(panel,6);sectionSubheading(panel,"Layout style");
  pdfSelector(panel,new String[]{"simple","fancy"},new String[]{"Simple","Fancy"},data.pdfStyle,"PDF style",v->data.pdfStyle=v,0);
  add(base,panel,-1,-2,12);
 }
 void pdfSelector(LinearLayout panel,String[] values,String[] labels,String current,String description,Consumer<String> changed,int gap){
  int initial=Math.max(0,java.util.Arrays.asList(values).indexOf(current));String[] descriptions=new String[labels.length];for(int i=0;i<labels.length;i++)descriptions[i]=description+" "+labels[i];
  AnimatedSegments control=new AnimatedSegments(this,labels,null,initial,i->{changed.accept(values[i]);data.save();}).setContentDescriptions(descriptions);
  LinearLayout.LayoutParams rowSize=new LinearLayout.LayoutParams(-1,Math.max(dp(48),touchSize()));rowSize.bottomMargin=dp(gap);panel.addView(control,rowSize);
 }
 void settingsSection(LinearLayout base,String label,String glyph){sectionLine(base,label,glyph,7);}
 void updateHomeTabVisibility(int id,boolean enabled,NativeToggle control){
  if(id==8){if(control!=null){control.checked=true;control.track.animateTo(true);}return;}
  if(id==7)getSharedPreferences("nocturne_ui_hints",MODE_PRIVATE).edit().putBoolean("wiki_pin_seen",true).apply();
  if(id==5&&!enabled&&townsUi!=null&&townsUi.hasLiveSession()){control.checked=true;control.track.animateTo(true);toast("End or leave the current town before hiding its tab");return;}
  if(id==5){data.townsEnabled=enabled;if(!enabled&&townsUi!=null){townsUi.close();townsUi=null;data.onSaved=null;}}
  else{String key=String.valueOf(id);data.hiddenHomeTabs.remove(key);if(!enabled)data.hiddenHomeTabs.add(key);}
  if(!data.homeTabVisible(settingsReturnTab))settingsReturnTab=0;homeLayers.clear();data.save();if("home".equals(screen))homeTabs();
 }
 void customizeHomeTabs(){openBottom("Home tabs",520,outer->{
  LinearLayout body=vertical();
  add(body,HomeTabSettings.fixed(this,0),-1,50,7);
  ReorderLayout reorder=new ReorderLayout(this,1,56,true,order->{data.homeTabOrder=GrimoireData.normalizeHomeTabs(order);homeLayers.clear();data.save();homeTabs();});
  for(String key:data.homeTabOrder){int id=Integer.parseInt(key);if(id==2||id==8)continue;String name=homeTabLabel(id);LinearLayout tile=row();tile.setGravity(Gravity.CENTER_VERTICAL);tile.setBackground(bg(SURFACE,0,10));TextView handle=vectorButton("grip-vertical","Drag "+name+" to reorder",()->{});handle.setBackground(null);tile.addView(handle,lp(48,48));NativeToggle[] holder={null};holder[0]=new NativeToggle(this,name+" tab",data.homeTabVisible(id),enabled->updateHomeTabVisibility(id,enabled,holder[0]));tile.addView(holder[0],new LinearLayout.LayoutParams(0,dp(52),1));reorder.addTile(key,tile,handle,true);}
  add(body,reorder,-1,-2,10);add(body,HomeTabSettings.fixed(this,8),-1,50,7);outer.addView(scroll(body),new LinearLayout.LayoutParams(-1,0,1));add(outer,pill("Done",true,this::dismissUserSheet),-1,48,0);
 });}
 void editPullTabs(){customizeGrimoireTabs(true);}
 private final PullRailGeometry pullGeometry=new PullRailGeometry(this);
 int pullRailHeight(){return pullGeometry.railHeight();}
 int pullRailWidth(){return pullGeometry.railWidth();}
 int canvasStrokeInset(){return pullGeometry.strokeInset();}
 int canvasLeft(){return pullGeometry.canvasLeft();}
 int canvasTop(){return pullGeometry.canvasTop();}
 int boardRightMargin(){return pullGeometry.boardRightMargin();}
 int canvasRight(){return pullGeometry.canvasRight();}
 int canvasBottom(){return pullGeometry.canvasBottom();}
 int closeClearance(String label){return pullGeometry.closeClearance(label);}
 float canvasCorner(){return pullGeometry.canvasCorner();}
 void clipToGrimCanvas(Canvas c,View v,Path path){pullGeometry.clipToCanvas(c,v,path);}
 void clipCanvasCorners(View v){pullGeometry.clipCorners(v);}
 FrameLayout.LayoutParams canvasPanelFrame(int edge,int w,int h){return pullGeometry.panelFrame(edge,w,h);}
 int pullExtent(){return pullGeometry.extent();}
 Map<String,FourEdgePacking.Slot> edgeLayout(String moving,Integer packed){return pullGeometry.layout(moving,packed);}
 int edgeFor(String id){return pullGeometry.edgeFor(id);}
 boolean edgeVertical(String id){return pullGeometry.vertical(id);}
 int edgeSign(String id){return pullGeometry.sign(id);}
 String edgeArrow(String id,boolean close){return pullGeometry.arrow(id,close);}
 void refreshPullSlots(boolean animate){pullGeometry.refresh(animate);}
 void resizePullSlotBounds(){pullGeometry.resizeBounds();}
 void placePullSlots(Map<String,FourEdgePacking.Slot> slots,boolean animate){pullGeometry.place(slots,animate);}
 void previewPullTab(String id,float rawX,float rawY){pullGeometry.preview(id,rawX,rawY);}
 void movePullTab(String id,float rawX,float rawY){pullGeometry.move(id,rawX,rawY);}
 void showPullHint(String id,float rawX,float rawY){pullGeometry.showHint(id,rawX,rawY);}
 void clearPullHint(){pullGeometry.clearHint();}
 private boolean pullUsed(){return getSharedPreferences("nocturne_ui_hints",MODE_PRIVATE).getBoolean("pull_used",false);}
 void markPullUsed(){getSharedPreferences("nocturne_ui_hints",MODE_PRIVATE).edit().putBoolean("pull_used",true).apply();pullHintActive=false;}
 void pullPeek(){if(data.reduceMotion||pullUsed()||folderRail==null||pullHintActive)return;FrameLayout rail=folderRail;pullHintActive=true;rail.postDelayed(new Runnable(){public void run(){if(folderRail!=rail||!rail.isAttachedToWindow()||pullUsed()||data.reduceMotion){pullHintActive=false;return;}if(currentFolder()==null&&!hasActiveSheet()&&movingPullHint==null){for(String id:visiblePullOrder()){TextView t=tabFor(id);if(t==null||t.getVisibility()!=View.VISIBLE)continue;float side=-edgeSign(id)*dp(7);if(edgeVertical(id))t.animate().translationX(side).setDuration(180).withEndAction(()->t.animate().translationX(0).setDuration(210).start()).start();else t.animate().translationY(side).setDuration(180).withEndAction(()->t.animate().translationY(0).setDuration(210).start()).start();}}rail.postDelayed(this,4200);}},1100);}
 void exportUiLayout(){layoutExportText=AppearanceBackup.encode(data,uiPersonalization);externalPending=true;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"Nocturne-appearance-layout.json");try{startActivityForResult(i,EXPORT_LAYOUT);}catch(Exception e){externalPending=false;toast("No file picker available");}}
 void backupRestorePage(){openBottom("Backup & restore",650,l->{LinearLayout body=vertical();sectionLine(body,"Appearance & layout","palette",7);LinearLayout display=card();add(display,text("UI preferences, home tile sizes and order, and control layouts. No roles or game data.",13,MUTED,false),-1,-2,8);if(uiPersonalization.needsBackup())add(display,text("Layout changes not backed up",12,GOLD,false),-1,-2,4);add(display,SettingsHub.readableAction(this,"file-down","Export appearance & layout",this::exportUiLayout),-1,-2,0);actionDivider(display);add(display,SettingsHub.readableAction(this,"file-up","Import appearance & layout",()->pick(IMPORT_LAYOUT)),-1,-2,0);actionDivider(display);add(display,SettingsHub.readableAction(this,"rotate-cw","Reset control layout",()->confirm("Restore default control layout?",()->{uiPersonalization.reset();closeSheet();showHome();toast("Default layout restored");})),-1,-2,0);add(body,display,-1,-2,12);sectionLine(body,"Full backup","folder-open",7);LinearLayout full=card();add(full,text("Includes current and saved games, player roles, private notes, saved scripts and display preferences. Keep this file private.",13,TEXT,false),-1,-2,10);add(full,SettingsHub.readableAction(this,"file-down","Export full backup",()->confirm("The backup contains private Storyteller information and player roles. Save it somewhere only you can access.",this::exportBackup)),-1,-2,0);actionDivider(full);add(full,SettingsHub.readableAction(this,"file-up","Restore full backup",()->pick(IMPORT_BACKUP)),-1,-2,0);add(body,full,-1,-2,4);l.addView(scroll(body),new LinearLayout.LayoutParams(-1,0,1));add(l,SettingsHub.readablePill(this,"Done",true,this::dismissUserSheet),-1,-2,0);});}
 void renderSettings(LinearLayout base){settingsHub=new SettingsHub(this,base);}
 String appVersionLabel(){try{android.content.pm.PackageInfo p=getPackageManager().getPackageInfo(getPackageName(),0);return "Nocturne "+p.versionName+" · build "+(Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode);}catch(Exception e){return "Nocturne · Version unavailable";}}
 void townsLicenses(){if(TownsUi.LOCAL_ONLY){openBottom("Towns · source & licenses",430,l->{add(l,title("Nearby towns",19),-1,-2,8);add(l,text("Browser players connect over trusted local HTTP. The earlier messaging implementation remains in the source archive but is inactive.",13,TEXT,false),-1,-2,12);add(l,pill("Export source code",true,()->exportTownsSource()),-1,48,8);});return;}openBottom("Towns transport",650,l->{LinearLayout body=vertical();add(body,title("SimpleX Chat · AGPL-3.0",18),-1,-2,8);String notice;try{notice=data.read("towns-transport/NOTICE.txt");}catch(Exception e){notice="SimpleX Chat v7.1.10, AGPL-3.0. See the corresponding source archive supplied with this friend-test APK.";}add(body,text(notice,13,TEXT,false),-1,-2,12);add(body,text("The matching source code and build instructions are embedded in this APK. Export them below. The archive also identifies the exact upstream native core and how to recover the bundled assets.",13,MUTED,false),-1,-2,12);add(body,pill("Export source code",true,()->exportTownsSource()),-1,48,8);add(body,pill("Upstream source",false,()->openSite("https://github.com/simplex-chat/simplex-chat/tree/v7.1.10")),-1,48,6);add(body,pill("Android build recipe",false,()->openSite("https://github.com/simplex-chat/simplex-chat/blob/v7.1.10/scripts/android/build-android.sh")),-1,48,6);add(body,pill("Read AGPL-3.0",false,()->openBottom("AGPL-3.0 license",760,q->{LinearLayout textBody=vertical();try{add(textBody,text(data.read("towns-transport/SimpleX-AGPL-3.0.txt"),13,TEXT,false),-1,-2,8);}catch(Exception e){add(textBody,text("License file unavailable",13,MUTED,false),-1,-2,8);}q.addView(scroll(textBody),new LinearLayout.LayoutParams(-1,0,1));})),-1,48,6);l.addView(scroll(body),new LinearLayout.LayoutParams(-1,0,1));});}
 void exportTownsSource(){new Thread(()->{try(InputStream in=getAssets().open("towns-source/Nocturne-Towns-Corresponding-Source.zip");ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int read,total=0;while((read=in.read(b))!=-1){total+=read;if(total>16_000_000)throw new IOException("Source archive too large");out.write(b,0,read);}byte[] bytes=out.toByteArray();runOnUiThread(()->ShareProvider.share(this,"application/zip","Nocturne-Towns-Corresponding-Source.zip",bytes));}catch(Exception e){runOnUiThread(()->toast("Could not export source code"));}},"nocturne-source-export").start();}
 void openSite(String url){try{externalPending=true;startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));handler.postDelayed(()->externalPending=false,1200);}catch(ActivityNotFoundException error){externalPending=false;toast("No browser available");}}
 void confirm(String message,Runnable on){openBottom("Confirm",410,l->{
  LinearLayout note=vertical();add(note,text(message,16,TEXT,false),-1,-2,10);
  ScrollView safe=scroll(note);safe.setFillViewport(false);l.addView(safe,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout buttons=row();weighted(buttons,pill("Cancel",false,()->dismissUserSheet()),3);weighted(buttons,pill("Continue",true,()->{if(!sheetHistory.isEmpty())restoreParentSheet();else closeSheet();on.run();}),3);add(l,buttons,-1,52,6);
 });}
 void endGameMenu(){
  if(townsUi!=null&&townsUi.linked()){townsUi.endLinkedGame();return;}
  if(!data.hasActiveSession()){currentHomeTab=0;showHome();return;}
  openBottom("End game",440,l->{
   LinearLayout choices=vertical();add(choices,text("Return to Home without starting a new game.",14,MUTED,false),-1,-2,10);
   TextView save=pill("Save & end",true,()->finishEndGame(true));boolean canSave=data.canSaveAndEnd();save.setEnabled(canSave);save.setAlpha(canSave?1f:.5f);add(choices,save,-1,48,7);
   if(!canSave)add(choices,text(data.archives.length()>=12?"Saved games are full. Free a slot before saving this game.":"A game needs seated players before it can be saved.",12,MUTED,false),-1,-2,7);
   add(choices,pill("End without saving",false,()->confirm("End this game without saving? Current game state will be cleared. Existing saved games will remain.",()->finishEndGame(false))),-1,48,7);
   ScrollView scroll=scroll(choices);scroll.setFillViewport(false);l.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
   add(l,pill("Cancel",false,()->dismissUserSheet()),-1,48,6);
  });
 }
 void finishEndGame(boolean saveSnapshot){if(!data.endActiveGame(saveSnapshot)){toast(saveSnapshot?"No space to save this game":"No active game");return;}closeSheet();returnFromShow=null;currentHomeTab=0;showHome();}
 boolean tryArchiveCurrent(){if(data.archiveCurrent())return true;toast("Saved games full. Delete a snapshot first.");return false;}
 void startSetup(){if(data.recoveryBlocked()){toast("Saving is paused. Restore a backup in Settings.");return;}if(townsUi!=null&&townsUi.linked()){townsUi.openLinkedTown();return;}if(data.hasActiveSession()){confirm("Archive the current game and begin a new setup?",()->{if(!tryArchiveCurrent())return;data.resetGame();data.save();showBoard();showSetup(0);});}else{showBoard();showSetup(0);}}
 private final SheetController sheets=new SheetController(this);
 android.animation.ValueAnimator sheetHeightAnimator;int characterFitGeneration;
 boolean hasActiveSheet(){return sheets.hasActiveSheet();}
 void launchGrimoireTool(String key){sheets.launchGrimoireTool(key);}
 void openDock(String tool,Runnable action){sheets.openDock(tool,action);}
 void closeGrimTool(){sheets.closeGrimTool();}
 Runnable retainSheetBindings(SheetPage page){return sheets.retainSheetBindings(page);}
 void parkActiveSheet(){sheets.parkActiveSheet();}
 void removeShield(SheetPage p){sheets.removeShield(p);}
 void discardRetained(SheetPage p){sheets.discardRetained(p);}
 void restoreParentSheet(){sheets.restoreParentSheet();}
 void openBottom(String caption,int height,Consumer<LinearLayout> fill){sheets.openBottom(caption,height,fill,false);}
 void openCharacterReference(int height,Consumer<LinearLayout> fill){sheets.openBottom("Character",height,fill,true);}
 boolean docked(){return sheets.docked();}
 boolean landscape(){return getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;}
 Rect adaptiveDialogArea(){return sheets.adaptiveDialogArea();}
 int adaptiveDialogWidthPx(){return sheets.adaptiveDialogWidthPx();}
 void positionAdaptiveDialog(Dialog dialog,int height){sheets.positionAdaptiveDialog(dialog,height);}
 int sheetWidthEstimateDp(){return sheets.sheetWidthEstimateDp();}
 int maxSheetHeight(boolean dock){return sheets.maxSheetHeight(dock);}
 void positionDock(int panelHeight,boolean animate){sheets.positionDock(panelHeight,animate);}
 void setSheetHeight(View container,Dialog opened,int height,boolean dock){sheets.setSheetHeight(container,opened,height,dock);}
 void snapHeight(View container,Dialog opened,int target,boolean dock){sheets.snapHeight(container,opened,target,dock);}
 void bindSheetHandle(View handle,View container,Dialog opened,int initial,boolean dock){sheets.bindSheetHandle(handle,container,opened,initial,dock);}
 int contentFitHeight(LinearLayout container,SheetPage page,boolean dock){return sheets.contentFitHeight(container,page,dock);}
 boolean containsVirtualList(View view){return sheets.containsVirtualList(view);}
 int compactSheetHeight(View surface,int fallback){return sheets.compactSheetHeight(surface,fallback);}
 void refitActiveSheet(View anchor){sheets.refitActiveSheet(anchor);}
 void refitCharacterSheet(View anchor){sheets.refitCharacterSheet(anchor);}
 void renderSheet(SheetPage page){sheets.renderSheet(page);}
 void dismissOnly(){sheets.dismissOnly();}
 void closeSheet(){sheets.closeSheet();}
 void dismissUserSheet(){sheets.dismissUserSheet();}
 void chooseSheet(String title,String[] choices,Consumer<Integer> select,Runnable back){sheets.chooseSheet(title,choices,select,back);}

 

 int setupTouch(int logical){return Math.max(touchSize(),dp(logical));}
 void setupAction(LinearLayout l,View v,int logical,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,setupTouch(logical));p.bottomMargin=dp(gap);l.addView(v,p);}
 boolean tinySetup(){return compactSetup()&&getResources().getConfiguration().screenHeightDp/layoutScale()<300;}
 boolean compactSetup(){return getResources().getConfiguration().screenHeightDp/layoutScale()<430 && getResources().getConfiguration().screenWidthDp>=550;}
 private final SetupFlowController setupFlow=new SetupFlowController(this);
 void setupTabs(LinearLayout l,int n){setupFlow.setupTabs(l,n);}
 boolean mountedSetup(){return setupFlow.mountedSetup();}
 void swapSetup(int n,boolean motion){setupFlow.swapSetup(n,motion);}
 void showSetup(int requested){setupFlow.showSetup(requested);}
 void editionPanel(LinearLayout l){SetupEditions.mount(this,l,this::selectSetupEdition);}
 void selectSetupEdition(String key,JSONArray script){if(script!=null)applyPublicScript(script,true,true);else useOfficialEdition(key,true);}
 // Data has already been installed/archived; retain the visible Setup and update only its dependent views.
 boolean refreshSetupSelection(){return setupFlow.refreshSetupSelection();}
 boolean inEditionSetup(){if(!"board".equals(screen)||setupStep!=0)return false;if(activePage!=null&&"Setup".equals(activePage.caption))return true;for(SheetPage p:sheetHistory)if("Setup".equals(p.caption))return true;return false;}
 void setSetupCount(int value){SetupCharacterPage.count(this,value);}
 LinearLayout splitControl(Runnable changed){return SetupCharacterPage.split(this,changed,()->setupDistributionTouched,()->setupDistributionTouched=true);}
 void characterPanel(LinearLayout l){SetupCharacterPage.mount(this,l);}
 int teamColor(int i){return i==0?BLUE:i==1?TEAL:i==2?RED:i==3?DEMON:GOLD;}
 String teamLabel(int i){return new String[]{"Townsfolk","Outsiders","Minions","Demons","Travellers"}[i];}
 void renderRoleRows(){SetupCharacterPage.rows(this);}
 void compactSetupRoles(List<GrimoireData.Role> roles){SetupCharacterPage.compactRows(this,roles);}
 String setupReason(GrimoireData.Role role){return SetupWarnings.reason(role);}
 List<String> activeJinxWarnings(){return SetupWarnings.jinxWarnings(data);}
 boolean hasSelectedJinx(String id){return SetupWarnings.hasJinx(data,id);}
 List<String> setupBracketLines(GrimoireData.Role role){return SetupWarnings.bracketLines(role);}
 void renderSetupWarnings(){SetupWarnings.render(this,setupWarnings);}
 void setupPing(GrimoireData.Role role){SetupWarnings.ping(this,role);}
 void refreshBag(){setupFlow.refreshBag();}
 void toggleBag(GrimoireData.Role r,View origin){boolean removed=data.bag.contains(r.id);if(removed&&!data.allowDuplicates){data.bag.remove(r.id);data.save();}else if(removed&&data.allowDuplicates){copyCounter(r,null);return;}else if(!data.addBag(r.id)){toast("Bag is full");return;}else setupPing(r);haptic();refreshBag();}
 void copyCounter(GrimoireData.Role role,Runnable updated){setupFlow.copyCounter(role,updated);}
 void showSplitTable(){setupFlow.showSplitTable();}
 void showSeatNames(){setupFlow.showSeatNames();}
 void openInventory(){setupFlow.openInventory();}
 void startDrawFromSelection(){if(!validateBag())return;Runnable draw=()->{if(townsUi!=null&&townsUi.linked()){townsUi.publishNormalBag();return;}data.beginDraw(true);closeSheet();showDrawHandover();};int[] actual=data.actual(),target=data.target();String warning="";if(!Arrays.equals(actual,target))warning="The selected team split differs from the suggested setup. Continue with this Storyteller-selected split?";if(data.bag.contains("marionette"))warning+=(warning.isEmpty()?"":"\n\n")+"Marionette must neighbour the Demon. Continue with concealed draw?";if(!warning.isEmpty())confirm(warning,draw);else draw.run();}
 boolean validateBag(){if(data.bag.size()!=data.count){toast("Choose "+data.count+" characters before drawing");return false;}for(String id:new String[]{"drunk","lunatic","marionette"})if(data.bag.contains(id)&&!data.validDisguise(id,data.disguises.get(id))){data.disguises.remove(id);data.save();chooseDisguise(id);return false;}return true;}
 void chooseDisguise(String id){setupFlow.chooseDisguise(id);}
 LinearLayout roleLine(GrimoireData.Role r,Runnable click){LinearLayout item=row();item.setPadding(dp(7),dp(4),dp(7),dp(4));item.setBackground(bg(BG,LINE,13));item.addView(new GrimoireBoard.TokenView(this,data,r,r.evil()?"evil":"good",false,false,0),lp(44,44));TextView t=text(r.name,13,TEXT,false);t.setTypeface(Typeface.DEFAULT_BOLD);fitLine(t,11,13);LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,dp(40),1);t.setGravity(Gravity.CENTER_VERTICAL);q.leftMargin=dp(8);item.addView(t,q);item.setContentDescription(r.name);item.setOnClickListener(v->click.run());pressFeedback(item);return item;}
 void manualAssignment(){data.ensureSeats();data.beginDraw(false);data.covered=false;manualSheet();}
 LinearLayout seatRoleRow(GrimoireData.Role role,String seat,Runnable click){LinearLayout item=row();item.setPadding(dp(8),dp(4),dp(8),dp(4));item.setBackground(bg(SURFACE,LINE,10));item.addView(new GrimoireBoard.TokenView(this,data,role,role.evil()?"evil":"good",false,false,0),lp(48,48));LinearLayout detail=vertical();TextView title=text(role.name,14,TEXT,false);title.setTypeface(AppTypography.bold(this,data.bodyFont));fitLine(title,11,14);add(detail,title,-1,24,1);TextView sub=text(seat,12,GOLD,false);fitLine(sub,10,12);add(detail,sub,-1,22,0);LinearLayout.LayoutParams area=new LinearLayout.LayoutParams(0,-2,1);area.leftMargin=dp(8);item.addView(detail,area);item.setContentDescription(role.name+", "+seat);item.setOnClickListener(v->{haptic();click.run();});item.setFocusable(true);pressFeedback(item);return item;}
 void manualSheet(){setupFlow.manualSheet();}
 private final LocalDrawScreen localDraw=new LocalDrawScreen(this);
 android.graphics.drawable.Drawable velvet(){return localDraw.velvet();}
 int drawWidthPx(){return localDraw.width();}
 LinearLayout drawScene(FrameLayout frame){return localDraw.scene(frame);}
 LinearLayout concealedDrawTray(int count,java.util.function.IntPredicate available,java.util.function.IntPredicate enabled,java.util.function.BiConsumer<View,Integer> picked,Map<Integer,ConcealedToken> views,boolean keepTakenNumber){return localDraw.tray(count,available,enabled,picked,views,keepTakenNumber);}
 TextView mountDrawBw(FrameLayout frame,Runnable changed){return localDraw.mountBW(frame,changed);}
 void showDrawHandover(){localDraw.handover();}
 void renderDrawCompletion(LinearLayout scene){localDraw.completion(scene);}
 void animateDrawPick(View source,int slot,boolean pending){if(!pending&&!data.chooseDrawSlot(slot))return;if(!data.drawChosen||data.drawRevealed||drawStage!=null)return;int[] loc=new int[2],origin=new int[2];source.getLocationOnScreen(loc);root.getLocationOnScreen(origin);float sx=loc[0]-origin[0]+source.getWidth()/2f,sy=loc[1]-origin[1]+source.getHeight()/2f,sz=Math.min(source.getWidth(),source.getHeight());beginDrawStage(sx,sy,sz,slot);}
 void showDrawReveal(){if(!data.drawActive||!data.drawChosen||data.drawIndex>=data.hiddenDrawCount()||drawStage!=null)return;beginDrawStage(root.getWidth()/2f,root.getHeight()/2f,dp(100),data.drawSlots.get(data.drawIndex));}
 FrameLayout drawStage;
 void beginDrawStage(float startX,float startY,float startSize,int slot){LocalDrawReveal.begin(this,startX,startY,startSize,slot);}
 /** Expanded Storyteller workspace: tools occupy a real sibling pane, never
     paint over the board. The same SheetPage fills and game actions are reused. */
 LinearLayout grimWorkspace,grimInspector,grimRoster;String grimRosterSignature="";TextView grimRosterTitle,grimRosterToggle;boolean grimRosterVisible;FrameLayout grimInspectorBody,grimInspectorAux,grimWorkspaceStage,grimPrivacyOverlay;View grimInspectorEmpty,grimAuxEmpty;boolean grimStackedPortrait;AdaptiveGrimLayout.Plan grimLayoutPlan;final Map<String,PlayerPanelController.CenteredGlyphControl> grimInspectorTools=new LinkedHashMap<>();int grimBoardPlannedWidth,grimPanePlannedWidth;boolean grimInspectorFocused=false;TextView grimFocusToggle;final Map<String,TextView> grimDockTools=new LinkedHashMap<>();
 private final GrimWorkspaceController grimWorkspaceController=new GrimWorkspaceController(this);
 boolean adaptiveGrim(){return grimWorkspaceController.adaptiveGrim();}
 boolean grimBoardSideDock(){return landscape()&&!adaptiveGrim()&&!grimExternalDock();}
 boolean grimExternalDock(){return "board".equals(screen)&&grimLayoutPlan!=null&&grimLayoutPlan.external;}
 boolean grimPortraitWorkspace(){return adaptiveGrim()&&grimStackedPortrait;}
 FrameLayout grimPhysicalPane(){return grimInspectorBody;}
 boolean isGrimInspectorParent(ViewParent p){return adaptiveGrim()&&(p==grimInspectorBody||p==grimInspectorAux);}
 /** Exact adaptive auto-arrange obstacles in board-local coordinates. Null
     deliberately preserves legacy compact placement heuristics. */
 List<RectF> adaptiveSeatObstacles(int width,int height){return grimWorkspaceController.adaptiveSeatObstacles(width,height);}
 int grimPhysicalWidthDp(){FrameLayout p=grimPhysicalPane();int width=p!=null&&p.getWidth()>0?p.getWidth():grimPanePlannedWidth;return Math.max(200,Math.round(width/(getResources().getDisplayMetrics().density*layoutScale())));}
 int grimInspectorWidth(){return adaptiveGrim()?(grimInspectorBody.getWidth()>0?grimInspectorBody.getWidth():grimPanePlannedWidth):0;}
 int grimInspectorHeight(){return adaptiveGrim()?(grimInspectorBody.getHeight()>0?grimInspectorBody.getHeight():Math.max(dp(240),root.getHeight()-dp(124))):0;}
 void mountGrimWorkspace(){grimWorkspaceController.mount();}
 void focusGrimInspector(boolean value){grimWorkspaceController.focus(value);}
 void updateGrimFocusControl(){grimWorkspaceController.updateFocusControl();}
 void refreshGrimRosterVisibility(){grimWorkspaceController.refreshRosterVisibility();}
 void refreshGrimRoster(){grimWorkspaceController.refreshRoster();}
 void refreshGrimInspector(){grimWorkspaceController.refreshInspector();}
 void resizeInspectorNotes(){grimWorkspaceController.resizeNotes();}
 void hideGrimPrivacyOverlay(){refreshGrimInspector();}
 void captureGrimWorkspaceState(Bundle out){grimWorkspaceController.capture(out);}
 boolean restoreGrimWorkspaceState(Bundle state){return grimWorkspaceController.restore(state);}
 void restoreBoardAfterConfiguration(){Bundle state=new Bundle();captureGrimWorkspaceState(state);if(!restoreGrimWorkspaceState(state))showBoard();}
 /** The rightmost/default Grimoire and Home destinations share the same portrait tap location. */
 void returnFromGrimHome(){closeSheet();currentHomeTab=0;showHome();}
 private final GrimBoardScreen grimBoardScreen=new GrimBoardScreen(this);
 public void showBoard(){grimBoardScreen.show();}

 void mountEmptyBoardAction(){TextView empty=pill(townsUi!=null&&townsUi.linked()&&!townsUi.linkedPreparing()?"Return to Town":data.drawActive?"Resume assignments":"Setup game",true,()->showSetup(0));FrameLayout.LayoutParams ep=new FrameLayout.LayoutParams(dp(190),dp(50),Gravity.CENTER);ep.bottomMargin=folderPanelBottomMargin()-dp(5);emptyBoardAction=empty;boardFrame.addView(empty,ep);}
 /** Public-only controls stay outside the board frame. Existing local Grimoire
  * dimensions and pull-tab packing are untouched; linked games alone reserve this footer. */
 private final TownBoardControls townBoard=new TownBoardControls(this);
 void mountTownControls(){townBoard.mount();}
 void refreshTownControls(){townBoard.refresh();}
 private void requestTownPhase(String target){townBoard.requestPhase(target);}
 boolean openingPublicPrompt;
 private void openTownPrompts(){townBoard.openPrompts();}
 private final PullPanelSurface pullPanels=new PullPanelSurface(this);
 TextView folderTab(String label,Runnable on){return pullPanels.tab(label,on);}
 boolean physicalFolder(String label){return Arrays.asList("Cover","Night","Notes").contains(label);}
 void launchPullFolder(String label){markPullUsed();if(activePage!=null&&label.equals(activePage.edgePullKey)){dismissUserSheet();if(grimLayoutPlan!=null&&grimLayoutPlan.sliding&&!hasActiveSheet()&&nightDrawer==null&&notesDrawer==null)focusGrimInspector(false);return;}pendingPullKey=physicalFolder(label)||"Undo".equals(label)?null:label;try{launchGrimoireTool(label);}finally{pendingPullKey=null;}refreshFolders();}
 void bindPullLauncher(View v,String label){pullPanels.bindLauncher(v,label);}
 void reserveTabEdge(View t){if(Build.VERSION.SDK_INT>=29)t.addOnLayoutChangeListener((v,l,top,r,b,ol,ot,or,ob)->v.setSystemGestureExclusionRects(java.util.Collections.singletonList(new Rect(0,0,v.getWidth(),v.getHeight()))));}
 int folderTouchWidth(){return Math.max(dp(48),touchSize());}
 int folderTouchHeight(){return Math.max(dp(50),touchSize());}
 int folderCloseBottomMargin(){return grimExternalDock()||grimBoardSideDock()?dp(36):dp(117);}
 /** Pull handles and their close buttons live inside the canvas; do not reserve a second rectangular strip below it. */
 int folderPanelBottomMargin(){return folderCloseBottomMargin();}
 int folderContentRightInset(){return folderTouchWidth()+dp(7)+(landscape()?dp(88):0);}
 void addFolderSlot(TextView tab,TextView close,int index){FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(folderTouchWidth(),folderTouchHeight(),Gravity.BOTTOM|Gravity.RIGHT);p.bottomMargin=index*(folderTouchHeight()+dp(4))+dp(3);folderRail.addView(tab,p);if(close!=null)folderRail.addView(close,new FrameLayout.LayoutParams(p));}
 TextView closeFor(String label){return "Cover".equals(label)?coverClose:"Night".equals(label)?nightClose:"Notes".equals(label)?notesClose:extraPullCloses.get(label);}
 private void popClose(TextView close,String label,boolean show){pullPanels.popClose(close,label,show);}
 Drawable folderTabSurface(String label,boolean active){return pullPanels.tabSurface(label,active);}
 String folderGlyph(String label){return quickToolIcon(label);}
 ArrayList<String> visiblePullOrder(){ArrayList<String> out=new ArrayList<>(uiPersonalization.pullOrder());if(!uiPersonalization.hasCustomizedPullMembership()&&data.quickTools.contains("Notes"))out.remove("Notes");if(("board".equals(screen)&&grimWorkspace!=null&&grimLayoutPlan!=null&&!grimLayoutPlan.sliding&&AdaptiveWindow.of(this).workspace())&&uiPersonalization.pullOrder().equals(UiPersonalization.defaultPullOrder())){Map<String,Integer> positions=uiPersonalization.pullPositions();if(!uiPersonalization.hasCustomizedPullMembership()||!positions.isEmpty()){if(!positions.containsKey("Night"))out.remove("Night");if(!positions.containsKey("Notes"))out.remove("Notes");}}return out;} int folderSlotIndex(String label){ArrayList<String> visible=visiblePullOrder();return Math.max(0,visible.size()-1-visible.indexOf(label));}
 int folderSlotBottom(String label){FourEdgePacking.Slot b=edgeSlots.get(label);return b==null?0:Math.max(0,pullRailHeight()-b.y-b.size);}
 Drawable folderCloseSurface(){
  MaterialSurface d=new MaterialSurface(PANEL,PANEL,99);d.setColor(PANEL);d.setShape(GradientDrawable.OVAL);d.setStroke(dp(1),GOLD);
  int pad=dp(4),inset=Math.max(0,(folderTouchHeight()-folderTouchWidth())/2)+pad;return new InsetDrawable(d,pad,inset,pad,inset);
 }
 void folderStackGlyph(TextView view,String label){pullPanels.stackGlyph(view,label);}
 void decorateFolder(TextView t,String label,boolean open){pullPanels.decorate(t,label,open);}
 Drawable joinedFolderSurface(String label,int joinWidth){return pullPanels.joinedSurface(label,joinWidth);}
 TextView travellingFolderFlap(String label,Runnable dragClose){
  TextView flap=text("",12,TEXT,false);flap.setGravity(Gravity.CENTER);flap.setPadding(dp(6),dp(5),dp(6),dp(5));folderStackGlyph(flap,label);flap.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);flap.setFocusable(false);if(dragClose!=null)bindFolderHandle(flap,label,dragClose);return flap;
 }
 /** Very short horizontal pulls use the full gold height, with a protected original close anchor. */
 boolean compactHorizontalSheet(String label){return label!=null&&!physicalFolder(label)&&!adaptiveGrim()&&landscape()&&!edgeVertical(label)&&edgeSlots.containsKey(label)&&pullRailHeight()-pullExtent()-closeClearance(label)<dp(140);}
 boolean compactHorizontalNight(String label){return "Night".equals(label)&&!adaptiveGrim()&&landscape()&&!edgeVertical(label)&&edgeSlots.containsKey(label)&&pullRailHeight()-pullExtent()-closeClearance(label)<dp(120);}
 FrameLayout mountFolder(String label,LinearLayout drawer,Runnable dragClose){return pullPanels.mount(label,drawer,dragClose);}
 GradientDrawable leftRoundedPanel(int color,int border,int radius){GradientDrawable d=bg(color,border,radius);float r=dp(corner(radius));d.setCornerRadii(new float[]{r,r,0,0,0,0,r,r});if(border!=0)d.setStroke(dp(1),border);return d;}
 int folderWidth(){int total=boardFrame==null||boardFrame.getWidth()<=0?getResources().getDisplayMetrics().widthPixels:boardFrame.getWidth();return Math.max(1,Math.min(dp(400+(landscape()?88:0)),total-folderTouchWidth()));}
 int drawerRightMargin(){return 0;}
 /** The original slot never moves; a circular opposite arrow replaces the departing physical flap. */
 void syncFolder(TextView tab,TextView unused,String label,View drawer,boolean cover){if(tab==null)return;boolean active=drawer!=null||closingFolders.containsKey(label);decorateFolder(tab,label,active);tab.animate().cancel();tab.setAlpha(1);tab.setScaleX(1);tab.setScaleY(1);}
 void refreshGrimDockSelection(){pullPanels.refreshDockSelection();}
 void refreshFolders(){pullPanels.refreshFolders();}
 void updatePullOcclusion(){pullPanels.updateOcclusion();}
 @Override public void statusChanged(){TextView pullUndo=extraPullTabs.get("Undo");if(pullUndo!=null){pullUndo.setEnabled(data.canUndoBoard());pullUndo.setAlpha(data.canUndoBoard()?1f:.45f);}if(dockTabs!=null){View undo=dockTabs.findViewWithTag("dock-undo");if(undo!=null){undo.setEnabled(data.canUndoBoard());undo.setAlpha(data.canUndoBoard()?1f:.45f);}}refreshGameNotification(false);refreshTownControls();if(boardStatus!=null&&data!=null)boardStatus.setText(data.players.isEmpty()?"No players seated":data.alive()+" / "+data.players.size()+" alive     •     "+((data.alive()+1)/2)+" votes needed");if(adaptiveGrim()&&grimInspectorEmpty!=null&&grimInspectorEmpty.getVisibility()==View.VISIBLE)refreshGrimRoster();FirstRunHelp.boardReady(this);}
 void cancelClosingFolder(String label){pullPanels.cancelClosing(label);}
 void closeFolder(View view,boolean animate){pullPanels.close(view,animate);}
 void toggleCoverDrawer(boolean animate){pullPanels.toggleCover(animate);}
 void showCoverDrawer(boolean animate){pullPanels.showCover(animate);}
 public void showCover(){returnFromShow=null;closeSheet();if(!"board".equals(screen)||boardFrame==null){showBoard();}if(nightDrawer!=null){closeFolder(nightDrawer,false);nightDrawer=null;}if(notesDrawer!=null){closeFolder(notesDrawer,false);notesDrawer=null;}if(coverDrawer instanceof FrameLayout){View shutter=((FrameLayout)coverDrawer).getChildAt(0);shutter.animate().cancel();shutter.setTranslationX(0);shutter.setTranslationY(0);board.setVisibility(View.INVISIBLE);if(emptyBoardAction!=null)emptyBoardAction.setVisibility(View.INVISIBLE);}else showCoverDrawer(false);refreshFolders();}
 public void returnToGrimoire(){Runnable next=returnFromShow;returnFromShow=null;data.covered=false;data.save();showBoard();if(next!=null)next.run();}
 @Override public void select(int i){if(i>=0&&i<data.players.size()){if(adaptiveGrim()){boolean retainedSeat=false;for(SheetPage p:sheetHistory)if(p.caption.startsWith("Seat ")){retainedSeat=true;break;}while(retainedSeat&&hasActiveSheet()&&!activePage.caption.startsWith("Seat ")&&!sheetHistory.isEmpty())restoreParentSheet();}openPlayer(i);}}
 @Override public void swap(int a,int b){data.checkpoint();data.swap(a,b);if(board!=null)board.reload();toast("Seats swapped");}
 @Override public void moveReminder(int from,int index,int to){if(from<0||to<0||index<0||from>=data.players.size()||to>=data.players.size())return;GrimoireData.Player p=data.players.get(from),q=data.players.get(to);if(index>=p.reminders.size())return;q.reminders.add(p.reminders.remove(index));data.save();if(board!=null)board.reload();toast("Reminder placed on "+q.name);}
 @Override public void haptic(){if(data!=null&&data.haptics&&root!=null)root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);}
 final PlayerPanelController playerPanel=new PlayerPanelController(this);
 void showPanelCharacter(GrimoireData.Role role){CharacterPanel.show(this,role);}
 void panelPickerRows(LinearLayout target,List<GrimoireData.Role> roles,Consumer<GrimoireData.Role> action){NativePicker.rows(this,target,roles,true,false,action,null);}
 LinearLayout panelPickerViewButton(Runnable changed){return NativePicker.viewButton(this,changed);}
 void openPlayers(){playerPanel.openPlayers();}
 LinearLayout arrangementCard(){return playerPanel.arrangementCard();}
 void arrangeMenu(){playerPanel.arrangeMenu();}
 TextView playerAction(String icon,String label,boolean primary,Runnable action){return playerPanel.action(icon,label,primary,action);}
 void statusButton(LinearLayout parent,View b){playerPanel.statusButton(parent,b);}
 TextView compactManagerButton(String glyph,String label,Runnable action){return playerPanel.compactButton(glyph,label,action);}
 LinearLayout playerManagerAction(String glyph,String visible,String description,Runnable action){return playerPanel.managerAction(glyph,visible,description,action);}
 void playerManagerWeight(LinearLayout host,View button){playerPanel.managerWeight(host,button);}
 String playerGroupName(String id){return playerPanel.groupName(id);}
 String sizeName(int n){return playerPanel.sizeName(n);}
 int playerHeight(String key,int compact,int normal,int large){return playerPanel.height(key,compact,normal,large);}
 void resizePlayerRow(View view,String id){playerPanel.resizeRow(view,id);}
 Runnable playerLayout(LinearLayout list,Map<String,List<View>> groups){return playerPanel.layout(list,groups);}
 void editPlayerLayout(Runnable changed){playerPanel.editLayout(changed);}
 void openPlayer(int index){playerPanel.open(index);}
 void swapRole(int index){playerPanel.swap(index,null);}
 void swapRole(int index,Runnable changed){playerPanel.swap(index,changed);}
 void rolePicker(String caption,List<GrimoireData.Role> roles,Consumer<GrimoireData.Role> pick){playerPanel.picker(caption,roles,pick);}
 void ensureDisguiseMarker(GrimoireData.Player p){playerPanel.ensureDisguise(p);}
 void presentPlayer(GrimoireData.Player p){playerPanel.present(p);}
 void presentPanelPlayer(GrimoireData.Player p){TokenStudio.showPlayer(this,data,p);}
 void setPanelManagerSeat(int index){playerManagerSeat=index;}
 void setPanelTokenPreview(GrimoireBoard.TokenView preview,int index){playerTokenPreview=preview;playerTokenPreviewSeat=index;}
 GrimoireBoard.TokenView panelTokenPreview(int index){return playerTokenPreviewSeat==index?playerTokenPreview:null;}
 boolean isPanelTokenPreview(GrimoireBoard.TokenView preview){return playerTokenPreview==preview;}
 java.util.List<GrimoireData.Reminder> reminderList(int owner){return owner<0?data.orphan:data.players.get(owner).reminders;}
 @Override public void selectReminder(int owner,int index){selectReminder(owner,index,null);}
 void selectReminder(int owner,int index,Runnable changed){java.util.List<GrimoireData.Reminder> list=reminderList(owner);if(index<0||index>=list.size())return;GrimoireData.Reminder r=list.get(index);openBottom("Reminder",340,l->{LinearLayout hero=row();hero.addView(new GrimoireBoard.Chip(this,data,r,owner,index),lp(74,74));LinearLayout tx=vertical();add(tx,title(r.text,19),-1,-2,3);add(tx,text(owner<0?"Loose on grimoire":data.players.get(owner).name,14,MUTED,false),-1,-2,0);hero.addView(tx,new LinearLayout.LayoutParams(0,-2,1));add(l,hero,-1,80,8);LinearLayout buttons=row();TextView attach=pill("Attach to player",true,()->moveReminderPicker(owner,index,changed));attach.setPadding(dp(5),dp(5),dp(5),dp(5));attach.setMinHeight(Math.max(touchSize(),dp(52)));fitLine(attach,9,13);weighted(buttons,attach,3);if(owner>=0)weighted(buttons,pill("Detach",false,()->{data.checkpoint();list.remove(r);data.orphan.add(r);data.save();board.reload();if(changed!=null){changed.run();dismissUserSheet();}else closeSheet();}),3);LinearLayout.LayoutParams reminderActions=new LinearLayout.LayoutParams(-1,Math.max(touchSize(),dp(52)));reminderActions.bottomMargin=dp(8);for(int i=0;i<buttons.getChildCount();i++){View action=buttons.getChildAt(i);ViewGroup.LayoutParams lp=action.getLayoutParams();lp.height=-1;action.setLayoutParams(lp);action.setMinimumHeight(touchSize());}l.addView(buttons,reminderActions);add(l,pill("Remove reminder",false,()->{data.checkpoint();list.remove(r);data.save();board.reload();if(changed!=null){changed.run();dismissUserSheet();}else closeSheet();}),-1,48,0);});}
 void reminderPicker(int index){reminderPicker(index,null);}
 private final ReminderTrayController reminderTray=new ReminderTrayController(this);
 LinearLayout reminderTile(GrimoireData.Reminder preview,int index,int size,Consumer<GrimoireData.Reminder> choose){return reminderTray.tile(preview,index,size,choose);}
 void reminderPicker(int index,Runnable changed){reminderTray.open(index,changed);}
 void moveReminderPicker(int from,int i){moveReminderPicker(from,i,null);}
 void moveReminderPicker(int from,int i,Runnable changed){java.util.List<GrimoireData.Reminder> src=reminderList(from);if(i<0||i>=src.size())return;GrimoireData.Reminder reminder=src.get(i);openBottom("Place reminder",600,l->{LinearLayout rows=vertical();for(int j=-1;j<data.players.size();j++){if(j==from)continue;final int destination=j;String label=j<0?"Loose on grimoire":data.players.get(j).name;add(rows,pill(label,false,()->{data.checkpoint();src.remove(reminder);reminder.x=reminder.y=Float.NaN;reminderList(destination).add(reminder);data.save();board.reload();if(destination>=0)board.burstForPlayer(destination);if(changed!=null){changed.run();if(!sheetHistory.isEmpty())restoreParentSheet();dismissUserSheet();}else closeSheet();}),-1,48,5);}l.addView(scroll(rows),new LinearLayout.LayoutParams(-1,0,1));});}
 boolean addPanelActive(){return "Add".equals(dockTool)&&hasActiveSheet();}
 private final AddPalette addPalette=new AddPalette(this);
 void addMenu(){addPalette.menu();}
 void dismissAddStrip(){addPalette.dismiss();}
 void bindAddHold(TextView button){addPalette.bindHold(button);}

 String quickToolLabel(String key){return "Show".equals(key)?"Info":"Night".equals(key)?"Night Order":key;}
 String quickToolIcon(String key){switch(key){case "Show":return "info";case "Home":return "material:home";case "Add":return "plus";case "Notes":return "notebook-pen";case "Script":return "file-text";case "Undo":return "undo-2";case "Night":return "moon-star";case "Cover":return "eye-off";default:return "ellipsis";}}
 void quickViews(){customizeGrimoireTabs(false);}
 private final GrimTabsEditor grimTabsEditor=new GrimTabsEditor(this);
 void customizeGrimoireTabs(boolean fromPull){grimTabsEditor.show(fromPull);}
 boolean officialWiki(){return Arrays.asList("tb","bmr","snv").contains(data.edition);} void openCurrentWiki(){if(!officialWiki())return;String article=WikiUi.editionTitle(data.edition);if(article!=null&&!article.isEmpty())WikiUi.open(this,article);} private final GrimToolsController grimTools=new GrimToolsController(this);
 void moreMenu(){grimTools.open();}
 void exportCurrentGrim(){ScriptTools.exportGame(this,data);}
 void addPlayerMenu(){if(townsUi!=null&&townsUi.linked()){toast("Town seats are locked for this game");return;}List<GrimoireData.Role> list=new ArrayList<>(data.scriptRoles());for(GrimoireData.Role r:data.official.values())if(r.team.equals("traveller"))list.add(r);rolePicker("Choose a character",list,r->{if(data.players.size()>=20){toast("20 seats supported");return;}data.checkpoint();data.players.add(new GrimoireData.Player("Player "+(data.players.size()+1),r.id,r.id,r.evil()));data.save();closeSheet();showBoard();});}
 @Override public void selectSupport(String id){GrimoireData.Role r=data.role(id);if(r==null)return;openBottom(r.name,370,l->{LinearLayout hero=row();hero.addView(new GrimoireBoard.TokenView(this,data,r,"good",false,false,0),lp(85,85));TextView ability=text(r.ability,15,TEXT,false);hero.addView(ability,new LinearLayout.LayoutParams(0,-2,1));add(l,hero,-1,-2,14);add(l,pill("Remove support token",false,()->{data.checkpoint();data.fabled.remove(id);data.supportPositions.remove(id);data.save();closeSheet();showBoard();}),-1,48,0);});}
 void fabledMenu(){List<GrimoireData.Role> roles=new ArrayList<>();for(GrimoireData.Role r:data.roles.values())if(r.team.equals("fabled")||r.team.equals("loric"))roles.add(r);openBottom("Fabled & Loric",740,l->{LinearLayout controls=row();EditText search=edit("Find support role","");controls.addView(search,new LinearLayout.LayoutParams(0,dp(48),1));LinearLayout v=vertical();boolean[] all={true};Runnable[] render={null};render[0]=()->{v.removeAllViews();String query=search.getText().toString().toLowerCase(Locale.US);for(String team:new String[]{"fabled","loric"}){ArrayList<GrimoireData.Role> filtered=new ArrayList<>();for(GrimoireData.Role r:roles)if(r.team.equals(team)&&(all[0]||data.scriptIds.contains(r.id))&&r.name.toLowerCase(Locale.US).contains(query))filtered.add(r);if(filtered.isEmpty())continue;section(v,team.equals("fabled")?"Fabled":"Loric");NativePicker.rows(this,v,filtered,true,r->{data.checkpoint();if(data.fabled.contains(r.id)){data.fabled.remove(r.id);data.supportPositions.remove(r.id);}else{data.fabled.add(r.id);setupPing(r);}data.save();board.reload();render[0].run();},(r,t)->{if(data.fabled.contains(r.id)){t.view.setBackground(bg(RAISED,GOLD,10));t.name.setText(r.name+" ✓");t.view.setContentDescription(r.name+(r.setup?", setup warning":"")+", in play, tap to remove");if(r.setup)t.badge.setVisibility(View.VISIBLE);}});}};controls.addView(NativePicker.viewButton(this,()->render[0].run()),lp(144,48));add(l,controls,-1,48,6);AnimatedSegments scope=new AnimatedSegments(this,new String[]{"All support","Script only"},null,all[0]?0:1,i->{all[0]=i==0;render[0].run();});add(l,scope,-1,48,4);watch(search,q->render[0].run());render[0].run();l.addView(scroll(v),new LinearLayout.LayoutParams(-1,0,1));add(l,pill("Done",true,()->{closeSheet();showBoard();}),-1,48,0);});}
 void bluffMenu(){openBottom("Demon bluffs",650,l->{LinearLayout v=vertical();add(v,text("Select up to three out-of-play good roles.",13,MUTED,false),-1,-2,8);for(GrimoireData.Role r:data.scriptRoles()){if(r.evil()||!Arrays.asList("townsfolk","outsider").contains(r.team)||data.players.stream().anyMatch(p->p.roleId.equals(r.id)||p.perceived.equals(r.id)))continue;LinearLayout q=roleLine(r,()->{if(data.bluffs.contains(r.id))data.bluffs.remove(r.id);else if(data.bluffs.size()<3)data.bluffs.add(r.id);else{toast("Only three bluffs");return;}data.save();bluffMenu();});if(data.bluffs.contains(r.id))q.setBackground(bg(RAISED,GOLD,12));add(v,q,-1,54,5);}l.addView(scroll(v),new LinearLayout.LayoutParams(-1,0,1));add(l,pill("Done",true,()->closeSheet()),-1,48,0);});}
 /** A keyboard changes the gold canvas bounds. Relayout the existing Notes editor,
     never replace its text, focus, cursor, selection, or composition session. */
 private final GrimReferencePanels grimReference=new GrimReferencePanels(this);
 void resizeNotesDrawer(){grimReference.resizeNotes();}
 void keepNoteCaretVisible(EditText e){grimReference.keepCaret(e);}
 void openNotes(){grimReference.openNotes();}
 void reference(){grimReference.reference();}
 private final NightPanelController nightPanel=new NightPanelController(this);
 void openNight(){nightPanel.open();}
 void decorateNightMark(TextView mark,boolean complete,String label,boolean animate){nightPanel.decorateMark(mark,complete,label,animate);}
 static String nightSeatKey(String role,GrimoireData.Player p){return NightChecklist.seatKey(role,p);}
 static boolean hasNightSeatKeys(JSONObject checked,String role){return NightChecklist.hasSeatKeys(checked,role);}
 static boolean nightSeatComplete(JSONObject checked,String role,GrimoireData.Player p){return NightChecklist.seatComplete(checked,role,p);}
 static boolean nightGroupComplete(JSONObject checked,String role,List<GrimoireData.Player> visible){return NightChecklist.groupComplete(checked,role,visible);}
 static void setNightSeats(JSONObject checked,String role,List<GrimoireData.Player> all,List<GrimoireData.Player> changed,boolean done){NightChecklist.setSeats(checked,role,all,changed,done);}
 void renderNightDrawer(boolean animate){nightPanel.render(animate);}
 static String nightInstruction(String text,GrimoireData.Role role){return NightChecklist.instruction(text,role);}
 boolean isPanelFolderDragging(){return folderDragActive;}
 void postPanelAction(Runnable action,int delay){handler.postDelayed(action,delay);}
 boolean showNotInPlay=false;
 void stepPhase(int delta){if(townsUi!=null&&townsUi.linkedPlaying()){if(delta>0)requestTownPhase("night".equals(data.phase)?"day":"night");else toast("Town phases move forward. Send a public prompt instead.");return;}if(delta>0){if(data.phase.equals("night"))data.phase="day";else{data.phase="night";data.day++;}}else{if(data.phase.equals("day"))data.phase="night";else if(data.day>1){data.day--;data.phase="day";}}data.save();showBoard();openNight();}
 void openInfo(){TokenStudio.showHub(this,data);}
 /** Return to the exact parked Info scene after editing a custom token. */
 boolean restoreInfoParent(){if(activePage!=null&&"Info".equals(activePage.caption))return true;boolean found=false;for(SheetPage p:sheetHistory)if("Info".equals(p.caption)){found=true;break;}if(!found)return false;while(activePage!=null&&!"Info".equals(activePage.caption)&&!sheetHistory.isEmpty())restoreParentSheet();return activePage!=null&&"Info".equals(activePage.caption);}
 private final ScriptFileController scriptFiles=new ScriptFileController(this);
 void resetOptions(){scriptFiles.resetOptions();}
 void importScriptMenu(Runnable back){scriptFiles.importMenu(back);}
 void importScriptPaste(Runnable back){scriptFiles.importPaste(back);}
 void importScriptURL(Runnable back){scriptFiles.importURL(back);}
 public void useOfficialEdition(String id){useOfficialEdition(id,false);}
 void useOfficialEdition(String id,boolean remainInEditions){scriptFiles.useOfficialEdition(id,remainInEditions);}
 public void usePublicScript(JSONArray script){applyPublicScript(script,true,inEditionSetup());}
 public void useCatalogueScript(JSONArray script){applyPublicScript(script,false,inEditionSetup());}
 private void applyPublicScript(JSONArray script,boolean autoSave,boolean remainInEditions){scriptFiles.applyPublicScript(script,autoSave,remainInEditions);}
 void retainSavedScriptArt(JSONArray normalized,boolean announce){scriptFiles.retainSavedScriptArt(normalized,announce);}
 public void savePublicScript(JSONArray script){scriptFiles.savePublicScript(script);}
 void pick(int kind){scriptFiles.pick(kind);}
 void exportDamagedSave(){scriptFiles.exportDamagedSave();}
 void exportBackup(){scriptFiles.exportBackup();}
 @Override protected void onActivityResult(int request,int result,Intent intent){super.onActivityResult(request,result,intent);scriptFiles.activityResult(request,result,intent);}
 View folderFor(String label){return "Cover".equals(label)?coverDrawer:"Night".equals(label)?nightDrawer:"Notes".equals(label)?notesDrawer:null;}
 TextView tabFor(String label){return "Cover".equals(label)?coverTab:"Night".equals(label)?nightTab:"Notes".equals(label)?notesTab:extraPullTabs.get(label);}
 boolean visiblePullTab(String label){TextView tab=tabFor(label);return tab!=null&&tab.getVisibility()==View.VISIBLE&&edgeSlots.containsKey(label);}
 View movingFolder(View folder){return folder instanceof FrameLayout&&((FrameLayout)folder).getChildCount()>0?((FrameLayout)folder).getChildAt(0):folder;}
 String currentFolder(){if(nightDrawer!=null)return "Night";if(notesDrawer!=null)return "Notes";if(coverDrawer!=null)return "Cover";return null;}
 float folderTravel(String label,View folder){int len=folder==null?0:edgeVertical(label)?folder.getWidth():folder.getHeight();if(len<=0&&folder!=null&&folder.getLayoutParams()!=null)len=edgeVertical(label)?folder.getLayoutParams().width:folder.getLayoutParams().height;if(len<=0)len="Cover".equals(label)?(edgeVertical(label)?pullRailWidth():pullRailHeight()):edgeVertical(label)?Math.min(dp(440)+closeClearance(label),pullRailWidth()):pullRailHeight();return Math.max(1,len-(!"Cover".equals(label)&&!compactHorizontalNight(label)&&!compactHorizontalSheet(label)&&edgeSlots.containsKey(label)?pullExtent():0));}
 void setMovingOffset(String label,View moving,float offset){if(moving==null)return;if(adaptiveGrim()&&!"Cover".equals(label)){moving.setTranslationX(0);moving.setTranslationY(0);return;}float d=edgeSign(label)*offset;moving.setTranslationX(edgeVertical(label)?d:0);moving.setTranslationY(edgeVertical(label)?0:d);}
 void setFolderMotion(String label,float offset){View folder=folderFor(label);if(folder==null)return;View moving=movingFolder(folder);float d=Math.max(0,Math.min(folderTravel(label,folder),offset));if(moving!=null){moving.animate().cancel();setMovingOffset(label,moving,d);}if("Cover".equals(label)&&board!=null)board.setVisibility(adaptiveGrim()&&data.covered?View.INVISIBLE:d>.5f?View.VISIBLE:View.INVISIBLE);updatePullOcclusion();}
 void settleFolder(String label){View folder=folderFor(label);if(folder==null)return;View moving=movingFolder(folder);if(data.reduceMotion){setFolderMotion(label,0);return;}float from=Math.abs(edgeVertical(label)?moving.getTranslationX():moving.getTranslationY());android.animation.ValueAnimator a=android.animation.ValueAnimator.ofFloat(from,0);a.setDuration(170);a.addUpdateListener(v->{if(folderFor(label)==folder)setFolderMotion(label,(float)v.getAnimatedValue());});a.start();}
 void bindFolderHandle(View handle,String label,Runnable toggle){pullGeometry.bindHandle(handle,label,toggle);}
 void setPanelFolderDragging(boolean dragging){folderDragActive=dragging;}
 CharactersUi glossaryPage;
 private boolean inCreator(){return "home".equals(screen)&&currentHomeTab==6&&glossaryPage!=null&&glossaryPage.creating();}
 // An attached, live view of the preceding page follows the gesture. Never
 // capture a bitmap of a private reveal, a player board or a camera preview.
 private final class LocalBack {
  final ViewGroup anchor;
  final View previous;
  final FrameLayout frame;final FrameLayout clip;final Map<View,Float> childOffsets=new LinkedHashMap<>();
  LocalBack(ViewGroup anchor,View previous){
   this.anchor=anchor;this.previous=previous;
   frame=new FrameLayout(MainActivity.this);
   frame.setBackgroundColor(BG);
   frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
   frame.addView(previous,new FrameLayout.LayoutParams(-1,anchor instanceof ScrollView&&!(previous instanceof ScrollView)?-2:-1));
   clip=new FrameLayout(MainActivity.this);clip.setClipChildren(true);clip.addView(frame,new FrameLayout.LayoutParams(-1,-1));
   int[] local=new int[2],origin=new int[2];anchor.getLocationOnScreen(local);root.getLocationOnScreen(origin);
   FrameLayout.LayoutParams bounds=new FrameLayout.LayoutParams(anchor.getWidth(),anchor.getHeight());
   bounds.leftMargin=local[0]-origin[0];bounds.topMargin=local[1]-origin[1];
   clip.setElevation(dp(12));root.addView(clip,bounds);
   layoutBackLayer(clip,anchor);if(previous instanceof ScrollView sc&&previous.getTag() instanceof Integer y)sc.scrollTo(0,y);for(int i=0;i<anchor.getChildCount();i++){View child=anchor.getChildAt(i);childOffsets.put(child,child.getTranslationX());}frame.setTranslationX(-anchor.getWidth());
  }
  void move(float f,int direction){frame.setTranslationX(-anchor.getWidth()*(1-f));for(Map.Entry<View,Float> e:childOffsets.entrySet())e.getKey().setTranslationX(e.getValue()+anchor.getWidth()*f);}
  void close(){for(Map.Entry<View,Float> e:childOffsets.entrySet())e.getKey().setTranslationX(e.getValue());frame.removeAllViews();if(clip.getParent() instanceof ViewGroup parent)parent.removeView(clip);}
 }
 private LocalBack localPreview(View view){
  if(data.reduceMotion||!(view instanceof ViewGroup group)||group.getWidth()<1)return null;
  View prior=null;
  if(inCreator()&&view==glossaryPage.body)prior=glossaryPage.previousList;
  if(hasSettingsSubpage()&&view==settingsHub.scroller())prior=settingsHub.previousPage();
  return prior!=null&&prior.getParent()==null?new LocalBack(group,prior):null;
 }
 private boolean customBackRoute(){return addStrip!=null||homeEditDiscard!=null||hasActiveSheet()||currentFolder()!=null||!"home".equals(screen)||currentHomeTab!=0;}
 private View backTarget(){if("home".equals(screen)&&currentHomeTab==5&&townsUi!=null&&townsUi.hasBack())return townsUi.backTarget();if(privateOverlayView!=null)return privateOverlayView;if("draw".equals(screen))return drawStage;if(dockSurface!=null)return dockSurface;String label=currentFolder();if(label!=null)return movingFolder(folderFor(label));if(inCreator())return glossaryPage.body;if(hasSettingsSubpage())return settingsHub.scroller();AdaptiveCataloguePane pane=AdaptiveCataloguePane.active(this);if("home".equals(screen)&&pane!=null&&!pane.shown.isEmpty())return pane.detail;return root;}
 android.window.OnBackInvokedCallback registerBack(Window w,Supplier<View> target,Supplier<Boolean> folder,Runnable commit){
  if(Build.VERSION.SDK_INT<33||w==null)return null;android.window.OnBackInvokedCallback cb;
  if(Build.VERSION.SDK_INT>=34){cb=new android.window.OnBackAnimationCallback(){LocalBack local;View preview;String label;boolean isFolder;float tx,ty;int edge=android.window.BackEvent.EDGE_LEFT;
   public void onBackStarted(android.window.BackEvent e){if(local!=null)local.close();preview=target.get();local=localPreview(preview);label=currentFolder();isFolder=folder.get()&&label!=null;edge=e.getSwipeEdge();if(preview!=null){preview.animate().cancel();preview.setAlpha(1f);tx=preview.getTranslationX();ty=preview.getTranslationY();if(preview==sheetSurface){prepareSheetBackLayer();if(!sheetHistory.isEmpty()&&sheet!=null&&sheet.getWindow()!=null)sheet.getWindow().setDimAmount(.18f);}else if(preview==root&&!isFolder){prepareRootBackLayer();if(slideContent!=null&&rootBackPreview!=null){int dir=homeSlideDirection(currentHomeTab,homeBackTab());rootBackPreview.setTranslationX(data.reduceMotion?0:dir*preview.getWidth());}}}}
   public void onBackProgressed(android.window.BackEvent e){if(preview==null||data.reduceMotion)return;float f=e.getProgress();if(local!=null){local.move(f,edge==android.window.BackEvent.EDGE_LEFT?1:-1);return;}if(isFolder){setFolderMotion(label,folderTravel(label,folderFor(label))*f);}else{float d=preview==sheetSurface?Math.max(1,preview.getHeight()):Math.max(1,preview.getWidth());float direction=edge==android.window.BackEvent.EDGE_LEFT?1f:-1f;if(preview==sheetSurface&&activePage!=null&&activePage.edgePullKey!=null){String pull=activePage.edgePullKey;setMovingOffset(pull,preview,folderTravel(pull,preview)*f);}else if(preview==sheetSurface){preview.setTranslationY(ty+d*.65f*f);preview.setTranslationX(tx);if(preview==dockSurface)positionDock(Math.max(0,Math.round(d*(1-f*.65f))),false);}else if(preview==root&&slideContent!=null&&rootBackPreview!=null){float tabDirection=homeSlideDirection(currentHomeTab,homeBackTab());slideContent.setTranslationX(-tabDirection*d*f);rootBackPreview.setTranslationX(tabDirection*d*(1-f));if(slideIndicator!=null)slideIndicator.setX(slideIndicatorX+(slideIndicatorTarget-slideIndicatorX)*f);}else if(preview==root&&rootBackPreview==null||hasSettingsSubpage()&&preview==settingsHub.scroller()){/* protected surface remains opaque when no genuine preceding view exists */}else preview.setTranslationX(tx+direction*d*.80f*f);}}
   public void onBackCancelled(){if(local!=null){local.close();local=null;preview=null;return;}if(preview==null)return;if(isFolder)settleFolder(label);else{if(slideContent!=null){slideContent.animate().translationX(0).setDuration(data.reduceMotion?0:170).start();if(rootBackPreview!=null)rootBackPreview.animate().translationX(homeSlideDirection(currentHomeTab,homeBackTab())*preview.getWidth()).setDuration(data.reduceMotion?0:170).start();if(slideIndicator!=null)slideIndicator.animate().x(slideIndicatorX).setDuration(data.reduceMotion?0:170).start();}final FrameLayout oldRootLayer=rootBackPreview,oldSheetLayer=sheetBackPreview;preview.animate().translationX(tx).translationY(ty).setDuration(data.reduceMotion?0:170).withEndAction(()->{if(rootBackPreview==oldRootLayer&&sheetBackPreview==oldSheetLayer)clearBackLayers();}).start();if(preview==dockSurface)positionDock(preview.getHeight(),true);if(preview==sheetSurface&&sheet!=null&&sheet.getWindow()!=null)sheet.getWindow().setDimAmount(sheetHistory.isEmpty()?.64f:.30f);}preview=null;}
   public void onBackInvoked(){if(local!=null){local.close();local=null;}View old=preview;preview=null;if(old!=null&&!isFolder&&old!=dockSurface&&old!=sheetSurface){old.setTranslationX(tx);old.setTranslationY(ty);}clearBackLayers();completingPredictiveBack=old!=null;try{commit.run();}finally{completingPredictiveBack=false;}}
  };}else cb=()->commit.run();w.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,cb);return cb;
 }
 void updateBackRegistration(){if(Build.VERSION.SDK_INT<33||root==null)return;if(customBackRoute()){if(rootBack==null)rootBack=registerBack(getWindow(),()->backTarget(),()->dockSurface==null&&currentFolder()!=null&&!adaptiveGrim(),()->handleBack());}else if(rootBack!=null){getWindow().getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(rootBack);rootBack=null;}}
 private void handleBack(){if(addStrip!=null){dismissAddStrip();return;}if(privateOverlayBack!=null){privateOverlayBack.run();return;}if(hasActiveSheet()){dismissUserSheet();return;}if(inCreator()){glossaryPage.returnToList();return;}if(backSettingsPage())return;AdaptiveCataloguePane pane=AdaptiveCataloguePane.active(this);if("home".equals(screen)&&pane!=null&&!pane.shown.isEmpty()){pane.clear();return;}if("home".equals(screen)&&currentHomeTab==5&&townsUi!=null&&townsUi.hasBack()){townsUi.goBack();return;}if(screen.equals("private")){if(privateOverlayBack!=null)privateOverlayBack.run();else returnToGrimoire();return;}if(screen.equals("draw")){showDrawHandover();return;}if(nightDrawer!=null){openNight();return;}if(notesDrawer!=null){openNotes();return;}if(coverDrawer!=null){toggleCoverDrawer(true);return;}if(screen.equals("board")){showHome();return;}if(screen.equals("home")&&currentHomeTab!=0){if(currentHomeTab==4){closeSettings(false);return;}int back=homeBackTab();currentHomeTab=back;showHome();return;}if(screen.equals("home")&&homeEditDiscard!=null){Runnable discard=homeEditDiscard;discard.run();return;}super.onBackPressed();}
 @Override public void onBackPressed(){handleBack();}

 final class ConcealedToken extends View{final int number;boolean available;boolean ownShadow=true,keepTakenNumber=false;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);ConcealedToken(Context c,int n,boolean available){super(c);this.number=n;this.available=available;setLayerType(View.LAYER_TYPE_SOFTWARE,null);setFocusable(available);setClickable(available);}
 void updateAvailability(boolean open,boolean interactive){if(available!=open){available=open;invalidate();}setEnabled(interactive);setFocusable(interactive);setClickable(interactive);}
 @Override protected void onDraw(Canvas c){float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)*.87f;paint.setColor(0xff0e0717);if(available&&ownShadow)paint.setShadowLayer(dp(3),0,dp(3),0xaa000000);c.drawCircle(x,y,r,paint);paint.clearShadowLayer();paint.setShader(new RadialGradient(x-r*.25f,y-r*.3f,r*1.35f,available?new int[]{0xff393939,0xff232323,0xff101010}:new int[]{0xff1b1b1b,0xff121212,0xff090909},null,Shader.TileMode.CLAMP));c.drawCircle(x,y,r,paint);paint.setShader(null);Bitmap felt=data.image("token/background-img2.webp");if(felt!=null){paint.setShader(new BitmapShader(felt,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT));paint.setAlpha(grainAlpha(available?190:130));c.drawCircle(x,y,r,paint);paint.setAlpha(255);paint.setShader(null);}paint.setStyle(Paint.Style.FILL);paint.setTypeface(titleFont);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(r*.65f);paint.setColor(available?0xfff5e8ce:0xff777777);c.drawText(available||keepTakenNumber?String.valueOf(number):"✓",x,y-(paint.ascent()+paint.descent())/2,paint);}
 }
 static final class HomeSeal extends View {
 final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
 HomeSeal(Context c){super(c);}
 @Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();if(w<=0||h<=0)return;float size=Math.min(w*.73f,h*.78f);if(size<20)return;float x=w/2f,y=h*.5f,r=size/2f; p.setShader(new RadialGradient(x,y,r*1.22f,new int[]{0x224e306e,0x003b2059},null,Shader.TileMode.CLAMP));c.drawCircle(x,y,r*1.22f,p);p.setShader(null);c.save();c.translate(x,y);c.scale(r/100f,r/100f);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.7f);p.setColor(0x339fc18a);c.drawCircle(0,0,96,p);p.setColor(0x55e5c17b);c.drawCircle(0,0,91,p);c.drawCircle(0,0,75,p);p.setColor(0x448d78a8);c.drawCircle(0,0,71,p);for(int i=0;i<60;i++){float a=(float)(i*Math.PI/30);float outer=87,inner=i%5==0?78:84;p.setStrokeWidth(i%5==0?1.7f:.65f);p.setColor(i%5==0?0x99d9b475:0x447d6b9b);c.drawLine((float)Math.sin(a)*outer,(float)Math.cos(a)*outer,(float)Math.sin(a)*inner,(float)Math.cos(a)*inner,p);}
 p.setStyle(Paint.Style.FILL);p.setColor(0x44e5c17b);p.setTypeface(Typeface.SERIF);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(10);c.drawText("XII",0,-62,p);c.drawText("III",61,3,p);c.drawText("VI",0,68,p);c.drawText("IX",-61,3,p);
 p.setStyle(Paint.Style.FILL);p.setColor(0x5510081d);Path tower=new Path();tower.moveTo(-25,51);tower.lineTo(-25,-13);tower.lineTo(-32,-13);tower.lineTo(-16,-27);tower.lineTo(-16,-38);tower.lineTo(0,-57);tower.lineTo(16,-38);tower.lineTo(16,-27);tower.lineTo(32,-13);tower.lineTo(25,-13);tower.lineTo(25,51);tower.close();c.drawPath(tower,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.9f);p.setColor(0x88c9a267);c.drawPath(tower,p);c.drawLine(-30,51,30,51,p);c.drawLine(-17,36,17,36,p);c.drawCircle(0,-7,12,p);c.drawLine(0,-7,0,-16,p);c.drawLine(0,-7,6,-2,p);c.drawRect(-6,20,6,36,p);p.setColor(0x336a5383);c.drawLine(-24,12,24,12,p);c.drawLine(-24,41,24,41,p);p.setStyle(Paint.Style.FILL);c.restore();}
 }
}
