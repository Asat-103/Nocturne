package com.pocketgrimoire.v2.nativeapp

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONException
import java.io.IOException
import java.util.Collections
import java.util.UUID

/**
 * JVM-compatible native game state facade. Mutable fields are a deliberate
 * compatibility boundary for existing Android views, not Kotlin-owned domain
 * policy. Codec, validation, persistence, catalogue, artwork and setup policy
 * are separate, independently tested implementations.
 */
class GrimoireData(@JvmField val context:Context) {
    class Role(@JvmField val raw:JSONObject) {
        @JvmField val id=raw.optString("id")
        @JvmField val name=raw.optString("name",id)
        @JvmField val team=raw.optString("team")
        @JvmField val edition=raw.optString("edition","custom")
        @JvmField val ability=raw.optString("ability")
        @JvmField val first=if(raw.isNull("firstNightReminder"))"" else raw.optString("firstNightReminder")
        @JvmField val other=if(raw.isNull("otherNightReminder"))"" else raw.optString("otherNightReminder")
        @JvmField val reminders=(strings(raw.optJSONArray("reminders"))+strings(raw.optJSONArray("remindersGlobal"))).toMutableList()
        @JvmField val setup=raw.optBoolean("setup")
        fun evil()=team=="demon"||team=="minion"
    }
    class Reminder {
        @JvmField var uid=""
        @JvmField var text=""
        @JvmField var roleId=""
        @JvmField var color=0
        @JvmField var autoDisguise=false
        @JvmField var inGutter=false
        @JvmField var gutterX=Float.NaN
        @JvmField var gutterY=Float.NaN
        @JvmField var x=Float.NaN
        @JvmField var y=Float.NaN
        constructor(t:String,r:String,c:Int){uid=UUID.randomUUID().toString();text=t;roleId=r;color=c}
        constructor(o:JSONObject){GameSnapshot.readReminderInto(this,o)}
        fun json()=GameSnapshot.writeReminder(this)
    }
    /** A Storyteller-only physical character face, not a seat or assignment. */
    class UnseatedToken(@JvmField val roleId:String,@JvmField var alignment:String) {
        @JvmField var uid=UUID.randomUUID().toString()
        @JvmField var x=Float.NaN
        @JvmField var y=Float.NaN
    }
    class Player {
        @JvmField var uid=""
        @JvmField var name=""
        @JvmField var roleId=""
        @JvmField var perceived=""
        @JvmField var alignment=""
        @JvmField var notes=""
        @JvmField var dead=false
        @JvmField var ghost=false
        @JvmField var x=Float.NaN
        @JvmField var y=Float.NaN
        @JvmField var rotation=0
        @JvmField var z=0
        @JvmField var reminders:MutableList<Reminder> = ArrayList()
        @JvmField var history:MutableList<String> = ArrayList()
        constructor(n:String,r:String,p:String,evil:Boolean) {
            uid=UUID.randomUUID().toString();name=n;roleId=r;perceived=p
            alignment=if(evil)"evil" else "good"
        }
        constructor(o:JSONObject){GameSnapshot.readPlayerInto(this,o)}
        fun json()=GameSnapshot.writePlayer(this)
    }
    @JvmField val roles:MutableMap<String,Role> = LinkedHashMap()
    @JvmField val official:MutableMap<String,Role> = LinkedHashMap()
    /** IDs outside the shipped baseline are kept as full public definitions in save payloads. */
    @JvmField val downloadedOfficial=LinkedHashSet<String>()
    @JvmField val supplementalRoleIds=LinkedHashSet<String>()
    @JvmField val firstNight:MutableList<String>
    @JvmField val otherNight:MutableList<String>
    @JvmField val jinxes:JSONArray
    @JvmField var onSaved:Runnable?=null
    private val roleRepository=RoleRepository(context)
    private val stateStore=StatePersistence(context.getSharedPreferences("pg_native_v2",Context.MODE_PRIVATE))
    private var initializing=false
    private var duration=GameDuration.draft()
    private val boardHistory=BoardHistory()
    private val bluffIds:MutableMap<String,String> = LinkedHashMap()

