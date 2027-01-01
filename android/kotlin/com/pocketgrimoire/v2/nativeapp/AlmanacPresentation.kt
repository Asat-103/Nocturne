package com.pocketgrimoire.v2.nativeapp

import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.LinkedHashMap

/** Native editorial components shared by character reference pages. No web content. */
internal object AlmanacPresentation {
    private fun color(semantic: String): Int = when (semantic) {
        "HOW_TO_RUN" -> MainActivity.TEAL
        "EXAMPLE" -> MainActivity.BLUE
        "RULE" -> MainActivity.RED
        else -> MainActivity.GOLD
    }

    @JvmStatic fun ability(h: MainActivity, host: LinearLayout, body: TextView, accent: Int) {
        val card = h.vertical()
        card.setTag("character-section:Ability")
        card.setPadding(h.dp(10f), h.dp(7f), h.dp(10f), h.dp(8f))
        card.background = h.bg(MainActivity.PANEL, accent, 15f)
        val label = h.text("ABILITY", 10f, accent, false)
        label.typeface = AppTypography.bold(h, h.data.bodyFont)
        label.letterSpacing = .13f
        h.add(card, label, -1, -2, 3)
        body.setLineSpacing(h.dp(1f).toFloat(), 1.06f)
        h.add(card, body, -1, -2, 0)
        h.add(host, card, -1, -2, 5)
    }

    @JvmStatic fun fact(h: MainActivity, host: LinearLayout, label: String, value: String, accent: Int) {
        val fact = h.vertical()
        fact.setPadding(0, h.dp(3f), 0, h.dp(3f))
        val key = h.text(label.uppercase(java.util.Locale.ROOT), 10f, MainActivity.MUTED, false)
        key.typeface = AppTypography.bold(h, h.data.bodyFont)
        key.letterSpacing = .09f
        h.add(fact, key, -1, -2, 2)
        val text = h.text(value, 13f, accent, false)
        text.typeface = AppTypography.bold(h, h.data.bodyFont)
        h.add(fact, text, -1, -2, 0)
        h.add(host, fact, -1, -2, 5)
    }

    @JvmStatic fun referenceTitle(h: MainActivity, host: LinearLayout): View {
        val title = h.title("Quick reference", 21f)
        title.setTextColor(MainActivity.GOLD)
        title.setTag("almanac-reference-anchor")
        if (android.os.Build.VERSION.SDK_INT >= 28) title.isAccessibilityHeading = true
        IconGlyph.apply(title, "book-marked", MainActivity.GOLD, 22, true)
        title.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        h.add(host, title, -1, -2, 3)
        return title
    }

    /** Source flavour is secondary to the gameplay ability; preserve safe source spans. */
    @JvmStatic fun flavour(h: MainActivity, article: WikiClient.Article, host: LinearLayout) {
        val ui = WikiUi(h)
        val reader = ui.reader(article.title)
        for (block in article.blocks) {
            if (block.semantic != WikiClient.Semantic.QUOTE || block.section != WikiClient.Semantic.BODY || block.text.isEmpty()) continue
            val quote = h.text(block.text, 12f, MainActivity.MUTED, false)
            quote.text = reader.spans(block)
            quote.typeface = Typeface.create(AppTypography.secondary(h, h.data.secondaryFont), Typeface.ITALIC)
            quote.setLineSpacing(h.dp(2f).toFloat(), 1.06f)
            quote.setTag("character-flavour")
            quote.gravity = Gravity.CENTER_HORIZONTAL
            quote.setPadding(h.dp(9f), h.dp(6f), h.dp(9f), h.dp(6f))
            reader.enableLinks(quote, block.runs)
            h.add(host, quote, -1, -2, 5)
        }
    }

    private class SectionCard(h: MainActivity) : LinearLayout(h) {
        val content = h.vertical()
        lateinit var header: LinearLayout
        lateinit var toggle: TextView
        lateinit var label: String
        var open = true
        fun setOpen(h: MainActivity, value: Boolean) {
            if (open == value) return
            open = value
            content.visibility = if (open) View.VISIBLE else View.GONE
            IconGlyph.apply(toggle, if(open) "chevron-up" else "chevron-down", MainActivity.MUTED, 20, false)
            header.contentDescription = (if(open) "Collapse " else "Expand ") + label
            header.isSelected = open
            header.requestLayout()
        }
    }

