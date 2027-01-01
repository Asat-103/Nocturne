package com.pocketgrimoire.v2.nativeapp

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONArray
import org.json.JSONObject
import java.io.UnsupportedEncodingException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.util.EnumMap

/** Public export serialization and role projection. No session role overrides, notes,
 * reminders, player names or private tokens enter the public script representation.
 *
 * These Java HashSets intentionally retain the previous iteration order, so the
 * canonical JSON bytes remain identical instead of changing on migration.
 */
internal object ScriptExportCodec {
    @JvmField val META_KEYS: Set<String> = HashSet(listOf(
        "id","name","author","logo","hideTitle","background","almanac","bootlegger",
        "firstNight","otherNight","script_type","notes","tags","catalogue_id","catalogue_version","score"
    ))
    @JvmField val ROLE_KEYS: Set<String> = HashSet(listOf(
        "id","name","team","ability","image","edition","flavor","reminders","remindersGlobal",
        "globalReminders","firstNight","otherNight","firstNightReminder","otherNightReminder",
        "setup","jinxes","special","creator","source_url","icon_credit"
    ))
    private const val ENTRY_LIMIT = 250
    private val stringArrays = setOf("tags","image","bootlegger","firstNight","otherNight","reminders","remindersGlobal","globalReminders")
    private val catalogueFields = listOf("catalogue_id","catalogue_version","score","tags")
    private fun primitive(value: Any?) = value is String || value is Boolean || value is Number

    @JvmStatic
    fun meta(script: JSONArray): JSONObject {
        for (i in 0 until script.length()) {
            val item = script.optJSONObject(i) ?: continue
            if (item.optString("id") == "_meta") return item
        }
        return JSONObject()
    }

    @JvmStatic
    fun prependMeta(script: JSONArray, metadata: JSONObject): JSONArray {
        try { metadata.put("id", "_meta") } catch (_: Exception) { }
        return JSONArray().apply {
            put(metadata)
            for (i in 0 until script.length()) {
                val entry = script.opt(i)
                if (GrimoireData.idOf(entry) != "_meta") put(entry)
            }
        }
    }

    @JvmStatic
    fun cleanStrings(source: JSONArray?): JSONArray = JSONArray().apply {
        if (source != null) for (i in 0 until minOf(source.length(), ENTRY_LIMIT)) {
            val entry = source.opt(i)
            if (entry is String) put(entry)
        }
    }

    @JvmStatic
    fun cleanField(key: String, value: Any?, isMeta: Boolean): Any? {
        if (key == "script_type") return if (value is String && (value == "Full" || value == "Teensyville")) value else null
        if (primitive(value)) return value
        if (value !is JSONArray) return null
        if ((key == "jinxes" || key == "special") && !isMeta) {
            // Preserve previous JSON key order for nested rules, as well as top-level keys.
            val fields = if (key == "jinxes") HashSet(listOf("id","reason"))
                         else HashSet(listOf("name","type","time","value","global"))
            return JSONArray().apply {
                for (i in 0 until minOf(value.length(), ENTRY_LIMIT)) {
                    val source = value.optJSONObject(i) ?: continue
                    val target = JSONObject()
                    for (field in fields) {
                        val entry = source.opt(field)
                        if (primitive(entry)) try { target.put(field, entry) } catch (_: Exception) { }
                    }
                    put(target)
                }
            }
        }
        return if (key in stringArrays) cleanStrings(value) else null
    }

    @JvmStatic
    fun publicOnly(source: JSONArray?): JSONArray = JSONArray().apply {
        if (source == null) return@apply
        for (i in 0 until minOf(source.length(), ENTRY_LIMIT)) {
            val entry = source.opt(i)
            if (entry is String) { put(entry); continue }
            if (entry !is JSONObject || entry.opt("id") !is String) continue
            val isMeta = entry.optString("id") == "_meta"
            val clean = JSONObject()
            for (key in if (isMeta) META_KEYS else ROLE_KEYS) {
                val value = cleanField(key, entry.opt(key), isMeta)
                if (value != null) try { clean.put(key, value) } catch (_: Exception) { }
            }
            // Some older homebrew definitions call their image field "art".
            // Keep the standard public JSON image field, including saved scripts
            // and Town snapshots, rather than silently stripping their artwork.
            if (!isMeta && !clean.has("image")) {
                val image = entry.opt("art").takeIf { it is String || it is JSONArray }?.let { cleanField("image", it, false) }
                if (image != null) try { clean.put("image", image) } catch (_: Exception) { }
            }
            put(clean)
        }
    }

    @JvmStatic
    fun exportScript(source: JSONArray?): JSONArray = publicOnly(source).also { result ->
        val metadata = meta(result)
        catalogueFields.forEach(metadata::remove)
    }

    @JvmStatic
    fun safe(name: String): String {
        val clean = name.replace(Regex("[^A-Za-z0-9 ._()\\-]"), "").trim { it <= ' ' }.ifEmpty { "Clocktower script" }
        return clean.substring(0, minOf(75, clean.length))
    }