    @JvmField var edition="tb"
    @JvmField var scriptName="Trouble Brewing"
    @JvmField var phase="night"
    @JvmField var notes=""
    @JvmField var arrangeMode="circle"
    @JvmField var arrangeFirst=0
    @JvmField var arrangeStretchX=100
    @JvmField var arrangeStretchY=100
    @JvmField var arrangeSpacing=100
    @JvmField var pickerView=0
    @JvmField var splitExpanded=true
    @JvmField var scriptOrder:MutableList<String> = ArrayList()
    @JvmField var hiddenScripts:MutableList<String> = ArrayList()
    @JvmField var quickTools:MutableList<String> = arrayListOf("Show","Add","More")
    @JvmField var tokenSize=100
    @JvmField var reminderSize=100
    @JvmField var bluffGroups:MutableMap<String,MutableList<String>> = LinkedHashMap()
    @JvmField var supportPositions:MutableMap<String,FloatArray> = LinkedHashMap()
    @JvmField var count=7
    @JvmField var day=1
    @JvmField var drawIndex=0
    @JvmField var outsiderAdjust=0
    @JvmField var setupTargetChoice=""
    @JvmField var setupReference=""
    @JvmField var drawSlots:MutableList<Int> = ArrayList()
    @JvmField var drawChosen=false
    @JvmField var coverLook=GrimCoverArtwork.DEFAULT
    @JvmField var covered=false
    @JvmField var drawActive=false
    @JvmField var drawRevealed=false
    @JvmField var manualDraw=false
    @JvmField var haptics=true
    @JvmField var reduceMotion=false
    @JvmField var showSeats=false
    @JvmField var showDeadNight=true
    @JvmField var showNames=true
    @JvmField var showFirst=true
    @JvmField var showOther=true
    @JvmField var allowDuplicates=false
    @JvmField var theme="dark"
    @JvmField var accent="gold"
    @JvmField var surfaceTexture=AppearanceDesign.DEFAULT_TEXTURE
    @JvmField var backgroundPalette=AppearanceDesign.DEFAULT_BACKGROUND
    @JvmField var textureIntensity=AppearanceDesign.DEFAULT_INTENSITY
    @JvmField var velvetIntensity=50
    @JvmField var parchmentIntensity=30
    @JvmField var calfskinIntensity=30
    @JvmField var privacyProtection=false
    @JvmField var verticalInfoTokens=true
    @JvmField var infoLayoutChosen=false
    @JvmField var homebrewDiscovery=false
    @JvmField var pdfTheme="light"
    @JvmField var pdfStyle="simple"
    @JvmField var pdfOutput="digital"
    @JvmField var cornerStyle="rounded"
    @JvmField var exploreView=0
    @JvmField var exploreSort=0
    @JvmField var townsEnabled=true
    @JvmField var homeTabOrder:MutableList<String> = normalizeHomeTabs(emptyList())
    @JvmField var hiddenHomeTabs:MutableList<String> = arrayListOf("7")
    @JvmField var uiScale=100
    @JvmField var secondaryFont="Metamorphous"
    @JvmField var bodyFont="Lora"
    @JvmField var skullArtwork=true
    @JvmField var grayscaleIcons=false
    @JvmField var reminderGridSize=1
    @JvmField var expressiveLogo=true
    @JvmField var scriptLogoShimmer=true
    @JvmField var hideOfficialTb=false
    @JvmField var hideOfficialBmr=false
    @JvmField var hideOfficialSnv=false
    @JvmField var publicScript=JSONArray()
    @JvmField var library=JSONArray()
    @JvmField var archives=JSONArray()
    @JvmField var customInfo=JSONArray()
    @JvmField var infoTokenOrder:MutableList<String> = ArrayList()
    @JvmField var customReminders=JSONArray()
    @JvmField var scriptIds:MutableList<String> = ArrayList()
    @JvmField var bag:MutableList<String> = ArrayList()
    @JvmField var drawOrder:MutableList<String> = ArrayList()
    @JvmField var seats:MutableList<String> = ArrayList()
    @JvmField var bluffs:MutableList<String> = ArrayList()
    @JvmField var fabled:MutableList<String> = ArrayList()
    @JvmField var players:MutableList<Player> = ArrayList()
    @JvmField var unseatedTokens:MutableList<UnseatedToken> = ArrayList()
    @JvmField var orphan:MutableList<Reminder> = ArrayList()
    @JvmField var disguises:MutableMap<String,String> = LinkedHashMap()
    @JvmField var nightDone=JSONObject()

