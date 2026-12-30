package com.pocketgrimoire.v2.nativeapp;

import java.util.*;

/** Deterministic optical lockup composer. The legacy identity determines the same
 * art and flip, while a bounded semantic/shape search composes actual ink in each
 * viewport. No runtime font measurements, network, RNG, or per-title exceptions. */
final class OpticalLogoComposer {
 private OpticalLogoComposer(){}
 private static final float CW=SkullLayout.CW,CH=SkullLayout.CH,PAD=SkullLayout.PAD;
 private static final int BINS=96;
 private static final float LINE_GAP=.025f;
 private static final String VERSION="(?i)[vV]?[0-9]+(?:[.][0-9]+)+(?:[a-z])?";
 private static final String NUMBER="[0-9]+";
 private static final Set<String> LEADING=new HashSet<>(Arrays.asList("the","a","an","of","to","for","from","with","in","on","at","by","as","and","or","&","un"));
 /** Grammar-aware function words control hierarchy, not title identity or the
  * selected skull. Apostrophes are normalized across curly/straight type.
  * All-caps initialisms and genuine standalone titles are not demoted. */
 private static final Set<String> DETERMINERS=new HashSet<>(Arrays.asList("all","each","every","some","any","both","either","neither"));
 private static final Set<String> PRONOUNS=new HashSet<>(Arrays.asList("i","me","my","mine","you","your","yours","he","him","his","she","her","hers","it","its","we","us","our","ours","they","them","their","theirs","this","that","these","those","who","whom","which","whose","am","are","was","were","be","been","being","do","does","did","has","have","had","not","no","yes"));
 private static String normalizedWord(String value){return value.replace('’','\'').replace('‘','\'').replace('ʼ','\'').toLowerCase(Locale.ROOT).replaceAll("^[^\\p{L}\\p{N}&]+|[^\\p{L}\\p{N}&.]+$","");}
 private static boolean initialism(String raw,boolean allCaps){String plain=raw.replaceAll("^[^A-Za-z]+|[^A-Za-z.]+$","");return plain.matches("(?:[A-Z]\\.)+[A-Z]?\\.?")||(!allCaps&&plain.matches("[A-Z]{2,5}")&&!raw.contains("'")&&!raw.contains("’"));}
 private static boolean grammatical(String raw,boolean allCaps){String t=normalizedWord(raw);if(initialism(raw,allCaps))return false;if(PRONOUNS.contains(t)||SkullLayout.SMALL.contains(t))return true;
  return t.matches("(?:i|you|he|she|it|we|they|that|there|here|who|what|where|when|why|how|one)'(?:m|re|s|ve|d|ll)")||t.matches("(?:is|are|was|were|do|does|did|has|have|had|ca|can|could|would|should|will|wo|sha|shan|must|might|may|need|dare|ai)n’t")||t.matches("(?:is|are|was|were|do|does|did|has|have|had|ca|can|could|would|should|will|wo|sha|shan|must|might|may|need|dare|ai)n\'t");
 }
 private static final class Unit{
  final SkullLayout.Metric m;final float factor,weight;final OpticalWordKerning.Contour contour;float previousAdvance,previousGapPenalty;final boolean connector,version;final String normalized;
  Unit(String text,boolean expressive,boolean multi,boolean hasMajor,boolean allCaps,int index,int count,boolean leadingDeterminer){
   m=SkullLayout.measure(text,false,false);normalized=normalizedWord(text);
   connector=multi&&hasMajor&&(leadingDeterminer||grammatical(text,allCaps));version=multi&&hasMajor&&index==count-1&&(normalized.matches(VERSION)||normalized.matches("(?i)v[0-9]+"));
   float f=1;if(expressive){if(connector){boolean shortGrammar=PRONOUNS.contains(normalized)||normalized.contains("'");f=leadingDeterminer?.74f:normalized.equals("&")?.73f:shortGrammar?.55f:index==0?.63f:.58f;}else if(version)f=.60f;else if(normalized.matches(NUMBER))f=multi?1.14f:1;}
   factor=f;weight=connector||version?.24f:1f;contour=new OpticalWordKerning.Contour(m,factor);
  }
 }
 private static Unit[] units(String title,boolean expressive){String[] ts=title.split(" ");boolean allCaps=title.equals(title.toUpperCase(Locale.ROOT));boolean major=false;for(String t:ts)if(!grammatical(t,allCaps)){major=true;break;}
  // Keep symbolic initialisms such as A & B on equal footing; this is a
  // structural case rather than a named script special case.
  boolean symbolic=ts.length>1&&Arrays.stream(ts).allMatch(t->t.equals("&")||t.matches("[A-Z]\\.?"));if(symbolic)major=false;
  Unit[] u=new Unit[ts.length];for(int i=0;i<u.length;i++){boolean determiner=i==0&&ts.length>1&&DETERMINERS.contains(normalizedWord(ts[0]))&&!initialism(ts[0],allCaps)&&!grammatical(ts[1],allCaps);u[i]=new Unit(ts[i],expressive,ts.length>1,major,allCaps,i,ts.length,determiner);if(i>0){u[i].previousAdvance=OpticalWordKerning.advance(u[i-1].contour,u[i].contour);if(u[i-1].weight>.5f&&u[i].weight>.5f)u[i].previousGapPenalty=Math.min(2.6f,Math.max(0,OpticalWordKerning.residualGap(u[i-1].contour,u[i].contour,u[i].previousAdvance)-.42f)*5f);}}return u;}
 private static final class Row {
  final Unit[] units;final float[] x,y;final float w,h;final int primary;final float primarySize,inkArea,gapPenalty;
  Row(Unit[] all,int start,int end){units=Arrays.copyOfRange(all,start,end);x=new float[units.length];y=new float[units.length];float top=Float.POSITIVE_INFINITY,bottom=Float.NEGATIVE_INFINITY,extent=0,weighted=0,area=0,gaps=0;int main=0;
   for(int i=0;i<units.length;i++){Unit u=units[i];y[i]=-u.m.top*u.factor;if(i>0){gaps+=u.previousGapPenalty;x[i]=x[i-1]+u.previousAdvance;for(int j=i-2;j>=0;j--){if(x[j]+units[j].contour.width+.1f<=x[i])continue;x[i]=Math.max(x[i],x[j]+OpticalWordKerning.clearance(units[j].contour,u.contour));}}extent=Math.max(extent,x[i]+u.m.w*u.factor);top=Math.min(top,y[i]);bottom=Math.max(bottom,y[i]+u.m.h*u.factor);if(u.weight>.5f){main++;weighted+=u.factor;}for(SkullLayout.Span sp:u.m.ink)area+=(sp.r-sp.l)*(sp.b-sp.t)*u.factor*u.factor;}
   for(int i=0;i<y.length;i++)y[i]-=top;w=Math.max(.1f,extent);h=Math.max(.24f,bottom-top);primary=main;primarySize=main==0?.65f:weighted/main;inkArea=area;gapPenalty=gaps;
  }
 }
 private static final class Partition{
  final Row[] rows;final float penalty;final String key;
  Partition(Row[] rows,float penalty,String key){this.rows=rows;this.penalty=penalty;this.key=key;}
  float approximate(float aspect){float max=0,h=0,weighted=0,weight=0;for(Row row:rows){max=Math.max(max,row.w);h+=row.h;if(row.primary>0){weighted+=row.primarySize*row.primary;weight+=row.primary;}}h+=.025f*(rows.length-1);float s=Math.min(aspect/Math.max(.1f,max),1f/Math.max(.1f,h));return s*(weighted/Math.max(1,weight))*(1-Math.min(.38f,penalty*.065f));}
 }
 private static final class Partitions{
  final Unit[] units;final HashMap<Long,Row> rowCache=new HashMap<>();final LinkedHashMap<String,Partition> all=new LinkedHashMap<>();
  Partitions(Unit[] units){this.units=units;int n=units.length;add(new int[0]);if(n<=8){for(int a=1;a<n;a++){add(new int[]{a});for(int b=a+1;b<n;b++){add(new int[]{a,b});if(n<=6)for(int d=b+1;d<n;d++)add(new int[]{a,b,d});}}}
   else for(int rows=2;rows<=Math.min(n,5);rows++){int[] cuts=new int[rows-1];for(int i=1;i<rows;i++)cuts[i-1]=i*n/rows;add(cuts);if(n<=22)for(int j=0;j<cuts.length;j++)for(int step:new int[]{-1,1}){int[] next=cuts.clone();next[j]+=step;add(next);}}
  }
  Row row(int a,int b){long k=((long)a<<32)|(b&0xffffffffL);Row r=rowCache.get(k);if(r==null){r=new Row(units,a,b);rowCache.put(k,r);}return r;}
  void add(int[] cut){int prev=0;for(int c:cut){if(c<=prev||c>=units.length)return;prev=c;}String key=Arrays.toString(cut);if(all.containsKey(key))return;Row[] rows=new Row[cut.length+1];int at=0;float penalty=0;for(int i=0;i<rows.length;i++){int end=i<cut.length?cut[i]:units.length;Row r=row(at,end);rows[i]=r;penalty+=r.gapPenalty;Unit first=units[at],last=units[end-1];if(r.primary==0)penalty+=2.5f+(r.units.length==1?1.15f:0);if(i<rows.length-1&&last.connector){penalty+=LEADING.contains(last.normalized)?.85f:.70f;}if(i>0&&first.version)penalty+=.70f;if(i<rows.length-1&&last.m.text.matches(".*[:;—–]$"))penalty-=.16f;at=end;}penalty+=Math.max(0,rows.length-2)*.13f;all.put(key,new Partition(rows,Math.max(0,penalty),key));}
  List<Partition> select(float ratio){LinkedHashMap<String,Partition> chosen=new LinkedHashMap<>();for(float a:new float[]{ratio,ratio*1.75f,ratio*.66f,ratio*2.35f}){ArrayList<Partition> ranked=new ArrayList<>(all.values());ranked.sort((x,y)->Float.compare(y.approximate(a),x.approximate(a)));for(int i=0;i<Math.min(4,ranked.size());i++)chosen.put(ranked.get(i).key,ranked.get(i));}chosen.put("[]",all.get("[]"));return new ArrayList<>(chosen.values());}
 }
 /** A real typographic block: baseline-aligned scaled words, per-line optical
  * weight and asymmetric row alignment. No glyph is stretched independently. */
 private static final class Block{
  final Partition partition;final Row[] rows;final float[] scales,rx,ry,rw,rh;final float w,h,primaryMean,hierarchy,inkCenterX,inkCenterY,inkArea;final int align;
  final SkullLayout.Word[] relative;
  Block(Partition partition,int align,float equalize){this.partition=partition;rows=partition.rows;this.align=align;int n=rows.length;scales=new float[n];rx=new float[n];ry=new float[n];rw=new float[n];rh=new float[n];float average=0;for(Row r:rows)average+=(float)Math.log(Math.max(.1f,r.w));average=(float)Math.exp(average/n);float width=0,weighted=0,weight=0,min=10,max=0;
   for(int i=0;i<n;i++){Row r=rows[i];float s=(float)Math.pow(average/Math.max(.1f,r.w),equalize);s=clamp(s,.70f,1.46f);if(r.primary==0)s=Math.min(.92f,s);scales[i]=s;rw[i]=r.w*s;rh[i]=r.h*s;width=Math.max(width,rw[i]);if(r.primary>0){weighted+=r.primarySize*s*r.primary;weight+=r.primary;min=Math.min(min,s);max=Math.max(max,s);}}
   w=width;primaryMean=weighted/Math.max(1,weight);hierarchy=Math.min(.42f,Math.max(0,max-min));for(int i=0;i<n;i++)rx[i]=align==SkullLayout.ALIGN_LEFT?0:align==SkullLayout.ALIGN_RIGHT?w-rw[i]:(w-rw[i])/2;
   float[][] top=new float[n][BINS],bottom=new float[n][BINS];float cell=w/BINS;
   for(int i=0;i<n;i++){Arrays.fill(top[i],Float.POSITIVE_INFINITY);Arrays.fill(bottom[i],Float.NEGATIVE_INFINITY);Row r=rows[i];float s=scales[i];for(int j=0;j<r.units.length;j++){Unit u=r.units[j];float uf=u.factor*s,wx=rx[i]+r.x[j]*s,wy=r.y[j]*s;for(SkullLayout.Span sp:u.m.ink){int from=Math.max(0,Math.min(BINS-1,(int)Math.floor((wx+sp.l*uf-.008f)/cell))),to=Math.max(0,Math.min(BINS-1,(int)Math.floor((wx+sp.r*uf+.008f)/cell)));float t=wy+sp.t*uf,b=wy+sp.b*uf;for(int x=from;x<=to;x++){top[i][x]=Math.min(top[i][x],t);bottom[i][x]=Math.max(bottom[i][x],b);}}}}
   float height=rh[0];for(int i=1;i<n;i++){float y=ry[i-1]+rh[i-1]*.52f;for(int j=0;j<i;j++)for(int k=0;k<BINS;k++)if(Float.isFinite(bottom[j][k])&&Float.isFinite(top[i][k]))y=Math.max(y,ry[j]+bottom[j][k]-top[i][k]+LINE_GAP);ry[i]=y;height=Math.max(height,y+rh[i]);}h=height;
   ArrayList<SkullLayout.Word> result=new ArrayList<>();double area=0,cx=0,cy=0;
   for(int i=0;i<n;i++){Row r=rows[i];float s=scales[i];for(int j=0;j<r.units.length;j++){Unit u=r.units[j];float uf=u.factor*s,wx=rx[i]+r.x[j]*s,wy=ry[i]+r.y[j]*s;result.add(new SkullLayout.Word(u.m.text,wx,wy,u.m.w*uf,u.m.h*uf,uf));for(SkullLayout.Span sp:u.m.ink){double a=(sp.r-sp.l)*(sp.b-sp.t)*uf*uf;area+=a;cx+=a*(wx+(sp.l+sp.r)*.5f*uf);cy+=a*(wy+(sp.t+sp.b)*.5f*uf);}}}
   relative=result.toArray(new SkullLayout.Word[0]);inkArea=(float)area;inkCenterX=(float)(cx/Math.max(.01,area));inkCenterY=(float)(cy/Math.max(.01,area));
  }
  float fit(float W,float H){return Math.max(.001f,Math.min(W/w,H/h));}
  float bare(float W,float H){float z=fit(W,H);float fill=Math.min(w*z/W,h*z/H);return z*primaryMean*(1-.045f*Math.min(8,partition.penalty))*(.87f+.13f*fill);}
  SkullLayout.Word[] words(float x,float y,float s){SkullLayout.Word[] out=new SkullLayout.Word[relative.length];for(int i=0;i<out.length;i++){SkullLayout.Word v=relative[i];out[i]=new SkullLayout.Word(v.text,x+v.x*s,y+v.y*s,v.w*s,v.h*s,v.size*s);}return out;}
 }
 private static List<Block> blocks(String title,boolean expressive,float ratio){Partitions p=new Partitions(units(title,expressive));ArrayList<Block> out=new ArrayList<>();for(Partition partition:p.select(ratio)){for(float weight:new float[]{0,.82f}){out.add(new Block(partition,SkullLayout.ALIGN_CENTER,weight));if(partition.rows.length>1&&weight>0){out.add(new Block(partition,SkullLayout.ALIGN_LEFT,weight));out.add(new Block(partition,SkullLayout.ALIGN_RIGHT,weight));}}}return out;}
 private static List<Block> best(List<Block> input,float W,float H,boolean centered,int limit){ArrayList<Block> all=new ArrayList<>();for(Block b:input)if((b.align==SkullLayout.ALIGN_CENTER)==centered)all.add(b);all.sort((a,b)->Float.compare(b.bare(W,H),a.bare(W,H)));if(all.size()<=limit)return all;return new ArrayList<>(all.subList(0,limit));}
 private static float clamp(float value,float lo,float hi){return Math.max(lo,Math.min(hi,value));}
 private static float aspect(int id){int[] r=SkullLayoutData.TRIM[id];return (r[2]-r[0])/(float)(r[3]-r[1]);}
 private static float[] bounds(SkullLayout.Word[] words){float l=Float.POSITIVE_INFINITY,t=l,r=Float.NEGATIVE_INFINITY,b=r;for(SkullLayout.Word v:words){l=Math.min(l,v.x);t=Math.min(t,v.y);r=Math.max(r,v.x+v.w);b=Math.max(b,v.y+v.h);}return new float[]{l,t,r,b};}
 private static final class Profile {
  static final int G=SkullArtProfiles.GRID;
  final double[][] alpha=new double[G+1][G+1],neutral=new double[G+1][G+1];final float[] cellsA=new float[G*G],cellsN=new float[G*G];final double mass,bone,decor,cx,cy;
  Profile(int id){byte[] src=Base64.getDecoder().decode(SkullArtProfiles.MASKS[id]);double xMass=0,yMass=0;for(int y=0;y<G;y++)for(int x=0;x<G;x++){int i=y*G+x;double a=(src[i]&255)/255.0,n=Math.min(a,(src[G*G+i]&255)/255.0);cellsA[i]=(float)a;cellsN[i]=(float)n;alpha[y+1][x+1]=a+alpha[y][x+1]+alpha[y+1][x]-alpha[y][x];neutral[y+1][x+1]=n+neutral[y][x+1]+neutral[y+1][x]-neutral[y][x];xMass+=a*(x+.5)/G;yMass+=a*(y+.5)/G;}mass=alpha[G][G];bone=neutral[G][G];decor=mass-bone;cx=xMass/mass;cy=yMass/mass;}
  private static double prefix(double[][] sat,double x,double y){x=Math.max(0,Math.min(G,x));y=Math.max(0,Math.min(G,y));int x0=Math.min(G-1,(int)x),y0=Math.min(G-1,(int)y);double fx=x-x0,fy=y-y0;return (sat[y0][x0]*(1-fx)+sat[y0][x0+1]*fx)*(1-fy)+(sat[y0+1][x0]*(1-fx)+sat[y0+1][x0+1]*fx)*fy;}
  static double integral(double[][] sat,double l,double t,double r,double b){if(r<=l||b<=t)return 0;return Math.max(0,prefix(sat,r*G,b*G)-prefix(sat,l*G,b*G)-prefix(sat,r*G,t*G)+prefix(sat,l*G,t*G));}
  double alpha(double l,double t,double r,double b){return integral(alpha,l,t,r,b);}
  double neutral(double l,double t,double r,double b){return integral(neutral,l,t,r,b);}
 }
 private static final Profile[] PROFILES=new Profile[12];static{for(int i=0;i<12;i++)PROFILES[i]=new Profile(i);}
 /** Weighted alpha lost to text, neutral skull ink lost, decorative leaf overlap,
  * central skull mask loss. A strong upper bound from font ink envelopes rather
  * than rectangle overlap. All values are fractions of their respective mass. */
 static final class Safety {
  final double alpha,bone,decor,core,wordCoverage;final boolean valid;
  Safety(double alpha,double bone,double decor,double core,double wordCoverage,boolean valid){this.alpha=alpha;this.bone=bone;this.decor=decor;this.core=core;this.wordCoverage=wordCoverage;this.valid=valid;}
 }
 static Safety safety(SkullLayout.Layout v){return safety(v.skull,v.mirrored,v.art,v.words);}
 static Safety safety(int id,boolean mirrored,SkullLayout.Rect art,SkullLayout.Word[] words){if(art==null||id<0)return new Safety(0,0,0,0,0,true);Profile p=PROFILES[id];double alpha=0,bone=0,core=0,maxWord=0;
  for(SkullLayout.Word word:words){if(word.x>=art.right()||word.y>=art.bottom()||word.x+word.w<=art.x||word.y+word.h<=art.y)continue;SkullLayout.Metric m=SkullLayout.measure(word.text,false,false);
   double wordAlpha=0,wordArea=0;for(SkullLayout.Span span:m.ink){wordArea+=(span.r-span.l)*(span.b-span.t)*word.size*word.size;double l=(word.x+span.l*word.size-art.x)/art.w,r=(word.x+span.r*word.size-art.x)/art.w,t=(word.y+span.t*word.size-art.y)/art.h,b=(word.y+span.b*word.size-art.y)/art.h;if(mirrored){double z=l;l=1-r;r=1-z;}l=Math.max(0,l);r=Math.min(1,r);t=Math.max(0,t);b=Math.min(1,b);if(r<=l||b<=t)continue;double a=p.alpha(l,t,r,b);alpha+=a;wordAlpha+=a;bone+=p.neutral(l,t,r,b);core+=p.neutral(Math.max(.20,l),Math.max(.16,t),Math.min(.80,r),Math.min(.84,b));}
   maxWord=Math.max(maxWord,wordAlpha*art.w*art.h/(Profile.G*Profile.G*Math.max(1,wordArea)));}
  double a=alpha/Math.max(1,p.mass),n=bone/Math.max(1,p.bone),d=(alpha-bone)/Math.max(1,p.decor),c=core/Math.max(1,p.bone);
  return new Safety(a,n,Math.max(0,d),c,maxWord,n<=.032&&d<=.21&&c<=.0075&&a<=.091&&maxWord<=.115);
 }
 /** Measure meaningful art opacity actually near text contours, not just
  * rectangular seam depth. Thin leaf stems cannot win merely by touching a
  * word's box while the recognizable skull is detached. */
 private static double[] proximity(int id,boolean mirrored,SkullLayout.Rect art,SkullLayout.Word[] words){
  Profile profile=PROFILES[id];int N=Profile.G;BitSet close=new BitSet(N*N),wide=new BitSet(N*N);float edge=Math.min(art.w,art.h);float near=.10f*edge,far=.20f*edge;
  for(SkullLayout.Word word:words){if(word.x>=art.right()+far||word.y>=art.bottom()+far||word.x+word.w<=art.x-far||word.y+word.h<=art.y-far)continue;SkullLayout.Metric metric=SkullLayout.measure(word.text,false,false);
   for(SkullLayout.Span span:metric.ink){float left=word.x+span.l*word.size,right=word.x+span.r*word.size,top=word.y+span.t*word.size,bottom=word.y+span.b*word.size;
    mark(close,N,mirrored,art,left-near,top-near,right+near,bottom+near);mark(wide,N,mirrored,art,left-far,top-far,right+far,bottom+far);}}
  double alpha=0,bone=0;for(int i=close.nextSetBit(0);i>=0;i=close.nextSetBit(i+1))alpha+=profile.cellsA[i];for(int i=wide.nextSetBit(0);i>=0;i=wide.nextSetBit(i+1))bone+=profile.cellsN[i];return new double[]{alpha/Math.max(1,profile.mass),bone/Math.max(1,profile.bone)};
 }
 private static void mark(BitSet target,int N,boolean mirrored,SkullLayout.Rect art,float l,float t,float r,float b){
  float a=(l-art.x)/art.w,z=(r-art.x)/art.w,y=(t-art.y)/art.h,bot=(b-art.y)/art.h;
  if(mirrored){float v=a;a=1-z;z=1-v;}if(a>=1||z<=0||y>=1||bot<=0)return;
  int x0=Math.max(0,(int)Math.ceil(a*N-.5f)),x1=Math.min(N-1,(int)Math.floor(z*N-.5f)),y0=Math.max(0,(int)Math.ceil(y*N-.5f)),y1=Math.min(N-1,(int)Math.floor(bot*N-.5f));if(x1<x0||y1<y0)return;
  for(int row=y0;row<=y1;row++)target.set(row*N+x0,row*N+x1+1);
 }
 static boolean canonicalOfficial(float ratio){int b=Math.max(8,Math.min(110,Math.round(ratio*20)));return b>=16&&b<=27;}
 private static final class Candidate{
  SkullLayout.Layout layout;double score=-1e20;
 }
 private static double principalMean(SkullLayout.Word[] words){double sum=0;int count=0;for(int i=0;i<words.length;i++){SkullLayout.Word w=words[i];String n=w.text.toLowerCase(Locale.ROOT).replaceAll("^[^\\p{L}\\p{N}&]+|[^\\p{L}\\p{N}&.]+$","");if(words.length>1&&(SkullLayout.SMALL.contains(n)||(i==words.length-1&&(n.matches(VERSION)||n.matches("(?i)v[0-9]+")))))continue;sum+=w.size;count++;}if(count==0){for(SkullLayout.Word w:words)sum+=w.size;count=words.length;}return sum/Math.max(1,count);}
 private static double closeness(SkullLayout.Rect art,SkullLayout.Word[] words){if(art==null)return 0;float least=Float.MAX_VALUE;for(SkullLayout.Word a:words){float dx=Math.max(0,Math.max(a.x-art.right(),art.x-a.x-a.w)),dy=Math.max(0,Math.max(a.y-art.bottom(),art.y-a.y-a.h));least=Math.min(least,(float)Math.hypot(dx,dy));}return least/Math.max(1,Math.min(art.w,art.h));}
 private static void consider(Candidate best,String title,SkullLayout.Layout prior,Block block,SkullLayout.Rect art,SkullLayout.Word[] words,float em,int side,float W,float H,boolean official,boolean pocket){
  float[] text=bounds(words);float x=art==null?text[0]:Math.min(text[0],art.x),y=art==null?text[1]:Math.min(text[1],art.y),r=art==null?text[2]:Math.max(text[2],art.right()),b=art==null?text[3]:Math.max(text[3],art.bottom());if(x<0||y<0||r>CW+.01f||b>CH+.01f)return;
  double fullW=r-x+16,fullH=b-y+16,scale=Math.min(W/fullW,H/fullH);double ww=fullW*scale/W,hh=fullH*scale/H,textW=(text[2]-text[0])*scale/W,textH=(text[3]-text[1])*scale/H;
  double primary=em*block.primaryMean*scale/Math.min(W,H),ink=block.inkArea*em*em*scale*scale/(W*H);
  // Logo-like typography: strong ink silhouette, proportionate principal text,
  // not merely a big outlined rectangle. A semantic orphan is costly.
  double score=4.7*Math.min(1.30,primary/.36)+1.42*Math.min(1,textW/.87)+.60*Math.min(1,textH/.68)+1.8*Math.sqrt(Math.min(1,ink/.35))+3.35*Math.min(ww,hh)+.32*(ww+hh)-block.partition.penalty*.38+block.hierarchy*.23;
  // Wide line groups should not make a single enormous word and microscopic
  // companions; the bounded equalization is evaluated against the real ink.
  if(art!=null){Profile profile=PROFILES[prior.skull];double area=art.w*art.h*profile.mass/(Profile.G*Profile.G)*scale*scale/(W*H),artH=art.h*scale/H,artW=art.w*scale/W;
   if(area<(pocket?.046:.055)||artH<.21||artW<.13)return;
   score+=5.15*Math.min(1.18,area/.151)+.62*Math.min(1,artH/.52)+.47*Math.min(1,artW/.52);
   // Do not lose a large, recognizable supplied skull merely by inflating the
   // lettering. Normalize the previous composition into this same viewport.
   double priorScale=Math.min(W/prior.frame.w,H/prior.frame.h),priorArea=prior.art==null?0:prior.art.w*prior.art.h*profile.mass/(Profile.G*Profile.G)*priorScale*priorScale/(W*H);
   boolean squareish=W/H>=.76f&&W/H<=1.45f;
   double floor=Math.max(squareish?.083:.055,Math.min(.19,priorArea*(squareish?.93:.85)));
   if(pocket)floor*=.92;
   score-=5.3*Math.max(0,floor-area)/Math.max(.05,floor);
   if(squareish){float[] old=bounds(prior.words);double oldWidth=(old[2]-old[0])*priorScale/W;score-=4.65*Math.max(0,oldWidth*.96-textW);
    double oldPrincipal=principalMean(prior.words)*priorScale/Math.min(W,H);double guard=oldPrincipal*.91;score-=12.0*Math.max(0,guard-primary)/Math.max(.08,guard);if(primary<oldPrincipal*.80)score-=1.1*(oldPrincipal*.80-primary)/Math.max(.08,oldPrincipal*.80);}

   score-=2.15*Math.max(0,area-.29);double contact=closeness(art,words);
   if(contact>.08)score-=Math.min(1.7,(contact-.08)*4);
   if(pocket)score+=.44;
   // Optical balance uses actual alpha centroid and conservative glyph ink mass.
   double tm=block.inkArea*em*em*.45,am=art.w*art.h*profile.mass/(Profile.G*Profile.G),tcx=text[0]+block.inkCenterX*em,tcy=text[1]+block.inkCenterY*em,acx=art.x+art.w*(prior.mirrored?1-profile.cx:profile.cx),acy=art.y+art.h*profile.cy;
   double cx=(tm*tcx+am*acx)/(tm+am),cy=(tm*tcy+am*acy)/(tm+am);score-=3.9*Math.max(0,Math.abs(cx-(x+r)/2)/fullW-.035)+6.2*Math.max(0,Math.abs(cy-(y+b)/2)/fullH-.035);
   if(score<best.score-2.7)return;
   Safety hit=safety(prior.skull,prior.mirrored,art,words);if(!hit.valid)return;
   double[] proximity=proximity(prior.skull,prior.mirrored,art,words);
   score+=.95*Math.min(1,proximity[0]/.14)+.62*Math.min(1,proximity[1]/.18);
   score-=1.30*Math.max(0,.046-proximity[0])/.046+.82*Math.max(0,.065-proximity[1])/.065;
   // A small positive foliage seam is preferable to detached art; never reward
   // neutral skull occlusion, and no advantage for massive collision.
   score+=.52*Math.min(1,hit.decor/.07)+.23*Math.min(1,hit.alpha/.035)-hit.bone*12-hit.core*29-.65*Math.min(1,hit.wordCoverage/.115);
   // Reject designs unstable to subpixel font raster/ink alignment differences.
   if(hit.alpha>.001){SkullLayout.Rect shifted=new SkullLayout.Rect(art.x+2.2f,art.y+2.2f,art.w,art.h);if(!safety(prior.skull,prior.mirrored,shifted,words).valid)return;}
  }
  score-=.14*Math.max(0,block.rows.length-3);
  // Ties stay deterministic, traversal order is fixed. Stable inherited side has
  // a small preference, but never overpowers composition quality.
  if(side==prior.side)score+=.06;
  if(score>best.score){best.score=score;best.layout=new SkullLayout.Layout(title,prior.seed,art==null?-1:prior.skull,art==null?SkullLayout.NONE:side,block.align,block.rows.length,prior.mirrored,art,words,em,art==null?0:(float)safety(prior.skull,prior.mirrored,art,words).decor,score);}
 }
 static SkullLayout.Layout compose(String title,boolean expressive,SkullLayout.Layout prior,float ratio,int officialArt){
  if(officialArt>=0&&canonicalOfficial(ratio))return prior;
  ratio=clamp(ratio,.4f,5.5f);float W=Math.min(CW-2*PAD,(CH-2*PAD)*ratio),H=W/ratio,ox=(CW-W)/2,oy=(CH-H)/2;
  List<Block> candidates=blocks(title,officialArt<0&&expressive,ratio);Candidate best=new Candidate();
  if(prior.skull<0){for(Block q:best(candidates,W,H,true,12)){float z=q.fit(W,H);consider(best,title,prior,q,null,q.words(ox+(W-q.w*z)/2,oy+(H-q.h*z)/2,z),z,SkullLayout.NONE,W,H,false,false);}return best.layout==null?prior:best.layout;}
  final int id=prior.skull;Profile profile=PROFILES[id];float artRatio=aspect(id),acx=(float)(prior.mirrored?1-profile.cx:profile.cx),acy=(float)profile.cy;
  // Stacked lockup: allow the outline, instead of an artificial blank strip,
  // to meet the top/bottom of the lettering. Offset optical mass, not bounds.
  List<Block> stacked=best(candidates,W,H*.58f,true,9);
  for(Block q:stacked)for(int side:new int[]{SkullLayout.TOP,SkullLayout.BOTTOM})for(float fraction:new float[]{.37f,.48f,.59f,.69f,.78f})for(float seam:new float[]{-.035f,.10f,.22f,.34f,.44f}){
   float ah=H*fraction,aw=ah*artRatio;if(aw>W*.92f){aw=W*.92f;ah=aw/artRatio;}float depth=ah*seam,z=q.fit(W,H-ah+depth),tw=q.w*z,th=q.h*z,gh=th+ah-depth,y=oy+(H-gh)/2;
   float tx=ox+(W-tw)/2,ty=side==SkullLayout.TOP?y+ah-depth:y,cx=tx+q.inkCenterX*z;
   float ax=clamp(cx-aw*acx,ox,ox+W-aw),ay=side==SkullLayout.TOP?y:y+th-depth;
   SkullLayout.Rect art=new SkullLayout.Rect(ax,ay,aw,ah);consider(best,title,prior,q,art,q.words(tx,ty,z),z,side,W,H,officialArt>=0,false);
  }
  // Lateral lockups use genuine artwork proportions and never stretch the title.
  List<Block> lateral=best(candidates,W*.67f,H,true,9);
  for(Block q:lateral)for(int side:new int[]{SkullLayout.LEFT,SkullLayout.RIGHT})for(float fraction:new float[]{.73f,.86f,.98f})for(float seam:new float[]{-.035f,.10f,.22f,.34f}){
   float ah=H*fraction,aw=ah*artRatio;if(aw>W*.51f){aw=W*.51f;ah=aw/artRatio;}float depth=aw*seam,z=q.fit(W-aw+depth,H),tw=q.w*z,th=q.h*z,gw=tw+aw-depth,x=ox+(W-gw)/2;
   float tx=side==SkullLayout.LEFT?x+aw-depth:x,ty=oy+(H-th)/2,cy=ty+q.inkCenterY*z;
   float ax=side==SkullLayout.LEFT?x:x+tw-depth,ay=clamp(cy-ah*acy,oy,oy+H-ah);
   SkullLayout.Rect art=new SkullLayout.Rect(ax,ay,aw,ah);consider(best,title,prior,q,art,q.words(tx,ty,z),z,side,W,H,officialArt>=0,false);
  }
  // Intentional negative-space composition: a narrow top/bottom row leaves a
  // measured pocket next to the lettering. Find contiguous short rows on either
  // side, keep the art entirely in/near this pocket, test the real ink masks.
  for(Block q:best(candidates,W,H,false,13)){if(q.rows.length<2)continue;for(float shrink:new float[]{1f,.91f}){float z=q.fit(W,H)*shrink,tw=q.w*z,th=q.h*z,tx=ox+(W-tw)/2,ty=oy+(H-th)/2;
   SkullLayout.Word[] words=q.words(tx,ty,z);for(int start=0;start<q.rows.length;start++)for(int end=start;end<q.rows.length;end++){if(start==0&&end==q.rows.length-1)continue;float l=Float.POSITIVE_INFINITY,r=Float.NEGATIVE_INFINITY,top=q.ry[start]*z,bottom=(q.ry[end]+q.rh[end])*z;for(int i=start;i<=end;i++){l=Math.min(l,q.rx[i]*z);r=Math.max(r,(q.rx[i]+q.rw[i])*z);}
    for(int side:new int[]{SkullLayout.LEFT,SkullLayout.RIGHT}){float gap=side==SkullLayout.LEFT?l:tw-r,pTop=start==0?oy:ty+top,pBottom=end==q.rows.length-1?oy+H:ty+bottom,gH=pBottom-pTop;if(gap<W*.17f||gH<H*.21f)continue;
     for(float expand:new float[]{1.06f,1.23f,1.40f}){float aw=gap*expand,ah=aw/artRatio;if(ah>gH*expand){ah=gH*expand;aw=ah*artRatio;}if(aw<W*.16f||ah<H*.20f)continue;float centerX=tx+(side==SkullLayout.LEFT?gap*.47f:tw-gap*.47f),centerY=(pTop+pBottom)/2;float ax=clamp(centerX-aw*acx,ox,ox+W-aw),ay=clamp(centerY-ah*acy,oy,oy+H-ah);SkullLayout.Rect art=new SkullLayout.Rect(ax,ay,aw,ah);
      consider(best,title,prior,q,art,words,z,side,W,H,officialArt>=0,true);}
    }
   }}
  }
  // A version/suffix is metadata, not another headline. Form a right-hand
  // illustration+suffix sidecar where the title's usual upper-right void can
  // become meaningful, while the principal title keeps two substantial rows.
  Unit[] tokens=units(title,officialArt<0&&expressive);Unit last=tokens[tokens.length-1];
  if(officialArt<0&&expressive&&last.version&&tokens.length>=3&&ratio>=.78f&&ratio<=2.1f){
   int at=title.lastIndexOf(' ');String main=title.substring(0,at);List<Block> mainBlocks=blocks(main,true,ratio*.68f);
   for(Block q:best(mainBlocks,W*.62f,H,true,8))for(float sideFraction:new float[]{.33f,.39f,.45f,.49f})for(float overlap:new float[]{.015f,.063f,.108f}){
    float sideW=W*sideFraction,mainW=W-sideW+W*overlap,z=q.fit(mainW,H),tw=q.w*z,th=q.h*z,tx=ox+(mainW-tw)/2,ty=oy+(H-th)/2;
    float aw=Math.min(sideW*1.04f,H*.77f*artRatio),ah=aw/artRatio;
    float vSize=Math.min(z*.61f,Math.min(sideW*.91f/Math.max(.1f,last.m.w),H*.17f/Math.max(.25f,last.m.h))),vw=last.m.w*vSize,vh=last.m.h*vSize,gap=H*.009f,gHeight=ah+vh+gap;
    if(gHeight>H){ah=Math.max(1,H-vh-gap);aw=ah*artRatio;gHeight=ah+vh+gap;}
    float sideStart=ox+W-sideW,cy=oy+(H-gHeight)/2,ax=clamp(sideStart+sideW*.5f-aw*acx,ox,ox+W-aw);
    SkullLayout.Rect art=new SkullLayout.Rect(ax,cy,aw,ah);
    SkullLayout.Word[] titleWords=q.words(tx,ty,z),all=Arrays.copyOf(titleWords,titleWords.length+1);all[all.length-1]=new SkullLayout.Word(last.m.text,sideStart+(sideW-vw)/2,cy+ah+gap,vw,vh,vSize);
    // The two columns overlap only if the actual ink envelopes remain clear.
    boolean intersects=false;for(SkullLayout.Word w:titleWords)if(SkullLayout.lineInkIntersects(w,all[all.length-1])){intersects=true;break;}if(intersects)continue;
    consider(best,title,prior,q,art,all,z,SkullLayout.RIGHT,W,H,false,true);
   }
  }
  return best.layout==null?prior:best.layout;
 }
 /** Horizontal wordmark uses the same actual baseline kerning, measured art,
  * and safe seam. This keeps the original one-line guarantee. */
 static SkullLayout.Layout header(String title,boolean expressive,SkullLayout.Layout prior,float ratio,int officialArt){ratio=clamp(ratio,1.4f,16f);float W=CW-2*PAD,H=Math.min(CH-2*PAD,W/ratio),ox=PAD,oy=(CH-H)/2;
  Unit[] units=units(title,officialArt<0&&expressive);Partition partition=new Partition(new Row[]{new Row(units,0,units.length)},0,"header");Block q=new Block(partition,SkullLayout.ALIGN_LEFT,0);Candidate best=new Candidate();int id=prior.skull;
  if(id<0){float z=q.fit(W,H);return new SkullLayout.Layout(title,prior.seed,-1,SkullLayout.NONE,SkullLayout.ALIGN_LEFT,1,false,null,q.words(ox,oy+(H-q.h*z)/2,z),z,0,z);}
  Profile profile=PROFILES[id];float artRatio=aspect(id);for(float f:new float[]{.76f,.88f,.99f})for(float seam:new float[]{-.065f,.035f,.10f,.17f}){
   float ah=H*f,aw=ah*artRatio,cap=W*clamp(.34f-q.w*.012f,.18f,.34f);if(aw>cap){aw=cap;ah=aw/artRatio;}float depth=aw*seam,z=q.fit(W-aw+depth,H);float tx=ox+aw-depth,ty=oy+(H-q.h*z)/2,cy=ty+q.inkCenterY*z;
   SkullLayout.Rect art=new SkullLayout.Rect(ox,clamp(cy-ah*(float)profile.cy,oy,oy+H-ah),aw,ah);consider(best,title,prior,q,art,q.words(tx,ty,z),z,SkullLayout.LEFT,W,H,officialArt>=0,false);
  }
  if(best.layout!=null)return best.layout;float ah=H*.8f,aw=Math.min(W*.24f,ah*artRatio);ah=aw/artRatio;float gap=Math.max(7,H*.04f),z=q.fit(W-aw-gap,H);SkullLayout.Rect art=new SkullLayout.Rect(ox,oy+(H-ah)/2,aw,ah);return new SkullLayout.Layout(title,prior.seed,id,SkullLayout.LEFT,SkullLayout.ALIGN_LEFT,1,prior.mirrored,art,q.words(ox+aw+gap,oy+(H-q.h*z)/2,z),z,0,z);
 }
}
