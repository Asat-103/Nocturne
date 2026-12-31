package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Lossless individual A4 PNG pages, preserving the same vector layout and print duplex pagination. */
internal object ScriptImageExport {
    const val WIDTH=1488
    const val HEIGHT=2105
    fun prepare(activity:Activity,roles:List<ScriptTools.RoleLine>,meta:JSONObject,options:PdfExportOptions.Selection,filename:String):List<Uri>{
        val pages=ScriptSheetPdf.imagePages(activity,roles,meta,options.theme,options.style,options.print())
        if(pages.isEmpty())throw IOException("No pages")
        val uris=ArrayList<Uri>(pages.size)
        for((index,picture) in pages.withIndex()){
            val bitmap=Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888)
            try{
                Canvas(bitmap).drawPicture(picture,Rect(0,0,WIDTH,HEIGHT))
                val bytes=ByteArrayOutputStream().use{out->if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw IOException("Could not encode image");out.toByteArray()}
                val suffix=if(pages.size==1)"" else "-page-"+(index+1)
                // Leave space for page suffix and extension inside the provider's 80-character basename.
                val stem=(filename+options.suffix()).take(64)
                uris.add(ShareProvider.create(activity,"image/png",stem+suffix+".png",bytes))
            }finally{bitmap.recycle()}
        }
        return uris
    }
}
