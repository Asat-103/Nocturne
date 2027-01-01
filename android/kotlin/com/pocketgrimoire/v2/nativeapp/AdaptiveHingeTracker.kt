@file:Suppress("EXPOSED_PARAMETER_TYPE")

package com.pocketgrimoire.v2.nativeapp

import android.graphics.Rect
import android.util.Log
import androidx.core.util.Consumer
import androidx.window.java.layout.WindowInfoTrackerCallbackAdapter
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo

/** Real Jetpack WindowManager callback; vendor extension absence gives a continuous window. */
class AdaptiveHingeTracker(private val host: MainActivity) {
    private var tracker: WindowInfoTrackerCallbackAdapter? = null
    private var registered = false
    @JvmField val consumer = Consumer<WindowLayoutInfo> { changed(it) }

    fun start() {
        if (registered) return
        try {
            val adapter = WindowInfoTrackerCallbackAdapter(WindowInfoTracker.getOrCreate(host))
            tracker = adapter
            adapter.addWindowLayoutInfoListener(host, { host.runOnUiThread(it) }, consumer)
            registered = true
        } catch (failure: RuntimeException) {
            unavailable(failure)
        } catch (failure: LinkageError) {
            unavailable(failure)
        }
    }

    private fun unavailable(failure: Throwable) {
        tracker = null
        registered = false
        Log.w("NocturneWindow", "WindowManager feature service unavailable", failure)
        host.receiveWindowHinge(null)
    }

    fun stop() {
        if (registered) try {
            tracker?.removeWindowLayoutInfoListener(consumer)
        } catch (_: RuntimeException) {
        } catch (_: LinkageError) {
        }
        registered = false
        tracker = null
    }

    fun registered() = registered

    private fun changed(info: WindowLayoutInfo) {
        val separating = info.displayFeatures.asSequence().filterIsInstance<FoldingFeature>()
            .filter { it.isSeparating || it.occlusionType == FoldingFeature.OcclusionType.FULL }
            .map { Rect(it.bounds) }
            .maxByOrNull { maxOf(it.width(), it.height()) }
        host.receiveWindowHinge(separating)
    }
}
