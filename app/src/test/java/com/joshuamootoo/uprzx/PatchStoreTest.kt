/*
 * Patches kept in the app (no ROM, no phone).
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uprzx.core.patch.PatchFormat
import java.io.File
import java.io.IOException

class PatchStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val root by lazy { tmp.newFolder("patches") }
    private val store by lazy { PatchStore(root) }
    private fun patch(magic: String, body: String = "x") = tmp.newFile().apply { writeBytes((magic + body).toByteArray()) }
    private fun xdelta(body: String) = tmp.newFile().apply { writeBytes(byteArrayOf(0xD6.toByte(), 0xC3.toByte(), 0xC4.toByte(), 0) + body.toByteArray()) }

    @Test fun keepsPatchesWithTheirFormat() {
        store.add("Renegade Platinum", xdelta("a"))
        store.add("hack", patch("BPS1"))
        store.add("old", patch("PATCH"))
        store.add("u", patch("UPS1"))
        assertEquals(listOf("hack", "old", "Renegade Platinum", "u"), store.names())
        assertEquals(listOf(PatchFormat.BPS, PatchFormat.IPS, PatchFormat.XDELTA, PatchFormat.UPS), store.list().map { it.format })
        assertEquals(listOf("hack", "old", "Renegade Platinum", "u"), PatchStore(root).names())
    }

    @Test fun refusesFilesThatAreNotPatches() {
        assertThrows(IOException::class.java) { store.add("rom", patch("NOPE!")) }
        assertTrue(store.names().isEmpty())
    }

    @Test fun sameNameGetsANumberButTheSameFileIsNotAddedTwice() {
        val a = patch("BPS1", "a")
        assertEquals("Hack", store.add("Hack", a))
        assertEquals("Hack", store.add("Hack", a))
        assertEquals("Hack (2)", store.add("hack", patch("BPS1", "b")))
        assertEquals("Hack", store.find(patch("BPS1", "a")))
        assertNull(store.find(patch("BPS1", "c")))
    }

    @Test fun renameKeepsTheGameAndDeleteRemovesIt() {
        store.add("A", patch("UPS1"))
        store.setGame("A", "Pokemon Platinum (U)")
        assertEquals("Pokemon Platinum (U)", store.list().single().game)
        assertEquals("B", store.rename("A", "B"))
        assertEquals(listOf("B"), store.names())
        assertEquals("Pokemon Platinum (U)", store.list().single().game)
        store.add("C", patch("UPS1", "c"))
        assertThrows(IOException::class.java) { store.rename("B", "c") }
        store.delete("B")
        assertEquals(listOf("C"), store.names())
        assertEquals(listOf("C.patch"), root.list()!!.toList())
        assertThrows(IOException::class.java) { store.get("B") }
    }

    @Test fun namesAreSafeFiles() {
        store.add("../x/..", patch("BPS1"))
        assertEquals(listOf("../x/.."), store.names())
        assertTrue(root.listFiles()!!.all { it.parentFile == root })
        assertEquals("a_b.xdelta", PatchStore.exportName("a/b", PatchFormat.XDELTA))
        assertEquals("Renegade Platinum", PatchStore.nameFor("Renegade Platinum.xdelta"))
        assertFalse(PatchStore.validName(" "))
        assertFalse(PatchStore.validName("x".repeat(61)))
    }

    @Test fun patchedGameNames() {
        assertEquals("Platinum.nds", Names.patchedName("Platinum.nds", emptyList()))
        assertEquals("Platinum (Renegade + Fix).nds", Names.patchedName("Platinum.nds", listOf("Renegade", "Fix")))
        assertEquals("Platinum (a_b).nds", Names.savedPatchedName("Platinum (a/b).nds"))
    }
}
