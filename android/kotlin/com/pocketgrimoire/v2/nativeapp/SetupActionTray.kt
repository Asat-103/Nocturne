package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams

/** Public script tools belong to Setup itself, not either of its switching pages.
 * The plate stays mounted, opaque and accessible while the sheet moves or changes tab.
 */
internal object SetupActionTray {
    @JvmStatic
    fun mount(host: MainActivity, parent: LinearLayout) = with(host) {
        parent.clipChildren = false
        parent.clipToPadding = false
        val plate = row().apply {
            tag = "setup-public-actions"
            gravity = Gravity.CENTER
            setBackground(bg(MainActivity.PANEL, MainActivity.LINE, 16f))
            setPadding(dp(5f), dp(5f), dp(5f), dp(5f))
            elevation = dp(4f).toFloat()
        }
        val compact = compactSetup()
        val actions = listOf(
            Triple("QR", "Public script QR", "scan-qr"),
            Triple("Sheet", "Open Script Sheet", "file-text"),
            Triple("Share", "Share script", "material:share")
        )
        actions.forEachIndexed { i, (label, description, glyph) ->
            val action = Runnable {
                // Resolve the current public script on tap, so changing an edition or
                // restoring a retained Setup never shares the old script or the private bag.
                when (i) {
                    0 -> ScriptTools.qrFromSetup(host, data, data.publicScript)
                    1 -> ScriptTools.openSetupSheet(host, data, data.publicScript)
                    else -> ScriptTools.share(host, data, data.publicScript)
                }
            }
            val button = pill(label, false, action).apply {
                tag = "setup-public-" + label.lowercase(java.util.Locale.ROOT)
                contentDescription = description
                text = label
                setPadding(dp(7f), dp(4f), dp(7f), dp(4f))
                includeFontPadding = false
                gravity = Gravity.CENTER
                setBackground(actionSurface(MainActivity.RAISED, 0, innerRadius(16f, 5f), MainActivity.TEXT))
                if (compact || sheetWidthEstimateDp() < 280) {
                    IconGlyph.apply(this, glyph, MainActivity.TEXT, 18, true)
                } else {
                    setCompoundDrawablesWithIntrinsicBounds(null, IconGlyph.drawable(host, glyph, MainActivity.TEXT, 17), null, null)
                    compoundDrawablePadding = dp(3f)
                }
                fitLine(this, 9f, 12f)
            }
            plate.addView(button, LayoutParams(0, if (compact) touchSize() else setupTouch(50), 1f).apply {
                if (i > 0) leftMargin = dp(5f)
            })
        }
        val width = minOf(dp(300f), dp(maxOf(180, sheetWidthEstimateDp() - 16).toFloat()))
        parent.addView(plate, LayoutParams(width, -2).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(1f)
            bottomMargin = dp(4f)
        })
    }
}
