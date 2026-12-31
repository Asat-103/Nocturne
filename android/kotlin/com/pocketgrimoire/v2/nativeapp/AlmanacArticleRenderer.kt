package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import java.util.LinkedHashMap

/**
 * Native editorial article compositor. It delegates individual semantic views
 * to the existing WikiUi.Reader (safe spans, tables, artwork, related roles).
 * Catalogue lookup, article parsing, storage and update remain unchanged.
 */
internal object AlmanacArticleRenderer {
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]")

    @JvmStatic fun render(a: MainActivity, role: GrimoireData.Role, article: WikiClient.Article,
                          host: LinearLayout, contents: LinearLayout, referenceAnchor: View) {
        val ui = WikiUi(a)
        val reader = ui.reader(article.title)
        reader.almanacHost = host
        reader.linkedArtBudget = 24

        var section: LinearLayout? = null
        val links = LinkedHashMap<String, GrimoireData.Role>()
        val anchors = LinkedHashMap<String, View>()
        if (referenceAnchor.visibility == View.VISIBLE) anchors["Quick reference"] = referenceAnchor

        fun completeSection() {
            section?.let { reader.addRelated(it, links, role) }
            links.clear()
        }
        fun begin(label: String, semantic: String, glyph: String): LinearLayout {
            return AlmanacPresentation.section(a, host, label, semantic, glyph).also {
                section = it
                anchors.putIfAbsent(label, AlmanacPresentation.sectionAnchor(it))
            }
        }
        fun body(): LinearLayout = section ?: begin("Information", "INFOBOX", "info")

        val blocks = AlmanacDedup.visibleBlocks(a.data,role,article.blocks,referenceAnchor.visibility==View.VISIBLE)
        var i = 0
        while (i < blocks.size) {
            val b = blocks[i]
            if (b.kind == WikiClient.Kind.HEADING) {
                val semantic = (if (b.semantic == WikiClient.Semantic.BODY) b.section else b.semantic).name
                val current = section
                if (current != null && b.level > 2) {
                    val sub = AlmanacPresentation.subheading(a, current, b.text, semantic)
                    sub.text = reader.spans(b)
                    reader.enableLinks(sub, b.runs)
                } else {
                    completeSection()
                    begin(b.text, semantic, reader.semanticGlyph(semantic))
                }
                i++
                continue
            }

            // The shared lead already presents the exact built-in ability and the source's flavour quote.
            if (b.semantic == WikiClient.Semantic.ABILITY &&
                NON_WORD.replace(b.text, "").equals(NON_WORD.replace(role.ability, ""), ignoreCase = true) ||
                b.semantic == WikiClient.Semantic.QUOTE && b.section == WikiClient.Semantic.BODY) {
                i++
                continue
            }

            val media = b.media
            if (b.semantic == WikiClient.Semantic.MEDIA && media != null) {
                if (reader.officialEdition(media.characterTitle) != null) {
                    val target = body()
                    val tile = ui.row()
                    tile.gravity = Gravity.CENTER_VERTICAL
                    tile.setPadding(ui.dp(8f), ui.dp(6f), ui.dp(8f), ui.dp(6f))
                    tile.background = a.bg(MainActivity.PANEL, MainActivity.LINE, 12f)
                    val logo = ScriptIdentity.logo(a, media.characterTitle)
                    tile.addView(logo, LinearLayout.LayoutParams(ui.dp(80f), ui.dp(64f)))
                    val caption = ui.text(media.characterTitle, 15, MainActivity.TEXT, true)
                    val params = LinearLayout.LayoutParams(0, -2, 1f)
                    params.leftMargin = ui.dp(10f)
                    tile.addView(caption, params)
                    tile.setOnClickListener { WikiUi.open(a, media.characterTitle) }
                    tile.contentDescription = "Read " + media.characterTitle
                    a.pressFeedback(tile)
                    ui.add(target, tile, -2, 7)
                    i++
                    continue
                }
                if (reader.officialRole(media.characterTitle) == null && b.text.isEmpty()) {
                    i++
                    continue
                }
            }
            if (b.section == WikiClient.Semantic.BODY && b.text == "Information") {
                i++
                continue
            }

            val target = body()
            val sequence = reader.roleSequence(blocks, i)
            if (sequence != null) {
                val items = ArrayList<WikiUi.Reader.RoleItem>()
                for (item in sequence.items) {
                    if (role.id == item.role.id) continue
                    items.add(item)
                    reader.shownRelated.add(item.role.id)
                    links.remove(item.role.id)
                }
                if (items.isNotEmpty()) ui.add(target, reader.roleGrid(items, 0), -2, 9)
                i = sequence.end
                continue
            }

            reader.collectLinks(b.runs, links, role)
            val local = b.semantic.name
            val effective = if (local == "BODY") b.section.name else local

            if (b.kind == WikiClient.Kind.TABLE && b.cells.isNotEmpty()) {
                val rows = ArrayList<WikiClient.Block>()
                var j = i
                while (j < blocks.size) {
                    val item = blocks[j]
                    if (item.kind != WikiClient.Kind.TABLE || item.group != b.group || item.cells.isEmpty()) break
                    rows.add(item)
                    reader.collectLinks(item.runs, links, role)
                    j++
                }
                ui.add(target, reader.table(rows), -2, 10)
                i = j
                continue
            }

            when {
                effective == "EXAMPLE" -> ui.add(target, reader.example(b), -2, 9)
                b.kind == WikiClient.Kind.LIST -> {
                    val list = ui.column()
                    list.setPadding(ui.dp(10f), ui.dp(7f), ui.dp(10f), ui.dp(7f))
                    list.background = a.bg(MainActivity.PANEL, MainActivity.LINE, 11f)
                    var j = i
                    while (j < blocks.size) {
                        val item = blocks[j]
                        if (item.kind != WikiClient.Kind.LIST || (j > i && item.group != b.group)) break
                        reader.collectLinks(item.runs, links, role)
                        ui.add(list, reader.listItem(item), -2, if (j == i) 0 else 4)
                        j++
                    }
                    ui.add(target, list, -2, 8)
                    i = j
                    continue
                }
                local == "DEFINITION" -> {
                    val definitions = ui.column()
                    definitions.setPadding(ui.dp(11f), ui.dp(7f), ui.dp(11f), ui.dp(9f))
                    definitions.background = a.bg(MainActivity.PANEL, MainActivity.LINE, 11f)
                    var j = i
                    while (j < blocks.size) {
                        val item = blocks[j]
                        if (item.semantic != WikiClient.Semantic.DEFINITION ||
                            item.group != b.group || item.kind == WikiClient.Kind.HEADING) break
                        reader.collectLinks(item.runs, links, role)
                        val term = item.level >= 4
                        val line = reader.paragraph(item, if (term) 16 else 15)
                        if (term) {
                            line.typeface = AppTypography.bold(a, a.data.bodyFont)
                            line.setTextColor(MainActivity.GOLD)
                        }
                        ui.add(definitions, line, -2, if (j == i) 0 else if (term) 10 else 4)
                        j++
                    }
                    ui.add(target, definitions, -2, 9)
                    i = j
                    continue
                }
                b.semantic == WikiClient.Semantic.MEDIA ->
                    reader.media(b, role)?.let { ui.add(target, it, -2, 8) }
                b.semantic == WikiClient.Semantic.DIVIDER -> {
                    val divider = View(a)
                    divider.setBackgroundColor(MainActivity.LINE)
                    ui.add(target, divider, ui.dp(1f), 8)
                }
                effective == "ABILITY" || local == "QUOTE" || local == "ASIDE" ||
                    local == "INFOBOX" || (local == "RULE" && b.section.name != "RULE") ->
                    ui.add(target, reader.callout(b, effective), -2, 9)
                local == "CAPTION" -> {
                    val caption = reader.paragraph(b, 12)
                    caption.setTextColor(MainActivity.MUTED)
                    caption.gravity = Gravity.CENTER
                    ui.add(target, caption, -2, 7)
                }
                b.text.isNotEmpty() ->
                    ui.add(target, reader.paragraph(b, if (effective == "SUMMARY") 17 else 15), -2, 10)
            }
            i++
        }
        completeSection()
        val native=anchors.entries.filter{it.value.parent===host}
        val ordered=native.sortedBy{when(it.key.lowercase(java.util.Locale.ROOT)){"summary"->0;"information"->2;else->1}}
        val first=native.minOfOrNull{host.indexOfChild(it.value)}
        if(first!=null){
            native.forEach{host.removeView(it.value)}
            ordered.forEachIndexed{index,entry->host.addView(entry.value,first+index,entry.value.layoutParams)}
        }
        val index=LinkedHashMap<String,View>()
        anchors.filterValues{it.parent!==host}.forEach{(key,value)->index[key]=value}
        ordered.forEach{index[it.key]=it.value}
        AlmanacPresentation.contents(a, contents, index)
    }
}

