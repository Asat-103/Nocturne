package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.drawable.Drawable
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ImageSpan
import android.view.Gravity
import android.widget.TextView
import java.util.Locale

/**
 * One coherent outline system: existing Lucide resources and matched local
 * Canvas icons. Legacy Material names remain aliases so controls retain
 * their meaning across the Kotlin migration.
 */
object IconGlyph {
    private val aliases=hashMapOf(
        "bookmark-border" to "bookmark","shroud" to "bookmark","favorite-border" to "heart","favorite" to "heart",
        "heart-filled" to "heart-check","share" to "share-2","delete" to "trash-2","add" to "plus","close" to "x",
        "arrow-back" to "arrow-left","arrow-upward" to "arrow-up","arrow-downward" to "arrow-down","open-in-new" to "external-link",
        "visibility" to "eye","heart-broken" to "heart-crack","swap-horiz" to "arrow-left-right","gpp-maybe" to "shield-alert",
        "filter-list" to "filter-funnel","library-books" to "book-stack","drag-handle" to "grip-horizontal",
        "grip" to "grip-vertical","material-bookmark" to "bookmark-check"
    )
    private val leadingIcon=Regex("^[\\uFFFC\\s\\u2009]+")
    /** Action-only defaults; bespoke controls can replace the inline glyph. */
    @JvmStatic fun buttonIcon(label:String?):String?{
        val s=label?.trim { it <= ' ' }?.lowercase(Locale.US)?:return null
        return when(s){
            "back","return","return to grimoire","return to town","previous"->"chevron-left"
            "continue","characters →","next"->"chevron-right"
            "reveal","show character"->"visibility"
            "preview pdf"->"eye"
            "cover","confirm & hide"->"eye_off"
            "restore","restore defaults","reset preferences","reset","retry","retry refresh"->"refresh-cw"
            "open grimoire"->"book-open"
            "script reference","open in wiki"->"book-open-text"
            "open json file"->"folder-open"
            "public script qr"->"scan-qr"
            "import"->"file-down"
            "paste clipboard","paste json","copy json text"->"copy"
            "browse script catalogue"->"search"
            "attach to player"->"user-round"
            "detach"->"circle-minus"
            "delete","remove player","remove reminder","remove support token","clear current notes","clear custom cards & reminders","clear saved scripts"->"trash-2"
            "archive & clear current game","archive & start","archive & start new"->"file-text"
            "end without saving"->"x"
            "randomize"->"dice-5"
            "draw tokens","resume assignments"->"hand"
            "publish tokens"->"file-up"
            "setup game"->"settings"
            "sheet & share"->"share-2"
            "token scale & arrangement"->"layout-grid"
            "read agpl-3.0","upstream source","android build recipe","visit botc scripts","open official script tool ↗"->"external-link"
            "apply","use script"->"check"
            "filters"->"sliders-horizontal"
            "manage saved scripts"->"grip"
            else->when{
                s.contains("new game")||s.contains("start new")||s.startsWith("add ")->"plus"
                s.startsWith("import ")->"file-down"
                s.startsWith("export ")->"file-up"
                s.startsWith("share ")->"share-2"
                s.startsWith("save ")->"bookmark"
                s.startsWith("confirm")->"check"
                s.startsWith("cancel")->"x"
                s=="done"->"check"
                s.startsWith("undo")->"undo-2"
                s.startsWith("redo")->"redo-2"
                s.startsWith("pick one")->"hand"
                s.startsWith("back to")->"chevron-left"
                else->null
            }
        }
    }
    @JvmStatic fun drawable(c:Context,name:String?,tint:Int,sizeDp:Int):Drawable?{
        var src=name?.lowercase(Locale.ROOT)?.replace('_','-')?:return null
        val legacy=src.startsWith("material:")
        if(legacy)src=src.substring(9)
        // Retain checked outlines for the formerly filled save marker only.
        if(legacy&&src=="bookmark")src="material-bookmark"
        val outline=aliases[src]?:src
        val px=maxOf(1,Math.round(sizeDp*c.resources.displayMetrics.density))
        var d:Drawable?=OutlineUiGlyph.create(outline,tint,px)
        if(d==null){
            val res=c.resources.getIdentifier("lucide_"+outline.replace('-','_'),"drawable",c.packageName)
            if(res==0)return null
            d=c.getDrawable(res)?.mutate()?:return null
            d.setTint(tint)
        }
        d.setBounds(0,0,px,px)
        return d
    }
    @JvmStatic fun apply(t:TextView,name:String?,tint:Int,sizeDp:Int,showText:Boolean){
        // Likes/counts retain the plain drawable; formerly filled favourites
        // applied to a control use the selected outline.
        val visual=if(name=="material:favorite")"heart-check" else name
        val d=drawable(t.context,visual,tint,sizeDp)?:return
        val label=leadingIcon.replaceFirst(t.text.toString(),"")
        if(t.contentDescription.isNullOrEmpty())t.contentDescription=if(label.isNotEmpty())label else name
        t.setCompoundDrawables(null,null,null,null)
        val s=SpannableString(if(showText&&label.isNotEmpty())"\uFFFC\u2009 "+label else "\uFFFC")
        s.setSpan(ImageSpan(d,ImageSpan.ALIGN_CENTER),0,1,Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        t.text=s;t.gravity=Gravity.CENTER
    }
}
