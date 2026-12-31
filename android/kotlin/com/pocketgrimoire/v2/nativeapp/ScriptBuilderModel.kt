package com.pocketgrimoire.v2.nativeapp

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.Collections
import java.util.concurrent.CompletableFuture

/** An independent public script draft, never sourced from private game assignments. */
class ScriptBuilderModel(private val data: GrimoireData) {
    private val homebrew = HomebrewCatalog(data)
    private val prefs = data.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val roster = ArrayList<String>()
    private val selectedHomebrew = LinkedHashMap<String, JSONObject>()
    private val catalogue = LinkedHashMap<String, GrimoireData.Role>()
    private data class Jinx(val first: String, val second: String, val reason: String)
    private val jinxes = ArrayList<Jinx>()
    private var title = ""
    private var author = ""
    private var kind = "Full"

    init {
        for (role in data.official.values) if (validId(role.id)) catalogue[role.id] = role
        val pairs = HashSet<String>()
        for (i in 0 until data.jinxes.length()) {
            val row = data.jinxes.optJSONObject(i) ?: continue
            val first = row.optString("id")
            val entries = row.optJSONArray("jinx") ?: continue
            if (!catalogue.containsKey(first)) continue
            for (n in 0 until entries.length()) {
                val jinx = entries.optJSONObject(n) ?: continue
                val second = jinx.optString("id")
                val reason = jinx.optString("reason")
                if (first == second || !catalogue.containsKey(second) || reason.isEmpty()) continue
                if (pairs.add(pairKey(first, second))) jinxes.add(Jinx(first, second, reason))
            }
        }
        refreshCatalogue()
        restore()
        refreshCatalogue()
    }

    private fun collidesOfficial(id: String) = data.official.keys.any { it.equals(id, true) }

    private fun refreshCatalogue() {
        val current = HashSet<String>()
        try {
            for (entry in homebrew.entries()) if (entry.playable() && !collidesOfficial(entry.id())) {
                catalogue[entry.id()] = entry.role()
                current.add(entry.id())
            }
        } catch (_: IllegalStateException) {
            // Keep official and saved draft snapshots if local imports cannot be read.
        }
        catalogue.keys.removeAll { it !in data.official && it !in selectedHomebrew && it !in current }
        for (definition in selectedHomebrew.values) {
            val id = definition.optString("id")
            if (!collidesOfficial(id)) catalogue[id] = GrimoireData.Role(GrimoireData.cloneObj(definition))
        }
    }

    private fun restore() {
        try {
            val stored = prefs.getString(KEY, "{}") ?: throw IllegalStateException("Draft unavailable")
            if (stored.length > MAX_DRAFT_HOME + 200_000) throw IllegalStateException("Draft exceeds storage limit")
            val json = JSONObject(stored)
            title = cleanText(json.optString("title"))
            author = cleanText(json.optString("author"))
            kind = if (json.optString("kind") == "Teensyville") "Teensyville" else "Full"
            json.optJSONArray("homebrew")?.let { defs ->
                for (i in 0 until defs.length()) {
                    if (selectedHomebrew.size >= MAX_ROSTER) break
                    val raw = defs.optJSONObject(i) ?: continue
                    try {
                        val clean = HomebrewCatalog.sanitize(raw)
                        val id = clean.optString("id")
                        if (collidesOfficial(id) || clean.optString("team") !in GrimoireData.TEAMS) continue
                        for (key in listOf("creator", "source_url", "icon_credit")) {
                            if (raw.opt(key) is String) GrimoireData.put(clean, key, raw.optString(key))
                        }
                        selectedHomebrew[id] = clean
                    } catch (_: Exception) {
                    }
                }
            }
            refreshCatalogue()
            json.optJSONArray("roster")?.let { ids ->
                for (i in 0 until ids.length()) {
                    if (roster.size >= MAX_ROSTER) break
                    val id = ids.optString(i)
                    if (id !in catalogue || id in roster) continue
                    roster.add(id)
                    if (id !in data.official && id !in selectedHomebrew) {
                        val entry = homebrew.byId(id)
                        if (entry != null && entry.playable()) selectedHomebrew[id] = entry.definition()
                    }
                }
            }
            selectedHomebrew.keys.retainAll(roster.toSet())
        } catch (_: Exception) {
            title = ""
            author = ""
            kind = "Full"
            roster.clear()
            selectedHomebrew.clear()
        }
    }

    private fun persist() {
        val json = JSONObject()
        GrimoireData.put(json, "title", title)
        GrimoireData.put(json, "author", author)
        GrimoireData.put(json, "kind", kind)
        GrimoireData.put(json, "roster", GrimoireData.arr(roster))
        val definitions = JSONArray()
        selectedHomebrew.values.forEach { definitions.put(it) }
        GrimoireData.put(json, "homebrew", definitions)
        prefs.edit().putString(KEY, json.toString()).apply()
    }

    fun reset() {
        title = ""
        author = ""
        kind = "Full"
        roster.clear()
        selectedHomebrew.clear()
        prefs.edit().remove(KEY).apply()
    }

