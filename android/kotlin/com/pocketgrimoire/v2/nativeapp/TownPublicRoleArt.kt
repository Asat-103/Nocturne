package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Collections
import kotlin.math.roundToInt

/** Cache-only bridge for public art from a selected saved script. No private roles or fetch. */
object TownPublicRoleArt {
    private const val MAX_EDGE = 320
    private const val MAX_BYTES = 512*1024
    private const val MAX_TOTAL = 8*1024*1024
    private val ID = Regex("[A-Za-z0-9_:-]{1,120}")
    data class Snapshot(private val artwork: Map<String, ByteArray>, private val missing: Int) {
        fun images() = artwork
        fun unavailable() = missing
    }

    @JvmStatic fun collect(app: Context, script: JSONArray?, official: Set<String>): Snapshot {
        val out = LinkedHashMap<String,ByteArray>()
        if (script == null) return Snapshot(out,0)
        var missing = 0
        var total = 0
        for (i in 0 until minOf(script.length(),121)) {
            val role = script.optJSONObject(i) ?: continue
            val id = role.optString("id")
            if (id == "_meta" || id in official || !ID.matches(id)) continue
            var ref = role.opt("image")
            if (ref == null || ref === JSONObject.NULL) ref = role.opt("art")
            if (ref == null || ref === JSONObject.NULL || ref == "" || ref is JSONArray && ref.length() == 0) continue
            var bitmap: Bitmap? = null
            var scaled: Bitmap? = null
            try {
                bitmap = HomebrewCatalog.durableArtBitmap(app,role)
                check(bitmap != null && !bitmap.isRecycled) { "Artwork couldn't be saved" }
                val ratio = minOf(1f,MAX_EDGE.toFloat()/maxOf(bitmap.width,bitmap.height))
                scaled = if (ratio == 1f) bitmap else Bitmap.createScaledBitmap(bitmap,
                    maxOf(1,(bitmap.width*ratio).roundToInt()),maxOf(1,(bitmap.height*ratio).roundToInt()),true)
                val bytes = ByteArrayOutputStream()
                val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP
                check(scaled.compress(format,95,bytes) && bytes.size() in 20..MAX_BYTES && total+bytes.size() <= MAX_TOTAL) { "Artwork unavailable" }
                val encoded = bytes.toByteArray()
                out[id] = encoded
                total += encoded.size
            } catch (_: RuntimeException) {
                missing++
            } finally {
                if (scaled != null && scaled !== bitmap) scaled.recycle()
                if (bitmap != null && !bitmap.isRecycled) bitmap.recycle()
            }
        }
        return Snapshot(Collections.unmodifiableMap(out),missing)
    }
}
