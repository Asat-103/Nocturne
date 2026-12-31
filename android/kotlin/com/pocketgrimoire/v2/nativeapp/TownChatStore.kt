package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.nocturne.towns.TownClient
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

/** Device-private chat presentation state. Never a role cache or remote delivery authority. */
class TownChatStore(c:Context) {
    enum class SendState { SENDING, ACCEPTED, FAILED, UNCERTAIN }
    data class Outgoing(private val localId:String, private val text:String, private val created:Long,
        private val baseline:Long, private val itemId:Long, private val state:SendState) {
        fun localId()=localId; fun text()=text; fun created()=created
        fun baseline()=baseline; fun itemId()=itemId; fun state()=state
    }
    fun interface KeyFactory { @Throws(Exception::class) fun get(context:Context):SecretKey? }
    companion object {
        @JvmField var keyFactory=KeyFactory { androidKey(it) }
        private fun androidKey(@Suppress("UNUSED_PARAMETER") context:Context):SecretKey {
            val alias="NocturneTownsChatUiV1"
            val store=KeyStore.getInstance("AndroidKeyStore");store.load(null)
            val prior=store.getKey(alias,null);if(prior is SecretKey)return prior
            val generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
            generator.init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).setKeySize(256).build())
            return generator.generateKey()
        }
    }
    private val context=c.applicationContext
    private val prefs=c.getSharedPreferences("towns-chat-ui-v1",Context.MODE_PRIVATE)
    private var key:SecretKey?=null
    private var keyTried=false
    private val draftCache=HashMap<UUID,String>()
    private val outboxCache=HashMap<UUID,List<Outgoing>>()
    private val opened=HashSet<UUID>()
    private fun key():SecretKey? {
        if(!keyTried){keyTried=true;try{key=keyFactory.get(context)}catch(_:Exception){}}
        return key
    }
    private fun decrypt(slot:String,fallback:String):String {
        val activeKey=key()?:return fallback
        val saved=prefs.getString(slot,null)?:return fallback
        return try {
            val parts=saved.split(':',limit=3)
            if(parts.size!=3||parts[0]!="gcm1")return fallback
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE,activeKey,GCMParameterSpec(128,Base64.decode(parts[1],Base64.NO_WRAP)))
            cipher.updateAAD(slot.toByteArray(Charsets.UTF_8))
            val data=cipher.doFinal(Base64.decode(parts[2],Base64.NO_WRAP))
            try{String(data,Charsets.UTF_8)}finally{data.fill(0)}
        }catch(_:Exception){fallback}
    }
    private fun encrypt(slot:String,value:String) {
        val activeKey=key()?:return
        val bytes=value.toByteArray(Charsets.UTF_8)
        try{
            val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,activeKey)
            cipher.updateAAD(slot.toByteArray(Charsets.UTF_8))
            val ciphertext=cipher.doFinal(bytes)
            try{
                val packed="gcm1:"+Base64.encodeToString(cipher.iv,Base64.NO_WRAP)+":"+Base64.encodeToString(ciphertext,Base64.NO_WRAP)
                prefs.edit().putString(slot,packed).apply()
            }finally{ciphertext.fill(0)}
        }catch(_:Exception){}finally{bytes.fill(0)}
    }
    fun encryptedPersistenceAvailable()=key()!=null
    fun draft(town:UUID?):String=if(town==null)"" else draftCache.getOrPut(town){decrypt("draft.$town","")}
    fun draft(town:UUID?,value:String?) {
        if(town==null)return
        val text=value.orEmpty().take(1000); draftCache[town]=text
        if(text.isEmpty())prefs.edit().remove("draft.$town").apply() else encrypt("draft.$town",text)
    }
    fun outgoing(town:UUID?):MutableList<Outgoing> {
        if(town==null)return ArrayList()
        outboxCache[town]?.let{return ArrayList(it)}
        val all=ArrayList<Outgoing>();val first=opened.add(town);var changed=false
        try{
            val array=JSONArray(decrypt("outbox.$town","[]"))
            for(i in 0 until minOf(array.length(),80)){
                val o=array.optJSONObject(i)?:continue
                val text=o.optString("text");val id=o.optString("id")
                if(text.isEmpty()||id.isEmpty())continue
                var state=SendState.valueOf(o.optString("state","UNCERTAIN"))
                if(first&&state==SendState.SENDING){state=SendState.UNCERTAIN;changed=true}
                all.add(Outgoing(id,text,o.optLong("created"),o.optLong("baseline"),o.optLong("itemId"),state))
            }
        }catch(_:Exception){}
        outboxCache[town]=ArrayList(all);if(changed)write(town,all);return all
    }
    private fun write(town:UUID?,list:List<Outgoing>) {
        val array=JSONArray()
        for(row in list){
            val o=JSONObject()
            GrimoireData.put(o,"id",row.localId());GrimoireData.put(o,"text",row.text());GrimoireData.put(o,"created",row.created())
            GrimoireData.put(o,"baseline",row.baseline());GrimoireData.put(o,"itemId",row.itemId());GrimoireData.put(o,"state",row.state().name)
            array.put(o)
        }
        if(town!=null)outboxCache[town]=ArrayList(list)
        if(list.isEmpty())prefs.edit().remove("outbox.$town").apply() else encrypt("outbox.$town",array.toString())
    }
    fun begin(town:UUID?,text:String,baseline:Long):Outgoing {
        val rows=outgoing(town);check(rows.size<80){"Outbox full"}
        val row=Outgoing(UUID.randomUUID().toString(),text,System.currentTimeMillis(),baseline,0,SendState.SENDING)
        rows.add(row);write(town,rows);return row
    }
    fun update(town:UUID?,id:String,state:SendState,item:Long) {
        val rows=outgoing(town)
        for(i in rows.indices){val old=rows[i];if(old.localId()==id){rows[i]=Outgoing(id,old.text(),old.created(),old.baseline(),item,state);write(town,rows);return}}
    }
    fun remove(town:UUID?,id:String){val rows=outgoing(town);if(rows.removeAll{it.localId()==id})write(town,rows)}
    /** Reconcile only an exact returned item ID. Unconfirmed sends remain visible for explicit retry. */
    fun reconcile(town:UUID?,history:List<TownClient.ChatLine>):List<Outgoing> {
        val rows=outgoing(town);val mine=history.filter{it.mine()}.mapTo(HashSet()){it.itemId()}
        if(rows.removeAll{it.itemId()>0&&it.itemId() in mine})write(town,rows)
        val matched=rows.filter{it.itemId()>0}.mapTo(HashSet()){it.itemId()}
        return rows.filter{row->row.state()!=SendState.SENDING||!history.any{line->line.mine()&&line.itemId()>row.baseline()&&line.text()==row.text()&&matched.add(line.itemId())}}
    }
    fun seen(town:UUID?,history:List<TownClient.ChatLine>):Long {
        val key="seen.$town"
        if(!prefs.contains(key)){val highest=maxIncoming(history);prefs.edit().putLong(key,highest).apply();return highest}
        return prefs.getLong(key,0)
    }
    fun markSeen(town:UUID?,history:List<TownClient.ChatLine>){if(town==null)return;val old=seen(town,history);val next=maxIncoming(history);if(next>old)prefs.edit().putLong("seen.$town",next).apply()}
    fun maxIncoming(history:List<TownClient.ChatLine>)=history.filterNot{it.mine()}.fold(0L){m,line->maxOf(m,line.itemId())}
    fun maxItem(history:List<TownClient.ChatLine>)=history.fold(0L){m,line->maxOf(m,line.itemId())}
    fun unread(town:UUID?,history:List<TownClient.ChatLine>):Int{val cursor=seen(town,history);return history.count{!it.mine()&&it.itemId()>cursor}}
    fun selection(town:UUID?):UUID?=try{UUID.fromString(prefs.getString("game.$town",""))}catch(_:RuntimeException){null}
    fun selection(town:UUID?,game:UUID?){if(town==null)return;if(game==null)prefs.edit().remove("game.$town").apply() else prefs.edit().putString("game.$town",game.toString()).apply()}
}
