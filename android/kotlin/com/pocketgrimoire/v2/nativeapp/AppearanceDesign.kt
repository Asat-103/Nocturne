package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Shader
import android.os.Build
import java.util.LinkedHashMap
import java.util.Random
import kotlin.math.max
import kotlin.math.min

/** Single deterministic appearance/material policy used by the native UI.
 * Texture samples are native-resolution seamless and cached by physical density. */
internal object AppearanceDesign {
    @JvmField val ACCENTS=arrayOf("gold","violet","teal","coral","blue","green","system","monochrome")
    @JvmField val ACCENT_LABELS=arrayOf("Gold","Violet","Teal","Coral","Blue","Green","Material You","Monochrome")
    @JvmField val TEXTURES=arrayOf("grain","none","paper","leather")
    @JvmField val TEXTURE_LABELS=arrayOf("Velvet","Smooth","Parchment","Leather")
    @JvmField val BACKGROUNDS=arrayOf("classic","charcoal","oxblood","forest","navy","sepia","grey")
    @JvmField val BACKGROUND_LABELS=arrayOf("Nocturne","Charcoal","Oxblood","Forest","Midnight blue","Umber","Monochrome grey")
    @JvmField val BODY_FONTS=arrayOf("Lora","Literata","Atkinson Hyperlegible","Eczar","Alegreya Sans","IBM Plex Mono")
    @JvmField val VALID_BODY_FONTS=BODY_FONTS+arrayOf("System","Classic serif")
    const val DEFAULT_BACKGROUND="classic"
    const val DEFAULT_TEXTURE="grain"
    const val DEFAULT_INTENSITY=50
    const val INSET=16
    const val GAP=8
    const val TOUCH=48
    const val CARD_RADIUS=12
    const val SHEET_RADIUS=24
    private val DARK=intArrayOf(0xffe5c17b.toInt(),0xffc7acff.toInt(),0xff68d7c5.toInt(),0xffffb09e.toInt(),0xff9fc8ff.toInt(),0xffabd487.toInt())
    private val LIGHT=intArrayOf(0xff795016.toInt(),0xff67429b.toInt(),0xff16665a.toInt(),0xffa63c38.toInt(),0xff245a94.toInt(),0xff426f34.toInt())
    private val DARK_SURFACES=arrayOf(
        intArrayOf(0xff120e19.toInt(),0xff1e1728.toInt(),0xff292033.toInt(),0xff3a2b48.toInt(),0xff695576.toInt()),
        intArrayOf(0xff14171b.toInt(),0xff20252b.toInt(),0xff2a3037.toInt(),0xff3a414a.toInt(),0xff657181.toInt()),
        intArrayOf(0xff1b1016.toInt(),0xff2a1821.toInt(),0xff37222d.toInt(),0xff4a2d38.toInt(),0xff805662.toInt()),
        intArrayOf(0xff0e1814.toInt(),0xff17261e.toInt(),0xff203329.toInt(),0xff2c4235.toInt(),0xff567360.toInt()),
        intArrayOf(0xff101620.toInt(),0xff192331.toInt(),0xff232e40.toInt(),0xff303f53.toInt(),0xff566a86.toInt()),
        intArrayOf(0xff19150f.toInt(),0xff292016.toInt(),0xff352b1f.toInt(),0xff49392a.toInt(),0xff7b6750.toInt()),
        intArrayOf(0xff151515.toInt(),0xff222222.toInt(),0xff303030.toInt(),0xff414141.toInt(),0xff747474.toInt())
    )
    private val LIGHT_SURFACES=arrayOf(
        intArrayOf(0xfff4efe4.toInt(),0xffede6d8.toInt(),0xfff9f5ec.toInt(),0xffe5ddce.toInt(),0xffb9adbb.toInt()),
        intArrayOf(0xffeff1f3.toInt(),0xffe6e9ed.toInt(),0xfff7f8fa.toInt(),0xffdce0e6.toInt(),0xffabb1bb.toInt()),
        intArrayOf(0xfff6edef.toInt(),0xffeddfe2.toInt(),0xfffcf4f6.toInt(),0xffe4d3d7.toInt(),0xffbba3ad.toInt()),
        intArrayOf(0xffedf3ed.toInt(),0xffe2ebe0.toInt(),0xfff7faf4.toInt(),0xffd8e2d5.toInt(),0xffa4b5a3.toInt()),
        intArrayOf(0xffedf1f7.toInt(),0xffe2e8f1.toInt(),0xfff6f9fd.toInt(),0xffd9e1ed.toInt(),0xffa6b4c6.toInt()),
        intArrayOf(0xfff3ecdf.toInt(),0xffeae0d1.toInt(),0xfffbf5e9.toInt(),0xffe3d6c3.toInt(),0xffb7a78c.toInt()),
        intArrayOf(0xffefefef.toInt(),0xffe4e4e4.toInt(),0xfff8f8f8.toInt(),0xffd9d9d9.toInt(),0xffababab.toInt())
    )