    /** Major sections are independently collapsible; their native content remains mounted. */
    @JvmStatic fun section(h: MainActivity, host: LinearLayout, label: String, semantic: String, glyph: String): LinearLayout {
        val card = SectionCard(h)
        card.orientation = LinearLayout.VERTICAL
        card.label = label
        card.setTag("almanac-section:$label")
        card.setPadding(h.dp(10f), h.dp(7f), h.dp(10f), h.dp(8f))
        card.background = h.bg(MainActivity.SURFACE, MainActivity.LINE, 14f)
        val header = h.row()
        header.gravity = Gravity.CENTER_VERTICAL
        val tone = color(semantic)
        val icon = ImageView(h)
        icon.setImageDrawable(IconGlyph.drawable(h, glyph, tone, 23))
        icon.setPadding(h.dp(5f), h.dp(5f), h.dp(5f), h.dp(5f))
        icon.scaleType = ImageView.ScaleType.CENTER_INSIDE
        icon.background = h.bg(MainActivity.PANEL, MainActivity.LINE, 10f)
        icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        header.addView(icon, h.lp(34, 34))
        val title = h.title(label, 18f)
        title.setTextColor(tone)
        title.typeface = AppTypography.secondary(h, h.data.secondaryFont)
        if (android.os.Build.VERSION.SDK_INT >= 28) title.isAccessibilityHeading = true
        title.gravity = Gravity.CENTER_VERTICAL
        val lp = LinearLayout.LayoutParams(0, -2, 1f)
        lp.leftMargin = h.dp(9f)
        header.addView(title, lp)
        val toggle = h.vectorButton("chevron-up", "") { }
        toggle.isClickable = false
        toggle.isFocusable = false
        toggle.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        toggle.background = null
        IconGlyph.apply(toggle, "chevron-up", MainActivity.MUTED, 20, false)
        header.addView(toggle, h.lp(44, 44))
        card.header = header
        card.toggle = toggle
        header.isFocusable = true
        header.isSelected = true
        header.contentDescription = "Collapse $label"
        header.setOnClickListener { card.setOpen(h,!card.open) }
        h.pressFeedback(header)
        h.add(card, header, -1, -2, 0)
        val rule = View(h)
        rule.setBackgroundColor(tone)
        card.content.setPadding(0,h.dp(9f),0,0)
        h.add(card.content, rule, -1, 1, 12)
        h.add(card,card.content,-1,-2,0)
        h.add(host, card, -1, -2, 8)
        card.setOpen(h,false)
        return card.content
    }

    @JvmStatic fun sectionAnchor(body: LinearLayout): View = body.parent as? SectionCard ?: body

    @JvmStatic fun subheading(h: MainActivity, body: LinearLayout, label: String, semantic: String): TextView {
        val sub = h.text(label, 16f, color(semantic), false)
        sub.typeface = AppTypography.bold(h, h.data.bodyFont)
        if (android.os.Build.VERSION.SDK_INT >= 28) sub.isAccessibilityHeading = true
        sub.setPadding(0, h.dp(7f), 0, 0)
        h.add(body, sub, -1, -2, 7)
        return sub
    }