    fun available(): List<GrimoireData.Role> {
        refreshCatalogue()
        return Collections.unmodifiableList(ArrayList(catalogue.values))
    }

    fun selected(): List<String> = Collections.unmodifiableList(ArrayList(roster))
    fun contains(id: String?) = id in roster
    fun add(id: String?): Boolean {
        refreshCatalogue()
        if (id == null || id !in catalogue || roster.size >= MAX_ROSTER || id in roster) return false
        if (id !in data.official) {
            val entry = homebrew.byId(id) ?: return false
            if (!entry.playable()) return false
            val definition = entry.definition()
            val bytes = definition.toString().length.toLong() +
                selectedHomebrew.values.sumOf { it.toString().length.toLong() }
            if (bytes > MAX_DRAFT_HOME) return false
            selectedHomebrew[id] = definition
        }
        roster.add(id)
        persist()
        return true
    }

    fun remove(id: String?): Boolean {
        if (id == null || !roster.remove(id)) return false
        selectedHomebrew.remove(id)
        persist()
        return true
    }

    fun move(from: Int, to: Int): Boolean {
        if (from !in roster.indices || to !in roster.indices || from == to) return false
        roster.add(to, roster.removeAt(from))
        persist()
        return true
    }

    fun title() = title
    fun author() = author
    fun kind() = kind
    fun setTitle(value: String?) {
        val next = cleanText(value)
        if (next != title) { title = next; persist() }
    }
    fun setAuthor(value: String?) {
        val next = cleanText(value)
        if (next != author) { author = next; persist() }
    }
    fun setKind(value: String?) {
        require(value != null && (value == "Full" || value == "Teensyville")) { "Unknown script type" }
        if (kind != value) { kind = value; persist() }
    }

    fun canExport() = title.trim { it <= ' ' }.isNotEmpty() && roster.isNotEmpty()
    fun count(team: String?) = roster.count { catalogue.getValue(it).team == team }

    /** Advisory only: uncommon legal compositions may intentionally deviate. */
    fun warnings(): List<String> {
        val out = ArrayList<String>()
        val teensy = kind == "Teensyville"
        val actual = intArrayOf(count("townsfolk"), count("outsider"), count("minion"), count("demon"))
        val typical = if (teensy) intArrayOf(6,2,2,2) else intArrayOf(13,4,4,4)
        if (!actual.contentEquals(typical)) {
            val name = if (teensy) "Typical Teensyville" else "Typical full script"
            out.add(name + ": " + typical[0] + " Townsfolk, " + typical[1] + " Outsiders, " +
                typical[2] + " Minions, " + typical[3] + " Demons. Other legal compositions may be intentional.")
        }
        if (actual[3] == 0) out.add("No Demon selected. Check whether a special setup explains this.")
        if (actual[2] == 0) out.add("No Minion selected. Check the intended setup.")
        if (actual[0] == 0) out.add("No Townsfolk selected. Check the intended setup.")
        val chosen = roster.toHashSet()
        for (id in roster) {
            val role = catalogue.getValue(id)
            val setup = SETUP.findAll(role.ability).map { it.value }.toList()
            if (setup.isNotEmpty()) out.add("Setup · " + role.name + ": " + setup.joinToString(" "))
            else if (role.setup) out.add("Setup · " + role.name + ": review this character's setup instructions.")
        }
        val pairs = HashSet<String>()
        for (jinx in jinxes) if (jinx.first in chosen && jinx.second in chosen) {
            pairs.add(pairKey(jinx.first, jinx.second))
            out.add("Jinx · " + catalogue.getValue(jinx.first).name + " + " +
                catalogue.getValue(jinx.second).name + ": " + jinx.reason)
        }
        if (selectedHomebrew.isNotEmpty()) out.add("Homebrew: review the original character rules and custom night order. Exported numeric order and reminders are preserved; the Grimoire lists unscheduled roles as Storyteller discretion.")
        for (definition in selectedHomebrew.values) {
            val id = definition.optString("id")
            val rows = definition.optJSONArray("jinxes") ?: continue
            for (i in 0 until rows.length()) {
                val jinx = rows.optJSONObject(i) ?: continue
                val other = jinx.optString("id")
                if (other in chosen && pairs.add(pairKey(id, other))) out.add(
                    "Jinx · " + catalogue.getValue(id).name + " + " +
                    catalogue.getValue(other).name + ": " + jinx.optString("reason"))
            }
        }
        return Collections.unmodifiableList(out)
    }

    fun script(): JSONArray {
        check(canExport()) { "Add a script title and at least one character" }
        val metadata = JSONObject()
        GrimoireData.put(metadata, "id", "_meta")
        GrimoireData.put(metadata, "name", title.trim { it <= ' ' })
        if (author.trim { it <= ' ' }.isNotEmpty()) GrimoireData.put(metadata, "author", author.trim { it <= ' ' })
        GrimoireData.put(metadata, "script_type", kind)
        val result = JSONArray().put(metadata)
        for (id in roster) result.put(selectedHomebrew[id]?.let { GrimoireData.cloneObj(it) } ?: id)
        return data.normalizePublic(result)
    }

