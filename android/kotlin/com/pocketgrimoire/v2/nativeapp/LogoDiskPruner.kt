package com.pocketgrimoire.v2.nativeapp

import java.io.File

/** Cache eviction uses a fixed metadata snapshot. Reading timestamps during sorting
 * is unsafe because cache hits can touch a file concurrently. */
internal object LogoDiskPruner {
    private data class Entry(val file:File,val touched:Long,val bytes:Long)
    @JvmStatic fun prune(dir:File,keep:File,limit:Long) {
        val files=dir.listFiles{_,name->name.endsWith(".png")}?:return
        val ordered=files.asSequence().filter{it.isFile}
            .map{Entry(it,it.lastModified(),it.length())}
            .sortedWith(compareBy<Entry>{it.touched}.thenBy{it.file.name}).toList()
        var used=ordered.sumOf{it.bytes}
        for(entry in ordered){
            if(used<=limit)break
            if(entry.file!=keep&&entry.file.delete())used-=entry.bytes
        }
    }
}
