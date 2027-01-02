package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.nio.charset.StandardCharsets

/** Native sharing, PDF preview and role-sheet QR controller.
 * ScriptTools' catalogue/browser code stays separate; its existing static methods
 * are thin Java entry points so callers and persisted routes remain compatible.
 */
internal object ScriptExportController {
    @JvmStatic
    fun share(activity: Activity, data: GrimoireData, source: JSONArray) {
        val snapshot = ScriptExportCodec.publicSnapshot(source)
        val host = activity as MainActivity
        val script = snapshot.script
        val filename = snapshot.filename
        val name = snapshot.name
        host.openBottom("Share script", 680) { container ->
            val page=host.activePage
            // A parked dialog may still be attached, or may be sliding away.
            // Never start a share chooser from such an obsolete panel.
            fun current()=host.activePage===page&&container.isAttachedToWindow&&
                host.sheetSurface?.importantForAccessibility!=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            val body = ScriptTools.column(activity).apply {
                setPadding(0, host.dp(4f), 0, host.dp(8f))
            }
            val scroll = host.scroll(body).apply { isFillViewport = false }
            container.addView(scroll, LayoutParams(-1, 0, 1f))

            val title = ScriptTools.t(activity, name, 16, MainActivity.TEXT, true).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            ScriptTools.add(body, title, 0)
            val options = PdfExportOptions(data)
            var png = false
            lateinit var preview: TextView
            lateinit var shareAction: TextView
            lateinit var status: TextView
            val formatRow = host.row()
            val format = AnimatedSegments(activity, arrayOf("PDF", "PNG"), null, 0) { index ->
                png = index == 1
                options.setFormat(png)
                val label = if (png) "PNG" else "PDF"
                shareAction.text = "Share $label"
                shareAction.contentDescription = "Share $label"
                IconGlyph.apply(shareAction, "share-2", MainActivity.ON_ACCENT, 20, true)
                preview.text = "Preview $label"
                preview.contentDescription = "Preview $label"
                IconGlyph.apply(preview, "eye", MainActivity.TEXT, 17, true)
                status.visibility = View.GONE
                if (current()) host.refitActiveSheet(body)
            }.setContentDescriptions(arrayOf("Export Format PDF", "Export Format PNG")).apply { tag = "share-export-format" }
            formatRow.addView(format, LayoutParams(0, ScriptTools.touch(activity), 2f))
            ScriptTools.add(body, formatRow, 7)
            val customize = ScriptTools.column(activity).apply {
                tag = "share-pdf-options"
                background = host.bg(MainActivity.PANEL, MainActivity.LINE, 12f)
                setPadding(host.dp(8f), host.dp(7f), host.dp(8f), host.dp(8f))
                visibility = View.GONE
            }
            lateinit var repaint: Runnable
            val summary = SharePdfSummary(host, Runnable {
                if(current()){
                    val expand=customize.visibility!=View.VISIBLE
                    if(expand&&customize.childCount==0)ScriptTools.add(customize,options.content(activity,Runnable{repaint.run();if(current())host.refitActiveSheet(body)}),0)
                    customize.visibility=if(expand)View.VISIBLE else View.GONE
                    repaint.run()
                    host.refitActiveSheet(body)
                }
            })
            repaint = Runnable {
                summary.update(options.selection(), customize.visibility == View.VISIBLE)
            }
            repaint.run()
            ScriptTools.add(body, summary, 7)
            ScriptTools.add(body, customize, 5)

            val secondary = host.row()
            preview = host.pill("Preview PDF", false) {
                if (current()) {
                    val selected = options.selection()
                    if (png) openPdfPreview(activity, data, script, selected, "PNG Preview")
                    else openPdfPreview(activity, data, script, selected)
                }
            }.apply {
                contentDescription = "Preview PDF"
                tag = "share-preview"
            }
            val tool = host.pill("Open Script Tool", false) { if(current())ScriptTools.open(activity, "https://script.bloodontheclocktower.com/") }.apply {
                contentDescription = "Open Official Script Tool"
                tag = "share-script-tool"
                IconGlyph.apply(this, "external-link", MainActivity.TEXT, 17, true)
            }
            listOf(preview, tool).forEachIndexed { index, action ->
                action.setPadding(host.dp(3f), 0, host.dp(3f), 0)
                host.fitLine(action, 9f, 13f)
                secondary.addView(action, LayoutParams(0, ScriptTools.touch(activity), 1f).apply {
                    if (index > 0) leftMargin = host.dp(6f)
                })
            }
            ScriptTools.add(body, secondary, 6)

            val qrSection = host.vertical().apply {
                tag = "share-inline-qr"
                visibility = View.GONE
                gravity = Gravity.CENTER_HORIZONTAL
                background = host.bg(MainActivity.PANEL, MainActivity.LINE, 12f)
                setPadding(host.dp(8f), host.dp(8f), host.dp(8f), host.dp(8f))
            }
            val qrButton = host.pill("QR", false, Runnable {}).apply {
                tag = "share-qr"
                contentDescription = "Show public script QR"
                IconGlyph.apply(this, "scan-qr", MainActivity.TEXT, 18, true)
            }
            qrButton.setPadding(host.dp(7f), 0, host.dp(7f), 0)
            host.fitLine(qrButton, 10f, 13f)
            formatRow.addView(qrButton, LayoutParams(0, ScriptTools.touch(activity), 1f).apply { leftMargin = host.dp(6f) })
            ScriptTools.add(body, qrSection, 5)
            qrButton.setOnClickListener {
                if(!current())return@setOnClickListener
                host.haptic()
                val expand = qrSection.visibility != View.VISIBLE
                if(expand && qrSection.childCount == 0) {
                    val plan=ScriptExportCodec.qrPlan(script,data.official.entries.filter{it.value!=null}.map{it.key}.toSet())
                    val code=if(plan.eligible)try{ThemedQr.image(host,PublicSheetQR.url(name,plan.ids),720,"Public script QR")}catch(_:Exception){null}else null
                    if(code!=null) {
                        val side=minOf(host.dp(220f),host.dp(maxOf(150,host.sheetWidthEstimateDp()-52).toFloat()))
                        qrSection.addView(code,LayoutParams(side,side).apply{gravity=Gravity.CENTER_HORIZONTAL})
                        host.add(qrSection,host.text("${plan.ids.size} characters · Scan to open the script. Tap the QR code to switch contrast.",12f,MainActivity.MUTED,false).apply{gravity=Gravity.CENTER},-1,-2,4)
                    }else host.add(qrSection,host.text("Custom characters or rules need JSON, PDF or image sharing.",13f,MainActivity.MUTED,false),-1,-2,0)
                }
                qrSection.visibility=if(expand)View.VISIBLE else View.GONE
                qrButton.isSelected=expand
                qrButton.contentDescription=if(expand)"Hide public script QR" else "Show public script QR"
                host.refitActiveSheet(body)
                if(expand)qrSection.post{scroll.smoothScrollTo(0,qrSection.top)}
            }
            status = ScriptTools.t(activity, "", 13, MainActivity.MUTED, false).apply { visibility = View.GONE }
            ScriptTools.add(body, status, 4)

            shareAction = host.pill("Share PDF", true, Runnable {}).apply {
                // Retain tag for existing native panel automation.
                tag = "share-pdf-action"
                contentDescription = "Share PDF"
                IconGlyph.apply(this, "share-2", MainActivity.ON_ACCENT, 20, true)
                host.fitLine(this, 11f, 15f)
            }
            fun busy(value: Boolean) {
                shareAction.isEnabled = !value
                for (i in 0 until format.childCount) format.getChildAt(i).isEnabled = !value
            }
            fun complete(message: String, deliver: (() -> Unit)? = null) {
                activity.runOnUiThread {
                    busy(false)
                    status.text = message
                    if (current() && deliver != null) try { deliver() }
                    catch (_: Exception) { status.text = "Couldn't open sharing" }
                }
            }
            shareAction.setOnClickListener {
                if (!current() || !shareAction.isEnabled) return@setOnClickListener
                host.haptic()
                val selected = options.selection()
                val images = png
                busy(true)
                status.visibility = View.VISIBLE
                status.text = if (images) "Preparing PNG pages." else "Preparing PDF."
                host.refitActiveSheet(body)
                // Freeze only public script data before dispatching work off the UI thread.
                val roles = ScriptExportCodec.roleLines(data, script)
                val metadata = GrimoireData.cloneObj(ScriptExportCodec.meta(script))
                ScriptTools.IO.execute {
                    try {
                        if (images) {
                            val uris = ScriptImageExport.prepare(activity, roles, metadata, selected, filename)
                            complete(if (uris.size == 1) "Image ready" else "${uris.size} images ready") {
                                ShareProvider.shareUris(activity, "image/png", uris, "Share script images")
                            }
                        } else {
                            val bytes = ScriptSheetPdf.render(activity, roles, metadata, selected)
                            complete("PDF ready") {
                                ShareProvider.share(activity, "application/pdf", filename + selected.suffix() + ".pdf", bytes)
                            }
                        }
                    } catch (_: Exception) {
                        complete(if (images) "Couldn't generate the script images" else "Couldn't generate the PDF")
                    }
                }
            }

            val copy = ShareActions.json(host, "Copy JSON", "Copy JSON", "copy") {
                if(!current())return@json
                val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (clipboard == null) ScriptTools.toast(activity, "Clipboard unavailable")
                else {
                    clipboard.setPrimaryClip(ClipData.newPlainText("$name · public script", script.toString()))
                    ScriptTools.toast(activity, "JSON copied")
                }
            }.apply { tag = "share-copy-json" }
            val json = ShareActions.json(host, "Share JSON", "Share JSON file", "file-up") {
                if(current())ShareProvider.share(activity, "application/json", "$filename.json", snapshot.json)
            }.apply { tag = "share-json-action" }

            val footer = host.row().apply {
                tag = "share-action-strip"
                setPaddingRelative(0, host.dp(6f), PanelScrollbars.gutterPx(this), host.dp(6f))
            }
            val barHeight = if (ScriptTools.shortLandscape(activity)) host.touchSize()
                            else maxOf(ScriptTools.touch(activity), host.dp(54f))
            val compactWidth = maxOf(host.touchSize(), minOf(host.dp(82f), host.dp(maxOf(48, (host.sheetWidthEstimateDp() - 108) / 2).toFloat())))
            footer.addView(ShareActions.jsonGroup(host, copy, json), LayoutParams(compactWidth * 2 + maxOf(1, host.dp(1f)), barHeight))
            footer.addView(shareAction, LayoutParams(0, barHeight, 1f).apply { leftMargin = host.dp(7f) })
            container.addView(footer)
        }
    }

