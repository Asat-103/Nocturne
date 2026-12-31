package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.ScrollView

/** Scrolling remains native, with no displayed scrollbar or layout gutter. */
internal object PanelScrollbars {
    @JvmStatic
    fun gutterPx(@Suppress("UNUSED_PARAMETER") view: View): Int = 0

    @JvmStatic
    fun create(context: Context): ScrollView = ScrollView(context).also(::style)

    @JvmStatic
    fun applyTree(root: View) {
        style(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) applyTree(root.getChildAt(i))
    }

    @JvmStatic
    fun style(view: View) {
        view.isVerticalScrollBarEnabled = false
        view.isHorizontalScrollBarEnabled = false
        view.scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
        view.scrollBarSize = 0
        if (view is AbsListView) view.isFastScrollEnabled = false
    }
}
