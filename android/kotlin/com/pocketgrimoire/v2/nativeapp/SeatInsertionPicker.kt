package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.nocturne.core.TableLayout
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.PANEL
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import kotlin.math.abs
import kotlin.math.max

/** Preview the exact reflowed roster before committing. Existing seat identities
 * remain visible and the highlighted seat is the new arrival, not a replacement. */
internal object SeatInsertionPicker {
    fun open(h:MainActivity,newPlayer:GrimoireData.Player){
        val players=h.data.players.toList()
        val role=h.data.role(newPlayer.roleId)
        val canSeat=players.size<20&&h.townUi?.linked()!=true
        h.openBottom("Choose a Seat",if(canSeat&&players.isNotEmpty())650 else 260){body->
            val loose=h.pill("Place Unseated Token",false){role?.let{SeatRosterEditor.placeUnseated(h,it)}}.apply{tag="unseated-token-place"}
            if(!canSeat){
                h.add(body,h.text(if(players.size>=20)"The table has 20 seats." else "Town seats are locked for this game.",13f,MUTED,false),-1,-2,8)
                h.add(body,loose,-1,48,2);return@openBottom
            }
            if(players.isEmpty()){
                h.add(body,h.text("Start with the first player, or place the character without a seat.",13f,MUTED,false),-1,-2,8)
                h.add(body,h.pill("Add To Seat 1",true){
                    if(h.data.players.isEmpty())SeatRosterEditor.insert(h,0,newPlayer)
                    else {h.toast("The roster changed. Choose a seat again.");h.dismissUserSheet()}
                }.apply{tag="seat-insertion-confirm"},-1,48,4)
                h.add(body,loose,-1,48,2);return@openBottom
            }
            val hint=h.text("Choose a seat or place a loose character token.",13f,MUTED,false)
            hint.gravity=Gravity.CENTER;h.add(body,hint,-1,-2,6)
            val description=h.text("",13f,GOLD,false).apply{gravity=Gravity.CENTER;tag="seat-insertion-description"}
            var selected=players.size
            fun describe(index:Int){
                selected=index
                description.text=if(players.isEmpty())"Seat 1" else if(index==players.size)"Seat "+(index+1)+" · After "+players.last().name
                    else "Seat "+(index+1)+" · Before "+players[index].name
            }
            val preview=SeatInsertionPreview(h,players,newPlayer){describe(it)}
            preview.tag="seat-insertion-preview";preview.background=h.bg(PANEL,LINE,14f)
            // Fit the actual diagram to the panel width first. Only unusually
            // short windows need vertical scroll; never pan horizontally to choose a seat.
            val wrapper=h.vertical();wrapper.addView(preview,LinearLayout.LayoutParams(-1,-2))
            val scroll=h.scroll(wrapper).apply{tag="seat-insertion-scroll";isFillViewport=false}
            body.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
            h.add(body,description,-1,-2,6)
            val confirm=h.pill("Add To Seat",true){
                // A retained picker must not apply a stale index after the roster changes.
                if(h.data.players.map{it.uid}!=players.map{it.uid}){h.toast("The roster changed. Choose a seat again.");h.dismissUserSheet()}
                else SeatRosterEditor.insert(h,selected,newPlayer)
            }.apply{tag="seat-insertion-confirm"}
            h.add(body,confirm,-1,48,4);h.add(body,loose,-1,48,2);describe(selected)
        }
    }
}

/** Selectable numbered positions, not a list. Uses the same TableLayout and
 * anchor adjustment as the real Grimoire's automatic roster reflow. */
