package com.pocketgrimoire.v2.nativeapp

import org.json.JSONArray
import org.json.JSONObject
import java.util.LinkedHashMap
import kotlin.math.floor

/**
 * Two intentional validation boundaries, matching the existing V1 contract:
 * persisted local saves permit missing legacy fields but reject impossible
 * shapes before hydration/quarantine; imported backups require the complete
 * structural, catalogue and draw invariants. Neither path mutates the model.
 */
object GameBackupValidator {
    private val unsafeKeys=setOf("__proto__","prototype","constructor")
    private val roleId=Regex("[A-Za-z0-9_:-]{1,120}")
    private val uid=Regex("[A-Za-z0-9_-]{1,120}")
    private val nightKey=Regex("[0-9]{1,5}")
    private val playerTeams=setOf("townsfolk","outsider","minion","demon","traveller")
    private val allTeams=playerTeams+setOf("fabled","loric")
    private val themes=setOf("light","dark","midnight","dim","system")
    private val arrangements=setOf("circle","horseshoe","columns")

    private fun check(ok:Boolean,msg:String){if(!ok)throw IllegalArgumentException(msg)}
    private fun string(v:Any?,max:Int)=v is String&&v.length<=max
    private val artworkId=Regex("[a-z0-9_-]{1,40}")
    private fun infoArtworkId(v:Any?)=v is String&&artworkId.matches(v)
    private fun integer(v:Any?,min:Int,max:Int):Boolean {
        if(v !is Number)return false
        val n=v.toDouble()
        return n>=min&&n<=max&&floor(n)==n
    }
    private fun validId(v:Any?)=v is String&&roleId.matches(v)&&v !in unsafeKeys
    private fun strings(a:JSONArray?)=if(a==null)emptyList() else (0 until a.length()).mapNotNull { a.opt(it) as? String }
    private fun sameBag(a:JSONArray,b:JSONArray)=strings(a).sorted()==strings(b).sorted()
    private fun safeTree(value:Any?,depth:Int){
        check(depth<28,"Backup nesting too deep")
        when(value){
            is JSONObject -> for(key in value.keys()){
                check(key !in unsafeKeys,"Unsafe backup key")
                safeTree(value.opt(key),depth+1)
            }
            is JSONArray -> for(i in 0 until value.length())safeTree(value.opt(i),depth+1)
        }
    }

    @JvmStatic fun validateStoredShape(saved:JSONObject){
        if(saved.has("version"))check(integer(saved.opt("version"),0,1),"Unsupported stored version")
        storedGameShape(saved)
        for(k in listOf("library","archives","customInfo","customReminders","scriptOrder",
            "hiddenScripts","quickTools","homeTabOrder","hiddenHomeTabs","infoTokenOrder"))storedArray(saved,k)
        storedElements(saved,"library",JSONArray::class.java)
        storedElements(saved,"archives",JSONObject::class.java)
        storedElements(saved,"customInfo",JSONArray::class.java)
        storedElements(saved,"customReminders",JSONObject::class.java)
        saved.optJSONArray("archives")?.let { a ->
            for(i in 0 until a.length())storedGameShape(a.optJSONObject(i)!!)
        }
    }
    private fun storedArray(o:JSONObject,k:String){
        if(o.has(k))check(o.opt(k) is JSONArray,"Invalid stored collection")
    }
    private fun storedObject(o:JSONObject,k:String){
        if(o.has(k))check(o.opt(k) is JSONObject,"Invalid stored object")
    }
    private fun storedElements(o:JSONObject,k:String,type:Class<*>){
        o.optJSONArray(k)?.let { a ->
            for(i in 0 until a.length())check(type.isInstance(a.opt(i)),"Invalid stored collection item")
        }
    }
    private fun storedGameShape(o:JSONObject){
        for(k in listOf("players","publicScript","scriptIds","bag","drawOrder","drawSlots",
            "seats","orphan","bluffs","bluffSets","fabled","roster","supplementalRoles","unseatedTokens"))storedArray(o,k)
        for(k in listOf("nightDone","bluffGroups","supportPositions","disguises",GameDuration.KEY))storedObject(o,k)
        storedElements(o,"players",JSONObject::class.java)
        storedElements(o,"orphan",JSONObject::class.java)
        storedElements(o,"unseatedTokens",JSONObject::class.java)
        validateUnseated(o,null)
        storedElements(o,"supplementalRoles",JSONObject::class.java)
        if(o.has("supplementalRoles"))supplemental(o)
        storedElements(o,"bluffSets",JSONObject::class.java)
        o.optJSONArray("players")?.let{ p-> for(i in 0 until p.length()){
            val player=p.optJSONObject(i)!!
            storedArray(player,"reminders");storedArray(player,"history")
            storedElements(player,"reminders",JSONObject::class.java)
        }}
    }

