package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import com.nocturne.session.Session
import com.nocturne.session.Session.Action
import com.pocketgrimoire.v2.nativeapp.MainActivity.*

internal class GameDesk(private val h: MainActivity, private val geometry: AdaptiveWindow) {
    private val split = h.adaptiveHomeDesk(geometry)
    private val compact = geometry.heightDp < 480
    private val gap = h.dp(if (compact) 9f else 14f)
    private val control = maxOf(h.touchSize(), h.dp(48f))
    private val session = with(h.data) {
        Session(hasActiveSession(), drawActive, players.size, alive(), day, phase == "night",
            archives.length(), canArchiveCurrent(), recoveryBlocked(), h.townsUi?.linked() == true)
    }

    private fun LinearLayout.place(child: View, height: Int, margin: Int = 0) {
        addView(child, LayoutParams(-1, height).apply { topMargin = margin })
    }

    private fun pane(content: LinearLayout) = h.scroll(content).apply {
        clipToPadding = true
        content.setPadding(gap, h.dp(8f), gap, h.dp(20f))
    }

    fun mount(bounds: FrameLayout.LayoutParams) {
        val surface = h.row()
        surface.tag = if (split) "adaptive-home-workspace" else "home-desk"
        h.root.addView(surface, bounds)
        val desk = h.vertical()
        desk.tag = "adaptive-home-station"
        surface.addView(pane(desk), LayoutParams(if (split) h.adaptiveHomeLeftPx(geometry) else -1, -1))
        val library = if (!split) desk else h.vertical().also {
            surface.addView(pane(it), LayoutParams(0, -1, 1f).apply {
                leftMargin = if (geometry.separatingHinge() == null) h.dp(6f) else geometry.hingeGapPx()
            })
        }
        val title = h.row()
        title.gravity = Gravity.CENTER_VERTICAL
        title.addView(NocturneWordmark(h).apply { tag = "home-wordmark" }, LayoutParams(0, -1, 1f))
        title.addView(h.vectorButton("material:settings", "Settings") { h.navigateHomeTab(4) },
            LayoutParams(control, control))
        desk.place(title, maxOf(control, h.dp(if (compact) 48f else 72f)))
        if (session.primary == Action.RESUME) {
            desk.place(h.homeResumeCard().apply { contentDescription = "Resume · ${session.summary}" },
                maxOf(control, h.dp(88f)), gap)
        } else desk.place(invite(), maxOf(control, h.dp(if (compact) 90f else 114f)), gap)

        val actions = h.row()
        val other = when (session.secondary) {
            Action.RECOVER, Action.TOWN -> if (session.primary == session.secondary) Action.MANAGE else session.secondary
            else -> session.secondary
        }
        if (other != Action.MANAGE) actions.addView(button(Action.MANAGE), LayoutParams(0,-1,1f))
        actions.addView(button(other), LayoutParams(0,-1,1f).apply {
            if (actions.childCount > 0) leftMargin = h.dp(8f)
        })
        desk.place(actions, control, h.dp(9f))
        val heading = h.title("Scripts", 19f)
        heading.gravity = Gravity.CENTER_VERTICAL
        library.place(heading, h.dp(40f), if (split) 0 else h.dp(10f))
        h.renderHomeScripts(library)
    }

    private fun label(action: Action) = when (action) {
        Action.MANAGE -> "Saved games"
        Action.RECOVER -> "Restore backup"
        Action.TOWN -> "Open town"
        Action.IMPORT -> "Import script"
        Action.RESUME -> "Resume"
        else -> "New game"
    }

    private fun dispatch(action: Action) {
        when (action) {
            Action.MANAGE -> h.navigateHomeTab(3)
            Action.RECOVER -> h.backupRestorePage()
            Action.TOWN -> h.townsUi?.openLinkedTown()
            Action.IMPORT -> h.importScriptMenu {}
            Action.NEW, Action.ARCHIVE -> h.startSetup()
            Action.RESUME -> error("The resume card owns its swipe and tap actions")
        }
    }

    private fun button(action: Action) = h.pill(label(action), false) { dispatch(action) }.apply {
        setCompoundDrawables(null, null, null, null)
        setPadding(h.dp(6f), 0, h.dp(6f), 0)
        h.fitMeasuredHeading(this, 14f)
        if (action == Action.ARCHIVE) contentDescription = "Archive and start a new game"
    }

    private fun invite(): View {
        val hero = FrameLayout(h)
        hero.background = h.bg(PANEL, GOLD, 16f)
        hero.clipToOutline = true
        hero.addView(NightSky(h, GOLD, BG, RAISED), FrameLayout.LayoutParams(-1, -1))
        val stack = h.vertical()
        stack.gravity = Gravity.CENTER_VERTICAL
        stack.setPadding(gap, 0, h.dp(5f), 0)
        val overline = h.text("STORYTELLER", 10f, GOLD, false)
        overline.letterSpacing = .12f
        h.fitMeasuredHeading(overline, 10f)
        val title = h.title(label(session.primary), 24f)
        h.fitMeasuredHeading(title, 24f)
        stack.place(overline, -2)
        stack.place(title, -2, h.dp(3f))
        hero.addView(stack, FrameLayout.LayoutParams(-1,-1).apply {
            rightMargin = h.dp(if (compact) 72f else 96f)
        })
        hero.contentDescription = label(session.primary)
        hero.isFocusable = true
        hero.setOnClickListener { dispatch(session.primary) }
        h.pressFeedback(hero)
        return hero
    }
}
