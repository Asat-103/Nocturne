package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Collections
import java.util.LinkedHashMap

/** Versioned, transactional portable UI layout. Never stores game, player or device data. */
class UiPersonalization private constructor(private val prefs:SharedPreferences) {
    private var config=Config()
    private var dirty=false
    init{
        try{
            val stored=prefs.getString(KEY,"")
            if(!stored.isNullOrEmpty()){config=parse(stored);dirty=prefs.getBoolean("backup_needed",false)}
        }catch(_:Exception){} // corrupt/older preferences never rewrite unrelated data
    }

    fun moreOrder():List<String> = immutable(config.moreOrder)
    fun applyMoreOrder(order:List<String>?){val c=current();c.moreOrder=validated(order,MORE,false);commit(c,true)}
    fun infoOrder():List<String> = immutable(config.infoOrder)
    fun infoSize(id:String?):Int=config.infoSizes[id]?:defaultInfoSize(id)
    fun infoAttachRight()=config.infoAttachRight
    fun applyInfoLayout(order:List<String>?,sizes:Map<String,Int?>?)=applyInfoLayout(order,sizes,config.infoAttachRight)
    fun applyInfoLayout(order:List<String>?,sizes:Map<String,Int?>?,attachRight:Boolean){
        val c=current();c.infoOrder=validatedInfoOrder(order);c.infoSizes=validatedInfoSizes(sizes)
        if(!infoLayoutFits(c.infoOrder,c.infoSizes))throw IllegalArgumentException("Information actions need at most three rows")
        c.infoAttachRight=attachRight;commit(c,true)
    }
    fun controlOrder():List<String> = immutable(config.controls)
    fun controlSize(id:String?):Int=config.controlSizes[id]?:defaultControlSize(id)
    fun applyControls(order:List<String>?,sizes:Map<String,Int?>?)=applyControls(order,sizes,config.reminderAddRight)
    fun applyControls(order:List<String>?,sizes:Map<String,Int?>?,reminderAddRight:Boolean){
        val c=current();c.controls=validatedControlOrder(order);c.controlSizes=validatedControlSizes(sizes)
        require(c.controls.containsAll(c.controlSizes.keys)){"Unknown layout size"}
        c.reminderAddRight=reminderAddRight;commit(c,true)
    }
    fun reminderAddRight()=config.reminderAddRight
    fun reminderGutterMode()=config.reminderGutterMode
    fun reminderGutterSide()=config.reminderGutterSide
    fun reminderGutterOpen()=config.reminderGutterOpen
    fun setReminderGutter(mode:String,side:String){
        require(mode in GUTTER_MODES&&side in GUTTER_SIDES){"Invalid reminder gutter"}
        val c=current()
        if(mode!=c.reminderGutterMode)c.reminderGutterOpen=mode=="fixed"
        c.reminderGutterMode=mode;c.reminderGutterSide=side;commit(c,true)
    }
    fun setReminderGutterOpen(open:Boolean){val c=current();c.reminderGutterOpen=open;commit(c,true)}
    fun automaticTokenScale()=config.automaticTokenScale
    fun setAutomaticTokenScale(enabled:Boolean){val c=current();c.automaticTokenScale=enabled;commit(c,true)}
    fun playerOrder():List<String> = immutable(config.player)
    fun pullOrder():List<String> = immutable(config.pull)
    fun pullPositions():Map<String,Int> = immutableMap(config.pullPositions)
    fun hasCustomizedPullMembership()=config.pullExplicit
    fun setPullEnabled(id:String,enabled:Boolean){
        require(PULL_ALLOWED.contains(id)){"Invalid pull control"}
        val c=current();if(enabled&&!c.pull.contains(id))c.pull.add(id)
        else if(!enabled){c.pull.remove(id);c.pullPositions.remove(id)}
        c.pullExplicit=true;commit(c,true)
    }
    fun applyPullLayout(order:List<String>?,positions:Map<String,Int?>?)=applyPullLayout(order,positions,false)
    fun applyPullLayout(order:List<String>?,positions:Map<String,Int?>?,explicit:Boolean){
        val c=current();c.pull=validatedPull(order);c.pullPositions=validatedPositions(positions,c.pull)
        if(explicit||c.pull.toSet()!=config.pull.toSet())c.pullExplicit=true
        commit(c,true)
    }
    fun resetPullLayout(){val c=current();c.pull=ArrayList(PULL);c.pullPositions.clear();c.pullExplicit=false;commit(c,true)}
    fun playerScale(id:String?):Int=config.scale[id]?:2
    fun scriptSize(scriptKey:String?):Int=config.scriptSizes[scriptKey]?:1
    fun setScriptSize(scriptKey:String,size:Int){
        require(validScriptKey(scriptKey)&&size in 1..6){"Invalid script size"}
        val c=current();if(size==1)c.scriptSizes.remove(scriptKey) else c.scriptSizes[scriptKey]=size
        require(c.scriptSizes.size<=250){"Too many customized scripts"};commit(c,true)
    }
    fun scriptSizes():Map<String,Int> = immutableMap(config.scriptSizes)
    fun applyScriptSizes(sizes:Map<String,Int?>?){val c=current();c.scriptSizes=validatedSizes(sizes);commit(c,true)}
    fun resetScriptSizes(){val c=current();c.scriptSizes.clear();commit(c,true)}
    fun homeColumns():Int=config.homeColumns
    fun setHomeColumns(columns:Int){require(columns==0||columns in 2..5){"Invalid Home columns"};val c=current();c.homeColumns=columns;commit(c,true)}
    fun applyHomeLayout(sizes:Map<String,Int?>?,columns:Int){
        require(columns==0||columns in 2..5){"Invalid Home columns"};val c=current();c.scriptSizes=validatedSizes(sizes);c.homeColumns=columns;commit(c,true)
    }
    fun needsBackup()=dirty
    fun markExported(){if(!prefs.edit().putBoolean("backup_needed",false).commit())throw IllegalStateException("Cannot save backup status");dirty=false}
    fun setPlayerOrder(values:List<String>?){val c=current();c.player=validated(values,PLAYER,true);migrateControls(c);migrateDefaultSpacing(c);commit(c,true)}
    fun setPullOrder(values:List<String>?){val c=current();c.pull=validated(values,config.pull,false);c.pullPositions.clear();commit(c,true)}
    fun setPlayerScale(id:String,size:Int){
        require(SCALABLE.contains(id)&&size in 1..3){"Invalid control size"}
        val c=current();c.scale[id]=size;commit(c,true)
    }
    fun applyPlayerLayout(order:List<String>?,sizes:Map<String,Int?>?){
        val c=current();c.player=validated(order,PLAYER,true)
        require(sizes!=null&&sizes.keys==SCALABLE.toSet()){"Missing scale settings"}
        for(id in SCALABLE){
            val n=sizes[id];require(n!=null&&n in 1..3){"Invalid control size"};c.scale[id]=n
        }
        migrateControls(c);migrateDefaultSpacing(c);commit(c,true)
    }
    fun reset()=commit(Config(),true)
    fun toJson():String=encode(current())
    fun importJson(json:String?)=commit(parse(json),false)

