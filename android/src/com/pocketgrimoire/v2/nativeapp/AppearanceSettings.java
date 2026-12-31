package com.pocketgrimoire.v2.nativeapp;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.content.Context;
import java.util.Arrays;

/** Native stepped palette controls, not a bank of tiny radio buttons. */
final class AppearanceSettings {
 private AppearanceSettings(){}
 static void colours(MainActivity h,LinearLayout target){colours(h,target,0);}
 static void colours(MainActivity h,LinearLayout target,int usable){
  PaletteMock live=new PaletteMock(h);
  h.add(target,live,-1,84,12);
  // At real detail widths, two related control banks save a row of scrolling.
  // Each tactile track still has full 48dp touch height and all 8/7 aligned samples.
  if(usable/Math.max(1f,h.uiScale())>=600){
   LinearLayout pair=h.row(),left=h.vertical(),right=h.vertical();pair.setTag("adaptive-colour-pair");left.setTag("accent-colour-bank");right.setTag("background-colour-bank");left.setPadding(0,0,h.dp(9),0);right.setPadding(h.dp(9),0,0,0);
   h.sectionSubheading(left,"Accent colour");palette(h,left,false,live);h.sectionSubheading(right,"Background colour");palette(h,right,true,live);pair.addView(left,new LinearLayout.LayoutParams(0,-2,1));View divider=new View(h);divider.setBackgroundColor(MainActivity.LINE);pair.addView(divider,new LinearLayout.LayoutParams(h.dp(1),-1));pair.addView(right,new LinearLayout.LayoutParams(0,-2,1));h.add(target,pair,-1,-2,0);
  }else{
   h.sectionSubheading(target,"Accent colour");palette(h,target,false,live);h.actionDivider(target);
   h.sectionSubheading(target,"Background colour");palette(h,target,true,live);
  }
 }
 static void palette(MainActivity h,LinearLayout appearance,boolean background,PaletteMock live){
  final String[] keys=background?AppearanceDesign.BACKGROUNDS:AppearanceDesign.ACCENTS;
  final String[] labels=background?AppearanceDesign.BACKGROUND_LABELS:AppearanceDesign.ACCENT_LABELS;
  int initial=Math.max(0,Arrays.asList(keys).indexOf(background?h.data.backgroundPalette:h.data.accent));
  PaletteCards cards=new PaletteCards(h,background,initial);h.add(appearance,cards,-1,34,1);
  SeekBar slider=h.expressiveSlider();slider.setMax(keys.length-1);slider.setProgress(initial);
  slider.setThumb(SliderStyle.thumb(h,cards.color(initial)));slider.setThumbOffset(h.dp(8));
  slider.setContentDescription((background?"Background":"Accent")+" colour · "+labels[initial]);h.add(appearance,slider,-1,SettingsHub.touchDp(h),1);
  TextView label=h.text(labels[initial],14,MainActivity.GOLD,true);label.setGravity(Gravity.CENTER);h.add(appearance,label,-1,28,4);
  final boolean[] dragging={false};final int[] last={initial};
  final Runnable commit=()->{
   int chosen=slider.getProgress();if(chosen==last[0])return;last[0]=chosen;
   if(background)h.data.backgroundPalette=keys[chosen];else h.data.accent=keys[chosen];
   h.data.save();h.applyTheme();h.refreshSettingsPage();
  };
  slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar b){dragging[0]=true;b.removeCallbacks(commit);}
   public void onProgressChanged(SeekBar b,int i,boolean user){if(!user)return;cards.setSelected(i);live.setSelected(background,i);label.setText(labels[i]);b.setThumb(SliderStyle.thumb(h,cards.color(i)));b.setThumbOffset(h.dp(8));b.setContentDescription((background?"Background":"Accent")+" colour · "+labels[i]);b.removeCallbacks(commit);if(!dragging[0])b.postDelayed(commit,160);}
   public void onStopTrackingTouch(SeekBar b){dragging[0]=false;b.removeCallbacks(commit);commit.run();}
  });
 }
 /** Four magnetized shape stops, with a live sample before committing. Changing
  * the knob does not remount the surrounding settings tree while dragging. */
 static void corners(MainActivity h,LinearLayout target){
  int initial=Arrays.asList(CornerStyles.KEYS).indexOf(CornerStyles.normalized(h.data.cornerStyle));CornerPreview preview=new CornerPreview(h,initial);
  h.add(target,preview,-1,96,6);
  SeekBar slider=h.expressiveSlider();slider.setTag("corner-style-slider");slider.setMax(CornerStyles.KEYS.length-1);slider.setProgress(initial);
  CornerStops stops=new CornerStops(h,slider,initial);int labelInset=stops.safeInset();slider.setPadding(Math.max(slider.getPaddingLeft(),labelInset),0,Math.max(slider.getPaddingRight(),labelInset),0);
  slider.setContentDescription("Corner shape · "+CornerStyles.LABELS[initial]);h.add(target,slider,-1,SettingsHub.touchDp(h),1);
  h.add(target,stops,-1,23,1);
  final boolean[] dragging={false};final int[] committed={initial};
  Runnable commit=()->{int value=slider.getProgress();if(value==committed[0])return;committed[0]=value;h.data.cornerStyle=CornerStyles.KEYS[value];h.refreshCornerAppearance();};
  slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar b){dragging[0]=true;b.removeCallbacks(commit);}
   public void onProgressChanged(SeekBar b,int n,boolean user){preview.select(n);b.setContentDescription("Corner shape · "+CornerStyles.LABELS[n]);stops.select(n);if(user){b.removeCallbacks(commit);if(!dragging[0])b.postDelayed(commit,160);}}
   public void onStopTrackingTouch(SeekBar b){dragging[0]=false;b.removeCallbacks(commit);commit.run();}
  });
 }
 /** Noninteractive labels centered at the thumb's real native stop positions. */
 static final class CornerStops extends View{
  final MainActivity h;final SeekBar slider;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);int selected;
  CornerStops(MainActivity h,SeekBar slider,int initial){super(h);this.h=h;this.slider=slider;selected=initial;setTag("corner-style-stops");setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);p.setTypeface(AppTypography.body(h,h.data.bodyFont));p.setTextSize(h.dp(11));p.setTextAlign(Paint.Align.CENTER);}
  int safeInset(){float max=0;for(String label:CornerStyles.LABELS)max=Math.max(max,p.measureText(label));return Math.max(h.dp(12),(int)Math.ceil(max*.5f+h.dp(2)));}
  float position(int i){int thumbWidth=slider.getThumb()==null?0:slider.getThumb().getIntrinsicWidth();int offset=slider.getThumbOffset();int extent=slider.getWidth()-slider.getPaddingLeft()-slider.getPaddingRight()-thumbWidth+2*offset;float step=slider.getLayoutDirection()==LAYOUT_DIRECTION_RTL?1-i/(float)slider.getMax():i/(float)slider.getMax();return slider.getPaddingLeft()-offset+thumbWidth*.5f+Math.round(Math.max(0,extent)*step);}
  void select(int i){selected=i;invalidate();}
  @Override protected void onDraw(Canvas c){float y=getHeight()*.5f-(p.ascent()+p.descent())*.5f;for(int i=0;i<CornerStyles.LABELS.length;i++){p.setColor(i==selected?MainActivity.GOLD:MainActivity.MUTED);c.drawText(CornerStyles.LABELS[i],position(i),y,p);}}
 }
 static final class CornerPreview extends View{
  final MainActivity h;int index;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  CornerPreview(MainActivity h,int initial){super(h);this.h=h;index=initial;setTag("corner-shape-preview");setClickable(false);setFocusable(false);setContentDescription("Corner shape preview · "+CornerStyles.LABELS[index]);}
  void select(int n){index=Math.max(0,Math.min(CornerStyles.KEYS.length-1,n));setContentDescription("Corner shape preview · "+CornerStyles.LABELS[index]);invalidate();}
  void shape(Canvas c,RectF box,float radius,int tone,int line){radius=CornerStyles.cap(radius,box.width(),box.height());p.setStyle(Paint.Style.FILL);p.setColor(tone);c.drawRoundRect(box,radius,radius,p);h.textureRound(c,box,radius,tone);if(line!=0){p.setColor(line);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(h.dp(1));c.drawRoundRect(box,radius,radius,p);p.setStyle(Paint.Style.FILL);}}
  void sampleText(Canvas c,String text,float x,float y,int color,float size){p.setColor(color);p.setTypeface(AppTypography.body(h,h.data.bodyFont));p.setTextSize(h.dp(size));p.setTextAlign(Paint.Align.CENTER);c.drawText(text,x,y-(p.ascent()+p.descent())*.5f,p);}
  @Override protected void onDraw(Canvas c){
   String style=CornerStyles.KEYS[index];float w=getWidth(),ht=getHeight(),gap=h.dp(7),split=w*.60f;
   sampleText(c,"Preview",w*.5f,h.dp(10),MainActivity.MUTED,10);
   RectF outer=new RectF(h.dp(2),h.dp(22),split-gap,ht-h.dp(2));
   float outerActual=CornerStyles.cap(CornerStyles.cardRadius(style,h.dp(16)),outer.width(),outer.height());
   shape(c,outer,outerActual,MainActivity.PANEL,MainActivity.LINE);
   RectF inset=new RectF(outer);inset.inset(gap,gap);
   float inner=Math.max(0,outerActual-gap);shape(c,inset,inner,MainActivity.RAISED,MainActivity.LINE);
   sampleText(c,"Nested",inset.centerX(),inset.centerY(),MainActivity.MUTED,11);
   // Standalone capsule sample is outlined, subdued, and labelled as geometry.
   RectF standalone=new RectF(split+gap,h.dp(31),w-h.dp(2),ht-h.dp(12));
   float standaloneRadius=CornerStyles.previewButtonRadius(style,h.dp(11),standalone.width(),standalone.height());
   shape(c,standalone,standaloneRadius,MainActivity.PANEL,MainActivity.LINE);
   sampleText(c,"Standalone",standalone.centerX(),standalone.centerY(),MainActivity.MUTED,10);
  }
 }
 /** Aligned color samples use the same end-padding as the track; they are visual previews, not undersized touch targets. */
 static final class PaletteCards extends View {
  final MainActivity h;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final boolean bg;int selected;
  PaletteCards(MainActivity h,boolean bg,int selected){super(h);this.h=h;this.bg=bg;this.selected=selected;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
  int count(){return bg?AppearanceDesign.BACKGROUNDS.length:AppearanceDesign.ACCENTS.length;}
  int color(int i){return bg?AppearanceDesign.backgroundRoles(h.data.theme,AppearanceDesign.BACKGROUNDS[i])[3]:AppearanceDesign.accentFor(h,AppearanceDesign.ACCENTS[i],h.data.theme,h.data.backgroundPalette);}
  void setSelected(int i){selected=i;invalidate();}
  @Override protected void onDraw(Canvas c){float inset=h.dp(12),space=(getWidth()-2f*inset)/Math.max(1,count()-1),half=Math.min(h.dp(10),space*.39f),cy=getHeight()*.5f;for(int i=0;i<count();i++){float x=inset+space*(getLayoutDirection()==LAYOUT_DIRECTION_RTL?count()-1-i:i);RectF r=new RectF(x-half,cy-h.dp(11),x+half,cy+h.dp(11));p.setStyle(Paint.Style.FILL);p.setColor(color(i));c.drawRoundRect(r,h.dp(5),h.dp(5),p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(h.dp(i==selected?2:1));p.setColor(i==selected?MainActivity.TEXT:MainActivity.LINE);c.drawRoundRect(r,h.dp(5),h.dp(5),p);if(i==selected){p.setColor(AppearanceDesign.onAccent(color(i)));p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(h.dp(1.5f));c.drawLine(x-h.dp(4),cy,x-h.dp(1),cy+h.dp(3),p);c.drawLine(x-h.dp(1),cy+h.dp(3),x+h.dp(4),cy-h.dp(3),p);}p.setStyle(Paint.Style.FILL);if(i!=selected){p.setColor(MainActivity.MUTED);c.drawCircle(x,getHeight()-h.dp(2),Math.max(1,h.dp(1)),p);}}}
 }
 /** Preview of actual theme roles, a token-sized accent chip on a material and surface. */
 static final class PaletteMock extends View{
  final MainActivity h;int background,accentIndex;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  PaletteMock(MainActivity h){super(h);this.h=h;background=Math.max(0,Arrays.asList(AppearanceDesign.BACKGROUNDS).indexOf(h.data.backgroundPalette));accentIndex=Math.max(0,Arrays.asList(AppearanceDesign.ACCENTS).indexOf(h.data.accent));setContentDescription("Live colour preview");}
  void setSelected(boolean bg,int i){if(bg)background=i;else accentIndex=i;invalidate();}
  @Override protected void onDraw(Canvas c){String backdrop=AppearanceDesign.BACKGROUNDS[background],accent=AppearanceDesign.ACCENTS[accentIndex];int[] roles=AppearanceDesign.backgroundRoles(h.data.theme,backdrop);int gold=AppearanceDesign.accentFor(h,accent,h.data.theme,backdrop);boolean light="light".equals(h.data.theme);float in=h.dp(6);RectF base=new RectF(0,0,getWidth(),getHeight());float outer=CornerStyles.cap(h.cornerPixels(h.dp(14)),base.width(),base.height()),r=CornerStyles.cap(Math.max(0,outer-in),base.width()-2*in,base.height()-2*in);p.setColor(roles[0]);c.drawRoundRect(base,outer,outer,p);h.textureRound(c,base,outer,roles[0]);RectF panel=new RectF(in,in,getWidth()-in,getHeight()-in);p.setColor(roles[2]);c.drawRoundRect(panel,r,r,p);h.textureRound(c,panel,r,roles[2]);p.setColor(gold);c.drawRoundRect(new RectF(in*2,in*2,getWidth()*.26f,getHeight()-in*2),Math.max(0,r-in),Math.max(0,r-in),p);p.setTypeface(AppTypography.secondary(h,h.data.secondaryFont));p.setColor(light?0xff2c2530:0xfff5f0fa);p.setTextSize(h.dp(15));c.drawText("Nocturne",getWidth()*.32f,getHeight()*.45f,p);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(h.dp(3));p.setColor(roles[4]);c.drawLine(getWidth()*.32f,getHeight()*.70f,getWidth()*.86f,getHeight()*.70f,p);p.setColor(gold);c.drawLine(getWidth()*.32f,getHeight()*.70f,getWidth()*.57f,getHeight()*.70f,p);}
 }
 static void surface(MainActivity h,LinearLayout appearance){surface(h,appearance,h.getResources().getConfiguration().screenWidthDp);}
 static void surface(MainActivity h,LinearLayout appearance,int usable){
  final MaterialTile[] tiles=new MaterialTile[AppearanceDesign.TEXTURES.length];
  Runnable refresh=()->{for(MaterialTile v:tiles)if(v!=null)v.update();};
  int columns=usable/Math.max(1f,h.uiScale())>=520?4:2;
  for(int i=0;i<tiles.length;i+=columns){LinearLayout row=h.row();for(int j=i;j<Math.min(i+columns,tiles.length);j++){
   MaterialTile tile=new MaterialTile(h,AppearanceDesign.TEXTURES[j],AppearanceDesign.TEXTURE_LABELS[j],refresh);tiles[j]=tile;
   LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,h.dp(columns==4?100:120),1);if(j>i)q.leftMargin=h.dp(8);row.addView(tile,q);
  }h.add(appearance,row,-1,-2,8);}
  TextView tip=h.text("Tap to select. Slide left or right to adjust texture.",12,MainActivity.MUTED,false);h.add(appearance,tip,-1,-2,0);
  for(MaterialTile tile:tiles)tile.update();
 }
 /** Control-center style editable intensity card; Smooth is a plain selection button. */
 static final class MaterialTile extends View{
  final MainActivity h;final String type,name;final Runnable refresh;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);float startX,startY;boolean dragging,verticalGesture;int startIntensity;final android.view.ViewConfiguration config;
  MaterialTile(MainActivity h,String type,String name,Runnable refresh){super(h);this.h=h;this.type=type;this.name=name;this.refresh=refresh;config=ViewConfiguration.get(h);setFocusable(true);setClickable(true);}
  boolean smooth(){return "none".equals(type);}
  boolean selected(){return type.equals(h.data.surfaceTexture);}
  void update(){setSelected(selected());setContentDescription(name+(smooth()?" texture":" texture intensity "+h.data.materialIntensity(type)+"%")+(selected()?", selected":""));invalidate();}
  void apply(int n){boolean changed=!selected();h.data.selectMaterial(type);h.data.setMaterialIntensity(type,n);refresh.run();h.repaintSettingsMaterials(changed);}
  @Override public boolean performClick(){super.performClick();h.data.selectMaterial(type);h.data.save();refresh.run();h.repaintSettingsMaterials(true);h.haptic();return true;}
  @Override public boolean onTouchEvent(MotionEvent e){
   switch(e.getActionMasked()){
    case MotionEvent.ACTION_DOWN:startX=e.getX();startY=e.getY();startIntensity=h.data.materialIntensity(type);dragging=false;verticalGesture=false;return true;
    case MotionEvent.ACTION_MOVE:
     float dx=e.getX()-startX,dy=e.getY()-startY;
     if(!dragging&&!verticalGesture&&Math.max(Math.abs(dx),Math.abs(dy))>config.getScaledTouchSlop()){
      if(Math.abs(dy)>=Math.abs(dx)||smooth())verticalGesture=true;
      else{dragging=true;getParent().requestDisallowInterceptTouchEvent(true);}
     }
     if(dragging){float direction=getLayoutDirection()==LAYOUT_DIRECTION_RTL?-1f:1f;apply(Math.round(startIntensity+direction*dx*100f/Math.max(1,getWidth()-h.dp(10))));}
     return true;
    case MotionEvent.ACTION_UP:getParent().requestDisallowInterceptTouchEvent(false);if(dragging){h.data.save();dragging=false;return true;}if(verticalGesture)return true;return performClick();
    case MotionEvent.ACTION_CANCEL:getParent().requestDisallowInterceptTouchEvent(false);if(dragging)h.data.save();dragging=false;return true;
    default:return true;
   }
  }
  @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);info.setSelected(selected());if(!smooth()){info.setClassName("android.widget.SeekBar");info.setRangeInfo(android.view.accessibility.AccessibilityNodeInfo.RangeInfo.obtain(android.view.accessibility.AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT,0,100,h.data.materialIntensity(type)));info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);}}
  @Override public boolean performAccessibilityAction(int action,android.os.Bundle args){if(!smooth()){int n=h.data.materialIntensity(type);if(action==android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)n+=10;else if(action==android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)n-=10;else if(action==android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId()&&args!=null)n=Math.round(args.getFloat(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,n));else return super.performAccessibilityAction(action,args);apply(n);h.data.save();return true;}return super.performAccessibilityAction(action,args);}
  @Override protected void onDraw(Canvas c){
   float w=getWidth(),ht=getHeight(),in=h.dp(5),r=CornerStyles.cap(h.cornerPixels(h.dp(14)),w,ht);RectF box=new RectF(0,0,w,ht);p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(selected()?MainActivity.PANEL:MainActivity.SURFACE);c.drawRoundRect(box,r,r,p);p.setColor(selected()?MainActivity.GOLD:MainActivity.LINE);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(h.dp(selected()?2:1));c.drawRoundRect(new RectF(in/3,in/3,w-in/3,ht-in/3),Math.max(0,r-in/3),Math.max(0,r-in/3),p);p.setStyle(Paint.Style.FILL);
   RectF swatch=new RectF(in,in,w-in,ht-h.dp(35));float ir=CornerStyles.cap(Math.max(0,r-in),swatch.width(),swatch.height());p.setColor(MainActivity.RAISED);c.drawRoundRect(swatch,ir,ir,p);BitmapShader material=h.settingsTextureShader(type,MainActivity.RAISED);int intensity=h.data.materialIntensity(type);
   if(material!=null&&!smooth()){p.setShader(material);p.setAlpha(AppearanceDesign.alpha(255,intensity));c.drawRoundRect(swatch,ir,ir,p);p.setShader(null);p.setAlpha(255);Path clip=new Path();clip.addRoundRect(swatch,ir,ir,Path.Direction.CW);c.save();c.clipPath(clip);boolean rtl=getLayoutDirection()==LAYOUT_DIRECTION_RTL;float fillX=rtl?swatch.right-swatch.width()*intensity/100f:swatch.left+swatch.width()*intensity/100f;p.setColor((MainActivity.GOLD&0xffffff)|0x30000000);c.drawRect(rtl?fillX:swatch.left,swatch.top,rtl?swatch.right:fillX,swatch.bottom,p);p.setColor(MainActivity.GOLD);p.setStrokeWidth(h.dp(2));c.drawLine(fillX,swatch.top,fillX,swatch.bottom,p);c.restore();}
   p.setTypeface(AppTypography.bold(h,h.data.bodyFont));p.setTextAlign(Paint.Align.CENTER);p.setTextSize(h.dp(13));p.setColor(selected()?MainActivity.GOLD:MainActivity.TEXT);c.drawText(name,w/2,ht-h.dp(19),p);if(!smooth()){p.setTypeface(AppTypography.body(h,h.data.bodyFont));p.setTextSize(h.dp(11));p.setColor(MainActivity.MUTED);c.drawText(intensity+"%",w/2,ht-h.dp(6),p);}
  }
 }
}