    /** Index lives next to the lead and jumps within the current sheet/list, never opens another panel. */
    @JvmStatic fun contents(h: MainActivity, host: LinearLayout, anchors: LinkedHashMap<String, View>) {
        host.removeAllViews()
        if (anchors.size < 2) return
        val card = h.vertical()
        card.setTag("almanac-contents")
        card.setPadding(h.dp(9f), h.dp(4f), h.dp(9f), h.dp(4f))
        card.background = h.bg(MainActivity.PANEL, MainActivity.LINE, 14f)
        val head = h.row()
        head.gravity = Gravity.CENTER_VERTICAL
        val title = h.text("In this page", 14f, MainActivity.GOLD, false)
        title.typeface = AppTypography.bold(h, h.data.bodyFont)
        IconGlyph.apply(title, "list", MainActivity.GOLD, 18, true)
        head.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        val links = h.vertical()
        val btn = ImageView(h).apply {
            scaleType=ImageView.ScaleType.CENTER_INSIDE
            setImageDrawable(IconGlyph.drawable(h,"chevron-down",MainActivity.MUTED,20))
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        head.addView(btn, h.lp(44, 44))
        h.add(card, head, -1, -2, 3)
        val minWidth = h.dp(300f)
        val available = AdaptiveCataloguePane.width(host, h, h.dp(h.sheetWidthEstimateDp().toFloat()))
        val cols = if (available >= minWidth) 2 else 1
        val entries = anchors.entries.toList()
        entries.chunked(cols).forEachIndexed { index, chunk ->
            val row = h.row()
            row.gravity = Gravity.TOP
            chunk.forEachIndexed { i, entry ->
                val link = h.text(entry.key, 13f, MainActivity.TEXT, false)
                link.typeface = AppTypography.bold(h, h.data.bodyFont)
                link.gravity = Gravity.CENTER_VERTICAL or Gravity.START
                link.setPadding(h.dp(9f), h.dp(8f), h.dp(9f), h.dp(8f))
                link.minimumHeight = maxOf(h.dp(43f), (44 * h.resources.displayMetrics.density).toInt())
                link.background = h.bg(MainActivity.SURFACE, MainActivity.LINE, 10f)
                link.isFocusable = true
                link.contentDescription = "Jump to "+entry.key
                IconGlyph.apply(link,"chevron-right",MainActivity.GOLD,15,true)
                link.setOnClickListener { jump(h, entry.value) }
                h.pressFeedback(link)
                val lp = LinearLayout.LayoutParams(0, -2, 1f)
                if (i>0) lp.leftMargin = h.dp(5f)
                row.addView(link, lp)
            }
            if (chunk.size < cols) row.addView(View(h), LinearLayout.LayoutParams(0, 1, 1f))
            h.add(links, row, -1, -2, if (index+1<entries.chunked(cols).size) 5 else 0)
        }
        h.add(card, links, -1, -2, 0)
        links.visibility=View.GONE
        val toggle = View.OnClickListener {
            val open = links.visibility != View.VISIBLE
            links.visibility = if (open) View.VISIBLE else View.GONE
            head.contentDescription = if (open) "Collapse almanac contents" else "Expand almanac contents"
            head.isSelected=open
            btn.setImageDrawable(IconGlyph.drawable(h,if(open) "chevron-up" else "chevron-down",MainActivity.MUTED,20))
        }
        head.contentDescription="Expand almanac contents";head.isFocusable=true;head.setOnClickListener(toggle)
        card.setOnClickListener(toggle);card.isFocusable=false;card.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        h.pressFeedback(head)
        h.add(host, card, -1, -2, 0)
    }

    @JvmStatic fun attribution(h:MainActivity,host:LinearLayout,revision:Long,status:String,fetchedAt:Long?) {
        val source=h.vertical().apply{gravity=Gravity.CENTER_HORIZONTAL;tag="wiki-source-attribution";setPadding(h.dp(8f),h.dp(5f),h.dp(8f),h.dp(5f))}
        val date=fetchedAt?.takeIf{it>0L}?.let{java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(it))}
        val rows=listOf(WikiClient.ATTRIBUTION,"Revision $revision",status,if(date!=null)"Updated on $date" else "Updated date unavailable")
        for((index,value) in rows.withIndex())h.add(source,h.text(value,12f,MainActivity.MUTED,false).apply{gravity=Gravity.CENTER_HORIZONTAL},-1,-2,if(index==rows.lastIndex)0 else 3)
        h.add(host,source,-1,-2,8)
    }

    @JvmStatic fun jump(h: MainActivity, target: View) {
        var parent = target.parent
        while (parent != null && parent !is ScrollView) parent = parent.parent
        val scroll = parent as? ScrollView ?: return
        fun position() {
            val rect = Rect(0, 0, target.width, target.height)
            scroll.offsetDescendantRectToMyCoords(target, rect)
            val y = maxOf(0, rect.top-h.dp(8f))
            if(h.data.reduceMotion) scroll.scrollTo(0,y) else scroll.smoothScrollTo(0,y)
        }
        if(target is SectionCard && !target.open) {
            target.setOpen(h,true)
            val observer=scroll.viewTreeObserver
            observer.addOnGlobalLayoutListener(object:ViewTreeObserver.OnGlobalLayoutListener{
                override fun onGlobalLayout(){
                    if(scroll.viewTreeObserver.isAlive)scroll.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    position()
                }
            })
            scroll.requestLayout()
        } else position()
    }
}

