package com.pocketgrimoire.v2.nativeapp


/** Roster editing keeps identities and reminders attached while reflowing the numbered table. */
internal object SeatRosterEditor {
    fun openOrder(h:MainActivity){
        val data=h.data;val original=data.players.toList()
        if(original.size<2){h.toast("Add more players to reorder seats");return}
        h.openBottom("Edit Seat Order",650){body->
            h.add(body,h.text("Drag players into clockwise seat order.",13f,MainActivity.MUTED,false),-1,-2,6)
            val byId=original.associateBy{it.uid}
            var draft=original.map{it.uid}
            val labels=LinkedHashMap<String,android.widget.TextView>()
            fun refresh(){
                draft.forEachIndexed{index,id->labels[id]?.let{label->
                    label.text="${index+1}. ${byId.getValue(id).name.ifBlank{"Player ${index+1}"}}"
                    label.contentDescription="Seat ${index+1}, ${byId.getValue(id).name}, reorder"
                }}
            }
            val reorder=ReorderLayout(h,1,52,true,java.util.function.Consumer{order->draft=order.toList();refresh()})
            for(p in original){
                val tile=h.row();tile.gravity=android.view.Gravity.CENTER_VERTICAL;tile.tag="seat-order-"+p.uid
                tile.background=h.bg(MainActivity.SURFACE,MainActivity.LINE,12f)
                val label=h.text(p.name,14f,MainActivity.TEXT,false).apply{
                    setPadding(h.dp(10f),0,h.dp(6f),0);maxLines=1;ellipsize=android.text.TextUtils.TruncateAt.END
                }
                labels[p.uid]=label;tile.addView(label,android.widget.LinearLayout.LayoutParams(0,-2,1f))
                val handle=h.vectorButton("grip-vertical","Hold To Reorder "+p.name,Runnable{})
                tile.addView(handle,h.lp(48,48));reorder.addTile(p.uid,tile,handle,true)
            }
            refresh()
            val holder=h.vertical();h.add(holder,reorder,-1,-2,0);body.addView(h.scroll(holder),android.widget.LinearLayout.LayoutParams(-1,0,1f))
            val done=h.pill("Done",true){
                if(data.players.map{it.uid}!=original.map{it.uid}){h.toast("The player list changed. Open Edit Seat Order again.");h.dismissUserSheet();return@pill}
                if(draft!=original.map{it.uid}){
                    val edit:()->Unit={data.players.clear();data.players.addAll(draft.map{byId.getValue(it)})}
                    h.board?.reflowRoster(edit)?:run{data.checkpoint();edit();data.clearSeatPositions();data.save()}
                    h.toast("Seat Order Updated")
                }
                h.dismissUserSheet()
            }.apply{tag="seat-order-done"}
            h.add(body,done,-1,48,0)
        }
    }

    fun pickInsert(h:MainActivity,role:GrimoireData.Role){
        val players=h.data.players
        if(!SetupDrawCommands.playerRole(role))return
        val newPlayer=GrimoireData.Player("Player ${players.size+1}",role.id,role.id,role.evil())
        SeatInsertionPicker.open(h,newPlayer)

    }
    fun placeUnseated(h:MainActivity,role:GrimoireData.Role){
        if(h.data.unseatedTokens.size>=50){h.toast("Maximum 50 unseated tokens");return}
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
