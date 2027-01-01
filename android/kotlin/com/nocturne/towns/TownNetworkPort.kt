package com.nocturne.towns

import java.util.concurrent.CompletableFuture
import java.util.function.Consumer

/** Authenticated transport boundary; IDs and statuses originate from trusted core metadata. */
interface TownNetworkPort : AutoCloseable {
    data class Group(private val id:Long, private val name:String, private val ownMemberId:String, private val owner:Boolean) { fun id()=id; fun name()=name; fun ownMemberId()=ownMemberId; fun owner()=owner }
    data class Member(private val groupId:Long, private val localMemberId:Long, private val memberId:String, private val contactId:Long, private val name:String, private val role:String, private val status:String, private val active:Boolean, private val owner:Boolean) { fun groupId()=groupId; fun localMemberId()=localMemberId; fun memberId()=memberId; fun contactId()=contactId; fun name()=name; fun role()=role; fun status()=status; fun active()=active; fun owner()=owner }
    data class Inbound(private val localGroupId:Long, private val memberId:String, private val localContactId:Long, private val peerName:String, private val text:String, private val itemId:Long, private val group:Boolean, private val incoming:Boolean, private val timestampMillis:Long, private val deliveryState:String) {
        constructor(localGroupId:Long,memberId:String,localContactId:Long,peerName:String,text:String,itemId:Long,group:Boolean,incoming:Boolean):this(localGroupId,memberId,localContactId,peerName,text,itemId,group,incoming,0L,if(incoming) "received" else "sent")
        fun localGroupId()=localGroupId; fun memberId()=memberId; fun localContactId()=localContactId; fun peerName()=peerName; fun text()=text; fun itemId()=itemId; fun group()=group; fun incoming()=incoming; fun timestampMillis()=timestampMillis; fun deliveryState()=deliveryState
    }
    data class Status(private val state:String, private val detail:String) { fun state()=state; fun detail()=detail }
    fun supportsLiveGames() = true
    fun supportsSocialChat() = true
    fun connect(displayName:String?, explicitRelayConsent:Boolean): CompletableFuture<Void?>
    fun createTown(displayName:String?): CompletableFuture<Group>
    fun createJoinInvite(groupId:Long): CompletableFuture<String>
    fun joinInvite(link:String?): CompletableFuture<Void?>
    fun groups(): CompletableFuture<List<Group>>
    fun members(groupId:Long): CompletableFuture<List<Member>>
    fun history(groupId:Long): CompletableFuture<List<Inbound>>
    fun sendGroup(groupId:Long,text:String?): CompletableFuture<Void?>
    fun sendGroupTracked(groupId:Long,text:String?): CompletableFuture<Long> = sendGroup(groupId,text).thenApply { -1L }
    fun sendDirect(contactId:Long,text:String?): CompletableFuture<Void?>
    fun ensureDirect(groupId:Long,memberId:String?): CompletableFuture<Void?> = members(groupId).thenCompose { ms -> if(ms.any{it.memberId()==memberId && it.active() && it.contactId()>0}) CompletableFuture.completedFuture(null) else failed(IllegalStateException("Private connection is not ready")) }
    fun resume(): CompletableFuture<Void?> = CompletableFuture.completedFuture(null)
    fun diagnostics() = "Transport details unavailable"
    fun onStatus(callback:Consumer<Status>?)
    fun onMessage(callback:Consumer<Inbound>?)
    fun onGroupChanged(callback:Runnable?)
    override fun close()
    companion object { @JvmStatic fun <T> failed(e:Throwable): CompletableFuture<T> = CompletableFuture<T>().apply { completeExceptionally(e) } }
}
