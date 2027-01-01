package com.nocturne.towns

import java.util.UUID
import com.nocturne.towns.TownProtocol.*

/** Public synchronization never reads actual role identity. Private changes remain ST-only. */
object TownGrimProjection {
    @JvmRecord data class SeatState(val peerId:UUID?,val name:String?,val dead:Boolean,val ghost:Boolean,val role:RoleSpec?)
    @JvmStatic fun nextPublic(game:GameView,seats:List<SeatState?>,phase:Phase,cycle:Int):Command?{
        val order=ArrayList<UUID>();val fields=HashMap<UUID,SeatState>()
        for(p in seats){
            val id=p?.peerId?:throw IllegalStateException("Town seats no longer match Grimoire")
            if(fields.put(id,p)!=null)throw IllegalStateException("Town seats no longer match Grimoire")
            order.add(id)
        }
        val existing=game.seats().map{it.peerId()}
        check(order.size==existing.size&&order.toSet()==existing.toSet()){"Town seats no longer match Grimoire"}
        if(order!=existing)return ReorderSeats(game.gameId(),game.revision(),order)
        for(s in game.seats()){
            val p=fields.getValue(s.peerId())
            if(s.alive()==p.dead||s.deadVoteAvailable()!=(p.dead&&p.ghost))return SetSeatStatus(game.gameId(),game.revision(),s.peerId(),!p.dead,p.dead&&p.ghost)
            if(p.name!=null&&s.displayName()!=p.name&&p.name.trim{it<=' '}.isNotEmpty())return SetPublicSeatName(game.gameId(),game.revision(),s.peerId(),p.name)
        }
        return if(phase!=game.phase()||cycle!=game.cycle())SetPublicPhase(game.gameId(),game.revision(),phase,cycle)else null
    }
    @JvmStatic fun nextPrivate(game:GameView,grim:PrivateGrim,seats:List<SeatState>):Command?{
        check(game.gameId()==grim.gameId()){"Grimoire game mismatch"}
        val actual=grim.assigned().associate{it.peerId() to it.role()}
        check(seats.size==actual.size){"Grimoire assignments mismatch"}
        val seen=HashSet<UUID?>()
        for(s in seats){
            check(s.role!=null&&actual.containsKey(s.peerId)&&seen.add(s.peerId)){"Grimoire assignments mismatch"}
            if(s.role!=actual[s.peerId])return UpdatePrivateRole(game.gameId(),game.revision(),s.peerId,s.role)
        }
        return null
    }
}
