package com.pocketgrimoire.v2.nativeapp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import java.util.WeakHashMap

/** Shared physical token skin; uses the existing exact private-use materials.
 * The (possibly absent) decoded images are pinned per live model, not per seat.
 * This knows nothing about actual/perceived roles or who can see a token. */
object PhysicalTokenSkin {
    private val reminderGrade = ColorMatrixColorFilter(ColorMatrix().apply {
        setSaturation(.68f)
        val gain = ColorMatrix().apply { setScale(.78f, .78f, .78f, 1f) }
        postConcat(gain)
    })

    private val skins = WeakHashMap<GrimoireData, HashMap<String, Bitmap?>>()
    @Synchronized private fun material(data: GrimoireData, name: String): Bitmap? {
        val images = skins.getOrPut(data) { HashMap() }
        // A missing optional material is intentionally cached as null, as before.
        if (images.containsKey(name)) return images[name]
        return data.image("token/nocturne-$name.webp").also { images[name] = it }
    }

    private data class Placement(val left: Float, val top: Float, val right: Float, val bottom: Float)
    private fun placement(x: Int, y: Int, right: Int, bottom: Int) =
        Placement(x / 500f, y / 500f, right / 500f, bottom / 500f)

    // Immutable, normalized placements; no new leaf arrays during a board frame.
    private val placements = mapOf(
        "top-1" to placement(234, 0, 265, 85),
        "top-2" to placement(210, 0, 291, 85),
        "top-3" to placement(185, 0, 314, 84),
        "top-4" to placement(163, 0, 331, 85),
        "top-5" to placement(143, 0, 351, 84),
        "top-6" to placement(129, 0, 370, 84),
        "first" to placement(0, 210, 97, 300),
        "other" to placement(422, 194, 500, 289),
        "setup" to placement(401, 308, 483, 429)
    )
    // Each render thread owns its scratch rect. Canvas consumes the coordinates
    // synchronously, so a mutable bounds object cannot leak between draw calls.
    private val bounds = object : ThreadLocal<RectF>() {
        override fun initialValue() = RectF()
    }

    @JvmStatic fun paint(data: GrimoireData, canvas: Canvas, paint: Paint,
                        name: String, x: Float, y: Float, radius: Float): Boolean {
        val bitmap = material(data, name) ?: return false
        paint.shader = null
        paint.alpha = 255
        val previousFilter = paint.colorFilter
        if (name == "reminder") paint.colorFilter = reminderGrade
        val rect = bounds.get()!!
        rect.set(x - radius, y - radius, x + radius, y + radius)
        canvas.drawBitmap(bitmap, null, rect, paint)
        paint.colorFilter = previousFilter
        return true
    }

    @JvmStatic fun overlay(data: GrimoireData, canvas: Canvas, paint: Paint,
                          name: String, x: Float, y: Float, radius: Float): Boolean {
        val bitmap = material(data, name) ?: return false
        val p = placements[name] ?: return false
        val left = x - radius
        val top = y - radius
        val diameter = 2f * radius
        paint.shader = null
        paint.alpha = 255
        val rect = bounds.get()!!
        rect.set(left + diameter * p.left, top + diameter * p.top,
            left + diameter * p.right, top + diameter * p.bottom)
        canvas.drawBitmap(bitmap, null, rect, paint)
        return true
    }
}