    @JvmStatic fun accentValid(s:String?)=ACCENTS.contains(s)
    @JvmStatic fun textureValid(s:String?)=TEXTURES.contains(s)||s=="linen"||s=="stone"
    @JvmStatic fun texture(s:String?):String=if(TEXTURES.contains(s))s!! else DEFAULT_TEXTURE
    @JvmStatic fun backgroundValid(s:String?)=BACKGROUNDS.contains(s)
    @JvmStatic fun background(s:String?):String=if(backgroundValid(s))s!! else DEFAULT_BACKGROUND

    @JvmStatic fun backgroundRoles(theme:String?,key:String?):IntArray {
        val index=max(0,BACKGROUNDS.indexOf(key))
        if(theme=="light")return LIGHT_SURFACES[index].clone()
        if(theme!="midnight")return DARK_SURFACES[index].clone()
        if(index==0)return intArrayOf(Color.BLACK,Color.BLACK,Color.BLACK,Color.BLACK,0xff424242.toInt())
        return DARK_SURFACES[index].clone().apply{
            this[0]=Color.BLACK
            for(i in 1..3){
                val a=this[i]
                this[i]=Color.rgb(Math.round(Color.red(a)*.47f),Math.round(Color.green(a)*.47f),Math.round(Color.blue(a)*.47f))
            }
        }
    }
    @JvmStatic fun accentFor(c:Context,name:String?,theme:String?,background:String?)=
        ensureContrast(accent(c,name,theme=="light"),backgroundRoles(theme,background)[3],4.7)
    @JvmStatic fun intensity(n:Int)=n.coerceIn(0,100)
    @JvmStatic fun alpha(original:Int,strength:Int)=Math.round(original.coerceIn(0,255)*intensity(strength)/100f)
    @JvmStatic fun accent(c:Context,name:String?,light:Boolean):Int {
        val i=ACCENTS.indexOf(name)
        if(i==7)return if(light)0xff272727.toInt() else 0xfff9f9f9.toInt()
        if(i==6){
            var base=if(light)0xff485e92.toInt() else 0xffbac8fa.toInt()
            if(Build.VERSION.SDK_INT>=31)try{base=c.getColor(if(light)android.R.color.system_accent1_600 else android.R.color.system_accent1_200)}catch(_:RuntimeException){}
            return ensureContrast(base,if(light)0xfff4efe4.toInt() else 0xff120e19.toInt(),4.7)
        }
        return (if(light)LIGHT else DARK)[max(0,i)]
    }
    @JvmStatic fun onAccent(accent:Int):Int {
        val cream=0xfffff9ef.toInt();val ink=0xff16111d.toInt()
        return if(contrast(accent,cream)>contrast(accent,ink))cream else ink
    }
    @JvmStatic fun ensureContrast(foreground:Int,background:Int,minimum:Double):Int {
        var output=foreground
        val target=if(luma(background)>.45)Color.BLACK else Color.WHITE
        var i=0
        while(i<20&&contrast(output,background)<minimum){
            output=Color.rgb(Math.round(Color.red(output)*.84f+Color.red(target)*.16f),Math.round(Color.green(output)*.84f+Color.green(target)*.16f),Math.round(Color.blue(output)*.84f+Color.blue(target)*.16f))
            i++
        }
        return output
    }
    private fun channel(c:Int):Double {
        val s=c/255.0;return if(s<=.04045)s/12.92 else Math.pow((s+.055)/1.055,2.4)
    }
    @JvmStatic fun luma(c:Int)=.2126*channel(Color.red(c))+.7152*channel(Color.green(c))+.0722*channel(Color.blue(c))
    @JvmStatic fun contrast(a:Int,b:Int):Double {
        val x=luma(a);val y=luma(b);return (max(x,y)+.05)/(min(x,y)+.05)
    }
    @JvmStatic fun bright(tone:Int)=(Color.red(tone)*3+Color.green(tone)*6+Color.blue(tone))/10>147

