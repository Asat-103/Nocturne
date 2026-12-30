package com.nocturne.towns.transport;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.math.BigInteger;
import java.net.Socket;
import java.security.*;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.util.Date;
import java.util.UUID;
import javax.net.ssl.*;
import javax.security.auth.x500.X500Principal;

/** Short-lived AndroidKeyStore P-256 server identity for one physically shared
 * game. Use only the pinned cert's key with standard JSSE TLS; delete on close. */
public final class AndroidNearbyTlsIdentity implements NearbyLink.TlsIdentity {
 private static boolean sweptOrphans;
 private final String alias;private final KeyStore store;private final SSLContext context;private final byte[] pin;private boolean closed;
 private AndroidNearbyTlsIdentity(String alias,KeyStore store,SSLContext context,byte[] pin){this.alias=alias;this.store=store;this.context=context;this.pin=pin;}
 public static synchronized AndroidNearbyTlsIdentity create()throws Exception{
  String alias="nocturne-nearby-"+UUID.randomUUID();KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);if(!sweptOrphans){java.util.Enumeration<String> names=ks.aliases();java.util.ArrayList<String> old=new java.util.ArrayList<>();while(names.hasMoreElements()){String name=names.nextElement();if(name.startsWith("nocturne-nearby-"))old.add(name);}for(String name:old)ks.deleteEntry(name);sweptOrphans=true;}SecureRandom random=new SecureRandom();long now=System.currentTimeMillis();
  try{
   KeyPairGenerator generator=KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC,"AndroidKeyStore");
   generator.initialize(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
    .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
    .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
    .setUserAuthenticationRequired(false)
    .setCertificateSubject(new X500Principal("CN=Nocturne Nearby Game"))
    .setCertificateSerialNumber(new BigInteger(64,random).add(BigInteger.ONE))
    .setCertificateNotBefore(new Date(now-5*60_000L))
    .setCertificateNotAfter(new Date(now+24*60*60_000L)).build());
   generator.generateKeyPair();
   PrivateKey key=(PrivateKey)ks.getKey(alias,null);X509Certificate cert=(X509Certificate)ks.getCertificate(alias);if(key==null||cert==null)throw new GeneralSecurityException("Local TLS identity unavailable");cert.verify(cert.getPublicKey());
   X509ExtendedKeyManager manager=new X509ExtendedKeyManager(){
    private boolean ec(String type){return type!=null&&("EC".equalsIgnoreCase(type)||type.toUpperCase(java.util.Locale.ROOT).startsWith("EC_"));}
    public String[] getClientAliases(String type,Principal[] issuers){return null;}
    public String chooseClientAlias(String[] types,Principal[] issuers,Socket socket){return null;}
    public String chooseEngineClientAlias(String[] types,Principal[] issuers,SSLEngine engine){return null;}
    public String[] getServerAliases(String type,Principal[] issuers){return ec(type)?new String[]{alias}:null;}
    public String chooseServerAlias(String type,Principal[] issuers,Socket socket){return ec(type)?alias:null;}
    public String chooseEngineServerAlias(String type,Principal[] issuers,SSLEngine engine){return ec(type)?alias:null;}
    public X509Certificate[] getCertificateChain(String requested){return alias.equals(requested)?new X509Certificate[]{cert}:null;}
    public PrivateKey getPrivateKey(String requested){return alias.equals(requested)?key:null;}
   };
   SSLContext tls=SSLContext.getInstance("TLS");tls.init(new KeyManager[]{manager},null,random);
   return new AndroidNearbyTlsIdentity(alias,ks,tls,NearbyLink.pinCertificate(cert));
  }catch(Exception e){try{ks.deleteEntry(alias);}catch(Exception ignored){}throw e;}
 }
 @Override public SSLContext context(){return context;}
 @Override public byte[] pin(){return pin.clone();}
 @Override public synchronized void close(){if(closed)return;closed=true;try{store.deleteEntry(alias);}catch(Exception ignored){}}
}
