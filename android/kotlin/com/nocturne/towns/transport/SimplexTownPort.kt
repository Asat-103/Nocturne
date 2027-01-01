package com.nocturne.towns.transport

import android.content.Context
import com.nocturne.towns.TownNetworkPort
import com.nocturne.towns.TownNetworkPort.*
import java.util.concurrent.CompletableFuture
import java.util.function.Consumer

/** Social chat and completed public archives only. Identities/statuses come from core metadata. */
class SimplexTownPort(c:Context):TownNetworkPort {
    private val transport=SimplexTransport(c)
    private fun group(g:SimplexTransport.Group)=Group(g.id,g.name,g.ownMemberId,g.owner)
    private fun member(m:SimplexTransport.Member)=Member(m.groupId,m.localMemberId,m.memberId,m.contactId,m.name,m.role,m.status,m.status in listOf("creator","connected","complete"),m.role=="owner")
    private fun inbound(m:SimplexTransport.Inbound)=Inbound(m.localGroupId,m.memberId,m.localContactId,m.peerName,m.text,m.itemId,m.group,m.incoming,m.timestampMillis,m.deliveryState)
    override fun supportsLiveGames()=false
    override fun connect(displayName:String?,consent:Boolean):CompletableFuture<Void?> = transport.connect(displayName!!,consent).thenApply { null }
    override fun createTown(name:String?):CompletableFuture<Group> = transport.createTown(name!!).thenApply(::group)
    override fun createJoinInvite(id:Long):CompletableFuture<String> = transport.createJoinInvite(id)
    override fun joinInvite(link:String?):CompletableFuture<Void?> = transport.joinInvite(link!!).thenApply { null }
    override fun groups():CompletableFuture<List<Group>> = transport.groups().thenApply{it.map(::group)}
    override fun members(id:Long):CompletableFuture<List<Member>> = transport.members(id).thenApply{it.map(::member)}
    override fun history(id:Long):CompletableFuture<List<Inbound>> = transport.history(id).thenApply{it.map(::inbound)}
    override fun sendGroup(id:Long,text:String?):CompletableFuture<Void?> = transport.sendGroup(id,text!!).thenApply { null }
    override fun sendGroupTracked(id:Long,text:String?):CompletableFuture<Long> = transport.sendGroupTracked(id,text!!)
    override fun sendDirect(id:Long,text:String?):CompletableFuture<Void?> = transport.sendDirect(id,text!!).thenApply { null }
    override fun ensureDirect(gid:Long,member:String?):CompletableFuture<Void?> = transport.ensureDirect(gid,member!!).thenApply { null }
    override fun resume():CompletableFuture<Void?> = transport.resume().thenApply { null }
    override fun diagnostics():String=transport.diagnostics()
    override fun onStatus(cb:Consumer<Status>?){transport.onStatus{cb?.accept(Status(it.state,it.detail))}}
    override fun onMessage(cb:Consumer<Inbound>?){transport.onMessage{cb?.accept(inbound(it))}}
    override fun onGroupChanged(cb:Runnable?){transport.onGroupChanged(cb ?: Runnable {})}
    override fun close(){transport.close()}
}