    @JvmStatic
    fun openSetupSheet(activity: MainActivity, data: GrimoireData, script: JSONArray) =
        openPdfPreview(activity, data, script, PdfExportOptions.digital(data), "Script sheet")

    @JvmStatic
    fun openPdfPreview(activity: Activity, data: GrimoireData, source: JSONArray, options: PdfExportOptions.Selection) =
        openPdfPreview(activity, data, source, options, if (options.print()) "Print preview" else "PDF preview")

    @JvmStatic
    fun openPdfPreview(activity: Activity, data: GrimoireData, source: JSONArray, options: PdfExportOptions.Selection, caption: String) {
        val window = ScriptTools.Window(activity, caption)
        val status = ScriptTools.t(activity, "Preparing sheet…", 15, MainActivity.MUTED, false)
        ScriptTools.add(window.body, status, 0)
        val snapshot = ScriptExportCodec.exportScript(source)
        val roles = ScriptExportCodec.roleLines(data, snapshot)
        val metadata = GrimoireData.cloneObj(ScriptExportCodec.meta(snapshot))
        ScriptTools.IO.execute {
            try {
                val pages = ScriptSheetPdf.preview(activity, roles, metadata, options)
                activity.runOnUiThread {
                    if (window.showing()) {
                        if (pages.isEmpty()) status.text = "No sheet available"
                        else {
                            window.root.removeView(window.scroll)
                            val viewer = ScriptTools.SheetViewer(activity, true).apply { printOutput = options.print() }
                            window.root.addView(viewer, LayoutParams(-1, 0, 1f))
                            viewer.setPages(pages, 0, true)
                        }
                    }
                }
            } catch (_: Exception) {
                activity.runOnUiThread { if (window.showing()) status.text = "Couldn't prepare the sheet. Close it and try again." }
            }
        }
    }

