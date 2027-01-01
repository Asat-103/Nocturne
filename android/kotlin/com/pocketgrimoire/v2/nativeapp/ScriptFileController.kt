package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.InputType
import android.view.Gravity
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Owns import/export, validation and script installation; the Activity retains navigation. */
internal class ScriptFileController(private val h: MainActivity) {
    private fun MainActivity.text(value:String,size:Int,color:Int,bold:Boolean)=text(value,size.toFloat(),color,bold)
    private fun MainActivity.title(value:String,size:Int)=title(value,size.toFloat())
    private fun MainActivity.bg(fill:Int,stroke:Int,corner:Int)=bg(fill,stroke,corner.toFloat())

    fun resetOptions() {
        h.openBottom("Reset options",520) { l ->
            h.add(l,SettingsHub.readablePill(h,"Archive & clear current game",true) {
                h.confirm("Archive and clear the current game?") {
                    if(h.townUi?.linked()==true) h.toast("End the Town game before clearing the Grimoire")
                    else if(h.tryArchiveCurrent()) { h.data.resetGame(); h.data.save(); h.showHome() }
                }
            },-1,-2,7)
            h.add(l,SettingsHub.readablePill(h,"Clear current notes",false) {
                h.confirm("Clear all Storyteller and player notes in this game?") {
                    h.data.checkpoint(); h.data.notes=""; h.data.players.forEach { it.notes="" }; h.data.save(); h.showHome()
                }
            },-1,-2,7)
            h.add(l,SettingsHub.readablePill(h,"Clear custom cards & reminders",false) {
                h.confirm("Clear saved custom information tokens and reminder templates? Placed reminders will stay unchanged.") {
                    h.data.customInfo=JSONArray(); h.data.customReminders=JSONArray(); h.data.save(); h.showHome()
                }
            },-1,-2,7)
            h.add(l,SettingsHub.readablePill(h,"Clear saved scripts",false) {
                h.confirm("Remove all saved scripts? Your current game and archives will stay unchanged.") {
                    h.data.library=JSONArray(); h.data.save(); h.showHome()
                }
            },-1,-2,7)
            h.add(l,SettingsHub.readablePill(h,"Reset preferences",false) {
                h.confirm("Reset display and interaction preferences?") {
                    val d=h.data
                    d.townsEnabled=true; d.homeTabOrder=GrimoireData.normalizeHomeTabs(emptyList()); d.hiddenHomeTabs.clear(); d.hiddenHomeTabs.add("7")
                    h.homeLayers.clear(); d.exploreSort=0; d.haptics=true; d.reduceMotion=false; d.coverLook=GrimCoverArtwork.DEFAULT
                    d.showSeats=false; d.showDeadNight=true; d.showNames=true; d.showFirst=true; d.showOther=true
                    d.tokenSize=100; d.reminderSize=100; d.uiScale=100; d.theme="dark"; d.accent="gold"; d.backgroundPalette=AppearanceDesign.DEFAULT_BACKGROUND
                    d.resetMaterials(); d.privacyProtection=false; d.verticalInfoTokens=true; d.infoLayoutChosen=false; d.homebrewDiscovery=false
                    d.pdfTheme="light"; d.pdfStyle="simple"; d.pdfOutput="digital"; d.cornerStyle="rounded"; d.secondaryFont="Metamorphous"; d.bodyFont="Lora"
                    d.expressiveLogo=true; d.scriptLogoShimmer=true; d.skullArtwork=true; d.grayscaleIcons=false; d.reminderGridSize=1
                    NightOrderPreferences.reset(h); InteractionPreferences.reset(h); d.save(); h.applyTheme(); h.applyPrivacyProtection(); h.showHome()
                }
            },-1,-2,0)
        }
    }
    fun importMenu(back: Runnable?) {
        h.openBottom("Import script",380) { l ->
            h.add(l,h.pill("Open JSON file",true) { pick(MainActivity.IMPORT_SCRIPT) },-1,52,8)
            h.add(l,h.pill("Paste JSON",false) { importPaste(back) },-1,52,8)
            h.add(l,h.pill("Import from HTTPS URL",false) { importURL(back) },-1,52,8)
            if(!(h.screen=="home" && h.currentHomeTab==1)) h.add(l,h.pill("Browse script catalogue",false) {
                val stay=h.inEditionSetup(); h.closeSheet()
                ScriptTools.explore(h,h.data,{ applyPublicScript(it,false,stay) },{ savePublicScript(it) })
            },-1,52,0)
        }
        h.sheetBack=back
    }
    fun importPaste(back:Runnable?) {
        h.openBottom("Paste script JSON",650) { l ->
            val input=h.edit("Script JSON","")
            input.setSingleLine(false); input.gravity=Gravity.TOP
            input.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            l.addView(input,LinearLayout.LayoutParams(-1,0,1f))
            val actions=h.row()
            h.weighted(actions,h.pill("Paste clipboard",false) {
                val cm=h.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if(cm==null || !cm.hasPrimaryClip()) h.toast("Clipboard is empty")
                else {
                    val clip=cm.primaryClip
                    val value=if(clip==null || clip.itemCount==0) null else clip.getItemAt(0).text
                    if(value==null || value.length>2_000_000) h.toast("Copy script JSON to the clipboard (maximum 2 MB)")
                    else input.setText(value)
                }
            },3)
            h.weighted(actions,h.pill("Import",true) {
                try {
                    val value=input.text.toString()
                    if(value.toByteArray(Charsets.UTF_8).size>2_000_000) throw IOException("File too large")
                    h.usePublicScript(h.data.normalizePublic(JSONArray(value)))
                } catch(e:Exception) { h.toast("Invalid script JSON") }
            },3)
            h.add(l,actions,-1,52,0)
        }
        h.sheetBack=Runnable { importMenu(back) }
    }
    fun importURL(back:Runnable?) {
        h.openBottom("Import script URL",390) { l ->
            val input=h.edit("https://…/script.json","")
            input.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            h.add(l,input,-1,54,10)
            val status=h.text("",13,MainActivity.MUTED,false)
            h.add(l,status,-1,-2,8)
            val go=h.pill("Import",true) {}
            go.setOnClickListener {
                val active=h.activePage; val raw=input.text.toString().trim()
                try {
                    val uri=URI(raw)
                    require(uri.scheme.equals("https",true) && uri.host!=null && uri.userInfo==null && uri.fragment==null)
                } catch(e:Exception) { status.text="Enter a valid HTTPS link to script JSON"; return@setOnClickListener }
                go.isEnabled=false; go.alpha=.6f; status.text="Loading script…"
                Thread({
                    var parsed:JSONArray?=null; var failure:String?=null; var conn:HttpURLConnection?=null
                    try {
                        val c=URL(raw).openConnection() as HttpURLConnection
                        conn=c; c.connectTimeout=8000; c.readTimeout=8000; c.instanceFollowRedirects=false; c.setRequestProperty("Accept","application/json")
                        if(c.responseCode!=200) throw IOException("HTTP "+c.responseCode)
                        if(c.contentLength>2_000_000) throw IOException("File exceeds 2 MB")
                        parsed=JSONArray(c.inputStream.use { readBounded(it,2_000_000,"File exceeds 2 MB") })
                    } catch(e:Exception) { failure=e.message } finally { conn?.disconnect() }
                    val result=parsed; val error=failure
                    h.runOnUiThread {
                        if(h.activePage!==active || !h.hasActiveSheet() || h.isFinishing) return@runOnUiThread
                        go.isEnabled=true; go.alpha=1f
                        if(result==null) status.text="Could not load script"+(if(error==null) "" else ": "+error)
                        else try { h.usePublicScript(h.data.normalizePublic(result)) } catch(e:Exception) { status.text="Invalid script JSON" }
                    }
                },"script-import").start()
            }
            h.add(l,go,-1,52,0)
        }
        h.sheetBack=Runnable { importMenu(back) }
    }
    fun useOfficialEdition(id:String,remainInEditions:Boolean) {
        if(h.townUi?.linked()==true) { h.toast("End the Town game before changing scripts"); return }
        if(id !in listOf("tb","bmr","snv")) return
        val setup=Runnable {
            if(!h.data.canArchiveCurrent()) { h.toast("Saved games are full. Delete a saved game first."); return@Runnable }
            h.data.selectEdition(id,h.data.hasActiveSession()); ScriptTools.dismissWindowsForNavigation(h)
            if(remainInEditions && h.refreshSetupSelection()) return@Runnable
            h.showBoard(); h.showSetup(if(remainInEditions) 0 else 1)
        }
        if(!h.data.hasActiveSession()) setup.run()
        else h.confirm("Archive the current game and start "+GrimoireData.EDITIONS[id]+"?",setup)
    }
    fun applyPublicScript(script:JSONArray,autoSave:Boolean,remainInEditions:Boolean) {
        if(h.townUi?.linked()==true) { h.toast("End the Town game before changing scripts"); return }
        val checked=try { h.data.normalizePublic(script) } catch(e:Exception) { h.toast("Invalid script: "+e.message); return }
        val official=ScriptTools.officialEdition(GrimoireData.meta(checked).optString("name"))
        if(ScriptTools.sameOfficial(h.data,checked,official)) { useOfficialEdition(official!!,remainInEditions); return }
        val action=Runnable {
            try {
                if(!h.data.canArchiveCurrent()) { h.toast("Saved games are full. Delete a saved game first."); return@Runnable }
                h.data.applyScript(checked,h.data.hasActiveSession())
                if(autoSave) { h.data.savePublic(checked); retainSavedScriptArt(checked,true) }
                ScriptTools.dismissWindowsForNavigation(h)
                if(remainInEditions && h.refreshSetupSelection()) return@Runnable
                h.showBoard(); h.showSetup(if(remainInEditions) 0 else 1)
            } catch(e:Exception) { h.toast("Unable to import: "+e.message) }
        }
        if(!h.data.hasActiveSession()) action.run() else h.confirm("Archive the current game and use this script?",action)
    }
    fun retainSavedScriptArt(normalized:JSONArray,announce:Boolean) {
        HomebrewCatalog(h.data).retainScriptArt(normalized).whenComplete { missing,error ->
            h.runOnUiThread {
                if(h.isFinishing || h.isDestroyed) return@runOnUiThread
                if(error!=null || missing==null) h.toast("Script saved; some artwork couldn't be downloaded.")
                else if(missing>0) h.toast("Script saved; "+missing+" character icon"+(if(missing==1) "" else "s")+" unavailable offline")
                else if(announce) h.toast("Script saved offline")
            }
        }
    }
    fun savePublicScript(script:JSONArray) {
        try {
            val official=ScriptTools.officialEdition(GrimoireData.meta(script).optString("name"))
            if(ScriptTools.sameOfficial(h.data,script,official)) {
                ScriptTools.setOfficialSaved(h.data,official,true); h.toast("Saved to script library")
            } else {
                val checked=h.data.normalizePublic(script); h.data.savePublic(checked)
                h.toast("Script saved · saving character artwork"); retainSavedScriptArt(checked,true)
            }
        } catch(e:Exception) { h.toast("Couldn't save the script") }
    }
    private fun readBounded(input:java.io.InputStream,limit:Int,message:String="File too large"):String {
        val out=ByteArrayOutputStream()
        val b=ByteArray(8192); var total=0
        while(true) {
            val n=input.read(b); if(n == -1) break
            total+=n; if(total>limit) throw IOException(message)
            out.write(b,0,n)
        }
        return out.toString("UTF-8")
    }
    fun pick(kind:Int) {
        h.importKind=kind; h.externalPending=true
        val i=Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
        try { h.startActivityForResult(i,kind) } catch(e:ActivityNotFoundException) { h.externalPending=false; h.toast("No file picker available") }
    }
    fun exportDamagedSave() {
        if(h.data.damagedSave()==null) { h.toast("No damaged data to export"); return }
        h.externalPending=true
        val i=Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"Nocturne-damaged-save.txt")
        try { h.startActivityForResult(i,MainActivity.EXPORT_DAMAGED) } catch(e:Exception) { h.externalPending=false; h.toast("No file picker available") }
    }
    fun exportBackup() {
        h.externalPending=true
        val backup=h.data.fullJson()
        try { backup.put("uiLayout",JSONObject(h.uiPersonalization.toJson())) } catch(e:Exception) { h.externalPending=false; h.toast("Could not prepare backup"); return }
        h.exportText=backup.toString()
        val i=Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"Pocket-Grimoire-backup.json")
        try { h.startActivityForResult(i,MainActivity.EXPORT_BACKUP) } catch(e:Exception) { h.externalPending=false; h.exportText=null; h.toast("No file picker available") }
    }
    fun activityResult(request:Int,result:Int,intent:Intent?) {
        h.externalPending=false
        val uri=intent?.data ?: return
        if(result!=Activity.RESULT_OK) return
        try {
            fun write(raw:String) {
                val out=h.contentResolver.openOutputStream(uri) ?: throw IOException("No output destination")
                out.use { it.write(raw.toByteArray(Charsets.UTF_8)) }
            }
            when(request) {
                MainActivity.EXPORT_DAMAGED -> { write(h.data.damagedSave() ?: throw IOException("No damaged data")); h.toast("Recovery file exported"); return }
                MainActivity.EXPORT_LAYOUT -> { write(h.layoutExportText ?: throw IOException("No appearance layout prepared")); h.uiPersonalization.markExported(); h.toast("Layout exported"); return }
                MainActivity.EXPORT_BACKUP -> { write(h.exportText ?: throw IOException("No backup prepared")); h.uiPersonalization.markExported(); h.exportText=null; h.toast("Backup saved"); return }
            }
            val limit=when(request) { MainActivity.IMPORT_LAYOUT -> AppearanceBackup.MAX_BYTES; MainActivity.IMPORT_SCRIPT -> 2_000_000; else -> 10_000_000 }
            val json=(h.contentResolver.openInputStream(uri) ?: throw IOException("No input")).use { readBounded(it,limit) }
            when(request) {
                MainActivity.IMPORT_LAYOUT -> {
                    val parsed=AppearanceBackup.decode(json)
                    h.confirm("Restore your appearance and control layout? Games, roles and notes will stay unchanged.") {
                        try { AppearanceBackup.apply(h,parsed); h.applyTheme(); h.closeSheet(); h.showHome(); h.toast("Appearance & layout restored") }
                        catch(e:Exception) { h.toast("Appearance restore failed") }
                    }
                }
                MainActivity.IMPORT_SCRIPT -> h.usePublicScript(JSONArray(json))
                MainActivity.IMPORT_BACKUP -> {
                    if(h.townUi?.linked()==true) { h.toast("End the Town game before restoring a backup"); return }
                    val o=AppearanceBackup.strictObject(json,10_000_000)
                    h.data.validateBackup(o)
                    val layout=o.optJSONObject("uiLayout")?.toString()
                    require(!o.has("uiLayout") || layout!=null) { "Invalid UI layout" }
                    if(layout!=null) UiPersonalization.validateJson(layout)
                    h.confirm("Restore this full backup? It replaces saved scripts, archived games and preferences. The current game is archived if possible.") {
                        try {
                            h.data.restoreBackup(o); var layoutRestored=true
                            if(layout!=null) try { h.uiPersonalization.importJson(layout) } catch(e:Exception) { layoutRestored=false }
                            h.applyTheme()
                            if(h.data.drawActive) {
                                if(h.data.manualDraw) { h.showBoard(); h.manualSheet() } else h.showDrawHandover()
                            } else if(h.data.covered) h.showCover() else h.showHome()
                            h.toast(if(layoutRestored) "Backup restored" else "Game backup restored; layout could not be saved")
                        } catch(e:Exception) { h.toast("Restore failed. Current game retained.") }
                    }
                }
            }
        } catch(e:Exception) { h.toast("Import failed. Invalid file or unavailable storage.") }
    }
}
