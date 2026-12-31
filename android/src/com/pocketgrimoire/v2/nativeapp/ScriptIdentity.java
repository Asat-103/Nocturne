package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.Locale;

/** Stable title identity: the hue belongs to the letterforms, never the card or header background. */
public final class ScriptIdentity {
 private ScriptIdentity(){}
 // Authored pigment families, distributed across the hue wheel rather than
 // pastel variants. Stable digest selection is independent of device/theme.
 // Keep the three official edition inks fixed below; only custom scripts use
 // this wider printing palette. The shared logo pigment works on paper and felt.
 private static final int[] COLORS={
  0xffa63843,0xffc35b42,0xffb76d35,0xffba852d,0xffa7a23c,0xff74943d,
  0xff4b8048,0xff23775b,0xff288977,0xff2f8790,0xff347ba6,0xff3763ad,
  0xff4c4e9b,0xff6a49aa,0xff80489d,0xff9d4a87,0xffad3e69,0xffbb5063,
  0xff8f354e,0xffa84338,0xffcd7a39,0xffd1a042,0xff9f8f2f,0xff6e852d,
  0xff39724f,0xff24786d,0xff438d9c,0xff426d94,0xff4056a9,0xff5651c0,
  0xff7b59b5,0xff925c96,0xff9c3f7c,0xffc24e8a,0xffc36378,0xffb75f51,
  0xffaa6044,0xffc39556,0xffa1ad57,0xff62a064,0xff3f987f,0xff4f8fa7,
  0xff496b89,0xff5e70b1,0xff8269ba,0xffa26cba,0xffb86c9b,0xffc77d8c
 };
 public static String key(String title){
  String s=title==null?"":title;
  return Normalizer.normalize(s,Normalizer.Form.NFKC).trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);
 }
 private static int index(String title){
  String k=key(title);
  try{byte[] d=MessageDigest.getInstance("SHA-256").digest(k.getBytes(StandardCharsets.UTF_8));
      long n=((long)(d[0]&255)<<24)|((long)(d[1]&255)<<16)|((long)(d[2]&255)<<8)|(long)(d[3]&255);
      return (int)(n%COLORS.length);}
  catch(Exception impossible){return Math.floorMod(k.hashCode(),COLORS.length);}
 }
 public static int color(String title){String k=key(title);if(k.equals("trouble brewing")||k.equals("tb"))return 0xffc52b3b;if(k.equals("bad moon rising")||k.equals("bmr"))return 0xffdf963f;if(k.equals("sects & violets")||k.equals("sects and violets")||k.equals("snv"))return 0xff9162c3;return COLORS[index(title)];}
 public static int foreground(String title){return mix(color(title),0xffffffff,.18f);}
 private static double luma(int c){double r=((c>>>16)&255)/255d,g=((c>>>8)&255)/255d,b=(c&255)/255d;return .2126*linear(r)+.7152*linear(g)+.0722*linear(b);}
 private static double linear(double v){return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);}
 static double contrast(int a,int b){double x=luma(a),y=luma(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
 public static int ink(String title,boolean light){
   int surface=light?0xffede6d8:0xff292033,base=color(title);
   // Same hue identity on every device. Mid-tones rather than washed-out pastel or blackened logos.
   float amount=light?.32f:.08f;
   int tone=mix(base,0xff000000,amount);
   if(light){while(contrast(tone,surface)<4.3&&amount<.70f){amount+=.015f;tone=mix(base,0xff000000,amount);}}
   else{while(contrast(tone,surface)<4.3&&amount>0){amount-=.015f;tone=mix(base,0xff000000,Math.max(0,amount));}if(contrast(tone,surface)<4.3)tone=mix(tone,0xffffffff,.06f);}
   // Light paper keeps V8.1 ink exactly. Quiet the dark-surface ink only.
   if(light)return tone;float soften=.085f;int muted=mix(tone,surface,soften);while(contrast(muted,surface)<3.80&&soften>0){soften-=.015f;muted=mix(tone,surface,Math.max(0,soften));}return muted;
 }
 static int mix(int a,int b,float f){int r=Math.round(((a>>>16)&255)*(1-f)+((b>>>16)&255)*f),g=Math.round(((a>>>8)&255)*(1-f)+((b>>>8)&255)*f),bl=Math.round((a&255)*(1-f)+(b&255)*f);return 0xff000000|(r<<16)|(g<<8)|bl;}
 private static volatile Typeface cached;
 public static Typeface typeface(Context c){Typeface found=cached;if(found!=null)return found;Typeface loaded;try{loaded=Typeface.createFromAsset(c.getAssets(),"fonts/lhf-unlovable.ttf");}catch(Exception ex){loaded=Typeface.create("serif",Typeface.BOLD);}synchronized(ScriptIdentity.class){if(cached==null)cached=loaded;return cached;}}
 /** Actual community token-maker print pigment, derived as a neutral luminance
  * plate from John Forster's MIT-licensed custom icon background. No synthesized
  * noise. Area-prefilter to the actual glyph block pixels to avoid texture aliasing. */
 private static final int GRAIN_W=768,GRAIN_H=576;
 private static final java.util.LinkedHashMap<Long,Bitmap> GRAINS=new java.util.LinkedHashMap<Long,Bitmap>(16,.75f,true){@Override protected boolean removeEldestEntry(java.util.Map.Entry<Long,Bitmap> e){return size()>16;}};
 private static volatile int[] pigmentPixels;
 private static Bitmap macroGrain(Context context,int dw,int dh){
  int[] pixels=pigmentPixels;
  if(pixels==null){int[] loaded=new int[GRAIN_W*GRAIN_H];java.util.Arrays.fill(loaded,0xffffffff);
   try(java.io.InputStream in=context.getAssets().open("logo-material/clocktower-print.png")){BitmapFactory.Options options=new BitmapFactory.Options();options.inScaled=false;Bitmap plate=BitmapFactory.decodeStream(in,null,options);if(plate!=null&&plate.getWidth()==GRAIN_W&&plate.getHeight()==GRAIN_H)plate.getPixels(loaded,0,GRAIN_W,0,0,GRAIN_W,GRAIN_H);}catch(Exception ignored){}
   synchronized(GRAINS){if(pigmentPixels==null)pigmentPixels=loaded;pixels=pigmentPixels;}
  }
  dw=Math.max(1,Math.min(GRAIN_W,dw));dh=Math.max(1,Math.min(GRAIN_H,dh));long key=((long)dw<<32)|dh;Bitmap found;synchronized(GRAINS){found=GRAINS.get(key);}if(found!=null)return found;
  Bitmap result=Bitmap.createBitmap(areaReduce(pixels,GRAIN_W,GRAIN_H,dw,dh),dw,dh,Bitmap.Config.ARGB_8888);synchronized(GRAINS){found=GRAINS.get(key);if(found!=null)return found;GRAINS.put(key,result);}return result;
 }
 private static int value(int color,float gain){gain=Math.min(gain,255f/Math.max(1,maximumChannel(color)));return 0xff000000|(Math.min(255,Math.round(((color>>>16)&255)*gain))<<16)|(Math.min(255,Math.round(((color>>>8)&255)*gain))<<8)|Math.min(255,Math.round((color&255)*gain));}
 /** The seeded hue stays fixed, while custom title ink gains the richer print chroma
  * of the original edition titles. The underlying UI/PDF-border identity is unchanged. */
 static int logoInk(String title,boolean light){float[] original=new float[3],prior=new float[3];Color.colorToHSV(color(title),original);Color.colorToHSV(ink(title,false),prior);
  float saturation=Math.min(.78f,Math.max(original[1]+.12f,original[1]*1.22f));float v=prior[2],h=original[0];int tone=Color.HSVToColor(new float[]{h,saturation,v});
  // Both paper and felt need the SAME unique emblem, not a separate dark print.
  // Hold the pigment near the shared mid-luminance range so neither backdrop
  // swallows it. The controlled directional ramp and dual edge preserve depth.
  while(luma(tone)<.192&&v<.98f){v=Math.min(.98f,v+.012f);tone=Color.HSVToColor(new float[]{h,saturation,v});}
  while(luma(tone)<.192&&saturation>.39f){saturation=Math.max(.39f,saturation-.018f);tone=Color.HSVToColor(new float[]{h,saturation,v});}
  while(luma(tone)>.220&&v>.30f){v-=.012f;tone=Color.HSVToColor(new float[]{h,saturation,v});}
  return tone;
 }
 /** Stable independent direction seed; the hue uses separate digest bytes. Every
  * script retains its direction in cards, details, horizontal headers and exported PDFs.
  * Directions run on a normalized unit glyph block, so a non-square view cannot rotate
  * the intended diagonal. The extrusion remains fixed down-right. */
 static int gradientDirection(String title){int edition=officialHeaderArt(title);if(edition==11)return 0;if(edition==1)return 6;if(edition==10)return 1;try{return MessageDigest.getInstance("SHA-256").digest(key(title).getBytes(StandardCharsets.UTF_8))[7]&7;}catch(Exception impossible){return Math.floorMod(key(title).hashCode(),8);}}
 private static final float[][] GRADIENT_VECTORS={{0,0,0,1},{0,1,0,0},{0,0,1,0},{1,0,0,0},{0,0,1,1},{1,1,0,0},{1,0,0,1},{0,1,1,0}};
 static float[] gradientVector(String title){return GRADIENT_VECTORS[gradientDirection(title)].clone();}
 /** Rich directional value ramp; texture continues to supply the local pigment variation.
  * Keep chroma and hue rather than whitening the highlights or clipping individual channels. */
 static int[] titleStops(int base,boolean light){float up=1.28f,down=.78f;int top=value(base,up),core=base,bottom=value(base,down);
  while(luma(top)>.35&&up>1.01f){up-=.02f;top=value(base,up);}
  while(luma(bottom)<.11&&down<.97f){down+=.02f;bottom=value(base,down);}
  return new int[]{top,core,bottom};
 }
 /** Original official edition artwork has near-edge alpha bounds (unlike a
  * generated Logo's internal padding). Apply a small proportional optical inset
  * only to normal bitmap card/detail/edition images, never horizontal wordmarks. */
 static android.widget.ImageView insetOfficial(android.widget.ImageView view){
  OfficialLogoView padded=new OfficialLogoView(view.getContext());padded.setImageDrawable(view.getDrawable());padded.setContentDescription(view.getContentDescription());return padded;
 }
 private static final class OfficialLogoView extends android.widget.ImageView{
  OfficialLogoView(Context c){super(c);setScaleType(ScaleType.FIT_CENTER);}
  @Override protected void onMeasure(int widthSpec,int heightSpec){
   super.onMeasure(widthSpec,heightSpec);
   int inset=Math.max(1,Math.round(Math.min(getMeasuredWidth(),getMeasuredHeight())*.06f));
   if(getPaddingLeft()!=inset||getPaddingTop()!=inset||getPaddingRight()!=inset||getPaddingBottom()!=inset){setPadding(inset,inset,inset,inset);super.onMeasure(widthSpec,heightSpec);}
  }
 }
 public static View logo(Context c,String title){return new Logo(c,title,false,false,0);}
 /** Non-blocking, exact native artwork for the immediately reachable Home grid. */
 public static View homeTileLogo(Context c,String title){MainActivity h=c instanceof MainActivity?(MainActivity)c:null;AsyncCatalogueLogo tile=new AsyncCatalogueLogo(c,title,false,false,h!=null&&h.data.reduceMotion,0);tile.markHomeTile();return tile;}
 public static View logo(Context c,String title,boolean compact){return new Logo(c,title,compact,false,0);}
 public static View logo(Context c,String title,boolean compact,int textColorOverride){return new Logo(c,title,compact,false,textColorOverride);}
 public static View logoForTheme(Context c,String title,boolean light){return new Logo(c,title,false,false,0,light);}
 public static View header(Context c,String title){return new Logo(c,title,true,true,0);}
 public static View headerLogoForTheme(Context c,String title,boolean light){return new Logo(c,title,true,true,0,light);}
 public static View headerForTheme(Context c,String title,boolean light){return headerLogoForTheme(c,title,light);}
 private static final Bitmap[] SKULLS=new Bitmap[12];
 private static Bitmap skull(Context c,int index){if(index<0||index>=12)return null;Bitmap existing;synchronized(SKULLS){existing=SKULLS[index];}if(existing!=null)return existing;Bitmap decoded=null;try(java.io.InputStream in=c.getAssets().open(String.format(Locale.ROOT,"script-skulls/artwork%02d.png",index+1))){BitmapFactory.Options options=new BitmapFactory.Options();options.inScaled=false;decoded=BitmapFactory.decodeStream(in,null,options);}catch(Exception ignored){}synchronized(SKULLS){if(SKULLS[index]==null)SKULLS[index]=decoded;return SKULLS[index];}}
 private static boolean officialName(String name){String k=key(name);return k.equals("trouble brewing")||k.equals("tb")||k.equals("bad moon rising")||k.equals("bmr")||k.equals("sects & violets")||k.equals("sects and violets")||k.equals("snv");}
 /** Approved original edition skulls; the user-supplied illustration set contains the
  * exact matching silhouettes from the original edition logos. Header uses the original
  * art without hue transfer, while official card/detail/PDF artwork stays untouched. */
 static int officialHeaderArt(String title){String k=key(title);if(k.equals("trouble brewing")||k.equals("tb"))return 11;if(k.equals("bad moon rising")||k.equals("bmr"))return 1;if(k.equals("sects & violets")||k.equals("sects and violets")||k.equals("snv"))return 10;return -1;}
 private static int officialHeaderInk(int id,boolean light){if(id==11)return 0xffbd2939;if(id==1)return 0xffe2802b;return 0xff754bad;}
 static String officialTitle(String title){int art=officialHeaderArt(title);return art==11?"Trouble Brewing":art==1?"Bad Moon Rising":art==10?"Sects & Violets":title;}
 /** Hue-transfer all genuinely chromatic art pixels, including foliage inside coarse
  * protection cells. Neutral bone, highlights, graphite and black ink remain byte-exact.
  * Preserve alpha and the original value/texture. The target hue is the title's base pigment,
  * not a theme-dependent overlay that can leave green foliage green. */
 private static final java.util.LinkedHashMap<Long,Bitmap> ACCENTED_SKULLS=new java.util.LinkedHashMap<Long,Bitmap>(16,.75f,true){@Override protected boolean removeEldestEntry(java.util.Map.Entry<Long,Bitmap> e){return size()>16;}};
 static boolean chromaticArtPixel(int pixel){int a=pixel>>>24,r=(pixel>>>16)&255,g=(pixel>>>8)&255,b=pixel&255,max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b));int d=max-min;return a!=0&&d>=22&&d*100>=max*18;}
 static float pigmentHue(int pigment){float r=((pigment>>>16)&255)/255f,g=((pigment>>>8)&255)/255f,b=(pigment&255)/255f,max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b)),d=max-min;if(d<.001f)return 0;float h=max==r?(g-b)/d:max==g?2+(b-r)/d:4+(r-g)/d;return h<0?h+6:h;}
 static int accentSkullPixel(int pixel,int pigment){if(!chromaticArtPixel(pixel))return pixel;int a=pixel>>>24,r=(pixel>>>16)&255,g=(pixel>>>8)&255,b=pixel&255,max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b));float v=max/255f,s=(max-min)/(float)Math.max(1,max),h=pigmentHue(pigment),c=v*s,x=c*(1-Math.abs(h%2f-1)),m=v-c,rr=0,gg=0,bb=0;switch((int)h){case 0:rr=c;gg=x;break;case 1:rr=x;gg=c;break;case 2:gg=c;bb=x;break;case 3:gg=x;bb=c;break;case 4:rr=x;bb=c;break;default:rr=c;bb=x;break;}int nr=Math.round((rr+m)*255),ng=Math.round((gg+m)*255),nb=Math.round((bb+m)*255);return (a<<24)|(nr<<16)|(ng<<8)|nb;}
 /** The foliage and lettering share one palette, not merely one hue. Limit
  * chromatic highlight value against the title ink, with a continuous soft knee.
  * Only colored source pixels are affected; bone, ink and alpha remain exact. */
 static int toneSkullPixel(int pixel,int pigment,int toneValue){if(!chromaticArtPixel(pixel))return pixel;int out=accentSkullPixel(pixel,pigment),r=(out>>>16)&255,g=(out>>>8)&255,b=out&255;float v=Math.max(r,Math.max(g,b));float knee=Math.max(32,Math.min(255,toneValue*.97f)),target=v;if(v>knee)target=knee+(v-knee)*.25f;float gain=target/Math.max(1,v);return (out&0xff000000)|(Math.round(r*gain)<<16)|(Math.round(g*gain)<<8)|Math.round(b*gain);}
 static int maximumChannel(int c){return Math.max((c>>>16)&255,Math.max((c>>>8)&255,c&255));}
 private static Bitmap accentedSkull(Context c,int index,int pigment,int toneValue){Bitmap original=skull(c,index);if(original==null||pigment==0)return original;long key=((long)index<<40)|((pigment&0xffffffffL)<<8)|(toneValue&255L);Bitmap cached;synchronized(ACCENTED_SKULLS){cached=ACCENTED_SKULLS.get(key);}if(cached!=null)return cached;int w=original.getWidth(),h=original.getHeight();int[] pixels=new int[w*h];original.getPixels(pixels,0,w,0,0,w,h);for(int i=0;i<pixels.length;i++)pixels[i]=toneSkullPixel(pixels[i],pigment,toneValue);Bitmap result=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);synchronized(ACCENTED_SKULLS){cached=ACCENTED_SKULLS.get(key);if(cached!=null)return cached;ACCENTED_SKULLS.put(key,result);}return result;}
 /** Exact-area reduction in premultiplied alpha. Bilinear alone samples four source
  * pixels and loses fine engraving at strong decimation. Integrate every contributing
  * source pixel over each destination footprint; transparent pixels cannot create fringes.
  * This is independent of Android's bitmap density or device scale. */
 static int[] areaReduce(int[] source,int sw,int sh,int dw,int dh){
  if(sw==dw&&sh==dh)return source.clone();
  int[] dest=new int[dw*dh];double sx=sw/(double)dw,sy=sh/(double)dh,area=sx*sy;
  for(int y=0;y<dh;y++){double top=y*sy,bot=(y+1)*sy;int ya=(int)Math.floor(top),yb=Math.min(sh,(int)Math.ceil(bot));
   for(int x=0;x<dw;x++){double left=x*sx,right=(x+1)*sx,a=0,r=0,g=0,b=0;int xa=(int)Math.floor(left),xb=Math.min(sw,(int)Math.ceil(right));
    for(int yy=ya;yy<yb;yy++){double wy=Math.min(bot,yy+1)-Math.max(top,yy);for(int xx=xa;xx<xb;xx++){double weight=wy*(Math.min(right,xx+1)-Math.max(left,xx));int pix=source[yy*sw+xx];double alpha=(pix>>>24)*weight;a+=alpha;r+=((pix>>>16)&255)*alpha;g+=((pix>>>8)&255)*alpha;b+=(pix&255)*alpha;}}
    int aa=(int)Math.round(a/area);if(aa>0&&a>0){int rr=(int)Math.round(r/a),gg=(int)Math.round(g/a),bb=(int)Math.round(b/a);dest[y*dw+x]=(aa<<24)|(rr<<16)|(gg<<8)|bb;}
   }
  }return dest;
 }
 // Size-specific reduced art is cheap to retain, but use a byte budget, not unbounded title count.
 private static final int REDUCED_ART_BUDGET=4*1024*1024;
 private static int reducedArtBytes=0;
 private static final java.util.LinkedHashMap<String,Bitmap> REDUCED_ART=new java.util.LinkedHashMap<>(32,.75f,true);
 private static Bitmap reducedSkull(Context c,int index,int pigment,int toneValue,int dw,int dh){
  int[] t=SkullLayoutData.TRIM[index];int sw=t[2]-t[0],sh=t[3]-t[1];
  // No reduction needed for large displays. Native filtered Canvas handles magnification.
  dw=Math.max(1,Math.min(sw,dw));dh=Math.max(1,Math.min(sh,dh));
  if(dw==sw&&dh==sh)return null;
  String k=index+":"+pigment+":"+toneValue+":"+dw+":"+dh;Bitmap cached;synchronized(REDUCED_ART){cached=REDUCED_ART.get(k);}if(cached!=null)return cached;
  Bitmap full=accentedSkull(c,index,pigment,toneValue);if(full==null)return null;int[] px=new int[sw*sh];full.getPixels(px,0,sw,t[0],t[1],sw,sh);
  Bitmap small=Bitmap.createBitmap(areaReduce(px,sw,sh,dw,dh),dw,dh,Bitmap.Config.ARGB_8888);
  int bytes=small.getAllocationByteCount();synchronized(REDUCED_ART){cached=REDUCED_ART.get(k);if(cached!=null)return cached;if(bytes<=REDUCED_ART_BUDGET){while(reducedArtBytes+bytes>REDUCED_ART_BUDGET&&!REDUCED_ART.isEmpty()){java.util.Iterator<java.util.Map.Entry<String,Bitmap>> entries=REDUCED_ART.entrySet().iterator();java.util.Map.Entry<String,Bitmap> entry=entries.next();reducedArtBytes-=entry.getValue().getAllocationByteCount();entries.remove();}REDUCED_ART.put(k,small);reducedArtBytes+=bytes;}}
  return small;
 }
 /** One diagonal extrusion, not an outline. Stable neighboring/complementary
  * pigment family with restrained contrast; matches a fine printed bevel. */
 private static int edgePigment(String name,boolean light){int art=officialHeaderArt(name);if(art==11)return 0xffd1a653;if(art==1)return 0xffd2b86d;if(art==10)return 0xff86b9d2;float[] hsv=new float[3];Color.colorToHSV(color(name),hsv);int style=Math.floorMod(key(name).hashCode(),3);hsv[0]=(hsv[0]+(style==0?32:style==1?328:180))%360;hsv[1]=Math.min(.63f,Math.max(.34f,hsv[1]*.8f));hsv[2]=.72f;return mix(Color.HSVToColor(hsv),0xff453a4b,.07f);}
 /** Original edition-inspired bevel: an ochre/chromatic outside facet and a
  * darker inner shoulder at one down-right 45-degree vector. The offset is
  * measured against the actual fitted em and never against device pixels. */
 static float horizontalExtrusionDepth(float glyphSize){return Math.max(0,glyphSize)*.0122f;}
 static final float SHOULDER_FRACTION=.65f;
 static float subtleEdgeDepth(Paint paint,String text){if(text==null||text.trim().isEmpty())return 0;return horizontalExtrusionDepth(paint.getTextSize());}
 static int horizontalExtrusionSteps(float depth,float scale){return Math.max(2,(int)Math.ceil(Math.max(0,depth*scale)/.75f));}
 static int shoulderPigment(int base,int edge){return mix(edge,mix(base,0xff000000,.49f),.70f);}
 /** Keep the two facets geometrically disjoint from each other and the face.
  * Exterior-only path difference prevents repeated antialiased fills from
  * thickening every boundary as though the text had a fuzzy outline. The
  * outer and inner bands meet continuously; there is no detached wordmark. */
 static void drawBevel(Canvas canvas,Paint paint,String text,float x,float y,float depth,float scale,int outside,int shoulder){
  Path glyph=new Path();paint.getTextPath(text,0,text.length(),x,y,glyph);if(glyph.isEmpty()||depth<=0)return;
  Path far=sweep(glyph,depth,scale),near=sweep(glyph,depth*SHOULDER_FRACTION,scale);
  // Bounded raster mask difference is much faster than intersecting dense
  // blackletter Bezier contours. Each edge is still clipped to its exclusive
  // facet, including fractional antialiasing, at the actual output scale.
  Paint cut=new Paint(Paint.ANTI_ALIAS_FLAG);cut.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
  drawFacet(canvas,paint,cut,far,near,outside,scale);
  drawFacet(canvas,paint,cut,near,glyph,shoulder,scale);
 }
 private static void drawFacet(Canvas canvas,Paint paint,Paint cut,Path silhouette,Path exclude,int color,float scale){
  RectF bounds=new RectF();silhouette.computeBounds(bounds,true);float room=Math.max(1,2f/Math.max(.0001f,scale));bounds.inset(-room,-room);
  int saved=canvas.saveLayer(bounds,null);paint.setColor(color);canvas.drawPath(silhouette,paint);canvas.drawPath(exclude,cut);canvas.restoreToCount(saved);
 }
 private static Path sweep(Path glyph,float depth,float scale){
  Path swept=new Path();swept.setFillType(Path.FillType.WINDING);int steps=horizontalExtrusionSteps(depth,scale);
  for(int step=0;step<=steps;step++){float offset=depth*step/steps;swept.addPath(glyph,offset,offset);}
  return swept;
 }
 /** Immutable render inputs; UI ownership is inspected only while constructing the specification. */
 static final class LogoSpec {
  final String name;final boolean compact,left,expressive,withArt;final int override;final float density;
  LogoSpec(Context c,String text,boolean compact,boolean left,int override){
   name=officialTitle(text==null||text.trim().isEmpty()?"Custom script":text.trim().replaceAll("\\s+"," "));
   this.compact=compact;this.left=left;this.override=override;density=c.getResources().getDisplayMetrics().density;
   MainActivity owner=c instanceof MainActivity?(MainActivity)c:null;
   expressive=owner==null||owner.data==null||owner.data.expressiveLogo;
   withArt=(owner==null||owner.data==null||owner.data.skullArtwork)&&!officialName(name);
  }
  String cacheKey(int w,int h,boolean light){return "unified-ink-0122-edition-chroma:"+name+'\u0000'+compact+left+expressive+withArt+":"+override+":"+Float.floatToIntBits(density)+":"+w+":"+h;}
 }
 /** Existing logo rendering operations, shared by native View and worker-local software Canvas.
  * Never calls View methods or reads mutable Activity data. Per-render Paint/geometry are private. */
 static final class Renderer {
  private final Context context;private final String name;private final boolean compact,left,expressive,withArt;private final int override;private final float density;
  private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG|Paint.FILTER_BITMAP_FLAG),artPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  private final Rect bounds=new Rect();private Typeface font;private SkullLayout.Layout horizontalHeader,responsiveTile;private int headerWidth,headerHeight,tileWidth,tileHeight;
  Renderer(Context c,LogoSpec spec){context=c.getApplicationContext()==null?c:c.getApplicationContext();name=spec.name;compact=spec.compact;left=spec.left;expressive=spec.expressive;withArt=spec.withArt;override=spec.override;density=spec.density;}
  private float dp(float n){return n*density;}
  void draw(Canvas c,float w,float h,boolean light){if(w<=1||h<=1)return;if(font==null)font=typeface(context);
   float pad=dp(compact?3:5),aw=Math.max(1,w-2*pad),ah=Math.max(1,h-2*pad);
   int officialArt=officialHeaderArt(name);
   if(left&&(horizontalHeader==null||headerWidth!=(int)w||headerHeight!=(int)h)){horizontalHeader=SkullLayout.headerPlan(name,expressive,withArt,aw/ah,officialArt);headerWidth=(int)w;headerHeight=(int)h;}
   if(!left&&(responsiveTile==null||tileWidth!=(int)w||tileHeight!=(int)h)){responsiveTile=SkullLayout.responsivePlan(name,expressive,withArt,aw/ah,officialArt);tileWidth=(int)w;tileHeight=(int)h;}SkullLayout.Layout layout=left?horizontalHeader:responsiveTile;
   float maxDepth=0;for(SkullLayout.Word word:layout.words)maxDepth=Math.max(maxDepth,horizontalExtrusionDepth(word.size));float extra=Math.max(0,maxDepth-7f);
   // The canonical frame already has an eight-unit ink margin. Exceptionally large
   // header glyphs reserve the extra extrusion space rather than clipping a swash.
   float frameW=layout.frame.w+extra,frameH=layout.frame.h+extra;
   float scale=Math.min(aw/frameW,ah/frameH);
   float dx=left?pad:(w-frameW*scale)/2,dy=(h-frameH*scale)/2;
   c.save();c.translate(dx,dy);c.scale(scale,scale);c.translate(-layout.frame.x,-layout.frame.y);
   int base=override!=0?override:officialArt>=0?officialHeaderInk(officialArt,light):logoInk(name,light);
   int[] ramp=override==0&&officialArt==1?new int[]{0xfff09830,0xffe2802b,0xffbd5e22}:override==0&&officialArt==10?new int[]{0xffa35fc0,0xff7951ab,0xff51439c}:titleStops(base,light);int top=ramp[0],core=ramp[1],bottom=ramp[2];
   // Official canonical square hero retains its original layering; all generated
   // responsive arrangements place measured art behind the lettering.
   boolean officialFront=!left&&officialArt>=0&&OpticalLogoComposer.canonicalOfficial(aw/ah);
   if(!officialFront)drawArt(c,layout,scale,base,officialArt);
   p.setShader(null);p.setStyle(Paint.Style.FILL);p.setTypeface(font);p.setTextAlign(Paint.Align.LEFT);
   float glyphTop=Float.POSITIVE_INFINITY,glyphBottom=Float.NEGATIVE_INFINITY,glyphLeft=Float.POSITIVE_INFINITY,glyphRight=Float.NEGATIVE_INFINITY;for(SkullLayout.Word v:layout.words){glyphTop=Math.min(glyphTop,v.y);glyphBottom=Math.max(glyphBottom,v.y+v.h);glyphLeft=Math.min(glyphLeft,v.x);glyphRight=Math.max(glyphRight,v.x+v.w);}
   float[] vector=gradientVector(name);Shader grad=new LinearGradient(vector[0],vector[1],vector[2],vector[3],new int[]{top,core,bottom},new float[]{0,.45f,1},Shader.TileMode.CLAMP);
   Matrix gm=new Matrix();gm.setScale(Math.max(1,glyphRight-glyphLeft),Math.max(1,glyphBottom-glyphTop));gm.postTranslate(glyphLeft,glyphTop);grad.setLocalMatrix(gm);
   Bitmap g=macroGrain(context,Math.max(1,Math.round((glyphRight-glyphLeft)*scale)),Math.max(1,Math.round((glyphBottom-glyphTop)*scale)));BitmapShader bs=new BitmapShader(g,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);Matrix m=new Matrix();m.setScale(Math.max(1,glyphRight-glyphLeft)/g.getWidth(),Math.max(1,glyphBottom-glyphTop)/g.getHeight());m.postTranslate(glyphLeft,glyphTop);bs.setLocalMatrix(m);Shader fill=new ComposeShader(grad,bs,PorterDuff.Mode.MULTIPLY);
   p.setShader(null);int outside=edgePigment(name,light),shoulder=shoulderPigment(base,outside);
   // Both native and worker use the same two-level continuous bevel. Paint the
   // complete depth first, then the shallow shoulder, avoiding detached edges.
   for(SkullLayout.Word word:layout.words){
    p.setTextSize(word.size);p.getTextBounds(word.text,0,word.text.length(),bounds);float shrink=Math.min(1f,Math.min(word.w/Math.max(1,bounds.width()),word.h/Math.max(1,bounds.height())));if(shrink<.999f){p.setTextSize(word.size*shrink);p.getTextBounds(word.text,0,word.text.length(),bounds);}
    float x=word.x-bounds.left,y=word.y-bounds.top;
    float depth=subtleEdgeDepth(p,word.text);drawBevel(c,p,word.text,x,y,depth,scale,outside,shoulder);
   }
   p.setStyle(Paint.Style.FILL);p.setShader(fill);
   for(SkullLayout.Word word:layout.words){
    // Layout comes solely from the bundled font metrics, but the native renderer may use a
    // fallback glyph for non-Latin input. Fit each actual ink box inside the deterministic box.
    p.setTextSize(word.size);p.getTextBounds(word.text,0,word.text.length(),bounds);float shrink=Math.min(1f,Math.min(word.w/Math.max(1,bounds.width()),word.h/Math.max(1,bounds.height())));
    if(shrink<.999f){p.setTextSize(word.size*shrink);p.getTextBounds(word.text,0,word.text.length(),bounds);}
    Path face=new Path();p.getTextPath(word.text,0,word.text.length(),word.x-bounds.left,word.y-bounds.top,face);if(face.isEmpty())c.drawText(word.text,word.x-bounds.left,word.y-bounds.top,p);else c.drawPath(face,p);
   }
   p.setShader(null);if(officialFront)drawArt(c,layout,scale,base,officialArt);c.restore();
  }
  private void drawArt(Canvas c,SkullLayout.Layout layout,float scale,int base,int officialArt){if(layout.art!=null){SkullLayout.Rect r=layout.art;int pigment=officialArt>=0?0:color(name),toneValue=maximumChannel(base),dw=Math.max(1,Math.round(r.w*scale)),dh=Math.max(1,Math.round(r.h*scale));Bitmap b=reducedSkull(context,layout.skull,pigment,toneValue,dw,dh);Rect source=null;if(b==null){b=accentedSkull(context,layout.skull,pigment,toneValue);int[] t=SkullLayoutData.TRIM[layout.skull];source=new Rect(t[0],t[1],t[2],t[3]);}if(b!=null){c.save();if(layout.mirrored)c.scale(-1,1,r.x+r.w/2,r.y+r.h/2);c.drawBitmap(b,source,new RectF(r.x,r.y,r.right(),r.bottom()),artPaint);c.restore();}}}
 }
 public static final class Logo extends View {
  private final Renderer renderer;private final Boolean forcedLight;private final ScriptLogoShimmer shimmer;private final RectF logoBounds=new RectF();private Bitmap logoRaster;private boolean rasterLight;
  Logo(Context c,String text,boolean compact,boolean left,int override){this(c,text,compact,left,override,null);}
  Logo(Context c,String text,boolean compact,boolean left,int override,Boolean forcedLight){super(c);this.forcedLight=forcedLight;LogoSpec spec=new LogoSpec(c,text,compact,left,override);renderer=new Renderer(c,spec);shimmer=new ScriptLogoShimmer(this,spec.name);setContentDescription(spec.name);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);setWillNotDraw(false);}
  @Override protected void onAttachedToWindow(){super.onAttachedToWindow();if(forcedLight==null)shimmer.attach();}
  @Override protected void onDetachedFromWindow(){shimmer.detach();logoRaster=null;super.onDetachedFromWindow();}
  @Override public void onVisibilityAggregated(boolean visible){super.onVisibilityAggregated(visible);if(!visible)shimmer.deferUntilVisible();else if(forcedLight==null)invalidate();}
  @Override protected void onDraw(Canvas c){boolean light=forcedLight!=null?forcedLight:(Color.red(MainActivity.BG)>170&&Color.green(MainActivity.BG)>170&&Color.blue(MainActivity.BG)>170);int w=getWidth(),h=getHeight();
   // Forced-theme raster callers (PDF and public Town export) always keep static, exact artwork.
   if(forcedLight!=null||w<=1||h<=1||(long)w*h>4L*1024*1024||!shimmer.enabled()){if(forcedLight==null)shimmer.deferUntilVisible();else shimmer.stop();renderer.draw(c,w,h,light);return;}
   if(logoRaster==null||logoRaster.getWidth()!=w||logoRaster.getHeight()!=h||rasterLight!=light){try{logoRaster=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);logoRaster.setDensity(Bitmap.DENSITY_NONE);renderer.draw(new Canvas(logoRaster),w,h,light);rasterLight=light;}catch(OutOfMemoryError e){logoRaster=null;renderer.draw(c,w,h,light);return;}}
   logoBounds.set(0,0,w,h);shimmer.drawBitmap(c,logoRaster,logoBounds,255);
  }
 }
}