    /** Older Open Script action: generate a private cached PDF and open native PdfRenderer. */
    @JvmStatic
    fun openScript(activity: Activity, data: GrimoireData, script: JSONArray) {
        val view = ScriptTools.Window(activity, "Open script")
        val status = ScriptTools.t(activity, "Preparing script…", 15, MainActivity.MUTED, false)
        ScriptTools.add(view.body, status, 0)
        val filename = ScriptExportCodec.safe(ScriptExportCodec.meta(script).optString("name", "Script"))
        val roles = ScriptExportCodec.roleLines(data, script)
        val metadata = ScriptExportCodec.meta(script)
        ScriptTools.IO.execute {
            try {
                val bytes = pdfDocument(activity, roles, metadata, data.pdfTheme, data.pdfStyle)
                val uri = ShareProvider.create(activity, "application/pdf", "$filename.pdf", bytes)
                activity.runOnUiThread { if (view.showing()) showPdfFallback(activity, view, uri, bytes, filename) }
            } catch (_: Exception) {
                activity.runOnUiThread { status.text = "Couldn't prepare the script. Try again." }
            }
        }
    }

    @JvmStatic
    fun showPdfFallback(activity: Activity, view: ScriptTools.Window, uri: Uri, bytes: ByteArray, filename: String) {
        view.body.removeAllViews()
        try {
            val descriptor = activity.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("No PDF descriptor")
            val renderer = PdfRenderer(descriptor)
            val count = renderer.pageCount
            val art = ImageView(activity).apply { adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER }
            ScriptTools.add(view.body, art, 0)
            val page = ScriptTools.t(activity, "", 13, MainActivity.MUTED, false).apply { gravity = Gravity.CENTER }
            ScriptTools.add(view.body, page, 6)
            var current = 0
            val redraw = Runnable {
                try {
                    val rendered = renderer.openPage(current)
                    try {
                        val width = minOf(1440, maxOf(500, activity.resources.displayMetrics.widthPixels))
                        val height = Math.round(width * (rendered.height / rendered.width.toFloat()))
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        rendered.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        art.setImageBitmap(bitmap)
                        page.text = "${current + 1} / $count"
                        view.scroll.scrollTo(0, 0)
                    } finally { rendered.close() }
                } catch (_: Exception) { page.text = "Couldn't load this page" }
            }
            val navigation = ScriptTools.row(activity)
            ScriptTools.pair(navigation,
                ScriptTools.button(activity, "Previous", false) { if (current > 0) { current--; redraw.run() } },
                ScriptTools.button(activity, "Next", false) { if (current + 1 < count) { current++; redraw.run() } }
            )
            ScriptTools.add(view.body, navigation, 6)
            ScriptTools.add(view.body, ScriptTools.button(activity, "Share PDF", false) {
                ShareProvider.share(activity, "application/pdf", "$filename.pdf", bytes)
            }, 8)
            view.onDismiss { renderer.close() }
            redraw.run()
        } catch (_: Exception) {
            ScriptTools.add(view.body, ScriptTools.t(activity, "No PDF reader installed. You can still share the PDF.", 14, MainActivity.TEXT, false), 0)
            ScriptTools.add(view.body, ScriptTools.button(activity, "Share PDF", true) {
                ShareProvider.share(activity, "application/pdf", "$filename.pdf", bytes)
            }, 8)
        }
    }

