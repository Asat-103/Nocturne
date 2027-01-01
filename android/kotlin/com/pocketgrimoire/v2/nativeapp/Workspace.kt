package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams

/** Stable IDs match the existing tab preferences. Each page owns exactly one vertical scroller. */
internal class Workspace(private val host: MainActivity, private val geometry: AdaptiveWindow) {
    private enum class Page(val id: Int, val ownsScroll: Boolean = true) {
        DESK(0), SCRIPTS(1), GAMES(3, false), SETTINGS(4, false), TOWNS(5), GLOSSARY(6), WIKI(7)
    }
    private val page = Page.values().firstOrNull { it.id == host.currentHomeTab } ?: Page.DESK

    fun mount() = with(host) {
        val bounds = FrameLayout.LayoutParams(-1, -1).apply {
            leftMargin = geometry.railWidthPx()
            bottomMargin = if (geometry.rail()) 0 else dp(83f)
        }
        if (page == Page.DESK) {
            GameDesk(host, geometry).mount(bounds)
            homeTabs()
            return@with
        }
        val base = vertical()
        val inset = dp(14f)
        val topInset=if(AdaptiveHeaderChrome.flatRail(geometry)&&page.ownsScroll){
            if(page==Page.TOWNS)AdaptiveHeaderChrome.railInset(geometry) else AdaptiveHeaderChrome.controlTop(host,geometry)
        } else dp(when {
            !page.ownsScroll -> 4f
            page == Page.GLOSSARY -> 6f
            else -> 12f
        })
        base.setPadding(inset,topInset,inset,dp(18f))
        val shell = if (page.ownsScroll) base else vertical()
        (root ?: return@with).addView(shell, bounds)
        if (page == Page.TOWNS) {
            ensureTownUi()
            townUi?.mount(base)
            homeTabs()
            return@with
        }
        val header = makeHeader()
        val controls = catalogueControlHeightPx()
        if (page.ownsScroll) {
            val compact = page == Page.GLOSSARY || page == Page.SCRIPTS
            base.addView(header, LayoutParams(-1, if (compact) controls else maxOf(dp(52f), controls)).apply {
                bottomMargin = dp(if (compact) 2f else 8f)
            })
        } else {
            header.setPadding(inset, dp(4f), inset, 0)
            shell.addView(header, LayoutParams(-1, maxOf(dp(56f), controls + dp(4f))))
            val body = if (page == Page.SETTINGS && SettingsHub.split(host)) base
                else scroll(base).apply { isFillViewport = true }
            shell.addView(body, LayoutParams(-1, 0, 1f))
        }
        homeTabs()
        when (page) {
            Page.SCRIPTS -> renderScripts(base)
            Page.GAMES -> renderGames(base)
            Page.GLOSSARY -> base.addView(CharactersUi(host).content(header), LayoutParams(-1, 0, 1f))
            Page.WIKI -> base.addView(WikiUi(host).content(), LayoutParams(-1, 0, 1f))
            Page.SETTINGS -> renderSettings(base)
            else -> Unit
        }
    }

    private fun makeHeader(): LinearLayout = with(host) {
        val caption = when (page) {
            Page.SCRIPTS -> if (scriptsHomebrew && !scriptsSaved) "botchomebrew.wiki" else "botcscripts.com"
            Page.GAMES -> "Saved games"
            Page.GLOSSARY -> CharactersUi.headerCaption(host)
            Page.WIKI -> "Wiki"
            else -> "Settings"
        }
        val header = row().apply { if(AdaptiveHeaderChrome.flatRail(geometry))tag="adaptive-page-header" }
        val label = title(caption, 23f)
        if (page == Page.GLOSSARY) label.tag = "catalogue-page-title"
        fitLine(label, 10f, 23f)
        label.ellipsize = null
        if (page == Page.SCRIPTS || page == Page.GLOSSARY) CharactersUi.bindHeaderCaption(host, label)
        label.gravity = Gravity.CENTER_VERTICAL
        label.contentDescription = caption
        val hinged = geometry.separatingHinge() != null
        header.addView(label, LayoutParams(0, -1, 1f).apply {
            rightMargin = dp(6f)
            if (hinged) {
                width = maxOf(dp(100f), geometry.leftPanePx() - geometry.railWidthPx() - dp(28f))
                weight = 0f
            }
        })
        if (hinged) header.addView(View(host), LayoutParams(0, 1, 1f))
        val action = if (page == Page.SETTINGS) vectorButton("x", "Close Settings") { closeSettings() }
            else vectorButton("material:settings", "Settings") { navigateHomeTab(4) }
        val side = catalogueControlHeightPx()
        header.addView(action, LayoutParams(side, side))
        if (page == Page.SCRIPTS) bindScriptHeader(header, label)
        header
    }
}
