package com.nocturne.towns;

import java.util.*;
import static com.nocturne.towns.TownProtocol.*;

/** Shared projection used by the normal physical Grimoire's Town sync and native integration QA.
 * Public synchronization never reads role identity. Private changes remain ST authority-only and
 * are only materialized before an explicit end-of-game role publication decision.
 */
public final class TownGrimProjection {
    private TownGrimProjection(){}
    public record SeatState(UUID peerId,String name,boolean dead,boolean ghost,RoleSpec role){}
    public static Command nextPublic(GameView game,List<SeatState> seats,Phase phase,int cycle){
        Objects.requireNonNull(game);Objects.requireNonNull(seats);Objects.requireNonNull(phase);
        List<UUID> order=new ArrayList<>(),existing=new ArrayList<>();Map<UUID,SeatState> fields=new HashMap<>();
        for(SeatState p:seats){if(p==null||p.peerId()==null||fields.put(p.peerId(),p)!=null)throw new IllegalStateException("Town seats no longer match Grimoire");order.add(p.peerId());}
        for(SeatView s:game.seats())existing.add(s.peerId());
        if(order.size()!=existing.size()||!new HashSet<>(order).equals(new HashSet<>(existing)))throw new IllegalStateException("Town seats no longer match Grimoire");
        if(!order.equals(existing))return new ReorderSeats(game.gameId(),game.revision(),order);
        for(SeatView s:game.seats()){
            SeatState p=fields.get(s.peerId());if(s.alive()==p.dead()||s.deadVoteAvailable()!=(p.dead()&&p.ghost()))return new SetSeatStatus(game.gameId(),game.revision(),s.peerId(),!p.dead(),p.dead()&&p.ghost());
            if(p.name()!=null&&!s.displayName().equals(p.name())&&!p.name().trim().isEmpty())return new SetPublicSeatName(game.gameId(),game.revision(),s.peerId(),p.name());
        }
        if(phase!=game.phase()||cycle!=game.cycle())return new SetPublicPhase(game.gameId(),game.revision(),phase,cycle);return null;
    }
    public static Command nextPrivate(GameView game,PrivateGrim grim,List<SeatState> seats){
        if(!game.gameId().equals(grim.gameId()))throw new IllegalStateException("Grimoire game mismatch");
        Map<UUID,RoleSpec> actual=new HashMap<>();for(PrivateSeat s:grim.assigned())actual.put(s.peerId(),s.role());
        if(seats.size()!=actual.size())throw new IllegalStateException("Grimoire assignments mismatch");
        Set<UUID> seen=new HashSet<>();for(SeatState s:seats){
            if(s.role()==null||!actual.containsKey(s.peerId())||!seen.add(s.peerId()))throw new IllegalStateException("Grimoire assignments mismatch");
            if(!s.role().equals(actual.get(s.peerId())))return new UpdatePrivateRole(game.gameId(),game.revision(),s.peerId(),s.role());
        }
        return null;
    }
}
