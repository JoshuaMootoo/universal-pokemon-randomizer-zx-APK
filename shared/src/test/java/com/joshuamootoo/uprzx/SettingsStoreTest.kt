/*
 * Saved settings list (no ROM, no phone).
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class SettingsStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val root by lazy { tmp.newFolder("store") }
    private val store by lazy { SettingsStore(root) }
    private fun content(s: String) = tmp.newFile().apply { writeText(s) }

    @Test fun eachGameHasItsOwnList() {
        store.put("Pokemon Black (U)", "Nuzlocke", content("a"))
        store.put("Pokemon Black (U)", "casual", content("b"))
        store.put("Emerald (U)", "Nuzlocke", content("c"))
        assertEquals(listOf("casual", "Nuzlocke"), store.list("Pokemon Black (U)"))
        assertEquals(listOf("Nuzlocke"), store.list("Emerald (U)"))
        assertEquals(emptyList<String>(), store.list("Red (U)"))
        assertEquals("a", store.get("Pokemon Black (U)", "Nuzlocke").readText())
        assertEquals("c", store.get("Emerald (U)", "Nuzlocke").readText())
    }

    @Test fun survivesARestart() {
        store.put("G", "x", content("a"))
        assertEquals(listOf("x"), SettingsStore(root).list("G"))
    }

    @Test fun saveReplacesTheSameNameIgnoringCase() {
        store.put("G", "Hard", content("1"))
        store.put("G", "hard ", content("2"))
        assertEquals(1, store.list("G").size)
        assertEquals("2", store.get("G", store.list("G").single()).readText())
    }

    @Test fun importKeepsADifferentEntryAndDoesNotDuplicateTheSameOne() {
        assertEquals("s", store.add("G", "s", content("1")))
        assertEquals("s", store.add("G", "s", content("1")))
        assertEquals("s (2)", store.add("G", "s", content("2")))
        assertEquals("s (2)", store.add("G", "s", content("2")))
        assertEquals("1", store.get("G", "s").readText())
        assertEquals("Imported settings", store.add("G", "   ", content("3")))
        val long = "n".repeat(200)
        assertEquals(40, store.add("G", long, content("4")).length)
        assertTrue(store.add("G", long, content("5")).length <= 40)
    }

    @Test fun renameAndDelete() {
        store.put("G", "a", content("1"))
        store.put("G", "b", content("2"))
        assertThrows(IOException::class.java) { store.rename("G", "a", "B") }
        assertEquals(listOf("a", "b"), store.list("G"))
        store.rename("G", "a", "A")
        assertEquals("1", store.get("G", "A").readText())
        store.rename("G", "A", "c")
        assertEquals(listOf("b", "c"), store.list("G"))
        store.delete("G", "b")
        assertEquals(listOf("c"), store.list("G"))
        assertThrows(IOException::class.java) { store.get("G", "b") }
    }

    @Test fun oddNamesStayInsideTheirFolder() {
        for (n in listOf("..", "../x", "a/b", "é ポケ", "50% + more*", "con.rnqs", "a\\b", ".")) {
            assertEquals(n, store.put("../game", n, content(n)))
            assertEquals(n, store.get("../game", n).readText())
            assertTrue(n in store.list("../game"))
        }
        assertEquals(listOf("store"), root.parentFile!!.listFiles()!!.filter { it.isDirectory }.map { it.name })
        assertEquals(1, root.listFiles()!!.size)
    }

    @Test fun invalidNames() {
        assertFalse(SettingsStore.validName(" "))
        assertFalse(SettingsStore.validName("n".repeat(41)))
        assertFalse(SettingsStore.validName("a\nb"))
        assertFalse(SettingsStore.validName("ポ".repeat(40))) // too long as a file name
        assertTrue(SettingsStore.validName("Hard mode 2"))
    }

    @Test fun exportNames() {
        assertEquals("a_b.rnqs", SettingsStore.exportName("a/b"))
        assertEquals("settings.rnqs", SettingsStore.exportName(".."))
    }
}
