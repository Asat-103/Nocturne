package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.*
import android.view.View
import android.widget.ImageView
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/** Stable title identity, native optical composition and shared static raster. */
object ScriptIdentity {
    private fun rgb(value:Long)=value.toInt()
    private val COLORS=longArrayOf(
        0xffa63843,0xffc35b42,0xffb76d35,0xffba852d,0xffa7a23c,0xff74943d,
        0xff4b8048,0xff23775b,0xff288977,0xff2f8790,0xff347ba6,0xff3763ad,
        0xff4c4e9b,0xff6a49aa,0xff80489d,0xff9d4a87,0xffad3e69,0xffbb5063,
        0xff8f354e,0xffa84338,0xffcd7a39,0xffd1a042,0xff9f8f2f,0xff6e852d,
        0xff39724f,0xff24786d,0xff438d9c,0xff426d94,0xff4056a9,0xff5651c0,
        0xff7b59b5,0xff925c96,0xff9c3f7c,0xffc24e8a,0xffc36378,0xffb75f51,
        0xffaa6044,0xffc39556,0xffa1ad57,0xff62a064,0xff3f987f,0xff4f8fa7,
        0xff496b89,0xff5e70b1,0xff8269ba,0xffa26cba,0xffb86c9b,0xffc77d8c
    ).map{it.toInt()}.toIntArray()
    private val whitespace=Regex("\\s+")
    @JvmStatic fun key(title:String?):String =
        Normalizer.normalize(title.orEmpty(),Normalizer.Form.NFKC).trim{it<=' '}.replace(whitespace," ").lowercase(Locale.ROOT)
    private fun digest(title:String?)=MessageDigest.getInstance("SHA-256").digest(key(title).toByteArray(Charsets.UTF_8))
    private fun index(title:String?):Int=try{
        val d=digest(title)
        val n=((d[0].toLong() and 255) shl 24) or ((d[1].toLong() and 255) shl 16) or
            ((d[2].toLong() and 255) shl 8) or (d[3].toLong() and 255)
        (n%COLORS.size).toInt()
    }catch(_:Exception){Math.floorMod(key(title).hashCode(),COLORS.size)}
    @JvmStatic fun color(title:String?):Int=when(key(title)){
        "trouble brewing","tb"->rgb(0xff8e0413)
        "bad moon rising","bmr"->rgb(0xffe5872e)
        "sects & violets","sects and violets","snv"->rgb(0xff5f408c)
        else->COLORS[index(title)]
    }
    @JvmStatic fun foreground(title:String?)=mix(color(title),Color.WHITE,.18f)
    private fun red(c:Int)=(c ushr 16) and 255
    private fun green(c:Int)=(c ushr 8) and 255
    private fun blue(c:Int)=c and 255
    private fun linear(v:Double)=if(v<=.04045)v/12.92 else Math.pow((v+.055)/1.055,2.4)
    private fun luma(c:Int)=.2126*linear(red(c)/255.0)+.7152*linear(green(c)/255.0)+.0722*linear(blue(c)/255.0)
    @JvmStatic fun contrast(a:Int,b:Int):Double{
        val x=luma(a);val y=luma(b)
        return (maxOf(x,y)+.05)/(minOf(x,y)+.05)
    }
    @JvmStatic fun mix(a:Int,b:Int,f:Float):Int{
        val r=Math.round(red(a)*(1-f)+red(b)*f)
        val g=Math.round(green(a)*(1-f)+green(b)*f)
        val bl=Math.round(blue(a)*(1-f)+blue(b)*f)
        return Color.BLACK or (r shl 16) or (g shl 8) or bl
    }
    @JvmStatic fun ink(title:String?,light:Boolean):Int{
        val surface=if(light)rgb(0xffede6d8) else rgb(0xff292033)
        val base=color(title)
        var amount=if(light).32f else .08f
        var tone=mix(base,Color.BLACK,amount)
        if(light){while(contrast(tone,surface)<4.3&&amount<.70f){amount+=.015f;tone=mix(base,Color.BLACK,amount)}}
        else{
            while(contrast(tone,surface)<4.3&&amount>0){amount-=.015f;tone=mix(base,Color.BLACK,maxOf(0f,amount))}
            if(contrast(tone,surface)<4.3)tone=mix(tone,Color.WHITE,.06f)
        }
        if(light)return tone
        var soften=.085f
        var muted=mix(tone,surface,soften)
        while(contrast(muted,surface)<3.80&&soften>0){soften-=.015f;muted=mix(tone,surface,maxOf(0f,soften))}
        return muted
    }
    @Volatile private var cachedTypeface:Typeface?=null
    @JvmStatic fun typeface(c:Context):Typeface{
        cachedTypeface?.let{return it}
        val loaded=try{Typeface.createFromAsset(c.assets,"fonts/lhf-unlovable.ttf")}
            catch(_:Exception){Typeface.create("serif",Typeface.BOLD)}
        synchronized(this){if(cachedTypeface==null)cachedTypeface=loaded;return cachedTypeface!!}
    }
    private const val GRAIN_W=768
    private const val GRAIN_H=576
    private val grains=object:LinkedHashMap<Long,Bitmap>(16,.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<Long,Bitmap>?)=size>16
    }
    @Volatile private var pigmentPixels:IntArray?=null
    /** Actual neutral print pigment, area-prefiltered for native glyph pixels. */
    private fun macroGrain(context:Context,width:Int,height:Int):Bitmap{
        var pixels=pigmentPixels
        if(pixels==null){
            val loaded=IntArray(GRAIN_W*GRAIN_H){Color.WHITE}
            try{context.assets.open("logo-material/clocktower-print.png").use{input->
                val options=BitmapFactory.Options().apply{inScaled=false}
                val plate=BitmapFactory.decodeStream(input,null,options)
                if(plate!=null&&plate.width==GRAIN_W&&plate.height==GRAIN_H)
                    plate.getPixels(loaded,0,GRAIN_W,0,0,GRAIN_W,GRAIN_H)
            }}catch(_:Exception){}
            synchronized(grains){if(pigmentPixels==null)pigmentPixels=loaded;pixels=pigmentPixels}
        }
        val dw=width.coerceIn(1,GRAIN_W)
        val dh=height.coerceIn(1,GRAIN_H)
        val key=(dw.toLong() shl 32) or dh.toLong()
        synchronized(grains){grains[key]?.let{return it}}
        val result=Bitmap.createBitmap(areaReduce(pixels!!,GRAIN_W,GRAIN_H,dw,dh),dw,dh,Bitmap.Config.ARGB_8888)
        synchronized(grains){grains[key]?.let{return it};grains[key]=result}
        return result
    }
    private fun value(color:Int,gain:Float):Int{
        val scale=minOf(gain,255f/maxOf(1,maximumChannel(color)))
        return Color.BLACK or (minOf(255,Math.round(red(color)*scale)) shl 16) or
            (minOf(255,Math.round(green(color)*scale)) shl 8) or minOf(255,Math.round(blue(color)*scale))
    }
    @JvmStatic fun logoInk(title:String?,light:Boolean):Int{
        val original=FloatArray(3);val prior=FloatArray(3)
        Color.colorToHSV(color(title),original);Color.colorToHSV(ink(title,false),prior)
        var saturation=minOf(.78f,maxOf(original[1]+.12f,original[1]*1.22f))
        var v=prior[2];val h=original[0]
        var tone=Color.HSVToColor(floatArrayOf(h,saturation,v))
        while(luma(tone)<.192&&v<.98f){v=minOf(.98f,v+.012f);tone=Color.HSVToColor(floatArrayOf(h,saturation,v))}
        while(luma(tone)<.192&&saturation>.39f){saturation=maxOf(.39f,saturation-.018f);tone=Color.HSVToColor(floatArrayOf(h,saturation,v))}
        while(luma(tone)>.220&&v>.30f){v-=.012f;tone=Color.HSVToColor(floatArrayOf(h,saturation,v))}
        return tone
    }
    @JvmStatic fun officialHeaderArt(title:String?):Int=when(key(title)){
        "trouble brewing","tb"->11
        "bad moon rising","bmr"->1
        "sects & violets","sects and violets","snv"->10
        else->-1
    }
    private fun officialName(title:String?)=officialHeaderArt(title)>=0
    /** Colour-matched to the owner's original high-resolution edition logos.
     * These are vertical median ink samples from the letter faces. The native
     * neutral print grain has a 231/255 median, so compensate its multiply
     * stage rather than artificially brightening or desaturating the palette. */
    @JvmStatic fun officialInkRamp(title:String?):IntArray? {
        val reference=when(officialHeaderArt(title)){
            11->longArrayOf(0xff8f0921,0xff8e0413,0xff86020a)
            1->longArrayOf(0xffde802c,0xffe5872e,0xffe78c2f)
            10->longArrayOf(0xff3d2d70,0xff5f408c,0xff6c438b)
            else->return null
        }
        return reference.map { c->
            val tone=c.toInt()
            Color.rgb(minOf(255,Math.round(red(tone)*255f/231f)),minOf(255,Math.round(green(tone)*255f/231f)),minOf(255,Math.round(blue(tone)*255f/231f)))
        }.toIntArray()
    }
    @JvmStatic fun officialTitle(title:String?):String?=when(officialHeaderArt(title)){
        11->"Trouble Brewing";1->"Bad Moon Rising";10->"Sects & Violets";else->title
    }
    @JvmStatic fun gradientDirection(title:String?):Int=when(officialHeaderArt(title)){
        11,1,10->0;else->try{digest(title)[7].toInt() and 7}catch(_:Exception){Math.floorMod(key(title).hashCode(),8)}
    }
    private val vectors=arrayOf(floatArrayOf(0f,0f,0f,1f),floatArrayOf(0f,1f,0f,0f),
        floatArrayOf(0f,0f,1f,0f),floatArrayOf(1f,0f,0f,0f),floatArrayOf(0f,0f,1f,1f),
        floatArrayOf(1f,1f,0f,0f),floatArrayOf(1f,0f,0f,1f),floatArrayOf(0f,1f,1f,0f))
    @JvmStatic fun gradientVector(title:String?)=vectors[gradientDirection(title)].clone()
    @JvmStatic fun titleStops(base:Int,light:Boolean):IntArray{
        var up=1.28f;var down=.78f
        var top=value(base,up);var bottom=value(base,down)
        while(luma(top)>.35&&up>1.01f){up-=.02f;top=value(base,up)}
        while(luma(bottom)<.11&&down<.97f){down+=.02f;bottom=value(base,down)}
        return intArrayOf(top,base,bottom)
    }
    private class OfficialLogoView(c:Context):ImageView(c){
        init{scaleType=ScaleType.FIT_CENTER}
        override fun onMeasure(w:Int,h:Int){
            super.onMeasure(w,h)
            val inset=maxOf(1,Math.round(minOf(measuredWidth,measuredHeight)*.06f))
            if(paddingLeft!=inset||paddingTop!=inset||paddingRight!=inset||paddingBottom!=inset){
                setPadding(inset,inset,inset,inset);super.onMeasure(w,h)
            }
        }
    }
    @JvmStatic fun insetOfficial(view:ImageView):ImageView=OfficialLogoView(view.context).apply{
        setImageDrawable(view.drawable);contentDescription=view.contentDescription
    }
    @JvmStatic @JvmOverloads fun logo(c:Context,title:String?,compact:Boolean=false,textColorOverride:Int=0):View=
        Logo(c,title,compact,false,textColorOverride)
    @JvmStatic fun homeTileLogo(c:Context,title:String):View=AsyncCatalogueLogo(c,title,false,false,(c as? MainActivity)?.data?.reduceMotion==true,0).apply{markHomeTile()}
    @JvmStatic fun logoForTheme(c:Context,title:String?,light:Boolean):View=Logo(c,title,false,false,0,light)
    @JvmStatic fun header(c:Context,title:String?):View=Logo(c,title,true,true,0)
    @JvmStatic fun headerLogoForTheme(c:Context,title:String?,light:Boolean):View=Logo(c,title,true,true,0,light)
    @JvmStatic fun headerForTheme(c:Context,title:String?,light:Boolean):View=headerLogoForTheme(c,title,light)
    private val skulls=arrayOfNulls<Bitmap>(12)
    private fun skull(c:Context,index:Int):Bitmap?{
        if(index !in skulls.indices)return null
        synchronized(skulls){skulls[index]?.let{return it}}
        var decoded:Bitmap?=null
        try{c.assets.open(String.format(Locale.ROOT,"script-skulls/artwork%02d.png",index+1)).use{
            decoded=BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inScaled=false})
        }}catch(_:Exception){}
        synchronized(skulls){if(skulls[index]==null)skulls[index]=decoded;return skulls[index]}
    }
    private val accented=object:LinkedHashMap<Long,Bitmap>(16,.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<Long,Bitmap>?)=size>16
    }
    @JvmStatic fun maximumChannel(c:Int)=maxOf(red(c),maxOf(green(c),blue(c)))
    @JvmStatic fun chromaticArtPixel(pixel:Int):Boolean{
        val a=pixel ushr 24
        val max=maximumChannel(pixel);val min=minOf(red(pixel),minOf(green(pixel),blue(pixel)))
        val d=max-min
        return a!=0&&d>=22&&d*100>=max*18
    }
    @JvmStatic fun pigmentHue(pigment:Int):Float{
        val r=red(pigment)/255f;val g=green(pigment)/255f;val b=blue(pigment)/255f
        val max=maxOf(r,maxOf(g,b));val min=minOf(r,minOf(g,b));val d=max-min
        if(d<.001f)return 0f
        val h=if(max==r)(g-b)/d else if(max==g)2+(b-r)/d else 4+(r-g)/d
        return if(h<0)h+6 else h
    }
    @JvmStatic fun accentSkullPixel(pixel:Int,pigment:Int):Int{
        if(!chromaticArtPixel(pixel))return pixel
        val a=pixel ushr 24;val max=maximumChannel(pixel);val min=minOf(red(pixel),minOf(green(pixel),blue(pixel)))
        val v=max/255f;val s=(max-min)/maxOf(1,max).toFloat()
        val h=pigmentHue(pigment);val c=v*s;val x=c*(1-Math.abs(h%2f-1));val m=v-c
        var r=0f;var g=0f;var b=0f
        when(h.toInt()){
            0->{r=c;g=x};1->{r=x;g=c};2->{g=c;b=x};3->{g=x;b=c};4->{r=x;b=c};else->{r=c;b=x}
        }
        return (a shl 24) or (Math.round((r+m)*255) shl 16) or (Math.round((g+m)*255) shl 8) or Math.round((b+m)*255)
    }
    @JvmStatic fun toneSkullPixel(pixel:Int,pigment:Int,toneValue:Int):Int{
        if(!chromaticArtPixel(pixel))return pixel
        val out=accentSkullPixel(pixel,pigment)
        val v=maximumChannel(out).toFloat()
        val knee=maxOf(32f,minOf(255f,toneValue*.97f))
        val target=if(v>knee)knee+(v-knee)*.25f else v
        val gain=target/maxOf(1f,v)
        return (out and Color.BLACK) or (Math.round(red(out)*gain) shl 16) or
            (Math.round(green(out)*gain) shl 8) or Math.round(blue(out)*gain)
    }
    private fun accentedSkull(c:Context,index:Int,pigment:Int,toneValue:Int):Bitmap?{
        val original=skull(c,index)?:return null
        if(pigment==0)return original
        val key=(index.toLong() shl 40) or ((pigment.toLong() and 0xffffffffL) shl 8) or (toneValue.toLong() and 255L)
        synchronized(accented){accented[key]?.let{return it}}
        val w=original.width;val h=original.height
        val pixels=IntArray(w*h);original.getPixels(pixels,0,w,0,0,w,h)
        for(i in pixels.indices)pixels[i]=toneSkullPixel(pixels[i],pigment,toneValue)
        val result=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888)
        synchronized(accented){accented[key]?.let{return it};accented[key]=result;return result}
    }
    /** Exact premultiplied-alpha area reduction, not four-sample bilinear decimation. */
    @JvmStatic fun areaReduce(source:IntArray,sw:Int,sh:Int,dw:Int,dh:Int):IntArray{
        if(sw==dw&&sh==dh)return source.clone()
        val dest=IntArray(dw*dh)
        val sx=sw.toDouble()/dw;val sy=sh.toDouble()/dh;val area=sx*sy
        for(y in 0 until dh){
            val top=y*sy;val bot=(y+1)*sy;val ya=Math.floor(top).toInt();val yb=minOf(sh,Math.ceil(bot).toInt())
            for(x in 0 until dw){
                val left=x*sx;val right=(x+1)*sx
                var a=0.0;var r=0.0;var g=0.0;var b=0.0
                val xa=Math.floor(left).toInt();val xb=minOf(sw,Math.ceil(right).toInt())
                for(yy in ya until yb){
                    val wy=minOf(bot,(yy+1).toDouble())-maxOf(top,yy.toDouble())
                    for(xx in xa until xb){
                        val weight=wy*(minOf(right,(xx+1).toDouble())-maxOf(left,xx.toDouble()))
                        val pix=source[yy*sw+xx];val alpha=(pix ushr 24)*weight
                        a+=alpha;r+=red(pix)*alpha;g+=green(pix)*alpha;b+=blue(pix)*alpha
                    }
                }
                val aa=Math.round(a/area).toInt()
                if(aa>0&&a>0.0)dest[y*dw+x]=(aa shl 24) or (Math.round(r/a).toInt() shl 16) or (Math.round(g/a).toInt() shl 8) or Math.round(b/a).toInt()
            }
        }
        return dest
    }
    private const val REDUCED_ART_BUDGET=4*1024*1024
    private var reducedArtBytes=0
    private val reducedArt=LinkedHashMap<String,Bitmap>(32,.75f,true)
    private fun reducedSkull(c:Context,index:Int,pigment:Int,toneValue:Int,width:Int,height:Int):Bitmap?{
        val trim=SkullLayoutData.TRIM[index];val sw=trim[2]-trim[0];val sh=trim[3]-trim[1]
        val dw=width.coerceIn(1,sw);val dh=height.coerceIn(1,sh)
        if(dw==sw&&dh==sh)return null
        val k="$index:$pigment:$toneValue:$dw:$dh"
        synchronized(reducedArt){reducedArt[k]?.let{return it}}
        val full=accentedSkull(c,index,pigment,toneValue)?:return null
        val px=IntArray(sw*sh);full.getPixels(px,0,sw,trim[0],trim[1],sw,sh)
        val small=Bitmap.createBitmap(areaReduce(px,sw,sh,dw,dh),dw,dh,Bitmap.Config.ARGB_8888)
        val bytes=small.allocationByteCount
        synchronized(reducedArt){
            reducedArt[k]?.let{return it}
            if(bytes<=REDUCED_ART_BUDGET){
                while(reducedArtBytes+bytes>REDUCED_ART_BUDGET&&reducedArt.isNotEmpty()){
                    val iterator=reducedArt.entries.iterator();val entry=iterator.next();reducedArtBytes-=entry.value.allocationByteCount;iterator.remove()
                }
                reducedArt[k]=small;reducedArtBytes+=bytes
            }
        }
        return small
    }
    private fun edgePigment(name:String,light:Boolean):Int {
        when(officialHeaderArt(name)){11->return rgb(0xffdeac67);1->return rgb(0xfff6b544);10->return rgb(0xff70b8d2)}
        val hsv=FloatArray(3);Color.colorToHSV(color(name),hsv)
        val style=Math.floorMod(key(name).hashCode(),3)
        hsv[0]=(hsv[0]+(if(style==0)32 else if(style==1)328 else 180))%360
        hsv[1]=minOf(.63f,maxOf(.34f,hsv[1]*.8f));hsv[2]=.72f
        return mix(Color.HSVToColor(hsv),rgb(0xff453a4b),.07f)
    }
    const val SHOULDER_FRACTION=.65f
    @JvmStatic fun horizontalExtrusionDepth(glyphSize:Float)=maxOf(0f,glyphSize)*.0122f
    @JvmStatic fun subtleEdgeDepth(paint:Paint,text:String?)=if(text==null||text.trim{it<=' '}.isEmpty())0f else horizontalExtrusionDepth(paint.textSize)
    @JvmStatic fun horizontalExtrusionSteps(depth:Float,scale:Float)=maxOf(2,Math.ceil((maxOf(0f,depth*scale)/.75f).toDouble()).toInt())
    @JvmStatic fun shoulderPigment(base:Int,edge:Int)=mix(edge,mix(base,Color.BLACK,.49f),.70f)
    @JvmStatic fun drawBevel(canvas:Canvas,paint:Paint,text:String,x:Float,y:Float,depth:Float,scale:Float,outside:Int,shoulder:Int){
        val glyph=Path();paint.getTextPath(text,0,text.length,x,y,glyph)
        if(glyph.isEmpty||depth<=0)return
        val far=sweep(glyph,depth,scale);val near=sweep(glyph,depth*SHOULDER_FRACTION,scale)
        val cut=Paint(Paint.ANTI_ALIAS_FLAG).apply{xfermode=PorterDuffXfermode(PorterDuff.Mode.DST_OUT)}
        drawFacet(canvas,paint,cut,far,near,outside,scale);drawFacet(canvas,paint,cut,near,glyph,shoulder,scale)
    }
    private fun drawFacet(canvas:Canvas,paint:Paint,cut:Paint,silhouette:Path,exclude:Path,color:Int,scale:Float){
        val bounds=RectF();silhouette.computeBounds(bounds,true)
        val room=maxOf(1f,2f/maxOf(.0001f,scale));bounds.inset(-room,-room)
        val saved=canvas.saveLayer(bounds,null);paint.color=color;canvas.drawPath(silhouette,paint);canvas.drawPath(exclude,cut);canvas.restoreToCount(saved)
    }
    private fun sweep(glyph:Path,depth:Float,scale:Float):Path=Path().apply{
        fillType=Path.FillType.WINDING
        val steps=horizontalExtrusionSteps(depth,scale)
        for(step in 0..steps){val offset=depth*step/steps;addPath(glyph,offset,offset)}
    }
    /** Immutable render inputs; theme owner inspected only at construction. */
    class LogoSpec(c:Context,text:String?,@JvmField val compact:Boolean,@JvmField val left:Boolean,@JvmField val `override`:Int){
        @JvmField val name=officialTitle(if(text==null||text.trim{it<=' '}.isEmpty())"Custom script" else text.trim{it<=' '}.replace(whitespace," "))!!
        @JvmField val density=c.resources.displayMetrics.density
        @JvmField val expressive=(c as? MainActivity)?.data?.expressiveLogo?:true
        @JvmField val withArt=((c as? MainActivity)?.data?.skullArtwork?:true)&&!officialName(name)
        fun cacheKey(w:Int,h:Int,light:Boolean)="unified-ink-0123-source-edition-palette:"+name+'\u0000'+compact+left+expressive+withArt+":"+`override`+":"+java.lang.Float.floatToIntBits(density)+":"+w+":"+h
    }

    /** Shared native Canvas renderer; does not read mutable Activity state. */
    class Renderer(c:Context,spec:LogoSpec){
        private val context=c.applicationContext?:c
        private val name=spec.name
        private val compact=spec.compact
        private val left=spec.left
        private val expressive=spec.expressive
        private val withArt=spec.withArt
        private val overrideColor=spec.`override`
        private val density=spec.density
        private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val artPaint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val bounds=Rect()
        private var font:Typeface?=null
        private var horizontalHeader:SkullLayout.Layout?=null
        private var responsiveTile:SkullLayout.Layout?=null
        private var headerWidth=0
        private var headerHeight=0
        private var tileWidth=0
        private var tileHeight=0
        private fun dp(n:Float)=n*density
        fun draw(c:Canvas,w:Float,h:Float,light:Boolean){
            if(w<=1||h<=1)return
            if(font==null)font=typeface(context)
            val pad=dp(if(compact)3f else 5f)
            val aw=maxOf(1f,w-2*pad);val ah=maxOf(1f,h-2*pad)
            val officialArt=officialHeaderArt(name)
            if(left&&(horizontalHeader==null||headerWidth!=w.toInt()||headerHeight!=h.toInt())){
                horizontalHeader=SkullLayout.headerPlan(name,expressive,withArt,aw/ah,officialArt)
                headerWidth=w.toInt();headerHeight=h.toInt()
            }
            if(!left&&(responsiveTile==null||tileWidth!=w.toInt()||tileHeight!=h.toInt())){
                responsiveTile=SkullLayout.responsivePlan(name,expressive,withArt,aw/ah,officialArt)
                tileWidth=w.toInt();tileHeight=h.toInt()
            }
            val layout=(if(left)horizontalHeader else responsiveTile)?:return
            var maxDepth=0f
            for(word in layout.words)maxDepth=maxOf(maxDepth,horizontalExtrusionDepth(word.size))
            val extra=maxOf(0f,maxDepth-7f)
            val frameW=layout.frame.w+extra;val frameH=layout.frame.h+extra
            val scale=minOf(aw/frameW,ah/frameH)
            val dx=if(left)pad else (w-frameW*scale)/2;val dy=(h-frameH*scale)/2
            c.save();c.translate(dx,dy);c.scale(scale,scale);c.translate(-layout.frame.x,-layout.frame.y)
            val officialRamp=if(overrideColor==0)officialInkRamp(name)else null
            val base=if(overrideColor!=0)overrideColor else officialRamp?.get(1)?:logoInk(name,light)
            val ramp=officialRamp?:titleStops(base,light)
            val officialFront=!left&&officialArt>=0&&OpticalLogoComposer.canonicalOfficial(aw/ah)
            if(!officialFront)drawArt(c,layout,scale,base,officialArt)
            p.shader=null;p.style=Paint.Style.FILL;p.typeface=font;p.textAlign=Paint.Align.LEFT
            var glyphTop=Float.POSITIVE_INFINITY;var glyphBottom=Float.NEGATIVE_INFINITY
            var glyphLeft=Float.POSITIVE_INFINITY;var glyphRight=Float.NEGATIVE_INFINITY
            for(v in layout.words){
                glyphTop=minOf(glyphTop,v.y);glyphBottom=maxOf(glyphBottom,v.y+v.h)
                glyphLeft=minOf(glyphLeft,v.x);glyphRight=maxOf(glyphRight,v.x+v.w)
            }
            val vector=gradientVector(name)
            val grad=LinearGradient(vector[0],vector[1],vector[2],vector[3],ramp,floatArrayOf(0f,.45f,1f),Shader.TileMode.CLAMP)
            val gm=Matrix();gm.setScale(maxOf(1f,glyphRight-glyphLeft),maxOf(1f,glyphBottom-glyphTop));gm.postTranslate(glyphLeft,glyphTop);grad.setLocalMatrix(gm)
            val g=macroGrain(context,maxOf(1,Math.round((glyphRight-glyphLeft)*scale)),maxOf(1,Math.round((glyphBottom-glyphTop)*scale)))
            val bs=BitmapShader(g,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP)
            val m=Matrix();m.setScale(maxOf(1f,glyphRight-glyphLeft)/g.width,maxOf(1f,glyphBottom-glyphTop)/g.height);m.postTranslate(glyphLeft,glyphTop);bs.setLocalMatrix(m)
            val fill=ComposeShader(grad,bs,PorterDuff.Mode.MULTIPLY)
            p.shader=null
            val outside=edgePigment(name,light);val shoulder=shoulderPigment(base,outside)
            for(word in layout.words){
                p.textSize=word.size;p.getTextBounds(word.text,0,word.text.length,bounds)
                val shrink=minOf(1f,minOf(word.w/maxOf(1,bounds.width()),word.h/maxOf(1,bounds.height())))
                if(shrink<.999f){p.textSize=word.size*shrink;p.getTextBounds(word.text,0,word.text.length,bounds)}
                val x=word.x-bounds.left;val y=word.y-bounds.top
                drawBevel(c,p,word.text,x,y,subtleEdgeDepth(p,word.text),scale,outside,shoulder)
            }
            p.style=Paint.Style.FILL;p.shader=fill
            for(word in layout.words){
                p.textSize=word.size;p.getTextBounds(word.text,0,word.text.length,bounds)
                val shrink=minOf(1f,minOf(word.w/maxOf(1,bounds.width()),word.h/maxOf(1,bounds.height())))
                if(shrink<.999f){p.textSize=word.size*shrink;p.getTextBounds(word.text,0,word.text.length,bounds)}
                val face=Path();p.getTextPath(word.text,0,word.text.length,word.x-bounds.left,word.y-bounds.top,face)
                if(face.isEmpty)c.drawText(word.text,word.x-bounds.left,word.y-bounds.top,p)else c.drawPath(face,p)
            }
            p.shader=null;if(officialFront)drawArt(c,layout,scale,base,officialArt);c.restore()
        }
        private fun drawArt(c:Canvas,layout:SkullLayout.Layout,scale:Float,base:Int,officialArt:Int){
            val r=layout.art?:return
            val pigment=if(officialArt>=0)0 else color(name)
            val toneValue=maximumChannel(base)
            val dw=maxOf(1,Math.round(r.w*scale));val dh=maxOf(1,Math.round(r.h*scale))
            var b=reducedSkull(context,layout.skull,pigment,toneValue,dw,dh)
            var source:Rect?=null
            if(b==null){
                b=accentedSkull(context,layout.skull,pigment,toneValue)
                val t=SkullLayoutData.TRIM[layout.skull];source=Rect(t[0],t[1],t[2],t[3])
            }
            if(b!=null){
                c.save();if(layout.mirrored)c.scale(-1f,1f,r.x+r.w/2,r.y+r.h/2)
                c.drawBitmap(b,source,RectF(r.x,r.y,r.right(),r.bottom()),artPaint);c.restore()
            }
        }
    }

    class Logo @JvmOverloads constructor(c:Context,text:String?,compact:Boolean,left:Boolean,overrideColor:Int,private val forcedLight:Boolean?=null):View(c){
        private val spec=LogoSpec(c,text,compact,left,overrideColor)
        private val renderer=Renderer(c,spec)
        private val shimmer=ScriptLogoShimmer(this,spec.name)
        private val logoBounds=RectF()
        private var logoRaster:Bitmap?=null
        private var rasterLight=false
        init{contentDescription=spec.name;importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_YES;setWillNotDraw(false)}
        override fun onAttachedToWindow(){super.onAttachedToWindow();if(forcedLight==null)shimmer.attach()}
        override fun onDetachedFromWindow(){shimmer.detach();logoRaster=null;super.onDetachedFromWindow()}
        override fun onVisibilityAggregated(visible:Boolean){
            super.onVisibilityAggregated(visible)
            if(!visible)shimmer.deferUntilVisible()else if(forcedLight==null)invalidate()
        }
        override fun onDraw(c:Canvas){
            val light=forcedLight?:(Color.red(MainActivity.BG)>170&&Color.green(MainActivity.BG)>170&&Color.blue(MainActivity.BG)>170)
            val w=width;val h=height
            // Forced-theme PDF and browser export is static, exact artwork.
            if(forcedLight!=null||w<=1||h<=1||w.toLong()*h>4L*1024*1024||!shimmer.enabled()){
                if(forcedLight==null)shimmer.deferUntilVisible()else shimmer.stop()
                renderer.draw(c,w.toFloat(),h.toFloat(),light);return
            }
            val cached=logoRaster
            if(cached==null||cached.width!=w||cached.height!=h||rasterLight!=light){
                try{
                    val raster=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                    raster.density=Bitmap.DENSITY_NONE;logoRaster=raster
                    renderer.draw(Canvas(raster),w.toFloat(),h.toFloat(),light);rasterLight=light
                }catch(_:OutOfMemoryError){logoRaster=null;renderer.draw(c,w.toFloat(),h.toFloat(),light);return}
            }
            logoBounds.set(0f,0f,w.toFloat(),h.toFloat())
            shimmer.drawBitmap(c,logoRaster!!,logoBounds,255)
        }
    }
}
