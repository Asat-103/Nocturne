package com.pocketgrimoire.v2.nativeapp


/** Roster editing keeps identities and reminders attached while reflowing the numbered table. */
internal object SeatRosterEditor {
    fun pickInsert(h:MainActivity,role:GrimoireData.Role){
        val players=h.data.players
        if(!SetupDrawCommands.playerRole(role))return
        val newPlayer=GrimoireData.Player("Player ${players.size+1}",role.id,role.id,role.evil())
        SeatInsertionPicker.open(h,newPlayer)

    }
    fun placeUnseated(h:MainActivity,role:GrimoireData.Role){
        if(h.data.unseatedTokens.size>=50){h.toast("50 unseated tokens supported");return}
        fun place(alignment:String){
            val data=h.data
            if(data.unseatedTokens.size>=50||!SetupDrawCommands.playerRole(data.role(role.id)))return
            data.checkpoint()
            val token=GrimoireData.UnseatedToken(role.id,alignment)
            h.board?.newUnseatedPosition()?.let{token.x=it[0];token.y=it[1]}
            data.unseatedTokens.add(token)
            data.save();h.closeSheet();h.showBoard();h.haptic()
        }
        if(role.team=="traveller")h.chooseSheet("Unseated Traveller Alignment",arrayOf("Both Colours","Good","Evil"),{place(listOf("neutral","good","evil")[it])},null)
        else place(if(role.evil())"evil" else "good")
    }
    fun removeUnseated(h:MainActivity,uid:String){
        val token=h.data.unseatedTokens.firstOrNull{it.uid==uid}?:return
        h.data.checkpoint();h.data.unseatedTokens.remove(token);h.data.save();h.board?.reload();h.haptic()
    }
    fun insert(h:MainActivity,index:Int,player:GrimoireData.Player){
        if(index !in 0..h.data.players.size||h.data.players.size>=20||h.townUi?.linked()==true)return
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
