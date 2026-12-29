package com.nocturne.towns.transport;
import android.content.*;import android.security.keystore.*;import android.util.Base64;import java.security.*;import javax.crypto.*;import javax.crypto.spec.*;import java.util.Arrays;
final class EncryptedKey {
 private static final String ALIAS="NocturneTownsSimpleXDBKey";
 static String get(Context c)throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  SharedPreferences p=c.getSharedPreferences("towns-transport-key",Context.MODE_PRIVATE);
  String saved=p.getString("ct",null),iv=p.getString("iv",null);
  if(saved!=null&&iv!=null){
   Key k=ks.getKey(ALIAS,null);if(k==null)throw new IllegalStateException("DB key missing");
   Cipher cp=Cipher.getInstance("AES/GCM/NoPadding");cp.init(Cipher.DECRYPT_MODE,k,new GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)));
   byte[] b=cp.doFinal(Base64.decode(saved,Base64.NO_WRAP));try{return Base64.encodeToString(b,Base64.NO_WRAP);}finally{Arrays.fill(b,(byte)0);}
  }
  if(saved!=null||iv!=null)throw new IllegalStateException("DB key metadata incomplete");
  if(c.getFileStreamPath("towns_chat.db").exists()||c.getFileStreamPath("towns_agent.db").exists())throw new IllegalStateException("Existing encrypted store has no key");
  KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).setKeySize(256).build());SecretKey key=gen.generateKey();
  byte[] b=new byte[32];new SecureRandom().nextBytes(b);try{
    Cipher cp=Cipher.getInstance("AES/GCM/NoPadding");cp.init(Cipher.ENCRYPT_MODE,key);
    if(!p.edit().putString("iv",Base64.encodeToString(cp.getIV(),Base64.NO_WRAP)).putString("ct",Base64.encodeToString(cp.doFinal(b),Base64.NO_WRAP)).commit())throw new IllegalStateException("Key record not persisted");
    return Base64.encodeToString(b,Base64.NO_WRAP);
  }finally{Arrays.fill(b,(byte)0);}
 }
}
