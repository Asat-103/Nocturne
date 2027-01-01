package com.pocketgrimoire.v2.nativeapp

import java.util.function.Consumer

/** Roster editing keeps identities and reminders attached while reflowing the numbered table. */
internal object SeatRosterEditor {
    fun pickInsert(h:MainActivity,role:GrimoireData.Role){
        val players=h.data.players
        if(players.size>=20){h.toast("20 seats supported");return}
        val newPlayer=GrimoireData.Player("Player ${players.size+1}",role.id,role.id,role.evil())
        if(players.isEmpty()){insert(h,0,newPlayer);return}
        val choices=(players.mapIndexed{i,p->"Seat ${i+1} · Before ${p.name.ifBlank{"Player ${i+1}"}}"}+"Seat ${players.size+1} · After ${players.last().name.ifBlank{"last player"}}").toTypedArray()
        h.chooseSheet("Choose seat for ${role.name}",choices,Consumer{index->insert(h,index,newPlayer)},null)
    }
    fun insert(h:MainActivity,index:Int,player:GrimoireData.Player){
        if(index !in 0..h.data.players.size||h.data.players.size>=20)return
        val edit={insertData(h.data,index,player)}
        h.board?.reflowRoster(edit)?:run{h.data.checkpoint();edit();h.data.clearSeatPositions();h.data.save()}
        h.closeSheet();h.showBoard()
    }
    fun remove(h:MainActivity,index:Int){
        if(index !in h.data.players.indices)return
        val edit={removeData(h.data,index)}
        h.board?.reflowRoster(edit)?:run{h.data.checkpoint();edit();h.data.clearSeatPositions();h.data.save()}
        h.closeSheet();h.showBoard()
    }
    fun insertData(data:GrimoireData,index:Int,player:GrimoireData.Player){
        val oldCount=data.players.size;val anchor=if(oldCount==0)0 else Math.floorMod(data.arrangeFirst,oldCount)
        data.players.add(index,player)
        data.arrangeFirst=if(oldCount>0&&index<=anchor)anchor+1 else anchor
    }
    fun removeData(data:GrimoireData,index:Int){
        val anchor=Math.floorMod(data.arrangeFirst,data.players.size)
        val removed=data.players.removeAt(index)
        data.orphan.addAll(removed.reminders.filterNot{it.autoDisguise})
        data.arrangeFirst=if(data.players.isEmpty())0 else Math.floorMod(if(index<anchor)anchor-1 else anchor,data.players.size)
    }
}