    fun json(): String = try {
        ScriptTools.exportScript(script()).toString(2)
    } catch (e: JSONException) { throw IllegalStateException("Could not format script", e) }

    /** Preserve existing saved identities and metadata, even on duplicate import. */
    fun save(): Boolean {
        val src = script()
        synchronized(data) {
            for (i in 0 until data.library.length()) {
                val prior = data.library.optJSONArray(i)
                if (prior != null && GrimoireData.sameScript(prior, src)) return false
            }
            for (edition in listOf("tb","bmr","snv")) if (GrimoireData.sameScript(ScriptTools.officialScript(data, edition), src)) {
                if (ScriptTools.officialSaved(data, edition)) return false
                val tb = data.hideOfficialTb
                val bmr = data.hideOfficialBmr
                val snv = data.hideOfficialSnv
                when (edition) {
                    "tb" -> data.hideOfficialTb = false
                    "bmr" -> data.hideOfficialBmr = false
                    else -> data.hideOfficialSnv = false
                }
                try {
                    check(data.save()) { "Could not save script" }
                    return true
                } catch (e: RuntimeException) {
                    data.hideOfficialTb = tb
                    data.hideOfficialBmr = bmr
                    data.hideOfficialSnv = snv
                    throw e
                }
            }
            val original = data.library
            val next = JSONArray().put(src)
            for (i in 0 until original.length()) next.put(original.opt(i))
            data.library = next
            try {
                check(data.save()) { "Could not save script" }
                return true
            } catch (e: RuntimeException) {
                data.library = original
                throw e
            }
        }
    }

    fun copyJson(activity: Activity) {
        val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: throw IllegalStateException("Clipboard unavailable")
        clipboard.setPrimaryClip(ClipData.newPlainText(title.trim { it <= ' ' } + " · public script", json()))
        ScriptTools.toast(activity, "Public JSON copied")
    }

    fun shareJson(activity: Activity) = ShareProvider.share(activity, "application/json",
        ScriptTools.safe(title.trim { it <= ' ' }) + ".json", json().toByteArray(Charsets.UTF_8))

    @JvmOverloads @Throws(IOException::class)
    fun pdfBytes(activity: Activity, theme: String, style: String, print: Boolean = false): ByteArray {
        val chosenTheme = pdfMode(theme, style)
        val snapshot = ScriptTools.exportScript(script())
        return ScriptTools.pdfDocument(activity, ScriptTools.roleLines(data, snapshot),
            ScriptTools.meta(snapshot), chosenTheme, style, print)
    }

    /** Capture public snapshot before scheduling native PDF rendering. */
    @JvmOverloads fun sharePdf(activity: Activity, theme: String, style: String, print: Boolean = false): CompletableFuture<Boolean> {
        val chosenTheme = pdfMode(theme, style)
        val snapshot = ScriptTools.exportScript(script())
        val roles = ScriptTools.roleLines(data, snapshot)
        val metadata = ScriptTools.meta(snapshot)
        val filename = ScriptTools.safe(metadata.optString("name","Script")) +
            (if (print) "-print" else "") + ".pdf"
        val result = CompletableFuture<Boolean>()
        ScriptTools.IO.execute {
            try {
                val bytes = ScriptTools.pdfDocument(activity, roles, metadata, chosenTheme, style, print)
                val uri = ShareProvider.create(activity, "application/pdf", filename, bytes)
                activity.runOnUiThread {
                    try {
                        check(!activity.isFinishing && !activity.isDestroyed) { "Screen closed" }
                        val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        send.clipData = ClipData.newUri(activity.contentResolver, filename, uri)
                        activity.startActivity(Intent.createChooser(send, "Share script"))
                        result.complete(true)
                    } catch (e: RuntimeException) { result.completeExceptionally(e) }
                }
            } catch (e: Exception) {
                activity.runOnUiThread { result.completeExceptionally(e) }
            }
        }
        return result
    }

    companion object {
        private const val PREFS = "nocturne_script_builder"
        private const val KEY = "draft_v1"
        private const val MAX_ROSTER = 249
        private const val MAX_META = 160
        private const val MAX_DRAFT_HOME = 2_000_000
        private val SETUP = Regex("\\[[^\\]]+\\]")
        private val ID = Regex("[A-Za-z0-9_:-]{1,120}")
        private fun validId(id: String) = id != "_meta" && ID.matches(id)
        private fun pairKey(first: String, second: String) =
            if (first < second) "$first|$second" else "$second|$first"
        private fun cleanText(value: String?): String {
            val clean = value.orEmpty().replace('\n',' ').replace('\r',' ')
            var end = minOf(clean.length, MAX_META)
            if (end > 0 && end < clean.length && Character.isHighSurrogate(clean[end - 1])) end--
            return clean.substring(0,end)
        }
        private fun pdfMode(theme: String, style: String): String {
            val canonical = if (theme == "midnight") "amoled" else theme
            require(canonical in listOf("dark", "light", "amoled") && style in listOf("simple", "fancy")) {
                "Unknown PDF appearance"
            }
            return canonical
        }
    }
}
