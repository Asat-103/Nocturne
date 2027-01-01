package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.view.View

/** Historical village church etching (Augustin Hirschvogel, 1545), bundled ink-only plate.
 * See assets/historical-ink/SOURCES.txt for source, rights and image preparation. */
class TownMeetupMark(context: Context, color: Int) : View(context) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val plate: Bitmap? = try {
        if (context is MainActivity) context.data.image("historical-ink/town.webp")
        else context.assets.open("historical-ink/town.webp").use { BitmapFactory.decodeStream(it) }
    } catch (_: Exception) { null }
    private val target = RectF()

    init {
        tag = "town-engraving"
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
        ink.colorFilter = PorterDuffColorFilter(color or 0xff000000.toInt(), PorterDuff.Mode.SRC_IN)
        ink.alpha = 200
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bitmap = plate ?: return
        if (width <= 0 || height <= 0) return
        val scale = minOf(width * .97f / bitmap.width, height * .96f / bitmap.height)
        val w = bitmap.width * scale
        val h = bitmap.height * scale
        target.set((width-w)*.5f, (height-h)*.5f, (width+w)*.5f, (height+h)*.5f)
        canvas.drawBitmap(bitmap, null, target, ink)
    }
}
