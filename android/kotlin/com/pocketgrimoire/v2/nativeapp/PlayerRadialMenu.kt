package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.*
import android.widget.LinearLayout
import kotlin.math.*

/** Finger-driven contextual palette: action targets never overlap the held token's initial contact. */
internal object PlayerRadialMenu {
    data class Action(val key:String,val label:String,val icon:String)
    data class Target(val action:Action,val x:Float,val y:Float,val radius:Float)
    data class Plan(val x:Float,val y:Float,val targets:List<Target>) {
        fun hit(px:Float,py:Float):Int=targets.indexOfFirst{hypot(px-it.x,py-it.y)<=it.radius}
    }
    private val keys=listOf("shroud","show","change","reminder","roleReminders")
    private val titles=listOf("Shroud / unshroud","Show token","Change role","Add reminder","Role-specific reminders")
    private fun prefs(c:Context)=c.getSharedPreferences("nocturne_player_radial",Context.MODE_PRIVATE)
    fun enabled(c:Context)=prefs(c).getBoolean("enabled",true)
    private fun available(c:Context,key:String)=prefs(c).getBoolean(key,true)
    fun actions(c:Context,d:GrimoireData,p:GrimoireData.Player):List<Action> = buildList {
        if(!enabled(c))return@buildList
        if(available(c,"shroud"))add(Action("shroud",if(p.dead)"Unshroud" else "Shroud","shroud"))
        if(available(c,"show"))add(Action("show","Show","eye"))
        if(available(c,"change"))add(Action("change","Change role","refresh-cw"))
        if(available(c,"reminder"))add(Action("reminder","Reminder","plus"))
        if(available(c,"roleReminders"))d.role(p.roleId)?.reminders?.distinct()?.take(minOf(2,5-size))?.forEach{label->add(Action("reminder:$label",label,"bookmark"))}
    }
    fun plan(w:Float,h:Float,density:Float,sourceX:Float,sourceY:Float,actions:List<Action>):Plan? {
        if(actions.isEmpty()||w<=0||h<=0)return null
        val n=actions.size
        val pad=6*density;val shortest=min(w,h)
        val factor=max(1.65f,1f/sin(PI/max(2,n)).toFloat())
        val radius=min(31*density,(shortest-2*pad-10*density)/(2*(1+factor))).coerceAtLeast(0f)
        if(radius<20*density)return null
        val ring=min(105*density,radius*factor+5*density)
        val edge=pad+radius+ring
        if(w<2*edge||h<2*edge)return null
        val cx=sourceX.coerceIn(edge,w-edge);val cy=sourceY.coerceIn(edge,h-edge)
        var best:List<Target>?=null;var bestScore=-Float.MAX_VALUE
        for(step in 0 until 48){
            val phi=2*PI*step/48
            val targets=actions.mapIndexed{i,a-> val angle=phi+2*PI*i/max(3,n);Target(a,cx+ring*cos(angle).toFloat(),cy+ring*sin(angle).toFloat(),radius)}
            val clear=targets.minOf{hypot(sourceX-it.x,sourceY-it.y)-it.radius}
            if(clear>bestScore){bestScore=clear;best=targets}
        }
        if(bestScore<5*density)return null
        return Plan(cx,cy,best?:return null)
    }
    fun draw(c:Canvas,plan:Plan,highlight:Int,progress:Float,density:Float,host:Context,data:GrimoireData,icons:List<android.graphics.drawable.Drawable?>) {
        val p=Paint(Paint.ANTI_ALIAS_FLAG);val t=progress.coerceIn(0f,1f)
        val save=c.save();c.saveLayerAlpha(0f,0f,c.width.toFloat(),c.height.toFloat(),(255*t).roundToInt())
        p.color=(MainActivity.BG and 0xffffff) or 0x88000000.toInt();c.drawRect(0f,0f,c.width.toFloat(),c.height.toFloat(),p)
        for((i,target) in plan.targets.withIndex()){
            val x=plan.x+(target.x-plan.x)*(.72f+.28f*t);val y=plan.y+(target.y-plan.y)*(.72f+.28f*t)
            val r=target.radius*(.88f+.12f*t);val selected=i==highlight
            p.style=Paint.Style.FILL;p.color=if(selected)MainActivity.GOLD else MainActivity.PANEL;c.drawCircle(x,y,r,p)
            p.style=Paint.Style.STROKE;p.strokeWidth=if(selected)2*density else density;p.color=if(selected)MainActivity.ON_ACCENT else MainActivity.GOLD;c.drawCircle(x,y,r-p.strokeWidth/2,p)
            val ink=if(selected)MainActivity.ON_ACCENT else MainActivity.TEXT
            icons.getOrNull(i)?.let{icon->val extent=min(10*density,r*.4f).roundToInt();icon.setTint(ink);icon.setBounds((x-extent).roundToInt(),(y-r*.42f-extent).roundToInt(),(x+extent).roundToInt(),(y-r*.42f+extent).roundToInt());icon.draw(c)}
            p.style=Paint.Style.FILL;p.color=ink;p.typeface=AppTypography.bold(host,data.bodyFont);p.textAlign=Paint.Align.CENTER;p.textSize=min(10*density,r*.36f)
            val label=target.action.label;val room=r*1.65f;val words=label.split(' ');var first=label;var second=""
            if(p.measureText(label)>room&&words.size>1){
                val split=(1 until words.size).minByOrNull{max(p.measureText(words.take(it).joinToString(" ")),p.measureText(words.drop(it).joinToString(" ")))}?:1
                first=words.take(split).joinToString(" ");second=words.drop(split).joinToString(" ")
            }
            while(max(p.measureText(first),p.measureText(second))>room&&p.textSize>8*density)p.textSize-=.4f*density
            fun fit(value:String)=android.text.TextUtils.ellipsize(value,android.text.TextPaint(p),room,android.text.TextUtils.TruncateAt.END).toString()
            c.drawText(fit(first),x,y+r*(if(second.isEmpty()).42f else .23f),p)
            if(second.isNotEmpty())c.drawText(fit(second),x,y+r*.23f+p.textSize*1.03f,p)
        }
        c.restoreToCount(save)
    }
    @JvmStatic fun settingsCard(h:MainActivity):LinearLayout {
        val panel=h.card();h.sectionLine(panel,"Player token shortcuts","layers",6)
        h.add(panel,h.text("Hold a token still for one second, drag to a shortcut and release. Move immediately to drag the token as usual.",12f,MainActivity.MUTED,false),-1,-2,8)
        for((i,pair) in (listOf("enabled" to "Enable hold menu")+keys.zip(titles)).withIndex()){
            val (key,label)=pair;if(i>0)h.actionDivider(panel)
            SettingsHub.tactileToggle(h,panel,label,prefs(h).getBoolean(key,true)){checked->prefs(h).edit().putBoolean(key,checked).apply()}
        };return panel
    }
}