    /** Public role sheet QR contains only name and official IDs. */
    @JvmStatic
    fun qr(host: MainActivity, data: GrimoireData, source: JSONArray, fromSetup: Boolean) {
        val plan = ScriptExportCodec.qrPlan(source, data.official.entries.filter { it.value != null }.map { it.key }.toSet())
        if (!plan.eligible) {
            qrFallback(host, data, plan.script, "Custom characters or rules need JSON / PDF.", fromSetup)
            return
        }
        val image = try {
            ThemedQr.image(host, PublicSheetQR.url(plan.metadata.optString("name", "Clocktower script"), plan.ids), 720, "Public character-sheet QR")
        } catch (_: Exception) {
            qrFallback(host, data, plan.script, "This script is too large to encode.", fromSetup)
            return
        }
        if (fromSetup) {
            host.showPrivateOverlay { frame, done ->
                renderQrPage(host, frame, image, plan.metadata, plan.ids.size, done, true)
            }
            return
        }
        data.covered = true
        data.save()
        host.resetRoot("private")
        val privateRoot=host.root ?: return
        privateRoot.setBackgroundColor(MainActivity.BG)
        renderQrPage(host, privateRoot, image, plan.metadata, plan.ids.size, Runnable(host::returnToGrimoire), false)
    }

