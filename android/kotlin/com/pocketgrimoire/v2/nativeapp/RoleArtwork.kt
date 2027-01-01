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
import org.json.JSONArray
import java.util.concurrent.CompletableFuture

/** Main-thread registry. A role can come from an unsaved script, a panel or a board. */
internal object RoleArtwork {
    private val main = Handler(Looper.getMainLooper())
    private val workers = Executors.newFixedThreadPool(6) { job ->
        Thread(job, "Nocturne artwork").apply { isDaemon = true }
    }
    private data class Target(val exclusive:Boolean,val traveller:Boolean)
    private val pending = mutableMapOf<String, WeakHashMap<View, Target>>()
    private val bindings = WeakHashMap<View, String>()
    private data class ActiveWarm(val keys: List<String>, val started: Long, val task: CompletableFuture<Int>)
    private val activeWarm = WeakHashMap<GrimoireData, ActiveWarm>()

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
        val key = HomebrewArtCache.canonicalOriginal(uri.toString())
        val traveller=definition.optString("team")=="traveller"
        val cache = HomebrewArtCache.get(data.context)
        val full = HomebrewCatalog.memoryArt(uri.toString())
        if (full != null) { show(view, full,traveller); return }
        val preview = cache.hit(key)
        val retaining = HomebrewCatalog(data).pendingRetention(uri)
        if (preview != null) { show(view, preview,traveller); return }
        if (single) bindings[view] = key
        pending[key]?.let {
            it[view] = Target(single,traveller)
            return
        }
        val targets = WeakHashMap<View, Target>()
        targets[view] = Target(single,traveller)
        pending[key] = targets
        fun finish(bitmap: Bitmap?) {
            main.post {
                pending.remove(key)
                for ((target, binding) in targets) {
                    if (binding.exclusive && bindings[target] != key) continue
                    if (binding.exclusive) bindings.remove(target)
                    if (bitmap != null) show(target, bitmap,binding.traveller)
                }
            }
        }
        // Visible script art should not queue behind durable saves. The source's
        // tiny thumbnail is shared with discovery and preexisting cached art.
        // If that fails, retention may still provide the full-size image.
        workers.execute {
            val bitmap=load(data,definition,uri,cache)
            if(bitmap!=null||retaining==null)finish(bitmap)
            else retaining.whenComplete { _, _ -> workers.execute { finish(load(data,definition,uri,cache)) } }
        }
    }

    /** Selected scripts, including unsaved active games, retain their own checked art.
     * Work is bounded by the catalogue executor and does not block UI or reveal. */
    @JvmStatic fun prewarmScript(data: GrimoireData, script: JSONArray?): CompletableFuture<Int> =
        HomebrewCatalog(data).retainScriptArt(script)

    /** Central entry from hydrated game state, including restore and archive/undo.
     * Repeated loads of the same roster share a pending job and skip successful jobs. */
    @JvmStatic @Synchronized fun prewarmActive(data: GrimoireData, script: JSONArray?) {
        if (script == null) { activeWarm.remove(data); return }
        val keys = (0 until minOf(250, script.length())).mapNotNull { index ->
            val role = script.optJSONObject(index) ?: return@mapNotNull null
            if (data.official.containsKey(role.optString("id"))) null else HomebrewCatalog.firstTrustedArt(role)?.toString()
        }.distinct().sorted()
        if (keys.isEmpty()) { activeWarm.remove(data); return }
        val now = android.os.SystemClock.elapsedRealtime()
        val previous = activeWarm[data]
        if (previous != null && previous.keys == keys) {
            if (!previous.task.isDone || now - previous.started < 30_000L) return
            if (!previous.task.isCompletedExceptionally && previous.task.getNow(-1) == 0) return
        }
        try { activeWarm[data] = ActiveWarm(keys, now, prewarmScript(data, script)) }
        catch (_: RuntimeException) { /* Artwork cannot prevent opening a saved game. */ }
    }

    private fun load(data: GrimoireData, definition: JSONObject, uri: URI, cache: HomebrewArtCache): Bitmap? {
        try {
            HomebrewCatalog.cachedArt(data.context, definition)?.let { return it }
            if (uri.host != "menagerie.towerrangers.net") return cache.loadRolePreview(uri)
            HomebrewCatalog(data).retainArtUri(uri).get()
            return HomebrewCatalog.cachedArt(data.context, definition)
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (_: Exception) {
            // Leave the fallback intact. A later bind can retry.
        }
        return null
    }

    private fun show(view: View, bitmap: Bitmap,traveller:Boolean) {
        when (view) {
            is ImageView -> {
                view.setImageBitmap(if(traveller)TravellerArt.split(bitmap,null,null)else bitmap)
                (view.drawable as? android.graphics.drawable.BitmapDrawable)?.apply{isFilterBitmap=true;setAntiAlias(true)}
                ArtworkDesaturation.refreshedArt(view)
            }
            is HomebrewArtCache.Preview -> view.ready(if(traveller)TravellerArt.split(bitmap,null,null)else bitmap, false)
            else -> view.invalidate()
        }
    }
}

