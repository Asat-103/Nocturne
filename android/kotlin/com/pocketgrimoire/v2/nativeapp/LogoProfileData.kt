package com.pocketgrimoire.v2.nativeapp

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.util.Base64
import java.util.zip.GZIPInputStream

/** Bounded decode of the exact derived logo silhouette data. No Android dependency,
 * mutable random state, image rasterization or second Base64 decode at startup. */
internal object LogoProfileData {
    private fun unpack(encoded:String,expected:Int):DataInputStream{
        require(expected in 4..100000)
        val result=ByteArray(expected)
        GZIPInputStream(ByteArrayInputStream(Base64.getDecoder().decode(encoded))).use { gzip ->
            var offset=0
            while(offset<expected){
                val n=gzip.read(result,offset,expected-offset)
                if(n<0)throw EOFException("Incomplete logo profile")
                offset+=n
            }
            check(gzip.read()==-1) { "Unexpected logo profile trailing bytes" }
        }
        return DataInputStream(ByteArrayInputStream(result))
    }
    fun rows(encoded:String,size:Int,expectedRows:Int,limit:Int):Array<ByteArray> = unpack(encoded,size).use { source ->
        check(source.readInt()==expectedRows)
        Array(expectedRows){
            val n=source.readInt()
            check(n in 1..limit)
            ByteArray(n).also(source::readFully)
        }.also{check(source.read()==-1)}
    }
    fun integers(encoded:String,size:Int,expectedRows:Int,columns:Int):Array<IntArray> = unpack(encoded,size).use { source ->
        check(source.readInt()==expectedRows)
        Array(expectedRows){check(source.readInt()==columns);IntArray(columns){source.readInt()}}.also{check(source.read()==-1)}
    }
}
internal object SkullHorizontalGlyphs {
    const val STEP=8
    @JvmField val ROWS=LogoProfileData.rows(LogoProfilePayload.HORIZONTAL,LogoProfilePayload.HORIZONTAL_SIZE,93,4096)
}
internal object SkullArtProfiles {
    const val GRID=32
    @JvmField val ROWS=LogoProfileData.rows(LogoProfilePayload.MASKS,LogoProfilePayload.MASKS_SIZE,12,2048).also {rows->check(rows.all{it.size==2048})}
}
internal object SkullGlyphProfiles {
    const val BINS=24
    @JvmField val DATA=LogoProfileData.integers(LogoProfilePayload.VERTICAL,LogoProfilePayload.VERTICAL_SIZE,95,49)
}
internal object SkullLayoutData {
    const val GRID=24
    const val EM=1100
    @JvmField val TRIM=LogoProfileData.integers(LogoProfilePayload.TRIM,LogoProfilePayload.TRIM_SIZE,12,4)
    @JvmField val PROTECTED=LogoProfileData.integers(LogoProfilePayload.PROTECTED,LogoProfilePayload.PROTECTED_SIZE,12,24)
    @JvmField val DECOR=LogoProfileData.integers(LogoProfilePayload.DECOR,LogoProfilePayload.DECOR_SIZE,12,24)
    @JvmField val GLYPHS=LogoProfileData.integers(LogoProfilePayload.GLYPHS,LogoProfilePayload.GLYPHS_SIZE,95,6)
}
