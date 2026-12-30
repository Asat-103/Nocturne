package com.nocturne.towns;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.*;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import static com.nocturne.towns.TownProtocol.*;

/** Standard JCA RSA-OAEP, SHA-256/MGF1-SHA256. No new primitives or persistent recipient key.
 * SimpleX authenticates direct sender; this additional seal prevents a durable ciphertext
 * from becoming a retrievable role after the one-shot volatile recipient key disappears.
 */
public final class RoleSeal {
    private static final int RSA_BITS=2048, MAX_ROLE_BYTES=120;
    private RoleSeal(){}
    public record Context(UUID town,UUID game,UUID token,UUID request,AuthorityStamp stamp,String recipientMemberId){}
    public static final class Recipient implements AutoCloseable {
        private KeyPair key;private final long tapNanos,deadline;
        private Recipient(KeyPair key,long tap){this.key=key;tapNanos=tap;deadline=tap+7_000_000_000L;}
        public synchronized byte[] publicKey(){if(key==null||deadline-System.nanoTime()<=0){close();throw new IllegalStateException("Reveal window closed");}return key.getPublic().getEncoded().clone();}
        public synchronized long remainingMillis(){long left=deadline-System.nanoTime();if(key==null||left<=0){close();return 0;}return Math.min(7000L,(left+999_999)/1_000_000);}
        public synchronized EphemeralReveal open(byte[] ciphertext,Context context,ScriptRef script)throws Exception{
            if(key==null||remainingMillis()==0)throw new IllegalStateException("Reveal window closed");
            byte[] plain=null;
            try{
                if(ciphertext==null||ciphertext.length!=RSA_BITS/8)throw new GeneralSecurityException("Malformed sealed role");
                Cipher cipher=cipher(Cipher.DECRYPT_MODE,key.getPrivate(),context);plain=cipher.doFinal(ciphertext);
                try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(plain))){
                    if(in.readUnsignedByte()!=1)throw new IOException("Invalid sealed role format");
                    int n=in.readUnsignedByte();if(n<=0||n>MAX_ROLE_BYTES)throw new IOException("Invalid role identifier");
                    byte[] idBytes=new byte[n];in.readFully(idBytes);String id;
                    try{id=new String(idBytes,StandardCharsets.UTF_8);}finally{Arrays.fill(idBytes,(byte)0);}
                    int ordinal=in.readUnsignedByte();if(ordinal>=Team.values().length||in.read()!=-1)throw new IOException("Invalid sealed role");
                    String name=id;for(PublicCharacter c:script.roster())if(c.id().equals(id)){name=c.name();break;}
                    if(remainingMillis()==0)throw new IllegalStateException("Reveal window closed");
                    EphemeralReveal result=new EphemeralReveal(new RoleSpec(id,name,Team.values()[ordinal]));result.limitToLocalTap(tapNanos);
                    if(result.remainingMillis()==0){result.close();throw new IllegalStateException("Reveal window closed");}
                    return result;
                }
            }finally{if(plain!=null)Arrays.fill(plain,(byte)0);close();}
        }
        @Override public synchronized void close(){if(key!=null){try{key.getPrivate().destroy();}catch(Throwable ignored){}key=null;}}
        @Override public String toString(){return "Recipient[volatile]";}
    }
    private static Cipher cipher(int mode,Key key,Context context)throws GeneralSecurityException,IOException{
        Cipher c=Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
        c.init(mode,key,new OAEPParameterSpec("SHA-256","MGF1",MGF1ParameterSpec.SHA256,new PSource.PSpecified(label(context))));
        return c;
    }
    /** OAEP's standardized label is non-secret context binding, not an invented MAC/KDF. */
    private static byte[] label(Context x)throws IOException{
        if(x==null||x.stamp()==null||x.recipientMemberId()==null||x.recipientMemberId().length()>256)throw new IOException("Invalid sealed context");
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(buf)){
            TownCodec.str(out,"Nocturne sealed role v1");TownCodec.uuid(out,x.town());TownCodec.uuid(out,x.game());TownCodec.uuid(out,x.token());TownCodec.uuid(out,x.request());TownCodec.stamp(out,x.stamp());TownCodec.str(out,x.recipientMemberId());
        }
        return buf.toByteArray();
    }
    public static final class Prepared implements AutoCloseable {
        private KeyPair key;
        private Prepared(KeyPair key){this.key=key;}
        public synchronized Recipient activate(long tapNanos)throws GeneralSecurityException{
            long elapsed=System.nanoTime()-tapNanos;if(key==null||elapsed<0||elapsed>=7_000_000_000L){close();throw new GeneralSecurityException("Reveal deadline expired");}
            Recipient result=new Recipient(key,tapNanos);key=null;return result;
        }
        public synchronized void close(){if(key!=null){try{key.getPrivate().destroy();}catch(Throwable ignored){}key=null;}}
        @Override public String toString(){return "Prepared[volatile]";}
    }
    public static Prepared prepare()throws GeneralSecurityException{
        KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA");generator.initialize(new RSAKeyGenParameterSpec(RSA_BITS,RSAKeyGenParameterSpec.F4));return new Prepared(generator.generateKeyPair());
    }
    public static Recipient begin(long tapNanos)throws GeneralSecurityException{
        long elapsed=System.nanoTime()-tapNanos;if(elapsed<0||elapsed>=7_000_000_000L)throw new GeneralSecurityException("Reveal deadline expired");
        try(Prepared prepared=prepare()){return prepared.activate(tapNanos);}
    }
    public static PublicKey validateRecipient(byte[] encoded)throws GeneralSecurityException{
        if(encoded==null||encoded.length<200||encoded.length>600)throw new GeneralSecurityException("Invalid recipient key");
        PublicKey key=KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(encoded));
        if(!(key instanceof RSAPublicKey)||((RSAPublicKey)key).getModulus().bitLength()!=RSA_BITS||!((RSAPublicKey)key).getPublicExponent().equals(RSAKeyGenParameterSpec.F4))throw new GeneralSecurityException("Unsupported recipient key");
        return key;
    }
    public static boolean supportedRole(RoleSpec role){return role!=null&&role.id()!=null&&role.team()!=null&&role.id().matches("[A-Za-z0-9_.:-]{1,120}");}
    public static byte[] seal(PublicKey key,EphemeralReveal role,Context context)throws Exception{
        char[] chars=role.copyRoleId();byte[] id=null,plain=null;
        try{
            // Allowed compact identifiers are ASCII. No role name/team travels as plaintext chat.
            if(chars.length<1||chars.length>MAX_ROLE_BYTES)throw new IOException("Role id too long");
            id=new byte[chars.length];for(int k=0;k<chars.length;k++){char c=chars[k];if(!((c>='a'&&c<='z')||(c>='A'&&c<='Z')||(c>='0'&&c<='9')||c=='_'||c=='.'||c==':'||c=='-'))throw new IOException("Unsupported role identifier");id[k]=(byte)c;}
            plain=new byte[id.length+3];plain[0]=1;plain[1]=(byte)id.length;System.arraycopy(id,0,plain,2,id.length);plain[plain.length-1]=(byte)role.team().ordinal();
            return cipher(Cipher.ENCRYPT_MODE,key,context).doFinal(plain);
        }finally{Arrays.fill(chars,'\0');if(id!=null)Arrays.fill(id,(byte)0);if(plain!=null)Arrays.fill(plain,(byte)0);role.close();}
    }
    /** Device-local provider self-test; failure must disable remote digital role issuance. */
    public static boolean providerAvailable(){
        // This is a startup capability probe using synthetic data, not a player's tap.
        // Key generation or process scheduling during startup must not permanently disable
        // digital draws. Every real Recipient still has its unchanged 7-second tap deadline.
        byte[] encrypted=null,plain=null;
        try(Prepared prepared=prepare()){
            UUID id=UUID.randomUUID();Context c=new Context(id,id,id,id,new AuthorityStamp(id,1,id),"fixture");
            KeyPair pair=prepared.key;
            encrypted=seal(validateRecipient(pair.getPublic().getEncoded()),new EphemeralReveal(new RoleSpec("test","Test",Team.TOWNSFOLK)),c);
            plain=cipher(Cipher.DECRYPT_MODE,pair.getPrivate(),c).doFinal(encrypted);
            return Arrays.equals(plain,new byte[]{1,4,'t','e','s','t',(byte)Team.TOWNSFOLK.ordinal()});
        }catch(Exception failure){return false;}finally{if(plain!=null)Arrays.fill(plain,(byte)0);if(encrypted!=null)Arrays.fill(encrypted,(byte)0);}
    }
}
