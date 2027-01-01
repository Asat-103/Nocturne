package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.*
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

/** The sole Grimoire cover: the same authentic PocketGrimoire leaf-pattern
 * asset included since V8. Only the original bitmap's tone is adapted to the
 * current theme so its subtle pattern reads without masking the wordmark. */
internal object GrimCoverArtwork {
    const val DEFAULT = "original"
    private val legacyKeys = setOf(DEFAULT,"gothic","kintsugi","ritual","smoke")
    // Preserve validation compatibility with existing games and appearance backups;
    // the removed selectable artwork preference now always resolves to Original.
    @JvmStatic fun valid(value: String?) = value in legacyKeys
    @JvmStatic fun normalized(@Suppress("UNUSED_PARAMETER") value: String?) = DEFAULT

    internal class Face(host: MainActivity) : LinearLayout(host) {
        private val artwork = Renderer(host)
        init { orientation = VERTICAL; setWillNotDraw(false) }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            artwork.paint(canvas,width,height)
        }
    }

    internal class Layer(host: MainActivity) : View(host) {
        private val artwork = Renderer(host)
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            artwork.paint(canvas,width,height)
        }
    }

    @JvmStatic fun addTablet(host: MainActivity, safe: FrameLayout) {
        safe.addView(Layer(host).apply { tag = "grim-cover-art" }, 0, FrameLayout.LayoutParams(-1,-1))
    }

    class Renderer(context: Context) {
        private val host = context as? MainActivity
        private val source = try {
            context.assets.open("token/background-img3.webp").use{BitmapFactory.decodeStream(it)}
        } catch (_: Exception) { null }
        private val tile = source?.let { BitmapShader(it,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT) }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private var lastTone = 0
        private var colorFilter: ColorFilter? = null
        fun paint(canvas: Canvas,width: Int,height: Int) {
            if(width<2||height<2||tile==null)return
            val data=host?.data
            val texture=AppearanceDesign.texture(data?.surfaceTexture)
            val intensity=data?.textureIntensity?:50
            if(texture=="none"||intensity<=0)return
            val base=MainActivity.PANEL or 0xff000000.toInt()
            if(colorFilter==null||lastTone!=base){
                lastTone=base
                val amoled=Color.red(base)<9&&Color.green(base)<9&&Color.blue(base)<9
                val strength=if(amoled).35f else .60f
                val offset=29.86f*strength // mean luminance of unmodified source tile
                val r=Color.red(base).toFloat()+(if(amoled)10f else 0f)-offset
                val g=Color.green(base).toFloat()+(if(amoled)10f else 0f)-offset
                val b=Color.blue(base).toFloat()+(if(amoled)10f else 0f)-offset
                val kR=.2126f*strength;val kG=.7152f*strength;val kB=.0722f*strength
                colorFilter=ColorMatrixColorFilter(floatArrayOf(
                    kR,kG,kB,0f,r,kR,kG,kB,0f,g,kR,kG,kB,0f,b,0f,0f,0f,1f,0f))
            }
            val defaultIntensity=if(texture=="grain")50f else 30f
            paint.shader=tile;paint.colorFilter=colorFilter
            paint.alpha=(220f*intensity/defaultIntensity).toInt().coerceIn(0,255)
            canvas.drawRect(0f,0f,width.toFloat(),height.toFloat(),paint)
        }
        // Retain test/host ABI while legacy styles and phase have no effect.
        @Suppress("UNUSED_PARAMETER")
        fun draw(canvas:Canvas,w:Int,h:Int,cx:Float,cy:Float,style:String,phase:Float)=paint(canvas,w,h)
    }
}
