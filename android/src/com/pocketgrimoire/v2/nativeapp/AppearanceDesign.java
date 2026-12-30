package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.os.Build;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.Arrays;

/** Shared appearance design primitives. Deterministic original procedurally authored materials.
 *  The 192² seamless sample is generated once per material/brightness/density, never per frame.
 *  Intensity is applied by the caller, keeping the underlying material physically consistent.
 */
final class AppearanceDesign {
 static final String[] ACCENTS={"gold","violet","teal","coral","blue","green","system","monochrome"};
 static final String[] ACCENT_LABELS={"Gold","Violet","Teal","Coral","Blue","Green","Material You","Monochrome"};
 static final String[] TEXTURES={"grain","none","paper","leather"};
 static final String[] TEXTURE_LABELS={"Velvet","Smooth","Parchment","Calfskin"};
 static final String[] BACKGROUNDS={"classic","charcoal","oxblood","forest","navy","sepia","grey"};
 static final String[] BACKGROUND_LABELS={"Nocturne","Charcoal","Oxblood","Forest","Midnight blue","Umber","Monochrome grey"};
 static final String DEFAULT_BACKGROUND="classic";
 static final String[] BODY_FONTS={"System","Atkinson Hyperlegible","Classic serif","Literata","Eczar","Lora"};
 static final String DEFAULT_TEXTURE="grain";
 static final int DEFAULT_INTENSITY=50;
 static final int INSET=16, GAP=8, TOUCH=48, CARD_RADIUS=12, SHEET_RADIUS=24;
 private static final int[] DARK={0xffe5c17b,0xffc7acff,0xff68d7c5,0xffffb09e,0xff9fc8ff,0xffabd487};
 private static final int[] LIGHT={0xff795016,0xff67429b,0xff16665a,0xffa63c38,0xff245a94,0xff426f34};
 static boolean accentValid(String s){return Arrays.asList(ACCENTS).contains(s);}
 static boolean textureValid(String s){return Arrays.asList(TEXTURES).contains(s)||"linen".equals(s)||"stone".equals(s);}
 static String texture(String s){return Arrays.asList(TEXTURES).contains(s)?s:DEFAULT_TEXTURE;}
 static boolean backgroundValid(String s){return Arrays.asList(BACKGROUNDS).contains(s);}
 static String background(String s){return backgroundValid(s)?s:DEFAULT_BACKGROUND;}
 // Four hierarchical surfaces and an outline; keep the exact original when using Nocturne.
 private static final int[][] DARK_SURFACES={
  {0xff120e19,0xff1e1728,0xff292033,0xff3a2b48,0xff695576},
  {0xff14171b,0xff20252b,0xff2a3037,0xff3a414a,0xff657181},
  {0xff1b1016,0xff2a1821,0xff37222d,0xff4a2d38,0xff805662},
  {0xff0e1814,0xff17261e,0xff203329,0xff2c4235,0xff567360},
  {0xff101620,0xff192331,0xff232e40,0xff303f53,0xff566a86},
  {0xff19150f,0xff292016,0xff352b1f,0xff49392a,0xff7b6750},
  {0xff151515,0xff222222,0xff303030,0xff414141,0xff747474}};
 private static final int[][] LIGHT_SURFACES={
  {0xfff4efe4,0xffede6d8,0xfff9f5ec,0xffe5ddce,0xffb9adbb},
  {0xffeff1f3,0xffe6e9ed,0xfff7f8fa,0xffdce0e6,0xffabb1bb},
  {0xfff6edef,0xffeddfe2,0xfffcf4f6,0xffe4d3d7,0xffbba3ad},
  {0xffedf3ed,0xffe2ebe0,0xfff7faf4,0xffd8e2d5,0xffa4b5a3},
  {0xffedf1f7,0xffe2e8f1,0xfff6f9fd,0xffd9e1ed,0xffa6b4c6},
  {0xfff3ecdf,0xffeae0d1,0xfffbf5e9,0xffe3d6c3,0xffb7a78c},
  {0xffefefef,0xffe4e4e4,0xfff8f8f8,0xffd9d9d9,0xffababab}};
 static int[] backgroundRoles(String theme,String key){int index=Math.max(0,Arrays.asList(BACKGROUNDS).indexOf(key));if("light".equals(theme))return LIGHT_SURFACES[index].clone();if(!"midnight".equals(theme))return DARK_SURFACES[index].clone();if(index==0)return new int[]{Color.BLACK,Color.BLACK,Color.BLACK,Color.BLACK,0xff424242};int[] result=DARK_SURFACES[index].clone();result[0]=Color.BLACK;for(int i=1;i<=3;i++){int a=result[i];result[i]=Color.rgb(Math.round(Color.red(a)*.47f),Math.round(Color.green(a)*.47f),Math.round(Color.blue(a)*.47f));}return result;}
 static int accentFor(Context c,String name,String theme,String background){boolean light="light".equals(theme);return ensureContrast(accent(c,name,light),backgroundRoles(theme,background)[3],4.7);}
 
