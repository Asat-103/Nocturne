package com.pocketgrimoire.v2.nativeapp;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.Arrays;

/** Hierarchical settings scene. Parent scroll position is retained per page; no dialog stack for basic navigation. */
final class SettingsHub {
 static final String[] NAMES={"Appearance","Personalization","Grimoire","Scripts & PDF","Data & backups","About"};
 static final String[] ICONS={"palette","layout-grid","book-open","file-text","folder-open","info"};
 static final String[] DETAILS={"Theme, colour and materials","Tabs, panels and layout","Display and interaction","Logos, discovery and PDF","Game archives and restore","Version, credits and help"};
 static final String[] ROUTES={"appearance","personalization","grimoire","scripts","data","about"};
 static int touchDp(MainActivity h){return Math.max(48,(int)Math.ceil(h.touchSize()/(h.getResources().getDisplayMetrics().density*h.layoutScale())));}
 static void tactileToggle(MainActivity h,LinearLayout host,String label,boolean value,java.util.function.Consumer<Boolean> on){h.switchRow(host,label,value,on);View control=host.getChildAt(host.getChildCount()-1);control.setMinimumHeight(Math.max(h.touchSize(),h.dp(52)));ViewGroup.LayoutParams params=control.getLayoutParams();params.height=-2;control.setLayoutParams(params);}
 static LinearLayout readableAction(MainActivity h,String glyph,String label,Runnable action){LinearLayout row=h.actionRow(glyph,label,action);TextView title=(TextView)row.getChildAt(1);title.setSingleLine(false);title.setHorizontallyScrolling(false);h.fitTwoLines(title,10.5f,15);row.setMinimumHeight(Math.max(h.touchSize(),h.dp(52)));return row;}
 static TextView readablePill(MainActivity h,String label,boolean primary,Runnable run){TextView b=h.pill(label,primary,run);h.fitTwoLines(b,11,14);b.setMinHeight(Math.max(h.touchSize(),h.dp(48)));return b;}
 void readableActionGroup(LinearLayout parent,String caption,String[] icons,String[] labels,Runnable[] actions){h.sectionLine(parent,caption,null,7);LinearLayout group=h.vertical();group.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,12));group.setClipToOutline(true);for(int i=0;i<labels.length;i++){if(i>0)h.actionDivider(group);LinearLayout row=readableAction(h,icons[i],labels[i],actions[i]);row.setBackground(h.actionSurface(Color.TRANSPARENT,0,0,MainActivity.TEXT));h.add(group,row,-1,-2,0);}h.add(parent,group,-1,-2,10);}
 static boolean split(MainActivity h){AdaptiveWindow w=AdaptiveWindow.of(h);return w.workspace()&&(w.separatingHinge()==null?w.contentWidthDp()>=720:w.leftPanePx()-w.railWidthPx()>=Math.round(220*w.density)&&w.rightPanePx()>=Math.round(320*w.density));}
 final MainActivity h;final LinearLayout host;final boolean splitMode;LinearLayout page,splitHost,splitNav;ScrollView detailScroll,categoryScroll;TextView detailTitle,fittedHeader;View.OnLayoutChangeListener fittedListener,detailTitleListener;int detailWidth;
 SettingsHub(MainActivity h,LinearLayout host){this.h=h;this.host=host;splitMode=split(h);draw(false,1);}
 String visibleRoute(){return splitMode&&h.settingsRoute.isEmpty()?"appearance":h.settingsRoute;}
 String selectedCategory(){String r=visibleRoute();return r.startsWith("appearance/")?"appearance":r;}
 boolean child(){return splitMode?h.settingsRoute.startsWith("appearance/"):!"".equals(h.settingsRoute);}
 ScrollView scroller(){if(splitMode)return detailScroll;View v=host;while(v.getParent() instanceof View){v=(View)v.getParent();if(v instanceof ScrollView)return (ScrollView)v;}return null;}
 int usableWidthDp(){return splitMode&&detailWidth>0?Math.round(detailWidth/h.getResources().getDisplayMetrics().density):h.getResources().getConfiguration().screenWidthDp;}
 void remember(){ScrollView s=scroller();if(s!=null)h.settingsOffsets.put(visibleRoute(),s.getScrollY());}
 String parent(String route){return route.startsWith("appearance/")?"appearance":"";}
 final java.util.Map<String,LinearLayout> history=new java.util.HashMap<>();
 LinearLayout previousPage(){return history.get(parent(h.settingsRoute));}
 boolean back(){if(!child())return false;gotoPage(parent(h.settingsRoute),-1);return true;}
 void gotoPage(String route,int dir){if(splitMode&&route.equals(visibleRoute()))return;remember();if(dir>0&&page!=null)history.put(visibleRoute(),page);else history.remove(visibleRoute());h.settingsRoute=route;draw(true,dir);}
 void repaint(){remember();View focus=page==null?null:page.findFocus();String desc=focus==null||focus.getContentDescription()==null?null:focus.getContentDescription().toString();draw(false,1);if(desc!=null){View found=findDescription(page,desc);if(found!=null)found.requestFocus();}}
 View findDescription(View v,String d){if(d.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View result=findDescription(group.getChildAt(i),d);if(result!=null)return result;}}return null;}
 void draw(boolean animate,int dir){
  String route=visibleRoute();
  if(splitMode)mountSplit(route);else{host.removeAllViews();host.setGravity(Gravity.CENTER_VERTICAL);page=h.vertical();h.add(host,page,-1,-2,0);}
  page.setTag("settings-page:"+route);
  if(!syncHeader()&&child()&&!splitMode)heading(caption(route));
  switch(route){
   case "appearance":appearance();break;
   case "appearance/colours":colours();break;
   case "appearance/surface":material();break;
   case "appearance/typography":typography();break;
   case "personalization":personalization();break;
   case "grimoire":grimoire();break;
   case "scripts":scriptPreferences();break;
   case "data":data();break;
   case "about":about();break;
   default:root();break;
  }
  final LinearLayout shown=page;final int y=h.settingsOffsets.getOrDefault(route,0);
  ScrollView sc=scroller();if(sc!=null){if(animate)sc.scrollTo(0,0);sc.post(()->{if(page==shown&&route.equals(visibleRoute()))sc.scrollTo(0,y);});}
  if(animate&&!h.data.reduceMotion){shown.setTranslationX(dir*h.dp(28));shown.setAlpha(1f);shown.animate().translationX(0).setDuration(220).start();}
  h.updateBackRegistration();
 }
 /** Persistent categories and independently scrolling details. The same route bodies are reused. */
 void mountSplit(String route){
  AdaptiveWindow w=AdaptiveWindow.of(h);int pad=host.getPaddingLeft()+host.getPaddingRight(),width=Math.max(1,w.contentWidthPx()-pad);
  int left=w.separatingHinge()!=null?Math.max(h.dp(180),w.leftPanePx()-w.railWidthPx()-host.getPaddingLeft()-h.dp(6)):Math.min(h.dp(240),Math.round(width*.34f));
  int gutter=w.separatingHinge()!=null?w.hingeGapPx()+h.dp(12):h.dp(12);detailWidth=Math.max(1,Math.min(width-left-gutter,Math.round(760*w.density)));
  if(splitHost==null||splitHost.getParent()!=host){
   host.removeAllViews();host.setGravity(Gravity.TOP);splitHost=h.row();splitHost.setTag("settings-adaptive-split");splitHost.setGravity(Gravity.TOP);host.addView(splitHost,new LinearLayout.LayoutParams(-1,-1));
   splitNav=h.vertical();splitNav.setPadding(h.dp(5),h.dp(6),h.dp(5),h.dp(6));categoryScroll=h.scroll(splitNav);categoryScroll.setFillViewport(true);categoryScroll.setTag("settings-category-scroll");categoryScroll.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,14));splitHost.addView(categoryScroll,new LinearLayout.LayoutParams(left,-1));
   LinearLayout right=h.vertical();LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,-1,1);rp.leftMargin=gutter;splitHost.addView(right,rp);
   detailTitle=h.title("",21);detailTitle.setGravity(Gravity.CENTER_VERTICAL);h.add(right,detailTitle,-1,44,5);
   detailScroll=new ScrollView(h);detailScroll.setFillViewport(false);detailScroll.setVerticalScrollBarEnabled(false);detailScroll.setTag("settings-detail-scroll");right.addView(detailScroll,new LinearLayout.LayoutParams(-1,0,1));
  }
  LinearLayout.LayoutParams titleParams=(LinearLayout.LayoutParams)detailTitle.getLayoutParams();titleParams.width=detailWidth;titleParams.gravity=Gravity.CENTER_HORIZONTAL;detailTitle.setLayoutParams(titleParams);detailTitle.setText(caption(route));detailTitle.setContentDescription(caption(route)+" settings");detailTitle.setTypeface(h.titleFont);if(detailTitleListener!=null)detailTitle.removeOnLayoutChangeListener(detailTitleListener);detailTitleListener=h.fitMeasuredHeading(detailTitle,21);
  int navY=categoryScroll.getScrollY();splitNav.removeAllViews();
  for(int i=0;i<ROUTES.length;i++){final int at=i;boolean selected=ROUTES[i].equals(selectedCategory());LinearLayout row=h.row();row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(h.dp(8),h.dp(9),h.dp(7),h.dp(9));row.setBackground(h.innerBg(selected?MainActivity.RAISED:MainActivity.SURFACE,selected?MainActivity.GOLD:0,14,5));row.setSelected(selected);
   ImageView icon=new ImageView(h);icon.setImageDrawable(IconGlyph.drawable(h,ICONS[i],selected?MainActivity.GOLD:MainActivity.MUTED,22));row.addView(icon,h.lp(34,34));icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   LinearLayout words=h.vertical();TextView title=h.text(NAMES[i],14,selected?MainActivity.GOLD:MainActivity.TEXT,false);title.setTypeface(AppTypography.bold(h,h.data.bodyFont));title.setMaxLines(2);h.add(words,title,-1,-2,3);TextView subtitle=h.text(DETAILS[i],11,MainActivity.MUTED,false);subtitle.setMaxLines(3);h.add(words,subtitle,-1,-2,0);LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(0,-2,1);wp.leftMargin=h.dp(7);row.addView(words,wp);
   if(selected){ImageView check=new ImageView(h);check.setImageDrawable(IconGlyph.drawable(h,"check",MainActivity.GOLD,18));row.addView(check,h.lp(22,22));check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
   row.setContentDescription(NAMES[i]+" · "+DETAILS[i]+(selected?", selected":""));row.setMinimumHeight(Math.max(h.touchSize(),h.dp(68)));row.setFocusable(true);row.setOnClickListener(v->{h.haptic();gotoPage(ROUTES[at],1);});h.pressFeedback(row);h.add(splitNav,row,-1,-2,3);
  }
  categoryScroll.post(()->categoryScroll.scrollTo(0,navY));
  detailScroll.removeAllViews();page=h.vertical();page.setPadding(0,0,0,h.dp(8));ScrollView.LayoutParams pageParams=new ScrollView.LayoutParams(detailWidth,-2,Gravity.CENTER_HORIZONTAL);detailScroll.addView(page,pageParams);
 }
 String caption(String route){switch(route){case "appearance":return "Appearance";case "appearance/colours":return "Theme & colour";case "appearance/surface":return "Material";case "appearance/typography":return "Typography & scale";case "personalization":return "Personalization";case "grimoire":return "Grimoire";case "scripts":return "Scripts & PDF";case "data":return "Data & backups";case "about":return "About";default:return "Settings";}}
 /** Child pages replace the pinned Settings header, rather than add another tall title row. */
 boolean syncHeader(){View anchor=splitMode?host:scroller();if(anchor==null||!(anchor.getParent() instanceof LinearLayout))return false;LinearLayout shell=(LinearLayout)anchor.getParent();LinearLayout bar=null;for(int i=0;i<shell.getChildCount();i++){View sibling=shell.getChildAt(i);if(sibling==anchor)break;if(sibling instanceof LinearLayout)bar=(LinearLayout)sibling;}if(bar==null)return false;
  View old=bar.findViewWithTag("settings-header-back");if(old!=null&&old.getParent()==bar)bar.removeView(old);
  TextView label=null;View known=bar.findViewWithTag("settings-header-title");if(known instanceof TextView)label=(TextView)known;else for(int i=0;i<bar.getChildCount();i++){View child=bar.getChildAt(i);if(child instanceof TextView&&"Settings".contentEquals(((TextView)child).getText())){label=(TextView)child;break;}}
  if(label==null)return false;label.setTag("settings-header-title");String display=splitMode?"Settings":caption(h.settingsRoute);if(child()&&!splitMode){switch(h.settingsRoute){case "appearance/colours":display="Colours";break;case "appearance/typography":display="Typography";break;case "personalization":display="Personalize";break;case "data":display="Backups";break;}TextView back=h.vectorButton("chevron-left","Back to "+caption(parent(h.settingsRoute)),this::back);back.setTag("settings-header-back");back.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,15));LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(Math.max(h.dp(48),h.touchSize()),Math.max(h.dp(48),h.touchSize()));bp.rightMargin=h.dp(8);bar.addView(back,0,bp);}
  label.setTypeface(h.titleFont);label.setText(display);label.setContentDescription(display);if(fittedHeader!=null&&fittedListener!=null)fittedHeader.removeOnLayoutChangeListener(fittedListener);fittedHeader=label;fittedListener=h.fitMeasuredHeading(label,child()?22:23);return true;
 }
 void heading(String label){LinearLayout row=h.row();TextView back=h.vectorButton("chevron-left","Back to "+caption(parent(h.settingsRoute)),this::back);back.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,15));row.addView(back,h.lp(48,48));TextView title=h.title(label,21);h.fitLine(title,15,21);title.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,h.dp(48),1);lp.leftMargin=h.dp(12);row.addView(title,lp);h.add(page,row,-1,48,12);}
 void root(){
  String[] names=NAMES,icons=ICONS,details=DETAILS,routes=ROUTES;
  float usable=usableWidthDp()/Math.max(1f,h.uiScale());int columns=h.landscape()?(usable>=560?3:usable>=300?2:1):2;boolean rows=h.landscape();boolean shortWindow=h.getResources().getConfiguration().screenHeightDp<420;
  for(int i=0;i<names.length;i+=columns){LinearLayout row=h.row();for(int j=i;j<Math.min(i+columns,names.length);j++){final int index=j;LinearLayout cell=rows?compactTile(icons[j],names[j],details[j],()->gotoPage(routes[index],1),j==0):tile(icons[j],names[j],details[j],()->gotoPage(routes[index],1),j==0);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);if(i!=j)p.leftMargin=h.dp(8);row.addView(cell,p);}h.add(page,row,-1,rows?(shortWindow?72:82):136,rows?8:10);}
  TextView version=h.text(h.appVersionLabel(),12,MainActivity.MUTED,false);version.setGravity(Gravity.CENTER);version.setContentDescription(h.appVersionLabel());h.add(page,version,-1,30,8);
 }
 LinearLayout compactTile(String glyph,String name,String details,Runnable action,boolean hero){
  LinearLayout tile=h.row();tile.setGravity(Gravity.CENTER_VERTICAL);tile.setPadding(h.dp(9),h.dp(6),h.dp(9),h.dp(6));tile.setBackground(h.bg(hero?MainActivity.PANEL:MainActivity.SURFACE,hero?MainActivity.GOLD:MainActivity.LINE,16));ImageView icon=new ImageView(h);icon.setImageDrawable(IconGlyph.drawable(h,glyph,MainActivity.GOLD,22));icon.setBackground(h.bg(MainActivity.RAISED,0,10));icon.setPadding(h.dp(5),h.dp(5),h.dp(5),h.dp(5));tile.addView(icon,h.lp(34,36));LinearLayout words=h.vertical();TextView title=h.text(name,14,MainActivity.GOLD,false);title.setTypeface(AppTypography.bold(h,h.data.bodyFont));title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,h.dp(13));title.setMaxLines(2);h.fitTwoLines(title,10,13);h.add(words,title,-1,-2,3);TextView sub=h.text(details,11,MainActivity.MUTED,false);h.fitTwoLines(sub,9,11);h.add(words,sub,-1,-2,0);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=h.dp(7);tile.addView(words,p);tile.setContentDescription(name+" · "+details);tile.setFocusable(true);tile.setOnClickListener(v->{h.haptic();action.run();});h.pressFeedback(tile);return tile;
 }
 LinearLayout tile(String glyph,String name,String details,Runnable action,boolean hero){LinearLayout tile=h.vertical();tile.setGravity(Gravity.START);tile.setPadding(h.dp(12),h.dp(11),h.dp(12),h.dp(10));tile.setBackground(h.bg(hero?MainActivity.PANEL:MainActivity.SURFACE,hero?MainActivity.GOLD:MainActivity.LINE,16));LinearLayout line=h.row();ImageView icon=new ImageView(h);icon.setImageDrawable(IconGlyph.drawable(h,glyph,MainActivity.GOLD,24));icon.setBackground(h.bg(MainActivity.RAISED,0,12));icon.setPadding(h.dp(7),h.dp(7),h.dp(7),h.dp(7));line.addView(icon,h.lp(40,40));View space=new View(h);line.addView(space,new LinearLayout.LayoutParams(0,1,1));ImageView arrow=new ImageView(h);arrow.setImageDrawable(IconGlyph.drawable(h,"chevron-right",MainActivity.MUTED,16));line.addView(arrow,h.lp(18,24));h.add(tile,line,-1,40,4);TextView title=h.text(name,14,MainActivity.GOLD,false);title.setTypeface(AppTypography.bold(h,h.data.bodyFont));title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,h.dp(14));title.setMaxLines(2);title.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);h.add(tile,title,-1,32,2);TextView sub=h.text(details,12,MainActivity.MUTED,false);h.fitTwoLines(sub,9,12);sub.setGravity(Gravity.TOP);tile.addView(sub,new LinearLayout.LayoutParams(-1,0,1));tile.setContentDescription(name+" · "+details);tile.setFocusable(true);tile.setClickable(true);tile.setOnClickListener(v->{h.haptic();action.run();});h.pressFeedback(tile);return tile;}
 void rowTile(String glyph,String title,String description,Runnable action){rowTile(page,glyph,title,description,action,false);}
 void rowTile(LinearLayout target,String glyph,String title,String description,Runnable action,boolean grouped){LinearLayout row=h.row();row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(h.dp(10),h.dp(8),h.dp(9),h.dp(8));row.setBackground(grouped?h.innerBg(MainActivity.SURFACE,0,16,12):h.bg(MainActivity.SURFACE,MainActivity.LINE,13));ImageView icon=new ImageView(h);icon.setImageDrawable(IconGlyph.drawable(h,glyph,MainActivity.GOLD,22));icon.setPadding(h.dp(6),h.dp(6),h.dp(6),h.dp(6));icon.setBackground(h.bg(MainActivity.RAISED,0,10));row.addView(icon,h.lp(38,38));LinearLayout words=h.vertical();TextView tt=h.text(title,15,MainActivity.TEXT,false);tt.setTypeface(AppTypography.bold(h,h.data.bodyFont));h.fitTwoLines(tt,11,15);h.add(words,tt,-1,-2,2);TextView desc=h.text(description,12,MainActivity.MUTED,false);h.fitTwoLines(desc,10,12);h.add(words,desc,-1,-2,0);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=h.dp(9);row.addView(words,p);ImageView chevron=new ImageView(h);chevron.setImageDrawable(IconGlyph.drawable(h,"chevron-right",MainActivity.MUTED,18));row.addView(chevron,h.lp(22,30));row.setMinimumHeight(Math.max(h.touchSize(),h.dp(68)));row.setContentDescription(title+" · "+description);row.setFocusable(true);row.setOnClickListener(v->{h.haptic();action.run();});h.pressFeedback(row);h.add(target,row,-1,-2,grouped?3:8);}
 /** Two related cards share a row only when both have comfortable room; stacked on narrow phones. */
 void pairCards(LinearLayout left,LinearLayout right){
  if((splitMode||h.landscape())&&usableWidthDp()/Math.max(1f,h.uiScale())>=550){
   LinearLayout pair=h.row();pair.setGravity(Gravity.TOP);LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,-2,1),b=new LinearLayout.LayoutParams(0,-2,1);b.leftMargin=h.dp(8);pair.addView(left,a);pair.addView(right,b);h.add(page,pair,-1,-2,10);
  }else{h.add(page,left,-1,-2,10);h.add(page,right,-1,-2,8);}
 }
 void appearance(){
  colours();material();typography();
 }
 String label(String[] keys,String[] labels,String key){return labels[Math.max(0,Arrays.asList(keys).indexOf(key))];}
 void colours(){
  LinearLayout mode=h.card();h.sectionSubheading(mode,"Theme");String[] themeValues={"light","dark","midnight"};boolean compact=usableWidthDp()/Math.max(1f,h.uiScale())<360;
  AnimatedSegments modes=new AnimatedSegments(h,new String[]{"Light","Dark","AMOLED"},compact?null:new String[]{"sun","moon","moon-star"},Math.max(0,Arrays.asList(themeValues).indexOf(h.data.theme)),i->{h.data.theme=themeValues[i];h.data.save();h.applyTheme();h.refreshSettingsPage();}).setSelectionActionAfterAnimation(true);h.add(mode,modes,-1,touchDp(h),0);h.add(page,mode,-1,-2,10);
  LinearLayout colours=h.card();AppearanceSettings.colours(h,colours,splitMode?usableWidthDp():0);if("midnight".equals(h.data.theme))h.add(colours,h.text("AMOLED keeps the base pitch black. Colour tints the raised surfaces.",11,MainActivity.MUTED,false),-1,-2,1);h.add(page,colours,-1,-2,10);
 }
 void material(){
  LinearLayout texture=h.card();h.sectionSubheading(texture,"Surface texture");AppearanceSettings.surface(h,texture,usableWidthDp());h.add(page,texture,-1,-2,10);
  LinearLayout shape=h.card();h.sectionSubheading(shape,"Corner shape");String[] keys={"square","soft","rounded"};AnimatedSegments corners=new AnimatedSegments(h,new String[]{"Square","Soft","Rounded"},null,Math.max(0,Arrays.asList(keys).indexOf(h.data.cornerStyle)),i->{h.data.cornerStyle=keys[i];h.refreshCornerAppearance();}).setSelectionActionAfterAnimation(true).setContentDescriptions(new String[]{"Corner style Square","Corner style Soft","Corner style Rounded"});h.add(shape,corners,-1,touchDp(h),0);h.add(page,shape,-1,-2,8);
 }
 void headingCycle(LinearLayout target){
  String[] fonts={"Metamorphous","Vinque","Literata"};h.sectionSubheading(target,"Heading font");int initial=Math.max(0,Arrays.asList(fonts).indexOf(h.data.secondaryFont));
  android.graphics.Typeface[] faces=new android.graphics.Typeface[fonts.length];for(int i=0;i<fonts.length;i++)faces[i]=AppTypography.secondary(h,fonts[i]);
  AnimatedSegments controls=new AnimatedSegments(h,fonts,null,initial,i->{h.data.secondaryFont=fonts[i];h.applyTheme();h.data.save();h.refreshSettingsContent();}).setOptionTypefaces(faces).setSelectionActionAfterAnimation(true);// Preserve the complete serif samples when the user's text scale exceeds the
  // available segment width; the control remains a three-way animated toggle.
  float density=h.getResources().getDisplayMetrics().density;for(int j=0;j<controls.getChildCount();j++){TextView sample=(TextView)controls.getChildAt(j);sample.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);sample.addOnLayoutChangeListener((v,le,to,ri,bo,ole,oto,ori,obo)->{float avail=Math.max(1,sample.getWidth()-sample.getCompoundPaddingLeft()-sample.getCompoundPaddingRight()-2);float max=13*density*h.uiScale();android.graphics.Paint measure=new android.graphics.Paint(sample.getPaint());measure.setTextSize(max);float ink=measure.measureText(sample.getText().toString());float fitSize=ink>avail?max*avail/ink:max;if(Math.abs(sample.getTextSize()-fitSize)>.25f)sample.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,fitSize);});}
  h.add(target,controls,-1,touchDp(h),5);

 }
 void typography(){
  LinearLayout fonts=h.card();h.sectionSubheading(fonts,"Typography");headingCycle(fonts);h.actionDivider(fonts);rowTile(fonts,"book-open","Interface font",h.data.bodyFont,()->h.fontOptions(false),true);h.add(page,fonts,-1,-2,10);
  LinearLayout scale=h.card();h.sectionSubheading(scale,"Interface & text");TextView label=h.title(h.data.uiScale+"%",19);h.add(scale,label,-1,-2,1);
  SeekBar ui=h.expressiveSlider();ui.setContentDescription("Interface scale");ui.setMax(6);ui.setProgress((GrimoireData.normalizedUiScale(h.data.uiScale)-80)/10);final boolean[] dragging={false};final int[] committed={h.data.uiScale};
  Runnable save=()->{if(committed[0]==h.data.uiScale)return;committed[0]=h.data.uiScale;h.data.save();h.refreshSettingsContent();};
  ui.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){dragging[0]=true;b.removeCallbacks(save);}public void onProgressChanged(SeekBar b,int n,boolean user){if(!user)return;h.data.uiScale=80+10*n;label.setText(h.data.uiScale+"%");b.setContentDescription("Interface scale · "+h.data.uiScale+"%");if(!dragging[0]){b.removeCallbacks(save);b.postDelayed(save,160);}}public void onStopTrackingTouch(SeekBar b){dragging[0]=false;b.removeCallbacks(save);save.run();}});
  h.add(scale,ui,-1,touchDp(h),0);h.actionDivider(scale);tactileToggle(h,scale,"Reduce motion",h.data.reduceMotion,b->h.data.reduceMotion=b);h.add(page,scale,-1,-2,10);
 }
 void personalization(){
  LinearLayout home=h.card();h.sectionSubheading(home,"Home");
  rowTile(home,"layout-grid","Home navigation","Choose visible tabs and their order",h::customizeHomeTabs,true);
  if(!h.data.homeTabVisible(7)&&!h.getSharedPreferences("nocturne_ui_hints",MainActivity.MODE_PRIVATE).getBoolean("wiki_pin_seen",false))h.add(home,h.text("Wiki is available in Home navigation.",12,MainActivity.MUTED,false),-1,-2,5);
  h.actionDivider(home);
  LinearLayout confirm=h.vertical();confirm.setVisibility(View.GONE);
  Runnable expand=()->{if(!h.data.reduceMotion)android.transition.TransitionManager.beginDelayedTransition(home,new android.transition.AutoTransition().setDuration(180));confirm.setVisibility(confirm.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);};
  rowTile(home,"rotate-cw","Reset tile sizes","Saved scripts and their order stay unchanged",expand,true);
  h.add(confirm,h.text("Reset all Home tiles to 1 × 1?",14,MainActivity.TEXT,false),-1,-2,8);
  LinearLayout actions=h.row();TextView cancel=h.pill("Cancel",false,expand),reset=h.pill("Reset",true,()->{h.uiPersonalization.resetScriptSizes();expand.run();h.toast("Home script sizes reset");});LinearLayout.LayoutParams a=new LinearLayout.LayoutParams(0,Math.max(h.dp(48),h.touchSize()),1),b=new LinearLayout.LayoutParams(0,Math.max(h.dp(48),h.touchSize()),1);b.leftMargin=h.dp(8);actions.addView(cancel,a);actions.addView(reset,b);h.add(confirm,actions,-1,touchDp(h),6);h.add(home,confirm,-1,-2,0);
  LinearLayout grim=h.card();h.sectionSubheading(grim,"Grimoire");
  rowTile(grim,"sliders-horizontal","Player controls","Arrange and resize the controls",()->h.editPlayerLayout(null),true);h.actionDivider(grim);rowTile(grim,"sliders-horizontal","Information controls","Arrange sections and actions",()->InfoLayoutEditor.show(h,null),true);
  h.actionDivider(grim);rowTile(grim,"grip-vertical","Grimoire tabs","Choose pull and bottom shortcuts",h::editPullTabs,true);pairCards(home,grim);
  if(h.uiPersonalization.needsBackup()){LinearLayout backup=h.card();h.sectionSubheading(backup,"Backup");rowTile(backup,"file-down","Back up your layout","Layout changes haven't been exported",h::backupRestorePage,true);h.add(page,backup,-1,-2,10);}
 }
 void scriptPreferences(){
  LinearLayout homebrew=h.card();h.sectionSubheading(homebrew,"Community content");tactileToggle(h,homebrew,"Homebrew discovery",h.data.homebrewDiscovery,on->{h.data.homebrewDiscovery=on;});h.add(homebrew,h.text("Show homebrew catalogues and suggestions. Imported scripts remain available when off.",12,MainActivity.MUTED,false),-1,-2,0);h.add(page,homebrew,-1,-2,10);
  h.renderPdfSettings(page);
 }
 void grimoire(){
  LinearLayout group=h.card();h.sectionSubheading(group,"Interaction");tactileToggle(h,group,"Haptic feedback",h.data.haptics,b->h.data.haptics=b);h.add(page,group,-1,-2,10);
  LinearLayout info=h.card();h.sectionSubheading(info,"Information tokens");AnimatedSegments layout=new AnimatedSegments(h,new String[]{"Horizontal","Vertical"},null,h.data.verticalInfoTokens?1:0,i->{h.data.verticalInfoTokens=i==1;h.data.infoLayoutChosen=true;h.data.save();}).setContentDescriptions(new String[]{"Information tokens Horizontal","Information tokens Vertical"});h.add(info,layout,-1,touchDp(h),0);h.add(page,info,-1,-2,10);
  LinearLayout display=h.card();h.sectionSubheading(display,"Grimoire display");tactileToggle(h,display,"Grayscale character icons",h.data.grayscaleIcons,b->h.data.grayscaleIcons=b);h.actionDivider(display);tactileToggle(h,display,"Show seat numbers",h.data.showSeats,b->h.data.showSeats=b);h.actionDivider(display);tactileToggle(h,display,"Show player names",h.data.showNames,b->h.data.showNames=b);h.actionDivider(display);tactileToggle(h,display,"First-night markers",h.data.showFirst,b->h.data.showFirst=b);h.actionDivider(display);tactileToggle(h,display,"Other-night markers",h.data.showOther,b->h.data.showOther=b);h.add(page,display,-1,-2,10);LinearLayout privacy=h.card();h.sectionSubheading(privacy,"Privacy");tactileToggle(h,privacy,"Protect screenshots & Recents",h.data.privacyProtection,b->{h.data.privacyProtection=b;h.applyPrivacyProtection();});h.add(privacy,h.text("When enabled, Android hides Nocturne from screenshots and recent-app previews.",12,MainActivity.MUTED,false),-1,-2,0);h.add(page,privacy,-1,-2,10);
 }
 void data(){if(h.data.recoveryPending()||h.data.damagedSave()!=null){LinearLayout recovery=h.card();h.sectionSubheading(recovery,h.data.recoveryPending()?"Saved game couldn't be restored":"Damaged save retained");h.add(recovery,h.text(h.data.recoveryBlocked()?"Original data retained; saving is paused. Restore a backup before starting a game.":"The original data is retained privately. Restore a previously saved backup if needed.",12,MainActivity.MUTED,false),-1,-2,8);rowTile(recovery,"file-down","Export damaged data","Private file, not a playable backup",()->h.confirm("The original file may contain private player roles and notes. Save it only somewhere you can access.",h::exportDamagedSave),true);if(h.data.recoveryPending()){h.actionDivider(recovery);rowTile(recovery,"file-up","Restore a full backup","Choose a previously exported backup",()->h.pick(MainActivity.IMPORT_BACKUP),true);}h.add(page,recovery,-1,-2,10);}rowTile("folder-open","Saved games","View and restore snapshots",()->h.navigateHomeTab(3));rowTile("file-down","Backup & restore","Export appearance, layout or full private data",h::backupRestorePage);h.insetDivider(page,8);rowTile("rotate-cw","Update almanacs","Check official references for newer revisions",()->OfficialAlmanacs.showDownload(h));rowTile("rotate-cw","Reset options","Choose which settings or saved data to clear",h::resetOptions);}
 void about(){LinearLayout help=h.card();h.sectionSubheading(help,"Help");rowTile(help,"book-open","Personalize Nocturne","Mode, colour, community and tabs",()->FirstRunHelp.replay(h),true);h.actionDivider(help);rowTile(help,"rotate-cw","Reset hints","Show first-use hints again",()->FirstRunHelp.reset(h),true);h.add(page,help,-1,-2,10);TextView version=h.title(h.appVersionLabel(),17);h.fitTwoLines(version,12,17);h.add(page,version,-1,50,10);readableActionGroup(page,"Acknowledgements",new String[]{"external-link","external-link","external-link","external-link","external-link"},new String[]{"Pocket Grimoire","BotC Scripts","The Pandemonium Institute","Logo artwork · Micaela Dawn","Texture · John Forster (MIT)"},new Runnable[]{()->h.openSite("https://www.pocketgrimoire.co.uk/"),()->h.openSite("https://www.botcscripts.com/"),()->h.openSite("https://bloodontheclocktower.com/"),()->h.openSite("https://www.micaeladawn.com/"),()->h.openSite("https://github.com/JohnForster/botc-icon-generator")});rowTile("file-text","Towns · source & licenses","Read the corresponding source notice",h::townsLicenses);}
}