    init {
        val bundled=roleRepository.load()
        official.putAll(bundled.roles);roles.putAll(official);downloadedOfficial.addAll(roleRepository.downloadedIds)
        firstNight=bundled.first;otherNight=bundled.other;jinxes=bundled.jinxes
        val saved=stateStore.state()
        initializing=true;selectEdition("tb",false)
        var migratedWikiDefault=false;var quarantined=false
        val defaults=fullJson()
        try {
            if(saved!=null) {
                val previous=JSONObject(saved)
                GameBackupValidator.validateStoredShape(previous);load(previous)
                if(!previous.optBoolean("wikiDefaultMigrated",false)) {
                    if(townsEnabled&&hiddenHomeTabs.isEmpty()&&
                        (homeTabOrder==normalizeHomeTabs(emptyList())||homeTabOrder==listOf("8","1","2","5","6","7")))hiddenHomeTabs.add("7")
                    migratedWikiDefault=true
                }
                if(!previous.optBoolean("homeTabOrderV2",false))migratedWikiDefault=true
            }
        } catch(malformed:Exception) {
            if(saved!=null) {
                quarantined=stateStore.quarantine(saved)
                roles.clear();roles.putAll(official)
                // Replacing with an empty array before applying valid defaults keeps
                // publicScript non-null for Kotlin consumers; defaults overwrite it.
                publicScript=JSONArray();load(defaults)
            }
        }
        initializing=false
        if(saved==null||migratedWikiDefault||quarantined)save()
        if(drawActive)drawRevealed=false
        RoleArtwork.prewarmActive(this,publicScript)
    }
    private fun durationClock()=GameDuration.system(context)
    fun activeDurationMillis()=duration.millis(durationClock())
    private fun frozenGame(ended:Boolean):JSONObject=cloneObj(gameJson()).also {
        put(it,GameDuration.KEY,duration.frozen(durationClock(),ended))
    }
    fun recoveryBlocked()=stateStore.recoveryBlocked()
    fun recoveryPending()=stateStore.recoveryPending()
    fun needsRecoveryNotice()=stateStore.needsRecoveryNotice()
    fun markRecoveryNoticeSeen(){stateStore.markRecoveryNoticeSeen()}
    fun damagedSave()=stateStore.damagedSave()
    @Throws(IOException::class) fun read(asset:String)=roleRepository.read(asset)
    fun image(path:String):Bitmap?=roleRepository.image(path)
    fun imageAt(path:String,targetPx:Int):Bitmap?=roleRepository.imageAt(path,targetPx)
    fun roleArtAt(role:Role?,alignment:String,targetPx:Int):Bitmap?=roleRepository.roleArtAt(official,role,alignment,targetPx)
    fun scriptRoleArtAt(id:String,evil:Boolean,width:Int,height:Int):Bitmap?=
        scriptRoleArtAt(id,evil,width,height,JSONObject())
    fun scriptRoleArtAt(id:String,evil:Boolean,width:Int,height:Int,definition:JSONObject):Bitmap?=
        roleRepository.scriptRoleArtAt(official,id,evil,width,height,definition)
    fun roleArt(role:Role?,alignment:String):Bitmap?=roleRepository.roleArt(official,role,alignment)
    fun role(id:String?):Role?=if(id==null)null else roles[id]
    fun displayRole(p:Player)=role(p.perceived)?:role(p.roleId)
    fun renameBluffGroup(oldName:String?,newName:String) {
        if(oldName==null||oldName==newName)return
        val next=LinkedHashMap<String,MutableList<String>>()
        bluffGroups.forEach{(k,v)->next[if(k==oldName)newName else k]=v}
        bluffGroups=next;bluffIds.remove(oldName)?.let{bluffIds[newName]=it}
    }
    fun deleteBluffGroup(name:String?){if(name!=null){bluffGroups.remove(name);bluffIds.remove(name)}}
    fun raise(p:Player):Int{p.z=(players.maxOfOrNull{it.z}?:0).coerceAtLeast(0)+1;return p.z}
    fun clearBoardHistory(){boardHistory.clear()}
    fun checkpoint(){boardHistory.checkpoint(captureGame())}
    fun canUndoBoard()=boardHistory.canUndo()
    fun canRedoBoard()=boardHistory.canRedo()
    fun undoBoard():Boolean {
        if(!boardHistory.canUndo())return false
        val prior=boardHistory.undo(captureGame());val running=duration
        loadGame(prior!!.toJson());duration=running;save();return true
    }
    fun redoBoard():Boolean {
        if(!boardHistory.canRedo())return false
        val next=boardHistory.redo(captureGame());val running=duration
        loadGame(next!!.toJson());duration=running;save();return true
    }
    fun resetPositions() {
        checkpoint();clearSeatPositions();orphan.forEach{it.x=Float.NaN;it.y=Float.NaN};supportPositions.clear();unseatedTokens.forEach{it.x=Float.NaN;it.y=Float.NaN};save()
    }
    /** Shape editing checkpoints once per gesture and leaves support positions alone. */
    fun clearSeatPositions() {
        fun clear(r:Reminder){r.x=Float.NaN;r.y=Float.NaN}
        for(p in players){p.x=Float.NaN;p.y=Float.NaN;p.reminders.forEach(::clear)}
    }
    fun homeTabVisible(id:Int)=id==0||id==3||id==4||id==8||if(id==5)townsEnabled else id.toString() !in hiddenHomeTabs
    fun selectEdition(id:String,archive:Boolean){
        if(archive&&!archiveCurrent())throw IllegalStateException("Saved games are full. Delete a saved game first.")
        ScriptCatalogue.installEdition(this,id);resetGame();save()
    }
    fun normalizePublic(src:JSONArray?)=ScriptCatalogue.normalize(this,src)
    fun applyScript(src:JSONArray?,archive:Boolean){
        val clean=normalizePublic(src)
        if(archive&&!archiveCurrent())throw IllegalStateException("Saved games are full. Delete a saved game first.")
        ScriptCatalogue.installCustom(this,clean);resetGame();count=count.coerceAtMost(maxSetupPlayers());save()
        if(!initializing)RoleArtwork.prewarmActive(this,publicScript)
    }
    fun savePublic(src:JSONArray?){ScriptCatalogue.save(this,src);save()}
    fun resetGame(){duration=GameDuration.draft();boardHistory.clear();SetupDrawCommands.reset(this,bluffIds)}
    fun scriptRoles()=SetupDrawCommands.scriptRoles(this)
    fun validDisguise(actual:String,shown:String)=SetupDrawCommands.validDisguise(this,actual,shown)
    fun regularPlayers()=SetupDrawCommands.regularPlayers(this)
    fun playable()=SetupDrawCommands.playable(this)
    fun ensureSeats(){SetupDrawCommands.ensureSeats(this)}
    fun isTeensy()=SetupDrawCommands.isTeensy(this)
    fun maxSetupPlayers()=if(isTeensy())7 else 20
    fun actual()=SetupDrawCommands.actual(this)
    fun target()=SetupDrawCommands.target(this)
    fun addBag(id:String):Boolean {if(!SetupDrawCommands.addBag(this,id))return false;save();return true}
    fun autoBag():Boolean {if(!SetupDrawCommands.autoBag(this))return false;save();return true}
    fun beginDraw(random:Boolean){SetupDrawCommands.beginDraw(this,random);save()}
    fun chooseDrawSlot(number:Int):Boolean {if(!SetupDrawCommands.chooseDrawSlot(this,number))return false;save();return true}
    fun hiddenDrawCount()=SetupDrawCommands.hiddenDrawCount(this)
    fun addSelectedToBoard():Int {
        if(!SetupDrawCommands.canAddSelected(this))return 0
        checkpoint();val added=SetupDrawCommands.addSelected(this);save();return added
    }
    fun dealAll(){SetupDrawCommands.dealAll(this);save()}
    fun swap(i:Int,j:Int){Collections.swap(players,i,j);save()}
    fun alive()=players.count{!it.dead}
    private fun captureGame()=GameSnapshot.capture(this,duration.json(durationClock()),bluffIds)
    fun gameJson()=captureGame().toJson()
    fun materialIntensity(type:String?)=MaterialSettings.capture(this).intensity(type)
    fun selectMaterial(type:String?){MaterialSettings.capture(this).select(type).apply(this)}
    fun setMaterialIntensity(type:String?,n:Int){MaterialSettings.capture(this).adjust(type,n).apply(this)}
    fun resetMaterials(){MaterialSettings.defaults().apply(this)}
    fun loadMaterialIntensities(o:JSONObject){MaterialSettings.read(o,surfaceTexture).apply(this)}
    fun fullJson()=PreferencesSnapshot.capture(this).writeInto(gameJson())
    fun save():Boolean{
        if(initializing)return true
        if(recoveryBlocked())return false
        if(players.isNotEmpty())duration=duration.start(durationClock())
        val ok=stateStore.save(fullJson().toString())
        if(ok)onSaved?.run()
        return ok
    }
    fun hasActiveSession()=players.isNotEmpty()||drawActive||bag.isNotEmpty()||fabled.isNotEmpty()||unseatedTokens.isNotEmpty()||orphan.isNotEmpty()||notes.isNotEmpty()
    fun canArchiveCurrent()=!hasActiveSession()||GameArchives.hasCapacity(archives)
    fun canSaveAndEnd()=hasActiveSession()&&canArchiveCurrent()
    fun endActiveGame(saveSnapshot:Boolean):Boolean{
        if(!hasActiveSession())return false
        if(saveSnapshot&&(!canSaveAndEnd()||!archiveCurrent()))return false
        resetGame();save();return true
    }
    fun archiveCurrent()=archiveCurrent(true)
    fun archiveCurrent(ended:Boolean):Boolean{
        if(!hasActiveSession())return true
        if(!canArchiveCurrent())return false
        archives=GameArchives.prepend(archives,frozenGame(ended))?:return false
        return true
    }
    fun loadGame(o:JSONObject){
        val timing=GameSnapshot.restoreInto(this,o,bluffIds)
        duration=GameDuration.restore(timing,players.isNotEmpty(),durationClock(),false)
        if(!initializing)RoleArtwork.prewarmActive(this,publicScript)
    }
    fun load(o:JSONObject){loadGame(o);PreferencesSnapshot.read(o,quickTools).restoreInto(this)}
    fun validateBackup(o:JSONObject){GameBackupValidator.validateBackup(this,o)}
    fun restoreBackup(o:JSONObject){
        validateBackup(o)
        val copy=cloneObj(o)
        if(copy.has("verticalInfoTokens")&&!copy.has("infoLayoutChosen"))put(copy,"infoLayoutChosen",true)
        put(copy,"wikiDefaultMigrated",true)
        if(hasActiveSession()){
            val old=copy.optJSONArray("archives")
            if(!GameArchives.hasCapacity(old))throw IllegalStateException("Backup has 12 saved games. End the current game before restoring.")
            val a=GameArchives.prepend(old,frozenGame(true))?:throw IllegalStateException("Backup has 12 saved games. End the current game before restoring.")
            put(copy,"archives",a)
        }
        if(copy.has(GameDuration.KEY)){
            val restored=GameDuration.restore(copy.optJSONObject(GameDuration.KEY),copy.optJSONArray("players")!!.length()>0,durationClock(),true)
            put(copy,GameDuration.KEY,restored.json(durationClock()))
        }
        if(!stateStore.restore(copy.toString()))throw IllegalStateException("Storage unavailable")
        load(copy);clearBoardHistory();if(drawActive)drawRevealed=false
    }