    internal data class PublicSnapshot(
        val script: JSONArray, val metadata: JSONObject, val name: String,
        val filename: String, val json: ByteArray
    )

    fun publicSnapshot(source: JSONArray?): PublicSnapshot {
        val script = exportScript(source)
        val metadata = meta(script)
        val name = metadata.optString("name", "Clocktower script")
        return PublicSnapshot(script, metadata, name, safe(name), script.toString().toByteArray(StandardCharsets.UTF_8))
    }

    @JvmStatic
    fun publicRole(data: GrimoireData, line: ScriptTools.RoleLine): GrimoireData.Role {
        val known = data.official[line.id]
        val raw = if (known == null) JSONObject() else GrimoireData.cloneObj(known.raw)
        val keys = line.raw.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            GrimoireData.put(raw, key, line.raw.opt(key))
        }
        GrimoireData.put(raw, "id", line.id)
        GrimoireData.put(raw, "name", line.name)
        GrimoireData.put(raw, "team", line.team)
        GrimoireData.put(raw, "ability", line.ability)
        return GrimoireData.Role(raw)
    }

    @JvmStatic
    fun roleLines(data: GrimoireData, script: JSONArray): List<ScriptTools.RoleLine> = ArrayList<ScriptTools.RoleLine>().apply {
        for (i in 0 until script.length()) {
            val entry = script.opt(i)
            val id = GrimoireData.idOf(entry)
            if (id.isEmpty() || id == "_meta") continue
            // Only official public catalogue plus explicit public script overrides.
            val known = data.official[id]
            val raw = entry as? JSONObject ?: JSONObject()
            val name = raw.optString("name", if (known == null) id else known.name)
            val team = raw.optString("team", if (known == null) "other" else known.team).let { if (it in ScriptTools.TEAMS) it else "other" }
            val ability = raw.optString("ability", if (known == null) "Refer to the script character definition." else known.ability)
            add(ScriptTools.RoleLine(id, name, team, ability, raw))
        }
    }

    internal data class QrPlan(val script: JSONArray, val metadata: JSONObject, val ids: List<String>, val eligible: Boolean)

    fun qrPlan(source: JSONArray?, officialIds: Set<String>): QrPlan {
        val script = publicOnly(source)
        val metadata = meta(script)
        val ids = ArrayList<String>()
        var eligible = (metadata.optJSONArray("bootlegger")?.length() ?: 0) == 0 &&
                !metadata.has("firstNight") && !metadata.has("otherNight")
        for (i in 0 until script.length()) {
            val item = script.opt(i)
            val id = GrimoireData.idOf(item)
            if (id.isEmpty() || id == "_meta") continue
            if (id !in officialIds || item is JSONObject && item.length() > 1) {
                eligible = false
                break
            }
            if (id !in ids) ids.add(id)
        }
        return QrPlan(script, metadata, ids, eligible && ids.isNotEmpty())
    }

    /** Explicit private Grim JSON only; user must invoke the private share action.
     * Uses shown roles and omits notes/reminders/private true roles just as before.
     */
    @JvmStatic
    fun grimExport(data: GrimoireData): JSONObject = grimExportAt(data, Instant.now())

    internal fun grimExportAt(data: GrimoireData, instant: Instant): JSONObject {
        val game = JSONObject()
        val players = JSONArray()
        GrimoireData.put(game, "script", data.scriptName)
        GrimoireData.put(game, "date", instant.toString())
        GrimoireData.put(game, "day", maxOf(1, data.day))
        for (player in data.players) {
            val item = JSONObject()
            val role = JSONObject()
            val shown = data.displayRole(player)
            GrimoireData.put(role, "id", if (shown == null) player.perceived else shown.id)
            GrimoireData.put(item, "tokens", JSONArray())
            GrimoireData.put(item, "name", player.name)
            GrimoireData.put(item, "me", false)
            GrimoireData.put(item, "dead", player.dead)
            GrimoireData.put(item, "id", player.uid)
            GrimoireData.put(item, "suspectedRole", role)
            players.put(item)
        }
        GrimoireData.put(game, "players", players)
        return game
    }
}

/** Same standards-compliant public sheet QR payload and ZXing matrix as V8/Alpha03. */
internal object PublicSheetQR {
    @JvmStatic @Throws(UnsupportedEncodingException::class)
    fun url(name: String, ids: List<String>): String =
        "https://www.pocketgrimoire.co.uk/en_GB/sheet?name=" + URLEncoder.encode(name, "UTF-8") +
                "&characters=" + URLEncoder.encode(ids.joinToString(","), "UTF-8")

    @JvmStatic @Throws(WriterException::class)
    fun matrix(payload: String, size: Int): BitMatrix {
        val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java)
        hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.M
        hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
        hints[EncodeHintType.MARGIN] = 4
        return QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size, hints)
    }
}
