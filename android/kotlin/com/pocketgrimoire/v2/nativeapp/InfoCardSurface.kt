package com.pocketgrimoire.v2.nativeapp

import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.View
import java.util.Locale
import java.util.Random
import kotlin.math.min
import kotlin.math.max
import kotlin.math.abs

/** Native paper/ink surface extracted from TokenStudio. This drawable renders only
 * the supplied pigment and phrase, never accesses any player, role or private board.
 * The original artwork and draw order are retained for visual parity. */
internal class InfoCardSurface(
    private val host: MainActivity,
    private val tone: Int,
    private val selected: Boolean,
    phrase: String,
    private val ornate: Boolean,
    private val symbol: String = "auto",
    private val reversible: Boolean = false
): Drawable() {
    private val phrase = phrase.lowercase(Locale.ROOT)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val grain = host.data.image("token/character-token-noise.webp")
    private var drawableAlpha = 255

    override fun draw(c: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val r = RectF(b)
        val w = r.width()
        val ht = r.height()
        val unit = min(w, ht)
        val corner = max(1, host.dp(2f)).toFloat()
        paint.style = Paint.Style.FILL
        paint.alpha = drawableAlpha
        paint.shader = LinearGradient(r.centerX(),r.top,r.centerX(),r.bottom,
            intArrayOf(MainActivity.blend(tone,0xffe8d6ab.toInt(),.25f),tone,MainActivity.blend(tone,0xff08070b.toInt(),.45f)),
            floatArrayOf(0f,.42f,1f),Shader.TileMode.CLAMP)
        c.drawRoundRect(r,corner,corner,paint)
        paint.shader = null
        val save = c.save()
        val clip = Path().apply { addRoundRect(r,corner,corner,Path.Direction.CW) }
        c.clipPath(clip)
        if (grain != null) {
            val shader = BitmapShader(grain,Shader.TileMode.MIRROR,Shader.TileMode.MIRROR)
            // The original grain isn't periodic; mirrored boundaries avoid a jump in pigment.
            val scale = max(.65f,unit/220f)
            shader.setLocalMatrix(Matrix().apply { setScale(scale,scale) })
            paint.shader = shader
            paint.colorFilter = PorterDuffColorFilter(tone,PorterDuff.Mode.MULTIPLY)
            paint.alpha = 142
            c.drawRect(r,paint)
            paint.colorFilter = null
            paint.shader = null
        }
        val fiber = BitmapShader(fiberPlate(),Shader.TileMode.MIRROR,Shader.TileMode.MIRROR)
        val fiberScale = max(.8f,host.resources.displayMetrics.density*.85f)
        fiber.setLocalMatrix(Matrix().apply { setScale(fiberScale,fiberScale) })
        paint.alpha = 220
        paint.shader = fiber
        c.drawRect(r,paint)
        paint.shader = null

        paint.alpha = drawableAlpha
        paint.shader = RadialGradient(r.centerX(),r.top+ht*.36f,
            Math.hypot(w.toDouble(),ht.toDouble()).toFloat()*.61f,
            intArrayOf(0x00ffffff,0x00ffffff,0x8908070a.toInt()),
            floatArrayOf(0f,.48f,1f),Shader.TileMode.CLAMP)
        c.drawRect(r,paint)
        paint.shader=null
        if (ornate) {
            val motif=min(w*.44f,ht*.43f)
            c.save()
            c.translate(r.centerX(),r.top+if(ht>w*1.04f) min(ht*.30f,w*.32f) else ht*.31f)
            c.scale(motif,motif)
            if(symbol=="auto")InfoEngraving.draw(c,paint,phrase,host)
            else if(symbol!="none")InfoEngraving.drawSelected(c,paint,symbol,host)
            c.restore()
            drawWear(c,r,unit,paint,phrase.hashCode() xor tone)
        }

        c.restoreToCount(save)
        val edgeInset=max(host.dp(4f).toFloat(),unit*.037f)
        val inner=RectF(r).apply { inset(edgeInset,edgeInset) }
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=max(1,host.dp(if(selected)3f else 1f)).toFloat()
        paint.color=if(selected)0xfff0ca80.toInt() else 0x969b875d.toInt()
        paint.alpha=drawableAlpha
        c.drawRect(inner,paint)
        paint.style=Paint.Style.FILL
        val ornament=min(unit*.135f,host.dp(22f).toFloat())
        val gold=if(selected)0xfff5cf83.toInt() else 0xb6d2b57c.toInt()
        for(i in 0 until 4){
            c.save()
            c.translate(if(i%2==0)inner.left else inner.right,if(i<2)inner.top else inner.bottom)
            c.scale(if(i%2==0)ornament else -ornament,if(i<2)ornament else -ornament)
            cornerOrnament(c,paint,gold)
            c.restore()
        }
        if(reversible){
            // Opposing arrows mark a physical second face. The chip remains anchored
            // during preview/reveal flips, independently of the changing message.
            val radius=min(host.dp(9f).toFloat(),unit*.20f)
            val cx=r.left+edgeInset+radius*.9f
            val cy=r.top+edgeInset+radius*.9f
            paint.style=Paint.Style.FILL;paint.color=0xe8342827.toInt()
            c.drawCircle(cx,cy,radius,paint)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=max(1f,radius*.15f)
            paint.color=0xddf5cf83.toInt();c.drawCircle(cx,cy,radius,paint)
            paint.strokeCap=Paint.Cap.ROUND;paint.strokeJoin=Paint.Join.ROUND
            paint.strokeWidth=max(1.3f,radius*.15f)
            c.drawPath(Path().apply{
                moveTo(cx-radius*.52f,cy-radius*.22f);lineTo(cx+radius*.50f,cy-radius*.22f)
                moveTo(cx+radius*.20f,cy-radius*.51f);lineTo(cx+radius*.50f,cy-radius*.22f);lineTo(cx+radius*.20f,cy+radius*.07f)
                moveTo(cx+radius*.52f,cy+radius*.26f);lineTo(cx-radius*.50f,cy+radius*.26f)
                moveTo(cx-radius*.20f,cy-radius*.03f);lineTo(cx-radius*.50f,cy+radius*.26f);lineTo(cx-radius*.20f,cy+radius*.55f)
            },paint)
            paint.style=Paint.Style.FILL
        }
        if(selected){
            val radius=min(host.dp(9f).toFloat(),unit*.20f)
            val cx=r.right-edgeInset-radius*.9f
            val cy=r.top+edgeInset+radius*.9f
            paint.style=Paint.Style.FILL;paint.color=0xfff5cf83.toInt()
            c.drawCircle(cx,cy,radius,paint)
            paint.style=Paint.Style.STROKE;paint.strokeCap=Paint.Cap.ROUND
            paint.strokeJoin=Paint.Join.ROUND;paint.strokeWidth=max(1.5f,radius*.20f)
            paint.color=0xff30221b.toInt()
            c.drawPath(Path().apply{
                moveTo(cx-radius*.46f,cy)
                lineTo(cx-radius*.13f,cy+radius*.32f)
                lineTo(cx+radius*.50f,cy-radius*.34f)
            },paint)
            paint.style=Paint.Style.FILL
        }
        paint.shader=null
        paint.colorFilter=null
        paint.alpha=255
    }

    override fun setAlpha(alpha: Int) { drawableAlpha=alpha;invalidateSelf() }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter=filter }
    @Suppress("DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT

    companion object {
        @Volatile private var fibers: Bitmap?=null
        /** Same single deterministic monochrome paper plate and Random sequence. */
        private fun fiberPlate(): Bitmap {
            fibers?.let { return it }
            synchronized(this) {
                fibers?.let { return it }
                val n=192
                val pixels=IntArray(n*n)
                val r=Random(913620L)
                val coarse=Array(13){FloatArray(13)}
                for(y in 0 until 13) for(x in 0 until 13) coarse[y][x]=(r.nextFloat()-.5f)*1.2f
                for(y in 0 until n) for(x in 0 until n){
                    val gx=x/16f;val gy=y/16f
                    val ix=gx.toInt();val iy=gy.toInt()
                    val tx=gx-ix;val ty=gy-iy
                    val smooth=(coarse[iy][ix]*(1f-tx)+coarse[iy][ix+1]*tx)*(1f-ty)+
                        (coarse[iy+1][ix]*(1f-tx)+coarse[iy+1][ix+1]*tx)*ty
                    val value=(r.nextFloat()-.5f)*.7f+smooth*.65f
                    val alpha=min(44,Math.round(abs(value)*52f))
                    pixels[y*n+x]=(alpha shl 24) or (if(value>0f)0xf2e2c4 else 0x181413)
                }
                val bitmap=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888)
                bitmap.setPixels(pixels,0,n,0,0,n,n)
                val c=Canvas(bitmap)
                val p=Paint(Paint.ANTI_ALIAS_FLAG)
                p.strokeCap=Paint.Cap.ROUND
                for(i in 0 until 115) {
                    val x=r.nextFloat()*n
                    val y=r.nextFloat()*n
                    val len=2f+r.nextFloat()*6f
                    p.strokeWidth=.55f+r.nextFloat()*.45f
                    p.color=((14+r.nextInt(16)) shl 24) or (if(i%3==0)0x241c16 else 0xf1e2c9)
                    c.drawLine(x,y,x+len,y+(r.nextFloat()-.5f)*3f,p)
                }
                fibers=bitmap
                return bitmap
            }
        }

        private fun drawWear(c: Canvas,r: RectF,unit: Float,p: Paint,seed: Int) {
            val rng=Random(seed.toLong())
            p.style=Paint.Style.STROKE
            p.strokeCap=Paint.Cap.ROUND
            for(i in 0 until 105){
                val x=r.left+rng.nextFloat()*r.width()
                val y=r.top+rng.nextFloat()*r.height()
                val edge=min(min(x-r.left,r.right-x),min(y-r.top,r.bottom-y))/unit
                if(edge>.18f&&i%3!=0)continue
                val alpha=10+rng.nextInt(if(edge<.10f)38 else 20)
                p.color=(alpha shl 24) or (if(i%4==0)0x241c1a else 0xd1bd8b)
                p.strokeWidth=max(.5f,unit*(.0014f+rng.nextFloat()*.0018f))
                val len=unit*(.008f+rng.nextFloat()*.025f)
                val dy=len*(rng.nextFloat()-.5f)*1.4f
                c.drawLine(x,y,x+len,y+dy,p)
            }
            p.style=Paint.Style.FILL
            p.alpha=255
        }

        private fun cornerOrnament(c: Canvas,p: Paint,color: Int) {
            p.color=color
            p.style=Paint.Style.FILL
            val triangle=Path().apply {
                moveTo(0f,0f);lineTo(.72f,0f)
                cubicTo(.45f,.08f,.20f,.42f,0f,.72f);close()
            }
            c.drawPath(triangle,p)
            p.style=Paint.Style.STROKE
            p.strokeWidth=.035f
            p.strokeCap=Paint.Cap.ROUND
            val curl=Path().apply {
                moveTo(.07f,.87f);cubicTo(.31f,.39f,.58f,.17f,.91f,.07f)
                moveTo(.18f,.52f);cubicTo(.20f,.21f,.45f,.20f,.48f,.34f)
                cubicTo(.51f,.49f,.33f,.54f,.30f,.39f)
            }
            c.drawPath(curl,p)
            p.style=Paint.Style.FILL
        }
    }
}

/** Artwork occupies its own bounded region, independent of message length or
 * attached character tokens. The same renderer supplies the editor swatches. */
internal class InfoArtworkView(private val host:MainActivity):View(host){
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var phrase=""
    private var symbol="auto"
    init{importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO}
    fun bind(message:String,id:String){
        phrase=message;symbol=InfoEngraving.normalizeChoice(id);contentDescription="Artwork: "+symbol;invalidate()
    }
    override fun onDraw(c:Canvas){
        if(symbol=="none")return
        val box=RectF(paddingLeft.toFloat(),paddingTop.toFloat(),(width-paddingRight).toFloat(),(height-paddingBottom).toFloat())
        if(box.isEmpty)return
        if(symbol=="auto"){
            val scale=min(box.width()*.5f,box.height()*.66f)
            c.save();c.translate(box.centerX(),box.centerY());c.scale(scale,scale)
            InfoEngraving.draw(c,paint,phrase,host)
            c.restore()
        }else InfoEngraving.drawSymbol(c,paint,host,symbol,box)
    }
}
