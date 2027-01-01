package com.pocketgrimoire.v2.nativeapp

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE

/** Shared setup bracket and selected-jinx checks, kept independent of panel state. */
internal object SetupWarnings {
    private val brackets=Regex("\\[([^\\]]+)\\]")
    @JvmStatic fun reason(role:GrimoireData.Role):String{
        val ability=role.ability
        val rules=brackets.findAll(ability).map{it.groupValues[1]}.toList()
        return if(rules.isEmpty())ability else rules.joinToString(" · ")
    }
    @JvmStatic fun bracketLines(role:GrimoireData.Role?):List<String>{
        if(role==null)return emptyList()
        val result=brackets.findAll(role.ability).map{it.value}.toMutableList()
        if(result.isEmpty()&&role.setup)result.add(reason(role))
        return result
    }
    @JvmStatic fun jinxWarnings(data:GrimoireData):List<String>{
        val out=ArrayList<String>()
        val selected=data.bag.toHashSet()
        val seen=HashSet<String>()
        for(i in 0 until data.jinxes.length()){
            val entry=data.jinxes.optJSONObject(i)?:continue
            val a=entry.optString("id")
            if(a !in selected)continue
            val list=entry.optJSONArray("jinx")?:continue
            for(j in 0 until list.length()){
                val jinx=list.optJSONObject(j)?:continue
                val b=jinx.optString("id")
                if(b !in selected)continue
                val key=if(a<b)"$a|$b" else "$b|$a"
                if(!seen.add(key))continue
                val r1=data.role(a);val r2=data.role(b)
                if(r1!=null&&r2!=null)out.add(r1.name+" x "+r2.name+": "+jinx.optString("reason"))
            }
        }
        out.addAll(HomebrewCatalog.activeJinxWarnings(data,selected,seen))
        return out
    }
    @JvmStatic fun hasJinx(data:GrimoireData,id:String):Boolean{
        if(id !in data.bag)return false
        for(i in 0 until data.jinxes.length()){
            val entry=data.jinxes.optJSONObject(i)?:continue
            val first=entry.optString("id")
            if(first !in data.bag)continue
            val list=entry.optJSONArray("jinx")?:continue
            for(j in 0 until list.length()){
                val pair=list.optJSONObject(j)?:continue
                val second=pair.optString("id")
                if(second in data.bag&&(first==id||second==id))return true
            }
        }
        return HomebrewCatalog.hasJinx(data,id,data.bag.toHashSet())
    }
    @JvmStatic fun chooseSplit(h:MainActivity)=with(h){
        val choices=SetupDrawCommands.variants(data)
        if(choices.size<=1)return@with
        openBottom("Choose setup split",610){l->
            val body=vertical()
            add(body,text("These are the possible starting character counts for the selected rules. Choose a distribution or let the selected tokens determine it.",13f,MUTED,false),-1,-2,8)
            add(body,pill("Follow selected tokens",data.setupTargetChoice.isEmpty()){
                SetupDrawCommands.chooseTarget(data,null);dismissUserSheet();refreshBag()
            },-1,48,7)
            for(option in choices.sortedWith(compareBy<IntArray>{it[2]}.thenBy{it[3]}.thenBy{it[1]})){
                val selected=data.setupTargetChoice==option.joinToString(",")
                val choice=vertical().apply{
                    tag="setup-split-option";isSelected=selected;isClickable=true;isFocusable=true
                    setPadding(dp(9f),dp(5f),dp(9f),dp(5f))
                    background=bg(if(selected)RAISED else SURFACE,if(selected)GOLD else LINE,12f)
                    contentDescription="Townsfolk ${option[0]}, Outsiders ${option[1]}, Minions ${option[2]}, Demons ${option[3]}, Travellers ${option[4]}"
                    setOnClickListener{SetupDrawCommands.chooseTarget(data,option);dismissUserSheet();refreshBag()}
                }
                val teams=(0..(if(option[4]>0)4 else 3)).toList()
                // Keep the actual team names intact even in a narrow inspector
                // or on a phone using larger UI scaling. The choice card is
                // one accessible touch target with independently tinted counts.
                val cols=if(sheetWidthEstimateDp()>=(if(teams.size>4)550 else 430))teams.size else 2
                for(group in teams.chunked(cols)){
                    val line=row().apply{gravity=Gravity.CENTER}
                    for(i in group){
                        val cell=text(teamLabel(i)+"  "+option[i],13f,teamColor(i),true).apply{
                            gravity=Gravity.CENTER;tag="setup-split-team-$i"
                            setSingleLine(true);h.fitLine(this,10f,13f)
                            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        }
                        line.addView(cell,LinearLayout.LayoutParams(0,maxOf(dp(36f),touchSize()/2),1f))
                    }
                    choice.addView(line,LinearLayout.LayoutParams(-1,-2))
                }
                choice.minimumHeight=touchSize();pressFeedback(choice);add(body,choice,-1,-2,5)
            }
            l.addView(scroll(body),LinearLayout.LayoutParams(-1,0,1f));add(l,pill("Done",true){dismissUserSheet()},-1,48,0)
        }
    }
    @JvmStatic fun selectLilMonsta(h:MainActivity,active:Boolean)=with(h){
        if("lilmonsta" !in data.scriptIds)return@with
        data.setupReference=if(active)"lilmonsta" else ""
        data.setupTargetChoice=""
        if(active)data.bag.removeAll{it=="lilmonsta"}
        data.save();refreshBag()
        toast(if(active)"Lil’ Monsta setup: choose an extra Minion, no Demon token." else "Ordinary Demon setup")
    }
    @JvmStatic fun render(h:MainActivity,host:LinearLayout?)=with(h){
        if(host==null)return@with
        host.removeAllViews()
        val lines=ArrayList<String>()
        for(id in LinkedHashSet(data.bag)){
            val role=data.role(id)?:continue
            for(bracket in bracketLines(role))lines.add(role.name+" · "+bracket)
        }
        lines.addAll(SetupDrawCommands.setupReview(data))
        lines.addAll(jinxWarnings(data).map{"Jinx · $it"})
        val choices=SetupDrawCommands.variants(data)
        val lilAvailable="lilmonsta" in data.scriptIds
        if(choices.isEmpty())lines.add("Conflicting setup rules: select a Storyteller-approved composition.")
        if(choices.size>1)lines.add("More than one legal starting split. Tap a count or choose a split.")
        if(lilAvailable&&data.setupReference.isEmpty())lines.add("Lil’ Monsta setup is available: the Demon token is not drawn by a player.")
        if(lines.isEmpty()){host.visibility=View.GONE;h.setupWarningButton=null;h.roleRows?.let{it.setPadding(it.paddingLeft,it.paddingTop,it.paddingRight,0)};return@with}
        host.visibility=View.VISIBLE
        val showRules=Runnable{
            openBottom("Setup warnings",610){l->
                val body=vertical()
                add(body,text("These setup rules and jinxes may change the standard distribution.",13f,MUTED,false),-1,-2,10)
                if(choices.size>1)add(body,pill("Choose setup split",true){chooseSplit(h)},-1,48,8)
                if(lilAvailable)add(body,pill(if(data.setupReference=="lilmonsta")"Leave Lil’ Monsta setup" else "Use Lil’ Monsta setup",false){
                    selectLilMonsta(h,data.setupReference!="lilmonsta");dismissUserSheet()
                },-1,48,8)
                for(line in lines){
                    val note=text(line,15f,TEXT,false).apply{setPadding(dp(6f),dp(6f),dp(6f),dp(6f));background=bg(SURFACE,LINE,8f)}
                    add(body,note,-1,-2,6)
                }
                l.addView(scroll(body),LinearLayout.LayoutParams(-1,0,1f))
                add(l,pill("Done",true){dismissUserSheet()},-1,48,0)
            }
        }
        val chip=pill(if(lines.size==1)"Setup rule" else "${lines.size} setup rules",false,showRules).apply{
            tag="setup-warning-chip";contentDescription="Read all setup rules and jinxes"
            setTextColor(GOLD);background=bg(RAISED,GOLD,14f);setPadding(dp(10f),0,dp(10f),0)
            minWidth=touchSize();minHeight=touchSize();elevation=dp(4f).toFloat();isSingleLine=true;h.fitLine(this,10f,13f)
        }
        IconGlyph.apply(chip,"triangle-alert",GOLD,17,true)
        h.setupWarningButton=chip
        host.addView(chip,LinearLayout.LayoutParams(-2,setupTouch(48)))
        // Scroll the final character row completely above the floating chip.
        h.roleRows?.let{it.setPadding(it.paddingLeft,it.paddingTop,it.paddingRight,setupTouch(48)+dp(12f))}
    }
    @JvmStatic fun ping(h:MainActivity,role:GrimoireData.Role?){
        if(role==null)return
        val lines=bracketLines(role)
        if(lines.isNotEmpty())h.toast("Setup · "+role.name+": "+lines.joinToString(" · "))
    }
}
