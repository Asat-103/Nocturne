package com.nocturne.towns.transport

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/** Preserve the exact AndroidKeyStore alias, encrypted preferences and on-disk recovery rules. */
internal object EncryptedKey {
    private const val ALIAS="NocturneTownsSimpleXDBKey"
    @JvmStatic @Throws(Exception::class) fun get(c:Context):String {
        val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        val p=c.getSharedPreferences("towns-transport-key",Context.MODE_PRIVATE)
        val saved=p.getString("ct",null);val iv=p.getString("iv",null)
        if(saved!=null&&iv!=null){
            val key=ks.getKey(ALIAS,null)?:throw IllegalStateException("DB key missing")
            val cp=Cipher.getInstance("AES/GCM/NoPadding")
            cp.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)))
            val bytes=cp.doFinal(Base64.decode(saved,Base64.NO_WRAP))
            return try{Base64.encodeToString(bytes,Base64.NO_WRAP)}finally{bytes.fill(0)}
        }
        if(saved!=null||iv!=null)throw IllegalStateException("DB key metadata incomplete")
        if(c.getFileStreamPath("towns_chat.db").exists()||c.getFileStreamPath("towns_agent.db").exists())throw IllegalStateException("Existing encrypted store has no key")
        val generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).setKeySize(256).build())
        val key=generator.generateKey()
        val bytes=ByteArray(32);SecureRandom().nextBytes(bytes)
        try{
            val cp=Cipher.getInstance("AES/GCM/NoPadding");cp.init(Cipher.ENCRYPT_MODE,key)
            if(!p.edit().putString("iv",Base64.encodeToString(cp.iv,Base64.NO_WRAP)).putString("ct",Base64.encodeToString(cp.doFinal(bytes),Base64.NO_WRAP)).commit())throw IllegalStateException("Key record not persisted")
            return Base64.encodeToString(bytes,Base64.NO_WRAP)
        }finally{bytes.fill(0)}
    }
}
