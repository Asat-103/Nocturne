package com.pocketgrimoire.v2.nativeapp

import java.util.*
import kotlin.math.*
import com.pocketgrimoire.v2.nativeapp.SkullLayout.Rect
import com.pocketgrimoire.v2.nativeapp.SkullLayout.Word
import com.pocketgrimoire.v2.nativeapp.SkullLayout.Layout

/** Deterministic optical lockup composer. It preserves the same inherited illustration,
 * flip and canonical geometry while searching real glyph contours for each viewport. */
object OpticalLogoComposer {
    private const val CW=SkullLayout.CW;private const val CH=SkullLayout.CH;private const val PAD=SkullLayout.PAD
    private const val BINS=96;private const val LINE_GAP=.025f
    private val VERSION=Regex("(?i)[vV]?[0-9]+(?:[.][0-9]+)+(?:[a-z])?");private val NUMBER=Regex("[0-9]+")
    private val EDGE_WORD=Regex("^[^\\p{L}\\p{N}&]+|[^\\p{L}\\p{N}&.]+$")
    private val LEADING=setOf("the","a","an","of","to","for","from","with","in","on","at","by","as","and","or","&","un")
    private val DETERMINERS=setOf("all","each","every","some","any","both","either","neither")
    private val PRONOUNS=setOf("i","me","my","mine","you","your","yours","he","him","his","she","her","hers","it","its","we","us","our","ours","they","them","their","theirs","this","that","these","those","who","whom","which","whose","am","are","was","were","be","been","being","do","does","did","has","have","had","not","no","yes")
    private fun normalizedWord(value:String)=value.replace('’','\'').replace('‘','\'').replace('ʼ','\'').lowercase(Locale.ROOT).replace(EDGE_WORD,"")
    private fun initialism(raw:String,allCaps:Boolean):Boolean{val plain=raw.replace(Regex("^[^A-Za-z]+|[^A-Za-z.]+$"),"");return plain.matches(Regex("(?:[A-Z]\\.)+[A-Z]?\\.?"))||(!allCaps&&plain.matches(Regex("[A-Z]{2,5}"))&&!raw.contains("'")&&!raw.contains("’"))}
    private fun grammatical(raw:String,allCaps:Boolean):Boolean{val t=normalizedWord(raw);if(initialism(raw,allCaps))return false;if(t in PRONOUNS||t in SkullLayout.SMALL)return true;return t.matches(Regex("(?:i|you|he|she|it|we|they|that|there|here|who|what|where|when|why|how|one)'(?:m|re|s|ve|d|ll)"))||t.matches(Regex("(?:is|are|was|were|do|does|did|has|have|had|ca|can|could|would|should|will|wo|sha|shan|must|might|may|need|dare|ai)n’t"))||t.matches(Regex("(?:is|are|was|were|do|does|did|has|have|had|ca|can|could|would|should|will|wo|sha|shan|must|might|may|need|dare|ai)n\\'t"))}
    private class Unit(text:String,expressive:Boolean,multi:Boolean,hasMajor:Boolean,allCaps:Boolean,index:Int,count:Int,leadingDeterminer:Boolean){
        val m=SkullLayout.measure(text,false,false);val normalized=normalizedWord(text);val connector=multi&&hasMajor&&(leadingDeterminer||grammatical(text,allCaps));val version=multi&&hasMajor&&index==count-1&&(normalized.matches(VERSION)||normalized.matches(Regex("(?i)v[0-9]+")))
        val factor:Float;val weight=if(connector||version).24f else 1f;val contour:OpticalWordKerning.Contour;var previousAdvance=0f;var previousGapPenalty=0f
        init{var f=1f;if(expressive){if(connector){val shortGrammar=normalized in PRONOUNS||normalized.contains("'");f=when{leadingDeterminer->.74f;normalized=="&"->.73f;shortGrammar->.55f;index==0->.63f;else->.58f}}else if(version)f=.60f else if(normalized.matches(NUMBER))f=if(multi)1.14f else 1f};factor=f;contour=OpticalWordKerning.Contour(m,factor)}
    }
    private fun units(title:String,expressive:Boolean):Array<Unit>{val ts=title.split(' ');val allCaps=title==title.uppercase(Locale.ROOT);var major=ts.any{!grammatical(it,allCaps)};if(ts.size>1&&ts.all{it=="&"||it.matches(Regex("[A-Z]\\.?"))})major=false
        val u=Array(ts.size){i->val determiner=i==0&&ts.size>1&&normalizedWord(ts[0]) in DETERMINERS&&!initialism(ts[0],allCaps)&&!grammatical(ts[1],allCaps);Unit(ts[i],expressive,ts.size>1,major,allCaps,i,ts.size,determiner)}
        for(i in 1 until u.size){u[i].previousAdvance=OpticalWordKerning.advance(u[i-1].contour,u[i].contour);if(u[i-1].weight>.5f&&u[i].weight>.5f)u[i].previousGapPenalty=min(2.6f,max(0f,OpticalWordKerning.residualGap(u[i-1].contour,u[i].contour,u[i].previousAdvance)-.42f)*5f)};return u
    }
    private class Row(all:Array<Unit>,start:Int,end:Int){
        val units=all.copyOfRange(start,end);val x=FloatArray(units.size);val y=FloatArray(units.size);val w:Float;val h:Float;val primary:Int;val primarySize:Float;val inkArea:Float;val gapPenalty:Float
        init{var top=Float.POSITIVE_INFINITY;var bottom=Float.NEGATIVE_INFINITY;var extent=0f;var weighted=0f;var area=0f;var gaps=0f;var main=0
            for(i in units.indices){val u=units[i];y[i]=-u.m.top*u.factor;if(i>0){gaps+=u.previousGapPenalty;x[i]=x[i-1]+u.previousAdvance;for(j in i-2 downTo 0){if(x[j]+units[j].contour.width+.1f<=x[i])continue;x[i]=max(x[i],x[j]+OpticalWordKerning.clearance(units[j].contour,u.contour))}};extent=max(extent,x[i]+u.m.w*u.factor);top=min(top,y[i]);bottom=max(bottom,y[i]+u.m.h*u.factor);if(u.weight>.5f){main++;weighted+=u.factor};for(sp in u.m.ink)area+=(sp.r-sp.l)*(sp.b-sp.t)*u.factor*u.factor}
            for(i in y.indices)y[i]-=top;w=max(.1f,extent);h=max(.24f,bottom-top);primary=main;primarySize=if(main==0).65f else weighted/main;inkArea=area;gapPenalty=gaps
        }
    }
    private class Partition(val rows:Array<Row>,val penalty:Float,val key:String){fun approximate(aspect:Float):Float{var maxW=0f;var h=0f;var weighted=0f;var weight=0f;for(row in rows){maxW=max(maxW,row.w);h+=row.h;if(row.primary>0){weighted+=row.primarySize*row.primary;weight+=row.primary}};h+=.025f*(rows.size-1);val s=min(aspect/max(.1f,maxW),1f/max(.1f,h));return s*(weighted/max(1f,weight))*(1-min(.38f,penalty*.065f))}}
    private class Partitions(val units:Array<Unit>){val rowCache=HashMap<Long,Row>();val all=LinkedHashMap<String,Partition>()
        init{val n=units.size;add(intArrayOf());if(n<=8){for(a in 1 until n){add(intArrayOf(a));for(b in a+1 until n){add(intArrayOf(a,b));if(n<=6)for(d in b+1 until n)add(intArrayOf(a,b,d))}}}else for(rows in 2..min(n,5)){val cuts=IntArray(rows-1){(it+1)*n/rows};add(cuts);if(n<=22)for(j in cuts.indices)for(step in intArrayOf(-1,1)){val next=cuts.clone();next[j]+=step;add(next)}}}
        fun row(a:Int,b:Int):Row{val k=(a.toLong() shl 32) or (b.toLong() and 0xffffffffL);return rowCache.getOrPut(k){Row(units,a,b)}}
        fun add(cut:IntArray){var prev=0;for(c in cut){if(c<=prev||c>=units.size)return;prev=c};val key=Arrays.toString(cut);if(all.containsKey(key))return;var at=0;var penalty=0f;val rows=Array(cut.size+1){i->val end=if(i<cut.size)cut[i] else units.size;val r=row(at,end);penalty+=r.gapPenalty;val first=units[at];val last=units[end-1];if(r.primary==0)penalty+=2.5f+(if(r.units.size==1)1.15f else 0f);if(i<cut.size&&last.connector)penalty+=if(last.normalized in LEADING).85f else .70f;if(i>0&&first.version)penalty+=.70f;if(i<cut.size&&last.m.text.matches(Regex(".*[:;—–]$")))penalty-=.16f;at=end;r};penalty+=max(0,rows.size-2)*.13f;all[key]=Partition(rows,max(0f,penalty),key)}
        fun select(ratio:Float):List<Partition>{val chosen=LinkedHashMap<String,Partition>();for(a in floatArrayOf(ratio,ratio*1.75f,ratio*.66f,ratio*2.35f)){val ranked=ArrayList(all.values);ranked.sortWith{ x,y->java.lang.Float.compare(y.approximate(a),x.approximate(a))};for(i in 0 until min(4,ranked.size))chosen[ranked[i].key]=ranked[i]};chosen["[]"]=all["[]"]!!;return ArrayList(chosen.values)}
    }
    private class Block(val partition:Partition,val align:Int,equalize:Float){
        val rows=partition.rows;val scales=FloatArray(rows.size);val rx=FloatArray(rows.size);val ry=FloatArray(rows.size);val rw=FloatArray(rows.size);val rh=FloatArray(rows.size)
        val w:Float;val h:Float;val primaryMean:Float;val hierarchy:Float;val inkCenterX:Float;val inkCenterY:Float;val inkArea:Float;val relative:Array<Word>
        init{val n=rows.size;var average=0f;for(r in rows)average+=Math.log(max(.1f,r.w).toDouble()).toFloat();average=Math.exp((average/n).toDouble()).toFloat();var width=0f;var weighted=0f;var weight=0f;var mn=10f;var mx=0f
            for(i in 0 until n){val r=rows[i];var s=Math.pow((average/max(.1f,r.w)).toDouble(),equalize.toDouble()).toFloat();s=clamp(s,.70f,1.46f);if(r.primary==0)s=min(.92f,s);scales[i]=s;rw[i]=r.w*s;rh[i]=r.h*s;width=max(width,rw[i]);if(r.primary>0){weighted+=r.primarySize*s*r.primary;weight+=r.primary;mn=min(mn,s);mx=max(mx,s)}}
            w=width;primaryMean=weighted/max(1f,weight);hierarchy=min(.42f,max(0f,mx-mn));for(i in 0 until n)rx[i]=when(align){SkullLayout.ALIGN_LEFT->0f;SkullLayout.ALIGN_RIGHT->w-rw[i];else->(w-rw[i])/2}
            val top=Array(n){FloatArray(BINS)};val bottom=Array(n){FloatArray(BINS)};val cell=w/BINS
            for(i in 0 until n){Arrays.fill(top[i],Float.POSITIVE_INFINITY);Arrays.fill(bottom[i],Float.NEGATIVE_INFINITY);val r=rows[i];val s=scales[i];for(j in r.units.indices){val u=r.units[j];val uf=u.factor*s;val wx=rx[i]+r.x[j]*s;val wy=r.y[j]*s;for(sp in u.m.ink){val from=max(0,min(BINS-1,floor((wx+sp.l*uf-.008f)/cell).toInt()));val to=max(0,min(BINS-1,floor((wx+sp.r*uf+.008f)/cell).toInt()));val t=wy+sp.t*uf;val b=wy+sp.b*uf;for(x in from..to){top[i][x]=min(top[i][x],t);bottom[i][x]=max(bottom[i][x],b)}}}}
            var height=rh[0];for(i in 1 until n){var y=ry[i-1]+rh[i-1]*.52f;for(j in 0 until i)for(k in 0 until BINS)if(bottom[j][k].isFinite()&&top[i][k].isFinite())y=max(y,ry[j]+bottom[j][k]-top[i][k]+LINE_GAP);ry[i]=y;height=max(height,y+rh[i])};h=height
            val result=ArrayList<Word>();var area=0.0;var cx=0.0;var cy=0.0
            for(i in 0 until n){val r=rows[i];val s=scales[i];for(j in r.units.indices){val u=r.units[j];val uf=u.factor*s;val wx=rx[i]+r.x[j]*s;val wy=ry[i]+r.y[j]*s;result.add(Word(u.m.text,wx,wy,u.m.w*uf,u.m.h*uf,uf));for(sp in u.m.ink){val a=((sp.r-sp.l)*(sp.b-sp.t)*uf*uf).toDouble();area+=a;cx+=a*(wx+(sp.l+sp.r)*.5f*uf);cy+=a*(wy+(sp.t+sp.b)*.5f*uf)}}}
            relative=result.toTypedArray();inkArea=area.toFloat();inkCenterX=(cx/max(.01,area)).toFloat();inkCenterY=(cy/max(.01,area)).toFloat()
        }
        fun fit(W:Float,H:Float)=max(.001f,min(W/w,H/h))
        fun bare(W:Float,H:Float):Float{val z=fit(W,H);val fill=min(w*z/W,h*z/H);return z*primaryMean*(1-.045f*min(8f,partition.penalty))*(.87f+.13f*fill)}
        fun words(x:Float,y:Float,s:Float)=Array(relative.size){val v=relative[it];Word(v.text,x+v.x*s,y+v.y*s,v.w*s,v.h*s,v.size*s)}
    }
    private fun blocks(title:String,expressive:Boolean,ratio:Float):List<Block>{val p=Partitions(units(title,expressive));val out=ArrayList<Block>();for(partition in p.select(ratio))for(weight in floatArrayOf(0f,.82f)){out.add(Block(partition,SkullLayout.ALIGN_CENTER,weight));if(partition.rows.size>1&&weight>0){out.add(Block(partition,SkullLayout.ALIGN_LEFT,weight));out.add(Block(partition,SkullLayout.ALIGN_RIGHT,weight))}};return out}
    private fun best(input:List<Block>,W:Float,H:Float,centered:Boolean,limit:Int):List<Block>{val all=ArrayList<Block>();for(b in input)if((b.align==SkullLayout.ALIGN_CENTER)==centered)all.add(b);all.sortWith{a,b->java.lang.Float.compare(b.bare(W,H),a.bare(W,H))};return if(all.size<=limit)all else ArrayList(all.subList(0,limit))}
    private fun clamp(value:Float,lo:Float,hi:Float)=max(lo,min(hi,value))
    private fun aspect(id:Int):Float{val r=SkullLayoutData.TRIM[id];return(r[2]-r[0])/(r[3]-r[1]).toFloat()}
    private fun bounds(words:Array<Word>):FloatArray{var l=Float.POSITIVE_INFINITY;var t=l;var r=Float.NEGATIVE_INFINITY;var b=r;for(v in words){l=min(l,v.x);t=min(t,v.y);r=max(r,v.x+v.w);b=max(b,v.y+v.h)};return floatArrayOf(l,t,r,b)}
    private class Profile(id:Int){
        companion object{const val G=SkullArtProfiles.GRID
            private fun prefix(sat:Array<DoubleArray>,rawX:Double,rawY:Double):Double{val x=max(0.0,min(G.toDouble(),rawX));val y=max(0.0,min(G.toDouble(),rawY));val x0=min(G-1,x.toInt());val y0=min(G-1,y.toInt());val fx=x-x0;val fy=y-y0;return(sat[y0][x0]*(1-fx)+sat[y0][x0+1]*fx)*(1-fy)+(sat[y0+1][x0]*(1-fx)+sat[y0+1][x0+1]*fx)*fy}
            fun integral(sat:Array<DoubleArray>,l:Double,t:Double,r:Double,b:Double):Double{if(r<=l||b<=t)return 0.0;return max(0.0,prefix(sat,r*G,b*G)-prefix(sat,l*G,b*G)-prefix(sat,r*G,t*G)+prefix(sat,l*G,t*G))}}
        val alpha=Array(G+1){DoubleArray(G+1)};val neutral=Array(G+1){DoubleArray(G+1)};val cellsA=FloatArray(G*G);val cellsN=FloatArray(G*G);val mass:Double;val bone:Double;val decor:Double;val cx:Double;val cy:Double
        init{val src=SkullArtProfiles.ROWS[id];var xMass=0.0;var yMass=0.0;for(y in 0 until G)for(x in 0 until G){val i=y*G+x;val a=(src[i].toInt() and 255)/255.0;val n=min(a,(src[G*G+i].toInt() and 255)/255.0);cellsA[i]=a.toFloat();cellsN[i]=n.toFloat();alpha[y+1][x+1]=a+alpha[y][x+1]+alpha[y+1][x]-alpha[y][x];neutral[y+1][x+1]=n+neutral[y][x+1]+neutral[y+1][x]-neutral[y][x];xMass+=a*(x+.5)/G;yMass+=a*(y+.5)/G};mass=alpha[G][G];bone=neutral[G][G];decor=mass-bone;cx=xMass/mass;cy=yMass/mass}
        fun alpha(l:Double,t:Double,r:Double,b:Double)=integral(alpha,l,t,r,b);fun neutral(l:Double,t:Double,r:Double,b:Double)=integral(neutral,l,t,r,b)
    }
    private val PROFILES=Array(12){Profile(it)}
    class Safety(@JvmField val alpha:Double,@JvmField val bone:Double,@JvmField val decor:Double,@JvmField val core:Double,@JvmField val wordCoverage:Double,@JvmField val valid:Boolean)
    @JvmStatic fun safety(v:Layout)=safety(v.skull,v.mirrored,v.art,v.words)
    @JvmStatic fun safety(id:Int,mirrored:Boolean,art:Rect?,words:Array<Word>):Safety{if(art==null||id<0)return Safety(0.0,0.0,0.0,0.0,0.0,true);val p=PROFILES[id];var alpha=0.0;var bone=0.0;var core=0.0;var maxWord=0.0
        for(word in words){if(word.x>=art.right()||word.y>=art.bottom()||word.x+word.w<=art.x||word.y+word.h<=art.y)continue;val m=SkullLayout.measure(word.text,false,false);var wordAlpha=0.0;var wordArea=0.0
            for(span in m.ink){wordArea+=(span.r-span.l)*(span.b-span.t)*word.size*word.size;var l=((word.x+span.l*word.size-art.x)/art.w).toDouble();var r=((word.x+span.r*word.size-art.x)/art.w).toDouble();var t=((word.y+span.t*word.size-art.y)/art.h).toDouble();var b=((word.y+span.b*word.size-art.y)/art.h).toDouble();if(mirrored){val z=l;l=1-r;r=1-z};l=max(0.0,l);r=min(1.0,r);t=max(0.0,t);b=min(1.0,b);if(r<=l||b<=t)continue;val a=p.alpha(l,t,r,b);alpha+=a;wordAlpha+=a;bone+=p.neutral(l,t,r,b);core+=p.neutral(max(.20,l),max(.16,t),min(.80,r),min(.84,b))};maxWord=max(maxWord,wordAlpha*art.w*art.h/(Profile.G*Profile.G*max(1.0,wordArea)))}
        val a=alpha/max(1.0,p.mass);val n=bone/max(1.0,p.bone);val d=(alpha-bone)/max(1.0,p.decor);val c=core/max(1.0,p.bone);return Safety(a,n,max(0.0,d),c,maxWord,n<=.032&&d<=.21&&c<=.0075&&a<=.091&&maxWord<=.115)
    }
    private fun proximity(id:Int,mirrored:Boolean,art:Rect,words:Array<Word>):DoubleArray{val profile=PROFILES[id];val N=Profile.G;val close=BitSet(N*N);val wide=BitSet(N*N);val edge=min(art.w,art.h);val near=.10f*edge;val far=.20f*edge
        for(word in words){if(word.x>=art.right()+far||word.y>=art.bottom()+far||word.x+word.w<=art.x-far||word.y+word.h<=art.y-far)continue;val metric=SkullLayout.measure(word.text,false,false);for(span in metric.ink){val left=word.x+span.l*word.size;val right=word.x+span.r*word.size;val top=word.y+span.t*word.size;val bottom=word.y+span.b*word.size;mark(close,N,mirrored,art,left-near,top-near,right+near,bottom+near);mark(wide,N,mirrored,art,left-far,top-far,right+far,bottom+far)}}
        var alpha=0.0;var bone=0.0;var i=close.nextSetBit(0);while(i>=0){alpha+=profile.cellsA[i];i=close.nextSetBit(i+1)};i=wide.nextSetBit(0);while(i>=0){bone+=profile.cellsN[i];i=wide.nextSetBit(i+1)};return doubleArrayOf(alpha/max(1.0,profile.mass),bone/max(1.0,profile.bone))}
    private fun mark(target:BitSet,N:Int,mirrored:Boolean,art:Rect,l:Float,t:Float,r:Float,b:Float){var a=(l-art.x)/art.w;var z=(r-art.x)/art.w;val y=(t-art.y)/art.h;val bot=(b-art.y)/art.h;if(mirrored){val v=a;a=1-z;z=1-v};if(a>=1||z<=0||y>=1||bot<=0)return;val x0=max(0,ceil(a*N-.5f).toInt());val x1=min(N-1,floor(z*N-.5f).toInt());val y0=max(0,ceil(y*N-.5f).toInt());val y1=min(N-1,floor(bot*N-.5f).toInt());if(x1<x0||y1<y0)return;for(row in y0..y1)target.set(row*N+x0,row*N+x1+1)}
    @JvmStatic fun canonicalOfficial(ratio:Float):Boolean{val b=max(8,min(110,Math.round(ratio*20)));return b in 16..27}
    private class Candidate{var layout:Layout?=null;var score=-1e20}
    private fun principalMean(words:Array<Word>):Double{var sum=0.0;var count=0;for(i in words.indices){val w=words[i];val n=w.text.lowercase(Locale.ROOT).replace(EDGE_WORD,"");if(words.size>1&&(n in SkullLayout.SMALL||(i==words.size-1&&(n.matches(VERSION)||n.matches(Regex("(?i)v[0-9]+"))))))continue;sum+=w.size;count++};if(count==0){for(w in words)sum+=w.size;count=words.size};return sum/max(1,count)}
    private fun closeness(art:Rect?,words:Array<Word>):Double{if(art==null)return 0.0;var least=Float.MAX_VALUE;for(a in words){val dx=max(0f,max(a.x-art.right(),art.x-a.x-a.w));val dy=max(0f,max(a.y-art.bottom(),art.y-a.y-a.h));least=min(least,Math.hypot(dx.toDouble(),dy.toDouble()).toFloat())};return (least/max(1f,min(art.w,art.h))).toDouble()}
    private fun consider(best:Candidate,title:String,prior:Layout,block:Block,art:Rect?,words:Array<Word>,em:Float,side:Int,W:Float,H:Float,official:Boolean,pocket:Boolean){
        val text=bounds(words);val x=if(art==null)text[0] else min(text[0],art.x);val y=if(art==null)text[1] else min(text[1],art.y);val r=if(art==null)text[2] else max(text[2],art.right());val b=if(art==null)text[3] else max(text[3],art.bottom());if(x<0||y<0||r>CW+.01f||b>CH+.01f)return
        val fullW=(r-x+16).toDouble();val fullH=(b-y+16).toDouble();val scale=min(W/fullW,H/fullH);val ww=fullW*scale/W;val hh=fullH*scale/H;val textW=(text[2]-text[0])*scale/W;val textH=(text[3]-text[1])*scale/H
        val primary=em*block.primaryMean*scale/min(W,H);val ink=block.inkArea*em*em*scale*scale/(W*H)
        var score=4.7*min(1.30,primary/.36)+1.42*min(1.0,textW/.87)+.60*min(1.0,textH/.68)+1.8*sqrt(min(1.0,ink/.35))+3.35*min(ww,hh)+.32*(ww+hh)-block.partition.penalty*.38+block.hierarchy*.23
        if(art!=null){val profile=PROFILES[prior.skull];val area=art.w*art.h*profile.mass/(Profile.G*Profile.G)*scale*scale/(W*H);val artH=art.h*scale/H;val artW=art.w*scale/W
            if(area<(if(pocket).046 else .055)||artH<.21||artW<.13)return
            score+=5.15*min(1.18,area/.151)+.62*min(1.0,artH/.52)+.47*min(1.0,artW/.52)
            val priorScale=min(W/prior.frame.w,H/prior.frame.h).toDouble();val oldArt=prior.art;val priorArea=if(oldArt==null)0.0 else oldArt.w*oldArt.h*profile.mass/(Profile.G*Profile.G)*priorScale*priorScale/(W*H);val squareish=W/H>=.76f&&W/H<=1.45f
            var floor=max(if(squareish).083 else .055,min(.19,priorArea*(if(squareish).93 else .85)));if(pocket)floor*=.92;score-=5.3*max(0.0,floor-area)/max(.05,floor)
            if(squareish){val old=bounds(prior.words);val oldWidth=(old[2]-old[0])*priorScale/W;score-=4.65*max(0.0,oldWidth*.96-textW);val oldPrincipal=principalMean(prior.words)*priorScale/min(W,H);val guard=oldPrincipal*.91;score-=12.0*max(0.0,guard-primary)/max(.08,guard);if(primary<oldPrincipal*.80)score-=1.1*(oldPrincipal*.80-primary)/max(.08,oldPrincipal*.80)}
            score-=2.15*max(0.0,area-.29);val contact=closeness(art,words);if(contact>.08)score-=min(1.7,(contact-.08)*4);if(pocket)score+=.44
            val tm=block.inkArea*em*em*.45;val am=art.w*art.h*profile.mass/(Profile.G*Profile.G);val tcx=(text[0]+block.inkCenterX*em).toDouble();val tcy=(text[1]+block.inkCenterY*em).toDouble();val acx=art.x+art.w*(if(prior.mirrored)1-profile.cx else profile.cx);val acy=art.y+art.h*profile.cy
            val cx=(tm*tcx+am*acx)/(tm+am);val cy=(tm*tcy+am*acy)/(tm+am);score-=3.9*max(0.0,abs(cx-(x+r)/2)/fullW-.035)+6.2*max(0.0,abs(cy-(y+b)/2)/fullH-.035)
            if(score<best.score-2.7)return;val hit=safety(prior.skull,prior.mirrored,art,words);if(!hit.valid)return
            val proximity=proximity(prior.skull,prior.mirrored,art,words);score+=.95*min(1.0,proximity[0]/.14)+.62*min(1.0,proximity[1]/.18);score-=1.30*max(0.0,.046-proximity[0])/.046+.82*max(0.0,.065-proximity[1])/.065
            score+=.52*min(1.0,hit.decor/.07)+.23*min(1.0,hit.alpha/.035)-hit.bone*12-hit.core*29-.65*min(1.0,hit.wordCoverage/.115)
            if(hit.alpha>.001){val shifted=Rect(art.x+2.2f,art.y+2.2f,art.w,art.h);if(!safety(prior.skull,prior.mirrored,shifted,words).valid)return}
        }
        score-=.14*max(0,block.rows.size-3);if(side==prior.side)score+=.06
        if(score>best.score){best.score=score;best.layout=Layout(title,prior.seed,if(art==null)-1 else prior.skull,if(art==null)SkullLayout.NONE else side,block.align,block.rows.size,prior.mirrored,art,words,em,if(art==null)0f else safety(prior.skull,prior.mirrored,art,words).decor.toFloat(),score)}
    }
    @JvmStatic fun compose(title:String,expressive:Boolean,prior:Layout,rawRatio:Float,officialArt:Int):Layout{
        if(officialArt>=0&&canonicalOfficial(rawRatio))return prior
        val ratio=clamp(rawRatio,.4f,5.5f);val W=min(CW-2*PAD,(CH-2*PAD)*ratio);val H=W/ratio;val ox=(CW-W)/2;val oy=(CH-H)/2
        val candidates=blocks(title,officialArt<0&&expressive,ratio);val best=Candidate()
        if(prior.skull<0){for(q in best(candidates,W,H,true,12)){val z=q.fit(W,H);consider(best,title,prior,q,null,q.words(ox+(W-q.w*z)/2,oy+(H-q.h*z)/2,z),z,SkullLayout.NONE,W,H,false,false)};return best.layout?:prior}
        val id=prior.skull;val profile=PROFILES[id];val artRatio=aspect(id);val acx=(if(prior.mirrored)1-profile.cx else profile.cx).toFloat();val acy=profile.cy.toFloat()
        // Stacked lockup uses measured outline contact, not an arbitrary blank separator.
        val stacked=best(candidates,W,H*.58f,true,9)
        for(q in stacked)for(side in intArrayOf(SkullLayout.TOP,SkullLayout.BOTTOM))for(fraction in floatArrayOf(.37f,.48f,.59f,.69f,.78f))for(seam in floatArrayOf(-.035f,.10f,.22f,.34f,.44f)){
            var ah=H*fraction;var aw=ah*artRatio;if(aw>W*.92f){aw=W*.92f;ah=aw/artRatio};val depth=ah*seam;val z=q.fit(W,H-ah+depth);val tw=q.w*z;val th=q.h*z;val gh=th+ah-depth;val y=oy+(H-gh)/2
            val tx=ox+(W-tw)/2;val ty=if(side==SkullLayout.TOP)y+ah-depth else y;val cx=tx+q.inkCenterX*z;val ax=clamp(cx-aw*acx,ox,ox+W-aw);val ay=if(side==SkullLayout.TOP)y else y+th-depth
            val art=Rect(ax,ay,aw,ah);consider(best,title,prior,q,art,q.words(tx,ty,z),z,side,W,H,officialArt>=0,false)
        }
        val lateral=best(candidates,W*.67f,H,true,9)
        for(q in lateral)for(side in intArrayOf(SkullLayout.LEFT,SkullLayout.RIGHT))for(fraction in floatArrayOf(.73f,.86f,.98f))for(seam in floatArrayOf(-.035f,.10f,.22f,.34f)){
            var ah=H*fraction;var aw=ah*artRatio;if(aw>W*.51f){aw=W*.51f;ah=aw/artRatio};val depth=aw*seam;val z=q.fit(W-aw+depth,H);val tw=q.w*z;val th=q.h*z;val gw=tw+aw-depth;val x=ox+(W-gw)/2;val tx=if(side==SkullLayout.LEFT)x+aw-depth else x;val ty=oy+(H-th)/2;val cy=ty+q.inkCenterY*z;val ax=if(side==SkullLayout.LEFT)x else x+tw-depth;val ay=clamp(cy-ah*acy,oy,oy+H-ah)
            val art=Rect(ax,ay,aw,ah);consider(best,title,prior,q,art,q.words(tx,ty,z),z,side,W,H,officialArt>=0,false)
        }
        // Place actual art into measured negative-space pockets on unequal length rows.
        for(q in best(candidates,W,H,false,13)){if(q.rows.size<2)continue;for(shrink in floatArrayOf(1f,.91f)){val z=q.fit(W,H)*shrink;val tw=q.w*z;val th=q.h*z;val tx=ox+(W-tw)/2;val ty=oy+(H-th)/2;val words=q.words(tx,ty,z)
            for(start in q.rows.indices)for(end in start until q.rows.size){if(start==0&&end==q.rows.size-1)continue;var l=Float.POSITIVE_INFINITY;var r=Float.NEGATIVE_INFINITY;val top=q.ry[start]*z;val bottom=(q.ry[end]+q.rh[end])*z;for(i in start..end){l=min(l,q.rx[i]*z);r=max(r,(q.rx[i]+q.rw[i])*z)}
                for(side in intArrayOf(SkullLayout.LEFT,SkullLayout.RIGHT)){val gap=if(side==SkullLayout.LEFT)l else tw-r;val pTop=if(start==0)oy else ty+top;val pBottom=if(end==q.rows.size-1)oy+H else ty+bottom;val gH=pBottom-pTop;if(gap<W*.17f||gH<H*.21f)continue
                    for(expand in floatArrayOf(1.06f,1.23f,1.40f)){var aw=gap*expand;var ah=aw/artRatio;if(ah>gH*expand){ah=gH*expand;aw=ah*artRatio};if(aw<W*.16f||ah<H*.20f)continue;val centerX=tx+(if(side==SkullLayout.LEFT)gap*.47f else tw-gap*.47f);val centerY=(pTop+pBottom)/2;val ax=clamp(centerX-aw*acx,ox,ox+W-aw);val ay=clamp(centerY-ah*acy,oy,oy+H-ah);val art=Rect(ax,ay,aw,ah);consider(best,title,prior,q,art,words,z,side,W,H,officialArt>=0,true)}
                }
            }
        }}
        // Version suffix is subordinate metadata, never another oversized headline.
        val tokens=units(title,officialArt<0&&expressive);val last=tokens.last();if(officialArt<0&&expressive&&last.version&&tokens.size>=3&&ratio>=.78f&&ratio<=2.1f){val at=title.lastIndexOf(' ');val main=title.substring(0,at);val mainBlocks=blocks(main,true,ratio*.68f)
            for(q in best(mainBlocks,W*.62f,H,true,8))for(sideFraction in floatArrayOf(.33f,.39f,.45f,.49f))for(overlap in floatArrayOf(.015f,.063f,.108f)){
                val sideW=W*sideFraction;val mainW=W-sideW+W*overlap;val z=q.fit(mainW,H);val tw=q.w*z;val th=q.h*z;val tx=ox+(mainW-tw)/2;val ty=oy+(H-th)/2;var aw=min(sideW*1.04f,H*.77f*artRatio);var ah=aw/artRatio
                val vSize=min(z*.61f,min(sideW*.91f/max(.1f,last.m.w),H*.17f/max(.25f,last.m.h)));val vw=last.m.w*vSize;val vh=last.m.h*vSize;val gap=H*.009f;var gHeight=ah+vh+gap;if(gHeight>H){ah=max(1f,H-vh-gap);aw=ah*artRatio;gHeight=ah+vh+gap};val sideStart=ox+W-sideW;val cy=oy+(H-gHeight)/2;val ax=clamp(sideStart+sideW*.5f-aw*acx,ox,ox+W-aw);val art=Rect(ax,cy,aw,ah)
                val titleWords=q.words(tx,ty,z);val suffix=Word(last.m.text,sideStart+(sideW-vw)/2,cy+ah+gap,vw,vh,vSize);val all=titleWords+suffix;if(titleWords.any{SkullLayout.lineInkIntersects(it,suffix)})continue;consider(best,title,prior,q,art,all,z,SkullLayout.RIGHT,W,H,false,true)
            }
        };return best.layout?:prior
    }
    @JvmStatic fun header(title:String,expressive:Boolean,prior:Layout,rawRatio:Float,officialArt:Int):Layout{
        val ratio=clamp(rawRatio,1.4f,16f);val W=CW-2*PAD;val H=min(CH-2*PAD,W/ratio);val ox=PAD;val oy=(CH-H)/2;val units=units(title,officialArt<0&&expressive);val partition=Partition(arrayOf(Row(units,0,units.size)),0f,"header");val q=Block(partition,SkullLayout.ALIGN_LEFT,0f);val best=Candidate();val id=prior.skull
        if(id<0){val z=q.fit(W,H);return Layout(title,prior.seed,-1,SkullLayout.NONE,SkullLayout.ALIGN_LEFT,1,false,null,q.words(ox,oy+(H-q.h*z)/2,z),z,0f,z.toDouble())}
        val profile=PROFILES[id];val artRatio=aspect(id);for(f in floatArrayOf(.76f,.88f,.99f))for(seam in floatArrayOf(-.065f,.035f,.10f,.17f)){
            var ah=H*f;var aw=ah*artRatio;val cap=W*clamp(.34f-q.w*.012f,.18f,.34f);if(aw>cap){aw=cap;ah=aw/artRatio};val depth=aw*seam;val z=q.fit(W-aw+depth,H);val tx=ox+aw-depth;val ty=oy+(H-q.h*z)/2;val cy=ty+q.inkCenterY*z;val art=Rect(ox,clamp(cy-ah*profile.cy.toFloat(),oy,oy+H-ah),aw,ah);consider(best,title,prior,q,art,q.words(tx,ty,z),z,SkullLayout.LEFT,W,H,officialArt>=0,false)
        }
        best.layout?.let{return it};var ah=H*.8f;val aw=min(W*.24f,ah*artRatio);ah=aw/artRatio;val gap=max(7f,H*.04f);val z=q.fit(W-aw-gap,H);val art=Rect(ox,oy+(H-ah)/2,aw,ah);return Layout(title,prior.seed,id,SkullLayout.LEFT,SkullLayout.ALIGN_LEFT,1,prior.mirrored,art,q.words(ox+aw+gap,oy+(H-q.h*z)/2,z),z,0f,z.toDouble())
    }
}
