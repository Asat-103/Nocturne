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
    private const val QUIET = 4
    private const val RIM = 2
    const val MAX_DISPLAY_DP = 300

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

    /** The actual app accent is used unchanged whenever it has reliable contrast.
     * Quiet modules remain a solid surface in either polarity. */
    @JvmStatic fun ink(accent:Int,background:Int):Int = AppearanceDesign.ensureContrast(accent,background,4.7)
    @JvmStatic fun ink(accent:Int):Int = ink(accent,MainActivity.BG)
    @JvmStatic fun render(matrix:BitMatrix,pixels:Int,accent:Int):Bitmap = render(matrix,pixels,accent,MainActivity.BG)
    @JvmStatic fun render(matrix:BitMatrix,pixels:Int,accent:Int,background:Int):Bitmap {
        val count=matrix.width
        require(count==matrix.height){"Square QR required"}
        val size=maxOf(count,minOf(2048,pixels))
        // Encoder already contributes the mandatory four-module quiet zone.
        // Reserve an additional two modules per side when the pixel count permits it.
        val paddedScale=size/(count+2*RIM)
        val scale=maxOf(1,paddedScale)
        val data=count*scale
        val offset=(size-data)/2
        val image=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
        image.eraseColor(background)
        val c=Canvas(image)
        val p=Paint().apply{isAntiAlias=false;color=ink(accent,background)}
        for(y in 0 until count)for(x in 0 until count)if(matrix.get(x,y))c.drawRect(
            (offset+x*scale).toFloat(),(offset+y*scale).toFloat(),
            (offset+(x+1)*scale).toFloat(),(offset+(y+1)*scale).toFloat(),p)
        return image
    }

    @JvmStatic @Throws(WriterException::class) fun image(context: Context,payload: String,pixels: Int,description: String): ImageView =
        NativeImage(context,encode(payload),pixels,description,MainActivity.GOLD,MainActivity.BG)

    private class NativeImage(context: Context,private val matrix: BitMatrix?, pixels: Int, description: String,private val accent: Int,private val background:Int): ImageView(context) {
        private var rendered = 0
        private var alternate = false
        private val sizeCap = (MAX_DISPLAY_DP * resources.displayMetrics.density).roundToInt()
        init {
            // Native pixels are centered rather than filling huge weighted tablet wells.
            scaleType = ScaleType.CENTER
            contentDescription = description
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
            tooltipText = "Switch QR contrast"
            setOnClickListener { alternate=!alternate; val prior=rendered; rendered=0; bind(prior) }
            bind(minOf(pixels,sizeCap))
        }
        private fun bind(size: Int) {
            if (size == rendered || size <= 0) return
            rendered = size
            val bitmap=if(alternate)render(matrix ?: return,size,background,ink(accent,background)) else render(matrix ?: return,size,accent,background)
            bitmap.density=resources.displayMetrics.densityDpi
            setImageBitmap(bitmap)
            (drawable as? BitmapDrawable)?.isFilterBitmap = false
        }
        override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
            super.onSizeChanged(w,h,oldw,oldh)
            if (matrix != null) bind(minOf(w,h,sizeCap))
        }
    }
}
