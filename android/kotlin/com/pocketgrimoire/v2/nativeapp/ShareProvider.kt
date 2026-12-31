package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.content.*
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID

/** Read-only scope-limited app-generated export files; every chooser carries explicit URI grants. */
class ShareProvider:ContentProvider(){
    companion object{
        const val AUTHORITY="com.pocketgrimoire.nativegrimoire.share"
        private val ID=Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        private val NAME=Regex("[A-Za-z0-9 ._()\\-]{1,96}")
        private val SAFE=Regex("[^A-Za-z0-9 ._()\\-]")
        private val PNG=byteArrayOf(0x89.toByte(),0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a)
        private fun ext(mime:String?)=when(mime){"application/pdf"->".pdf";"application/json"->".json";"application/zip"->".zip";"image/png"->".png";else->null}
        private fun safeName(name:String?,mime:String?):String?{
            val suffix=ext(mime)?:return null
            var n=name?.replace(SAFE,"_")?.trim{it<=' '}?:"Nocturne script"
            if(n.length>80)n=n.substring(0,80)
            if(n=="."||n==".."||n.isEmpty()||!NAME.matches(n))n="Nocturne script"
            return if(n.lowercase(Locale.US).endsWith(suffix))n else n+suffix
        }
        private fun base(c:Context)=File(c.cacheDir,"script_share")
        @JvmStatic @Throws(IOException::class)
        fun create(c:Context,mime:String,filename:String?,bytes:ByteArray?):Uri{
            val name=safeName(filename,mime)
            if(name==null||bytes==null||bytes.isEmpty()||bytes.size>16_000_000)throw IOException("Invalid file")
            if(mime=="application/pdf"&&(bytes.size<5||String(bytes,0,5,StandardCharsets.US_ASCII)!="%PDF-"))throw IOException("Invalid PDF")
            if(mime=="application/zip"&&(bytes.size<4||bytes[0]!=80.toByte()||bytes[1]!=75.toByte()))throw IOException("Invalid ZIP")
            if(mime=="image/png"&&(bytes.size<PNG.size||!bytes.copyOfRange(0,PNG.size).contentEquals(PNG)))throw IOException("Invalid PNG")
            val root=base(c);if(!root.isDirectory&&!root.mkdirs())throw IOException("Cache unavailable")
            root.listFiles()?.forEach{dir->if(dir.isDirectory&&System.currentTimeMillis()-dir.lastModified()>86400000L){dir.listFiles()?.forEach{if(it.isFile)it.delete()};dir.delete()}}
            val id=UUID.randomUUID().toString();val dir=File(root,id)
            if(!dir.mkdir())throw IOException("Cache unavailable")
            try{File(dir,name).outputStream().use{it.write(bytes)}}catch(e:IOException){dir.listFiles()?.forEach{it.delete()};dir.delete();throw e}
            return Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(id).appendPath(name).build()
        }
        @JvmStatic fun share(a:Activity,mime:String,filename:String?,bytes:ByteArray?){
            try{shareUris(a,mime,listOf(create(a,mime,filename,bytes)),if(mime=="application/zip")"Export source code" else "Share script")}
            catch(_:IOException){ScriptTools.toast(a,"Could not prepare script share")}
            catch(_:ActivityNotFoundException){ScriptTools.toast(a,"Could not prepare script share")}
        }
        /** Prepared images are emitted as individual scoped URIs, not a ZIP or giant combined raster. */
        @JvmStatic @Throws(IOException::class)
        fun shareUris(a:Activity,mime:String,uris:List<Uri>,caption:String){
            if(uris.isEmpty()||ext(mime)==null||uris.any{it.authority!=AUTHORITY||it.scheme!="content"||it.pathSegments.size!=2||!ID.matches(it.pathSegments[0])||!NAME.matches(it.pathSegments[1])||!it.pathSegments[1].lowercase(Locale.US).endsWith(ext(mime)!!)})throw IOException("Invalid share files")
            val send=Intent(if(uris.size==1)Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).setType(mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if(uris.size==1)send.putExtra(Intent.EXTRA_STREAM,uris[0])else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM,ArrayList(uris))
            val clip=ClipData.newUri(a.contentResolver,uris[0].lastPathSegment,uris[0])
            for(uri in uris.drop(1))clip.addItem(ClipData.Item(uri))
            send.clipData=clip
            a.startActivity(Intent.createChooser(send,caption))
        }
    }
    override fun onCreate()=true
    @Throws(FileNotFoundException::class)
    private fun resolve(uri:Uri):File{
        if(uri.authority!=AUTHORITY)throw FileNotFoundException()
        val p=uri.pathSegments
        if(p.size!=2||!ID.matches(p[0])||!NAME.matches(p[1]))throw FileNotFoundException()
        val name=p[1].lowercase(Locale.US)
        if(listOf(".json",".pdf",".zip",".png").none{name.endsWith(it)})throw FileNotFoundException()
        try{
            val root=base(context?:throw FileNotFoundException()).canonicalFile
            val f=File(File(root,p[0]),p[1]).canonicalFile
            if(!f.path.startsWith(root.path+File.separator)||!f.isFile)throw FileNotFoundException()
            return f
        }catch(_:IOException){throw FileNotFoundException()}
    }
    override fun getType(uri:Uri):String?=try{
        val name=resolve(uri).name.lowercase(Locale.US)
        when{ name.endsWith(".pdf")->"application/pdf";name.endsWith(".zip")->"application/zip";name.endsWith(".png")->"image/png";else->"application/json"}
    }catch(_:FileNotFoundException){null}
    override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor{
        val cols=projection?:arrayOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE);val cursor=MatrixCursor(cols)
        try{val f=resolve(uri);val values=Array<Any?>(cols.size){i->when(cols[i]){OpenableColumns.DISPLAY_NAME->f.name;OpenableColumns.SIZE->f.length();else->null}};cursor.addRow(values)}catch(_:FileNotFoundException){}
        return cursor
    }
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor{
        if(mode!="r")throw FileNotFoundException()
        return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun insert(uri:Uri,values:ContentValues?):Uri?=throw UnsupportedOperationException()
    override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
    override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
}
