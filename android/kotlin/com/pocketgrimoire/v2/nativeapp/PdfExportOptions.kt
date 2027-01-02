package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.os.Build
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/** Shared per-export choice; changes here never alter the user's stored defaults. */
internal class PdfExportOptions(initial: Selection) {
    companion object {
        @JvmField val THEMES = arrayOf("light","dark","amoled")
        @JvmField val STYLES = arrayOf("simple","fancy")
        @JvmField val OUTPUTS = arrayOf("digital","print")

        @JvmStatic
        fun choice(allowed: Array<String>, value: String?, fallback: String): String =
            if (value != null && value in allowed) value else fallback

        @JvmStatic
        fun digital(data: GrimoireData) = Selection(data.pdfTheme, data.pdfStyle, "digital")

        @JvmStatic
        fun defaultControls(host: MainActivity, panel: LinearLayout) {
            host.sectionSubheading(panel, "Default layout")
            val note = host.text("", 12f, MainActivity.MUTED, false)
            val themes = host.vertical()
            val printLight = host.text("Light · print-friendly", 13f, MainActivity.GOLD, true)
            val refresh = Runnable {
                val print = host.data.pdfOutput == "print"
                note.text = if (print) "Light mode saves ink. The other-night icons are inverted for turning the sheet." else "Both script sheets are included, with optional detailed night order pages."
                themes.visibility = if (print) View.GONE else View.VISIBLE
                printLight.visibility = if (print) View.VISIBLE else View.GONE
            }
            host.pdfSelector(panel, OUTPUTS, arrayOf("Digital","Print"), host.data.pdfOutput, "PDF default output",
                { value -> host.data.pdfOutput = value; refresh.run() }, 8)
            host.add(panel, note, -1, -2, 5)
            host.insetDivider(panel, 6)
            host.sectionSubheading(panel, "Page theme")
            host.pdfSelector(themes, THEMES, arrayOf("Light","Dark","AMOLED"), host.data.pdfTheme, "PDF theme",
                { value -> host.data.pdfTheme = value }, 8)
            host.add(panel, themes, -1, -2, 0)
            host.add(panel, printLight, -1, -2, 8)
            refresh.run()
        }
    }

    /** Print always uses Light while remembering the user's previous digital theme. */
    internal class Selection @JvmOverloads constructor(theme: String?, style: String?, output: String?,
        @JvmField val firstNight: Boolean = false, @JvmField val otherNights: Boolean = false, @JvmField val splitTable: Boolean = false) {
        @JvmField val preferredTheme = choice(THEMES, if (theme == "midnight") "amoled" else theme, "light")
        @JvmField val style = choice(STYLES, style, "simple")
        @JvmField val output = choice(OUTPUTS, output, "digital")
        @JvmField val theme = if (print()) "light" else preferredTheme
        fun print() = output == "print"
        fun suffix() = if (print()) "-print" else ""
    }

    constructor(data: GrimoireData) : this(Selection(data.pdfTheme, data.pdfStyle, data.pdfOutput))

    private var theme = THEMES.indexOf(initial.preferredTheme).coerceAtLeast(0)
    private var style = STYLES.indexOf(initial.style).coerceAtLeast(0)
    private var output = OUTPUTS.indexOf(initial.output).coerceAtLeast(0)

    private var firstNight=initial.firstNight
    private var otherNights=initial.otherNights
    // The player split is a fixed part of the Storyteller sheet now. Keep the
    // original Selection constructor for older callers and saved settings.
    fun selection() = Selection(THEMES[theme], STYLES[style], OUTPUTS[output], firstNight, otherNights, true)
    private var format = "PDF"
    private var refreshFormat: (() -> Unit)? = null

    fun setFormat(png: Boolean) {
        format = if (png) "PNG" else "PDF"
        refreshFormat?.invoke()
    }

    private fun caption(activity: Activity, box: LinearLayout, label: String): TextView {
        val text = ScriptTools.t(activity, label, 13, MainActivity.GOLD, true)
        if (Build.VERSION.SDK_INT >= 28) text.isAccessibilityHeading = true
        ScriptTools.add(box, text, 8)
        return text
    }

    private fun segments(activity: Activity, box: LinearLayout, control: AnimatedSegments) {
        ScriptTools.add(box, control, 4)
        val params = control.layoutParams as LinearLayout.LayoutParams
        params.height = maxOf(ScriptTools.dp(activity, 48f), (48 * activity.resources.displayMetrics.density).roundToInt())
        control.layoutParams = params
    }

    fun content(activity: Activity): View = content(activity, Runnable {})

    fun content(activity: Activity, changed: Runnable): View {
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val outputTitle = caption(activity, box, "$format Layout")
        val guidance = ScriptTools.t(activity, "", 12, MainActivity.MUTED, false)
        val themes = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val printLight = ScriptTools.t(activity, "Light · Print-Friendly", 13, MainActivity.GOLD, false)
        val themeTitle = caption(activity, themes, "$format Theme")
        val refresh = Runnable {
            guidance.text = if (output == 1) "Light mode saves ink. Other-night icons are rotated for turning the printed sheet." else "Other-night icons stay upright on the right edge."
            themes.visibility = if (output == 1) View.GONE else View.VISIBLE
            printLight.visibility = if (output == 1) View.VISIBLE else View.GONE
        }
        val kind = AnimatedSegments(activity, arrayOf("Digital","Print"), null, output) { index ->
            output = index; refresh.run(); changed.run()
        }
        segments(activity, box, kind)
        ScriptTools.add(box, guidance, 4)
        val themeControl = AnimatedSegments(activity, arrayOf("Light","Dark","AMOLED"), null, theme) { index ->
            theme = index; changed.run()
        }
        segments(activity, themes, themeControl)
        box.addView(themes)
        ScriptTools.add(box, printLight, 8)
        refresh.run()
        val styleTitle = caption(activity, box, "$format Style")
        val styleControl = AnimatedSegments(activity, arrayOf("Simple","Fancy"), null, style) { index ->
            style = index; changed.run()
        }
        segments(activity, box, styleControl)
        refreshFormat = {
            outputTitle.text = "$format Layout"
            themeTitle.text = "$format Theme"
            styleTitle.text = "$format Style"
            kind.setContentDescriptions(arrayOf("$format output Digital", "$format output Print"))
            themeControl.setContentDescriptions(arrayOf("$format theme Light", "$format theme Dark", "$format theme AMOLED"))
            styleControl.setContentDescriptions(arrayOf("$format style Simple", "$format style Fancy"))
        }
        refreshFormat?.invoke()
        (activity as? MainActivity)?.let { host ->
            caption(activity, box, "Extra Night Order Pages")
            ScriptTools.add(box, ScriptTools.t(activity, "Player and Storyteller scripts are always included.", 12, MainActivity.MUTED, false), 3)
            host.switchRow(box, "First Night Order", firstNight) { firstNight = it; changed.run() }
            host.switchRow(box, "Other Nights Order", otherNights) { otherNights = it; changed.run() }
        }
        return box
    }
}
