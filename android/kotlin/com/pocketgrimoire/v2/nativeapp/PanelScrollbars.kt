package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.ScrollView
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Every vertical panel scrolls in its own inset gutter, never over card text.
 * On API 29+ the real Android scrollbar receives a theme-coloured rounded drawable.
 * The main ScrollView also draws the same thumb itself on API 26–28.
 */
internal object PanelScrollbars {
    private fun units(view: View, n: Float) =
        max(1, (n * view.resources.displayMetrics.density).roundToInt())

    private fun thumbColor() = MainActivity.blend(MainActivity.MUTED, MainActivity.GOLD, .32f)
    private fun trackColor() = (MainActivity.MUTED and 0x00ffffff) or 0x22000000

    private fun round(color: Int): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = 999f }

    @JvmStatic
    fun gutterPx(view: View): Int = units(view, 8f)

    @JvmStatic
    fun create(context: Context): ScrollView = PanelScrollView(context).also { style(it) }

    @JvmStatic
    fun applyTree(root: View) {
        if (root is ScrollView || root is AbsListView) style(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) applyTree(root.getChildAt(i))
    }

    @JvmStatic
    fun style(view: View) {
        val gutter = gutterPx(view)
        if (Build.VERSION.SDK_INT < 29 && view is PanelScrollView) {
            view.configureLegacy(gutter)
            return
        }
        view.scrollBarStyle = View.SCROLLBARS_INSIDE_INSET
        view.scrollBarSize = gutter
        view.isVerticalScrollBarEnabled = true
        view.isScrollbarFadingEnabled = false
        if (Build.VERSION.SDK_INT >= 29) {
            val inset = units(view, 1f)
            view.verticalScrollbarThumbDrawable = InsetDrawable(round(thumbColor()), inset, inset, inset, inset)
            view.verticalScrollbarTrackDrawable = InsetDrawable(round(trackColor()), inset, inset, inset, inset)
        }
    }

    @JvmStatic
    internal fun legacyThumbColor(): Int = thumbColor()
    @JvmStatic
    internal fun legacyTrackColor(): Int = trackColor()
}

/** Custom drawing only for Android versions predating drawable setter APIs.
 * Existing panel padding remains intact; repeated style calls cannot add another gutter.
 */
private class PanelScrollView(context: Context) : ScrollView(context) {
    private var gutter = 0
    private var appliedEnd = -1
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape = RectF()

    fun configureLegacy(width: Int) {
        isVerticalScrollBarEnabled = false
        gutter = width
        val end = paddingEnd
        if (end != appliedEnd) {
            appliedEnd = end + gutter
            setPaddingRelative(paddingStart, paddingTop, appliedEnd, paddingBottom)
        }
        invalidate()
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        if (Build.VERSION.SDK_INT < 29 && gutter > 0) invalidate()
    }

    override fun onDrawForeground(canvas: Canvas) {
        super.onDrawForeground(canvas)
        if (Build.VERSION.SDK_INT >= 29 || gutter <= 0) return
        val range = computeVerticalScrollRange()
        val extent = computeVerticalScrollExtent()
        if (range <= extent || extent <= 0 || width <= 0 || height <= 0) return
        val inset = max(1f, resources.displayMetrics.density)
        val start = scrollY + paddingTop + inset
        val end = scrollY + height - paddingBottom - inset
        if (end <= start) return
        val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
        val x = scrollX + if (rtl) inset else width - gutter + inset
        val right = scrollX + if (rtl) gutter - inset else width - inset
        if (right <= x) return
        val radius = (right - x) / 2f
        shape.set(x, start, right, end)
        brush.color = PanelScrollbars.legacyTrackColor()
        canvas.drawRoundRect(shape, radius, radius, brush)
        val track = end - start
        val thumb = min(track, max(12 * inset, track * extent.toFloat() / range))
        val offset = computeVerticalScrollOffset().coerceIn(0, range - extent)
        val top = start + (track - thumb) * offset / (range - extent)
        shape.set(x, top, right, top + thumb)
        brush.color = PanelScrollbars.legacyThumbColor()
        canvas.drawRoundRect(shape, radius, radius, brush)
    }
}
