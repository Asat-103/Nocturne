package com.pocketgrimoire.v2.nativeapp

import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.regex.Pattern

/** Immutable public reference data shared by both CharacterPanel tabs.
 * No current seat, shown-role override, private notes or remote fetch. */
internal class CharacterReferenceFacts private constructor(
    @JvmField val homebrew: Boolean,
    @JvmField val team: String,
    @JvmField val edition: String,
    @JvmField val setup: String?,
    @JvmField val firstNight: String?,
    @JvmField val otherNight: String?,
    @JvmField val reminders: Map<String, Int>,
    @JvmField val jinxes: List<Jinx>,
    @JvmField val imported: Map<String, HomebrewCatalog.Entry>
) {
    internal class Jinx(@JvmField val id: String, @JvmField val reason: String)

    companion object {
        private val BRACKETS = Pattern.compile("\\[([^\\]]+)\\]")

        @JvmStatic fun build(data: GrimoireData, role: GrimoireData.Role): CharacterReferenceFacts {
            val homebrew = !data.official.containsKey(role.id)
            val team = CharactersUi.teamLabel(role.team)
            val edition = if (homebrew) "Homebrew · unofficial" else CharactersUi.editionLabel(role.edition)

            val setupParts = ArrayList<String>()
            val matcher = BRACKETS.matcher(role.ability ?: "")
            while (matcher.find()) setupParts.add(matcher.group(1))
            val setup = if (role.setup || setupParts.isNotEmpty()) {
                if (setupParts.isEmpty()) "This character modifies setup." else setupParts.joinToString(" · ")
            } else null

            val reminders = LinkedHashMap<String, Int>()
            for (label in role.reminders) {
                if (label != null && label.trim().isNotEmpty()) reminders[label] = (reminders[label] ?: 0) + 1
            }
            val first = if (role.first.isEmpty()) null else nightCopy(role.first, role)
            val other = if (role.other.isEmpty()) null else nightCopy(role.other, role)

            val jinxes = LinkedHashMap<String, Jinx>()
            fun append(id: String, reason: String) {
                if (id.isNotEmpty() && reason.isNotEmpty()) {
                    val key = id + '\u0000' + reason
                    if (!jinxes.containsKey(key)) jinxes[key] = Jinx(id, reason)
                }
            }
            for (i in 0 until data.jinxes.length()) {
                val base = data.jinxes.optJSONObject(i) ?: continue
                val left = base.optString("id")
                val pairs = base.optJSONArray("jinx") ?: continue
                for (k in 0 until pairs.length()) {
                    val pair = pairs.optJSONObject(k) ?: continue
                    val right = pair.optString("id")
                    if (left == role.id || right == role.id)
                        append(if (left == role.id) right else left, pair.optString("reason"))
                }
            }
            val custom = role.raw.optJSONArray("jinxes")
            if (custom != null) {
                for (i in 0 until custom.length()) {
                    val pair = custom.optJSONObject(i) ?: continue
                    append(pair.optString("id"), pair.optString("reason"))
                }
            }

            // Only public catalogue definitions may augment a referenced partner.
            val imported = LinkedHashMap<String, HomebrewCatalog.Entry>()
            if (homebrew || custom != null) {
                try {
                    for (entry in HomebrewCatalog(data).entries()) imported[entry.id()] = entry
                } catch (_: RuntimeException) { /* Existing reference text still works. */ }
            }

            return CharacterReferenceFacts(
                homebrew, team, edition, setup, first, other,
                Collections.unmodifiableMap(LinkedHashMap(reminders)),
                Collections.unmodifiableList(ArrayList(jinxes.values)),
                Collections.unmodifiableMap(LinkedHashMap(imported))
            )
        }

        private fun nightCopy(instruction: String, role: GrimoireData.Role): String {
            val copy = MainActivity.nightInstruction(instruction, role)
            val suffix = "\nReminder tokens: " + LinkedHashSet(role.reminders).joinToString(" · ")
            return if (copy.endsWith(suffix)) copy.substring(0, copy.length - suffix.length) else copy
        }
    }
}