 static int intensity(int n){return Math.max(0,Math.min(100,n));}
 static int alpha(int original,int strength){return Math.round(Math.max(0,Math.min(255,original))*intensity(strength)/100f);}
 static int accent(Context c,String name,boolean light){
  int i=Arrays.asList(ACCENTS).indexOf(name);
  if(i==7)return light?0xff272727:0xfff9f9f9;
  if(i==6){
   int base=light?0xff485e92:0xffbac8fa;
   if(Build.VERSION.SDK_INT>=31){try{base=c.getColor(light?android.R.color.system_accent1_600:android.R.color.system_accent1_200);}catch(RuntimeException ignored){}}
   return ensureContrast(base,light?0xfff4efe4:0xff120e19,4.7);
  }
  return (light?LIGHT:DARK)[Math.max(0,i)];
 }
 static int onAccent(int accent){int cream=0xfffff9ef,ink=0xff16111d;return contrast(accent,cream)>contrast(accent,ink)?cream:ink;}
 static int ensureContrast(int foreground,int background,double minimum){
  int output=foreground,target=luma(background)>.45?Color.BLACK:Color.WHITE;
  for(int i=0;i<20&&contrast(output,background)<minimum;i++){
   output=Color.rgb(Math.round(Color.red(output)*.84f+Color.red(target)*.16f),Math.round(Color.green(output)*.84f+Color.green(target)*.16f),Math.round(Color.blue(output)*.84f+Color.blue(target)*.16f));
  }
  return output;
 }
 private static double channel(int c){double s=c/255d;return s<=.04045?s/12.92:Math.pow((s+.055)/1.055,2.4);}
 static double luma(int c){return .2126*channel(Color.red(c))+.7152*channel(Color.green(c))+.0722*channel(Color.blue(c));}
 static double contrast(int a,int b){double x=luma(a),y=luma(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
 static boolean bright(int tone){return (Color.red(tone)*3+Color.green(tone)*6+Color.blue(tone))/10>147;}
 private static final int N=192;
 private static final LinkedHashMap<String,BitmapShader> CACHE=new LinkedHashMap<String,BitmapShader>(16,.75f,true){
  @Override protected boolean removeEldestEntry(Map.Entry<String,BitmapShader> e){return size()>24;}
 };
 static synchronized BitmapShader shader(String type,int tone,float density){
  type=texture(type);if("none".equals(type))return null;
  boolean light=bright(tone);int scale=Math.round(Math.max(.75f,density*.80f)*100);
  String key=type+":"+light+":"+scale;
  BitmapShader hit=CACHE.get(key);if(hit!=null)return hit;
  int[] pixels=sample(type,light);
  Bitmap bitmap=Bitmap.createBitmap(pixels,N,N,Bitmap.Config.ARGB_8888);
  BitmapShader shader=new BitmapShader(bitmap,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
  Matrix transform=new Matrix();transform.setScale(scale*.01f,scale*.01f);shader.setLocalMatrix(transform);
  CACHE.put(key,shader);return shader;
 }
 /** Package-private pure texture generator; independently testable without Canvas. */
 static int[] sample(String type,boolean light){
  type=texture(type);int[] data=new int[N*N];if("none".equals(type))return data;
  Random rng=new Random(0x4e4f435455524e45L+type.hashCode());
  float[] field=new float[24*24],cell=new float[24*24*2],fibers=new float[N*N];
  for(int i=0;i<field.length;i++)field[i]=rng.nextFloat()*2-1;
  for(int i=0;i<cell.length;i++)cell[i]=.1f+rng.nextFloat()*.8f;
  // Individual short, softly curved paper fibres; periodic drawing avoids seams.
  if("paper".equals(type))for(int k=0;k<1320;k++){float x=rng.nextFloat()*N,y=rng.nextFloat()*N,theta=rng.nextFloat()*6.2831853f,length=2+rng.nextFloat()*7,amp=(rng.nextFloat()-.57f)*.78f;float dx=(float)Math.cos(theta),dy=(float)Math.sin(theta);for(float t=0;t<length;t+=.5f){float bend=(float)Math.sin(t/length*Math.PI)*.7f;int ix=Math.floorMod(Math.round(x+dx*t-dy*bend),N),iy=Math.floorMod(Math.round(y+dy*t+dx*bend),N);fibers[iy*N+ix]+=amp*(float)Math.sin(Math.PI*t/length);}}
  for(int y=0;y<N;y++)for(int x=0;x<N;x++){
   float detail=rng.nextFloat()*2-1,broad=noise(field,x/24f,y/24f,8),mid=noise(field,x/8f,y/8f,24),v;
   switch(type){
    case "leather":{
     // Tight irregular calfskin pebble relief with soft directional lighting, no hard crackle.
     float gx=x/8f,gy=y/8f,first=99,second=99,rx=0,ry=0;int ix=(int)gx,iy=(int)gy;
     for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){int fx=ix+i,fy=iy+j,k=(Math.floorMod(fy,24)*24+Math.floorMod(fx,24))*2;float dx=gx-(fx+cell[k]),dy=gy-(fy+cell[k+1]),r=dx*dx+dy*dy;if(r<first){second=first;first=r;rx=dx;ry=dy;}else if(r<second)second=r;}
     float crease=(float)Math.exp(-Math.max(0,second-first)*8f),relief=.6f-(float)Math.sqrt(first);
     v=relief*.23f-crease*.30f+(-rx*.53f-ry*.85f)*.26f+detail*.11f+mid*.1f;break;
    }
    case "paper":v=broad*.24f+mid*.18f+fibers[y*N+x]+detail*.16f;break;
    default:v=broad*.12f+mid*.21f+detail*.62f;break;
   }
   v=Math.max(-1,Math.min(1,v));
   int alpha=Math.round(Math.abs(v)*(light?(v<0?37:26):(v<0?40:40)));
   int pigment=light?(v<0?0x2b241b:0xffffff):(v<0?0x000000:0xe6ded0);
   data[y*N+x]=(alpha<<24)|pigment;
  }
  return data;
 }

 private static float noise(float[] field,float x,float y,int period){
  int ix=(int)Math.floor(x),iy=(int)Math.floor(y);float fx=x-ix,fy=y-iy;fx=fx*fx*(3-2*fx);fy=fy*fy*(3-2*fy);
  int a=Math.floorMod(ix,period),b=Math.floorMod(iy,period),c=(a+1)%period,d=(b+1)%period;
  float p=field[b*24+a]*(1-fx)+field[b*24+c]*fx,q=field[d*24+a]*(1-fx)+field[d*24+c]*fx;
  return p*(1-fy)+q*fy;
 }
 private AppearanceDesign(){}
}
