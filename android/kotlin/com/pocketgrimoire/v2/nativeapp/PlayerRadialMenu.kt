package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.*
import android.widget.LinearLayout
import kotlin.math.*

/** Finger-driven contextual palette: action targets never overlap the held token's initial contact. */
internal object PlayerRadialMenu {
    data class Action @JvmOverloads constructor(val key:String,val label:String,val icon:String,val reminder:GrimoireData.Reminder?=null)
    data class Target(val action:Action,val x:Float,val y:Float,val radius:Float)
    data class Plan(val geometry:RadialGeometry.Layout,val targets:List<Target>) {
        val x get()=geometry.x
        val y get()=geometry.y
        val tokenRadius get()=geometry.tokenRadius
        fun hit(px:Float,py:Float)=geometry.direct(px,py)
        fun direction(px:Float,py:Float)=geometry.direction(px,py)
    }
    private val keys=listOf("shroud","show","change","reminder","roleReminders","reminderShortcuts","supportShortcuts","ghost")
    private val titles=listOf("Shroud / unshroud","Show token","Change role","Add reminder","Role-specific reminders","Reminder token shortcuts","Support token shortcuts","Ghost votes")
    private fun prefs(c:Context)=c.getSharedPreferences("nocturne_player_radial",Context.MODE_PRIVATE)
    fun enabled(c:Context)=prefs(c).getBoolean("enabled",true)
    private fun available(c:Context,key:String)=prefs(c).getBoolean(key,true)
    fun actions(c:Context,d:GrimoireData,p:GrimoireData.Player):List<Action> = buildList {
        if(!enabled(c))return@buildList
        if(available(c,"shroud"))add(Action("shroud",if(p.dead)"Unshroud" else "Shroud",if(p.dead)"bookmark-check" else "shroud"))
        if(p.dead&&available(c,"ghost"))add(Action("ghost",if(p.ghost)"Use Ghost Vote" else "Restore Vote",if(p.ghost)"ghost" else "x"))
        if(available(c,"show"))add(Action("show","Show","eye"))
        if(available(c,"change"))add(Action("change","Change role","refresh-cw"))
        if(available(c,"reminder"))add(Action("reminder","Reminder","plus"))
        if(available(c,"roleReminders"))d.role(p.roleId)?.reminders?.distinct()?.take(minOf(2,5-size))?.forEach{label->add(Action("reminder:$label",label,"",GrimoireData.Reminder(label,p.roleId,0xffd9c89b.toInt())))}
    }
    fun reminderActions(c:Context,d:GrimoireData,owner:Int,reminder:GrimoireData.Reminder):List<Action> = buildList {
        if(!enabled(c)||!available(c,"reminderShortcuts"))return@buildList
        add(Action("attach","Attach","user-round"))
        if(owner>=0)add(Action("detach","Detach","circle-minus"))
        if(available(c,"show")&&d.role(reminder.roleId)!=null)add(Action("show","Show Character","eye"))
        add(Action("delete","Delete","trash-2"))
    }
    fun supportActions(c:Context,d:GrimoireData,id:String):List<Action> = buildList {
        if(!enabled(c)||!available(c,"supportShortcuts"))return@buildList
        val reminders=d.role(id)?.reminders?.distinct().orEmpty()
        add(Action("show","Show","eye"))
        if(reminders.isNotEmpty()&&available(c,"reminder"))add(Action("reminder","Reminder","plus"))
        add(Action("remove","Remove","trash-2"))
        if(available(c,"roleReminders"))reminders.take(2).forEach{label->add(Action("reminder:$label",label,"",GrimoireData.Reminder(label,id,0xffd9c89b.toInt())))}
    }
    // Custom radial gesture, separate from ordinary Android long-clicks.
    // Read the preference on each touch so changes take effect without restarting.
    fun holdDelay(c:Context):Long=InteractionPreferences.holdTimeout(c,true)
    fun plan(w:Float,h:Float,density:Float,sourceX:Float,sourceY:Float,actions:List<Action>):Plan? =
        plan(w,h,density,sourceX,sourceY,0f,actions)
    fun plan(w:Float,h:Float,density:Float,centerX:Float,centerY:Float,tokenRadius:Float,actions:List<Action>):Plan? {
        val geometry=RadialGeometry.layout(w,h,density,centerX,centerY,tokenRadius,actions.size)?:return null
        val targets=geometry.targets.mapIndexed{i,t->Target(actions[i],t.x,t.y,t.radius)}
        return Plan(geometry,targets)
    }
    fun reminderChips(host:Context,data:GrimoireData,plan:Plan):List<GrimoireBoard.Chip?> = plan.targets.map{target->
        target.action.reminder?.let{reminder->
            GrimoireBoard.Chip(host,data,reminder,-1,-1).apply{
                val size=(target.radius*2).roundToInt();boardVisualSize=size
                measure(android.view.View.MeasureSpec.makeMeasureSpec(size,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(size,android.view.View.MeasureSpec.EXACTLY));layout(0,0,size,size)
            }
        }
    }
    fun draw(c:Canvas,plan:Plan,highlight:Int,progress:Float,density:Float,host:Context,data:GrimoireData,icons:List<android.graphics.drawable.Drawable?>,chips:List<GrimoireBoard.Chip?>) {
        val p=Paint(Paint.ANTI_ALIAS_FLAG);val overall=progress.coerceIn(0f,1f)
        val clip=c.save();val token=Path().apply{addCircle(plan.x,plan.y,plan.tokenRadius,Path.Direction.CW)}
        // The held token stays fully visible. Every target is clipped by its silhouette while
        // emerging, so it actually looks like the options were tucked behind the player token.
        if(plan.tokenRadius>0)c.clipOutPath(token)
        p.color=(MainActivity.BG and 0xffffff) or ((110*overall).roundToInt() shl 24);c.drawRect(0f,0f,c.width.toFloat(),c.height.toFloat(),p)
        val stagger=.12f;val span=1f+stagger*(plan.targets.size-1)
        for((i,target) in plan.targets.withIndex()){
            val time=(overall*span-i*stagger).coerceIn(0f,1f);if(time<=0f)continue
            val motion=1f-(1f-time)*(1f-time)*(1f-time)
            val x=plan.x+(target.x-plan.x)*motion;val y=plan.y+(target.y-plan.y)*motion
            val r=target.radius*(.85f+.15f*motion);val selected=i==highlight
            val save=c.saveLayerAlpha(x-r-4*density,y-r-4*density,x+r+4*density,y+r+4*density,(255*time).roundToInt())
            val chip=chips.getOrNull(i)
            if(chip!=null){
                val inner=c.save();c.translate(x,y);val scale=2*r/max(1,chip.width);c.scale(scale,scale);c.translate(-chip.width*.5f,-chip.height*.5f);chip.draw(c);c.restoreToCount(inner)
                p.style=Paint.Style.STROKE;p.strokeWidth=if(selected)2.6f*density else 1*density;p.color=if(selected)MainActivity.GOLD else MainActivity.LINE
                c.drawCircle(x,y,r*.92f-p.strokeWidth/2,p)
            }else{
                p.style=Paint.Style.FILL;p.color=if(selected)MainActivity.GOLD else MainActivity.PANEL;c.drawCircle(x,y,r,p)
                p.style=Paint.Style.STROKE;p.strokeWidth=if(selected)2*density else density;p.color=if(selected)MainActivity.ON_ACCENT else MainActivity.GOLD;c.drawCircle(x,y,r-p.strokeWidth/2,p)
                val ink=if(selected)MainActivity.ON_ACCENT else MainActivity.TEXT
                p.style=Paint.Style.FILL;p.color=ink;p.typeface=AppTypography.bold(host,data.bodyFont);p.textAlign=Paint.Align.LEFT
                val label=target.action.label;val iconCenter=y-r*.19f
                icons.getOrNull(i)?.let{icon->
                    val half=min(11*density,r*.37f).roundToInt();icon.setTint(ink)
                    icon.setBounds((x-half).roundToInt(),(iconCenter-half).roundToInt(),(x+half).roundToInt(),(iconCenter+half).roundToInt());icon.draw(c)
                }
                // The lower arc has considerably more usable length than a flat chord.
                // Fit the actual entire label, never ellipsize Shroud/Unshroud.
                val labelRadius=r*.80f;val arc=Path().apply{addArc(RectF(x-labelRadius,y-labelRadius,x+labelRadius,y+labelRadius),170f,-160f)}
                val length=PathMeasure(arc,false).length
                p.textSize=min(11.5f*density,r*.38f);p.letterSpacing=.035f
                while(p.measureText(label)>length-2*density&&p.textSize>5*density)p.textSize-=.3f*density
                c.drawTextOnPath(label,arc,max(0f,(length-p.measureText(label))*.5f),0f,p);p.letterSpacing=0f
            }
            c.restoreToCount(save)
        }
        c.restoreToCount(clip)
    }
    @JvmStatic fun settingsCard(h:MainActivity):LinearLayout {
        val panel=h.card();h.sectionLine(panel,"Token shortcuts","layers",6)
        h.add(panel,h.text("Hold a token, slide to a shortcut and release. Return to the centre to cancel. Move immediately to drag the token.",12f,MainActivity.MUTED,false),-1,-2,8)
        for((i,pair) in (listOf("enabled" to "Hold for Radial Menu")+keys.zip(titles)).withIndex()){
            val (key,label)=pair;if(i>0)h.actionDivider(panel)
            SettingsHub.tactileToggle(h,panel,label,prefs(h).getBoolean(key,true)){checked->prefs(h).edit().putBoolean(key,checked).apply()}
        };return panel
    }
}
