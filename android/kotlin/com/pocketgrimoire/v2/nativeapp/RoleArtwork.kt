package com.pocketgrimoire.v2.nativeapp

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import java.net.URI
import java.util.WeakHashMap
import java.util.concurrent.Executors
import org.json.JSONObject

/** Main-thread registry. A role can come from an unsaved script, a panel or a board. */
internal object RoleArtwork {
    private val main = Handler(Looper.getMainLooper())
    private val workers = Executors.newFixedThreadPool(4) { job ->
        Thread(job, "Nocturne artwork").apply { isDaemon = true }
    }
    private val pending = mutableMapOf<String, WeakHashMap<View, Boolean>>()
    private val bindings = WeakHashMap<View, String>()

    @JvmStatic fun unbind(view: View) {
        bindings.remove(view)?.let { pending[it]?.remove(view) }
    }

    @JvmStatic fun watch(view: View, data: GrimoireData, role: GrimoireData.Role?) {
        if (role != null && !data.official.containsKey(role.id)) bind(view, data, role.raw)
        else if (view is ImageView) unbind(view)
    }

    @JvmStatic fun bind(view: View, data: GrimoireData, definition: JSONObject?) {
        // A board token may legitimately watch both a real role and a shown role.
        val single = view is ImageView || view is HomebrewArtCache.Preview
        if (single) unbind(view)
        if (definition == null) return
        val uri = HomebrewCatalog.firstTrustedArt(definition) ?: return
        val key = uri.toString()
        val cache = HomebrewArtCache.get(data.context)
        val hit = cache.hit(key) ?: HomebrewCatalog.memoryArt(key)
        if (hit != null) {
            show(view, hit)
            return
        }
        if (single) bindings[view] = key
        pending[key]?.let {
            it[view] = single
            return
        }
        val targets = WeakHashMap<View, Boolean>()
        targets[view] = single
        pending[key] = targets
        workers.execute {
            val bitmap = load(data, definition, uri, cache)
            main.post {
                pending.remove(key)
                for ((target, exclusive) in targets) {
                    if (exclusive && bindings[target] != key) continue
                    if (exclusive) bindings.remove(target)
                    if (bitmap != null) show(target, bitmap)
                }
            }
        }
    }

    private fun load(data: GrimoireData, definition: JSONObject, uri: URI, cache: HomebrewArtCache): Bitmap? {
        try {
            HomebrewCatalog.cachedArt(data.context, definition)?.let { return it }
            if (uri.host != "menagerie.towerrangers.net") return cache.load(uri.toString(), true)
            HomebrewCatalog(data).retainArtUri(uri).get()
            return HomebrewCatalog.cachedArt(data.context, definition)
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (_: Exception) {
            // Leave the fallback intact. A later bind can retry.
        }
        return null
    }

    private fun show(view: View, bitmap: Bitmap) {
        when (view) {
            is ImageView -> view.setImageBitmap(bitmap)
            is HomebrewArtCache.Preview -> view.ready(bitmap, false)
            else -> view.invalidate()
        }
    }
}
