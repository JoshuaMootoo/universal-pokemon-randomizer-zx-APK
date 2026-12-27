/*
 * Menu styles: readable in every theme, and matched to the right console (no ROM, no phone).
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import org.junit.Assert.*
import org.junit.Test

class MenuStyleTest {
    @Test fun everyStyleIsReadableInEveryTheme() {
        val problems = mutableListOf<String>()
        for (style in MenuStyle.entries) for (t in AppTheme.entries) for (dark in listOf(false, true)) {
            val m = MenuColors(style, t, dark)
            fun check(what: String, a: Int, b: Int, min: Double = 4.5) {
                val c = Shades.contrast(a, b)
                if (c < min) problems += "$style $t dark=$dark $what: %.2f < $min".format(c)
            }
            for ((name, bg) in listOf("page" to m.page, "stripe" to m.page2, "second stripe" to m.page3, "card" to m.card)) {
                check("text on $name", m.text, bg, 7.0)
                check("coloured text on $name", m.accent, bg)
                check("errors on $name", m.error, bg)
            }
            check("on coloured text's colour", m.onAccent, m.accent)
            check("button", m.onSlot, m.slot)
            check("lower half of a button", m.onSlot, m.slotLow)
            check("main button", m.onAction, m.action)
            check("lower half of the main button", m.onAction, m.actionLow)
            check("top bar", m.onHeader, m.header)
            check("bottom bar", m.onFooter, m.footer)
            check("tick on a card", m.select, m.card, 2.5)
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun styleFollowsTheGeneration() {
        val expected = listOf(null to "TOUCH", 1 to "GAME_BOY", 2 to "GAME_BOY", 3 to "ADVANCE", 4 to "TOUCH", 5 to "TOUCH", 6 to "TOUCH", 7 to "TOUCH")
        for ((generation, style) in expected) assertEquals("$generation", style, MenuStyle.resolve(null, generation).name)
    }

    @Test fun chosenStyleWinsOverTheGame() {
        assertEquals(MenuStyle.GAME_BOY, MenuStyle.resolve("GAME_BOY", 5))
        assertEquals(MenuStyle.ADVANCE, MenuStyle.resolve("REMOVED_IN_A_LATER_VERSION", 3))
    }
}
