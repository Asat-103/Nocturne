package com.pocketgrimoire.v2.nativeapp;

import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.*;
import org.json.*;
import java.util.*;

/** Original native token workshop, with an opaque player handoff screen and reversible two-sided cards. */
public final class TokenStudio {
 private static final int GOLD=0xffe5c17b, INK=0xff271a25, IVORY=0xfff4e4bc, TEXT=0xfff5eff9, MUTED=0xffc1accd, PURPLE=0xff29163e, BG=0xff12081c, LINE=0xff5a3d73;
 private static final String[][] STANDARD={
   {"YES","NO"},{"GOOD","EVIL"},{"THIS IS THE DEMON","THESE ARE YOUR MINIONS"},
   {"YOU ARE","YOU HAVE BECOME"},{"CHOOSE A PLAYER","CHOOSE TWO PLAYERS"},
   {"TRUE","FALSE"},{"YOUR ABILITY IS WORKING","YOUR ABILITY IS NOT WORKING"},
   {"GO TO SLEEP","WAKE UP"},{"YOU ARE MAD","YOU ARE NOT MAD"}
 };
 static GradientDrawable paper(MainActivity h){GradientDrawable d=h.gradient(0xfffff7da,0xffd9ba7e,19,0xff8c6432);d.setStroke(h.dp(2),0xff8c6432);return d;}
 static GradientDrawable leather(MainActivity h){return h.gradient(0xff54376f,0xff1c0d2e,17,0xff76568d);}
 static TextView label(MainActivity h,String s,int size,int color,boolean bold){TextView t=h.text(s,size,color,false);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",0));return t;}
 static void line(MainActivity h,LinearLayout l,String name,String detail){h.add(l,label(h,name,15,MainActivity.GOLD,true),-1,-2,5);if(!detail.isEmpty())h.add(l,label(h,detail,12,MainActivity.MUTED,false),-1,-2,8);}
 static void pair(MainActivity h,LinearLayout parent,View a,View b,int margin){LinearLayout r=h.row();h.weighted(r,a,3);h.weighted(r,b,3);h.add(parent,r,-1,-2,margin);}
 static void scrollBody(MainActivity h,LinearLayout root,LinearLayout body){root.addView(h.scroll(body),new LinearLayout.LayoutParams(-1,0,1f));}
 static String clean(String s,int limit){String v=s==null?"":s.trim();return v.substring(0,Math.min(v.length(),limit));}
 static String get(EditText e,int limit){return clean(e.getText().toString(),limit);}
 static EditText field(MainActivity h,String hint,String text,int limit,boolean multiline){EditText e=h.edit(hint,text);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});if(multiline){e.setSingleLine(false);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);e.setMinLines(2);e.setGravity(Gravity.TOP|Gravity.START);}return e;}
 static void replace(JSONArray arr,int i,Object value){try{if(i<0)arr.put(value);else arr.put(i,value);}catch(JSONException e){throw new IllegalStateException(e);}}
 static void remove(MainActivity h,String kind,Runnable fn){h.openBottom("Delete "+kind+"?",280,root->{h.add(root,label(h,"Existing placed tokens are unaffected.",14,MUTED,false),-1,-2,12);h.add(root,h.pill("Delete",true,()->{h.data.checkpoint();fn.run();}),-1,48,7);h.add(root,h.pill("Keep",false,()->studio(h,h.data,kind.equals("information card"))),-1,48,0);});}
 static TextView chip(MainActivity h,String value){
  TextView t=label(h,value,12,INK,true);t.setGravity(Gravity.CENTER);t.setPadding(h.dp(8),h.dp(6),h.dp(8),h.dp(6));t.setBackground(paper(h));t.setElevation(h.dp(3));t.setMinHeight(h.dp(38));return t;
 }
 public static void studio(MainActivity h,GrimoireData data){studio(h,data,false);}
 static void studio(MainActivity h,GrimoireData data,boolean cards){
  if(cards){quickHub(h,data);return;}
  h.openBottom("Custom reminders",760,root->{
   LinearLayout body=h.vertical();body.setPadding(h.dp(2),h.dp(4),h.dp(2),h.dp(12));scrollBody(h,root,body);
   if(!cards){line(h,body,"YOUR REMINDER TOKENS","");
    h.add(body,h.pill("＋  New reminder",true,()->editReminder(h,data,-1)),-1,48,10);
    if(data.customReminders.length()==0){LinearLayout blank=h.card();h.add(blank,label(h,"Empty token tray",17,TEXT,true),-1,-2,5);h.add(blank,label(h,"No custom reminders",13,MUTED,false),-1,-2,0);h.add(body,blank,-1,-2,8);}
    for(int i=0;i<data.customReminders.length();i++){JSONObject item=data.customReminders.optJSONObject(i);if(item==null)continue;int index=i;String value=item.optString("text");
      LinearLayout tile=h.row();tile.setPadding(h.dp(10),h.dp(8),h.dp(8),h.dp(8));tile.setBackground(leather(h));
      LinearLayout detail=h.vertical();h.add(detail,chip(h,value),-1,-2,0);
      tile.addView(detail,new LinearLayout.LayoutParams(0,-2,1));tile.addView(h.icon("✎","Edit "+value,()->editReminder(h,data,index)),h.lp(48,48));tile.addView(h.icon("×","Delete "+value,()->remove(h,"reminder",()->{data.customReminders.remove(index);data.save();studio(h,data,false);})),h.lp(48,48));h.add(body,tile,-1,-2,8);
      if(!data.players.isEmpty()){TextView place=h.pill("Place on grimoire",false,()->place(h,data,value));place.setContentDescription("Place "+value+" on grimoire");h.add(body,place,-1,48,8);}
    }
   }
  });
 }
 static void editReminder(MainActivity h,GrimoireData data,int index){
  JSONObject old=index<0?null:data.customReminders.optJSONObject(index);String value=old==null?"":old.optString("text");
  h.openBottom(index<0?"New reminder":"Edit reminder",440,root->{
    LinearLayout body=h.vertical();scrollBody(h,root,body);line(h,body,"TOKEN LABEL","45 characters max");
    EditText e=field(h,"e.g. Knows",value,45,false);h.add(body,e,-1,48,12);TextView preview=chip(h,value.isEmpty()?"YOUR TOKEN":value);h.add(body,preview,-1,72,12);h.watch(e,s->preview.setText(s.isEmpty()?"YOUR TOKEN":s));
    h.add(body,h.pill("Save reminder",true,()->{String v=get(e,45);if(v.isEmpty()){h.toast("Enter a reminder label.");return;}JSONObject item=new JSONObject();GrimoireData.put(item,"text",v);replace(data.customReminders,index,item);data.save();studio(h,data,false);}),-1,48,4);
  });
 }
 static void place(MainActivity h,GrimoireData data,String value){
   h.openBottom("Place reminder",650,root->{LinearLayout l=h.vertical();scrollBody(h,root,l);
     h.add(l,chip(h,value),-1,52,12);
     h.add(l,h.pill("Place in unassigned token tray",true,()->{data.orphan.add(new GrimoireData.Reminder(value,"",0xffd9c89b));data.save();h.showBoard();}),-1,48,10);
     for(GrimoireData.Player p:data.players)h.add(l,h.pill(p.name,false,()->{p.reminders.add(new GrimoireData.Reminder(value,"",0xffd9c89b));data.save();h.showBoard();}),-1,48,5);
   });
 }
 // Source: Skateside/pocket-grimoire public site data-info-tokens and original
 // Pocket-Grimoire-v2.apk catalogue (same ten phrases). Additional neutral helpers are separate.
 private static final String[] UPSTREAM_MESSAGES={
   "This is the Demon","These are your Minions","These characters are not in play",
   "This character selected you","This player is","You are","Use your ability?",
   "Make a choice","Did you nominate today?","Did you vote today?"
 };
 public static void info(MainActivity h,GrimoireData data){showHub(h,data);}
 public static void showHub(MainActivity h,GrimoireData data){quickHub(h,data);}
 private static Typeface gothic(MainActivity h){try{return Typeface.createFromAsset(h.getAssets(),"fonts/lhf-unlovable.ttf");}catch(Exception e){return Typeface.SERIF;}}
 private static android.graphics.drawable.Drawable pattern(MainActivity h,String path){Bitmap image=h.data.image(path);if(image==null)return h.bg(BG,LINE,0);android.graphics.drawable.BitmapDrawable b=new android.graphics.drawable.BitmapDrawable(h.getResources(),image);b.setFilterBitmap(true);b.setTileModeXY(Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);return b;}
 private static android.graphics.drawable.Drawable physicalCard(MainActivity h,int color){return physicalCard(h,color,false);}
 private static android.graphics.drawable.Drawable physicalCard(MainActivity h,int color,boolean selected){return new InfoCardSurface(h,color,selected,"",false);}
 private static android.graphics.drawable.Drawable physicalCard(MainActivity h,int color,boolean selected,String phrase,boolean ornate){return new InfoCardSurface(h,color,selected,phrase,ornate);}
 /** Authored native paper/ink surface. Bundled grain only; the reference photographs are not used as artwork. */
 private static final class InfoCardSurface extends android.graphics.drawable.Drawable {
   final MainActivity h;final int tone;final boolean selected,ornate;final String phrase;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);final Bitmap grain;int opacity=255;
   InfoCardSurface(MainActivity h,int color,boolean selected,String phrase,boolean ornate){this.h=h;tone=color;this.selected=selected;this.phrase=phrase.toLowerCase(Locale.ROOT);this.ornate=ornate;grain=h.data.image("token/character-token-noise.webp");}
   @Override public void draw(Canvas c){Rect b=getBounds();if(b.isEmpty())return;RectF r=new RectF(b);float w=r.width(),ht=r.height(),unit=Math.min(w,ht);float corner=Math.max(1,h.dp(2));paint.setStyle(Paint.Style.FILL);paint.setAlpha(opacity);paint.setShader(new LinearGradient(r.centerX(),r.top,r.centerX(),r.bottom,new int[]{MainActivity.blend(tone,0xffe8d6ab,.25f),tone,MainActivity.blend(tone,0xff08070b,.45f)},new float[]{0,.42f,1},Shader.TileMode.CLAMP));c.drawRoundRect(r,corner,corner,paint);paint.setShader(null);int save=c.save();Path clip=new Path();clip.addRoundRect(r,corner,corner,Path.Direction.CW);c.clipPath(clip);
     if(grain!=null){BitmapShader shader=new BitmapShader(grain,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);Matrix m=new Matrix();float scale=Math.max(.65f,unit/220f);m.setScale(scale,scale);shader.setLocalMatrix(m);paint.setShader(shader);paint.setColorFilter(new PorterDuffColorFilter(tone,PorterDuff.Mode.MULTIPLY));paint.setAlpha(142);c.drawRect(r,paint);paint.setColorFilter(null);paint.setShader(null);}
     BitmapShader fiber=new BitmapShader(fiberPlate(),Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);Matrix fm=new Matrix();float fiberScale=Math.max(.8f,h.getResources().getDisplayMetrics().density*.85f);fm.setScale(fiberScale,fiberScale);fiber.setLocalMatrix(fm);paint.setAlpha(220);paint.setShader(fiber);c.drawRect(r,paint);paint.setShader(null);
     paint.setAlpha(opacity);paint.setShader(new RadialGradient(r.centerX(),r.top+ht*.36f,(float)Math.hypot(w,ht)*.61f,new int[]{0x00ffffff,0x00ffffff,0x8908070a},new float[]{0,.48f,1},Shader.TileMode.CLAMP));c.drawRect(r,paint);paint.setShader(null);
     if(ornate){float motif=Math.min(w*.44f,ht*.43f);c.save();c.translate(r.centerX(),r.top+(ht>w*1.04f?Math.min(ht*.30f,w*.32f):ht*.31f));c.scale(motif,motif);drawMotif(c,paint,phrase);c.restore();drawWear(c,r,unit,paint,phrase.hashCode()^tone);}
     c.restoreToCount(save);float inset=Math.max(h.dp(4),unit*.037f);RectF inner=new RectF(r);inner.inset(inset,inset);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,h.dp(selected?2:1)));paint.setColor(selected?0xfff0ca80:0x969b875d);paint.setAlpha(opacity);c.drawRect(inner,paint);paint.setStyle(Paint.Style.FILL);
     float ornament=Math.min(unit*.135f,h.dp(22));int gold=selected?0xfff5cf83:0xb6d2b57c;for(int i=0;i<4;i++){c.save();c.translate(i%2==0?inner.left:inner.right,i<2?inner.top:inner.bottom);c.scale(i%2==0?ornament:-ornament,i<2?ornament:-ornament);cornerOrnament(c,paint,gold);c.restore();}paint.setShader(null);paint.setColorFilter(null);paint.setAlpha(255);}
   // Small authored monochrome paper plate: fine fiber distribution and
   // uneven ink absorption, cached once rather than resynthesized per frame.
   private static volatile Bitmap fibers;
   private static Bitmap fiberPlate(){Bitmap f=fibers;if(f!=null)return f;synchronized(InfoCardSurface.class){if(fibers!=null)return fibers;int n=192;int[] pixels=new int[n*n];Random r=new Random(913620);float[][] coarse=new float[13][13];for(int y=0;y<13;y++)for(int x=0;x<13;x++)coarse[y][x]=(r.nextFloat()-.5f)*1.2f;for(int y=0;y<n;y++)for(int x=0;x<n;x++){float gx=x/16f,gy=y/16f;int ix=(int)gx,iy=(int)gy;float tx=gx-ix,ty=gy-iy;float smooth=(coarse[iy][ix]*(1-tx)+coarse[iy][ix+1]*tx)*(1-ty)+(coarse[iy+1][ix]*(1-tx)+coarse[iy+1][ix+1]*tx)*ty;float value=(r.nextFloat()-.5f)*.7f+smooth*.65f;int alpha=Math.min(44,Math.round(Math.abs(value)*52));pixels[y*n+x]=(alpha<<24)|(value>0?0xf2e2c4:0x181413);}Bitmap bitmap=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888);bitmap.setPixels(pixels,0,n,0,0,n,n);Canvas c=new Canvas(bitmap);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStrokeCap(Paint.Cap.ROUND);for(int i=0;i<115;i++){float x=r.nextFloat()*n,y=r.nextFloat()*n,len=2+r.nextFloat()*6;p.setStrokeWidth(.55f+r.nextFloat()*.45f);p.setColor((14+r.nextInt(16))<<24|(i%3==0?0x241c16:0xf1e2c9));c.drawLine(x,y,x+len,y+(r.nextFloat()-.5f)*3,p);}fibers=bitmap;return bitmap;}}
   /** Fine distressed ink/paper scratches only, no broad synthetic camouflage. */
   private static void drawWear(Canvas c,RectF r,float unit,Paint p,int seed){Random rng=new Random(seed);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);for(int i=0;i<105;i++){float x=r.left+rng.nextFloat()*r.width(),y=r.top+rng.nextFloat()*r.height(),edge=Math.min(Math.min(x-r.left,r.right-x),Math.min(y-r.top,r.bottom-y))/unit;if(edge>.18f&&i%3!=0)continue;int alpha=10+rng.nextInt(edge<.10f?38:20);p.setColor((alpha<<24)|(i%4==0?0x241c1a:0xd1bd8b));p.setStrokeWidth(Math.max(.5f,unit*(.0014f+rng.nextFloat()*.0018f)));float len=unit*(.008f+rng.nextFloat()*.025f),dy=len*(rng.nextFloat()-.5f)*1.4f;c.drawLine(x,y,x+len,y+dy,p);}p.setStyle(Paint.Style.FILL);p.setAlpha(255);}
   private static void cornerOrnament(Canvas c,Paint p,int color){p.setColor(color);p.setStyle(Paint.Style.FILL);Path triangle=new Path();triangle.moveTo(0,0);triangle.lineTo(.72f,0);triangle.cubicTo(.45f,.08f,.20f,.42f,0,.72f);triangle.close();c.drawPath(triangle,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.035f);p.setStrokeCap(Paint.Cap.ROUND);Path curl=new Path();curl.moveTo(.07f,.87f);curl.cubicTo(.31f,.39f,.58f,.17f,.91f,.07f);curl.moveTo(.18f,.52f);curl.cubicTo(.20f,.21f,.45f,.20f,.48f,.34f);curl.cubicTo(.51f,.49f,.33f,.54f,.30f,.39f);c.drawPath(curl,p);p.setStyle(Paint.Style.FILL);}
   private static void drawMotif(Canvas c,Paint p,String phrase){InfoEngraving.draw(c,p,phrase);}
   @Override public void setAlpha(int alpha){opacity=alpha;invalidateSelf();}@Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}@Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
 }
 private static String emphasis(String text){String q=text.toLowerCase(Locale.ROOT);if(q.contains("not in play"))return "not in play";if(q.contains("selected you"))return "selected you";if(q.contains("demon"))return "demon";if(q.contains("minions"))return "minions";if(q.contains("ability"))return "ability";if(q.contains("nominate"))return "nominate";if(q.contains("vote"))return "vote";if(q.contains("choice"))return "choice";if(q.contains("player"))return "player";if(q.equals("you are"))return "you";return "";}
 /** Keep the physical printed card in a serif family even when application
  * navigation uses a deliberately more accessible sans body. Serif choices
  * still follow the user's selected tertiary family. */
 private static Typeface physicalFallback;
 static Typeface infoTypeface(MainActivity h){String body=h.data.bodyFont;if(Arrays.asList("Literata","Classic serif","Eczar","Lora").contains(AppTypography.normalizeFont(body)))return AppTypography.body(h,body);if(physicalFallback==null){try{physicalFallback=Typeface.createFromAsset(h.getAssets(),"fonts/Eczar-Regular.ttf");}catch(Exception unavailable){physicalFallback=Typeface.SERIF;}}return physicalFallback;}
 private static CharSequence infoWords(MainActivity h,String phrase,boolean uppercase){String words=uppercase?phrase.toUpperCase(Locale.ROOT):phrase;android.text.SpannableString span=new android.text.SpannableString(words);String emph=emphasis(phrase);int at=words.toLowerCase(Locale.ROOT).indexOf(emph);if(emph.isEmpty()||at<0)return span;Typeface face=Typeface.create(AppTypography.secondary(h,h.data.secondaryFont),Typeface.BOLD);int end=at+emph.length();span.setSpan(new android.text.style.MetricAffectingSpan(){public void updateDrawState(android.text.TextPaint p){p.setTypeface(face);p.setFakeBoldText(true);p.setTextSize(p.getTextSize()*1.08f);}public void updateMeasureState(android.text.TextPaint p){updateDrawState(p);}},at,end,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);span.setSpan(new android.text.style.ForegroundColorSpan(0xffffe6ad),at,end,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);return span;}
 static final int[] INFO_SWATCHES={0xff174e7a,0xff225b43,0xff674189,0xff751f31,0xff80431a,0xff52662f,0xff3c556b,0xff403346};
 static final String[] INFO_SWATCH_NAMES={"Midnight blue","Forest green","Amethyst","Oxblood","Burnished copper","Olive","Slate blue","Charcoal plum"};
 static int swatchIndex(JSONArray card){return card==null?-1:card.length()==3?Math.max(0,Math.min(INFO_SWATCHES.length-1,card.optInt(2,0))):-1;}
 static int swatchColor(JSONArray card,String fallbackPhrase){int i=swatchIndex(card);if(i>=0)return INFO_SWATCHES[i];int inferred=infoColor(fallbackPhrase);return inferred==0?INFO_SWATCHES[0]:inferred;}
 static int initialSwatch(JSONArray card){int i=swatchIndex(card);if(i>=0)return i;int color=swatchColor(card,card==null?"":card.optString(0));for(int j=0;j<INFO_SWATCHES.length;j++)if(color==INFO_SWATCHES[j])return j;return 0;}
 /** The draggable control is a native accessible SeekBar with discrete pigments.
  * Its thumb is the actual selected pigment, not a generic tinted dot. */
 static final class PigmentSlider extends SeekBar{
   final MainActivity h;
   PigmentSlider(MainActivity h,int index){super(h);this.h=h;SliderStyle.install(h,this);setMax(INFO_SWATCHES.length-1);setProgress(index);setProgressDrawable(new android.graphics.drawable.Drawable(){final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);@Override public int getIntrinsicHeight(){return SliderStyle.track(h);}public void draw(Canvas c){Rect r=getBounds();float cy=r.centerY(),left=r.left,right=r.right,rad=SliderStyle.track(h)/2f;for(int i=0;i<INFO_SWATCHES.length;i++){float x=left+(right-left)*i/(INFO_SWATCHES.length-1f);if(i<INFO_SWATCHES.length-1){p.setStrokeWidth(SliderStyle.track(h));p.setStrokeCap(Paint.Cap.ROUND);p.setShader(new LinearGradient(x,cy,left+(right-left)*(i+1)/(INFO_SWATCHES.length-1f),cy,INFO_SWATCHES[i],INFO_SWATCHES[i+1],Shader.TileMode.CLAMP));c.drawLine(x,cy,left+(right-left)*(i+1)/(INFO_SWATCHES.length-1f),cy,p);p.setShader(null);}p.setColor(INFO_SWATCHES[i]);c.drawCircle(x,cy,rad,p);}}public void setAlpha(int a){}public void setColorFilter(ColorFilter f){}public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}});updateThumb(index);}
   void updateThumb(int index){setThumb(SliderStyle.thumb(h,INFO_SWATCHES[index]));setThumbOffset(h.dp(8));setContentDescription("Information token colour: "+INFO_SWATCH_NAMES[index]);}

 }
 private static final class QuickDraft {
   String front="",back="";int custom=-1;final LinkedHashSet<String> attachments=new LinkedHashSet<>();int scrollY=0,bluffX=0,infoX=0;boolean bluffsExpanded=false,revealNew=false;
   boolean selected(String f,String b,int i){return custom==i&&front.equals(f)&&back.equals(b);}
 }
 private static void quickHub(MainActivity h,GrimoireData d){quickHub(h,d,new QuickDraft());}
 private static void quickHub(MainActivity h,GrimoireData d,QuickDraft draft){
   h.openBottom("Info",880,root->{
     // The carousel/header and action field remain mounted across nested panels.
     int estimate=h.sheetWidthEstimateDp();final int available=!h.docked()&&h.adaptiveDialogWidthPx()>0?Math.min(estimate,Math.round(h.adaptiveDialogWidthPx()/(h.getResources().getDisplayMetrics().density*Math.max(1f,h.uiScale())))):estimate;float density=h.getResources().getDisplayMetrics().density,layoutScale=h.layoutScale();int physicalTarget=(int)Math.ceil(h.touchSize()/(density*layoutScale));float paneHeight=h.maxSheetHeight(h.docked())/(density*layoutScale);boolean narrow=available<240;boolean shortWindow=h.getResources().getConfiguration().screenHeightDp<460||paneHeight<350;boolean wide=available>=600||shortWindow&&available>=340;boolean micro=shortWindow&&!wide&&available*density*layoutScale>=4*h.touchSize()+h.dp(32);int actionCell=shortWindow?Math.max(physicalTarget,34):Math.max(62,physicalTarget),headerSize=shortWindow?Math.max(physicalTarget,38):Math.max(48,physicalTarget);
     LinearLayout main=wide?h.row():h.vertical(),catalog=h.vertical();main.setGravity(Gravity.TOP);root.addView(main,new LinearLayout.LayoutParams(-1,0,1));
     main.addView(catalog,new LinearLayout.LayoutParams(wide?0:-1,wide?-1:0,wide?(shortWindow?1.25f:1.45f):1f));catalog.setPadding(0,h.dp(shortWindow?2:4),wide?h.dp(8):0,h.dp(shortWindow?2:6));
     LinearLayout body=h.vertical();ScrollView scroll=h.scroll(body);scroll.setTag("info-vertical-scroll");scroll.setFillViewport(false);
     Runnable[] rebuildCatalog={()->{}};
     Runnable resume=()->{if(h.restoreInfoParent())rebuildCatalog[0].run();else quickHub(h,d,draft);};
     LinearLayout bluffSection=h.vertical(),tokenSection=h.vertical(),browseHeader=h.row();browseHeader.setGravity(Gravity.CENTER_VERTICAL);bluffSection.setTag("info-bluff-section");tokenSection.setTag("info-token-section");
     LinearLayout addCustom=h.playerManagerAction("plus","New token","Add custom info token",()->quickEdit(h,d,-1,draft,resume));addCustom.setTag("info-custom-action");
     h.add(bluffSection,browseHeader,-1,headerSize,shortWindow?3:8);
     catalog.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
     HorizontalScrollView carousel=new HorizontalScrollView(h);carousel.setHorizontalScrollBarEnabled(false);carousel.setClipToPadding(false);LinearLayout sets=h.row();sets.setGravity(Gravity.TOP);carousel.addView(sets,new HorizontalScrollView.LayoutParams(-2,-2));int width=Math.max(152,(wide?(int)(available*.59f):available)-(h.uiPersonalization.infoSize("bluffs")==6?32:58));
     Runnable remember=()->{draft.bluffX=carousel.getScrollX();draft.scrollY=scroll.getScrollY();};
     final String emptyKey="@empty-bluff";final Map<String,LinearLayout> cards=new LinkedHashMap<>();final Map<String,List<String>> last=new HashMap<>();final Runnable[] reconcile={null};
     TextView addSet=h.pill("＋\nAdd set",false,()->{});addSet.setContentDescription("Add bluff set");sets.addView(addSet,h.lp(84,Math.max(58,Math.min(110,(width-32)/3))+62));
     Runnable revealBack=()->{remember.run();resume.run();};
     reconcile[0]=()->{
       int keepX=carousel.getScrollX();List<String> wanted=new ArrayList<>(d.bluffGroups.keySet());if(wanted.isEmpty())wanted.add(emptyKey);
       for(String old:new ArrayList<>(cards.keySet()))if(!wanted.contains(old)){sets.removeView(cards.remove(old));last.remove(old);}
       for(int index=0;index<wanted.size();index++){String key=wanted.get(index);List<String> value=key.equals(emptyKey)?Collections.emptyList():d.bluffGroups.get(key);List<String> fingerprint=new ArrayList<>(value);LinearLayout existing=cards.get(key);
         if(existing==null||!fingerprint.equals(last.get(key))){if(existing!=null)sets.removeView(existing);existing=bluffRow(h,d,key.equals(emptyKey)?null:key,value,()->reconcile[0].run(),revealBack,width);cards.put(key,existing);last.put(key,fingerprint);sets.addView(existing,Math.min(index,sets.getChildCount()-1));}
         else if(sets.indexOfChild(existing)!=index){sets.removeView(existing);sets.addView(existing,index);}
       }
       carousel.post(()->carousel.scrollTo(Math.min(keepX,Math.max(0,sets.getWidth()-carousel.getWidth())),0));
     };
     addSet.setOnClickListener(v->{if(d.bluffGroups.size()>=40)return;h.haptic();d.checkpoint();if(d.bluffGroups.isEmpty())d.bluffGroups.put("Set "+UUID.randomUUID(),new ArrayList<>());d.bluffGroups.put("Set "+UUID.randomUUID(),new ArrayList<>());d.save();reconcile[0].run();int x=(d.bluffGroups.size()-1)*h.dp(width+8);carousel.post(()->{if(d.reduceMotion)carousel.scrollTo(x,0);else carousel.smoothScrollTo(x,0);});});
     TextView bluffToggle=h.pill("",false,()->{});Runnable decorateBluffToggle=()->{int count=d.bluffGroups.size();bluffToggle.setText(shortWindow?(count==0?"Bluffs":"Bluffs · "+count):(count==0?"Demon bluffs":count==1?"Demon bluffs · 1 set":"Demon bluffs · "+count+" sets"));bluffToggle.setContentDescription((draft.bluffsExpanded?"Hide":"Show")+" bluff sets");IconGlyph.apply(bluffToggle,draft.bluffsExpanded?"chevron-up":"chevron-down",MainActivity.TEXT,18,true);};bluffToggle.setOnClickListener(v->{draft.bluffsExpanded=!draft.bluffsExpanded;carousel.setVisibility(draft.bluffsExpanded?View.VISIBLE:View.GONE);decorateBluffToggle.run();h.haptic();});decorateBluffToggle.run();h.fitLine(bluffToggle,10,13);browseHeader.addView(bluffToggle,new LinearLayout.LayoutParams(0,h.dp(headerSize),1));carousel.setVisibility(draft.bluffsExpanded?View.VISIBLE:View.GONE);
     Runnable updateBluff=reconcile[0];reconcile[0]=()->{updateBluff.run();decorateBluffToggle.run();};reconcile[0].run();h.add(bluffSection,carousel,-1,-2,shortWindow?4:8);int restoreX=draft.bluffX;carousel.post(()->{carousel.scrollTo(restoreX,0);carousel.setOnScrollChangeListener((v,x,y,ox,oy)->draft.bluffX=x);});
     // Continuous sideways browse (five rows on a full-height portrait). The
     // ordinary vertical alternative uses identical tile and action semantics.
     final LinearLayout tokenGrid=h.vertical();tokenGrid.setTag("info-token-vertical");final HorizontalScrollView tokenCarousel=new HorizontalScrollView(h);tokenCarousel.setTag("info-token-carousel");tokenCarousel.setHorizontalScrollBarEnabled(true);tokenCarousel.setScrollbarFadingEnabled(false);tokenCarousel.setClipToPadding(true);tokenCarousel.setFillViewport(false);
     LinearLayout columns=h.row();columns.setGravity(Gravity.TOP);tokenCarousel.addView(columns,new HorizontalScrollView.LayoutParams(-2,-2));
     LinearLayout tokenHeader=h.row();tokenHeader.setGravity(Gravity.CENTER_VERTICAL);TextView label=h.title(available<305?"Info tokens":"Information tokens",17);h.fitMeasuredHeading(label,17);tokenHeader.addView(label,new LinearLayout.LayoutParams(0,h.dp(headerSize),1));TextView editLayout=h.vectorButton("sliders-horizontal","Customize info layout",()->{remember.run();InfoLayoutEditor.show(h,()->{h.restoreInfoParent();quickHub(h,d,draft);});});if(!shortWindow)h.add(tokenSection,tokenHeader,-1,headerSize,8);
     for(String section:h.uiPersonalization.infoOrder().subList(0,2))h.add(body,section.equals("bluffs")?bluffSection:tokenSection,-1,-2,shortWindow?4:10);
     if(d.verticalInfoTokens){h.add(tokenSection,tokenGrid,-1,-2,8);}else{h.add(tokenSection,tokenCarousel,-1,-2,8);tokenCarousel.setContentDescription("Swipe horizontally for more information tokens");tokenCarousel.setOnScrollChangeListener((v,x,y,ox,oy)->draft.infoX=x);}
     final int rows=infoRows(h.getResources().getConfiguration().screenHeightDp,h.landscape());final int colWidth=Math.max(146,Math.min(232,(int)((wide?h.sheetWidthEstimateDp()*.58f:h.sheetWidthEstimateDp())*.63f)));
     final ArrayList<String> fronts=new ArrayList<>(),backs=new ArrayList<>();final ArrayList<Integer> custom=new ArrayList<>();final ArrayList<TextView> tiles=new ArrayList<>();
     LinearLayout footer=h.vertical();footer.setPadding(h.dp(shortWindow?4:8),h.dp(shortWindow?4:8),h.dp(shortWindow?4:8),h.dp(shortWindow?4:8));footer.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,14));footer.setTag("info-action-dock");LinearLayout.LayoutParams footerP=new LinearLayout.LayoutParams(wide?0:-1,-2,wide?(shortWindow?1.1f:1f):0);main.addView(footer,footerP);
     final LinearLayout chips=h.row();final Runnable[] refreshChips={()->{}};
     final TextView show=h.pill("Show",true,()->{remember.run();direct(h,d,draft.front,draft.back,new ArrayList<>(draft.attachments),resume,draft.custom>=0?swatchColor(d.customInfo.optJSONArray(draft.custom),draft.front):0);});
     Runnable refresh=()->{for(int i=0;i<tiles.size();i++){TextView t=tiles.get(i);String f=fronts.get(i);boolean on=draft.selected(f,backs.get(i),custom.get(i));int ix=custom.get(i);int c=ix>=0?swatchColor(d.customInfo.optJSONArray(ix),f):infoColor(f);if(c==0)c=0xff174e7a;t.setTypeface(infoTypeface(h));t.setText(android.text.TextUtils.concat(on?"✓ ":"",infoWords(h,f,false),backs.get(i).isEmpty()?"":" ↔"));t.setBackground(physicalCard(h,c,on));t.setContentDescription(f+(on?", selected":""));t.setSelected(on);}boolean canShow=!draft.front.isEmpty()||!draft.attachments.isEmpty();show.setEnabled(canShow);show.setAlpha(canShow?1f:.48f);refreshChips[0].run();};
     rebuildCatalog[0]=()->{
       int previousX=tokenCarousel.getScrollX(),previousY=scroll.getScrollY();if(tiles.isEmpty())previousX=draft.infoX;
       tokenGrid.removeAllViews();columns.removeAllViews();fronts.clear();backs.clear();custom.clear();tiles.clear();
       for(String phrase:UPSTREAM_MESSAGES){fronts.add(phrase);backs.add("");custom.add(-1);}
       for(int i=0;i<d.customInfo.length();i++){JSONArray a=d.customInfo.optJSONArray(i);if(a!=null){fronts.add(a.optString(0));backs.add(a.optString(1));custom.add(i);}}
       LinearLayout lane=null;int verticalColumns=narrow?1:!wide&&available>=510?3:2;
       for(int i=0;i<fronts.size();i++){
         final int n=i,ix=custom.get(i);String phrase=fronts.get(n),back=backs.get(n);
         TextView tile=h.pill(phrase,false,()->{if(draft.selected(phrase,back,ix)){draft.front="";draft.back="";draft.custom=-1;}else{draft.front=phrase;draft.back=back;draft.custom=ix;}h.haptic();refresh.run();});
         h.fitTwoLines(tile,10,13);tile.setMaxLines(3);tile.setPadding(h.dp(5),h.dp(2),h.dp(5),h.dp(2));tile.setTextColor(Color.WHITE);tiles.add(tile);
         View cell=tile;
         if(ix>=0){FrameLayout holder=new FrameLayout(h);holder.addView(tile,new FrameLayout.LayoutParams(-1,-1));tile.setPadding(h.dp(4),h.dp(2),h.touchSize()+h.dp(3),h.dp(2));TextView manage=h.vectorButton("ellipsis","Manage "+phrase,()->{});manage.setBackground(h.bg(0x4012081c,0x235a3d73,5));holder.addView(manage,new FrameLayout.LayoutParams(h.touchSize(),-1,Gravity.END));View.OnClickListener open=v->{remember.run();h.openBottom("Token actions",440,choices->{LinearLayout actions=h.vertical();h.add(actions,h.actionRow("pencil","Edit",()->quickEdit(h,d,ix,draft,resume)),-1,56,0);h.actionDivider(actions);LinearLayout delete=h.actionRow("trash-2","Delete",()->h.openBottom("Delete info token?",360,box->{LinearLayout confirm=h.vertical();h.add(confirm,label(h,phrase,17,MainActivity.TEXT,true),-1,-2,8);h.add(confirm,h.pill("Delete",true,()->{d.checkpoint();d.customInfo.remove(ix);d.save();if(draft.custom==ix){draft.front="";draft.back="";draft.custom=-1;}else if(draft.custom>ix)draft.custom--;resume.run();}),-1,48,4);h.add(confirm,h.pill("Cancel",false,h::dismissUserSheet),-1,48,0);scrollBody(h,box,confirm); }));((ImageView)delete.getChildAt(0)).setImageDrawable(IconGlyph.drawable(h,"trash-2",MainActivity.RED,22));((TextView)delete.getChildAt(1)).setTextColor(MainActivity.RED);h.add(actions,delete,-1,56,0);scrollBody(h,choices,actions);});};manage.setOnClickListener(open);tile.setOnLongClickListener(v->{open.onClick(v);return true;});cell=holder;}
         if(d.verticalInfoTokens){
           if(i%verticalColumns==0){lane=h.row();h.add(tokenGrid,lane,-1,shortWindow?Math.max(headerSize+4,physicalTarget):Math.max(physicalTarget,h.uiPersonalization.infoSize("tokens")==6?82:66),shortWindow?3:8);}LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-1,1);if(i%verticalColumns!=0)cp.leftMargin=h.dp(5);lane.addView(cell,cp);
           if(i==fronts.size()-1)for(int missing=1+(i%verticalColumns);missing<verticalColumns;missing++){LinearLayout.LayoutParams blank=new LinearLayout.LayoutParams(0,-1,1);blank.leftMargin=h.dp(5);lane.addView(new View(h),blank);}
         }else{
           if(i%rows==0){lane=h.vertical();LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(h.dp(colWidth),-2);if(i!=0)cp.leftMargin=h.dp(6);columns.addView(lane,cp);}h.add(lane,cell,-1,Math.max(physicalTarget,h.uiPersonalization.infoSize("tokens")==6?62:50),5);
         }
       }
       refresh.run();
       final int keepX=previousX,keepY=previousY;boolean reveal=draft.revealNew;draft.revealNew=false;
       if(d.verticalInfoTokens)scroll.post(()->scroll.scrollTo(0,reveal?Math.max(0,body.getHeight()-scroll.getHeight()):keepY));
       else{tokenCarousel.post(()->{int edge=Math.max(0,columns.getWidth()-tokenCarousel.getWidth());tokenCarousel.scrollTo(reveal?edge:Math.min(keepX,edge),0);});if(reveal)scroll.post(()->scroll.scrollTo(0,Math.max(0,body.getHeight()-scroll.getHeight())));}
     };
     // Always-present outlined attachment field mirrors the Player reminder strip.
     HorizontalScrollView chipScroll=new HorizontalScrollView(h);chipScroll.setTag("info-attachment-field");chipScroll.setHorizontalScrollBarEnabled(false);chipScroll.setBackground(h.bg(MainActivity.SURFACE,MainActivity.LINE,10));chipScroll.setPadding(h.dp(shortWindow?2:4),h.dp(shortWindow?0:2),h.dp(shortWindow?2:4),h.dp(shortWindow?0:2));chipScroll.setFillViewport(true);chips.setGravity(Gravity.CENTER_VERTICAL);chipScroll.addView(chips,new HorizontalScrollView.LayoutParams(-2,-1));
     final View[] attachmentField={null};LinearLayout attach=h.playerManagerAction("plus","Attach","Attach character tokens",()->{remember.run();quickPicker(h,d,new LinkedHashSet<>(draft.attachments),false,ids->{draft.attachments.clear();draft.attachments.addAll(ids);h.dismissUserSheet();refresh.run();if(micro&&attachmentField[0]!=null&&!draft.attachments.isEmpty())scroll.post(()->{if(d.reduceMotion)scroll.scrollTo(0,attachmentField[0].getTop());else scroll.smoothScrollTo(0,attachmentField[0].getTop());});},h::dismissUserSheet);});
     final Map<String,View> chipViews=new LinkedHashMap<>();TextView empty=h.text(shortWindow?"None":"No attachments",12,MainActivity.MUTED,false);empty.setGravity(Gravity.CENTER);
     refreshChips[0]=()->{int keepX=chipScroll.getScrollX();if(empty.getParent()==chips)chips.removeView(empty);for(String old:new ArrayList<>(chipViews.keySet()))if(!draft.attachments.contains(old)){chips.removeView(chipViews.remove(old));}int pos=0;for(String id:draft.attachments){GrimoireData.Role r=d.role(id);if(r==null)continue;View existing=chipViews.get(id);if(existing==null){GrimoireBoard.TokenView token=new GrimoireBoard.TokenView(h,d,r,r.evil()?"evil":"good",false,false,0);token.setContentDescription("Remove "+r.name);token.setOnClickListener(v->{h.haptic();draft.attachments.remove(id);refresh.run();});chipViews.put(id,token);existing=token;}if(existing.getParent()!=chips||chips.indexOfChild(existing)!=pos){if(existing.getParent()==chips)chips.removeView(existing);LinearLayout.LayoutParams cp=h.lp(shortWindow?actionCell:58,shortWindow?actionCell:58);cp.rightMargin=h.dp(4);chips.addView(existing,pos,cp);}pos++;}if(chips.getChildCount()==0)chips.addView(empty,new LinearLayout.LayoutParams(-1,-1));chipScroll.post(()->chipScroll.scrollTo(Math.min(keepX,Math.max(0,chips.getWidth()-chipScroll.getWidth())),0));};
     LinearLayout attachBar=h.row();if(micro){LinearLayout attached=h.vertical();attachmentField[0]=attached;TextView attachedTitle=h.text("Attachments",12,MainActivity.MUTED,false);h.add(attached,attachedTitle,-1,-2,3);h.add(attached,chipScroll,-1,actionCell,3);h.add(body,attached,-1,-2,4);}else{attachBar.addView(attach,h.lp(shortWindow||narrow?actionCell:70,actionCell));LinearLayout.LayoutParams fieldP=new LinearLayout.LayoutParams(0,h.dp(actionCell),1);fieldP.leftMargin=h.dp(6);attachBar.addView(chipScroll,fieldP);}attachBar.setTag("info-attachment-action");
     
     LinearLayout character=h.playerManagerAction("eye","Character","Show character",()->quickPicker(h,d,new LinkedHashSet<>(),true,ids->{if(ids.isEmpty())return;GrimoireData.Role role=d.role(ids.get(0));if(role==null)return;h.restoreParentSheet();showCharacterFromInfo(h,d,role);},h::dismissUserSheet,null,false));
     show.setPadding(h.dp(4),0,h.dp(4),0);h.fitLine(show,11,14);int actionHeight=Math.max(h.dp(48),h.touchSize());
     if(shortWindow||narrow){for(LinearLayout compact:Arrays.asList(attach,addCustom,character)){compact.getChildAt(1).setVisibility(View.GONE);compact.setTooltipText(compact.getContentDescription());}setCompactActionIcon(h,character,"user-round");setCompactActionIcon(h,addCustom,"file-text");IconGlyph.apply(show,"eye",MainActivity.ON_ACCENT,22,false);show.setTooltipText("Show");}
     Map<String,View> liveActions=new LinkedHashMap<>();liveActions.put("attach",micro?attach:attachBar);liveActions.put("custom",addCustom);liveActions.put("character",character);liveActions.put("show",show);HomeScriptGrid actionGrid=new HomeScriptGrid(h,micro?4:narrow?2:3,actionCell,ids->{});actionGrid.setTag("info-action-grid");List<String> actionOrder=new ArrayList<>(h.uiPersonalization.infoOrder().subList(2,6));if(shortWindow||narrow){actionOrder.remove("attach");actionOrder.add(0,"attach");}for(String id:actionOrder)actionGrid.addTile(id,liveActions.get(id),null,false,micro?1:narrow?("attach".equals(id)?2:1):shortWindow?("attach".equals(id)?4:1):h.uiPersonalization.infoSize(id));h.add(footer,actionGrid,-1,-2,0);
     LinearLayout editFooter=h.row();editFooter.setGravity(Gravity.END);editLayout.setTooltipText("Customize info layout");editFooter.addView(editLayout,new LinearLayout.LayoutParams(h.touchSize(),h.touchSize()));h.add(body,editFooter,-1,-2,10);rebuildCatalog[0].run();scroll.post(()->scroll.scrollTo(0,draft.scrollY));

   });
 }
 static boolean eligibleBluff(GrimoireData d,String id,Collection<String> excluded){
   GrimoireData.Role r=d.role(id);if(r==null||!d.scriptIds.contains(id)||!(r.team.equals("townsfolk")||r.team.equals("outsider"))||excluded.contains(id))return false;
   for(GrimoireData.Player p:d.players)if(id.equals(p.roleId))return false;
   return true;
 }
 private static LinearLayout bluffRow(MainActivity h,GrimoireData d,String key,List<String> current,Runnable changed,Runnable resume,int width){
   LinearLayout box=h.card();box.setPadding(h.dp(8),h.dp(8),h.dp(8),h.dp(8));LinearLayout row=h.row();List<String> visible=new ArrayList<>();
   for(String id:current)if(visible.size()<3&&eligibleBluff(d,id,visible))visible.add(id);
   for(int n=0;n<3;n++){final int slot=n;String id=n<visible.size()?visible.get(n):"";GrimoireData.Role role=d.role(id);
     View token=role==null?h.pill("＋",false,()->{}):new GrimoireBoard.TokenView(h,d,role,"good",false,false,0);
     token.setContentDescription(role==null?"Choose bluff":role.name+", change bluff");token.setOnClickListener(v->{Set<String> excluded=new HashSet<>(visible);excluded.remove(id);quickPicker(h,d,new LinkedHashSet<>(),true,ids->{List<String> updated=new ArrayList<>(visible);String selected=ids.isEmpty()?null:ids.get(0);if(selected==null){if(slot<updated.size())updated.remove(slot);}else if(!eligibleBluff(d,selected,excluded))return;else if(slot<updated.size())updated.set(slot,selected);else updated.add(selected);d.checkpoint();d.bluffGroups.put(key==null?"Set "+UUID.randomUUID():key,updated);d.save();h.dismissUserSheet();changed.run();},h::dismissUserSheet,excluded);});h.weighted(row,token,4);}
   h.add(box,row,-1,Math.max(58,Math.min(110,(width-32)/3)),4);LinearLayout actions=h.row();TextView show=h.pill("Show",true,()->direct(h,d,"These characters are not in play","",new ArrayList<>(visible),resume));show.setEnabled(!visible.isEmpty());show.setAlpha(visible.isEmpty()?.48f:1f);h.weighted(actions,show,3);
   if(key!=null)actions.addView(h.icon("×","Remove set",()->{d.checkpoint();d.deleteBluffGroup(key);d.save();changed.run();}),h.lp(48,48));h.add(box,actions,-1,48,0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(h.dp(width),-2);lp.rightMargin=h.dp(8);box.setLayoutParams(lp);return box;
 }
 private static void quickEdit(MainActivity h,GrimoireData d,int index,QuickDraft draft,Runnable resume){
   JSONArray a=index<0?null:d.customInfo.optJSONArray(index);h.openBottom(index<0?"New info token":"Edit info token",660,root->{LinearLayout body=h.vertical(),fields=h.vertical(),palette=h.vertical();boolean split=h.sheetWidthEstimateDp()>=410&&h.getResources().getConfiguration().screenHeightDp<500;if(split){LinearLayout pair=h.row();pair.setGravity(Gravity.TOP);pair.addView(fields,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-2,1);right.leftMargin=h.dp(10);pair.addView(palette,right);h.add(body,pair,-1,-2,0);}else{h.add(body,fields,-1,-2,0);h.add(body,palette,-1,-2,0);}scrollBody(h,root,body);
     EditText f=field(h,"Front",a==null?"":a.optString(0),500,true),b=field(h,"Reverse (optional)",a==null?"":a.optString(1),500,true);h.add(fields,f,-1,-2,6);h.add(fields,b,-1,-2,8);
     h.sectionLine(palette,"Card colour","palette",6);int[] chosen={initialSwatch(a)};TextView tint=label(h,INFO_SWATCH_NAMES[chosen[0]],13,MainActivity.MUTED,false);tint.setGravity(Gravity.CENTER);h.add(palette,tint,-1,-2,4);
     PigmentSlider sliders=new PigmentSlider(h,chosen[0]);h.add(palette,sliders,-1,Math.max(split?40:56,(int)Math.ceil(h.touchSize()/(h.getResources().getDisplayMetrics().density*h.layoutScale()))),5);
     TextView preview=h.text("",18,IVORY,false);preview.setGravity(Gravity.CENTER);preview.setTypeface(infoTypeface(h));preview.setPadding(h.dp(15),h.dp(12),h.dp(15),h.dp(12));Runnable update=()->{String word=get(f,500);if(word.isEmpty())word="Your message";preview.setText(infoWords(h,word,false));preview.setBackground(physicalCard(h,INFO_SWATCHES[chosen[0]],false,word,true));};update.run();h.add(palette,preview,-1,-2,10);preview.setMinimumHeight(h.dp(split?62:104));h.watch(f,x->update.run());
     sliders.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar seek,int progress,boolean fromUser){chosen[0]=progress;tint.setText(INFO_SWATCH_NAMES[progress]);sliders.updateThumb(progress);update.run();if(fromUser)h.haptic();}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
     TextView save=h.pill("Save",true,()->{String front=get(f,500);if(front.isEmpty()){h.toast("Enter a front message.");return;}JSONArray card=new JSONArray();card.put(front);card.put(get(b,500));card.put(chosen[0]);d.checkpoint();replace(d.customInfo,index,card);d.save();draft.front=front;draft.back=get(b,500);draft.custom=index<0?d.customInfo.length()-1:index;draft.revealNew=index<0;resume.run();});
     pairedFooter(h,root,h.pill("Cancel",false,h::dismissUserSheet),save);
   });
 }
 private static void quickPicker(MainActivity h,GrimoireData d,LinkedHashSet<String> selected,boolean single,java.util.function.Consumer<List<String>> done,Runnable cancel){quickPicker(h,d,selected,single,done,cancel,null);}
 private static void quickPicker(MainActivity h,GrimoireData d,LinkedHashSet<String> selected,boolean single,java.util.function.Consumer<List<String>> done,Runnable cancel,Set<String> excluded){quickPicker(h,d,selected,single,done,cancel,excluded,true);}
 private static void quickPicker(MainActivity h,GrimoireData d,LinkedHashSet<String> selected,boolean single,java.util.function.Consumer<List<String>> done,Runnable cancel,Set<String> excluded,boolean allowClear){
   h.openBottom("Characters",780,root->{LinearLayout body=h.vertical();EditText search=field(h,"Search characters","",80,false);boolean horizontalControls=h.sheetWidthEstimateDp()>=410&&h.getResources().getConfiguration().screenHeightDp<500;int height=horizontalControls?Math.max(h.touchSize(),h.dp(34)):Math.max(h.touchSize(),h.dp(48));LinearLayout top=h.row();if(horizontalControls){top.addView(search,new LinearLayout.LayoutParams(0,height,1.1f));}else h.add(root,search,-1,SettingsHub.touchDp(h),6);
     boolean[] all={false};LinearLayout opts=h.row();opts.setGravity(Gravity.CENTER_VERTICAL);TextView scope=h.pill("Script only",false,()->{});scope.setPadding(h.dp(5),0,h.dp(5),0);h.fitLine(scope,10,14);scope.setContentDescription("Character scope: Script only. Switch to All characters");if(excluded==null)opts.addView(scope,new LinearLayout.LayoutParams(0,height,1));else opts.addView(new View(h),new LinearLayout.LayoutParams(0,1,1));
     if(single&&allowClear){TextView clear=h.vectorButton("trash-2","Clear slot",()->done.accept(Collections.emptyList()));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(height,height);cp.leftMargin=h.dp(4);opts.addView(clear,cp);}
     CharacterViewer viewer=new CharacterViewer(h,"info-picker",CharacterViewer.ICONS,false);
     Runnable draw=()->{body.removeAllViews();String q=get(search,80).toLowerCase(Locale.ROOT);List<GrimoireData.Role> roles=new ArrayList<>();for(GrimoireData.Role r:all[0]?d.roles.values():d.scriptRoles())if(!r.team.equals("fabled")&&!r.team.equals("loric")&&r.name.toLowerCase(Locale.ROOT).contains(q)&&(excluded==null||eligibleBluff(d,r.id,excluded)))roles.add(r);
       Map<String,View> active=new HashMap<>();viewer.rows(body,roles,false,viewer.abilities,r->{h.haptic();if(single){done.accept(Collections.singletonList(r.id));return;}if(!selected.add(r.id))selected.remove(r.id);View tile=active.get(r.id);if(tile!=null){tile.setSelected(selected.contains(r.id));tile.setBackground(h.bg(MainActivity.SURFACE,selected.contains(r.id)?MainActivity.GOLD:MainActivity.LINE,10));}},r->CharacterPanel.show(h,r),(r,card)->{active.put(r.id,card.view);card.view.setSelected(selected.contains(r.id));card.view.setBackground(h.bg(MainActivity.SURFACE,selected.contains(r.id)?MainActivity.GOLD:MainActivity.LINE,10));});
     };
     LinearLayout viewOptions=viewer.controls(()->{draw.run();viewer.animate(body);});LinearLayout.LayoutParams vp=new LinearLayout.LayoutParams(CharacterViewer.compactWidth(h),height);vp.leftMargin=h.dp(5);opts.addView(viewOptions,vp);if(horizontalControls){LinearLayout.LayoutParams controls=new LinearLayout.LayoutParams(0,height,1.2f);controls.leftMargin=h.dp(6);top.addView(opts,controls);root.addView(top,new LinearLayout.LayoutParams(-1,height));}else h.add(root,opts,-1,-2,5);scrollBody(h,root,body);
     scope.setOnClickListener(v->{all[0]=!all[0];String current=all[0]?"All characters":"Script only";scope.setText(current);scope.setContentDescription("Character scope: "+current+". Switch to "+(all[0]?"Script only":"All characters"));scope.setSelected(all[0]);scope.setBackground(h.bg(all[0]?MainActivity.RAISED:MainActivity.PANEL,all[0]?MainActivity.GOLD:MainActivity.LINE,10));draw.run();});scope.setBackground(h.bg(MainActivity.PANEL,MainActivity.LINE,10));h.watch(search,x->draw.run());draw.run();
     if(!single)pairedFooter(h,root,h.pill("Cancel",false,cancel),h.pill("Attach",true,()->done.accept(new ArrayList<>(selected))));else h.add(root,h.pill("Cancel",false,cancel),-1,SettingsHub.touchDp(h),0);
   });
 }
 private static void setCompactActionIcon(MainActivity h,LinearLayout button,String glyph){View icon=button.getChildAt(0);if(icon instanceof ImageView)((ImageView)icon).setImageDrawable(IconGlyph.drawable(h,glyph,MainActivity.TEXT,22));else if(icon instanceof TextView)IconGlyph.apply((TextView)icon,glyph,MainActivity.TEXT,22,false);}
 private static void pairedFooter(MainActivity h,LinearLayout root,TextView cancel,TextView primary){LinearLayout row=h.row();int height=h.getResources().getConfiguration().screenHeightDp<420?Math.max(h.touchSize(),h.dp(34)):Math.max(h.dp(48),h.touchSize());row.addView(cancel,new LinearLayout.LayoutParams(0,height,1));LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,height,1.35f);params.leftMargin=h.dp(8);row.addView(primary,params);root.addView(row,new LinearLayout.LayoutParams(-1,height));}
 /** Opaque private overlay owned by MainActivity. Previous actual panel and selection are retained. */
 private static LinearLayout revealControls(MainActivity h,Runnable toggleInfo,boolean infoVisible,String closeLabel,Runnable closeAction){LinearLayout row=h.row();row.setGravity(Gravity.CENTER);row.setPadding(h.dp(4),h.dp(3),h.dp(4),h.dp(3));int target=Math.max(h.dp(48),h.touchSize());if(toggleInfo!=null){TextView info=h.vectorButton("info",infoVisible?"Hide character ability":"Show character ability",toggleInfo);info.setBackground(h.bg(infoVisible?MainActivity.GOLD:MainActivity.RAISED,MainActivity.LINE,10));if(infoVisible)IconGlyph.apply(info,"info",MainActivity.ON_ACCENT,24,false);row.addView(info,new LinearLayout.LayoutParams(target,target));}TextView close=h.vectorButton("x",closeLabel,closeAction);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(target,target);if(toggleInfo!=null)cp.leftMargin=h.dp(8);row.addView(close,cp);return row;}
 private static void openPrivate(MainActivity h,java.util.function.BiConsumer<LinearLayout,Runnable> fill){h.showPrivateOverlay((overlay,close)->{overlay.setBackground(h.gradFelt());overlay.setOnClickListener(v->close.run());LinearLayout base=h.vertical();base.setPadding(h.dp(8),h.dp(4),h.dp(8),h.dp(8));base.setOnClickListener(v->close.run());overlay.addView(base,new FrameLayout.LayoutParams(-1,-1));fill.accept(base,close);});}
 static int singleTokenTarget(float xdpi,float ydpi,float density,int w,int ht){boolean good=Float.isFinite(xdpi)&&Float.isFinite(ydpi)&&xdpi>=110&&xdpi<=680&&ydpi>=110&&ydpi<=680&&Math.abs(xdpi-ydpi)<=Math.max(xdpi,ydpi)*.18f;float dpi=good?(xdpi+ydpi)*.5f:Math.max(1,density)*160f;int physical=Math.round(45f/25.4f*dpi/.89f);int target=Math.max(Math.round(112*density),physical);return Math.max(1,Math.min(target,Math.min((int)(w*.89f),(int)(ht*.68f))));}
 private static int tokenSize(MainActivity h,boolean single){android.util.DisplayMetrics m=h.getResources().getDisplayMetrics();int w=m.widthPixels,ht=m.heightPixels;boolean landscape=h.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;if(single)return singleTokenTarget(m.xdpi,m.ydpi,m.density,w,ht);int cap=h.dp(landscape?116:164);return Math.max(h.dp(72),Math.min(cap,Math.min((int)(w*.445f),(int)(ht*(landscape?.43f:.34f)))));}
 static int infoRows(int heightDp,boolean landscape){if(landscape)return heightDp<=400?2:heightDp<=510?3:4;return heightDp>=520?5:Math.max(2,Math.min(4,(heightDp-150)/50));}
 private static int attachedTokenSize(MainActivity h,int count,int room){room=Math.max(h.dp(72),room);if(count<=1)return Math.min(room,tokenSize(h,true));int pair=Math.max(1,(room-h.dp(6))/2);return Math.min(pair,Math.min(tokenSize(h,true),h.dp(h.landscape()?166:218)));}
 private static void direct(MainActivity h,GrimoireData d,String front,String back,List<String> ids,Runnable after){direct(h,d,front,back,ids,after,0);}
 private static void direct(MainActivity h,GrimoireData d,String front,String back,List<String> ids,Runnable after,int customColor){ArrayList<GrimoireData.Role> roles=new ArrayList<>();for(String id:ids){GrimoireData.Role r=d.role(id);if(r!=null)roles.add(r);}if(front.isEmpty()&&back.isEmpty()&&roles.size()==1){openRoleOverlay(h,d,roles.get(0),"Return to grimoire");return;}
   openPrivate(h,(base,close)->{ScrollView scroll=new ScrollView(h);scroll.setFillViewport(true);scroll.setVerticalScrollBarEnabled(false);LinearLayout panel=h.vertical();panel.setGravity(Gravity.CENTER);panel.setPadding(h.dp(4),h.dp(6),h.dp(4),h.dp(10));panel.setOnClickListener(v->close.run());scroll.addView(panel,new ScrollView.LayoutParams(-1,-2));base.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
     boolean[] reverse={false},flipping={false};LinearLayout[] face={null};TextView[] message={null};Runnable update=()->{};
     boolean side=h.landscape()&&!roles.isEmpty()&&(!front.isEmpty()||!back.isEmpty());int available=h.getResources().getDisplayMetrics().widthPixels-h.dp(32),cardSide=side?Math.min(h.dp(300),(int)(available*.44f)):0;
     LinearLayout composition=side?h.row():panel;if(side){composition.setGravity(Gravity.CENTER);composition.setOnClickListener(v->close.run());h.add(panel,composition,-1,-2,0);}

     if(!front.isEmpty()||!back.isEmpty()){
       boolean only=roles.isEmpty(),landscape=h.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
       int cardW=side?cardSide:Math.max(h.dp(100),Math.min(h.getResources().getDisplayMetrics().widthPixels-h.dp(26),h.dp(only?(landscape?340:274):410)));
       int horizontal=h.dp(only?18:16),top=h.dp(only?(landscape?68:142):20),bottom=h.dp(only?26:20);
       LinearLayout card=h.vertical();card.setGravity(Gravity.CENTER);card.setPadding(horizontal,top,horizontal,bottom);card.setClickable(true);face[0]=card;
       TextView text=h.text("",20,IVORY,false);text.setGravity(Gravity.CENTER);text.setTypeface(infoTypeface(h));text.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);message[0]=text;h.add(card,text,-1,-2,0);
       java.util.function.Consumer<String> bind=phrase->{int tint=customColor!=0?customColor:infoColor(phrase);if(tint==0)tint=0xff403346;card.setBackground(physicalCard(h,tint,false,phrase,true));card.setContentDescription(phrase);int sp=phrase.length()<=26?(only?35:30):phrase.length()<=48?(only?30:26):phrase.length()<=90?24:20;text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,h.dp(sp));text.setText(infoWords(h,phrase,Arrays.asList(UPSTREAM_MESSAGES).contains(phrase)));};
       int least=h.dp(only?(landscape?214:320):104),required=least;for(String faceText:new String[]{front,back})if(!faceText.isEmpty()){bind.accept(faceText);text.measure(View.MeasureSpec.makeMeasureSpec(Math.max(1,cardW-horizontal*2),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));required=Math.max(required,text.getMeasuredHeight()+top+bottom);}card.setMinimumHeight(required);bind.accept(front);
       LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(cardW,-2);cp.gravity=side?Gravity.CENTER_VERTICAL:Gravity.CENTER_HORIZONTAL;if(side)cp.rightMargin=h.dp(8);else cp.bottomMargin=h.dp(roles.isEmpty()?5:12);composition.addView(card,cp);update=()->bind.accept(reverse[0]?back:front);
     }
     LinearLayout tokenHost=side?h.vertical():panel;if(side){tokenHost.setGravity(Gravity.CENTER);tokenHost.setOnClickListener(v->close.run());composition.addView(tokenHost,new LinearLayout.LayoutParams(0,-2,1));}
     int size=attachedTokenSize(h,roles.size(),side?available-cardSide-h.dp(8):available);for(int i=0;i<roles.size();i+=2){LinearLayout row=h.row();row.setGravity(Gravity.CENTER);row.setOnClickListener(v->close.run());for(int j=i;j<Math.min(roles.size(),i+2);j++){GrimoireData.Role role=roles.get(j);GrimoireBoard.TokenView token=new GrimoireBoard.TokenView(h,d,role,role.evil()?"evil":"good",false,false,0);token.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);token.setContentDescription(role.name+", show character");token.setOnClickListener(v->{h.haptic();openRoleOverlay(h,d,role,"Return to information");});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(size,size);if(j>i)lp.leftMargin=h.dp(6);row.addView(token,lp);}h.add(tokenHost,row,-1,-2,5);}
     final Runnable flipFace=update;LinearLayout controls=h.row();controls.setGravity(Gravity.CENTER);if(!back.isEmpty()){TextView flip=h.vectorButton("rotate-cw","Flip info token",()->{if(flipping[0])return;h.haptic();if(d.reduceMotion||face[0]==null){reverse[0]=!reverse[0];flipFace.run();return;}flipping[0]=true;View card=face[0];card.animate().scaleX(.012f).setDuration(260).setInterpolator(new AccelerateDecelerateInterpolator()).withEndAction(()->{if(!base.isAttachedToWindow()){flipping[0]=false;return;}reverse[0]=!reverse[0];flipFace.run();card.animate().scaleX(1f).setDuration(260).setInterpolator(new AccelerateDecelerateInterpolator()).withEndAction(()->flipping[0]=false).start();}).start();});controls.addView(flip,h.lp(48,48));}controls.addView(revealControls(h,null,false,"Return to grimoire",close),new LinearLayout.LayoutParams(-2,-2));h.add(base,controls,-1,-2,0);
   });
 }
 private static void openRoleOverlay(MainActivity h,GrimoireData d,GrimoireData.Role role,String closeLabel){openPrivate(h,(base,close)->renderRoleReveal(h,d,role,base,closeLabel,close));}
 private static void renderRoleReveal(MainActivity h,GrimoireData d,GrimoireData.Role role,LinearLayout base,String closeLabel,Runnable closeAction){
   base.setGravity(Gravity.CENTER_HORIZONTAL);View above=new View(h);above.setOnClickListener(v->closeAction.run());base.addView(above,new LinearLayout.LayoutParams(-1,0,1f));int size=tokenSize(h,true);GrimoireBoard.TokenView token=new GrimoireBoard.TokenView(h,d,role,role.evil()?"evil":"good",false,false,0);token.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);token.setContentDescription(role.name);token.setClickable(true);token.setOnClickListener(v->{});token.setOnTouchListener((v,event)->{if(event.getActionMasked()==MotionEvent.ACTION_UP){float dx=event.getX()-v.getWidth()/2f,dy=event.getY()-v.getHeight()/2f;if(Math.hypot(dx,dy)>Math.min(v.getWidth(),v.getHeight())*.445f){closeAction.run();return true;}}return false;});LinearLayout.LayoutParams tokenP=new LinearLayout.LayoutParams(size,size);tokenP.gravity=Gravity.CENTER_HORIZONTAL;base.addView(token,tokenP);
   FrameLayout controls=new FrameLayout(h);h.add(base,controls,-1,-2,4);boolean[] on={false};Runnable[] update={null};Runnable toggle=()->{on[0]=!on[0];token.setAbilityExpanded(on[0]);h.haptic();update[0].run();};update[0]=()->{controls.removeAllViews();controls.addView(revealControls(h,toggle,on[0],closeLabel,closeAction),new FrameLayout.LayoutParams(-1,-2));};update[0].run();View below=new View(h);below.setOnClickListener(v->closeAction.run());base.addView(below,new LinearLayout.LayoutParams(-1,0,1f));base.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{int ctl=controls.getHeight()+h.dp(4),space=Math.max(0,base.getHeight()-base.getPaddingTop()-base.getPaddingBottom()-size-ctl);if(space<=0)return;float desired=Math.max(.5f,Math.min(.89f,.5f+ctl/(2f*space)));LinearLayout.LayoutParams a=(LinearLayout.LayoutParams)above.getLayoutParams(),z=(LinearLayout.LayoutParams)below.getLayoutParams();if(Math.abs(a.weight-desired)>.01f){a.weight=desired;z.weight=1f-desired;above.setLayoutParams(a);below.setLayoutParams(z);}});
 }
 private static void showCharacterFromInfo(MainActivity h,GrimoireData d,GrimoireData.Role role){openRoleOverlay(h,d,role,"Return to information");}
 private static void showAttachedRole(MainActivity h,GrimoireData d,GrimoireData.Role role,View previous){openRoleOverlay(h,d,role,"Return to information");}
 private static void revealRole(MainActivity h,GrimoireData d,GrimoireData.Role role){openRoleOverlay(h,d,role,"Return to grimoire");}
 private static int infoColor(String front){
   String q=front.toLowerCase(Locale.ROOT);
   if(q.equals("this is the demon")||q.equals("these are your minions"))return 0xff751f31;
   if(q.equals("these characters are not in play"))return 0xff174e7a;
   if(q.equals("this character selected you"))return 0xff225b43;
   if(q.equals("this player is"))return 0xff674189;
   if(q.equals("you are"))return 0xff43285e;
   if(q.equals("use your ability?")||q.equals("make a choice")||q.equals("did you vote today?"))return 0xff80431a;
   if(q.equals("did you nominate today?"))return 0xffa35017;
   return 0;
 }
 private static void styleSelection(MainActivity h,TextView t,String name,boolean on){
   t.setText(name);t.setTextColor(on?INK:TEXT);t.setBackground(on?h.gradient(GOLD,0xffcba352,14,0):h.bg(PURPLE,LINE,14));t.setSelected(on);
 }
 public static void showPlayer(MainActivity h,GrimoireData data,GrimoireData.Player p){if(p!=null)presentRole(h,data,data.displayRole(p));}
 public static void presentRole(MainActivity h,GrimoireData data,GrimoireData.Role role){if(role!=null)revealRole(h,data,role);}
 public static void present(MainActivity h,GrimoireData data,String front,String back){direct(h,data,front,back,Collections.emptyList(),null);}
}
