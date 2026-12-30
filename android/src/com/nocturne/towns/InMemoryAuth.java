package com.nocturne.towns;

import java.util.*;
import static com.nocturne.towns.TownProtocol.*;

/** Simulation only: random local handles, NOT proof-of-possession, account recovery, TLS, or cryptographic identity. */
public final class InMemoryAuth implements AuthVerifier {
    public static final class Device {
        private final Peer peer;
        private Device(Peer peer) { this.peer=peer; }
        public UUID peerId() { return peer.id(); }
        @Override public String toString() { return "Device[simulation]"; }
    }
    private final Map<UUID, Device> devices=new HashMap<>();
    private final Map<UUID, Peer> sessions=new HashMap<>();

    public synchronized Device newDevice(String displayName) {
        String name=displayName==null?"":displayName.trim();
        if(name.isEmpty()||name.length()>60) throw new Failure(Code.INVALID_INPUT);
        Device device=new Device(new Peer(UUID.randomUUID(),name));
        devices.put(device.peerId(),device); return device;
    }
    public synchronized Session connect(Device device) {
        if(device==null||devices.get(device.peerId())!=device) throw new Failure(Code.NOT_AUTHENTICATED);
        Session s=new Session(UUID.randomUUID()); sessions.put(s.handle(),device.peer); return s;
    }
    public synchronized void disconnect(Session session) { if(session!=null) sessions.remove(session.handle()); }
    @Override public synchronized Peer require(Session session) {
        Peer p=session==null?null:sessions.get(session.handle());
        if(p==null) throw new Failure(Code.NOT_AUTHENTICATED); return p;
    }
}
