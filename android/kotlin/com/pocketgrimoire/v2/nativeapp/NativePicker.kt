package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.util.function.Consumer
import java.util.function.BiConsumer

/** Context adapter for the one shared native character viewer. A render uses one preference/session snapshot. */
internal object NativePicker {
    @JvmField val VIEWS = arrayOf("Icons", "Single column", "Two columns", "Tiles")
    @JvmStatic fun viewer(h: MainActivity) = CharacterViewer(h, "picker", h.data.pickerView, false)
    @JvmStatic fun columns(h: MainActivity): Int = columns(h, false)
    @JvmStatic fun columns(h: MainActivity, bareIcon: Boolean) = columns(h, viewer(h), bareIcon)
    @JvmStatic fun columns(h: MainActivity, v: CharacterViewer, bareIcon: Boolean) =
        v.columns(maxOf(h.dp(180f), h.dp((h.sheetWidthEstimateDp() - 28).toFloat())), bareIcon)
    @JvmStatic fun viewButton(h: MainActivity, changed: Runnable): LinearLayout {
        val v = viewer(h)
        return v.controls { h.data.pickerView = v.mode; h.data.save(); changed.run() }
    }
    @JvmStatic fun animate(h: MainActivity, view: View) = viewer(h).animate(view)
    internal class Tile(@JvmField val view: LinearLayout, @JvmField val token: View, @JvmField val name: TextView, @JvmField val badge: TextView)
    @JvmStatic fun tile(h: MainActivity, role: GrimoireData.Role, ability: Boolean, action: Runnable) =
        tile(h, role, ability, false, action)
    @JvmStatic fun tile(h: MainActivity, role: GrimoireData.Role, ability: Boolean, bareIcon: Boolean, action: Runnable) =
        tile(h, viewer(h), role, ability, bareIcon, action)
    @JvmStatic fun tile(h: MainActivity, v: CharacterViewer, role: GrimoireData.Role, ability: Boolean, bareIcon: Boolean, action: Runnable): Tile {
        val card = v.card(role, bareIcon, action, Runnable { CharacterPanel.show(h, role) }, ability && v.abilities)
        if (ability && v.abilities && v.mode == CharacterViewer.ICONS) {
            // The visible ability text supplies the reference affordance
            // without another full-height info button in each compact tile.
            card.ability.setOnClickListener { CharacterPanel.show(h, role) }
            card.ability.contentDescription = "Read ${role.name} ability. ${role.ability}"
            card.ability.isFocusable = true
        }
        return Tile(card.view, card.art, card.name, card.badge)
    }
    @JvmStatic fun rows(h: MainActivity, parent: LinearLayout, roles: List<GrimoireData.Role>, abilities: Boolean, action: Consumer<GrimoireData.Role>, hook: BiConsumer<GrimoireData.Role, Tile>?) =
        rows(h, parent, roles, abilities, false, action, hook)
    @JvmStatic fun rows(h: MainActivity, parent: LinearLayout, roles: List<GrimoireData.Role>, abilities: Boolean, bareIcon: Boolean, action: Consumer<GrimoireData.Role>, hook: BiConsumer<GrimoireData.Role, Tile>?) {
        val v = viewer(h)
        val cols = if(parent.tag=="setup-split-picker") v.columns(maxOf(h.dp(180f),h.dp((h.sheetWidthEstimateDp()-380).toFloat())),bareIcon) else columns(h, v, bareIcon)
        for (start in roles.indices step cols) {
            val row = h.row().apply { gravity = Gravity.TOP }
            for (j in 0 until cols) {
                val child = if (start + j >= roles.size) View(h) else {
                    val role = roles[start + j]
                    val choice = tile(h, v, role, abilities, bareIcon, Runnable { action.accept(role) })
                    hook?.accept(role, choice)
                    choice.view
                }
                val params = LinearLayout.LayoutParams(0, -2, 1f)
                if (j > 0) params.leftMargin = h.dp(5f)
                row.addView(child, params)
            }
            h.add(parent, row, -1, -2, 5)
        }
    }
}