    private fun renderQrPage(host: MainActivity, frame: FrameLayout, qr: ImageView, metadata: JSONObject, count: Int, done: Runnable, fromSetup: Boolean) {
        val base = host.vertical().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(host.dp(16f), host.dp(15f), host.dp(16f), host.dp(12f))
        }
        frame.addView(base, FrameLayout.LayoutParams(-1, -1))
        val heading = host.text("Public Script", 11f, MainActivity.GOLD, false).apply {
            letterSpacing = .13f
            gravity = Gravity.CENTER
        }
        host.add(base, heading, -1, 24, 6)
        val title = host.titleRaw(metadata.optString("name", "Character sheet"), 23f).apply {
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        host.add(base, title, -1, -2, 10)
        val well = FrameLayout(host)
        well.addView(qr, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        base.addView(well, LayoutParams(-1, 0, 1f))
        val detail = host.text("$count characters · Scan to open the role sheet. Tap the QR code to switch contrast.", 12f, MainActivity.MUTED, false).apply { gravity = Gravity.CENTER }
        host.add(base, detail, -1, -2, 11)
        host.add(base, host.pill(if (fromSetup) "Done" else "Return to grimoire", true, done), -1, 48, if (fromSetup) 0 else 3)
        if (!fromSetup) host.add(base, host.pill("Cover", false) {
            host.returnFromShow = null
            host.data.covered = true
            host.data.save()
            host.showCover()
        }, -1, 48, 0)
    }

    private fun qrFallback(host: MainActivity, data: GrimoireData, script: JSONArray, reason: String, fromSetup: Boolean) {
        val dismiss = if (fromSetup) Runnable(host::dismissUserSheet) else Runnable(host::closeSheet)
        host.openBottom("Script QR unavailable", 300) { root ->
            host.add(root, host.text(reason, 16f, MainActivity.TEXT, false), -1, -2, 12)
            host.add(root, host.pill("Share JSON / PDF", true) { dismiss.run(); share(host, data, script) }, -1, 48, 8)
            host.add(root, host.pill("Cancel", false, dismiss), -1, 48, 0)
        }
    }

    @JvmStatic
    fun exportGame(host: MainActivity, data: GrimoireData) {
        if (data.players.isEmpty()) { host.toast("No active game"); return }
        host.openBottom("Private game export", 430) { root ->
            val detail = host.vertical()
            root.addView(host.scroll(detail), LayoutParams(-1, 0, 1f))
            host.add(detail, host.text("The Grim format", 18f, MainActivity.GOLD, true), -1, -2, 7)
            host.add(detail, host.text("Contains script name, player names, deaths and visible character tokens. No notes or reminders. Import not verified.", 14f, MainActivity.TEXT, false), -1, -2, 12)
            host.add(detail, host.pill("Share private JSON", true) {
                val bytes = ScriptExportCodec.grimExport(data).toString().toByteArray(StandardCharsets.UTF_8)
                host.closeSheet()
                data.covered = true
                data.save()
                host.showCover()
                ShareProvider.share(host, "application/json", ScriptExportCodec.safe(data.scriptName) + "-grim.json", bytes)
            }, -1, 48, 8)
            host.add(detail, host.pill("Cancel", false, Runnable(host::closeSheet)), -1, 48, 0)
        }
    }

    @JvmStatic @Throws(IOException::class)
    fun pdfDocument(activity: Activity, roles: List<ScriptTools.RoleLine>, metadata: JSONObject): ByteArray {
        val data = (activity as? MainActivity)?.data
        return pdfDocument(activity, roles, metadata, data?.pdfTheme ?: "light", data?.pdfStyle ?: "simple")
    }

    @JvmStatic @Throws(IOException::class)
    fun pdfDocument(activity: Activity, roles: List<ScriptTools.RoleLine>, metadata: JSONObject, theme: String, style: String): ByteArray =
        ScriptSheetPdf.render(activity, roles, metadata, theme, style)

    @JvmStatic @Throws(IOException::class)
    fun pdfDocument(activity: Activity, roles: List<ScriptTools.RoleLine>, metadata: JSONObject, theme: String, style: String, print: Boolean): ByteArray =
        ScriptSheetPdf.render(activity, roles, metadata, theme, style, print)
}
