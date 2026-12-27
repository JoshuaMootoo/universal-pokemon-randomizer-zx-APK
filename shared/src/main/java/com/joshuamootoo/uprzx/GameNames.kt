/*
 * How a game's name is shown (Joshua, 1.1.0): the engine's names are uneven ("Emerald (U)", "Fire Red (U) 1.0",
 * "Pokemon Platinum (U Rev 1)"), so the screen shows "Pokemon Emerald" with the region and revision as details.
 * The engine's name stays the key for saved settings, themes and premade seeds. No Android dependency.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

object GameNames {
    data class Shown(val title: String, val details: String)

    private val regions = mapOf("U" to "USA", "E" to "Europe", "U/E" to "USA and Europe", "J" to "Japan", "F" to "French",
        "G" to "German", "S" to "Spanish", "I" to "Italian", "K" to "Korean", "T-Eng" to "English fan translation")
    private val spelling = mapOf("Fire Red" to "FireRed", "Leaf Green" to "LeafGreen")

    fun shown(engineName: String): Shown {
        var rest = engineName.trim().removePrefix("Pokemon ").trim()
        val details = mutableListOf<String>()
        // Everything in brackets: region codes, revisions and notes.
        Regex("\\(([^)]*)\\)").findAll(rest).forEach { m ->
            for (part in m.groupValues[1].split(' ').filter { it.isNotBlank() }) {
                details += regions[part] ?: when {
                    part.matches(Regex("\\d+(\\.\\d+)+")) -> "version $part"
                    part.equals("Rev", true) -> continue
                    part.matches(Regex("\\d+")) -> "revision $part"
                    else -> part
                }
            }
        }
        rest = rest.replace(Regex("\\([^)]*\\)"), " ")
        // A version number after the brackets, as in "Fire Red (U) 1.0".
        Regex("\\s(\\d+\\.\\d+)$").find(rest.trim())?.let { details += "version ${it.groupValues[1]}"; rest = rest.trim().removeSuffix(it.value.trim()) }
        rest = rest.replace(Regex("\\s+"), " ").trim()
        for ((from, to) in spelling) if (rest.startsWith(from)) rest = to + rest.removePrefix(from)
        return Shown("Pokemon $rest", details.joinToString(", "))
    }
}