    @JvmStatic fun validateBackup(data:GrimoireData, input:JSONObject?){
        safeTree(input,0)
        check(input!=null&&input.optInt("version",-1)==1,"Unsupported backup format")
        val o=input!!
        validateGame(data,o)
        val archives=o.optJSONArray("archives")
        val library=o.optJSONArray("library")
        val info=o.optJSONArray("customInfo")
        val reminders=o.optJSONArray("customReminders")
        check(archives!=null&&archives.length()<=12&&library!=null&&library.length()<=500&&
            info!=null&&info.length()<=1000&&reminders!=null&&reminders.length()<=1000,"Invalid backup collections")
        for(i in 0 until archives!!.length()){
            val archived=archives.optJSONObject(i)
            check(archived!=null,"Invalid archived game");validateGame(data,archived!!)
        }
        for(i in 0 until library!!.length())data.normalizePublic(library.optJSONArray(i))
        for(i in 0 until info!!.length()){
            val token=info.optJSONArray(i)
            // Legacy cards have 2 or 3 entries. New cards add stable, path-safe
            // artwork IDs for both faces (unknown future IDs render as automatic).
            val shape=token!=null&&(token.length()==2||
                (token.length()==3&&integer(token.opt(2),0,7))||
                (token.length()==5&&integer(token.opt(2),0,7)&&infoArtworkId(token.opt(3))&&infoArtworkId(token.opt(4))))
            check(shape&&string(token!!.opt(0),500)&&string(token.opt(1),500),"Invalid information token")
        }
        for(i in 0 until reminders!!.length()){
            val r=reminders.optJSONObject(i)
            check(r!=null&&string(r.opt("text"),500),"Invalid custom reminder")
        }
        validatePreferences(o)
    }
    private fun validatePreferences(o:JSONObject){
        if(o.has("infoTokenOrder")){
            val order=o.optJSONArray("infoTokenOrder")
            check(order!=null&&order.length()<=1010&&strings(order).size==order.length()&&strings(order).toSet().size==order.length()&&strings(order).all{Regex("(builtin|custom):[0-9]{1,4}").matches(it)},"Invalid information token order")
        }
        if(o.has("uiScale"))check(integer(o.opt("uiScale"),80,140),"Invalid UI scale")
        if(o.has("theme"))check(o.optString("theme") in themes,"Invalid theme")
        if(o.has("accent"))check(AppearanceDesign.accentValid(o.optString("accent")),"Invalid accent")
        if(o.has("backgroundPalette"))check(o.opt("backgroundPalette") is String&&AppearanceDesign.backgroundValid(o.optString("backgroundPalette")),"Invalid background palette")
        if(o.has("surfaceTexture"))check(o.opt("surfaceTexture") is String&&AppearanceDesign.textureValid(o.optString("surfaceTexture")),"Invalid surface texture")
        for(k in listOf("textureIntensity","velvetIntensity","parchmentIntensity","calfskinIntensity"))
            if(o.has(k))check(integer(o.opt(k),0,100),"Invalid texture intensity")
        if(o.has("coverLook"))check(o.opt("coverLook") is String&&GrimCoverArtwork.valid(o.optString("coverLook")),"Invalid cover look")
        val optionalPreferences=linkedMapOf("privacyProtection" to "Invalid privacy preference",
            "verticalInfoTokens" to "Invalid info layout preference","infoLayoutChosen" to "Invalid explicit info layout preference",
            "homebrewDiscovery" to "Invalid homebrew preference")
        for((key,msg) in optionalPreferences)if(o.has(key))check(o.opt(key) is Boolean,msg)
        for(k in listOf("haptics","reduceMotion","showSeats","showNames","showFirst","showOther"))
            check(o.opt(k) is Boolean,"Invalid preference $k")
        for(k in listOf("skullArtwork","scriptLogoShimmer","grayscaleIcons","showDeadNight","townsEnabled"))
            if(o.has(k))check(o.opt(k) is Boolean,"Invalid preference $k")
        if(o.has("homeTabOrder")){
            val a=o.optJSONArray("homeTabOrder")
            check(a!=null&&a.length()<=6&&strings(a).size==a.length(),"Invalid home tab order")
        }
        if(o.has("hiddenHomeTabs")){
            val a=o.optJSONArray("hiddenHomeTabs")
            check(a!=null&&a.length()<=4&&strings(a).size==a.length(),"Invalid hidden home tabs")
        }
        if(o.has("exploreSort"))check(integer(o.opt("exploreSort"),0,3),"Invalid Explore sort")
        if(o.has("exploreView"))check(integer(o.opt("exploreView"),0,2),"Invalid Explore layout")
        if(o.has("reminderGridSize"))check(integer(o.opt("reminderGridSize"),0,2),"Invalid reminder grid size")
        if(o.has("pdfTheme"))check(o.opt("pdfTheme") is String&&o.optString("pdfTheme") in setOf("light","dark","amoled"),"Invalid PDF theme")
        if(o.has("pdfStyle"))check(o.opt("pdfStyle") is String&&o.optString("pdfStyle") in setOf("simple","fancy"),"Invalid PDF style")
        if(o.has("pdfOutput"))check(o.opt("pdfOutput") is String&&o.optString("pdfOutput") in PdfExportOptions.OUTPUTS,"Invalid PDF output")
        if(o.has("cornerStyle"))check(o.opt("cornerStyle") is String&&CornerStyles.valid(o.optString("cornerStyle")),"Invalid corner style")
        check(o.optString("arrangeMode") in arrangements&&o.optString("theme") in themes,"Invalid display preferences")
    }

