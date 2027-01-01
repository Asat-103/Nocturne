package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.widget.*
import java.util.function.Consumer
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** A draft of the Grimoire controls; only Done commits the layout. */
internal class GrimTabsEditor(private val h:MainActivity) {
    private fun dp(n:Int)=h.dp(n.toFloat())
    private fun MainActivity.text(value:String,size:Int,color:Int,bold:Boolean)=text(value,size.toFloat(),color,bold)
    fun show(fromPull:Boolean) {
        h.openBottom("Customize grimoire tabs",680) { outer ->
            val pinned=ArrayList(h.data.quickTools);val pull=ArrayList(h.uiPersonalization.pullOrder());val anchors=LinkedHashMap(h.uiPersonalization.pullPositions())
            val body=h.vertical();h.add(body,h.text("Choose where your controls appear. Home stays last. Hold and drag a pull tab to move it.",12,MUTED,false),-1,-2,8)
            val heading=h.row();val name=h.text("Control",12,MUTED,false);heading.addView(name,LinearLayout.LayoutParams(0,dp(36),1f))
            for(label in listOf("Bottom","Pull")) { val t=h.text(label,12,GOLD,true);t.gravity=Gravity.CENTER;heading.addView(t,h.lp(60,36)) }
            h.add(body,heading,-1,36,4)
            var orderRefresh=Runnable {};val rows=h.vertical()
            val render=Runnable {
                rows.removeAllViews()
                for(id in UiPersonalization.allowedPullIds()) {
                    val rr=h.row();rr.gravity=Gravity.CENTER_VERTICAL;rr.setPadding(dp(5),0,dp(5),0);rr.background=h.bg(SURFACE,0,12f)
                    val label=h.text(h.quickToolLabel(id),13,TEXT,false);IconGlyph.apply(label,h.quickToolIcon(id),TEXT,18,true);h.fitLine(label,10f,13f);rr.addView(label,LinearLayout.LayoutParams(0,dp(48),1f))
                    val bottom=h.pill("",false) {};val fixed=id=="More"
                    val paintBottom=Consumer<Boolean> { on ->
                        bottom.text=if(fixed) "Fixed" else if(on) "On" else "Off";bottom.isSelected=on;bottom.setTextColor(if(on) ON_ACCENT else MUTED);bottom.background=h.innerBg(if(on) GOLD else SURFACE,if(on) 0 else LINE,12f,5f)
                        bottom.contentDescription="Bottom tab "+h.quickToolLabel(id)+(if(fixed) ", fixed" else if(on) ", enabled" else ", disabled")
                    }
                    paintBottom.accept(id in pinned);bottom.setPadding(dp(2),0,dp(2),0);h.fitLine(bottom,9f,13f)
                    bottom.setOnClickListener {
                        if(fixed) { h.toast("The More tab cannot be removed");return@setOnClickListener }
                        if(id in pinned) pinned.remove(id) else if(pinned.size>=5) { h.toast("Maximum Reached");return@setOnClickListener } else pinned.add(maxOf(0,pinned.indexOf("More")),id)
                        paintBottom.accept(id in pinned);orderRefresh.run()
                    };rr.addView(bottom,h.lp(56,48))
                    val edge=h.pill("",false) {}
                    val paintEdge=Consumer<Boolean> { on ->
                        edge.text=if(on) "On" else "Off";edge.isSelected=on;edge.setTextColor(if(on) ON_ACCENT else MUTED);edge.background=h.innerBg(if(on) GOLD else SURFACE,if(on) 0 else LINE,12f,5f)
                        edge.contentDescription="Pull tab "+h.quickToolLabel(id)+(if(on) ", enabled" else ", disabled")
                    }
                    paintEdge.accept(id in pull);edge.setPadding(dp(2),0,dp(2),0);h.fitLine(edge,9f,13f);edge.setOnClickListener { if(id in pull) { pull.remove(id);anchors.remove(id) } else pull.add(id);paintEdge.accept(id in pull) }
                    h.appendControl(rr,edge,56,48,4);h.add(rows,rr,-1,48,3)
                }
            };render.run();h.add(body,rows,-1,-2,8)
            val orderPage=h.vertical();h.add(orderPage,h.text("Bottom Tab Order",15,GOLD,true),-1,-2,6);h.add(orderPage,h.text("Hold and drag a pinned control to move it. Home stays last.",12,MUTED,false),-1,-2,6)
            val orderHost=h.vertical()
            val rebuildOrder=Runnable {
                orderHost.removeAllViews();val reorder=ReorderLayout(h,maxOf(1,minOf(if(h.sheetWidthEstimateDp()<360) 3 else 5,pinned.size)),60,false) { ids->pinned.clear();pinned.addAll(ids) }
                for(id in pinned) { val tile=h.playerManagerAction(h.quickToolIcon(id),h.quickToolLabel(id),"Reorder "+h.quickToolLabel(id)) {};reorder.addTile(id,tile,tile,id!="More") }
                h.add(orderHost,reorder,-1,-2,0)
            }
            orderRefresh=rebuildOrder;rebuildOrder.run();h.add(orderPage,orderHost,-1,-2,6)
            val pages=FrameLayout(h);val locations=h.scroll(body);val ordering=h.scroll(orderPage);pages.addView(locations,FrameLayout.LayoutParams(-1,-1));pages.addView(ordering,FrameLayout.LayoutParams(-1,-1));ordering.visibility=View.GONE
            val views=AnimatedSegments(h,arrayOf("Locations","Order"),null,0) { i ->
                locations.visibility=if(i==0) View.VISIBLE else View.GONE;ordering.visibility=if(i==1) View.VISIBLE else View.GONE;if(i==1) rebuildOrder.run()
                val active=if(i==0) locations else ordering;if(!h.data.reduceMotion) { active.alpha=.74f;active.translationY=dp(6).toFloat();active.animate().alpha(1f).translationY(0f).setDuration(180).start() }
            }
            h.add(outer,views,-1,48,6);outer.addView(pages,LinearLayout.LayoutParams(-1,0,1f))
            val footer=h.row();h.appendControl(footer,h.vectorButton("rotate-cw","Reset control draft") { pinned.clear();pinned.addAll(listOf("Show","Add","More"));pull.clear();pull.addAll(UiPersonalization.defaultPullOrder());anchors.clear();render.run();rebuildOrder.run() },48,48,0)
            h.weighted(footer,h.pill("Discard",false,h::dismissUserSheet),2)
            h.weighted(footer,h.pill("Done",true) {
                try { h.uiPersonalization.applyPullLayout(pull,anchors,true);h.data.quickTools=GrimoireData.normalizeQuickTools(pinned);h.data.save();h.dismissUserSheet();if(h.screen=="board") h.showBoard();h.toast("Controls saved") }
                catch(ex:Exception) { h.toast("Could not save controls") }
            },2);h.add(outer,footer,-1,48,0)
        }
    }
}
