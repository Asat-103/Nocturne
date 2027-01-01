package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Typeface

/** App-wide typeface identity and immutable loaded asset cache. */
internal object AppTypography {
    private val cache = HashMap<String,Typeface>()
    @JvmStatic fun normalizeFont(name: String?): String? = if (name == "Goudy") "Literata" else name
    @Synchronized private fun asset(c: Context, file: String, fallback: Typeface): Typeface =
        cache[file] ?: (try { Typeface.createFromAsset(c.assets,"fonts/$file.ttf") } catch (_: Exception) { fallback }).also { cache[file]=it }
    @JvmStatic fun secondary(c: Context,name: String?): Typeface = when(normalizeFont(name)) {
        "Vinque" -> asset(c,"Vinque",Typeface.SERIF)
        "Literata" -> asset(c,"Literata-Regular",Typeface.SERIF)
        else -> asset(c,"Metamorphous",Typeface.SERIF)
    }
    @JvmStatic fun body(c: Context,name: String?): Typeface = when(normalizeFont(name)) {
        "Atkinson Hyperlegible" -> asset(c,"AtkinsonHyperlegible-Regular",Typeface.DEFAULT)
        "Alegreya Sans" -> asset(c,"AlegreyaSans-Regular",Typeface.DEFAULT)
        "IBM Plex Mono" -> asset(c,"IBMPlexMono-Regular",Typeface.MONOSPACE)
        "Eczar" -> asset(c,"Eczar-Regular",Typeface.SERIF)
        "Lora" -> asset(c,"Lora-Regular",Typeface.SERIF)
        "Classic serif" -> Typeface.SERIF
        "Literata" -> asset(c,"Literata-Regular",Typeface.SERIF)
        else -> Typeface.DEFAULT
    }
    @JvmStatic fun token(c:Context) = asset(c,"Literata-Regular",Typeface.SERIF)
    @JvmStatic fun italic(c:Context) = asset(c,"Literata-Italic",Typeface.create(Typeface.SERIF,Typeface.ITALIC))
    @JvmStatic fun bold(c:Context,name:String?):Typeface = when(normalizeFont(name)) {
        "Literata" -> asset(c,"Literata-Bold",Typeface.create(Typeface.SERIF,Typeface.BOLD))
        "Atkinson Hyperlegible" -> asset(c,"AtkinsonHyperlegible-Bold",Typeface.DEFAULT_BOLD)
        "Alegreya Sans" -> asset(c,"AlegreyaSans-Bold",Typeface.DEFAULT_BOLD)
        "IBM Plex Mono" -> asset(c,"IBMPlexMono-Bold",Typeface.create(Typeface.MONOSPACE,Typeface.BOLD))
        "Eczar" -> asset(c,"Eczar-Bold",Typeface.create(Typeface.SERIF,Typeface.BOLD))
        "Lora" -> asset(c,"Lora-Bold",Typeface.create(Typeface.SERIF,Typeface.BOLD))
        else -> Typeface.create(body(c,name),Typeface.BOLD)
    }
}
