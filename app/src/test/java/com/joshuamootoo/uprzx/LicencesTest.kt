/*
 * Licence texts are packaged and complete. Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import org.junit.Assert.*
import org.junit.Test

class LicencesTest {
    @Test fun wholeGpl() {
        val t = Licences.text(LICENCE)
        assertTrue(t.contains("GNU GENERAL PUBLIC LICENSE"))
        assertTrue(t.contains("END OF TERMS AND CONDITIONS"))
    }

    @Test fun thirdParty() {
        val t = Licences.text(THIRD_PARTY)
        for (part in listOf("Dabomstew", "Ajarmar", "Kaphotics", "Nick Kraayenbrink", "loadingNOW", "Lasse Collin", "Press Start 2P", "SIL OPEN FONT LICENSE", "Apache License", "END OF TERMS AND CONDITIONS")) {
            assertTrue(part, t.contains(part))
        }
    }

    @Test fun joiningLinesChangesOnlySpaces() {
        for (p in listOf(LICENCE, THIRD_PARTY)) {
            val t = Licences.text(p)
            assertEquals(t.filterNot { it.isWhitespace() }, Licences.paragraphs(t).joinToString("").filterNot { it.isWhitespace() })
        }
        val long = "a".repeat(50)
        assertEquals(listOf("$long b", "c\nd"), Licences.paragraphs("  $long\nb\n\nc\nd\n"))
    }

    @Test fun backFromLicences() {
        assertEquals(ABOUT, parentOf(LICENCE))
        assertEquals(ABOUT, parentOf(THIRD_PARTY))
        assertEquals(APP_SETTINGS, parentOf(ABOUT))
        assertEquals("", parentOf(APP_SETTINGS))
        assertEquals("", parentOf("Wild Pokemon"))
    }
}
