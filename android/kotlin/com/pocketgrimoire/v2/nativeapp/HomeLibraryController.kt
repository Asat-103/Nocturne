package com.pocketgrimoire.v2.nativeapp

import android.graphics.Color
import android.text.Layout
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import org.json.JSONArray
import com.pocketgrimoire.v2.nativeapp.MainActivity.*
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.SURFACE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.RAISED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.GOLD
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.TEXT
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.MUTED
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.LINE
import com.pocketgrimoire.v2.nativeapp.MainActivity.Companion.ON_ACCENT

/** Shared, ordered public script library, independent of the active game. */
internal object HomeLibraryController {
    @JvmStatic fun map(data:GrimoireData):LinkedHashMap<String,JSONArray?> {
        val map=LinkedHashMap<String,JSONArray?>()
        for(id in listOf("tb","bmr","snv"))map[id]=null
        for(i in 0 until data.library.length()){
            val script=data.library.optJSONArray(i)?:continue
            val title=GrimoireData.meta(script).optString("name","Custom script")
            if(!ScriptTools.sameOfficial(data,script,ScriptTools.officialEdition(title)))
                map["saved:"+GrimoireData.scriptIdentity(script)]=script
        }
        return map
    }
    @JvmStatic fun migrateKey(old:String,map:Map<String,JSONArray?>):String{
        if(old in map||!old.startsWith("saved:"))return old
        val name=GrimoireData.normalizedScriptText(old.substring(6))
        return map.entries.firstOrNull{(_,script)->script!=null&&name==GrimoireData.normalizedScriptText(GrimoireData.meta(script).optString("name"))}?.key?:old
    }
    @JvmStatic fun allKeys(data:GrimoireData):ArrayList<String>{
        val map=map(data)
        val keys=LinkedHashSet<String>()
        keys.addAll(data.scriptOrder.map{migrateKey(it,map)}.filter{it in map})
        keys.addAll(map.keys)
        data.hiddenScripts=data.hiddenScripts.map{migrateKey(it,map)}.filter{it in map}.distinct().toMutableList()
        data.scriptOrder=ArrayList(keys)
        return ArrayList(keys)
    }
    @JvmStatic fun homeKeys(data:GrimoireData):ArrayList<String> =
        allKeys(data).apply {
            removeAll(data.hiddenScripts.toSet())
            removeAll{!it.startsWith("saved:")&&!ScriptTools.officialSaved(data,it)}
        }
    @JvmStatic fun commitVisibleOrder(data:GrimoireData,moved:List<String>){
        val all=allKeys(data)
        val selected=moved.toHashSet()
        var j=0
        for(i in all.indices){
            if(j>=moved.size)break
            if(all[i] in selected)all[i]=moved[j++]
        }
        data.scriptOrder=all
        data.save()
    }
    @JvmStatic fun name(key:String,script:JSONArray?):String =
        if(script==null)GrimoireData.EDITIONS.getOrDefault(key,key) else GrimoireData.meta(script).optString("name","Custom script")

