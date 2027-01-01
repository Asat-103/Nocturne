package com.nocturne.towns.transport

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.net.Socket
import java.security.*
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.net.ssl.*
import javax.security.auth.x500.X500Principal

/** One short-lived AndroidKeyStore P-256 identity; standard TLS with an exact certificate pin. */
class AndroidNearbyTlsIdentity private constructor(private val alias:String,private val store:KeyStore,private val context:SSLContext,private val pin:ByteArray):NearbyLink.TlsIdentity {
    private var closed=false
    override fun context()=context
    override fun pin()=pin.clone()
    @Synchronized override fun close(){if(closed)return;closed=true;try{store.deleteEntry(alias)}catch(_:Exception){}}
    companion object {
        private var sweptOrphans=false
        @JvmStatic @Synchronized @Throws(Exception::class) fun create():AndroidNearbyTlsIdentity {
            val alias="nocturne-nearby-"+UUID.randomUUID();val ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null)
            if(!sweptOrphans){val old=ks.aliases().toList().filter{it.startsWith("nocturne-nearby-")};for(name in old)ks.deleteEntry(name);sweptOrphans=true}
            val random=SecureRandom();val now=System.currentTimeMillis()
            try{
                val generator=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC,"AndroidKeyStore")
                generator.initialize(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
                    .setUserAuthenticationRequired(false).setCertificateSubject(X500Principal("CN=Nocturne Nearby Game"))
                    .setCertificateSerialNumber(BigInteger(64,random).add(BigInteger.ONE))
                    .setCertificateNotBefore(Date(now-5*60_000L)).setCertificateNotAfter(Date(now+24*60*60_000L)).build())
                generator.generateKeyPair()
                val key=ks.getKey(alias,null) as PrivateKey?;val cert=ks.getCertificate(alias) as X509Certificate?
                if(key==null||cert==null)throw GeneralSecurityException("Local TLS identity unavailable")
                cert.verify(cert.publicKey)
                val manager=object:X509ExtendedKeyManager(){
                    private fun ec(type:String?)=type!=null&&(type.equals("EC",true)||type.uppercase(Locale.ROOT).startsWith("EC_"))
                    override fun getClientAliases(type:String?,issuers:Array<out Principal>?) : Array<String>? = null
                    override fun chooseClientAlias(types:Array<out String>?,issuers:Array<out Principal>?,socket:Socket?):String?=null
                    override fun chooseEngineClientAlias(types:Array<out String>?,issuers:Array<out Principal>?,engine:SSLEngine?):String?=null
                    override fun getServerAliases(type:String?,issuers:Array<out Principal>?):Array<String>?=if(ec(type))arrayOf(alias)else null
                    override fun chooseServerAlias(type:String?,issuers:Array<out Principal>?,socket:Socket?):String?=if(ec(type))alias else null
                    override fun chooseEngineServerAlias(type:String?,issuers:Array<out Principal>?,engine:SSLEngine?):String?=if(ec(type))alias else null
                    override fun getCertificateChain(requested:String?):Array<X509Certificate>?=if(alias==requested)arrayOf(cert)else null
                    override fun getPrivateKey(requested:String?):PrivateKey?=if(alias==requested)key else null
                }
                val tls=SSLContext.getInstance("TLS");tls.init(arrayOf<KeyManager>(manager),null,random)
                return AndroidNearbyTlsIdentity(alias,ks,tls,NearbyLink.pinCertificate(cert))
            }catch(e:Exception){try{ks.deleteEntry(alias)}catch(_:Exception){};throw e}
        }
    }
}
