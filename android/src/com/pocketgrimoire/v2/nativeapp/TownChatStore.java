package com.pocketgrimoire.v2.nativeapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import com.nocturne.towns.TownClient;

/** Device-private chat presentation state. Never a role cache or remote delivery authority. */
final class TownChatStore {
    enum SendState { SENDING, ACCEPTED, FAILED, UNCERTAIN }
    record Outgoing(String localId,String text,long created,long baseline,long itemId,SendState state){}
    @FunctionalInterface interface KeyFactory {SecretKey get(Context context)throws Exception;}
    static KeyFactory keyFactory=TownChatStore::androidKey;
    private final SharedPreferences prefs;private final Context context;private SecretKey key;private boolean keyTried;
    private final Map<UUID,String> draftCache=new HashMap<>();private final Map<UUID,List<Outgoing>> outboxCache=new HashMap<>();
    private final Set<UUID> opened=new HashSet<>();
    TownChatStore(Context c){context=c.getApplicationContext();prefs=c.getSharedPreferences("towns-chat-ui-v1",Context.MODE_PRIVATE);}
    private SecretKey key(){if(!keyTried){keyTried=true;try{key=keyFactory.get(context);}catch(Exception ignored){}}return key;}
    private static SecretKey androidKey(Context ignored)throws Exception {String alias="NocturneTownsChatUiV1";KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);java.security.Key prior=store.getKey(alias,null);if(prior instanceof SecretKey k)return k;KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");generator.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).setKeySize(256).build());return generator.generateKey();}
    private String decrypt(String slot,String fallback){if(key()==null)return fallback;String saved=prefs.getString(slot,null);if(saved==null)return fallback;try{String[] parts=saved.split(":",3);if(parts.length!=3||!parts[0].equals("gcm1"))return fallback;Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,android.util.Base64.decode(parts[1],android.util.Base64.NO_WRAP)));cipher.updateAAD(slot.getBytes(StandardCharsets.UTF_8));byte[] data=cipher.doFinal(android.util.Base64.decode(parts[2],android.util.Base64.NO_WRAP));try{return new String(data,StandardCharsets.UTF_8);}finally{Arrays.fill(data,(byte)0);}}catch(Exception ignored){return fallback;}}
    private void encrypt(String slot,String value){if(key()==null)return;byte[] bytes=value.getBytes(StandardCharsets.UTF_8);try{Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key);cipher.updateAAD(slot.getBytes(StandardCharsets.UTF_8));byte[] ciphertext=cipher.doFinal(bytes);try{String packed="gcm1:"+android.util.Base64.encodeToString(cipher.getIV(),android.util.Base64.NO_WRAP)+":"+android.util.Base64.encodeToString(ciphertext,android.util.Base64.NO_WRAP);prefs.edit().putString(slot,packed).apply();}finally{Arrays.fill(ciphertext,(byte)0);}}catch(Exception ignored){}finally{Arrays.fill(bytes,(byte)0);}}
    boolean encryptedPersistenceAvailable(){return key()!=null;}
    String draft(UUID town){if(town==null)return "";return draftCache.computeIfAbsent(town,id->decrypt("draft."+id,""));}
    void draft(UUID town,String value){if(town==null)return;String text=value==null?"":value;if(text.length()>1000)text=text.substring(0,1000);draftCache.put(town,text);if(text.isEmpty())prefs.edit().remove("draft."+town).apply();else encrypt("draft."+town,text);}
    List<Outgoing> outgoing(UUID town){if(town==null)return new ArrayList<>();if(outboxCache.containsKey(town))return new ArrayList<>(outboxCache.get(town));List<Outgoing> all=new ArrayList<>();boolean first=opened.add(town),changed=false;try{JSONArray array=new JSONArray(decrypt("outbox."+town,"[]"));for(int i=0;i<Math.min(array.length(),80);i++){JSONObject o=array.optJSONObject(i);if(o==null)continue;String text=o.optString("text"),id=o.optString("id");if(text.isEmpty()||id.isEmpty())continue;SendState state=SendState.valueOf(o.optString("state","UNCERTAIN"));if(first&&state==SendState.SENDING){state=SendState.UNCERTAIN;changed=true;}all.add(new Outgoing(id,text,o.optLong("created"),o.optLong("baseline"),o.optLong("itemId"),state));}}catch(Exception ignored){}outboxCache.put(town,new ArrayList<>(all));if(changed)write(town,all);return all;}
    private void write(UUID town,List<Outgoing> list){JSONArray array=new JSONArray();for(Outgoing row:list){JSONObject o=new JSONObject();GrimoireData.put(o,"id",row.localId());GrimoireData.put(o,"text",row.text());GrimoireData.put(o,"created",row.created());GrimoireData.put(o,"baseline",row.baseline());GrimoireData.put(o,"itemId",row.itemId());GrimoireData.put(o,"state",row.state().name());array.put(o);}outboxCache.put(town,new ArrayList<>(list));if(list.isEmpty())prefs.edit().remove("outbox."+town).apply();else encrypt("outbox."+town,array.toString());}
    Outgoing begin(UUID town,String text,long baseline){List<Outgoing> rows=outgoing(town);if(rows.size()>=80)throw new IllegalStateException("Outbox full");Outgoing row=new Outgoing(UUID.randomUUID().toString(),text,System.currentTimeMillis(),baseline,0,SendState.SENDING);rows.add(row);write(town,rows);return row;}
    void update(UUID town,String id,SendState state,long item){List<Outgoing> rows=outgoing(town);for(int i=0;i<rows.size();i++){Outgoing old=rows.get(i);if(old.localId().equals(id)){rows.set(i,new Outgoing(id,old.text(),old.created(),old.baseline(),item,state));write(town,rows);return;}}}
    void remove(UUID town,String id){List<Outgoing> rows=outgoing(town);if(rows.removeIf(row->row.localId().equals(id)))write(town,rows);}
    /** Reconcile only an exact returned item ID. Unconfirmed sends remain visible for explicit retry. */
    List<Outgoing> reconcile(UUID town,List<TownClient.ChatLine> history){List<Outgoing> rows=outgoing(town);Set<Long> mine=new HashSet<>();for(TownClient.ChatLine item:history)if(item.mine())mine.add(item.itemId());if(rows.removeIf(row->row.itemId()>0&&mine.contains(row.itemId())))write(town,rows);Set<Long> matched=new HashSet<>();for(Outgoing row:rows)if(row.itemId()>0)matched.add(row.itemId());List<Outgoing> display=new ArrayList<>();for(Outgoing row:rows){boolean reflected=false;if(row.state()==SendState.SENDING){for(TownClient.ChatLine line:history)if(line.mine()&&line.itemId()>row.baseline()&&line.text().equals(row.text())&&matched.add(line.itemId())){reflected=true;break;}}if(!reflected)display.add(row);}return display;}
    long seen(UUID town,List<TownClient.ChatLine> history){String key="seen."+town;if(!prefs.contains(key)){long highest=maxIncoming(history);prefs.edit().putLong(key,highest).apply();return highest;}return prefs.getLong(key,0);}
    void markSeen(UUID town,List<TownClient.ChatLine> history){if(town==null)return;long old=seen(town,history),next=maxIncoming(history);if(next>old)prefs.edit().putLong("seen."+town,next).apply();}
    long maxIncoming(List<TownClient.ChatLine> history){long max=0;for(TownClient.ChatLine line:history)if(!line.mine())max=Math.max(max,line.itemId());return max;}
    long maxItem(List<TownClient.ChatLine> history){long max=0;for(TownClient.ChatLine line:history)max=Math.max(max,line.itemId());return max;}
    int unread(UUID town,List<TownClient.ChatLine> history){long cursor=seen(town,history);int count=0;for(TownClient.ChatLine line:history)if(!line.mine()&&line.itemId()>cursor)count++;return count;}
    UUID selection(UUID town){try{return UUID.fromString(prefs.getString("game."+town,""));}catch(RuntimeException ignored){return null;}}
    void selection(UUID town,UUID game){if(town==null)return;if(game==null)prefs.edit().remove("game."+town).apply();else prefs.edit().putString("game."+town,game.toString()).apply();}
}
