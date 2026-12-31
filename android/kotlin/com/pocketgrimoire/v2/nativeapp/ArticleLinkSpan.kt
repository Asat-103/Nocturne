package com.pocketgrimoire.v2.nativeapp

import android.text.TextPaint
import android.text.style.ClickableSpan
import android.view.View

/** Shared native link styling; callers separately enforce their source/URL policy before navigation. */
internal class ArticleLinkSpan(private val open: Runnable) : ClickableSpan() {
    override fun onClick(widget: View) = open.run()
    override fun updateDrawState(paint: TextPaint) {
        paint.color = MainActivity.GOLD
        paint.isUnderlineText = true
    }
}
