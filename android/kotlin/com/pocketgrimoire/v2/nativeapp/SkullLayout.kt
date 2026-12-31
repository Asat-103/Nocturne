package com.pocketgrimoire.v2.nativeapp

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.Normalizer
import java.util.*
import kotlin.math.*

/** Pure canonical geometry and measured-glyph composition. No Android graphics, clocks, or RNG. */
object SkullLayout {
    const val CW=1000f; const val CH=670f; const val PAD=25f; const val GAP=.035f; const val ROW_GAP=.021f
    const val NONE=-1; const val TOP=0; const val BOTTOM=1; const val LEFT=2; const val RIGHT=3
    const val ALIGN_LEFT=0; const val ALIGN_CENTER=1; const val ALIGN_RIGHT=2
    @JvmField val SIDE_NAMES=arrayOf("top","bottom","left","right")
    @JvmField val SMALL=setOf("of","for","un","the","and","can","a","an","to","is","if","in","with","on","at","by","or","as","from","&","but")

    class Rect(@JvmField val x:Float,@JvmField val y:Float,@JvmField val w:Float,@JvmField val h:Float){fun right()=x+w;fun bottom()=y+h}
    class Word(@JvmField val text:String,@JvmField val x:Float,@JvmField val y:Float,@JvmField val w:Float,@JvmField val h:Float,@JvmField val size:Float)
    class Layout(@JvmField val name:String,@JvmField val seed:Long,@JvmField val skull:Int,@JvmField val side:Int,@JvmField val align:Int,@JvmField val lineCount:Int,@JvmField val mirrored:Boolean,@JvmField val art:Rect?,@JvmField val words:Array<Word>,@JvmField val size:Float,@JvmField val decorationOverlap:Float,@JvmField val score:Double){
        @JvmField val frame:Rect
        init {
            var x=art?.x?:CW;var y=art?.y?:CH;var r=art?.right()?:0f;var b=art?.bottom()?:0f
            for(v in words){x=min(x,v.x);y=min(y,v.y);r=max(r,v.x+v.w);b=max(b,v.y+v.h)}
            val margin=8f;frame=Rect(max(0f,x-margin),max(0f,y-margin),max(1f,min(CW,r+margin)-max(0f,x-margin)),max(1f,min(CH,b+margin)-max(0f,y-margin)))
        }
        fun sideName()=if(side<0)"none" else SIDE_NAMES[side]
    }
    class Span(@JvmField val l:Float,@JvmField val r:Float,@JvmField val t:Float,@JvmField val b:Float)
    class Metric(@JvmField val text:String,@JvmField val w:Float,@JvmField val h:Float,@JvmField val f:Float,@JvmField val ink:Array<Span>,@JvmField val top:Float)
    class Block(@JvmField val lines:Array<Array<Metric>>){
        companion object {const val BINS=160;const val X_SAFE=.018f;const val Y_SAFE=ROW_GAP;@JvmField val EMPTY_T=Float.POSITIVE_INFINITY;@JvmField val EMPTY_B=Float.NEGATIVE_INFINITY}
        @JvmField val widths=FloatArray(lines.size);@JvmField val heights=FloatArray(lines.size)
        @JvmField val w:Float;@JvmField val normalH:Float
        @JvmField val offsets=Array(3){FloatArray(0)};@JvmField val fittedH=FloatArray(3)
        init{
            var mw=0f;var mh=0f
            for(i in lines.indices){var x=0f;var y=0f;for(m in lines[i]){x+=m.w*m.f;y=max(y,m.h*m.f)};x+=GAP*max(0,lines[i].size-1);widths[i]=x;heights[i]=max(.4f,y);mw=max(mw,x);mh+=heights[i]}
            w=max(mw,.1f);normalH=mh+.06f*max(0,lines.size-1)
            for(align in 0..2)opticalLeading(align)
        }
        private fun lineX(i:Int,align:Int)=when(align){ALIGN_LEFT->0f;ALIGN_RIGHT->w-widths[i];else->(w-widths[i])/2}
        private fun opticalLeading(align:Int){
            val n=lines.size;val off=FloatArray(n);offsets[align]=off;if(n==1){fittedH[align]=heights[0];return}
            val top=Array(n){FloatArray(BINS)};val bottom=Array(n){FloatArray(BINS)};val cell=w/BINS
            for(i in 0 until n){
                Arrays.fill(top[i],EMPTY_T);Arrays.fill(bottom[i],EMPTY_B);var x=lineX(i,align)
                for(m in lines[i]){for(s in m.ink){val l=x+s.l*m.f-X_SAFE;val r=x+s.r*m.f+X_SAFE;val t=s.t*m.f;val b=s.b*m.f;val x0=max(0,min(BINS-1,floor(l/cell).toInt()));val x1=max(0,min(BINS-1,floor(r/cell).toInt()));for(j in x0..x1){top[i][j]=min(top[i][j],t);bottom[i][j]=max(bottom[i][j],b)}};x+=m.w*m.f+GAP}
            }
            var h=heights[0]
            for(i in 1 until n){
                var y=off[i-1]+heights[i-1]*.58f
                for(before in 0 until i)for(x in 0 until BINS)if(bottom[before][x]!=EMPTY_B&&top[i][x]!=EMPTY_T)y=max(y,off[before]+bottom[before][x]-top[i][x]+Y_SAFE)
                off[i]=y;h=max(h,y+heights[i])
            };fittedH[align]=h
        }
        fun fit(r:Rect,align:Int)=max(.01f,min(r.w/w,r.h/fittedH[align]))
        fun place(r:Rect,align:Int,size:Float):Array<Word>{
            val out=ArrayList<Word>();val y=r.y+(r.h-fittedH[align]*size)/2;val bx=when(align){ALIGN_LEFT->r.x;ALIGN_RIGHT->r.right()-w*size;else->r.x+(r.w-w*size)/2}
            for(i in lines.indices){var x=bx+lineX(i,align)*size;val rowY=y+offsets[align][i]*size;for(m in lines[i]){val sz=size*m.f;val ww=m.w*sz;val hh=m.h*sz;out.add(Word(m.text,x,rowY,ww,hh,sz));x+=ww+GAP*size}}
            return out.toTypedArray()
        }
    }
    private fun clean(t:String?):String{val s=if(t==null)"" else Normalizer.normalize(t,Normalizer.Form.NFKC).trim{it<=' '}.replace(Regex("\\s+")," ");return if(s.isEmpty())"Custom script" else s}
    private fun seed(title:String):Long=try{val d=MessageDigest.getInstance("SHA-256").digest(title.lowercase(Locale.ROOT).toByteArray(StandardCharsets.UTF_8));var s=0L;for(i in 0..7)s=(s shl 8) or (d[i].toLong() and 255L);s}catch(e:Exception){title.lowercase(Locale.ROOT).hashCode().toLong()}
    private fun mix(value:Long):Long{var a=value;a=(a xor (a ushr 30))*0xbf58476d1ce4e5b9UL.toLong();a=(a xor (a ushr 27))*0x94d049bb133111ebUL.toLong();return a xor (a ushr 31)}
    private fun rank(s:Long,n:Int)=(mix(s+0x9e3779b97f4a7c15UL.toLong()*(n+1)) ushr 11)*1.1102230246251565e-16
    private val METRICS=HashMap<Int,IntArray>().apply{for(g in SkullLayoutData.GLYPHS)put(g[0],g)}
    private val PROFILES=HashMap<Int,IntArray>().apply{for(g in SkullGlyphProfiles.DATA)put(g[0],g)}
    private val WORD_METRICS=LinkedHashMap<String,Metric>(384,.75f,true)
    private const val METRIC_SPAN_BUDGET=48000;private var metricSpanCount=0
    @JvmStatic fun measure(word:String,expressive:Boolean,multi:Boolean):Metric{
        val k=word+'\u0000'+expressive+multi;synchronized(WORD_METRICS){WORD_METRICS[k]?.let{return it}}
        val m=measureUncached(word,expressive,multi)
        synchronized(WORD_METRICS){WORD_METRICS[k]?.let{return it};if(m.ink.size>METRIC_SPAN_BUDGET)return m
            while(WORD_METRICS.isNotEmpty()&&(WORD_METRICS.size>=384||metricSpanCount+m.ink.size>METRIC_SPAN_BUDGET)){val it=WORD_METRICS.entries.iterator();metricSpanCount-=it.next().value.ink.size;it.remove()};WORD_METRICS[k]=m;metricSpanCount+=m.ink.size}
        return m
    }
    private fun measureUncached(word:String,expressive:Boolean,multi:Boolean):Metric{
        var factor=1f;val normalized=word.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9&]"),"")
        if(expressive&&multi&&normalized in SMALL)factor=.65f else if(expressive&&normalized.matches(Regex("[0-9]+")))factor=1.22f
        var x=0;var minX=Int.MAX_VALUE;var maxX=Int.MIN_VALUE;var minY=Int.MAX_VALUE;var maxY=Int.MIN_VALUE;var known=true;val glyphs=ArrayList<IntArray>();var i=0
        while(i<word.length){val cp=word.codePointAt(i);i+=Character.charCount(cp);var g=METRICS[cp];if(g==null){known=false;val adv=if(Character.isIdeographic(cp))1100 else 680;g=intArrayOf(cp,adv,0,adv,-180,850)};glyphs.add(g);minX=min(minX,x+g[2]);maxX=max(maxX,x+g[3]);minY=min(minY,g[4]);maxY=max(maxY,g[5]);x+=g[1]}
        val em=SkullLayoutData.EM.toFloat();val w=max(.12f,(maxX-minX)/em);val h=max(.24f,(maxY-minY)/em);val ink=ArrayList<Span>()
        if(known){var cursor=0;val N=SkullGlyphProfiles.BINS;for(g in glyphs){val pro=PROFILES[g[0]];if(pro!=null&&g[3]>g[2])for(j in 0 until N){val ty=pro[1+j*2];val by=pro[2+j*2];if(ty<by)continue;val l=(cursor+g[2]+(g[3]-g[2])*j/N.toFloat()-minX)/em;val r=(cursor+g[2]+(g[3]-g[2])*(j+1)/N.toFloat()-minX)/em;ink.add(Span(l,r,max(0f,(maxY-ty)/em),min(h,(maxY-by)/em)))};cursor+=g[1]}}
        if(ink.isEmpty()||!known){ink.clear();ink.add(Span(0f,w,0f,h))};return Metric(word,w,h,factor,ink.toTypedArray(),maxY/em)
    }
    @JvmStatic fun lineInkIntersects(a:Word,b:Word):Boolean{
        if(abs(a.y-b.y)<.001f||a.x+a.w<=b.x||b.x+b.w<=a.x||a.y+a.h<=b.y||b.y+b.h<=a.y)return false
        val am=measure(a.text,false,false);val bm=measure(b.text,false,false);for(u in am.ink)for(v in bm.ink){val al=a.x+u.l*a.size;val ar=a.x+u.r*a.size;val bl=b.x+v.l*b.size;val br=b.x+v.r*b.size;if(min(ar,br)-max(al,bl)<=.001f)continue;val at=a.y+u.t*a.size;val ab=a.y+u.b*a.size;val bt=b.y+v.t*b.size;val bb=b.y+v.b*b.size;if(min(ab,bb)-max(at,bt)>.001f)return true};return false
    }
    private fun blocks(title:String,expressive:Boolean):ArrayList<Block>{val words=title.split(' ');val all=Array(words.size){measure(words[it],expressive,words.size>1)};val blocks=ArrayList<Block>();blocks.add(Block(arrayOf(all)));val n=all.size
        if(n<=10){for(a in 1 until n){blocks.add(make(all,a));for(b in a+1 until n)blocks.add(make(all,a,b))};if(n>=7)blocks.add(make(all,n/4,n/2,3*n/4))}else for(lines in 2..min(5,n)){val cuts=IntArray(lines-1){(it+1)*n/lines};blocks.add(make(all,*cuts))};return blocks
    }
    private fun make(all:Array<Metric>,vararg cuts:Int):Block{var at=0;return Block(Array(cuts.size+1){j->val end=if(j<cuts.size)cuts[j] else all.size;all.copyOfRange(at,end).also{at=end}})}
    private fun aspect(id:Int):Float{val t=SkullLayoutData.TRIM[id];return (t[2]-t[0])/(t[3]-t[1]).toFloat()}
    private val FRACTIONS=floatArrayOf(.28f,.34f,.40f,.46f,.52f);private val EXPANDED=floatArrayOf(.48f,.54f,.60f,.66f,.72f)
    private val ALPHA_FILL=floatArrayOf(.46709f,.52250f,.30898f,.43898f,.46824f,.54492f,.41014f,.53638f,.26367f,.45147f,.39707f,.48297f)
    @JvmStatic fun occupiedShare(l:Layout)=l.art?.let{it.w*it.h*ALPHA_FILL[l.skull]/max(1f,l.frame.w*l.frame.h)}?:0f
    private val SEAMS=floatArrayOf(.12f,.19f,.26f,.30f,.065f,0f,-.018f)
    class Contact(@JvmField val core:Float,@JvmField val decor:Float,@JvmField val valid:Boolean)
    class Joined(@JvmField val art:Rect,@JvmField val words:Array<Word>,@JvmField val size:Float,@JvmField val depth:Float,@JvmField val width:Float,@JvmField val height:Float)
    private fun extent(words:Array<Word>):FloatArray{var x=Float.POSITIVE_INFINITY;var y=x;var r=Float.NEGATIVE_INFINITY;var b=r;for(w in words){x=min(x,w.x);y=min(y,w.y);r=max(r,w.x+w.w);b=max(b,w.y+w.h)};return floatArrayOf(x,y,r,b)}
    private fun move(words:Array<Word>,dx:Float,dy:Float)=Array(words.size){val w=words[it];Word(w.text,w.x+dx,w.y+dy,w.w,w.h,w.size)}
    private fun compose(b:Block,id:Int,side:Int,variant:Int,seam:Int,expanded:Boolean):Joined{
        val aw=CW-2*PAD;val ah=CH-2*PAD;val ratio=aspect(id);var w:Float;var h:Float;val depth:Float;val size:Float;val art:Rect;var title:Array<Word>;var bounds:FloatArray
        if(side==TOP||side==BOTTOM){h=ah*(if(expanded)EXPANDED[variant] else FRACTIONS[variant]);w=h*ratio;if(w>aw*.82f){w=aw*.82f;h=w/ratio};depth=h*SEAMS[seam];val available=Rect(PAD,0f,aw,ah-h+depth);size=b.fit(available,ALIGN_CENTER);title=b.place(available,ALIGN_CENTER,size);bounds=extent(title);val th=bounds[3]-bounds[1];val groupH=th+h-depth;val y=(CH-groupH)/2;val titleY=if(side==TOP)y+h-depth else y;title=move(title,0f,titleY-bounds[1]);art=Rect((CW-w)/2,if(side==TOP)y else y+th-depth,w,h)}
        else{h=ah*(if(expanded).77f+.052f*variant else .70f+.065f*variant);w=h*ratio;if(expanded&&w>aw*.55f){w=aw*.55f;h=w/ratio};depth=w*SEAMS[seam];val available=Rect(0f,PAD,aw-w+depth,ah);size=b.fit(available,ALIGN_CENTER);title=b.place(available,ALIGN_CENTER,size);bounds=extent(title);val tw=bounds[2]-bounds[0];val th=bounds[3]-bounds[1];val groupW=tw+w-depth;val x=(CW-groupW)/2;val titleX=if(side==LEFT)x+w-depth else x;title=move(title,titleX-bounds[0],(CH-th)/2-bounds[1]);art=Rect(if(side==LEFT)x else x+tw-depth,(CH-h)/2,w,h)}
        bounds=extent(title);val totalW=max(art.right(),bounds[2])-min(art.x,bounds[0]);val totalH=max(art.bottom(),bounds[3])-min(art.y,bounds[1]);return Joined(art,title,size,depth,totalW,totalH)
    }
    /** The protected skull features cannot be covered. Only measured outer glyph/art edges can join. */
    @JvmStatic fun contact(id:Int,side:Int,mirrored:Boolean,art:Rect?,words:Array<Word>):Contact{
        if(art==null)return Contact(0f,0f,true);val cellW=art.w/SkullLayoutData.GRID;val cellH=art.h/SkullLayoutData.GRID;val artArea=art.w*art.h;var core=0f;var decor=0f;val N=SkullLayoutData.GRID
        for(word in words){if(word.x>=art.right()||word.y>=art.bottom()||word.x+word.w<=art.x||word.y+word.h<=art.y)continue;val m=measure(word.text,false,false);for(span in m.ink){val x0=max(art.x,word.x+span.l*word.size);val y0=max(art.y,word.y+span.t*word.size);val x1=min(art.right(),word.x+span.r*word.size);val y1=min(art.bottom(),word.y+span.b*word.size);if(x1<=x0||y1<=y0)continue
            val lx=max(0,min(N-1,((x0-art.x)/cellW).toInt()));val rx=max(0,min(N-1,((x1-art.x)/cellW).toInt()));val ty=max(0,min(N-1,((y0-art.y)/cellH).toInt()));val by=max(0,min(N-1,((y1-art.y)/cellH).toInt()))
            for(y in ty..by){val pro=SkullLayoutData.PROTECTED[id][y];val dec=SkullLayoutData.DECOR[id][y];val yy=art.y+y*cellH;val ih=max(0f,min(y1,yy+cellH)-max(y0,yy));for(x in lx..rx){val bit=1 shl (if(mirrored)N-1-x else x);if(((pro or dec) and bit)==0)continue;val xx=art.x+x*cellW;val iw=max(0f,min(x1,xx+cellW)-max(x0,xx));val a=iw*ih;if(a<=.005f)continue;val edge=when(side){TOP->y>=N-7;BOTTOM->y<7;LEFT->x>=N-7;else->x<7};if(!edge)return Contact(0f,0f,false);if((pro and bit)!=0)core+=a else if((dec and bit)!=0)decor+=a}}
        }};core/=artArea;decor/=artArea;return Contact(core,decor,core<=.041f&&decor<=.065f)
    }
    @JvmStatic fun overlap(id:Int,art:Rect?,words:Array<Word>):Float{if(art==null)return 0f;val t=extent(words);val tx=(t[0]+t[2])/2;val ty=(t[1]+t[3])/2;val ax=art.x+art.w/2;val ay=art.y+art.h/2;val side=if(abs(tx-ax)>abs(ty-ay)){if(ax<tx)LEFT else RIGHT}else{if(ay<ty)TOP else BOTTOM};val c=contact(id,side,false,art,words);val m=contact(id,side,true,art,words);return if(c.valid)c.decor else if(m.valid)m.decor else -1f}
    private val CACHE=object:LinkedHashMap<String,Layout>(180,.75f,true){override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Layout>?)=size>160}
    @JvmStatic fun plan(input:String?,expressive:Boolean,withArt:Boolean):Layout{val title=clean(input);val cacheKey=title+'\u0000'+expressive+withArt;synchronized(CACHE){CACHE[cacheKey]?.let{return it}};val v=compute(title,expressive,withArt);synchronized(CACHE){CACHE[cacheKey]=v};return v}
    @JvmStatic fun officialPlan(input:String?,id:Int):Layout{
        val title=clean(input);val lines:Array<Array<String>>;val first:Rect;val second:Rect;val aw:Float;val ax:Float;val ay:Float;val side:Int
        when(id){11->{lines=arrayOf(arrayOf("Trouble"),arrayOf("Brewing"));first=Rect(180f,282f,640f,184f);second=Rect(188f,456f,624f,181f);aw=520f;ax=540-aw/2;ay=25f;side=TOP};1->{lines=arrayOf(arrayOf("Bad","Moon"),arrayOf("Rising"));first=Rect(165f,25f,670f,172f);second=Rect(180f,184f,640f,211f);aw=480f;ax=535-aw/2;ay=338f;side=BOTTOM};else->{lines=arrayOf(arrayOf("Sects","&"),arrayOf("Violets"));first=Rect(165f,25f,670f,177f);second=Rect(194f,189f,612f,193f);aw=445f;ax=508-aw/2;ay=323f;side=BOTTOM}}
        val words=ArrayList<Word>();var maxSize=0f;val areas=arrayOf(first,second);for(i in 0..1){val metrics=Array(lines[i].size){measure(lines[i][it],false,false)};val row=Block(arrayOf(metrics));val size=row.fit(areas[i],ALIGN_CENTER);maxSize=max(maxSize,size);words.addAll(row.place(areas[i],ALIGN_CENTER,size))};val art=Rect(ax,ay,aw,aw/aspect(id));return Layout(title,seed(title),id,side,ALIGN_CENTER,2,false,art,words.toTypedArray(),maxSize,0f,maxSize.toDouble())
    }
    private val RESPONSIVE=object:LinkedHashMap<String,Layout>(128,.75f,true){override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Layout>?)=size>128}
    @JvmStatic fun responsivePlan(input:String?,expressive:Boolean,withArt:Boolean,ratio:Float,officialArt:Int):Layout{val title=clean(input);val bucket=max(8,min(110,Math.round(ratio*20)));val key=title+'\u0000'+expressive+withArt+officialArt+":"+bucket;synchronized(RESPONSIVE){RESPONSIVE[key]?.let{return it}};val prior=if(officialArt>=0)officialPlan(title,officialArt) else plan(title,expressive,withArt);val computed=OpticalLogoComposer.compose(title,expressive,prior,bucket/20f,officialArt);synchronized(RESPONSIVE){RESPONSIVE[key]=computed};return computed}
    @JvmStatic fun headerPlan(input:String?,expressive:Boolean,withArt:Boolean,viewportAspect:Float,officialArt:Int):Layout{val title=clean(input);val prior=if(officialArt>=0)officialPlan(title,officialArt) else plan(title,expressive,withArt);return OpticalLogoComposer.header(title,expressive,prior,viewportAspect,officialArt)}
    private fun compute(title:String,expressive:Boolean,withArt:Boolean):Layout{
        val s=seed(title);val blocks=blocks(title,expressive);val whole=Rect(PAD,PAD,CW-2*PAD,CH-2*PAD);var bestPlain=0f;var plain:Layout?=null;var plainScore=-1e20
        for(b in blocks){val size=b.fit(whole,ALIGN_CENTER);val score=size*(1-.028*(b.lines.size-1));if(score>plainScore){plainScore=score;bestPlain=size;plain=Layout(title,s,-1,NONE,ALIGN_CENTER,b.lines.size,false,null,b.place(whole,ALIGN_CENTER,size),size,0f,score)}}
        if(!withArt)return plain!!;val candidates=arrayOfNulls<Layout>(SkullLayoutData.TRIM.size);choose(title,s,blocks,bestPlain,false,candidates);choose(title,s,blocks,bestPlain,true,candidates)
        var best:Layout?=null;for(v in candidates)if(v!=null&&(best==null||v.score>best.score))best=v;if(best==null)return plain!!
        val niche=negativeSpaceNiche(title,s,blocks,bestPlain);if(niche!=null&&(candidates[niche.skull]==null||niche.score>candidates[niche.skull]!!.score))candidates[niche.skull]=niche;if(niche!=null&&niche.score>best.score)best=niche
        var selected:Layout?=null;var preference=-1.0;for(v in candidates){if(v==null||!qualityNear(v,best))continue;val r=Math.pow(rank(s xor 0x749d8cce4a3f6b1dL,v.skull),1.0/shapePreferenceWeight(v.skull));if(r>preference){preference=r;selected=v}}
        return selected?:best
    }
    private fun negativeSpaceNiche(title:String,seed:Long,blocks:ArrayList<Block>,plainSize:Float):Layout?{
        if(title.split(' ').size<3)return null;var best:Layout?=null;var high=-1e20;val whole=Rect(PAD,PAD,CW-2*PAD,CH-2*PAD)
        for(b in blocks){if(b.lines.size<2||b.lines.last().size<2)continue;val size=b.fit(whole,ALIGN_LEFT);if(size<plainSize*.72f)continue;val words=b.place(whole,ALIGN_LEFT,size);val suffix=words.last();val bounds=extent(words);val gap=suffix.y-bounds[1];if(gap<115||suffix.w<145)continue
            for(id in 0..11)for(trial in 0..2){val depth=gap*(.07f+.065f*trial);var h=gap+depth;var w=h*aspect(id);val cap=suffix.w*(1.03f+.08f*trial);if(w>cap){w=cap;h=w/aspect(id)};if(h<gap*.60f)continue;val art=Rect(suffix.x+(suffix.w-w)/2,suffix.y+depth-h,w,h);if(art.x<PAD-1||art.right()>CW-PAD+1||art.y<0)continue;val prefer=rank(seed xor 0x6b9d513adL,id)>.5
                for(flip in 0..1){val mirrored=if(flip==0)prefer else !prefer;val c=contact(id,TOP,mirrored,art,words);if(!c.valid||!contact(id,TOP,mirrored,art,move(words,7f,7f)).valid||c.core+c.decor<.00001f)continue;val v=Layout(title,seed,id,TOP,ALIGN_LEFT,b.lines.size,mirrored,art,words,size,c.decor,0.0);val fill=occupiedShare(v);if(fill<.075f||art.w/v.frame.w<.28f||art.h/v.frame.h<.28f)continue;val score=presentationScore(words,art,id,TOP,size,seed,b.lines.size)+min(.32,((c.core+c.decor)*20).toDouble())+(if(flip==0).04 else 0.0);if(score>high){high=score;best=Layout(title,seed,id,TOP,ALIGN_LEFT,b.lines.size,mirrored,art,words,size,c.decor,score)}}
            }
        };return best
    }
    private fun presentationScore(words:Array<Word>,art:Rect,id:Int,side:Int,size:Float,seed:Long,rows:Int):Double{
        val t=extent(words);val tw=t[2]-t[0];val th=t[3]-t[1];val w=max(t[2],art.right())-min(t[0],art.x)+16;val h=max(t[3],art.bottom())-min(t[1],art.y)+16
        val scale=min(1.0/w,1.06/h);val textW=tw*scale;val textH=th*scale/1.06;val fullH=h*scale/1.06;val fullW=w*scale
        val alpha=art.w*art.h*ALPHA_FILL[id]*scale*scale/1.06;val artW=art.w*scale;val artH=art.h*scale/1.06;var letter=0.0;for(word in words)letter+=word.w*word.h*scale*scale/1.06
        val prominence=5.0*min(1.0,textW/.91)+1.5*sqrt(min(1.0,letter/.46))+2.9*min(1.0,size*scale/.38)
        val artScore=1.8*min(1.0,alpha/.155)+.34*min(1.0,artW/.48)+.22*min(1.0,artH/.40)
        val fill=1.1*fullW+2.5*fullH;val bias=.23*rank(seed,id)+.06*rank(seed xor 0x1123abcdL,side);val sidePenalty=if(side>=2).34 else 0.0;val underWidth=2.1*max(0.0,.83-textW)
        return prominence+artScore+fill+bias-sidePenalty-underWidth-.035*(rows-1)
    }
    private fun shapePreferenceWeight(id:Int):Double{val ratio=aspect(id).toDouble();val slender=max(0.0,(1.10-ratio)/.55);val sparse=max(0.0,(.43-ALPHA_FILL[id])/.20)*(if(ratio<=1.10)1.0 else .25);return 1+1.65*slender+1.55*sparse}
    private fun displayScale(v:Layout)=min(1.0/v.frame.w,1.06/v.frame.h)
    private fun qualityNear(v:Layout,best:Layout):Boolean{if(v.score<best.score-1.35)return false;val a=extent(v.words);val b=extent(best.words);val va=displayScale(v);val vb=displayScale(best);val width=(a[2]-a[0])*va;val baseWidth=(b[2]-b[0])*vb;val height=v.frame.h*va/1.06;val baseHeight=best.frame.h*vb/1.06;return width>=.89*baseWidth&&height>=.89*baseHeight&&v.size*va>=.83*best.size*vb}
    private fun choose(title:String,s:Long,blocks:ArrayList<Block>,bestPlain:Float,expanded:Boolean,candidates:Array<Layout?>){
        for(id in 0..11)for(side in 0 until (if(expanded){if(aspect(id)<=1.16f)4 else 2}else{if(aspect(id)<.65f&&Math.floorMod(s,12)==id)4 else 2}))for(variant in 0 until (if(expanded)EXPANDED.size else FRACTIONS.size))for(seam in SEAMS.indices){
            val preferredMirror=rank(s xor 0x6b9d513adL,id)>.5
            for(b in blocks){val q=compose(b,id,side,variant,seam,expanded);val widthShare=q.art.w/q.width;val heightShare=q.art.h/q.height;val vertical=side==TOP||side==BOTTOM
                if(vertical&&(widthShare<.32f||heightShare<.23f))continue;if(!vertical&&(widthShare<.15f||heightShare<.45f))continue
                val occupied=q.art.w*q.art.h*ALPHA_FILL[id]/max(1f,q.width*q.height);if(occupied<.095f||q.size<bestPlain*.34f)continue
                val depth=(q.depth/min(q.art.w,q.art.h)).toDouble();val seamBonus=.18*min(1.0,max(0.0,depth)/.20);val base=presentationScore(q.words,q.art,id,side,q.size,s,b.lines.size)+seamBonus
                if(candidates[id]!=null&&base+.37<candidates[id]!!.score)continue
                for(flip in 0..1){val mirrored=if(flip==0)preferredMirror else !preferredMirror;val hit=contact(id,side,mirrored,q.art,q.words);if(!hit.valid||!contact(id,side,mirrored,q.art,move(q.words,7f,7f)).valid)continue
                    val connection=min(.32,((hit.core+hit.decor)*20).toDouble());val score=base+connection+(if(flip==0).045 else 0.0)-(if(hit.core>.029)2*(hit.core-.029) else 0.0);if(candidates[id]==null||score>candidates[id]!!.score)candidates[id]=Layout(title,s,id,side,ALIGN_CENTER,b.lines.size,mirrored,q.art,q.words,q.size,hit.decor,score)
                }
            }
        }
    }
}
