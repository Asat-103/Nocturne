package com.pocketgrimoire.v2.nativeapp

import kotlin.math.min

/** Version-one saves retain their original names and exact three radius factors.
 * The fourth stop keeps nested cards shaped rather than circular, while action
 * buttons use a bounded capsule based on their real measured dimensions. */
object CornerStyles {
    @JvmField val KEYS = arrayOf("square", "soft", "rounded", "pill")
    @JvmField val LABELS = arrayOf("Square", "Soft", "Rounded", "Pill")
    @JvmStatic fun valid(style: String?): Boolean = style in KEYS
    @JvmStatic fun normalized(style: String?): String = if(valid(style)) style!! else "rounded"
    @JvmStatic fun factor(style: String?): Float = when(normalized(style)) {
        "square" -> 0f
        "soft" -> .4f
        "pill" -> 1.55f
        else -> 1f
    }
    @JvmStatic fun cardRadius(style: String?, nominal: Float): Float = CornerMath.safe(nominal)*factor(style)
    @JvmStatic fun nominalButtonRadius(style: String?, nominal: Float): Float =
        if(style == "pill" && nominal > 0f) 10000f else nominal
    @JvmStatic fun cap(radius: Float, width: Float, height: Float): Float =
        min(CornerMath.safe(radius), min(CornerMath.safe(width), CornerMath.safe(height))*.5f)
    @JvmStatic fun previewButtonRadius(style: String?, nominal: Float, width: Float, height: Float): Float =
        cap(cardRadius(style, nominalButtonRadius(style, nominal)), width, height)
}
