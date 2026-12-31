package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.widget.ImageView
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.util.EnumMap
import kotlin.math.roundToInt

/** Local, standards-preserving QR presentation. No payload logging or storage. */
object ThemedQr {
    private val PAPER = 0xfffff9e9.toInt()
    private const val QUIET = 4
    private const val RIM = 3

    @JvmStatic @Throws(WriterException::class) fun encode(payload: String): BitMatrix {
        val hints = EnumMap<EncodeHintType,Any>(EncodeHintType::class.java)
        hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.M
        hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
        hints[EncodeHintType.MARGIN] = QUIET
        return QRCodeWriter().encode(payload,BarcodeFormat.QR_CODE,1,1,hints)
    }

    @JvmStatic fun mix(a: Int,b: Int,weight: Float) = Color.rgb(
        (Color.red(a)*(1-weight)+Color.red(b)*weight).roundToInt(),
        (Color.green(a)*(1-weight)+Color.green(b)*weight).roundToInt(),
        (Color.blue(a)*(1-weight)+Color.blue(b)*weight).roundToInt())

    @JvmStatic fun ink(accent: Int) = mix(0xff16101d.toInt(),accent,.16f)

    @JvmStatic fun render(matrix: BitMatrix,pixels: Int,accent: Int): Bitmap {
        val count = matrix.width
        require(count == matrix.height) { "Square QR required" }
        val size = maxOf(count,minOf(2048,pixels))
        // The ornamental rim may never steal a pixel from a dense QR.
        var scale = maxOf(1,size/(count+2*RIM))
        val framed = size >= count+2*RIM && size/(count+2*RIM) >= maxOf(1,size/count)-1
        if (!framed) scale = maxOf(1,size/count)
        val data = count*scale
        val offset = (size-data)/2
        val image = Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
        image.eraseColor(PAPER)
        val c = Canvas(image)
        val p = Paint().apply { isAntiAlias=false; color=ink(accent) }
        for (y in 0 until count) for (x in 0 until count) if (matrix.get(x,y)) c.drawRect(
            (offset+x*scale).toFloat(),(offset+y*scale).toFloat(),
            (offset+(x+1)*scale).toFloat(),(offset+(y+1)*scale).toFloat(),p)
        if (framed && offset >= 2*scale) {
            // Quiet region remains untouched and pale ornament cannot resemble finder blocks.
            p.color = mix(PAPER,accent,.32f); p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f,scale*.22f)
            val inset = maxOf(1f,offset*.28f)
            c.drawRect(inset,inset,size-inset,size-inset,p)
            p.style = Paint.Style.FILL; p.color = mix(PAPER,accent,.51f)
            val corner = maxOf(scale*2f,minOf(offset*1.12f,size*.075f))
            val t = maxOf(1f,scale*.38f)
            c.drawRect(inset,inset,inset+corner,inset+t,p); c.drawRect(inset,inset,inset+t,inset+corner,p)
            c.drawRect(size-inset-corner,inset,size-inset,inset+t,p); c.drawRect(size-inset-t,inset,size-inset,inset+corner,p)
            c.drawRect(inset,size-inset-t,inset+corner,size-inset,p); c.drawRect(inset,size-inset-corner,inset+t,size-inset,p)
            c.drawRect(size-inset-corner,size-inset-t,size-inset,size-inset,p); c.drawRect(size-inset-t,size-inset-corner,size-inset,size-inset,p)
        }
        return image
    }

    @JvmStatic @Throws(WriterException::class) fun image(context: Context,payload: String,pixels: Int,description: String): ImageView =
        NativeImage(context,encode(payload),pixels,description,MainActivity.GOLD)

    private class NativeImage(context: Context,private val matrix: BitMatrix?, pixels: Int, description: String,private val accent: Int): ImageView(context) {
        private var rendered = 0
        init {
            scaleType = ScaleType.FIT_CENTER
            contentDescription = description
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
            bind(pixels)
        }
        private fun bind(size: Int) {
            if (size == rendered || size <= 0) return
            rendered = size
            setImageBitmap(render(matrix ?: return,size,accent))
            (drawable as? BitmapDrawable)?.isFilterBitmap = false
        }
        override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
            super.onSizeChanged(w,h,oldw,oldh)
            if (matrix != null) bind(minOf(w,h))
        }
    }
}
