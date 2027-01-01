package com.nocturne.towns

import com.nocturne.towns.TownProtocol.*
import java.io.*
import java.security.*
import java.security.interfaces.RSAPublicKey
import java.security.spec.*
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource

/** Standard JCA RSA-OAEP SHA-256/MGF1-SHA256. One-shot recipient keys never persist. */
object RoleSeal {
    private const val RSA_BITS=2048
    private const val MAX_ROLE_BYTES=120
    private const val REVEAL_NANOS=7_000_000_000L
    @JvmRecord data class Context(val town:UUID?,val game:UUID?,val token:UUID?,val request:UUID?,val stamp:AuthorityStamp?,val recipientMemberId:String?)

    class Recipient internal constructor(private var key:KeyPair?,private val tapNanos:Long):AutoCloseable {
        private val deadline=tapNanos+REVEAL_NANOS
        @Synchronized fun publicKey():ByteArray {
            val pair=key
            if(pair==null||deadline-System.nanoTime()<=0){close();throw IllegalStateException("Reveal window closed")}
            return pair.public.encoded.clone()
        }
        @Synchronized fun remainingMillis():Long {
            val left=deadline-System.nanoTime()
            if(key==null||left<=0){close();return 0}
            return minOf(7000L,(left+999_999)/1_000_000)
        }
        @Synchronized @Throws(Exception::class) fun open(ciphertext:ByteArray?,context:Context?,script:ScriptRef):EphemeralReveal {
            val pair=key
            if(pair==null||remainingMillis()==0L)throw IllegalStateException("Reveal window closed")
            var plain:ByteArray?=null
            try {
                if(ciphertext==null||ciphertext.size!=RSA_BITS/8)throw GeneralSecurityException("Malformed sealed role")
                plain=cipher(Cipher.DECRYPT_MODE,pair.private,context).doFinal(ciphertext)
                return DataInputStream(ByteArrayInputStream(plain)).use{input->
                    if(input.readUnsignedByte()!=1)throw IOException("Invalid sealed role format")
                    val n=input.readUnsignedByte();if(n !in 1..MAX_ROLE_BYTES)throw IOException("Invalid role identifier")
                    val idBytes=ByteArray(n);input.readFully(idBytes)
                    val id=try{String(idBytes,Charsets.UTF_8)}finally{idBytes.fill(0)}
                    val ordinal=input.readUnsignedByte()
                    if(ordinal>=Team.values().size||input.read()!=-1)throw IOException("Invalid sealed role")
                    val name=script.roster().firstOrNull{it.id()==id}?.name()?:id
                    if(remainingMillis()==0L)throw IllegalStateException("Reveal window closed")
                    EphemeralReveal(RoleSpec(id,name,Team.values()[ordinal])).also{result->
                        result.limitToLocalTap(tapNanos)
                        if(result.remainingMillis()==0L){result.close();throw IllegalStateException("Reveal window closed")}
                    }
                }
            }finally{plain?.fill(0);close()}
        }
        @Synchronized override fun close(){key?.let{try{it.private.destroy()}catch(_:Throwable){}};key=null}
        override fun toString()="Recipient[volatile]"
    }
    private fun cipher(mode:Int,key:Key,context:Context?):Cipher=Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding").apply{
        init(mode,key,OAEPParameterSpec("SHA-256","MGF1",MGF1ParameterSpec.SHA256,PSource.PSpecified(label(context))))
    }
    /** OAEP standardized label binds all recipient and authority context. */
    private fun label(x:Context?):ByteArray {
        if(x==null||x.stamp==null||x.recipientMemberId==null||x.recipientMemberId.length>256)throw IOException("Invalid sealed context")
        val buf=ByteArrayOutputStream()
        DataOutputStream(buf).use{out->
            TownCodec.str(out,"Nocturne sealed role v1");TownCodec.uuid(out,x.town);TownCodec.uuid(out,x.game)
            TownCodec.uuid(out,x.token);TownCodec.uuid(out,x.request);TownCodec.stamp(out,x.stamp);TownCodec.str(out,x.recipientMemberId)
        }
        return buf.toByteArray()
    }
    class Prepared internal constructor(private var key:KeyPair?):AutoCloseable {
        @Synchronized @Throws(GeneralSecurityException::class) fun activate(tapNanos:Long):Recipient {
            val elapsed=System.nanoTime()-tapNanos;val pair=key
            if(pair==null||elapsed<0||elapsed>=REVEAL_NANOS){close();throw GeneralSecurityException("Reveal deadline expired")}
            return Recipient(pair,tapNanos).also{key=null}
        }
        @Synchronized override fun close(){key?.let{try{it.private.destroy()}catch(_:Throwable){}};key=null}
        override fun toString()="Prepared[volatile]"
        /** Synthetic capability probe only. Private key never escapes this owner. */
        @Synchronized internal fun probe():Boolean {
            val pair=key?:return false
            val id=UUID.randomUUID();val c=Context(id,id,id,id,AuthorityStamp(id,1,id),"fixture")
            var encrypted:ByteArray?=null;var plain:ByteArray?=null
            try{
                encrypted=seal(validateRecipient(pair.public.encoded),EphemeralReveal(RoleSpec("test","Test",Team.TOWNSFOLK)),c)
                plain=cipher(Cipher.DECRYPT_MODE,pair.private,c).doFinal(encrypted)
                return plain.contentEquals(byteArrayOf(1,4,'t'.code.toByte(),'e'.code.toByte(),'s'.code.toByte(),'t'.code.toByte(),Team.TOWNSFOLK.ordinal.toByte()))
            }finally{plain?.fill(0);encrypted?.fill(0)}
        }
    }
    @JvmStatic @Throws(GeneralSecurityException::class) fun prepare():Prepared {
        val generator=KeyPairGenerator.getInstance("RSA");generator.initialize(RSAKeyGenParameterSpec(RSA_BITS,RSAKeyGenParameterSpec.F4))
        return Prepared(generator.generateKeyPair())
    }
    @JvmStatic @Throws(GeneralSecurityException::class) fun begin(tapNanos:Long):Recipient {
        val elapsed=System.nanoTime()-tapNanos
        if(elapsed<0||elapsed>=REVEAL_NANOS)throw GeneralSecurityException("Reveal deadline expired")
        return prepare().use{it.activate(tapNanos)}
    }
    @JvmStatic @Throws(GeneralSecurityException::class) fun validateRecipient(encoded:ByteArray?):PublicKey {
        if(encoded==null||encoded.size !in 200..600)throw GeneralSecurityException("Invalid recipient key")
        val key=KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(encoded))
        if(key !is RSAPublicKey||key.modulus.bitLength()!=RSA_BITS||key.publicExponent!=RSAKeyGenParameterSpec.F4)throw GeneralSecurityException("Unsupported recipient key")
        return key
    }
    private val identifier=Regex("[A-Za-z0-9_.:-]{1,120}")
    @JvmStatic fun supportedRole(role:RoleSpec?):Boolean=role!=null&&role.id()!=null&&role.team()!=null&&identifier.matches(role.id()!!)
    @JvmStatic @Throws(Exception::class) fun seal(key:PublicKey,role:EphemeralReveal,context:Context?):ByteArray {
        val chars=role.copyRoleId();var id:ByteArray?=null;var plain:ByteArray?=null
        try{
            if(chars.size !in 1..MAX_ROLE_BYTES)throw IOException("Role id too long")
            id=ByteArray(chars.size)
            for(k in chars.indices){val c=chars[k];if(!(c in 'a'..'z'||c in 'A'..'Z'||c in '0'..'9'||c=='_'||c=='.'||c==':'||c=='-'))throw IOException("Unsupported role identifier");id[k]=c.code.toByte()}
            plain=ByteArray(id.size+3);plain[0]=1;plain[1]=id.size.toByte();id.copyInto(plain,2);plain[plain.lastIndex]=role.team().ordinal.toByte()
            return cipher(Cipher.ENCRYPT_MODE,key,context).doFinal(plain)
        }finally{chars.fill('\u0000');id?.fill(0);plain?.fill(0);role.close()}
    }
    @JvmStatic fun providerAvailable():Boolean=try{prepare().use{it.probe()}}catch(_:Exception){false}
}