    private const val N=192
    private val cache=object:LinkedHashMap<String,BitmapShader>(16,.75f,true){
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,BitmapShader>?)=size>24
    }
    @JvmStatic @Synchronized fun shader(raw:String?,tone:Int,density:Float):BitmapShader?{
        val type=texture(raw);if(type=="none")return null
        val light=bright(tone);val scale=Math.round((if(type=="leather")max(.40f,density*.44f) else max(.75f,density*.80f))*100)
        val key="$type:$light:$scale"
        cache[key]?.let{return it}
        val bitmap=Bitmap.createBitmap(sample(type,light),N,N,Bitmap.Config.ARGB_8888)
        return BitmapShader(bitmap,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT).also{
            it.setLocalMatrix(Matrix().apply{setScale(scale*.01f,scale*.01f)})
            cache[key]=it
        }
    }
    /** Original deterministic seamless material algorithm; exact random seed and float operation order. */
    @JvmStatic fun sample(raw:String?,light:Boolean):IntArray {
        val type=texture(raw);val data=IntArray(N*N)
        if(type=="none")return data
        val rng=Random(0x4e4f435455524e45L+type.hashCode())
        val field=FloatArray(24*24){rng.nextFloat()*2-1}
        val cell=FloatArray(24*24*2){.1f+rng.nextFloat()*.8f}
        val fibers=FloatArray(N*N)
        if(type=="paper")repeat(1320){
            val x=rng.nextFloat()*N;val y=rng.nextFloat()*N
            val theta=rng.nextFloat()*6.2831853f;val length=2+rng.nextFloat()*7
            val amp=(rng.nextFloat()-.57f)*.78f
            val dx=Math.cos(theta.toDouble()).toFloat();val dy=Math.sin(theta.toDouble()).toFloat()
            var t=0f
            while(t<length){
                val bend=Math.sin((t/length).toDouble()*Math.PI).toFloat()*.7f
                val ix=Math.floorMod(Math.round(x+dx*t-dy*bend),N);val iy=Math.floorMod(Math.round(y+dy*t+dx*bend),N)
                fibers[iy*N+ix]+=amp*Math.sin(Math.PI*t/length).toFloat()
                t+=.5f
            }
        }
        for(y in 0 until N)for(x in 0 until N){
            val detail=rng.nextFloat()*2-1
            val broad=noise(field,x/24f,y/24f,8);val mid=noise(field,x/8f,y/8f,24)
            val v=when(type){
                "leather"->{
                    val gx=x/8f;val gy=y/8f
                    var first=99f;var second=99f;var rx=0f;var ry=0f
                    val ix=gx.toInt();val iy=gy.toInt()
                    for(j in -1..1)for(i in -1..1){
                        val fx=ix+i;val fy=iy+j;val k=(Math.floorMod(fy,24)*24+Math.floorMod(fx,24))*2
                        val dx=gx-(fx+cell[k]);val dy=gy-(fy+cell[k+1]);val r=dx*dx+dy*dy
                        if(r<first){second=first;first=r;rx=dx;ry=dy}else if(r<second)second=r
                    }
                    val crease=Math.exp((-max(0f,second-first)*8f).toDouble()).toFloat();val relief=.6f-Math.sqrt(first.toDouble()).toFloat()
                    relief*.23f-crease*.30f+(-rx*.53f-ry*.85f)*.26f+detail*.11f+mid*.1f
                }
                "paper"->broad*.24f+mid*.18f+fibers[y*N+x]+detail*.16f
                else->broad*.12f+mid*.21f+detail*.62f
            }.coerceIn(-1f,1f)
            val alpha=Math.round(kotlin.math.abs(v)*(if(light){if(v<0)37 else 26}else 40))
            val pigment=if(light){if(v<0)0x2b241b else 0xffffff}else{if(v<0)0x000000 else 0xe6ded0}
            data[y*N+x]=(alpha shl 24) or pigment
        }
        return data
    }
    private fun noise(field:FloatArray,x:Float,y:Float,period:Int):Float {
        val ix=Math.floor(x.toDouble()).toInt();val iy=Math.floor(y.toDouble()).toInt()
        var fx=x-ix;var fy=y-iy
        fx=fx*fx*(3-2*fx);fy=fy*fy*(3-2*fy)
        val a=Math.floorMod(ix,period);val b=Math.floorMod(iy,period);val c=(a+1)%period;val d=(b+1)%period
        val p=field[b*24+a]*(1-fx)+field[b*24+c]*fx;val q=field[d*24+a]*(1-fx)+field[d*24+c]*fx
        return p*(1-fy)+q*fy
    }
}