    /** A validated script provides only the authoritative role-team lookup needed below. */
    private fun catalogue(data:GrimoireData,source:JSONArray,ids:JSONArray):Map<String,String>{
        val normalized=data.normalizePublic(source)
        val teams=LinkedHashMap<String,String>()
        for((id,role) in data.official)teams[id]=role.team
        val listed=HashSet<String>()
        for(i in 1 until normalized.length()){
            val v=normalized.opt(i); val id=GrimoireData.idOf(v)
            check(validId(id),"Invalid role ID");listed.add(id)
            if(v is JSONObject){
                val raw=data.official[id]?.raw?.let{JSONObject(it.toString())}?:JSONObject()
                for(k in v.keys())raw.put(k,v.opt(k))
                val roleTeam=raw.optString("team")
                check(roleTeam in allTeams,"Invalid role team");teams[id]=roleTeam
            }
        }
        val seen=HashSet<String>()
        for(i in 0 until ids.length())check(validId(ids.opt(i))&&ids.optString(i) in listed&&seen.add(ids.optString(i)),"Invalid script roles")
        check(seen==listed,"Script metadata/role mismatch")
        return teams
    }

    private fun supplemental(o:JSONObject):Map<String,String>{
        val roles=o.optJSONArray("supplementalRoles")?:return emptyMap()
        check(roles.length()<=OfficialReleaseCatalog.MAX_ROLES,"Too many supplemental characters")
        val result=LinkedHashMap<String,String>()
        for(i in 0 until roles.length()){
            val raw=roles.optJSONObject(i)?:throw IllegalArgumentException("Invalid supplemental character")
            val role=try{OfficialReleaseCatalog.role(raw)}catch(e:Exception){throw IllegalArgumentException("Invalid supplemental character",e)}
            val id=role.getString("id");val team=role.getString("team")
            check(result.put(id,team)==null,"Duplicate supplemental role")
        }
        return result
    }
    private fun validateGame(data:GrimoireData,o:JSONObject){
        if(o.has(GameDuration.KEY))check(GameDuration.valid(o.optJSONObject(GameDuration.KEY)),"Invalid game duration")
        val source=o.optJSONArray("publicScript");val ids=o.optJSONArray("scriptIds")
        val players=o.optJSONArray("players");val bag=o.optJSONArray("bag")
        val order=o.optJSONArray("drawOrder");val names=o.optJSONArray("seats")
        val orphan=o.optJSONArray("orphan");val bluffs=o.optJSONArray("bluffs");val supports=o.optJSONArray("fabled")
        check(source!=null&&ids!=null&&players!=null&&bag!=null&&order!=null&&names!=null&&orphan!=null&&
            bluffs!=null&&supports!=null&&players.length()<=20&&bag.length()<=20&&order.length()<=20&&
            names.length()<=20&&bluffs.length()<=3&&supports.length()<=250&&orphan.length()<=1000,"Invalid game collections")
        check(string(o.opt("edition"),120)&&string(o.opt("scriptName"),1000)&&string(o.opt("notes"),500000),"Invalid game text")
        val catalogue=LinkedHashMap(catalogue(data,source!!,ids!!))
        for((id,team) in supplemental(o))if(id !in catalogue)catalogue[id]=team
        check(integer(o.opt("count"),5,20)&&integer(o.opt("day"),1,10000)&&o.optString("phase") in setOf("day","night"),"Invalid game phase or count")
        val count=o.optInt("count")
        val p=players!!;val b=bag!!;val d=order!!;val n=names!!
        for(i in 0 until n.length())check(string(n.opt(i),1000),"Invalid seat name")
        check(b.length()<=count,"Bag exceeds seat count")
        if(b.length()>0)check(n.length()==count,"Bag requires complete seat list")
        for(q in listOf(b,d))for(i in 0 until q.length())
            check(validId(q.opt(i))&&catalogue[q.optString(i)] in playerTeams,"Unknown or non-player bag role")
        for(k in listOf("drawActive","covered","allowDuplicates"))check(o.opt(k) is Boolean,"Invalid game switch")
        if(o.has("manualDraw"))check(o.opt("manualDraw") is Boolean,"Invalid draw mode")
        if(!o.optBoolean("allowDuplicates"))check(strings(b).toSet().size==b.length(),"Duplicate bag token without override")
        if(o.has("outsiderAdjust"))check(integer(o.opt("outsiderAdjust"),-3,3),"Invalid setup adjustment")
        if(o.has("setupTargetChoice")){
            val raw=o.opt("setupTargetChoice")
            val values=(raw as? String)?.split(",")?.mapNotNull{it.toIntOrNull()}
            check(values!=null&&values.size==5&&values.all{it in 0..20}&&values.sum() in 5..20,"Invalid setup choice")
        }
        if(o.has("setupReference"))check(o.opt("setupReference")=="lilmonsta"&&catalogue["lilmonsta"]=="demon","Invalid setup reference")
        if(o.has("arrangeFirst"))check(integer(o.opt("arrangeFirst"),0,19),"Invalid first seat position")
        if(o.has("arrangeStretchX"))check(integer(o.opt("arrangeStretchX"),60,100),"Invalid horizontal arrangement stretch")
        if(o.has("arrangeStretchY"))check(integer(o.opt("arrangeStretchY"),60,100),"Invalid vertical arrangement stretch")
        if(o.has("arrangeSpacing"))check(integer(o.opt("arrangeSpacing"),70,100),"Invalid seat spacing")

        val roster=o.optJSONArray("roster")
        if(o.has("roster")){
            check(roster!=null&&roster.length()==p.length(),"Incomplete player roster")
            for(i in 0 until p.length()){
                val player=p.optJSONObject(i)
                check(player!=null&&roster!!.optString(i)==player.optString("uid"),"Player roster mismatch")
            }
        }
        // Direct-add draft has verified roster and empty draw order; old dealt bag must be complete.
        if(p.length()>0&&b.length()>0&&(d.length()>0||roster==null))
            check((roster!=null||p.length()>=count)&&b.length()==count&&d.length()==count&&sameBag(d,b)&&!o.optBoolean("drawActive"),"Incomplete dealt game")

        val playerIds=HashSet<String>(); val reminderIds=HashSet<String>()
        for(i in 0 until p.length())validatePlayer(p.optJSONObject(i),catalogue,playerIds,reminderIds)
        if(o.has("tokenSize"))check(integer(o.opt("tokenSize"),20,160)&&integer(o.opt("reminderSize"),60,140),"Invalid token scaling")
        validateBluffGroups(o,catalogue)
        for(i in 0 until orphan!!.length())validateReminder(orphan.optJSONObject(i),catalogue,reminderIds)
        for(i in 0 until bluffs!!.length())check(catalogue[bluffs.optString(i)] in setOf("townsfolk","outsider"),"Invalid demon bluff")
        validateSupports(o,supports!!,catalogue)
        validateUnseated(o,catalogue)
        val dis=o.optJSONObject("disguises");val night=o.optJSONObject("nightDone")
        check(dis!=null&&night!=null,"Invalid private setup/progress")
        for(k in dis!!.keys())check(catalogue.containsKey(k)&&catalogue.containsKey(dis.optString(k)),"Unknown false role")
        for(k in night!!.keys())check(nightKey.matches(k)&&night.optJSONObject(k)!=null,"Invalid night checklist")
        validateDraw(o,p,b,d,n,count,catalogue)
    }
    private fun validatePlayer(q:JSONObject?,catalogue:Map<String,String>,players:MutableSet<String>,reminders:MutableSet<String>){
        check(q!=null&&uid.matches(q.optString("uid"))&&players.add(q.optString("uid"))&&string(q.opt("name"),1000)&&
            catalogue[q.optString("roleId")] in playerTeams&&catalogue[q.optString("perceived")] in playerTeams&&
            q.optString("alignment") in setOf("good","evil")&&q.opt("dead") is Boolean&&q.opt("ghost") is Boolean&&
            string(q.opt("notes"),500000),"Invalid player record")
        validatePosition(q!!)
        val tokens=q.optJSONArray("reminders");val history=q.optJSONArray("history")
        check(tokens!=null&&history!=null&&tokens.length()<=1000&&history.length()<=1000,"Invalid player token history")
        for(i in 0 until history!!.length())check(catalogue.containsKey(history.optString(i)),"Invalid role history")
        for(i in 0 until tokens!!.length())validateReminder(tokens.optJSONObject(i),catalogue,reminders)
    }
    private fun validateBluffGroups(o:JSONObject,catalogue:Map<String,String>){
        if(o.has("bluffSets")){
            val ordered=o.optJSONArray("bluffSets")
            check(ordered!=null&&ordered.length()<=40,"Invalid bluff sets")
            val guids=HashSet<String>();val names=HashSet<String>()
            for(i in 0 until ordered!!.length()){
                val g=ordered.optJSONObject(i)
                check(g!=null&&uid.matches(g.optString("uid"))&&guids.add(g.optString("uid"))&&string(g.opt("label"),80)&&
                    g.optString("label").trim().isNotEmpty()&&names.add(g.optString("label")),"Invalid bluff set identity")
                val roles=g!!.optJSONArray("roleIds")
                check(roles!=null&&roles.length()<=20,"Invalid bluff set roles")
                for(j in 0 until roles!!.length())check(catalogue[roles.optString(j)] in playerTeams,"Invalid bluff set role")
            }
        }
        if(o.has("bluffGroups")){
            val groups=o.optJSONObject("bluffGroups")
            check(groups!=null&&groups.length()<=40,"Invalid bluff groups")
            for(name in groups!!.keys()){
                val roles=groups.optJSONArray(name)
                check(name.trim().isNotEmpty()&&name.length<=80&&roles!=null&&roles.length()<=20,"Invalid bluff group")
                for(j in 0 until roles!!.length())check(catalogue[roles.optString(j)] in playerTeams,"Invalid bluff role")
            }
        }
    }
    private fun validateUnseated(o:JSONObject,catalogue:Map<String,String>?){
        if(!o.has("unseatedTokens"))return
        val tokens=o.optJSONArray("unseatedTokens")
        check(tokens!=null&&tokens.length()<=50,"Invalid unseated tokens")
        val used=HashSet<String>()
        for(i in 0 until tokens!!.length()){
            val token=tokens.optJSONObject(i)
            check(token!=null&&uid.matches(token.optString("uid"))&&used.add(token.optString("uid"))&&validId(token.opt("roleId"))&&token.optString("alignment") in setOf("good","evil","neutral"),"Invalid unseated token")
            if(catalogue!=null){
                val team=catalogue[token!!.optString("roleId")]
                check(team in playerTeams&&(team=="traveller"||token.optString("alignment")!="neutral"),"Unknown unseated character")
            }
            validatePosition(token!!)
        }
    }
    private fun validateSupports(o:JSONObject,supports:JSONArray,catalogue:Map<String,String>){
        if(o.has("supportPositions")){
            val positions=o.optJSONObject("supportPositions")
            check(positions!=null&&positions.length()<=250,"Invalid support positions")
            val known=strings(supports).toSet()
            for(id in positions!!.keys()){
                val pos=positions.optJSONObject(id)
                check(id in known&&pos!=null,"Unknown support token")
                validatePosition(pos!!)
            }
        }
        for(i in 0 until supports.length())check(catalogue[supports.optString(i)] in setOf("fabled","loric"),"Invalid support role")
    }
    private fun validateDraw(o:JSONObject,p:JSONArray,b:JSONArray,d:JSONArray,n:JSONArray,count:Int,catalogue:Map<String,String>){
        check(integer(o.opt("drawIndex"),0,20),"Invalid draw index")
        if(o.has("drawChosen"))check(o.opt("drawChosen") is Boolean,"Invalid chosen draw state")
        if(o.has("drawSlots")){
            val slots=o.optJSONArray("drawSlots")
            check(slots!=null&&slots.length()<=20,"Invalid draw slots")
            val numbers=HashSet<Int>()
            for(i in 0 until slots!!.length())check(integer(slots.opt(i),1,slots.length())&&numbers.add(slots.optInt(i)),"Invalid numbered draw slot")
            if(o.optBoolean("drawActive")&&!o.optBoolean("manualDraw")){
                val hidden=(0 until d.length()).count { catalogue[d.optString(it)]?.let { team->team!="traveller" }==true }
                check(slots.length()==hidden&&o.optInt("drawIndex")<=hidden&&(!o.optBoolean("drawChosen")||o.optInt("drawIndex")<hidden),"Invalid active draw slot state")
                for(i in 0 until d.length()){
                    val role=catalogue[d.optString(i)]
                    check(role!=null&&(if(i<hidden)role!="traveller" else role=="traveller"),"Traveller in hidden draw order")
                }
            }
        }
        if(o.optBoolean("drawActive"))check(p.length()==0&&d.length()==b.length()&&sameBag(d,b)&&
            d.length()==count&&o.optInt("drawIndex")<=d.length()&&n.length()==count,"Invalid interrupted draw")
    }
    private fun validatePosition(o:JSONObject){
        if(o.has("x")||o.has("y"))
            check(o.opt("x") is Number&&o.opt("y") is Number&&o.optDouble("x") in 0.0..1.0&&o.optDouble("y") in 0.0..1.0,"Invalid token position")
        if(o.has("rotation"))check(integer(o.opt("rotation"),0,359),"Invalid rotation")
        if(o.has("z"))check(integer(o.opt("z"),0,1000000),"Invalid stacking order")
    }
    private fun validateReminder(r:JSONObject?,catalogue:Map<String,String>,used:MutableSet<String>){
        check(r!=null&&string(r.opt("text"),1000)&&uid.matches(r.optString("uid"))&&used.add(r.optString("uid"))&&
            (r.optString("roleId").isEmpty()||catalogue.containsKey(r.optString("roleId")))&&r.opt("color") is Number,"Invalid reminder token")
        if(r!!.has("autoDisguise"))check(r.opt("autoDisguise") is Boolean,"Invalid reminder source")
        validatePosition(r)
    }
}
