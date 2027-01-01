package com.nocturne.towns

import com.nocturne.towns.TownProtocol.*
import java.util.UUID

/** Simulation only: random local handles, never a network authentication claim. */
class InMemoryAuth:AuthVerifier {
    class Device internal constructor(internal val peer:Peer){fun peerId():UUID=peer.id();override fun toString()="Device[simulation]"}
    private val devices=HashMap<UUID,Device>()
    private val sessions=HashMap<UUID,Peer>()
    @Synchronized fun newDevice(displayName:String?):Device{
        val name=displayName.orEmpty().trim{it<=' '}
        if(name.isEmpty()||name.length>60)throw Failure(Code.INVALID_INPUT)
        val device=Device(Peer(UUID.randomUUID(),name));devices[device.peerId()]=device;return device
    }
    @Synchronized fun connect(device:Device?):Session{
        if(device==null||devices[device.peerId()]!==device)throw Failure(Code.NOT_AUTHENTICATED)
        return Session(UUID.randomUUID()).also{sessions[it.handle()!!]=device.peer}
    }
    @Synchronized fun disconnect(session:Session?){if(session!=null)sessions.remove(session.handle())}
    @Synchronized override fun require(session:Session?):Peer=if(session==null)throw Failure(Code.NOT_AUTHENTICATED) else sessions[session.handle()]?:throw Failure(Code.NOT_AUTHENTICATED)
}
