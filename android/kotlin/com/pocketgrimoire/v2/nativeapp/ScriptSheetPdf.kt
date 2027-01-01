package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.os.Looper
import android.view.View
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/** Measured native two-column roster and optional physical duplex reverse.
 * Layout and paint calculations intentionally preserve the previous renderer's
 * exact Float arithmetic, drawing order, fonts, source assets and page breaks.
 */
internal class ScriptSheetPdf private constructor(
    private val a: Activity,
    private val roles: List<ScriptTools.RoleLine>,
    meta: JSONObject,
    pdf: Boolean,
    theme: String,
    style: String,
    private val print: Boolean,
    private val fullArt: Boolean = false,
    private val extras: PdfExportOptions.Selection? = null
) {
    companion object {
        const val W = 595
        const val H = 842
        private val INK = 0xff171717.toInt()
        private val BLUE = 0xff0067ab.toInt()
        private val RED = 0xff9c1118.toInt()
        private val GOLD = 0xff9a7c5e.toInt()
        private val MUTED = 0xff777777.toInt()
        private const val FANCY_BORDER = 24f
        private const val M = 28.35f
        private const val COL = 260.5f
        private const val GUTTER = W - 2 * M - 2 * COL
        private const val TEXT_OFF = 54.8f
        private const val TEXT_W = COL - TEXT_OFF
        private const val FOOTER = 826f
        private const val LIMIT = 805f
        private val TEAMS = arrayOf("townsfolk","outsider","minion","demon","traveller","fabled","loric","other")
        private val LABELS = arrayOf("TOWNSFOLK","OUTSIDERS","MINIONS","DEMONS","TRAVELLERS","FABLED","LORIC","OTHER CHARACTERS")

        @JvmStatic @Throws(IOException::class)
        fun render(a: Activity, roles: List<ScriptTools.RoleLine>, meta: JSONObject): ByteArray =
            render(a, roles, meta, "light", "simple")

        @JvmStatic @Throws(IOException::class)
        fun render(a: Activity, roles: List<ScriptTools.RoleLine>, meta: JSONObject, theme: String, style: String): ByteArray =
            render(a, roles, meta, theme, style, false)

        @JvmStatic @Throws(IOException::class)
        fun render(a: Activity, roles: List<ScriptTools.RoleLine>, meta: JSONObject, theme: String, style: String, print: Boolean): ByteArray {
            val renderer = ScriptSheetPdf(a, roles, meta, true, theme, style, print)
            try { return renderer.write(meta) } finally { renderer.doc!!.close() }
        }

        @JvmStatic @Throws(IOException::class)
        fun render(a: Activity, roles: List<ScriptTools.RoleLine>, meta: JSONObject, options: PdfExportOptions.Selection): ByteArray {
            val renderer=ScriptSheetPdf(a,roles,meta,true,options.theme,options.style,options.print(),false,options)
            try{return renderer.write(meta)}finally{renderer.doc!!.close()}
        }
        @JvmStatic fun preview(a: Activity, roles: List<ScriptTools.RoleLine>, meta: JSONObject, options: PdfExportOptions.Selection): List<Picture> {
            val renderer=ScriptSheetPdf(a,roles,meta,false,options.theme,options.style,options.print(),false,options)
            renderer.drawAll(meta);return Collections.unmodifiableList(renderer.previewPages)
        }
        @JvmStatic fun imagePages(a: Activity, roles: List<ScriptTools.RoleLine>, meta: JSONObject, options: PdfExportOptions.Selection): List<Picture> {
            val renderer=ScriptSheetPdf(a,roles,meta,false,options.theme,options.style,options.print(),true,options)
            renderer.drawAll(meta);return Collections.unmodifiableList(renderer.previewPages)
        }

        /** Same actual drawing and pagination as PDF, recorded as vector Picture pages. */
        @JvmStatic
        fun preview(a: Activity, roles: List<ScriptTools.RoleLine>, meta: JSONObject): List<Picture> =
            preview(a, roles, meta, "light", "simple")

        @JvmStatic
        fun preview(a: Activity, roles: List<ScriptTools.RoleLine>, meta: JSONObject, theme: String, style: String): List<Picture> =
            preview(a, roles, meta, theme, style, false)

        @JvmStatic
        fun preview(a: Activity, roles: List<ScriptTools.RoleLine>, meta: JSONObject, theme: String, style: String, print: Boolean): List<Picture> {
            val renderer = ScriptSheetPdf(a, roles, meta, false, theme, style, print)
            renderer.drawAll(meta)
            return Collections.unmodifiableList(renderer.previewPages)
        }

        /** High-quality recorded pages for lossless image export, using full-resolution source icons. */
        @JvmStatic
        fun imagePages(a: Activity, roles: List<ScriptTools.RoleLine>, meta: JSONObject, theme: String, style: String, print: Boolean): List<Picture> {
            val renderer = ScriptSheetPdf(a, roles, meta, false, theme, style, print, true)
            renderer.drawAll(meta)
            return Collections.unmodifiableList(renderer.previewPages)
        }

        @JvmStatic
        fun mix(a: Int, b: Int, amount: Float): Int = Color.rgb(
            (Color.red(a) * (1f - amount) + Color.red(b) * amount).toInt(),
            (Color.green(a) * (1f - amount) + Color.green(b) * amount).toInt(),
            (Color.blue(a) * (1f - amount) + Color.blue(b) * amount).toInt()
        )

        @JvmStatic
        fun channel(value: Int): Int = Math.max(0, Math.min(255, value))

        /** Cover must occupy an even physical duplex page; insert a blank front if needed. */
        @JvmStatic
        fun printExtraPages(contentPages: Int): Int {
            require(contentPages >= 1) { "Content pages required" }
            return if ((contentPages and 1) == 1) 1 else 2
        }

        @JvmStatic
        fun reversePigment(name: String): Int {
            val hsv = FloatArray(3)
            Color.colorToHSV(ScriptIdentity.color(name), hsv)
            hsv[0] = (hsv[0] + 180f) % 360f
            hsv[1] = Math.min(.56f, Math.max(.34f, hsv[1] * .74f))
            hsv[2] = .62f
            return Color.HSVToColor(hsv)
        }
    }

    internal class Palette(theme: String) {
        val light = theme != "dark" && theme != "amoled"
        val background = if (light) Color.WHITE else if (theme == "amoled") Color.BLACK else 0xff24212a.toInt()
        val ink = if (light) INK else 0xfff3efe5.toInt()
        val blue = if (light) BLUE else 0xff8bcaff.toInt()
        val red = if (light) RED else 0xffff999f.toInt()
        val gold = if (light) GOLD else 0xffc7a77f.toInt()
        val muted = if (light) MUTED else 0xffb9afbd.toInt()
        val support = if (light) 0xff93816e.toInt() else 0xffd3ba9e.toInt()
        val header = if (light) Color.BLACK else ink
    }

    private val doc = if (pdf) PdfDocument() else null
    private val palette = Palette(if (print) "light" else theme)
    private val fancy = style == "fancy"
    private var titleArtwork: Bitmap? = null
    private var paperStock: Bitmap? = null
    private val previewPages = ArrayList<Picture>()
    private var recording: Picture? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val regular = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
    private val bold = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val serif = AppTypography.token(a)
    private val italic = AppTypography.italic(a)
    private val title = meta.optString("name", "Clocktower script")
    private val author = meta.optString("author", "")
    private val byId = LinkedHashMap<String, ScriptTools.RoleLine>()
    private val jinxes = LinkedHashMap<String, List<String>>()
    private val supporters = ArrayList<ScriptTools.RoleLine>()
    private val art = HashMap<String, Art?>()
    private var page: PdfDocument.Page? = null
    private var canvas: Canvas? = null
    private val c: Canvas get() = checkNotNull(canvas)
    private var pageIndex = 0
    private var y = 0f
    private var pageStartY = 0f
    private var scale = 1f

    init {
        for (role in roles) {
            byId[role.id] = role
            if (role.team == "fabled" || role.team == "loric") supporters.add(role)
        }
        loadJinxes()
        if (jinxes.isNotEmpty() && !byId.containsKey("djinn")) {
            supporters.add(ScriptTools.RoleLine("djinn","Djinn","fabled","Use the Djinn’s special rule. All players know what it is."))
        }
    }

    private fun font(name: String, fallback: Typeface): Typeface =
        try { Typeface.createFromAsset(a.assets, "fonts/$name") } catch (_: Exception) { fallback }

    private fun loadJinxes() {
        try {
            a.assets.open("data/jinxes.json").use { input ->
                val bytes = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val n = input.read(buffer)
                    if (n == -1) break
                    bytes.write(buffer, 0, n)
                }
                val data = JSONArray(bytes.toString(StandardCharsets.UTF_8.name()))
                for (i in 0 until data.length()) {
                    val owner = data.optJSONObject(i) ?: continue
                    val id = owner.optString("id")
                    if (id !in byId) continue
                    val rows = owner.optJSONArray("jinx") ?: continue
                    val ids = LinkedHashSet<String>()
                    for (k in 0 until rows.length()) {
                        val row = rows.optJSONObject(k)
                        if (row != null && byId.containsKey(row.optString("id"))) ids.add(row.optString("id"))
                    }
                    if (ids.isNotEmpty()) jinxes[id] = ArrayList(ids)
                }
            }
        } catch (_: Exception) { }
        for (role in roles) {
            val rows = role.raw.optJSONArray("jinxes") ?: continue
            val ids = LinkedHashSet(jinxes[role.id] ?: emptyList())
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i)
                if (row != null && byId.containsKey(row.optString("id"))) ids.add(row.optString("id"))
            }
            if (ids.isNotEmpty()) jinxes[role.id] = ArrayList(ids)
        }
    }

    private fun size() = 9.2f * scale
    private fun leading() = 10.7f * scale
    private fun iconSize() = 42.5f * scale
    private fun gap() = 5.0f * scale

    private fun style(face: Typeface, size: Float, color: Int) {
        paint.shader = null
        paint.color = color
        paint.style = Paint.Style.FILL
        paint.typeface = face
        paint.textSize = size
        paint.textAlign = Paint.Align.LEFT
        paint.alpha = 255
    }

    private fun measure(text: String, face: Typeface, size: Float): Float {
        style(face, size, INK)
        return paint.measureText(text)
    }

    private fun text(text: String, x: Float, baseline: Float, face: Typeface, size: Float, color: Int) {
        style(face, size, color)
        c.drawText(text, x, baseline, paint)
    }

    private fun rule(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, width: Float) {
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        c.drawLine(x1, y1, x2, y2, paint)
        paint.style = Paint.Style.FILL
    }

    private class Art(val bitmap: Bitmap, val crop: Rect)

    private fun croppedIcon(b: Bitmap): Art {
        val w = b.width
        val h = b.height
        var l = w
        var t = h
        var rr = -1
        var bb = -1
        val row = IntArray(w)
        for (yy in 0 until h) {
            b.getPixels(row, 0, w, 0, yy, w, 1)
            for (xx in 0 until w) if ((row[xx] ushr 24) > 15) {
                l = Math.min(l, xx); rr = Math.max(rr, xx)
                t = Math.min(t, yy); bb = Math.max(bb, yy)
            }
        }
        val crop = if (rr < 0) Rect(0, 0, w, h)
                   else Rect(Math.max(0,l-2), Math.max(0,t-2), Math.min(w,rr+3), Math.min(h,bb+3))
        return Art(b, crop)
    }

    private fun icon(role: ScriptTools.RoleLine): Art? {
        if (art.containsKey(role.id)) return art[role.id]
        val evil = role.team == "demon" || role.team == "minion"
        val suffixes = arrayOf(if(evil) "_e.webp" else "_g.webp", if(evil) "_g.webp" else "_e.webp", ".webp", ".png")
        for (suffix in suffixes) try {
            val bitmap = a.assets.open("characters/" + role.id + suffix).use { input ->
                val opts = BitmapFactory.Options().apply {
                    inScaled = false
                    if (doc == null && !fullArt) inSampleSize = 2
                }
                BitmapFactory.decodeStream(input, null, opts)
            } ?: continue
            val result = croppedIcon(bitmap)
            art[role.id] = result
            return result
        } catch (_: Exception) { }
        val current=a as? MainActivity
        if(current!=null&&role.id in current.data.downloadedOfficial)for(suffix in suffixes){
            val downloaded=OfficialContentUpdates.bitmap(a,"characters/"+role.id+suffix)?:continue
            val result=croppedIcon(downloaded);art[role.id]=result;return result
        }
        val imported = HomebrewCatalog.cachedArt(a, role.raw)
        val result = if (imported == null) null else croppedIcon(imported)
        art[role.id] = result
        return result
    }

    private fun drawIcon(role: ScriptTools.RoleLine, x: Float, cy: Float, extent: Float) {
        val image = icon(role) ?: return
        val iw = image.crop.width().toFloat()
        val ih = image.crop.height().toFloat()
        val factor = extent / Math.max(iw, ih)
        val ww = iw * factor
        val hh = ih * factor
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.alpha = 255
        c.drawBitmap(image.bitmap, image.crop, RectF(x+(extent-ww)/2, cy-hh/2, x+(extent+ww)/2, cy+hh/2), paint)
    }

    private fun roleColor(role: ScriptTools.RoleLine): Int = when(role.team) {
        "minion", "demon" -> palette.red
        "fabled" -> if(palette.light) 0xff8b6e3e.toInt() else 0xffe9c68a.toInt()
        "loric" -> if(palette.light) 0xff477044.toInt() else 0xffa9d29c.toInt()
        "traveller" -> if(palette.light) 0xff79578c.toInt() else 0xffc6a4e2.toInt()
        else -> palette.blue
    }

    private class Run(val text: String, val bold: Boolean)
    private class Line(val runs: MutableList<Run> = ArrayList(), var width: Float = 0f)

    private fun width(runs: List<Run>, font: Float): Float {
        var sum = 0f
        for (run in runs) sum += measure(run.text, if(run.bold) bold else regular, font)
        return sum
    }

    private fun charRuns(word: String, brackets: IntArray, force: Boolean): List<Run> {
        val runs = ArrayList<Run>()
        val part = StringBuilder()
        var current: Boolean? = null
        var i = 0
        while (i < word.length) {
            val cp = word.codePointAt(i)
            if (cp == '['.code) brackets[0]++
            val on = force || brackets[0] > 0
            if (current != null && current != on) {
                runs.add(Run(part.toString(), current))
                part.setLength(0)
            }
            current = on
            part.appendCodePoint(cp)
            if (cp == ']'.code) brackets[0] = Math.max(0, brackets[0]-1)
            i += Character.charCount(cp)
        }
        if (part.isNotEmpty()) runs.add(Run(part.toString(), current != null && current))
        return runs
    }

    private fun append(line: Line, run: Run, font: Float) {
        if (run.text.isNotEmpty()) {
            line.runs.add(run)
            line.width += measure(run.text, if(run.bold) bold else regular, font)
        }
    }

    private fun wrap(value: String?, available: Float, font: Float, force: Boolean): MutableList<Line> {
        val out = ArrayList<Line>()
        var line = Line()
        val brackets = intArrayOf(0)
        val matcher = Pattern.compile("\\S+").matcher(value ?: "")
        while (matcher.find()) {
            val spaceBold = force || brackets[0] > 0
            val word = charRuns(matcher.group(), brackets, force)
            val ww = width(word, font)
            val space = measure(" ", if(spaceBold) bold else regular, font)
            if (line.runs.isNotEmpty() && line.width + space + ww > available) {
                out.add(line); line = Line()
            }
            if (line.runs.isNotEmpty()) append(line, Run(" ", spaceBold), font)
            if (ww <= available) for (run in word) append(line, run, font)
            else for (run in word) {
                var i = 0
                while (i < run.text.length) {
                    val cp = run.text.codePointAt(i)
                    val letter = String(Character.toChars(cp))
                    val cw = measure(letter, if(run.bold) bold else regular, font)
                    if (line.runs.isNotEmpty() && line.width + cw > available) {
                        out.add(line); line = Line()
                    }
                    append(line, Run(letter, run.bold), font)
                    i += Character.charCount(cp)
                }
            }
        }
        if (line.runs.isNotEmpty()) out.add(line)
        return out
    }

    private fun drawLine(line: Line, left: Float, baseline: Float, font: Float, color: Int) {
        var x = left
        for (run in line.runs) {
            text(run.text, x, baseline, if(run.bold) bold else regular, font, color)
            x += paint.measureText(run.text)
        }
    }

    private inner class RoleLayout(
        val role: ScriptTools.RoleLine,
        val ability: List<Line>,
        val isContinuation: Boolean
    ) {
        val titleLines = wrap(role.name + if(isContinuation) " (continued)" else "", TEXT_W, size(), true)
        val badges = if (isContinuation) emptyList() else jinxes[role.id] ?: emptyList()
        val extraBadgeRows: Int
        val titleHeight: Float
        val bodyHeight: Float
        val height: Float
        init {
            if (titleLines.isEmpty()) titleLines.add(Line())
            val used = titleLines.last().width
            val step = 10f * scale
            val first = Math.max(0, ((TEXT_W-used-4f*scale)/step).toInt())
            val more = Math.max(0, badges.size-first)
            val per = Math.max(1, (TEXT_W/step).toInt())
            extraBadgeRows = (more+per-1)/per
            titleHeight = (titleLines.size+extraBadgeRows)*leading()
            bodyHeight = titleHeight+ability.size*leading()
            height = Math.max(iconSize(),bodyHeight)
        }
    }

    private fun layout(role: ScriptTools.RoleLine) = RoleLayout(role, wrap(role.ability,TEXT_W,size(),false),false)

    private fun layoutTeam(source: List<ScriptTools.RoleLine>, maxRow: Float): List<RoleLayout> {
        val out = ArrayList<RoleLayout>()
        for (role in source) {
            val one = layout(role)
            if (one.height <= maxRow) { out.add(one); continue }
            val lines = one.ability
            var cursor = 0
            var cont = false
            while (cursor < lines.size) {
                val sample = RoleLayout(role, emptyList(), cont)
                val capacity = Math.max(1, ((maxRow-sample.titleHeight)/leading()).toInt())
                val end = Math.min(lines.size,cursor+capacity)
                out.add(RoleLayout(role, ArrayList(lines.subList(cursor,end)),cont))
                cursor = end
                cont = true
            }
        }
        return out
    }

    private fun row(row: RoleLayout, left: Float, top: Float) {
        val center = top+row.height*.5f
        if (!row.isContinuation) drawIcon(row.role,left+(TEXT_OFF-iconSize())*.04f,center,iconSize())
        val tx = left+TEXT_OFF
        val textTop = top+(row.height-row.bodyHeight)*.5f
        var baseline = textTop+size()*.86f
        val color = roleColor(row.role)
        val badgeStep = 10f*scale
        var b = 0
        for (i in row.titleLines.indices) {
            val line = row.titleLines[i]
            drawLine(line,tx,baseline,size(),color)
            if (i == row.titleLines.size-1) {
                var bx = tx+line.width+4f*scale
                while (b<row.badges.size && bx+badgeStep<=tx+TEXT_W) {
                    val partner = byId[row.badges[b++]]
                    if (partner != null) drawIcon(partner,bx,baseline-size()*.32f,8.6f*scale)
                    bx += badgeStep
                }
            }
            baseline += leading()
        }
        while (b<row.badges.size) {
            var bx = tx
            while (b<row.badges.size && bx+badgeStep<=tx+TEXT_W) {
                val partner = byId[row.badges[b++]]
                if (partner != null) drawIcon(partner,bx,baseline-size()*.32f,8.6f*scale)
                bx += badgeStep
            }
            baseline += leading()
        }
        for (line in row.ability) { drawLine(line,tx,baseline,size(),palette.ink);baseline+=leading() }
    }

    private fun total(rows: List<RoleLayout>): Float {
        var value = 0f
        for (r in rows) value += r.height
        return value+Math.max(0,rows.size-1)*gap()
    }

    private class Columns(val left: List<RoleLayout>, val right: List<RoleLayout>, val height: Float)

    private fun columns(rows: List<RoleLayout>): Columns {
        if (rows.size<2) return Columns(rows,emptyList(),total(rows))
        val preferred = if(rows.size>=9) rows.size/2 else (rows.size+1)/2
        var best = preferred
        var bestScore = Float.MAX_VALUE
        for (i in 1 until rows.size) {
            val l = total(rows.subList(0,i))
            val r = total(rows.subList(i,rows.size))
            val score = Math.max(l,r)+Math.abs(l-r)*.05f+Math.abs(i-preferred)*.2f
            if (score<bestScore-0.01f) { bestScore=score;best=i }
        }
        val l = rows.subList(0,best)
        val r = rows.subList(best,rows.size)
        return Columns(l,r,Math.max(total(l),total(r)))
    }

    private fun sectionHeight(cols: Columns) = 11f*scale+cols.height+10.5f*scale

    private fun drawColumn(rows: List<RoleLayout>, left: Float, top: Float, sectionBody: Float) {
        if (rows.isEmpty()) return
        val extra = if(rows.size>=5) Math.max(0f,sectionBody-total(rows))/(rows.size-1) else 0f
        var yy = top
        for (role in rows) { row(role,left,yy);yy+=role.height+gap()+extra }
    }

    private fun divider(label: String, at: Float) {
        if (fancy && !label.startsWith("CUSTOM SETUP")) {
            rule(M,at,W-M,at,palette.gold,.55f)
            rule(0f,at,FANCY_BORDER,at,borderLabelColor(),.55f)
            return
        }
        val fs = 7f
        val tw = measure(label,serif,fs)
        val right = W-M-16f
        val left = right-tw-13f
        rule(M,at,W-M,at,palette.gold,.55f)
        val box = RectF(left,at-6f,right,at+6f)
        paint.style = Paint.Style.FILL
        paint.color = palette.background
        c.drawRoundRect(box,6f,6f,paint)
        paint.style = Paint.Style.STROKE
        paint.color = palette.gold
        paint.strokeWidth = .5f
        c.drawRoundRect(box,6f,6f,paint)
        val inset = RectF(box)
        inset.inset(1.1f,1.1f)
        paint.strokeWidth = .28f
        c.drawRoundRect(inset,5f,5f,paint)
        paint.style = Paint.Style.FILL
        text(label,left+6.5f,at+2.6f,serif,fs,palette.gold)
    }

    private fun section(label: String, cols: Columns) {
        divider(label,y)
        if (fancy) sidebarLabel(label,y,y+sectionHeight(cols))
        val top = y+11f*scale
        drawColumn(cols.left,M,top,cols.height)
        drawColumn(cols.right,M+COL+GUTTER,top,cols.height)
        y+=sectionHeight(cols)
    }

    private fun badgeWidth(role: ScriptTools.RoleLine) = 15f+measure(role.name,regular,8.5f)+6f
    private fun supportWidth(): Float {
        var x=0f
        for (role in supporters) x+=badgeWidth(role)
        return x
    }

    private fun header() {
        if (fancy) { fancyHeader(); return }
        val usable = W-2*M
        val badgeW = if(pageIndex==1) supportWidth() else 0f
        var available = usable
        val badgesBelow = badgeW>usable*.48f
        if (!badgesBelow && badgeW>0) available-=badgeW+8f
        var ts=18.0f
        val authorSize=10.0f
        val by=if(author.isEmpty()) "" else "by "+author
        var titleWidth=measure(title,serif,ts)
        val authorWidth=if(by.isEmpty()) 0f else measure(by,italic,authorSize)+11f
        while (titleWidth+authorWidth>available && ts>13) {
            ts-=.5f
            titleWidth=measure(title,serif,ts)
        }
        var baseline=35.5f
        if (titleWidth+authorWidth<=available) {
            text(title,M,baseline,serif,ts,palette.header)
            if (by.isNotEmpty()) text(by,M+titleWidth+11f,baseline,italic,authorSize,palette.header)
            y=52.7f
        } else {
            val titleParts=plainWrap(title,available,serif,ts)
            for (part in titleParts) {
                text(part,M,baseline,serif,ts,palette.header)
                baseline+=ts*1.06f
            }
            if (by.isNotEmpty()) for (part in plainWrap(by,available,italic,authorSize)) {
                text(part,M,baseline,italic,authorSize,palette.header)
                baseline+=authorSize*1.15f
            }
            y=Math.max(52.7f,baseline+4f)
        }
        drawSupporters(usable,badgeW,badgesBelow)
    }

    /** The exact same first-page support badge layout for Simple and Fancy. */
    private fun drawSupporters(usable: Float, badgeW: Float, badgesBelow: Boolean) {
        if (pageIndex!=1 || supporters.isEmpty()) return
        if (!badgesBelow) {
            var bx=W-M-badgeW
            val cy=31f
            for (role in supporters) {
                drawIcon(role,bx,cy,13.5f)
                text(role.name,bx+17f,cy+3f,regular,8.5f,palette.support)
                bx+=badgeWidth(role)
            }
        } else {
            val line=ArrayList<ScriptTools.RoleLine>()
            var rowW=0f
            var cy=y+7f
            for (role in supporters) {
                val rw=badgeWidth(role)
                if (line.isNotEmpty() && rowW+rw>usable) {
                    drawSupportRow(line,rowW,cy)
                    cy+=17f
                    line.clear()
                    rowW=0f
                }
                line.add(role)
                rowW+=rw
            }
            if (line.isNotEmpty()) { drawSupportRow(line,rowW,cy);cy+=17f }
            y=cy+4f
        }
    }

    private fun drawSupportRow(line: List<ScriptTools.RoleLine>, rowW: Float, cy: Float) {
        var bx=W-M-rowW
        for (role in line) {
            drawIcon(role,bx,cy,13.5f)
            text(role.name,bx+17f,cy+3,regular,8.5f,palette.support)
            bx+=badgeWidth(role)
        }
    }

    /** Existing grayscale paper stock and bundled print plate, tinted only for export. */
    private class PaperSample(bitmap: Bitmap) {
        val w=bitmap.width
        val h=bitmap.height
        val pixels=IntArray(w*h)
        init { bitmap.getPixels(pixels,0,w,0,0,w,h);bitmap.recycle() }
        fun gray(x: Int,y: Int): Int {
            val v=pixels[Math.floorMod(y,h)*w+Math.floorMod(x,w)]
            return (Color.red(v)*3+Color.green(v)*6+Color.blue(v))/10
        }
    }

    private fun paperSample(asset: String): PaperSample? = try {
        a.assets.open(asset).use { input -> BitmapFactory.decodeStream(input)?.let(::PaperSample) }
    } catch (_: Exception) { null }

    private fun weatheredPaper(): Bitmap? {
        paperStock?.let { return it }
        val fiber=paperSample("token/background-img.webp")
        val plate=paperSample("logo-material/clocktower-print.png")
        if (fiber==null && plate==null) return null
        val width=W*2
        val height=H*2
        val pixels=IntArray(width*height)
        val amoled=palette.background==Color.BLACK
        val base=if(palette.light) 0xfff7eedb.toInt() else palette.background
        for (yy in 0 until height) for (xx in 0 until width) {
            val grain=if(fiber==null) 0f else fiber.gray(xx,yy)-207f
            val wear=if(plate==null) 0f else plate.gray(xx*plate.w/width,yy*plate.h/height)-229f
            val edge=Math.max(0f,1f-Math.min(Math.min(xx,width-1-xx),Math.min(yy,height-1-yy))/Math.round(width*.055f).toFloat())
            val delta=if(amoled) Math.max(0,Math.round(1f+grain*.5f+wear*.065f))
                      else Math.round(grain*(if(palette.light) .92f else .75f)+wear*(if(palette.light) .21f else .115f)-edge*(if(palette.light) 3f else 1f))
            pixels[yy*width+xx]=Color.rgb(channel(Color.red(base)+delta),channel(Color.green(base)+delta),channel(Color.blue(base)+delta))
        }
        return Bitmap.createBitmap(pixels,width,height,Bitmap.Config.ARGB_8888).also { paperStock=it }
    }

    private fun drawFancyPaper() {
        val stock=weatheredPaper() ?: return
        paint.shader=null
        paint.color=Color.WHITE
        paint.alpha=255
        paint.style=Paint.Style.FILL
        c.drawBitmap(stock,null,RectF(0f,0f,W.toFloat(),H.toFloat()),paint)
    }

    private fun borderPigment() = ScriptIdentity.ink(title,palette.light)
    private fun borderBase() = mix(borderPigment(),palette.background,.22f)

    private fun luminance(color: Int): Double {
        val channels=doubleArrayOf(Color.red(color)/255.0,Color.green(color)/255.0,Color.blue(color)/255.0)
        for (i in channels.indices) channels[i]=if(channels[i]<=.04045) channels[i]/12.92 else Math.pow((channels[i]+.055)/1.055,2.4)
        return channels[0]*.2126+channels[1]*.7152+channels[2]*.0722
    }

    private fun contrast(a: Int,b: Int): Double {
        val aa=luminance(a); val bb=luminance(b)
        return (Math.max(aa,bb)+.05)/(Math.min(aa,bb)+.05)
    }

    private fun borderLabelColor(): Int {
        val base=borderBase()
        val dark=0xff181018.toInt()
        val cream=0xfffff0d4.toInt()
        return if(contrast(base,dark)>=contrast(base,cream)) dark else cream
    }

    private fun patternedBorder() {
        val pigment=borderPigment()
        val base=borderBase()
        paint.shader=null
        paint.style=Paint.Style.FILL
        paint.alpha=255
        paint.color=base
        c.drawRect(0f,0f,FANCY_BORDER,H.toFloat(),paint)
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=.7f
        paint.color=mix(pigment,palette.header,.30f)
        var j=-24
        while (j<H+28) {
            c.drawLine(0f,j.toFloat(),FANCY_BORDER,(j+24).toFloat(),paint)
            c.drawLine(0f,(j+24).toFloat(),FANCY_BORDER,j.toFloat(),paint)
            j+=24
        }
        paint.color=mix(pigment,palette.background,.40f)
        j=8
        while (j<H) {
            val diamond=Path()
            diamond.moveTo(FANCY_BORDER/2,(j-5).toFloat())
            diamond.lineTo(FANCY_BORDER/2+5,j.toFloat())
            diamond.lineTo(FANCY_BORDER/2,(j+5).toFloat())
            diamond.lineTo(FANCY_BORDER/2-5,j.toFloat())
            diamond.close()
            c.drawPath(diamond,paint)
            j+=24
        }
        paint.style=Paint.Style.FILL
        rule(FANCY_BORDER+1,0f,FANCY_BORDER+1,H.toFloat(),palette.gold,.65f)
    }

    /** Team label rotates inside the patterned left border, centered in its actual section. */
    private fun sidebarLabel(full: String,sectionTop: Float,sectionBottom: Float) {
        val room=Math.max(1f,sectionBottom-sectionTop-12f)
        var fs=9.5f
        var label=full.replace("CONTINUED","CONT.")
        while(fs>6.5f && measure(label,bold,fs)>room) fs-=.25f
        if(measure(label,bold,fs)>room && label.contains(" · ")) label=label.substring(0,label.indexOf(" · "))
        while(fs>5.5f && measure(label,bold,fs)>room) fs-=.25f
        val width=measure(label,bold,fs)
        val centerX=FANCY_BORDER*.5f
        val centerY=(sectionTop+sectionBottom)*.5f
        val ink=borderLabelColor()
        c.save()
        c.clipRect(0f,sectionTop,FANCY_BORDER,sectionBottom)
        c.translate(centerX,centerY)
        c.rotate(-90f)
        paint.shader=null
        paint.alpha=255
        paint.style=Paint.Style.FILL
        paint.color=borderBase()
        c.drawRoundRect(RectF(-width/2-3,-fs*.73f,width/2+3,fs*.73f),2f,2f,paint)
        style(bold,fs,ink)
        paint.textAlign=Paint.Align.CENTER
        val fm=paint.fontMetrics
        c.drawText(label,0f,-(fm.ascent+fm.descent)/2,paint)
        paint.textAlign=Paint.Align.LEFT
        c.restore()
    }

    /** Shared horizontal wordmark exactly as in the Grimoire header, export theme independent. */
    private fun makeTitleArtwork(): Bitmap? {
        titleArtwork?.let { return it }
        val task=FutureTask<Bitmap?> {
            val v=ScriptIdentity.headerLogoForTheme(a,title,palette.light)
            val w=1000;val h=255
            v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
            v.layout(0,0,w,h)
            val image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            image.eraseColor(Color.TRANSPARENT)
            v.draw(Canvas(image))
            var l=w;var t=h;var r=-1;var b=-1
            val row=IntArray(w)
            for(yy in 0 until h) {
                image.getPixels(row,0,w,0,yy,w,1)
                for(xx in 0 until w) if((row[xx] ushr 24)>8) {
                    l=Math.min(l,xx);r=Math.max(r,xx);t=Math.min(t,yy);b=Math.max(b,yy)
                }
            }
            if(r<0) { image.recycle();null }
            else {
                val crop=Bitmap.createBitmap(image,l,t,r-l+1,b-t+1)
                if(crop!==image) image.recycle()
                crop
            }
        }
        return try {
            if(Looper.myLooper()==Looper.getMainLooper()) task.run() else a.runOnUiThread(task)
            titleArtwork=task.get(8,TimeUnit.SECONDS)
            titleArtwork
        } catch (_: Exception) { task.cancel(false);null }
    }

    private fun fancyHeader() {
        val usable=W-2*M
        val badgeW=if(pageIndex==1) supportWidth() else 0f
        val badgesBelow=badgeW>usable*.48f
        val available=usable-(if(badgesBelow||badgeW==0f) 0f else badgeW+8f)
        val logo=makeTitleArtwork()
        val top=14f
        val logoH=72f
        val logoW=Math.min(available,320f)
        var authorPlaced=false
        if(logo!=null) {
            val f=Math.min(logoW/logo.width,logoH/logo.height)
            val dw=logo.width*f
            val dh=logo.height*f
            paint.color=Color.WHITE
            paint.alpha=255
            paint.shader=null
            c.drawBitmap(logo,null,RectF(M,top,M+dw,top+dh),paint)
            y=top+dh+5
            val by="by "+author
            if(author.isNotEmpty() && dw+12f+measure(by,italic,10f)<=available) {
                text(by,M+dw+12f,Math.max(top+11f,top+dh-2f),italic,10f,palette.header)
                authorPlaced=true
            }
        } else {
            var baseline=31f
            for(part in plainWrap(title,available,serif,18f)) {
                text(part,M,baseline,serif,18f,palette.header)
                baseline+=20f
            }
            y=baseline
        }
        if(author.isNotEmpty() && !authorPlaced) {
            for(part in plainWrap("by "+author,available,italic,10f)) {
                text(part,M,y+9f,italic,10f,palette.header)
                y+=12f
            }
            y+=2f
        }
        y=Math.max(64f,y+5f)
        drawSupporters(usable,badgeW,badgesBelow)
    }

    private fun plainWrap(value: String,available: Float,face: Typeface,font: Float): List<String> {
        val out=ArrayList<String>()
        val current=StringBuilder()
        for(word in Pattern.compile("\\s+").split(value.trim { it<=' ' })) {
            if(word.isEmpty()) continue
            var add=if(current.isEmpty()) word else " "+word
            if(current.isNotEmpty() && measure(current.toString()+add,face,font)>available) {
                out.add(current.toString())
                current.setLength(0)
                add=word
            }
            if(measure(add,face,font)>available) {
                var i=0
                while(i<word.length) {
                    val cp=word.codePointAt(i)
                    val ch=String(Character.toChars(cp))
                    if(current.isNotEmpty() && measure(current.toString()+ch,face,font)>available) {
                        out.add(current.toString());current.setLength(0)
                    }
                    current.append(ch)
                    i+=Character.charCount(cp)
                }
            } else current.append(add)
        }
        if(current.isNotEmpty()) out.add(current.toString())
        return out
    }

    private fun beginPage() {
        pageIndex++
        if(doc!=null) {
            val p=doc.startPage(PdfDocument.PageInfo.Builder(W,H,pageIndex).create())
            page=p
            canvas=p.canvas
        } else {
            val p=Picture()
            recording=p
            canvas=p.beginRecording(W,H)
        }
    }

    private fun endPage() {
        if(doc!=null) {
            doc.finishPage(checkNotNull(page))
            page=null
        } else {
            val p=checkNotNull(recording)
            p.endRecording()
            previewPages.add(p)
            recording=null
        }
        canvas=null
    }

    private fun start() {
        beginPage()
        c.drawColor(palette.background)
        if(fancy) { drawFancyPaper();patternedBorder() }
        header()
        pageStartY=y
    }

    private fun finish() {
        text("© Steven Medway, bloodontheclocktower.com",M,FOOTER,regular,8.5f,palette.muted)
        val note="* Not the first night"
        text(note,W-M-measure(note,regular,8.5f),FOOTER,regular,8.5f,palette.muted)
        endPage()
    }

    private fun next() { finish();start() }

    private fun team(name: String): List<ScriptTools.RoleLine> {
        val list=ArrayList<ScriptTools.RoleLine>()
        for(role in roles) if(role.team==name) list.add(role)
        return list
    }

    private fun estimateMain(): Float {
        var result=0f
        for(i in 0 until 4) {
            val t=team(TEAMS[i])
            if(t.isEmpty()) continue
            result+=sectionHeight(columns(layoutTeam(t,650f)))
        }
        return result
    }

    private fun rosterLimit() = LIMIT - if (extras?.splitTable == true) 85f else 0f

    private fun fitMain() {
        // Only reduce enough for ordinary one-page full scripts, never sacrifice legibility.
        val floor=if(extras?.splitTable==true) .81f else if(fancy) .87f else .91f
        var s=1f
        while(s>=floor) {
            scale=s
            if(y+estimateMain()<=rosterLimit()) return
            s-=.015f
        }
        scale=floor
    }

    private fun teamSection(label: String, source: List<ScriptTools.RoleLine>) {
        if(source.isEmpty()) return
        val rows=layoutTeam(source,Math.max(leading()*3,rosterLimit()-pageStartY-25f*scale))
        var start=0
        var continued=false
        while(start<rows.size) {
            var end=start
            var best: Columns?=null
            for(i in start+1..rows.size) {
                val candidate=columns(rows.subList(start,i))
                if(y+sectionHeight(candidate)<=rosterLimit()) { best=candidate;end=i }
                else if(i>start+2) break
            }
            if(best==null) {
                if(y>pageStartY+1) { next();continue }
                best=columns(rows.subList(start,start+1))
                end=start+1
            }
            section(label+if(continued) "  ·  CONTINUED" else "",best)
            start=end
            continued=true
            if(start<rows.size) next()
        }
    }

    private fun setupRules(rules: JSONArray?) {
        if(rules==null||rules.length()==0) return
        var first=true
        for(i in 0 until rules.length()) {
            val lines=wrap(rules.optString(i),W-M*2-4,size(),false)
            if(lines.isEmpty()) continue
            for(line in lines) {
                if(first||y+leading()+7>rosterLimit()) {
                    if(y+leading()+26>rosterLimit()) next()
                    divider(if(first) "CUSTOM SETUP" else "CUSTOM SETUP  ·  CONTINUED",y)
                    y+=17f*scale
                    first=false
                }
                drawLine(line,M,y+size()*.86f,size(),palette.ink)
                y+=leading()
            }
            y+=gap()
        }
    }

    /** Full square shared title logo, cropped once and fitted to printable reverse area. */
    private fun fullCoverLogo(): Bitmap {
        val side=1700
        val full=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
        full.eraseColor(Color.TRANSPARENT)
        val spec=ScriptIdentity.LogoSpec(a,title,false,false,0)
        ScriptIdentity.Renderer(a,spec).draw(Canvas(full),side.toFloat(),side.toFloat(),true)
        var left=side;var right=-1;var top=side;var bottom=-1
        val row=IntArray(side)
        for(yy in 0 until side) {
            full.getPixels(row,0,side,0,yy,side,1)
            for(xx in 0 until side) if((row[xx] ushr 24)>0) {
                left=Math.min(left,xx);right=Math.max(right,xx);top=Math.min(top,yy);bottom=Math.max(bottom,yy)
            }
        }
        if(right<0||bottom<0) {
            full.recycle()
            throw IllegalStateException("Could not generate the script cover logo")
        }
        val result=Bitmap.createBitmap(full,left,top,right-left+1,bottom-top+1)
        if(result!==full) full.recycle()
        return result
    }

    /** Ink-friendly complementary paper and lattice with an unprinted outer margin. */
    private fun reverseStock() {
        val pigment=reversePigment(title)
        val base=mix(0xfffffcf4.toInt(),pigment,.17f)
        val central=mix(0xfffffcf4.toInt(),pigment,.07f)
        val bounds=RectF(M,M,W-M,H-M)
        paint.style=Paint.Style.FILL
        paint.alpha=255
        paint.shader=RadialGradient(W*.5f,H*.5f,H*.61f,intArrayOf(central,base),floatArrayOf(.18f,1f),Shader.TileMode.CLAMP)
        c.drawRect(bounds,paint)
        paint.shader=null

        // Authorized existing paper/print plate stock reduced to a subtle seamless mask.
        val fiber=paperSample("token/background-img.webp")
        val plate=paperSample("logo-material/clocktower-print.png")
        if(fiber!=null||plate!=null) {
            val size=192
            val texture=IntArray(size*size)
            val shade=mix(pigment,0xff443627.toInt(),.20f)
            for(yy in 0 until size) for(xx in 0 until size) {
                val grain=if(fiber==null) 0f else (fiber.gray(xx,yy)-207f)*.15f
                val wear=if(plate==null) 0f else (plate.gray(xx*plate.w/size,yy*plate.h/size)-229f)*.10f
                val alpha=Math.max(0,Math.min(20,Math.round(Math.abs(grain+wear))))
                val rgb=if(grain+wear<0) shade else 0xffffff
                texture[yy*size+xx]=(alpha shl 24) or (rgb and 0xffffff)
            }
            val material=Bitmap.createBitmap(texture,size,size,Bitmap.Config.ARGB_8888)
            val shader=BitmapShader(material,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)
            val matrix=Matrix()
            matrix.setScale(.63f,.63f)
            shader.setLocalMatrix(matrix)
            paint.shader=shader
            paint.alpha=210
            c.drawRect(bounds,paint)
            paint.shader=null
            paint.alpha=255
        }

        c.save()
        c.clipRect(bounds)
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=.65f
        val line=mix(base,pigment,.16f)
        val step=38f
        var yy=M-step
        while(yy<=H-M+step) {
            var xx=M-step
            while(xx<=W-M+step) {
                val d=Math.hypot(((xx-W*.5f)/(W*.5f)).toDouble(),((yy-H*.5f)/(H*.5f)).toDouble()).toFloat()
                paint.color=line
                paint.alpha=Math.round(75+100*Math.min(1f,d))
                val diamond=Path()
                diamond.moveTo(xx,yy-step*.5f)
                diamond.lineTo(xx+step*.5f,yy)
                diamond.lineTo(xx,yy+step*.5f)
                diamond.lineTo(xx-step*.5f,yy)
                diamond.close()
                c.drawPath(diamond,paint)
                val small=step*.095f
                val detail=Path()
                detail.moveTo(xx,yy-small)
                detail.lineTo(xx+small,yy)
                detail.lineTo(xx,yy+small)
                detail.lineTo(xx-small,yy)
                detail.close()
                c.drawPath(detail,paint)
                xx+=step
            }
            yy+=step
        }
        c.restore()
        paint.style=Paint.Style.STROKE
        paint.alpha=255
        paint.color=mix(pigment,0xffffffff.toInt(),.38f)
        paint.strokeWidth=1.15f
        c.drawRect(bounds,paint)
        val inner=RectF(bounds)
        inner.inset(6f,6f)
        paint.color=mix(pigment,0xffffffff.toInt(),.57f)
        paint.strokeWidth=.5f
        c.drawRect(inner,paint)
        paint.style=Paint.Style.FILL
        paint.shader=null
    }

    private fun appendPrintReverse() {
        if(printExtraPages(pageIndex)==2) { beginPage();c.drawColor(Color.WHITE);endPage() }
        beginPage()
        c.drawColor(Color.WHITE)
        if(fancy) reverseStock()
        val logo=fullCoverLogo()
        val inset=if(fancy) M+12f else M
        val coverSide=Math.min(W,H)-inset*2f
        val fit=coverSide/Math.max(logo.width,logo.height)
        val dw=logo.width*fit
        val dh=logo.height*fit
        paint.shader=null
        paint.style=Paint.Style.FILL
        paint.color=Color.WHITE
        paint.alpha=255
        paint.colorFilter=null
        c.drawBitmap(logo,null,RectF((W-dw)*.5f,(H-dh)*.5f,(W+dw)*.5f,(H+dh)*.5f),paint)
        endPage()
    }

    private fun referenceStart(heading:String,continued:Boolean=false):Float{
        beginPage();c.drawColor(palette.background)
        if(fancy){drawFancyPaper();patternedBorder()}
        text(heading+(if(continued)" (continued)" else ""),M,54f,bold,25f,palette.ink)
        val titleLines=wrap(title,W-2*M,12f,false).take(2)
        titleLines.forEachIndexed{i,l->drawLine(l,M,74f+i*14,12f,palette.muted)}
        val baseline=80f+titleLines.size*14f;rule(M,baseline,W-M,baseline,palette.gold,1.2f)
        return baseline+18f
    }
    private fun referenceFinish(){
        rule(M,FOOTER-13,W-M,FOOTER-13,palette.gold,.6f)
        text("Nocturne | Storyteller Reference",M,FOOTER,regular,9f,palette.muted)
        val n=pageIndex.toString();text(n,W-M-measure(n,regular,9f),FOOTER,regular,9f,palette.muted)
        endPage()
    }
    private data class NightEntry(val label:String,val instruction:String,val role:ScriptTools.RoleLine?,val rank:String)

    private fun nightEntries(meta:JSONObject,first:Boolean):List<NightEntry>{
        val orderKey=if(first)"firstNight" else "otherNight"
        val reminderKey=if(first)"firstNightReminder" else "otherNightReminder"
        val catalogue=(a as? MainActivity)?.data?:GrimoireData(a)
        val supplied=GrimoireData.strings(meta.optJSONArray(orderKey))
        val order=supplied.ifEmpty{if(first)catalogue.firstNight else catalogue.otherNight}
        fun instruction(role:ScriptTools.RoleLine):String{
            val known=catalogue.official[role.id]
            val raw=role.raw
            val reminder=if(raw.has(reminderKey)){if(raw.isNull(reminderKey))"" else raw.optString(reminderKey)}else if(first)known?.first.orEmpty() else known?.other.orEmpty()
            val reminderRole=if(raw.has("reminders"))GrimoireData.Role(raw) else known
            return NightReminderHints.format(reminder,reminderRole,first)
        }
        val entries=ArrayList<NightEntry>();val seen=HashSet<String>()
        var rank=0
        for(id in order){
            if(!seen.add(id))continue
            val role=byId[id]
            val special=when(id){
                "dusk"->"Dusk" to "All players close their eyes."
                "dawn"->"Dawn" to "All players open their eyes."
                "minioninfo"->if(first)"Minion info" to "Wake Minions. Show the Demon and fellow Minions (7+ players unless rules change this)." else null
                "demoninfo"->if(first)"Demon info" to "Wake the Demon. Show Minions and three good bluffs (7+ players unless rules change this)." else null
                else->null
            }
            if(special!=null)entries.add(NightEntry(special.first,special.second,null,""))
            else if(role!=null){val note=instruction(role);if(note.isNotBlank())entries.add(NightEntry(role.name,note,role,(++rank).toString()))}
        }
        // Never guess a wake position for homebrew without a supplied order.
        for(role in roles){if(role.id in seen)continue;val note=instruction(role);if(note.isNotBlank())entries.add(NightEntry(role.name, "Storyteller discretion: "+note,role,"�"))}
        return entries
    }

    private fun longNightSheet(entries:List<NightEntry>,heading:String){
        var y=referenceStart(heading)
        if(entries.isEmpty())text("No night instructions supplied for this script.",M,y+12f,regular,12f,palette.muted)
        val left=M+56f;val textWidth=W-M-left-18f;val size=11f;val leading=14f
        for(entry in entries){
            val titleLines=wrap(entry.label,textWidth,size,true)
            val lines=wrap(entry.instruction,textWidth,size,false)
            var index=0;var firstPart=true
            do{
                val titleH=titleLines.size*leading
                val minHeight=maxOf(42f,titleH+leading+12f)
                if(y+minHeight>LIMIT){referenceFinish();y=referenceStart(heading,true)}
                val count=minOf(lines.size-index,maxOf(1,((LIMIT-y-titleH-12)/leading).toInt()))
                val height=maxOf(42f,titleH+count*leading+12)
                if(firstPart&&entry.role!=null)drawIcon(entry.role,M+18f,y+20f,34f)
                if(firstPart&&entry.rank.isNotEmpty())text(entry.rank,M,y+13f,bold,9f,palette.muted)
                titleLines.forEachIndexed{i,line->drawLine(line,left,y+12f+i*leading,size,entry.role?.let(::roleColor)?:palette.gold)}
                for(i in 0 until count)drawLine(lines[index+i],left,y+12f+titleH+i*leading,size,palette.ink)
                style(regular,9f,palette.muted);paint.style=Paint.Style.STROKE;paint.strokeWidth=.8f
                c.drawRect(W-M-12f,y+2f,W-M-2f,y+12f,paint);paint.style=Paint.Style.FILL
                // Leave blank checkboxes on each continuation for table use.
                y+=height;rule(M,y-3,W-M,y-3,palette.muted,.25f);index+=count;firstPart=false
            }while(index<lines.size)
        }
        referenceFinish()
    }
    /** Print both chronological night orders on a single A4 reference whenever
     * they fit at readable type sizes. Never truncate user-authored reminders. */
    private data class NightRow(val entry:NightEntry,val name:List<Line>,val detail:List<Line>,val height:Float)
    private fun measureNight(entries:List<NightEntry>,font:Float):List<NightRow>{
        val leading=font*1.15f
        val width=COL-40f
        return entries.map{entry->
            val name=wrap(entry.label,width,font,true)
            val detail=wrap(entry.instruction,width,font,false)
            NightRow(entry,name,detail,maxOf(20f,(name.size+detail.size)*leading+4f))
        }
    }
    private fun height(rows:List<NightRow>)=rows.sumOf{it.height.toDouble()}.toFloat()
    private fun balancedNight(rows:List<NightRow>):Pair<List<NightRow>,List<NightRow>>{
        if(rows.size<2)return rows to emptyList()
        val split=(1 until rows.size).minByOrNull{maxOf(height(rows.take(it)),height(rows.drop(it)))}?:1
        return rows.take(split) to rows.drop(split)
    }
    private fun compactNightColumn(rows:List<NightRow>,x:Float,start:Float,font:Float){
        var top=start
        val leading=font*1.15f
        if(rows.isEmpty())text("No night instructions supplied.",x,top+12f,regular,font,palette.muted)
        for(row in rows){
            val e=row.entry
            val iconExtent=16f
            if(e.rank.isNotEmpty())text(e.rank,x,top+8f,bold,6.5f,palette.muted)
            e.role?.let{drawIcon(it,x+10f,top+10f,iconExtent)}
            row.name.forEachIndexed{i,line->drawLine(line,x+28f,top+font+i*leading,font,e.role?.let(::roleColor)?:palette.gold)}
            row.detail.forEachIndexed{i,line->drawLine(line,x+28f,top+font+(row.name.size+i)*leading,font,palette.ink)}
            style(regular,font,palette.muted);paint.style=Paint.Style.STROKE;paint.strokeWidth=.6f
            c.drawRect(x+COL-8f,top+2f,x+COL-1f,top+9f,paint);paint.style=Paint.Style.FILL
            top+=row.height
            rule(x,top-1f,x+COL,top-1f,palette.muted,.25f)
        }
    }
    private fun compactNightSheet(first:List<NightEntry>?,other:List<NightEntry>?):Boolean{
        // Keep the script title visible without spending a large proportion of
        // printable space on a decorative reference heading.
        val titleLines=wrap(title,W-2*M,10f,false).take(2)
        val top=56f+titleLines.size*12f
        val contentStart=top+20f
        val available=LIMIT-contentStart
        var font=10f
        while(font>=8f){
            val (left,right)=if(first!=null&&other!=null)measureNight(first,font) to measureNight(other,font)
                else balancedNight(measureNight(first?:other.orEmpty(),font))
            if(maxOf(height(left),height(right))<=available){
                val heading=if(first!=null&&other!=null)"Night Order" else if(first!=null)"First Night Order" else "Other Nights Order"
                beginPage();c.drawColor(palette.background)
                if(fancy){drawFancyPaper();patternedBorder()}
                text(heading,M,38f,bold,21f,palette.ink)
                titleLines.forEachIndexed{i,line->drawLine(line,M,51f+i*12f,10f,palette.muted)}
                rule(M,top-5f,W-M,top-5f,palette.gold,1f)
                val y=top
                val rightX=M+COL+GUTTER
                if(first!=null&&other!=null){
                    text("First Night",M,y+10f,bold,13f,palette.gold)
                    text("Other Nights",rightX,y+10f,bold,13f,palette.gold)
                } else {
                    text(if(first!=null)"First Night" else "Other Nights",M,y+10f,bold,13f,palette.gold)
                    if(right.isNotEmpty())text("Continued",rightX,y+10f,bold,13f,palette.gold)
                }
                rule(M,y+15f,M+COL,y+15f,palette.gold,.7f)
                rule(rightX,y+15f,W-M,y+15f,palette.gold,.7f)
                compactNightColumn(left,M,y+20f,font)
                if(right.isNotEmpty()||first!=null&&other!=null)compactNightColumn(right,rightX,y+20f,font)
                referenceFinish()
                return true
            }
            font-=.25f
        }
        return false
    }
    private fun nightReference(meta:JSONObject){
        val first=if(extras?.firstNight==true)nightEntries(meta,true) else null
        val other=if(extras?.otherNights==true)nightEntries(meta,false) else null
        if(first==null&&other==null)return
        if(compactNightSheet(first,other))return
        // Extraordinary homebrew scripts can exceed a readable printed page.
        // Preserve every instruction and fall back to separate sheets.
        if(first!=null&&!compactNightSheet(first,null))longNightSheet(first,"First Night Order")
        if(other!=null&&!compactNightSheet(null,other))longNightSheet(other,"Other Nights Order")
    }

    /** Compact official-style base-count matrix embedded in the roster footer,
     * not an extra reference page. The main roster reserves its exact height. */
    private fun splitTable(meta:JSONObject){
        val type=meta.optString("script_type")
        val core=roles.count{it.team in TEAMS.take(4)}
        val max=if(type.equals("Teensyville",true)||!type.equals("Full",true)&&core in 1..13)7 else 15
        val count=max-4
        val labels=listOf("Players","Townsfolk","Outsiders","Minions","Demons")
        val colors=listOf(palette.ink,palette.blue,palette.blue,palette.red,palette.red)
        val labelWidth=58f;val cellWidth=25f;val rowHeight=11.5f
        val width=labelWidth+count*cellWidth
        val left=(W-width)/2f
        val top=LIMIT-70f
        text("Player Split",left,top-5f,bold,9f,palette.gold)
        text("Base counts",left+width-measure("Base counts",regular,8f),top-5f,regular,8f,palette.muted)
        for(r in labels.indices){
            val at=top+r*rowHeight
            if(r%2==0){
                style(regular,8f,mix(palette.background,palette.gold,.10f));c.drawRect(left,at,left+width,at+rowHeight,paint)
            }
            text(labels[r],left+3f,at+8.5f,bold,8f,colors[r])
            for(n in 5..max){
                val value=if(r==0){if(n==15)"15+" else n.toString()}else GrimoireData.split(n)[r-1].toString()
                val cx=left+labelWidth+(n-5)*cellWidth+(cellWidth-measure(value,regular,8f))*.5f
                text(value,cx,at+8.5f,regular,8f,colors[r])
            }
            rule(left,at+rowHeight,left+width,at+rowHeight,palette.muted,.3f)
        }
        rule(left,top,left+width,top,palette.gold,.5f)
        rule(left,top,left,top+rowHeight*labels.size,palette.gold,.5f)
        rule(left+width,top,left+width,top+rowHeight*labels.size,palette.gold,.5f)
        rule(left+labelWidth,top,left+labelWidth,top+rowHeight*labels.size,palette.muted,.35f)
    }

    private fun drawAll(meta: JSONObject) {
        start()
        fitMain()
        for(i in 0 until 4) teamSection(LABELS[i],team(TEAMS[i]))
        for(i in 4 until TEAMS.size) teamSection(LABELS[i],team(TEAMS[i]))
        setupRules(meta.optJSONArray("bootlegger"))
        if(extras?.splitTable==true)splitTable(meta)
        finish()
        if(print) appendPrintReverse()
        nightReference(meta)
    }

    @Throws(IOException::class)
    private fun write(meta: JSONObject): ByteArray {
        drawAll(meta)
        val out=ByteArrayOutputStream()
        doc!!.writeTo(out)
        return out.toByteArray()
    }
}