    private fun current()=config.detached()
    private fun commit(c:Config,edited:Boolean){
        val json=encode(c)
        if(json==toJson()&&edited)return
        if(!prefs.edit().putString(KEY,json).putBoolean("backup_needed",edited).commit())throw IllegalStateException("Cannot save layout")
        config=c.detached();dirty=edited
    }

    private data class Config(
        var controls:MutableList<String> = ArrayList(DEFAULT_CONTROLS),
        var controlSizes:MutableMap<String,Int> = LinkedHashMap(),
        var infoOrder:MutableList<String> = defaultInfoOrder(),
        var infoSizes:MutableMap<String,Int> = LinkedHashMap(),
        var player:MutableList<String> = ArrayList(PLAYER),
        var pull:MutableList<String> = ArrayList(PULL),
        var scale:MutableMap<String,Int> = LinkedHashMap<String,Int>().apply{for(id in SCALABLE)put(id,2)},
        var scriptSizes:MutableMap<String,Int> = LinkedHashMap(),
        var pullPositions:MutableMap<String,Int> = LinkedHashMap(),
        var pullExplicit:Boolean=false,
        var reminderAddRight:Boolean=false,
        var automaticTokenScale:Boolean=true,
        var homeColumns:Int=0,
        var infoAttachRight:Boolean=false,
        var moreOrder:MutableList<String> = ArrayList(MORE),
        var reminderGutterMode:String="off",
        var reminderGutterSide:String="auto",
        var reminderGutterOpen:Boolean=false
    ){
        fun detached()=Config(ArrayList(controls),LinkedHashMap(controlSizes),ArrayList(infoOrder),LinkedHashMap(infoSizes),ArrayList(player),ArrayList(pull),LinkedHashMap(scale),LinkedHashMap(scriptSizes),LinkedHashMap(pullPositions),pullExplicit,reminderAddRight,automaticTokenScale,homeColumns,infoAttachRight,ArrayList(moreOrder),reminderGutterMode,reminderGutterSide,reminderGutterOpen)
    }