    companion object {
        @JvmField val TEAMS=arrayOf("townsfolk","outsider","minion","demon","traveller","fabled","loric")
        @JvmField val EDITIONS:MutableMap<String,String> = linkedMapOf("tb" to "Trouble Brewing","bmr" to "Bad Moon Rising","snv" to "Sects & Violets","custom" to "Custom Script","taf" to "Experimental")
        @JvmStatic fun savedDurationMillis(game:JSONObject?)=GameDuration.savedMillis(game)
        @JvmStatic fun savedGameEnded(game:JSONObject?)=GameDuration.savedEnded(game)
        @JvmStatic fun durationLabel(ms:Long)=GameDuration.label(ms)
        @JvmStatic fun clamp(n:Float)=Math.max(0f,Math.min(1f,n))
        @JvmStatic fun position(o:JSONObject,x:Float,y:Float){if(x.isFinite()&&y.isFinite()){put(o,"x",clamp(x));put(o,"y",clamp(y))}}
        @JvmStatic fun put(o:JSONObject,k:String,v:Any?){try{o.put(k,v)}catch(e:JSONException){throw IllegalArgumentException(e)}}
        @JvmStatic fun normalizeHomeTabs(input:List<String>?)=PreferencesSnapshot.normalizeHomeTabs(input)
        @JvmStatic fun migrateHomeTabs(state:JSONObject)=PreferencesSnapshot.migrateHomeTabs(state)
        @JvmStatic fun strings(a:JSONArray?):MutableList<String>{
            val out=ArrayList<String>()
            if(a!=null)for(i in 0 until a.length())if(a.opt(i)is String)out.add(a.optString(i))
            return out
        }
        @JvmStatic fun arr(a:Collection<*>):JSONArray=JSONArray().also{out->a.forEach{out.put(it)}}
        @JvmStatic fun cloneArray(a:JSONArray?):JSONArray=try{JSONArray(a!!.toString())}catch(e:Exception){throw IllegalArgumentException(e)}
        @JvmStatic fun cloneObj(a:JSONObject?):JSONObject=try{JSONObject(a!!.toString())}catch(e:Exception){throw IllegalArgumentException(e)}
        @JvmStatic fun meta(a:JSONArray)=ScriptCatalogue.meta(a)
        @JvmStatic fun idOf(o:Any?)=ScriptCatalogue.idOf(o)
        @JvmStatic fun normalizedScriptText(input:String?)=ScriptCatalogue.normalizedText(input)
        @JvmStatic fun canonicalScriptJson(x:Any?)=ScriptCatalogue.canonicalJson(x)
        @JvmStatic fun scriptSource(script:JSONArray)=ScriptCatalogue.source(script)
        @JvmStatic fun scriptFingerprint(script:JSONArray)=ScriptCatalogue.fingerprint(script)
        @JvmStatic fun scriptIdentity(script:JSONArray)=ScriptCatalogue.identity(script)
        @JvmStatic fun sameScript(a:JSONArray?,b:JSONArray?)=ScriptCatalogue.same(a,b)
        @JvmStatic fun playerRole(r:Role?)=SetupDrawCommands.playerRole(r)
        @JvmStatic fun split(n:Int)=SetupDrawCommands.split(n)
        @JvmStatic fun normalizedUiScale(n:Int)=PreferencesSnapshot.normalizedUiScale(n)
        @JvmStatic fun migrateFont(font:String?)=PreferencesSnapshot.migrateFont(font)
        @JvmStatic fun normalizeQuickTools(raw:List<String>?)=PreferencesSnapshot.normalizeTools(raw)
    }
}
