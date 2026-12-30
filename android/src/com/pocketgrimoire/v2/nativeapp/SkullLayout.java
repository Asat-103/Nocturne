package com.pocketgrimoire.v2.nativeapp;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.*;

/** Pure, device-independent logo composition. All scoring runs in a canonical space; no
 * screen, density, Android Paint, clock or mutable global RNG enters the selection. */
final class SkullLayout {
 static final float CW=1000,CH=670,PAD=25,GAP=.035f,ROW_GAP=.021f;
 static final int NONE=-1,TOP=0,BOTTOM=1,LEFT=2,RIGHT=3;
 static final int ALIGN_LEFT=0,ALIGN_CENTER=1,ALIGN_RIGHT=2;
 static final String[] SIDE_NAMES={"top","bottom","left","right"};
 static final Set<String> SMALL=new HashSet<>(Arrays.asList("of","for","un","the","and","can","a","an","to","is","if","in","with","on","at","by","or","as","from","&","but"));
 static final class Rect {
  final float x,y,w,h;Rect(float x,float y,float w,float h){this.x=x;this.y=y;this.w=w;this.h=h;}
  float right(){return x+w;}float bottom(){return y+h;}
 }
 static final class Word {final String text;final float x,y,w,h,size;Word(String text,float x,float y,float w,float h,float size){this.text=text;this.x=x;this.y=y;this.w=w;this.h=h;this.size=size;}}
 static final class Layout {
  final String name;final long seed;final int skull,side,align,lineCount;final boolean mirrored;final Rect art,frame;final Word[] words;final float size,decorationOverlap;final double score;
  Layout(String n,long s,int skull,int side,int align,int lineCount,boolean mirrored,Rect art,Word[] words,float size,float overlap,double score){name=n;seed=s;this.skull=skull;this.side=side;this.align=align;this.lineCount=lineCount;this.mirrored=mirrored;this.art=art;this.words=words;this.size=size;decorationOverlap=overlap;this.score=score;
   float x=art==null?CW:art.x,y=art==null?CH:art.y,r=art==null?0:art.right(),b=art==null?0:art.bottom();for(Word v:words){x=Math.min(x,v.x);y=Math.min(y,v.y);r=Math.max(r,v.x+v.w);b=Math.max(b,v.y+v.h);}float margin=8;frame=new Rect(Math.max(0,x-margin),Math.max(0,y-margin),Math.max(1,Math.min(CW,r+margin)-Math.max(0,x-margin)),Math.max(1,Math.min(CH,b+margin)-Math.max(0,y-margin)));
  }
  String sideName(){return side<0?"none":SIDE_NAMES[side];}
 }
 /** Conservative vertical ink span over a horizontal interval, normalized to one em.
  * Profiles are derived from the actual bundled font, not Android/device measurements. */
 static final class Span {final float l,r,t,b;Span(float l,float r,float t,float b){this.l=l;this.r=r;this.t=t;this.b=b;}}
 static final class Metric {
  final String text;final float w,h,f,top;final Span[] ink;Metric(String t,float w,float h,float f,Span[] ink,float top){text=t;this.w=w;this.h=h;this.f=f;this.ink=ink;this.top=top;}
 }
 static final class Block {
  static final int BINS=160;static final float X_SAFE=.018f,Y_SAFE=ROW_GAP,EMPTY_T=Float.POSITIVE_INFINITY,EMPTY_B=Float.NEGATIVE_INFINITY;
  final Metric[][] lines;final float[] widths,heights;final float w,normalH;final float[][] offsets=new float[3][];final float[] fittedH=new float[3];
  Block(Metric[][] lines){this.lines=lines; widths=new float[lines.length];heights=new float[lines.length];float mw=0,mh=0;for(int i=0;i<lines.length;i++){float x=0,y=0;for(Metric m:lines[i]){x+=m.w*m.f;y=Math.max(y,m.h*m.f);}x+=GAP*Math.max(0,lines[i].length-1);widths[i]=x;heights[i]=Math.max(.4f,y);mw=Math.max(mw,x);mh+=heights[i];}w=Math.max(mw,.1f);normalH=mh+.06f*Math.max(0,lines.length-1);
   for(int align=0;align<3;align++)opticalLeading(align);
  }
  private float lineX(int i,int align){return align==ALIGN_LEFT?0:align==ALIGN_RIGHT?w-widths[i]:(w-widths[i])/2;}
  private void opticalLeading(int align){int n=lines.length;float[] off=new float[n];offsets[align]=off;if(n==1){fittedH[align]=heights[0];return;}
   float[][] top=new float[n][BINS],bottom=new float[n][BINS];float cell=w/BINS;
   for(int i=0;i<n;i++){
    Arrays.fill(top[i],EMPTY_T);Arrays.fill(bottom[i],EMPTY_B);float x=lineX(i,align);
    for(Metric m:lines[i]){for(Span s:m.ink){float l=x+s.l*m.f-X_SAFE,r=x+s.r*m.f+X_SAFE,t=s.t*m.f,b=s.b*m.f;int x0=Math.max(0,Math.min(BINS-1,(int)Math.floor(l/cell))),x1=Math.max(0,Math.min(BINS-1,(int)Math.floor(r/cell)));for(int j=x0;j<=x1;j++){top[i][j]=Math.min(top[i][j],t);bottom[i][j]=Math.max(bottom[i][j],b);}}x+=m.w*m.f+GAP;}
   }
   float h=heights[0];for(int i=1;i<n;i++){
    // Allow swashes and descenders to interlock with unused horizontal space. Compare all
    // earlier rows rather than only the nearest line, and maintain a readable line rhythm.
    float y=off[i-1]+heights[i-1]*.58f;
    for(int before=0;before<i;before++)for(int x=0;x<BINS;x++)if(bottom[before][x]!=EMPTY_B&&top[i][x]!=EMPTY_T)y=Math.max(y,off[before]+bottom[before][x]-top[i][x]+Y_SAFE);
    off[i]=y;h=Math.max(h,y+heights[i]);
   }fittedH[align]=h;
  }
  float fit(Rect r,int align){return Math.max(.01f,Math.min(r.w/w,r.h/fittedH[align]));}
  Word[] place(Rect r,int align,float size){ArrayList<Word> out=new ArrayList<>();float y=r.y+(r.h-fittedH[align]*size)/2;float bx=align==ALIGN_LEFT?r.x:align==ALIGN_RIGHT?r.right()-w*size:r.x+(r.w-w*size)/2;
   for(int i=0;i<lines.length;i++){float x=bx+lineX(i,align)*size,rowY=y+offsets[align][i]*size;for(Metric m:lines[i]){float sz=size*m.f;float ww=m.w*sz,hh=m.h*sz;out.add(new Word(m.text,x,rowY,ww,hh,sz));x+=ww+GAP*size;}}return out.toArray(new Word[0]);}
 }
 private static String clean(String t){String s=t==null?"":Normalizer.normalize(t,Normalizer.Form.NFKC).trim().replaceAll("\\s+"," ");return s.isEmpty()?"Custom script":s;}
 private static long seed(String title){try{byte[] d=MessageDigest.getInstance("SHA-256").digest(title.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));long s=0;for(int i=0;i<8;i++)s=(s<<8)|(d[i]&255);return s;}catch(Exception e){return title.toLowerCase(Locale.ROOT).hashCode();}}
 private static long mix(long a){a=(a^(a>>>30))*0xbf58476d1ce4e5b9L;a=(a^(a>>>27))*0x94d049bb133111ebL;return a^(a>>>31);}
 private static double rank(long s,int n){return (mix(s+0x9e3779b97f4a7c15L*(n+1))>>>11)*0x1.0p-53;}
 private static final HashMap<Integer,int[]> METRICS=new HashMap<>(),PROFILES=new HashMap<>();static{for(int[] g:SkullLayoutData.GLYPHS)METRICS.put(g[0],g);for(int[] g:SkullGlyphProfiles.DATA)PROFILES.put(g[0],g);}
 private static final LinkedHashMap<String,Metric> WORD_METRICS=new LinkedHashMap<>(384,.75f,true);
 private static final int METRIC_SPAN_BUDGET=48000;private static int metricSpanCount=0;
 static Metric measure(String word,boolean expressive,boolean multi){String k=word+'\u0000'+expressive+multi;synchronized(WORD_METRICS){Metric m=WORD_METRICS.get(k);if(m!=null)return m;}Metric m=measureUncached(word,expressive,multi);synchronized(WORD_METRICS){Metric existing=WORD_METRICS.get(k);if(existing!=null)return existing;if(m.ink.length>METRIC_SPAN_BUDGET)return m;while(!WORD_METRICS.isEmpty()&&(WORD_METRICS.size()>=384||metricSpanCount+m.ink.length>METRIC_SPAN_BUDGET)){Iterator<Map.Entry<String,Metric>> it=WORD_METRICS.entrySet().iterator();Map.Entry<String,Metric> first=it.next();metricSpanCount-=first.getValue().ink.length;it.remove();}WORD_METRICS.put(k,m);metricSpanCount+=m.ink.length;}return m;}
 private static Metric measureUncached(String word,boolean expressive,boolean multi){float factor=1;String normalized=word.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9&]","");if(expressive&&multi&&SMALL.contains(normalized))factor=.65f;else if(expressive&&normalized.matches("[0-9]+"))factor=1.22f;
  int x=0,minX=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,minY=Integer.MAX_VALUE,maxY=Integer.MIN_VALUE;boolean known=true;ArrayList<int[]> glyphs=new ArrayList<>();for(int i=0;i<word.length();){int cp=word.codePointAt(i);i+=Character.charCount(cp);int[] g=METRICS.get(cp);if(g==null){known=false;int adv=Character.isIdeographic(cp)?1100:680;g=new int[]{cp,adv,0,adv,-180,850};}glyphs.add(g);minX=Math.min(minX,x+g[2]);maxX=Math.max(maxX,x+g[3]);minY=Math.min(minY,g[4]);maxY=Math.max(maxY,g[5]);x+=g[1];}
  float em=SkullLayoutData.EM,w=Math.max(.12f,(maxX-minX)/em),h=Math.max(.24f,(maxY-minY)/em);ArrayList<Span> ink=new ArrayList<>();
  // Unknown Unicode may use OEM-specific system fallback shaping. A full ink rectangle
  // is conservative there. Known glyphs use the supplied font's exact per-slice envelopes.
  if(known){int cursor=0,N=SkullGlyphProfiles.BINS;for(int[] g:glyphs){int[] pro=PROFILES.get(g[0]);if(pro!=null&&g[3]>g[2]){for(int j=0;j<N;j++){int ty=pro[1+j*2],by=pro[2+j*2];if(ty<by)continue;float l=(cursor+g[2]+(g[3]-g[2])*j/(float)N-minX)/em,r=(cursor+g[2]+(g[3]-g[2])*(j+1)/(float)N-minX)/em;ink.add(new Span(l,r,Math.max(0,(maxY-ty)/em),Math.min(h,(maxY-by)/em)));}}cursor+=g[1];}}
  if(ink.isEmpty()||!known){ink.clear();ink.add(new Span(0,w,0,h));}
  return new Metric(word,w,h,factor,ink.toArray(new Span[0]),maxY/em);
 }
 /** Independent pure geometry check of actual glyph spans after placement. */
 static boolean lineInkIntersects(Word a,Word b){
  if(Math.abs(a.y-b.y)<.001f||a.x+a.w<=b.x||b.x+b.w<=a.x||a.y+a.h<=b.y||b.y+b.h<=a.y)return false;
  Metric am=measure(a.text,false,false),bm=measure(b.text,false,false);for(Span u:am.ink)for(Span v:bm.ink){float al=a.x+u.l*a.size,ar=a.x+u.r*a.size,bl=b.x+v.l*b.size,br=b.x+v.r*b.size;if(Math.min(ar,br)-Math.max(al,bl)<=.001f)continue;float at=a.y+u.t*a.size,ab=a.y+u.b*a.size,bt=b.y+v.t*b.size,bb=b.y+v.b*b.size;if(Math.min(ab,bb)-Math.max(at,bt)>.001f)return true;}return false;
 }
 private static ArrayList<Block> blocks(String title,boolean expressive){String[] words=title.split(" ");Metric[] all=new Metric[words.length];for(int i=0;i<words.length;i++)all[i]=measure(words[i],expressive,words.length>1);ArrayList<Block> blocks=new ArrayList<>();blocks.add(new Block(new Metric[][]{all}));int n=all.length;
  // For typical titles enumerate 1/2/3 lines; very long names use bounded balanced splits.
  if(n<=10){for(int a=1;a<n;a++){blocks.add(make(all,a));for(int b=a+1;b<n;b++)blocks.add(make(all,a,b));}if(n>=7)blocks.add(make(all,n/4,n/2,3*n/4));}
  else{for(int lines=2;lines<=Math.min(5,n);lines++){int[] cuts=new int[lines-1];for(int j=1;j<lines;j++)cuts[j-1]=j*n/lines;blocks.add(make(all,cuts));} }
  return blocks;
 }
 private static Block make(Metric[] all,int... cuts){Metric[][] lines=new Metric[cuts.length+1][];int at=0;for(int j=0;j<cuts.length;j++){lines[j]=Arrays.copyOfRange(all,at,cuts[j]);at=cuts[j];}lines[cuts.length]=Arrays.copyOfRange(all,at,all.length);return new Block(lines);}
 private static float align(float start,float span,float size,int align){return align==ALIGN_LEFT?start:align==ALIGN_RIGHT?start+span-size:start+(span-size)/2;}
 private static float aspect(int id){int[] t=SkullLayoutData.TRIM[id];return (t[2]-t[0])/(float)(t[3]-t[1]);}
 /** Official-style lockups: art and title share a single compositional axis, and the art
  * is anchored to the actual ink envelope, not a separate box at an arbitrary corner. */
 private static final float[] FRACTIONS={.28f,.34f,.40f,.46f,.52f}, EXPANDED={.48f,.54f,.60f,.66f,.72f};
 // Actual mean alpha within each original's trimmed bounds, measured once from the 12 PNGs.
 private static final float[] ALPHA_FILL={.46709f,.52250f,.30898f,.43898f,.46824f,.54492f,.41014f,.53638f,.26367f,.45147f,.39707f,.48297f};
 static float occupiedShare(Layout l){return l.art==null?0:l.art.w*l.art.h*ALPHA_FILL[l.skull]/Math.max(1,l.frame.w*l.frame.h);}
 private static boolean keepStrong(Layout prior){float fill=occupiedShare(prior);if(fill>=.125f)return true;if(aspect(prior.skull)<.65f&&prior.side>=2&&fill>=.085f)return true;return false;}
 private static final float[] SEAMS={.12f,.19f,.26f,.30f,.065f,0f,-.018f};
 static final class Contact {final float core,decor;final boolean valid;Contact(float c,float d,boolean v){core=c;decor=d;valid=v;}}
 static final class Joined {final Rect art;final Word[] words;final float size,depth,width,height;Joined(Rect art,Word[] words,float size,float depth,float width,float height){this.art=art;this.words=words;this.size=size;this.depth=depth;this.width=width;this.height=height;}}
 private static float[] extent(Word[] words){float x=Float.POSITIVE_INFINITY,y=x,r=Float.NEGATIVE_INFINITY,b=r;for(Word w:words){x=Math.min(x,w.x);y=Math.min(y,w.y);r=Math.max(r,w.x+w.w);b=Math.max(b,w.y+w.h);}return new float[]{x,y,r,b};}
 private static Word[] move(Word[] words,float dx,float dy){Word[] moved=new Word[words.length];for(int i=0;i<words.length;i++){Word w=words[i];moved[i]=new Word(w.text,w.x+dx,w.y+dy,w.w,w.h,w.size);}return moved;}
 private static Joined compose(Block b,int id,int side,int variant,int seam,boolean expanded){float aw=CW-2*PAD,ah=CH-2*PAD,ratio=aspect(id),w,h,depth,size;Rect art;Word[] title;float[] bounds;
  if(side==TOP||side==BOTTOM){h=ah*(expanded?EXPANDED[variant]:FRACTIONS[variant]);w=h*ratio;if(w>aw*.82f){w=aw*.82f;h=w/ratio;}depth=h*SEAMS[seam];Rect available=new Rect(PAD,0,aw,ah-h+depth);size=b.fit(available,ALIGN_CENTER);title=b.place(available,ALIGN_CENTER,size);bounds=extent(title);float th=bounds[3]-bounds[1];float groupH=th+h-depth,y=(CH-groupH)/2;float titleY=side==TOP?y+h-depth:y;title=move(title,0,titleY-bounds[1]);art=new Rect((CW-w)/2,side==TOP?y:y+th-depth,w,h);}
  else{ // Artwork 8 only: the unusually tall/narrow silhouette can work beside lettering.
   h=ah*(expanded?.77f+.052f*variant:.70f+.065f*variant);w=h*ratio;if(expanded&&w>aw*.55f){w=aw*.55f;h=w/ratio;}depth=w*SEAMS[seam];Rect available=new Rect(0,PAD,aw-w+depth,ah);size=b.fit(available,ALIGN_CENTER);title=b.place(available,ALIGN_CENTER,size);bounds=extent(title);float tw=bounds[2]-bounds[0],th=bounds[3]-bounds[1],groupW=tw+w-depth,x=(CW-groupW)/2;float titleX=side==LEFT?x+w-depth:x;title=move(title,titleX-bounds[0],(CH-th)/2-bounds[1]);art=new Rect(side==LEFT?x:x+tw-depth,(CH-h)/2,w,h);
  }
  bounds=extent(title);float totalW=Math.max(art.right(),bounds[2])-Math.min(art.x,bounds[0]),totalH=Math.max(art.bottom(),bounds[3])-Math.min(art.y,bounds[1]);return new Joined(art,title,size,depth,totalW,totalH);
 }
 /** Use actual glyph vertical profiles rather than entire word bounding boxes at the seam.
  * Art always lies behind letters. Only the outermost edge (up to 29% of art) may contact
  * ink; central skull features remain untouched. Core edge contact is tightly bounded and
  * decorative foliage can interlock slightly more. */
 static Contact contact(int id,int side,boolean mirrored,Rect art,Word[] words){if(art==null)return new Contact(0,0,true);float cellW=art.w/SkullLayoutData.GRID,cellH=art.h/SkullLayoutData.GRID,artArea=art.w*art.h,core=0,decor=0;int N=SkullLayoutData.GRID;
  for(Word word:words){if(word.x>=art.right()||word.y>=art.bottom()||word.x+word.w<=art.x||word.y+word.h<=art.y)continue;Metric m=measure(word.text,false,false);for(Span span:m.ink){float x0=Math.max(art.x,word.x+span.l*word.size),y0=Math.max(art.y,word.y+span.t*word.size),x1=Math.min(art.right(),word.x+span.r*word.size),y1=Math.min(art.bottom(),word.y+span.b*word.size);if(x1<=x0||y1<=y0)continue;
   int lx=Math.max(0,Math.min(N-1,(int)((x0-art.x)/cellW))),rx=Math.max(0,Math.min(N-1,(int)((x1-art.x)/cellW))),ty=Math.max(0,Math.min(N-1,(int)((y0-art.y)/cellH))),by=Math.max(0,Math.min(N-1,(int)((y1-art.y)/cellH)));
   for(int y=ty;y<=by;y++){int pro=SkullLayoutData.PROTECTED[id][y],dec=SkullLayoutData.DECOR[id][y];float yy=art.y+y*cellH,ih=Math.max(0,Math.min(y1,yy+cellH)-Math.max(y0,yy));for(int x=lx;x<=rx;x++){int bit=1<<(mirrored?N-1-x:x);if(((pro|dec)&bit)==0)continue;float xx=art.x+x*cellW,iw=Math.max(0,Math.min(x1,xx+cellW)-Math.max(x0,xx)),a=iw*ih;if(a<=.005f)continue;boolean edge=side==TOP?y>=N-7:side==BOTTOM?y<7:side==LEFT?x>=N-7:x<7;if(!edge)return new Contact(0,0,false);if((pro&bit)!=0)core+=a;else if((dec&bit)!=0)decor+=a;}}
  }}core/=artArea;decor/=artArea;return new Contact(core,decor,core<=.041f&&decor<=.065f);
 }
 /** Compatibility check for the independent geometry harness. Infer the joined edge. */
 static float overlap(int id,Rect art,Word[] words){if(art==null)return 0;float[] t=extent(words);float tx=(t[0]+t[2])/2,ty=(t[1]+t[3])/2,ax=art.x+art.w/2,ay=art.y+art.h/2;int side=Math.abs(tx-ax)>Math.abs(ty-ay)?(ax<tx?LEFT:RIGHT):(ay<ty?TOP:BOTTOM);Contact c=contact(id,side,false,art,words),m=contact(id,side,true,art,words);return c.valid?c.decor:m.valid?m.decor:-1;}
 private static final LinkedHashMap<String,Layout> CACHE=new LinkedHashMap<String,Layout>(180,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<String,Layout> e){return size()>160;}};
 static Layout plan(String input,boolean expressive,boolean withArt){String title=clean(input),cacheKey=title+'\u0000'+expressive+withArt; synchronized(CACHE){Layout v=CACHE.get(cacheKey);if(v!=null)return v;}Layout layout=compute(title,expressive,withArt);synchronized(CACHE){CACHE.put(cacheKey,layout);}return layout;}
 /** A contextual single-line horizontal wordmark for both grimoire and Fancy PDF.
  * Inherit the exact hero illustration/mirror, or the approved matching edition skull.
  * Only the scale changes with viewport; wrapping is deliberately forbidden. */
 /** Official edition lockups preserve the three original two-line typographic/illustration
  * relationships. They are fixed canonical editions, not catalogue-dependent generated choices.
  * The actual same supplied artwork remains unmirrored and untouched. */
 static Layout officialPlan(String input,int id){String title=clean(input);String[][] lines;Rect first,second;float aw,ax,ay;int side;
  if(id==11){lines=new String[][]{{"Trouble"},{"Brewing"}};first=new Rect(180,282,640,184);second=new Rect(188,456,624,181);aw=520;ax=540-aw/2;ay=25;side=TOP;}
  else if(id==1){lines=new String[][]{{"Bad","Moon"},{"Rising"}};first=new Rect(165,25,670,172);second=new Rect(180,184,640,211);aw=480;ax=535-aw/2;ay=338;side=BOTTOM;}
  else{lines=new String[][]{{"Sects","&"},{"Violets"}};first=new Rect(165,25,670,177);second=new Rect(194,189,612,193);aw=445;ax=508-aw/2;ay=323;side=BOTTOM;}
  ArrayList<Word> words=new ArrayList<>();float maxSize=0;Rect[] areas={first,second};for(int i=0;i<2;i++){Metric[] metrics=new Metric[lines[i].length];for(int j=0;j<metrics.length;j++)metrics[j]=measure(lines[i][j],false,false);Block row=new Block(new Metric[][]{metrics});float size=row.fit(areas[i],ALIGN_CENTER);maxSize=Math.max(maxSize,size);Collections.addAll(words,row.place(areas[i],ALIGN_CENTER,size));}Rect art=new Rect(ax,ay,aw,aw/aspect(id));return new Layout(title,seed(title),id,side,ALIGN_CENTER,2,false,art,words.toArray(new Word[0]),maxSize,0,maxSize);
 }
 /** Aspect-aware tile lockup. Preserve the exact selected illustration and flip, then
  * recompose the whole ink+art union to use the actual rectangle with measured seam contact. */
 private static final LinkedHashMap<String,Layout> RESPONSIVE=new LinkedHashMap<String,Layout>(128,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<String,Layout> e){return size()>128;}};
 static Layout responsivePlan(String input,boolean expressive,boolean withArt,float ratio,int officialArt){String title=clean(input);int bucket=Math.max(8,Math.min(110,Math.round(ratio*20)));String key=title+'\u0000'+expressive+withArt+officialArt+":"+bucket;synchronized(RESPONSIVE){Layout saved=RESPONSIVE.get(key);if(saved!=null)return saved;}Layout prior=officialArt>=0?officialPlan(title,officialArt):plan(title,expressive,withArt);Layout computed=OpticalLogoComposer.compose(title,expressive,prior,bucket/20f,officialArt);synchronized(RESPONSIVE){RESPONSIVE.put(key,computed);}return computed;}
 private static Layout responsiveCompute(String title,boolean expressive,boolean withArt,float ratio,int officialArt){
  Layout prior=officialArt>=0?officialPlan(title,officialArt):plan(title,expressive,withArt);if(ratio>=.76f&&ratio<=1.42f)return prior;
  ratio=Math.max(.38f,Math.min(5.5f,ratio));float W=Math.min(CW-2*PAD,(CH-2*PAD)*ratio),H=W/ratio,ox=(CW-W)/2,oy=(CH-H)/2;
  ArrayList<Block> candidates=blocks(title,officialArt<0&&expressive);if(officialArt>=0){candidates.removeIf(block->{for(Metric[] line:block.lines)if(line.length==1&&"&".equals(line[0].text))return true;return false;});}int id=prior.skull;boolean mirrored=prior.mirrored;boolean wide=ratio>1.42f;
  if(id<0){Layout winner=null;double score=-1;for(Block block:candidates){float sz=block.fit(new Rect(ox,oy,W,H),ALIGN_CENTER);double value=sz*(1-.025*(block.lines.length-1));if(value>score){score=value;winner=new Layout(title,prior.seed,-1,NONE,ALIGN_CENTER,block.lines.length,false,null,block.place(new Rect(ox,oy,W,H),ALIGN_CENTER,sz),sz,0,value);}}return winner==null?prior:winner;}
  int preferred=wide?(officialArt>=0?LEFT:prior.side>=2?prior.side:(prior.seed&1)==0?LEFT:RIGHT):(prior.side==TOP?TOP:BOTTOM);int[] sides=wide&&ratio<=1.95f?new int[]{preferred,prior.side==TOP?TOP:BOTTOM}:new int[]{preferred};float natural=aspect(id);Layout best=null;double bestScore=-1e20;
  float ideal=0;for(Block block:candidates)ideal=Math.max(ideal,block.fit(new Rect(ox,oy,W,H),ALIGN_CENTER));
  for(int side:sides)for(Block block:candidates)for(float fraction:new float[]{.66f,.78f,.90f,.98f})for(float seam:new float[]{.20f,.14f,.085f,.035f,0f,-.017f}){
   float aw,ah,depth;Rect art,area;Word[] words;float sz;float[] te;
   if(side==LEFT||side==RIGHT){ah=H*fraction;aw=ah*natural;if(aw>W*.46f){aw=W*.46f;ah=aw/natural;}depth=aw*seam;area=new Rect(0,0,W-aw+depth,H);sz=block.fit(area,ALIGN_CENTER);words=block.place(area,ALIGN_CENTER,sz);te=extent(words);float tw=te[2]-te[0],th=te[3]-te[1],group=tw+aw-depth,x=ox+(W-group)/2;art=new Rect(side==LEFT?x:x+tw-depth,oy+(H-ah)/2,aw,ah);words=move(words,(side==LEFT?x+aw-depth:x)-te[0],oy+(H-th)/2-te[1]);}
   else{aw=W*fraction;ah=aw/natural;if(ah>H*.49f){ah=H*.49f;aw=ah*natural;}depth=ah*seam;area=new Rect(0,0,W,H-ah+depth);sz=block.fit(area,ALIGN_CENTER);words=block.place(area,ALIGN_CENTER,sz);te=extent(words);float tw=te[2]-te[0],th=te[3]-te[1],group=th+ah-depth,y=oy+(H-group)/2;art=new Rect(ox+(W-aw)/2,side==TOP?y:y+th-depth,aw,ah);words=move(words,ox+(W-tw)/2-te[0],(side==TOP?y+ah-depth:y)-te[1]);}
   Contact contact=contact(id,side,mirrored,art,words);if(!contact.valid)continue;te=extent(words);float groupW=Math.max(art.right(),te[2])-Math.min(art.x,te[0]),groupH=Math.max(art.bottom(),te[3])-Math.min(art.y,te[1]);float occupied=aw*ah*ALPHA_FILL[id]/Math.max(1,W*H);double fitW=groupW/W,fitH=groupH/H,balanced=Math.min(fitW,fitH);double aspectError=Math.abs(Math.log(Math.max(.01,groupW/groupH/ratio)));double score=(sz/Math.max(1,ideal))*1.95+balanced*4.6+(fitW+fitH)*.48+Math.min(.30f,occupied)*2.1+Math.max(0,seam)*.80+Math.min(.035f,contact.core+contact.decor)*13-aspectError*1.35-((block.lines.length-1)*.035)-(officialArt>=0&&wide?Math.max(0,block.lines.length-2)*.22:0);if(score>bestScore){bestScore=score;best=new Layout(title,prior.seed,id,side,ALIGN_CENTER,block.lines.length,mirrored,art,words,sz,contact.decor,score);}
  }return best==null?prior:best;
 }
 static Layout headerPlan(String input,boolean expressive,boolean withArt,float viewportAspect,int officialArt){
  String title=clean(input);Layout prior=officialArt>=0?officialPlan(title,officialArt):plan(title,expressive,withArt);
  return OpticalLogoComposer.header(title,expressive,prior,viewportAspect,officialArt);
 }
 private static Layout compute(String title,boolean expressive,boolean withArt){long s=seed(title);ArrayList<Block> blocks=blocks(title,expressive);Rect whole=new Rect(PAD,PAD,CW-2*PAD,CH-2*PAD);float bestPlain=0;Layout plain=null;double plainScore=-1e20;
  for(Block b:blocks){float size=b.fit(whole,ALIGN_CENTER);double score=size*(1-.028*(b.lines.length-1));if(score>plainScore){plainScore=score;bestPlain=size;plain=new Layout(title,s,-1,NONE,ALIGN_CENTER,b.lines.length,false,null,b.place(whole,ALIGN_CENTER,size),size,0,score);}}
  if(!withArt)return plain;
  // Optimize the actual displayed lockup, not just the art fraction of its cropped
  // bounding rectangle. A short title should consume the same usable width as an edition
  // logo; a skull is fitted to the remaining blank space rather than taking width away.
  Layout[] candidates=new Layout[SkullLayoutData.TRIM.length];
  choose(title,s,blocks,bestPlain,false,candidates);
  choose(title,s,blocks,bestPlain,true,candidates);
  Layout best=null;for(Layout v:candidates)if(v!=null&&(best==null||v.score>best.score))best=v;
  if(best==null)return plain;
  Layout niche=negativeSpaceNiche(title,s,blocks,bestPlain,best);
  if(niche!=null&&(candidates[niche.skull]==null||niche.score>candidates[niche.skull].score))candidates[niche.skull]=niche;
  if(niche!=null&&niche.score>best.score)best=niche;
  // Equal prior chance for every supplied illustration, independent of catalogue order.
  // Prefer the highest rendezvous rank among near-optimal valid lockups, not the artwork
  // that globally wins the geometry score most often. Inferior layouts remain ineligible.
  Layout selected=null;double preference=-1;for(Layout v:candidates){if(v==null||!qualityNear(v,best))continue;double r=Math.pow(rank(s^0x749d8cce4a3f6b1dL,v.skull),1.0/shapePreferenceWeight(v.skull));if(r>preference){preference=r;selected=v;}}
  return selected==null?best:selected;
 }
 /** An extra word on a wider final line may create a natural upper-right pocket. Fit an
  * actual silhouette into that measured negative space, rather than stack an extra row. */
 private static Layout negativeSpaceNiche(String title,long seed,ArrayList<Block> blocks,float plainSize,Layout prior){
  String[] tokens=title.split(" ");if(tokens.length<3)return null;Layout best=null;double high=-1e20;Rect whole=new Rect(PAD,PAD,CW-2*PAD,CH-2*PAD);
  for(Block b:blocks){if(b.lines.length<2||b.lines[b.lines.length-1].length<2)continue;float size=b.fit(whole,ALIGN_LEFT);if(size<plainSize*.72f)continue;Word[] words=b.place(whole,ALIGN_LEFT,size);Word suffix=words[words.length-1];float[] bounds=extent(words);float gap=suffix.y-bounds[1];if(gap<115||suffix.w<145)continue;
   for(int id=0;id<12;id++)for(int trial=0;trial<3;trial++){float depth=gap*(.07f+.065f*trial),h=gap+depth,w=h*aspect(id),cap=suffix.w*(1.03f+.08f*trial);if(w>cap){w=cap;h=w/aspect(id);}if(h<gap*.60f)continue;Rect art=new Rect(suffix.x+(suffix.w-w)/2,suffix.y+depth-h,w,h);if(art.x<PAD-1||art.right()>CW-PAD+1||art.y<0)continue;boolean prefer=rank(seed^0x6b9d513adL,id)>.5;for(int flip=0;flip<2;flip++){boolean mirrored=flip==0?prefer:!prefer;Contact c=contact(id,TOP,mirrored,art,words);if(!c.valid||!contact(id,TOP,mirrored,art,move(words,7f,7f)).valid||c.core+c.decor<.00001f)continue;Layout v=new Layout(title,seed,id,TOP,ALIGN_LEFT,b.lines.length,mirrored,art,words,size,c.decor,0);float fill=occupiedShare(v);if(fill<.075f||art.w/v.frame.w<.28f||art.h/v.frame.h<.28f)continue;double score=presentationScore(words,art,id,TOP,size,plainSize,seed,b.lines.length)+Math.min(.32,(c.core+c.decor)*20)+(flip==0?.04:0);if(score>high){high=score;best=new Layout(title,seed,id,TOP,ALIGN_LEFT,b.lines.length,mirrored,art,words,size,c.decor,score);}}}
  }return best;
 }
 /** Normalize to a typical near-square logo viewport, keeping device-independent geometry.
  * Score the final text width, real rendered type size, silhouette alpha fill and voids.
  * A wider title wins unless a narrow lateral skull leaves the lettering equally prominent. */
 private static double presentationScore(Word[] words,Rect art,int id,int side,float size,float plain,long seed,int rows){
  float[] t=extent(words);float tw=t[2]-t[0],th=t[3]-t[1];
  float w=Math.max(t[2],art.right())-Math.min(t[0],art.x)+16,h=Math.max(t[3],art.bottom())-Math.min(t[1],art.y)+16;
  double scale=Math.min(1.0/w,1.06/h),textW=tw*scale,textH=th*scale/1.06,fullH=h*scale/1.06,fullW=w*scale;
  double alpha=art.w*art.h*ALPHA_FILL[id]*scale*scale/1.06,artW=art.w*scale,artH=art.h*scale/1.06,letter=0;
  for(Word word:words)letter+=word.w*word.h*scale*scale/1.06;
  // Wide lettering, dense legible glyphs and a significant silhouette are the priorities.
  // Alpha-fill is capped so art cannot dominate text as the sole route to a high score.
  double prominence=5.0*Math.min(1,textW/.91)+1.5*Math.sqrt(Math.min(1,letter/.46))+2.9*Math.min(1,size*scale/.38);
  double artScore=1.8*Math.min(1,alpha/.155)+.34*Math.min(1,artW/.48)+.22*Math.min(1,artH/.40);
  double fill=1.1*fullW+2.5*fullH,bias=.23*rank(seed,id)+.06*rank(seed^0x1123abcdL,side);
  double sidePenalty=(side>=2?.34:0),underWidth=2.1*Math.max(0,.83-textW);
  return prominence+artScore+fill+bias-sidePenalty-underWidth-.035*(rows-1);
 }
 /** Very narrow and sparse silhouettes have fewer viable lockups. Compensate their
  * lower geometric opportunity using only original measured shape/alpha characteristics.
  * Weighted rendezvous still produces a stable title identity without catalogue state,
  * count feedback, or changing any quality gate. */
 private static double shapePreferenceWeight(int id){
  double ratio=aspect(id),slender=Math.max(0,(1.10-ratio)/.55);
  double sparse=Math.max(0,(.43-ALPHA_FILL[id])/.20)*(ratio<=1.10?1:.25);
  return 1+1.65*slender+1.55*sparse;
 }
 private static double displayScale(Layout v){return Math.min(1.0/v.frame.w,1.06/v.frame.h);}
 private static boolean qualityNear(Layout v,Layout best){
  if(v.score<best.score-1.35)return false;
  float[] a=extent(v.words),b=extent(best.words);double va=displayScale(v),vb=displayScale(best);
  double width=(a[2]-a[0])*va,baseWidth=(b[2]-b[0])*vb;
  double height=v.frame.h*va/1.06,baseHeight=best.frame.h*vb/1.06;
  return width>=.89*baseWidth&&height>=.89*baseHeight&&v.size*va>=.83*best.size*vb;
 }
 private static void choose(String title,long s,ArrayList<Block> blocks,float bestPlain,boolean expanded,Layout[] candidates){
  for(int id=0;id<12;id++)for(int side=0;side<(expanded?(aspect(id)<=1.16f?4:2):(aspect(id)<.65f&&Math.floorMod(s,12)==id?4:2));side++)for(int variant=0;variant<(expanded?EXPANDED.length:FRACTIONS.length);variant++)for(int seam=0;seam<SEAMS.length;seam++){
   boolean preferredMirror=rank(s^0x6b9d513adL,id)>.5;
   for(Block b:blocks){Joined q=compose(b,id,side,variant,seam,expanded);float widthShare=q.art.w/q.width,heightShare=q.art.h/q.height;boolean vertical=side==TOP||side==BOTTOM;
    if(vertical&&(widthShare<.32f||heightShare<.23f))continue;
    if(!vertical&&(widthShare<.15f||heightShare<.45f))continue;
    float occupied=q.art.w*q.art.h*ALPHA_FILL[id]/Math.max(1,q.width*q.height);
    if(occupied<.095f||q.size<bestPlain*.34f)continue;
    double depth=q.depth/Math.min(q.art.w,q.art.h),seamBonus=.18*Math.min(1,Math.max(0,depth)/.20);
    double base=presentationScore(q.words,q.art,id,side,q.size,bestPlain,s,b.lines.length)+seamBonus;
    if(candidates[id]!=null&&base+.37<candidates[id].score)continue;for(int flip=0;flip<2;flip++){boolean mirrored=flip==0?preferredMirror:!preferredMirror;Contact hit=contact(id,side,mirrored,q.art,q.words);if(!hit.valid||!contact(id,side,mirrored,q.art,move(q.words,7f,7f)).valid)continue;
    double connection=Math.min(.32,(hit.core+hit.decor)*20);double score=base+connection+(flip==0?.045:0)-(hit.core>.029?2*(hit.core-.029):0);
    if(candidates[id]==null||score>candidates[id].score)candidates[id]=new Layout(title,s,id,side,ALIGN_CENTER,b.lines.length,mirrored,q.art,q.words,q.size,hit.decor,score);}
   }
  }
 }
}