    @JvmStatic fun manage(h:MainActivity):Unit=with(h){
        openBottom("Manage scripts",680){l->
            val map=map(data)
            val keys=allKeys(data).apply{removeAll{!it.startsWith("saved:")&&!ScriptTools.officialSaved(data,it)}}
            val roomy=sheetWidthEstimateDp()>=390
            val summary=row().apply{gravity=Gravity.CENTER_VERTICAL}
            val count=text("${keys.size} saved · ${homeKeys(data).size} on Home",13f,MUTED,false)
            fitLine(count,10f,13f)
            summary.addView(count,LinearLayout.LayoutParams(0,dp(40f),1f))
            val addScript=pill("Add script",true){closeSheet();openScriptCatalogue()}
            IconGlyph.apply(addScript,"material:add",ON_ACCENT,18,true);fitLine(addScript,10f,13f)
            addScript.contentDescription="Add script"
            summary.addView(addScript,LinearLayout.LayoutParams(dp(if(roomy)120f else 110f),maxOf(dp(48f),touchSize())))
            val summaryParams=lp(-1,48).apply{height=maxOf(touchSize(),dp(48f));bottomMargin=dp(7f)}
            l.addView(summary,summaryParams)
            if(keys.isEmpty()){
                add(l,text("Save scripts from Discover to add them to your Home library.",14f,MUTED,false),-1,-2,8)
                return@openBottom
            }
            val list=ReorderLayout(h,1,if(roomy)70 else 84,true){commitVisibleOrder(data,it)}
            for(key in keys){
                val saved=map[key]
                val script=saved?:ScriptTools.officialScript(data,key)
                val name=name(key,saved)
                val item=row().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(dp(3f),dp(4f),dp(4f),dp(4f));background=bg(SURFACE,LINE,12f)}
                val hit=maxOf(dp(48f),touchSize())
                val handle=bareIcon("grip-vertical","Drag to reorder "+name){}
                item.addView(handle,LinearLayout.LayoutParams(hit,hit))
                if(roomy){
                    val art=ScriptIdentity.logo(h,name)
                    art.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    item.addView(art,lp(54,50))
                }
                val identity=vertical()
                val label=text(name,14f,TEXT,false).apply{maxLines=2;breakStrategy=Layout.BREAK_STRATEGY_SIMPLE;ellipsize=TextUtils.TruncateAt.END;contentDescription=name}
                add(identity,label,-1,-2,2)
                val initial=key !in data.hiddenScripts
                val state=text(if(initial)"Pinned to Home" else "Saved Only",11f,MUTED,false)
                fitMeasuredHeading(state,11f);state.setHorizontallyScrolling(false)
                add(identity,state,-1,24,0)
                item.addView(identity,LinearLayout.LayoutParams(0,-2,1f).apply{setMargins(dp(5f),0,dp(3f),0)})
                val eye=bareIcon(if(initial)"eye" else "eye_off","Show $name on Home"){}
                eye.isSelected=initial
                val sync=Runnable{
                    val visible=key !in data.hiddenScripts
                    eye.isSelected=visible
                    eye.background=innerActionSurface(if(visible)RAISED else Color.TRANSPARENT,if(visible)GOLD else 0,12f,4f,if(visible)GOLD else MUTED)
                    IconGlyph.apply(eye,if(visible)"eye" else "eye_off",if(visible)GOLD else MUTED,21,false)
                    eye.contentDescription=if(visible)"Hide $name from Home" else "Show $name on Home"
                    state.text=if(visible)"Pinned To Home" else "Saved Only"
                    count.text="${keys.size} saved · ${homeKeys(data).size} on Home"
                }
                sync.run()
                eye.setOnClickListener{
                    haptic()
                    if(key in data.hiddenScripts)data.hiddenScripts.remove(key)else data.hiddenScripts.add(key)
                    data.save();sync.run()
                }
                item.addView(eye,LinearLayout.LayoutParams(hit,hit).apply{leftMargin=dp(1f)})
                val more=bareIcon("ellipsis","Actions for $name"){
                    openBottom(name,295){q->
                        add(q,actionRow("share-2","Share script"){restoreParentSheet();ScriptTools.share(h,data,script)},-1,52,0)
                        actionDivider(q)
                        add(q,actionRow("trash-2","Remove From Saved"){
                            confirm("Remove $name from saved scripts?"){
                                ScriptTools.unsave(data,script);closeSheet();manage(h)
                            }
                        },-1,52,0)
                    }
                }
                item.addView(more,LinearLayout.LayoutParams(hit,hit).apply{leftMargin=dp(1f)})
                list.addTile(key,item,handle,true)
            }
            val sc=ScrollView(h).apply{isVerticalScrollBarEnabled=false;addView(list,android.widget.FrameLayout.LayoutParams(-1,-2))}
            l.addView(sc,LinearLayout.LayoutParams(-1,0,1f))
        }
        sheetBack=Runnable{showHome()}
    }
}
