/*
 * Shown names of every game the engine knows. Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import org.junit.Assert.*
import org.junit.Test

class GameNamesTest {
    private fun t(engine: String, title: String, details: String) = assertEquals(engine, GameNames.Shown(title, details), GameNames.shown(engine))

    @Test fun examples() {
        t("Emerald (U)", "Pokemon Emerald", "USA")
        t("Fire Red (U) 1.0", "Pokemon FireRed", "USA, version 1.0")
        t("Leaf Green (U) 1.1", "Pokemon LeafGreen", "USA, version 1.1")
        t("Pokemon Platinum (U Rev 1)", "Pokemon Platinum", "USA, revision 1")
        t("Ruby (U/E) 1.2", "Pokemon Ruby", "USA and Europe, version 1.2")
        t("Pokemon Crystal (U 1.1)", "Pokemon Crystal", "USA, version 1.1")
        t("Pokemon Green (J)(T-Eng)", "Pokemon Green", "Japan, English fan translation")
        t("Pokemon Black 2 (J Rev 1)", "Pokemon Black 2", "Japan, revision 1")
        t("Pokemon Crystal SpeedChoice v3", "Pokemon Crystal SpeedChoice v3", "")
        t("Pokemon Ultra Sun", "Pokemon Ultra Sun", "")
        t("Pokemon VietCrystal", "Pokemon VietCrystal", "")
    }

    /** Every name in the engine's tables gives a title starting "Pokemon " and nothing in brackets. */
    @Test fun everyKnownGame() {
        for (gen in 1..7) {
            val text = javaClass.getResourceAsStream("/com/dabomstew/pkrandom/config/gen${gen}_offsets.ini")!!.bufferedReader().readText()
            for (m in Regex("^\\[(.+)]", RegexOption.MULTILINE).findAll(text)) {
                val raw = m.groupValues[1]
                val engine = if (gen == 3) raw else "Pokemon $raw"
                val s = GameNames.shown(engine)
                assertTrue(engine, s.title.startsWith("Pokemon ") && '(' !in s.title && !s.title.contains("  ") && s.title.length > 8)
                assertFalse(engine, s.details.contains('('))
            }
        }
    }
}