    companion object {
        private val GUTTER_MODES=listOf("off","fixed","pull")
        private val GUTTER_SIDES=listOf("auto","bottom","right","left","top")
        private val MORE=immutable(listOf("history","reference","arrangement","game","script","layout"))
        private val PLAYER=immutable(listOf("hero","name","status","show","reminders","role_actions","placement","notes","remove"))
        private val PULL=immutable(listOf("Cover","Night","Notes"))
        private val PULL_ALLOWED=immutable(listOf("Cover","Night","Notes","Show","Add","Script","Undo","More"))
        private val SCALABLE=immutable(listOf("status","show","reminders","role_actions","placement"))
        private val CONTROLS=immutable(listOf("name","shroud","ghost","alignment","show","reminders","change","swap","shown","rotate","front","back","notes"))
        private val DEFAULT_CONTROLS=immutable(listOf("name","shroud","ghost","alignment","show","divider:1","reminders","divider:2","change","swap","shown","rotate","front","back","divider:3","notes"))
        private val INFO_BROWSE=immutable(listOf("bluffs","tokens"))
        private val INFO_ACTIONS=immutable(listOf("attach","custom","character","show"))
        private const val FORMAT="nocturne-ui-layout"
        private const val KEY="configuration"
        private val DIVIDER=Regex("divider(?:-v)?:[1-6]")
        private val LOCAL=Regex("saved:local:[a-f0-9]{64}")
        private val CATALOGUE=Regex("saved:catalogue:[1-9][0-9]{0,9}:[A-Za-z0-9._-]{1,64}")
        private fun <T> immutable(v:List<T>):List<T> = Collections.unmodifiableList(ArrayList(v))
        private fun <K,V> immutableMap(v:Map<K,V>):Map<K,V> = Collections.unmodifiableMap(LinkedHashMap(v))

        @JvmStatic fun open(c:Context)=UiPersonalization(c.getSharedPreferences("nocturne_ui_personalization",Context.MODE_PRIVATE))
        @JvmStatic fun scalableIds()=SCALABLE
        @JvmStatic fun defaultMoreOrder()=MORE
        @JvmStatic fun defaultPlayerOrder()=PLAYER
        @JvmStatic fun defaultPullOrder()=PULL
        @JvmStatic fun allowedPullIds()=PULL_ALLOWED
        @JvmStatic fun defaultInfoOrder():MutableList<String> = ArrayList(INFO_BROWSE).apply{addAll(INFO_ACTIONS)}
        @JvmStatic fun infoBrowse(id:String?)=INFO_BROWSE.contains(id)
        @JvmStatic fun defaultInfoSize(id:String?)=if(infoBrowse(id)||id=="attach")4 else 1
        @JvmStatic fun legalInfoSize(id:String?,candidate:Int):Int {
            if(infoBrowse(id))return if(HomeGridPacking.spanHeight(candidate)>1)6 else 4
            if(id=="attach")return 4
            return when(HomeGridPacking.spanWidth(candidate)){3->4;2->2;else->1}
        }
        @JvmStatic fun infoLayoutFits(order:List<String>?,sizes:Map<String,Int?>?):Boolean=try{
            val ids=validatedInfoOrder(order);val spans=LinkedHashMap<String,Int>()
            val provided=sizes?:throw IllegalArgumentException("Invalid information sizes")
            for(id in ids.subList(2,6))spans[id]=if(provided.containsKey(id))provided[id]!! else defaultInfoSize(id)
            HomeGridPacking.pack(ids.subList(2,6),spans,3).rows<=3
        }catch(_:Exception){false}
        @JvmStatic fun defaultControls()=DEFAULT_CONTROLS
        @JvmStatic fun divider(id:String?)=id?.matches(DIVIDER)==true
        @JvmStatic fun verticalDivider(id:String?)=divider(id)&&id!!.startsWith("divider-v:")
        @JvmStatic fun fixedWidthControl(id:String?)=id in listOf("name","reminders","notes")
        @JvmStatic fun defaultControlSize(id:String?)=if(verticalDivider(id))5 else if(divider(id)||fixedWidthControl(id)||id=="show")4 else 1
        @JvmStatic fun validScriptKey(k:String?)=k!=null&&(k in listOf("tb","bmr","snv")||k.matches(LOCAL)||k.matches(CATALOGUE))
        @JvmStatic fun validateJson(json:String?){parse(json)}

        private fun validatedInfoOrder(order:List<String>?):MutableList<String>{
            require(order!=null&&order.size==6&&order.subList(0,2).toSet()==INFO_BROWSE.toSet()&&order.subList(2,6).toSet()==INFO_ACTIONS.toSet()){"Invalid information layout"}
            return ArrayList(order)
        }
        private fun validatedInfoSizes(sizes:Map<String,Int?>?):MutableMap<String,Int>{
            require(sizes!=null&&defaultInfoOrder().containsAll(sizes.keys)){"Invalid information sizes"}
            val out=LinkedHashMap<String,Int>()
            for((k,n) in sizes){require(n!=null&&n in 1..6&&legalInfoSize(k,n)==n){"Invalid information span"};if(n!=defaultInfoSize(k))out[k]=n}
            return out
        }
        private fun validatedControlSizes(value:Map<String,Int?>?):MutableMap<String,Int>{
            require(value!=null&&value.keys.all{it in CONTROLS||divider(it)}){"Invalid individual controls"};val out=LinkedHashMap<String,Int>()
            for((k,maybe) in value){val n=maybe!!;require(n in 1..6&&(!fixedWidthControl(k)||n==4)&&(!verticalDivider(k)||n==1||n==5)){"Invalid individual span"};if(n!=defaultControlSize(k))out[k]=n}
            return out
        }
        private fun validatedControlOrder(order:List<String>?):MutableList<String>{
            require(order!=null&&order.size in CONTROLS.size..CONTROLS.size+6&&order.toSet().size==order.size&&order.containsAll(CONTROLS)){"Invalid player layout"}
            for(id in order)require(CONTROLS.contains(id)||divider(id)){"Invalid player control"};return ArrayList(order)
        }
        private fun validated(xs:List<String>?,defaults:List<String>,fixed:Boolean):MutableList<String>{
            require(xs!=null&&xs.size==defaults.size&&xs.toSet()==defaults.toSet()){"Layout must include each control exactly once"}
            if(fixed)require(xs.first()=="hero"&&xs.last()=="remove"){"Character header and remove action remain at safe edges"}
            return ArrayList(xs)
        }
        private fun validatedPull(ids:List<String>?):MutableList<String>{
            require(ids!=null&&ids.size<=PULL_ALLOWED.size&&ids.toSet().size==ids.size&&PULL_ALLOWED.containsAll(ids)){"Invalid pull controls"}
            return ArrayList(ids)
        }
        private fun validatedPositions(positions:Map<String,Int?>?,ids:List<String>):MutableMap<String,Int>{
            require(positions!=null&&positions.size<=PULL_ALLOWED.size&&ids.containsAll(positions.keys)){"Invalid pull positions"}
            val out=LinkedHashMap<String,Int>()
            for((k,n) in positions){require(n!=null&&n in 0..4003){"Invalid pull position"};out[k]=n};return out
        }
        private fun validatedSizes(values:Map<String,Int?>?):MutableMap<String,Int>{
            require(values!=null&&values.size<=250){"Invalid script sizes"};val out=LinkedHashMap<String,Int>()
            for((k,n) in values){require(validScriptKey(k)&&n!=null&&n in 1..6){"Invalid script size"};if(n>1)out[k]=n}
            return out
        }
        private fun migrateDefaultSpacing(c:Config){
            if(c.controls==CONTROLS&&c.controlSizes.isEmpty()&&c.player==PLAYER&&c.scale.values.all{it==2})c.controls=ArrayList(DEFAULT_CONTROLS)
        }
        private fun migrateControls(c:Config){
            c.controls.clear();c.controlSizes.clear()
            for(id in c.player)when(id){
                "status"->c.controls.addAll(listOf("shroud","ghost","alignment"))
                "role_actions"->c.controls.addAll(listOf("change","swap","shown"))
                "placement"->c.controls.addAll(listOf("rotate","front","back"))
                "hero","remove"->Unit
                else->c.controls.add(id)
            }
            for(group in SCALABLE){
                if((c.scale[group]?:2)!=3)continue
                val ids=when(group){
                    "status"->listOf("shroud","ghost","alignment");"role_actions"->listOf("change","swap","shown")
                    "placement"->listOf("rotate","front","back");"show"->listOf("show");else->emptyList()
                }
                for(id in ids)c.controlSizes[id]=if(id=="show")6 else 5
            }
        }
        private fun strings(a:JSONArray):List<String>{
            val out=ArrayList<String>()
            for(i in 0 until a.length()){val v=a.get(i);if(v !is String)throw JSONException("Invalid control ID");out.add(v)}
            return out
        }
        private fun parse(src:String?):Config{
            if(src==null||src.length>32768)throw IllegalArgumentException("Invalid layout file")
            try{
                var depth=0;var inString=false;var escape=false
                for(ch in src)if(inString){if(escape)escape=false else if(ch=='\\')escape=true else if(ch=='"')inString=false}
                else if(ch=='"')inString=true else if(ch=='{'||ch=='['){if(++depth>4)throw JSONException("Layout is too deeply nested")}
                else if(ch=='}'||ch==']')depth--
                val t=JSONTokener(src);val raw=t.nextValue()
                if(raw !is JSONObject||t.nextClean().code!=0)throw JSONException("Invalid layout file")
                val o=raw;if(o.get("format")!=FORMAT||o.get("version") !is Int)throw JSONException("Unsupported layout format")
                val version=o.getInt("version");if(version !in 1..11||o.length()!=when(version){1->5;2->6;3->8;in 4..6->10;7->12;8->15;9->16;10->17;else->20})throw JSONException("Unsupported layout format")
                val c=Config()
                c.player=validated(strings(o.getJSONArray("playerOrder")),PLAYER,true)
                c.pull=if(version<3)validated(strings(o.getJSONArray("pullOrder")),PULL,false)else validatedPull(strings(o.getJSONArray("pullOrder")))
                val sizes=o.getJSONObject("playerScale")
                if(sizes.length()!=SCALABLE.size)throw JSONException("Missing scale settings")
                for(id in SCALABLE){val v=sizes.get(id);if(v !is Int||v !in 1..3)throw JSONException("Invalid control size");c.scale[id]=v}
                if(version>=2){
                    val scripts=o.getJSONObject("scriptSizes");if(scripts.length()>250)throw JSONException("Too many customized scripts")
                    val keys=scripts.keys();while(keys.hasNext()){
                        val key=keys.next();val v=scripts.get(key);if(!validScriptKey(key)||v !is Int||v !in 1..6)throw JSONException("Invalid script size")
                        if(v>1)c.scriptSizes[key]=v
                    }
                }
                if(version>=3){
                    val anchors=o.getJSONObject("pullPositions")
                    if(o.get("pullExplicit") !is Boolean)throw JSONException("Invalid pull membership")
                    c.pullExplicit=o.getBoolean("pullExplicit")
                    if(!c.pullExplicit&&c.pull.toSet()!=PULL.toSet())throw JSONException("Invalid default pull membership")
                    val pos=LinkedHashMap<String,Int>();val keys=anchors.keys()
                    while(keys.hasNext()){val k=keys.next();val n=anchors.get(k);if(n !is Int)throw JSONException("Invalid pull position");if(version<4&&n>1000)throw JSONException("Invalid legacy pull position");pos[k]=n}
                    c.pullPositions=validatedPositions(pos,c.pull)
                }
                if(version>=4){
                    c.controls=if(version>=5)validatedControlOrder(strings(o.getJSONArray("controlOrder")))else validated(strings(o.getJSONArray("controlOrder")),CONTROLS,false)
                    val individual=o.getJSONObject("controlSizes");val spans=LinkedHashMap<String,Int>();val keys=individual.keys()
                    while(keys.hasNext()){val key=keys.next();val n=individual.get(key);if(n !is Int)throw JSONException("Invalid individual span");spans[key]=n}
                    c.controlSizes=validatedControlSizes(spans);if(!c.controls.containsAll(c.controlSizes.keys))throw JSONException("Unknown layout size")
                }else migrateControls(c)
                if(version<6)migrateDefaultSpacing(c)
                if(version>=7){
                    c.infoOrder=validatedInfoOrder(strings(o.getJSONArray("infoOrder")))
                    val rawInfo=o.getJSONObject("infoSizes");val info=LinkedHashMap<String,Int>();val ids=rawInfo.keys()
                    while(ids.hasNext()){val k=ids.next();val n=rawInfo.get(k);if(n !is Int)throw JSONException("Invalid information size");info[k]=n}
                    c.infoSizes=validatedInfoSizes(info);if(!infoLayoutFits(c.infoOrder,c.infoSizes))throw JSONException("Information actions need at most three rows")
                }
                if(version>=8){
                    if(o.opt("reminderAddRight") !is Boolean||o.opt("automaticTokenScale") !is Boolean)throw JSONException("Invalid layout options")
                    c.reminderAddRight=o.getBoolean("reminderAddRight");c.automaticTokenScale=o.getBoolean("automaticTokenScale")
                    val columns=o.get("homeColumns");if(columns !is Int||columns!=0&&columns !in 2..5)throw JSONException("Invalid Home columns");c.homeColumns=columns
                }
                if(version>=9){
                    if(o.opt("infoAttachRight") !is Boolean)throw JSONException("Invalid attachment placement")
                    c.infoAttachRight=o.getBoolean("infoAttachRight")
                }
                if(version>=10)c.moreOrder=validated(strings(o.getJSONArray("moreOrder")),MORE,false)
                if(version>=11){
                    val mode=o.get("reminderGutterMode");val side=o.get("reminderGutterSide");val opened=o.get("reminderGutterOpen")
                    if(mode !is String||mode !in GUTTER_MODES||side !is String||side !in GUTTER_SIDES||opened !is Boolean)throw JSONException("Invalid reminder gutter")
                    c.reminderGutterMode=mode;c.reminderGutterSide=side;c.reminderGutterOpen=opened
                }
                return c
            }catch(e:Exception){throw IllegalArgumentException("Invalid Nocturne UI layout",e)}
        }
        private fun encode(c:Config):String=try{
            val gutter=c.reminderGutterMode!="off"||c.reminderGutterSide!="auto"||c.reminderGutterOpen
            val more=gutter||c.moreOrder!=MORE
            val extended=more||c.infoAttachRight||c.homeColumns!=0||c.reminderAddRight||!c.automaticTokenScale||c.controls.any(::verticalDivider)||c.controlSizes.keys.any(::divider)
            val o=JSONObject().put("format",FORMAT).put("version",if(gutter)11 else if(more)10 else if(c.infoAttachRight)9 else if(extended)8 else 7).put("playerOrder",JSONArray(c.player)).put("pullOrder",JSONArray(c.pull))
            val s=JSONObject();for(id in SCALABLE)s.put(id,c.scale[id]);o.put("playerScale",s)
            val scripts=JSONObject();for(key in c.scriptSizes.keys.sorted())scripts.put(key,c.scriptSizes[key]);o.put("scriptSizes",scripts)
            val positions=JSONObject();for(id in PULL_ALLOWED)if(c.pullPositions.containsKey(id))positions.put(id,c.pullPositions[id]);o.put("pullPositions",positions);o.put("pullExplicit",c.pullExplicit)
            o.put("controlOrder",JSONArray(c.controls));val cs=JSONObject();for(id in CONTROLS+c.controlSizes.keys.filter(::divider).sorted())if(c.controlSizes.containsKey(id))cs.put(id,c.controlSizes[id]);o.put("controlSizes",cs)
            o.put("infoOrder",JSONArray(c.infoOrder));val info=JSONObject();for(id in defaultInfoOrder())if(c.infoSizes.containsKey(id))info.put(id,c.infoSizes[id]);o.put("infoSizes",info)
            if(extended){o.put("reminderAddRight",c.reminderAddRight);o.put("automaticTokenScale",c.automaticTokenScale);o.put("homeColumns",c.homeColumns)}
            if(c.infoAttachRight||more)o.put("infoAttachRight",c.infoAttachRight)
            if(more)o.put("moreOrder",JSONArray(c.moreOrder))
            if(gutter)o.put("reminderGutterMode",c.reminderGutterMode).put("reminderGutterSide",c.reminderGutterSide).put("reminderGutterOpen",c.reminderGutterOpen)
            o.toString()
        }catch(e:JSONException){throw AssertionError(e)}
    }
}
