package com.pocketgrimoire.v2.nativeapp

import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import java.util.function.BiConsumer
import java.util.function.Consumer

/**
 * Shared native character display and persisted presentation preferences.
 * The caller owns the role source, selection and contextual action.
 * JVM fields/methods retain the existing Java entry points.
 */
internal class CharacterViewer(
    @JvmField val h: MainActivity,
    @JvmField val scope: String,
    defaultMode: Int,
    @JvmField val fit: Boolean
) {
    companion object {
        const val ICONS = 0
        const val SINGLE = 1
        const val DOUBLE = 2
        const val TILES = 3
        const val FITTED = 4

        @JvmField val LABELS = arrayOf("Icons", "Single column", "Two columns", "Tiles", "Fit to screen")
        @JvmField val GLYPHS = arrayOf("grid-dense", "list", "columns-2", "layout-grid", "maximize-2")
        @JvmField val SIZES = intArrayOf(75, 80, 85, 90, 95, 100, 105, 110, 115, 120, 125, 130)
        @JvmField val LEGACY_SIZES = intArrayOf(85, 100, 120)

        @JvmStatic fun nearest(values: IntArray, amount: Int): Int {
            var best = 0
            for (i in 1 until values.size) {
                if (Math.abs(values[i] - amount) < Math.abs(values[best] - amount)) best = i
            }
            return best
        }

        @JvmStatic fun controlGap(h: MainActivity): Int =
            // NativeControls.ControlRow enforces a 4dp scaled gap for adjacent controls.
            // Use that same effective gap in the width contract so END alignment never
            // moves the menu outside its allotted row at non-default UI scales.
            maxOf(1, Math.round(3 * h.resources.displayMetrics.density), h.dp(4f))
        @JvmStatic fun menuWidth(h: MainActivity): Int =
            ExpressiveChoices.touch(h) + h.dp(11f)
        @JvmStatic fun compactWidth(h: MainActivity): Int =
            menuWidth(h) + ExpressiveChoices.touch(h) + controlGap(h)

        @JvmStatic fun teamColor(role: GrimoireData.Role): Int {
            val light = Color.red(MainActivity.BG) > 160
            return when {
                role.evil() -> if (light) 0xff982f3c.toInt() else 0xffef9da4.toInt()
                role.team == "fabled" || role.team == "loric" -> MainActivity.GOLD
                else -> if (light) 0xff245b85.toInt() else 0xffa7caff.toInt()
            }
        }
    }

    @JvmField val prefs: SharedPreferences = h.getSharedPreferences("character-viewer", 0)
    @JvmField var mode: Int
    @JvmField var zoom: Int
    @JvmField var abilities: Boolean

    init {
        val savedMode = prefs.getInt(scope + ".mode", defaultMode)
        mode = (if (scope == "picker") defaultMode else savedMode).coerceIn(ICONS, if (fit) FITTED else TILES)
        val legacyIndex = prefs.getInt(scope + ".size", 1).coerceIn(0, LEGACY_SIZES.lastIndex)
        zoom = nearest(SIZES, prefs.getInt(scope + ".sizePercent", LEGACY_SIZES[legacyIndex]))
        abilities = if (savedMode == mode) prefs.getBoolean(scope + ".info", mode != ICONS) else mode != ICONS
    }

    fun mode(value: Int) {
        if (value !in ICONS..(if (fit) FITTED else TILES) || mode == value) return
        mode = value
        abilities = value != ICONS
        save()
    }

    fun toggleInfo() { abilities = !abilities; save() }
    fun zoom(value: Int) { zoom = value.coerceIn(0, SIZES.lastIndex); save() }

    fun save() {
        prefs.edit().putInt(scope + ".mode", mode)
            .putInt(scope + ".size", nearest(LEGACY_SIZES, SIZES[zoom]))
            .putInt(scope + ".sizePercent", SIZES[zoom])
            .putBoolean(scope + ".info", abilities).apply()
    }

    fun dp(x: Float): Int = h.dp(x)
    fun touch(): Int = ScriptTools.touch(h)

    fun artSize(bare: Boolean): Int {
        val base = when (mode) {
            ICONS -> if (bare) 42 else 65
            SINGLE -> 52
            DOUBLE -> 38
            FITTED -> 30
            else -> 57
        }
        return Math.round(base * SIZES[zoom] / 100f)
    }

    fun columns(availablePx: Int, bare: Boolean): Int {
        return when (mode) {
            SINGLE -> 1
            DOUBLE, FITTED -> 2
            TILES -> (availablePx / dp(124 * SIZES[zoom] / 100f)).coerceIn(2, 4)
            else -> {
                var cell = maxOf(touch() + dp(12f), dp(75 * SIZES[zoom] / 100f))
                if (abilities) cell = maxOf(cell, dp(105f))
                (availablePx / cell).coerceIn(2, 8)
            }
        }
    }

    fun controls(changed:Runnable):LinearLayout=controls(0f,0f,changed)
    fun controls(outerRadius:Float,inset:Float,changed: Runnable): LinearLayout {
        val bar = h.row()
        bar.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        val menu = h.vectorButton(GLYPHS[mode], "Character view: " + LABELS[mode]) {}
        val info = h.vectorButton("info", "Show character abilities") {}
        val paint = Runnable {
            IconGlyph.apply(menu, GLYPHS[mode], MainActivity.TEXT, 21, false)
            menu.setCompoundDrawables(null, null, IconGlyph.drawable(h, "chevron-down", MainActivity.MUTED, 9), null)
            menu.contentDescription = "Character view: " + LABELS[mode] +
                if (mode == FITTED) "" else ", " + SIZES[zoom] + " percent"
            info.isSelected = abilities
            info.contentDescription = if (abilities) "Hide character abilities" else "Show character abilities"
            fun nested(fill:Int,border:Int)=if(outerRadius>0f)h.innerBg(fill,border,outerRadius,inset)else h.bg(fill,border,10f)
            menu.background=nested(MainActivity.PANEL,MainActivity.LINE)
            info.background=nested(if (abilities) MainActivity.RAISED else MainActivity.PANEL,
                if (abilities) MainActivity.GOLD else MainActivity.LINE)
            IconGlyph.apply(info, "info", if (abilities) MainActivity.GOLD else MainActivity.TEXT, 21, false)
        }
        paint.run()

        menu.setOnClickListener {
            val labels = LABELS.copyOfRange(0, if (fit) 5 else 4)
            val glyphs = GLYPHS.copyOfRange(0, labels.size)
            val width = maxOf(dp(220f), minOf(dp(288f), labels.size * touch() + dp(30f)))
            val popup = ExpressiveChoices.Floating(h, menu, width, "Character view")
            val dialog = popup.dialog
            val body = popup.body
            val selected = ScriptTools.t(h, LABELS[mode], 13, MainActivity.MUTED, false)
            selected.gravity = Gravity.CENTER
            selected.maxLines = 1

            val sizing = h.vertical()
            val sizeRow = h.row()
            sizeRow.gravity = Gravity.CENTER_VERTICAL
            val sizeLabel = h.text("${SIZES[zoom]}%", 12f, MainActivity.GOLD, true)
            sizeLabel.setSingleLine(true)
            sizeLabel.contentDescription = "Character size ${SIZES[zoom]} percent"
            sizeRow.addView(sizeLabel, LinearLayout.LayoutParams(0, -2, 1f))
            val slider = SliderStyle.create(h)
            slider.max = SIZES.lastIndex
            slider.progress = zoom
            slider.contentDescription = "Character size ${SIZES[zoom]} percent"
            sizeRow.addView(slider, LinearLayout.LayoutParams(dp(142f), touch()))

            val place = Runnable { popup.place() }
            val repaint = Runnable {
                selected.text = LABELS[mode]
                sizing.visibility = if (mode == FITTED) View.GONE else View.VISIBLE
                sizeLabel.text = "${SIZES[zoom]}%"
                sizeLabel.contentDescription = "Character size ${SIZES[zoom]} percent"
                slider.progress = zoom
                slider.contentDescription = "Character size ${SIZES[zoom]} percent"
                paint.run()
                if (dialog.isShowing) body.post(place)
            }
            val group = ExpressiveChoices.iconGroup(h, labels, glyphs, mode) { index ->
                mode(index)
                repaint.run()
                changed.run()
                if (!menu.isAttachedToWindow) dialog.dismiss()
            }
            body.addView(group, LinearLayout.LayoutParams(-1, touch()))
            ScriptTools.add(body, selected, 4)
            val divider = ScriptTools.sectionRule(h)
            val dividerParams = LinearLayout.LayoutParams(-1, maxOf(1, dp(1f)))
            dividerParams.topMargin = dp(6f)
            dividerParams.bottomMargin = dp(3f)
            sizing.addView(divider, dividerParams)
            sizing.addView(sizeRow, LinearLayout.LayoutParams(-1, -2))

            var draft = zoom
            var dragging = false
            val commit = Runnable {
                if (draft != zoom) {
                    zoom(draft)
                    repaint.run()
                    changed.run()
                    if (!menu.isAttachedToWindow) dialog.dismiss()
                }
            }
            slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        draft = progress
                        sizeLabel.text = "${SIZES[progress]}%"
                        sizeLabel.contentDescription = "Character size ${SIZES[progress]} percent"
                        slider.contentDescription = "Character size ${SIZES[progress]} percent"
                        if (!dragging) commit.run()
                    }
                }
                override fun onStartTrackingTouch(bar: SeekBar) { dragging = true }
                override fun onStopTrackingTouch(bar: SeekBar) { dragging = false; commit.run() }
            })
            body.addView(sizing, LinearLayout.LayoutParams(-1, -2))
            repaint.run()
            popup.show()
        }
        info.setOnClickListener { toggleInfo(); paint.run(); changed.run() }
        bar.addView(menu, LinearLayout.LayoutParams(menuWidth(h), touch()))
        val infoParams = LinearLayout.LayoutParams(ExpressiveChoices.touch(h), touch())
        infoParams.leftMargin = controlGap(h)
        bar.addView(info, infoParams)
        return bar
    }

    fun animate(view: View) {
        if (h.data.reduceMotion) return
        view.animate().cancel()
        view.alpha = .72f
        view.scaleX = .985f
        view.scaleY = .985f
        view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(170).start()
    }

    /** Fit indivisible words to the measured cell without breaking the role name. */
    internal class Name(@JvmField val h: MainActivity, @JvmField val size: Int) : TextView(h) {
        @JvmField val measure = Paint()
        init {
            includeFontPadding = false
            typeface = AppTypography.bold(h, h.data.bodyFont)
            setTextColor(MainActivity.TEXT)
            maxLines = 3
        }
        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val width = MeasureSpec.getSize(widthSpec) - compoundPaddingLeft - compoundPaddingRight - 2
            var px = h.dp(size.toFloat()).toFloat()
            var widest = 0f
            measure.set(paint)
            measure.textSize = px
            for (word in text.toString().split(Regex("\\s+"))) widest = maxOf(widest, measure.measureText(word))
            if (width > 0 && widest > width) px = maxOf(1f, px * width / widest * .97f)
            if (Math.abs(textSize - px) > .15f) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px)
            super.onMeasure(widthSpec, heightSpec)
        }
    }

    internal class Card(
        @JvmField val view: LinearLayout,
        @JvmField val art: View,
        @JvmField val name: TextView,
        @JvmField val badge: TextView,
        @JvmField val ability: TextView
    ) {
        internal var boundRole: GrimoireData.Role? = null
    }
    /** A public bare-icon card can safely bind another role without recreating
     * its view tree. The token branch is deliberately immutable: physical
     * Storyteller tokens may have multiple private artwork subscriptions. */
    fun recycleBare(card:Card) {
        val art=card.art as? ImageView?:return
        RoleArtwork.unbind(art);art.animate().cancel();art.setImageDrawable(null)
        card.boundRole=null
        (card.view as? CharacterTypeTile)?.bindType(null)
    }
    fun rebindBare(card: Card, role: GrimoireData.Role, activate: Runnable,
                   reference: Runnable?, showInfo: Boolean, displayName: String,
                   selection: Boolean?, description: String) {
        val art = card.art as? ImageView ?: error("Only public bare-icon cards are recyclable")
        if (card.boundRole !== role) {
            RoleArtwork.unbind(art)
            art.animate().cancel()
            art.setImageDrawable(null)
            CharacterPanel.bindArt(h, role, art, dp(artSize(true).toFloat()))
            card.boundRole = role
        }
        if (h.data.grayscaleIcons) art.colorFilter = GrimoireBoard.MONO else art.clearColorFilter()
        (card.view as? CharacterTypeTile)?.bindType(role.team)
        val color = teamColor(role)
        if (card.name.currentTextColor != color) card.name.setTextColor(color)
        TravellerInk.name(card.name,role,displayName)
        if (card.ability.text.toString() != role.ability) card.ability.text = role.ability
        card.ability.visibility = if(showInfo) View.VISIBLE else View.GONE
        card.badge.visibility = View.GONE
        card.view.isPressed=false
        val previousSelection=card.view.isSelected
        card.view.isSelected=selection==true
        // The selected visual is contextual; no selection leaks when a role
        // cell is recycled from an add/remove picker to another selection.
        if(previousSelection!=card.view.isSelected)card.view.background=h.bg(if(selection==true)MainActivity.RAISED else MainActivity.SURFACE,
            if(selection==true)MainActivity.GOLD else MainActivity.LINE,10f)
        card.view.contentDescription=description
        card.view.setOnClickListener { activate.run() }
        card.view.setOnLongClickListener(if(reference==null)null else View.OnLongClickListener { reference.run();true })
        card.view.isLongClickable=reference!=null
    }

    fun card(role: GrimoireData.Role, bare: Boolean, activate: Runnable, reference: Runnable?, showInfo: Boolean): Card {
        val tall = mode == ICONS || mode == TILES
        val doubleColumn = mode == DOUBLE
        val tile = if(bare&&(tall||doubleColumn))CharacterTypeTile(h,true,true).apply{bindType(role.team)}
            else if (tall || doubleColumn) h.vertical() else h.row()
        tile.gravity = when { tall -> Gravity.TOP or Gravity.CENTER_HORIZONTAL; doubleColumn -> Gravity.TOP; else -> Gravity.CENTER_VERTICAL }
        tile.setPadding(dp(if (tall) 4f else 6f), dp(5f), dp(if (tall) 4f else 6f), dp(5f))
        tile.background = h.bg(MainActivity.SURFACE, MainActivity.LINE, 10f)
        tile.minimumHeight = touch()

        val size = dp(artSize(bare).toFloat())
        val art: View = if (bare) {
            val img = ImageView(h)
            img.scaleType = ImageView.ScaleType.FIT_CENTER
            CharacterPanel.bindArt(h, role, img, size)
            img.tag = "v8-role-art"
            if (h.data.grayscaleIcons) img.colorFilter = GrimoireBoard.MONO
            img
        } else GrimoireBoard.TokenView(h, h.data, role, if (role.evil()) "evil" else "good", false, false, 0)
        art.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO

        val icon = FrameLayout(h)
        icon.clipChildren = false
        icon.addView(art, FrameLayout.LayoutParams(-1, -1))
        val badge = h.text("!", 12f, 0xffffffff.toInt(), false)
        badge.gravity = Gravity.CENTER
        badge.background = h.bg(0xffb53e42.toInt(), 0, 99f)
        badge.visibility = View.GONE
        badge.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        icon.addView(badge, FrameLayout.LayoutParams(dp(19f), dp(19f), Gravity.TOP or Gravity.RIGHT))
        val header = if (doubleColumn) h.row() else tile
        header.gravity = if (doubleColumn) Gravity.CENTER_VERTICAL else tile.gravity
        header.addView(icon, LinearLayout.LayoutParams(size, size))

        val copy = h.vertical()
        val name = Name(h, if (tall) (if (mode == ICONS) 11 else 13) else if (mode == DOUBLE) 12 else 14)
        name.gravity = if (tall) Gravity.CENTER else Gravity.START
        name.setTextColor(teamColor(role))
        TravellerInk.name(name,role,role.name)
        copy.addView(name, LinearLayout.LayoutParams(-1, -2))

        val ability = h.text(role.ability, if (mode == ICONS) 11f else 12f, MainActivity.TEXT, false)
        ability.includeFontPadding = false
        ability.visibility = if (showInfo) View.VISIBLE else View.GONE
        val abilityParams = LinearLayout.LayoutParams(-1, -2)
        abilityParams.topMargin = dp(3f)
        if (!doubleColumn) copy.addView(ability, abilityParams)

        when {
            doubleColumn -> {
                val p = LinearLayout.LayoutParams(0, -2, 1f)
                p.leftMargin = dp(5f)
                header.addView(copy, p)
                tile.addView(header, LinearLayout.LayoutParams(-1, -2))
                tile.addView(ability, abilityParams)
            }
            tall -> tile.addView(copy, LinearLayout.LayoutParams(-1, -2))
            else -> {
                val p = LinearLayout.LayoutParams(0, -2, 1f)
                p.leftMargin = dp(7f)
                tile.addView(copy, p)
            }
        }
        tile.contentDescription = role.name + if (showInfo) ", " + role.ability else ""
        tile.isFocusable = true
        tile.isClickable = true
        tile.setOnClickListener { activate.run() }
        if (reference != null) tile.setOnLongClickListener { reference.run(); true }
        h.pressFeedback(tile)
        return Card(tile, art, name, badge, ability).also { it.boundRole=role }
    }

    fun rows(parent: LinearLayout, roles: List<GrimoireData.Role>, bare: Boolean, showInfo: Boolean,
             activate: Consumer<GrimoireData.Role>, reference: Consumer<GrimoireData.Role>?,
             hook: BiConsumer<GrimoireData.Role, Card>?) {
        val available = if (AdaptiveWindow.of(h).widthDp >= 600) {
            AdaptiveCataloguePane.width(parent, h,
                minOf(AdaptiveWindow.of(h).contentWidthPx(), maxOf(dp(240f), h.adaptiveDialogWidthPx())) - dp(40f))
        } else h.resources.displayMetrics.widthPixels - dp(40f)
        val cols = columns(maxOf(dp(180f), available), bare)
        for (i in roles.indices step cols) {
            val row = h.row()
            row.gravity = Gravity.TOP
            for (j in 0 until cols) {
                val child: View = if (i + j >= roles.size) View(h) else {
                    val role = roles[i + j]
                    val tile = card(role, bare, Runnable { activate.accept(role) },
                        reference?.let { callback -> Runnable { callback.accept(role) } }, showInfo)
                    hook?.accept(role, tile)
                    tile.view
                }
                val p = LinearLayout.LayoutParams(0, -2, 1f)
                if (j > 0) p.leftMargin = dp(5f)
                row.addView(child, p)
            }
            h.add(parent, row, -1, -2, 5)
        }
    }
}

