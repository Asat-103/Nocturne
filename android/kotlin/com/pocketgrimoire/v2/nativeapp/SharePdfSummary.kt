package com.pocketgrimoire.v2.nativeapp

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.TextView

/** Compact labelled export choices. The three chips are a single expandable control,
 * while the actual native segmented settings remain in PdfExportOptions.
 */
internal class SharePdfSummary(private val host: MainActivity, showOptions: Runnable) : LinearLayout(host) {
    private val values = ArrayList<TextView>()
    private val arrow = ImageView(host).apply { scaleType = ImageView.ScaleType.CENTER }
    private val referenceNote = host.text("",11f,MainActivity.MUTED,false)
    private val compact = ScriptTools.shortLandscape(host)
    private fun unit(n: Float): Int = if (compact) kotlin.math.round(n * resources.displayMetrics.density).toInt() else host.dp(n)
    init {
        orientation = if (compact) HORIZONTAL else VERTICAL
        if (compact) gravity = Gravity.CENTER_VERTICAL
        tag = "share-pdf-summary"
        setBackground(host.bg(MainActivity.SURFACE, MainActivity.LINE, 14f))
        setPadding(unit(6f), unit(5f), unit(6f), unit(6f))
        isClickable = true
        isFocusable = true
        contentDescription = "Customize Export Options"
        setOnClickListener { host.haptic(); showOptions.run() }
        host.pressFeedback(this)
        val header = host.row().apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        val title = host.text(if (compact) "Export\nOptions" else "Export Options", 12f, MainActivity.GOLD, false).apply {
            typeface = AppTypography.bold(host, host.data.bodyFont)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(unit(4f), 0, 0, 0)
        }
        if (compact) {
            title.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            host.fitTwoLines(title, 9f, 12f)
            addView(title, LayoutParams(unit(64f), unit(44f)))
        } else {
            header.addView(title, LayoutParams(0, unit(21f), 1f))
            header.addView(arrow, LayoutParams(unit(24f), unit(23f)))
            addView(header, LayoutParams(-1, unit(23f)).apply { bottomMargin = unit(4f) })
        }

        val strip = host.row().apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        listOf("Output", "Theme", "Style").forEachIndexed { i, category ->
            val chip = host.vertical().apply {
                gravity = Gravity.CENTER
                setBackground(host.innerBg(MainActivity.PANEL, MainActivity.LINE, 14f, 6f))
                setPadding(unit(3f), unit(3f), unit(3f), unit(3f))
            }
            val label = host.text(category, 10f, MainActivity.MUTED, false).apply {
                gravity = Gravity.CENTER
                host.fitLine(this, 8f, 10f)
            }
            val value = host.text("", 13f, MainActivity.TEXT, false).apply {
                tag = "share-pdf-value-${category.lowercase(java.util.Locale.ROOT)}"
                typeface = AppTypography.bold(host, host.data.bodyFont)
                gravity = Gravity.CENTER
                host.fitLine(this, 9f, 13f)
            }
            chip.addView(label, LayoutParams(-1, unit(15f)))
            chip.addView(value, LayoutParams(-1, unit(22f)))
            values.add(value)
            strip.addView(chip, LayoutParams(0, unit(44f), 1f).apply { if (i > 0) leftMargin = unit(4f) })
        }
        if (compact) {
            addView(strip, LayoutParams(0, -2, 1f))
            addView(arrow, LayoutParams(unit(24f), unit(44f)))
        } else {addView(strip, LayoutParams(-1, -2));addView(referenceNote, LayoutParams(-1,-2).apply{topMargin=unit(4f);leftMargin=unit(4f)})}
    }

    fun update(selection: PdfExportOptions.Selection, expanded: Boolean) {
        val output = if (selection.print()) "Print" else "Digital"
        val theme = if (selection.theme == "amoled") "AMOLED" else selection.theme.replaceFirstChar { it.uppercaseChar() }
        val style = selection.style.replaceFirstChar { it.uppercaseChar() }
        val labels = listOf(output, theme, style)
        val glyphs = listOf(
            if (selection.print()) "book-open" else "file-text",
            when (selection.theme) { "light" -> "sun"; "dark" -> "moon"; else -> "moon-star" },
            if (selection.style == "fancy") "sparkles" else "layout-grid"
        )
        labels.forEachIndexed { i, label ->
            values[i].text = label
            IconGlyph.apply(values[i], glyphs[i], MainActivity.TEXT, 15, true)
            values[i].contentDescription = label
        }
        arrow.setImageDrawable(IconGlyph.drawable(host, if (expanded) "chevron-up" else "chevron-down", MainActivity.GOLD, 18))
        val refs = listOfNotNull("Player + Storyteller", "First Night".takeIf { selection.firstNight }, "Other Nights".takeIf { selection.otherNights })
        referenceNote.text = refs.joinToString(" · ")
        referenceNote.visibility = View.VISIBLE
        if (android.os.Build.VERSION.SDK_INT >= 30) stateDescription = "$output, $theme, $style, ${refs.joinToString(", ")}, ${if (expanded) "expanded" else "collapsed"}"
    }
}

/** Two independent JSON actions share one divided tactile surface. */
internal object ShareActions {
    @JvmStatic
    fun json(host: MainActivity, label: String, description: String, glyph: String, action: Runnable): TextView =
        host.pill(label, false, action).apply {
            text = label
            contentDescription = description
            gravity = Gravity.CENTER
            setPadding(host.dp(3f), host.dp(4f), host.dp(3f), host.dp(4f))
            background = host.actionSurface(Color.TRANSPARENT, 0, 0f, MainActivity.TEXT)
            setCompoundDrawables(null, IconGlyph.drawable(host, glyph, MainActivity.TEXT, 14), null, null)
            compoundDrawablePadding = host.dp(2f)
            host.fitLine(this, 8.5f, 11.5f)
        }

    fun jsonGroup(host: MainActivity, copy: TextView, share: TextView): LinearLayout = host.row().apply {
        tag = "share-json-group"
        gravity = Gravity.CENTER_VERTICAL
        background = host.bg(MainActivity.RAISED, MainActivity.LINE, 10f)
        clipToOutline = true
        addView(copy, LayoutParams(0, -1, 1f))
        addView(View(host).apply {
            tag = "share-json-divider"
            setBackgroundColor(MainActivity.LINE)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(maxOf(1, host.dp(1f)), -1).apply {
            topMargin = host.dp(7f)
            bottomMargin = host.dp(7f)
        })
        addView(share, LayoutParams(0, -1, 1f))
    }
}
