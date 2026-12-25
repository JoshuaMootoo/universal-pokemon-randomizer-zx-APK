/*
 * Themes: matched to the right game (no ROM, no phone). MenuStyleTest checks that they are readable.
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import org.junit.Assert.*
import org.junit.Test

class PaletteTest {
    /** The names the engine reports for Joshua's 28 ROMs (tools/golden/manifests/baseline.tsv). */
    @Test fun everyGameGetsItsOwnTheme() {
        val names = mapOf(
            "Emerald (U)" to "EMERALD", "Fire Red (U) 1.0" to "FIRE_RED", "Leaf Green (U) 1.0" to "LEAF_GREEN",
            "Pokemon Alpha Sapphire" to "ALPHA_SAPPHIRE", "Pokemon Black (U)" to "BLACK", "Pokemon Black 2 (U)" to "BLACK_2",
            "Pokemon Blue (U)" to "BLUE", "Pokemon Crystal (U)" to "CRYSTAL", "Pokemon Diamond (U)" to "DIAMOND",
            "Pokemon Gold (U)" to "GOLD", "Pokemon HeartGold (U)" to "HEART_GOLD", "Pokemon Moon" to "MOON",
            "Pokemon Omega Ruby" to "OMEGA_RUBY", "Pokemon Pearl (U)" to "PEARL", "Pokemon Platinum (U Rev 1)" to "PLATINUM",
            "Pokemon Red (U)" to "RED", "Pokemon Silver (U)" to "SILVER", "Pokemon SoulSilver (U)" to "SOUL_SILVER",
            "Pokemon Sun" to "SUN", "Pokemon Ultra Moon" to "ULTRA_MOON", "Pokemon Ultra Sun" to "ULTRA_SUN",
            "Pokemon White (U)" to "WHITE", "Pokemon White 2 (U)" to "WHITE_2", "Pokemon X" to "X", "Pokemon Y" to "Y",
            "Pokemon Yellow (U)" to "YELLOW", "Ruby (U)" to "RUBY", "Sapphire (U)" to "SAPPHIRE")
        for ((rom, theme) in names) assertEquals(rom, theme, AppTheme.forGame(rom).name)
        assertEquals(AppTheme.STANDARD, AppTheme.forGame(null))
        assertEquals(AppTheme.STANDARD, AppTheme.forGame("Something else"))
    }

    @Test fun chosenThemeWinsOverTheGame() {
        assertEquals(AppTheme.EMERALD, AppTheme.resolve("EMERALD", "Pokemon Red (U)"))
        assertEquals(AppTheme.RED, AppTheme.resolve(null, "Pokemon Red (U)"))
        assertEquals(AppTheme.STANDARD, AppTheme.resolve("REMOVED_IN_A_LATER_VERSION", "Pokemon Red (U)"))
    }

    @Test fun brightness() {
        assertTrue(ThemeRules.dark(AppTheme.BLACK, Brightness.AUTO, phoneIsDark = false))
        assertFalse(ThemeRules.dark(AppTheme.WHITE, Brightness.AUTO, phoneIsDark = true))
        assertTrue(ThemeRules.dark(AppTheme.WHITE, Brightness.DARK, phoneIsDark = false))
        assertFalse(ThemeRules.dark(AppTheme.BLACK, Brightness.LIGHT, phoneIsDark = true))
        for (phone in listOf(true, false)) assertEquals(phone, ThemeRules.dark(AppTheme.RED, Brightness.AUTO, phone))
    }

    @Test fun freeSpaceNeeded() {
        assertEquals(64L shl 20, Names.freeSpaceNeeded(0))
        assertEquals((3L * 512 + 64) shl 20, Names.freeSpaceNeeded(512L shl 20))
    }
}