internal class SeatInsertionPreview(
    private val h:MainActivity,
    private val original:List<GrimoireData.Player>,
    private val incoming:GrimoireData.Player,
    private val onSelected:(Int)->Unit
):ViewGroup(h){
    private val count=original.size+1
    private val geometry=TableLayout()
    private var target=h.dp(54f)
    private val gap=h.dp(8f)
    private val inset=h.dp(9f)
    private var selected=original.size
    private var previewWidth=0
    private var previewHeight=0
    private var computedSelection=-1
    private var fittedTarget=target
    private val buttons=ArrayList<TextView>(count)
    private val roleName=h.data.role(incoming.roleId)?.name?:"New player"
    init{
        clipChildren=false;clipToPadding=false
        for(index in 0 until count){
            val button=h.text("",11f,TEXT,false).apply{
                gravity=Gravity.CENTER;maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END
                setPadding(h.dp(3f),h.dp(3f),h.dp(3f),h.dp(3f))
                isClickable=true;isFocusable=true;tag="seat-insertion-"+index
                setOnClickListener{choose(index)}
            }
            h.pressFeedback(button)
            buttons.add(button);addView(button)
        }
        refreshLabels()
    }
    fun choose(index:Int){
        if(index !in 0 until count||selected==index)return
        selected=index;refreshLabels();onSelected(index);h.haptic();requestLayout()
    }
    private fun refreshLabels(){
        for((i,button) in buttons.withIndex()){
            val current=i==selected
            val player=if(current)incoming else original[if(i<selected)i else i-1]
            button.text=if(count>=15)(i+1).toString()+(if(current)" +" else "") else (i+1).toString()+"\n"+(if(current)"＋" else player.name.ifBlank{"Player "+(i+1)})
            button.isSelected=current;button.setTextColor(if(current)GOLD else TEXT)
            button.background=h.bg(if(current)PANEL else RAISED,if(current)GOLD else LINE,27f)
            val action=if(original.isEmpty())"first player" else if(i==original.size)"after "+original.last().name else "before "+original[i].name
            button.contentDescription="Seat "+(i+1)+", insert "+action+(if(current)", selected, "+roleName else "")
        }
    }
    private fun anchor():Int{
        val old=original.size
        val first=if(old==0)0 else Math.floorMod(h.data.arrangeFirst,old)
        return if(old>0&&selected<=first)first+1 else first
    }
    private fun layoutGeometry(w:Int,height:Int){
        // The preview is a miniature, not a token-size editor. 62% provides a
        // conservative visual seat size and preserves the original arrangement.
        val percent=Math.round(target/(88f*resources.displayMetrics.density)*100f).coerceIn(20,100)
        val sx=if(count>=15)max(88,h.data.arrangeStretchX) else h.data.arrangeStretchX
        val sy=if(count>=15)max(88,h.data.arrangeStretchY) else h.data.arrangeStretchY
        val spacing=if(count>=15)100 else h.data.arrangeSpacing
        geometry.measureBoardCustomized(w,height,inset,resources.displayMetrics.density,count,h.data.arrangeMode,percent,false,false,
            anchor(),sx,sy,spacing)
    }
    private fun clearTargets():Boolean{
        for(i in 0 until count)for(j in 0 until i)
            if(abs(geometry.x(i)-geometry.x(j))<target+gap/2f&&abs(geometry.y(i)-geometry.y(j))<target+gap/2f)return false
        return true
    }
    override fun onMeasure(ws:Int,hs:Int){
        val supplied=MeasureSpec.getSize(ws)
        val width=max(1,if(supplied>0)supplied else h.dp((h.sheetWidthEstimateDp()-26).coerceAtLeast(180).toFloat()))
        val available=max(h.dp(220f),minOf(h.dp(500f),h.maxSheetHeight(h.docked())-h.dp(214f)))
        val ideal=h.dp(if(h.data.arrangeMode=="columns")max(260f,((count+1)/2)*43f) else max(260f,count*20f))
        var height=minOf(available,ideal)
        if(previewWidth==width&&computedSelection==selected&&previewHeight>0){height=previewHeight;target=fittedTarget;layoutGeometry(width,height)}
        else{
            val sizes=if(count>=15)intArrayOf(48,44,40,36) else intArrayOf(54,48,44,40)
            var fit=false
            for(dp in sizes){
                target=h.dp(dp.toFloat());height=minOf(available,ideal)
                layoutGeometry(width,height)
                while(!clearTargets()&&height<available){
                    height=minOf(available,height+h.dp(24f));layoutGeometry(width,height)
                }
                if(clearTargets()){fit=true;break}
            }
            if(!fit){
                // A very short or narrow window cannot safely fit all twenty;
                // preserve separate hit regions and allow vertical scrolling.
                target=h.dp(if(count>=15)40f else 44f)
                height=max(available,ideal)
                for(attempt in 0 until 20){
                    layoutGeometry(width,height);if(clearTargets())break
                    height+=h.dp(28f)
                }
            }
            layoutGeometry(width,height)
        }
        previewWidth=width;previewHeight=height;computedSelection=selected;fittedTarget=target
        setMeasuredDimension(width,height)
        val size=MeasureSpec.makeMeasureSpec(target,MeasureSpec.EXACTLY)
        for(button in buttons)button.measure(size,size)
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int){
        for((i,button) in buttons.withIndex()){
            val x=(geometry.x(i)-target*.5f).toInt().coerceIn(0,max(0,width-target))
            val y=(geometry.y(i)-target*.5f).toInt().coerceIn(0,max(0,height-target))
            button.layout(x,y,x+target,y+target)
        }
    }
}
