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
        assertEquals("hack (2)", store.add("hack", patch("BPS1", "b")))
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

    @Test fun groupsHoldPatchesAndSurviveRenames() {
        store.add("Renegade", patch("BPS1", "a"), "Renegade Platinum")
        store.add("Fix", patch("BPS1", "b"))
        assertEquals("Platinum hacks", store.createGroup("Platinum hacks"))
        assertEquals("Platinum hacks", store.createGroup("platinum HACKS")) // the same group
        assertEquals(listOf("Platinum hacks", "Renegade Platinum"), store.groups())
        assertEquals("Renegade Platinum", store.list().first { it.name == "Renegade" }.group)
        assertNull(store.list().first { it.name == "Fix" }.group)

        store.setGroup("Fix", "Renegade Platinum")
        assertEquals("R", store.rename("Fix", "R"))
        assertEquals("Renegade Platinum", store.list().first { it.name == "R" }.group)

        assertEquals("Renegade", store.renameGroup("Renegade Platinum", "Renegade"))
        assertEquals(listOf("Renegade", "Renegade"), store.list().map { it.group })
        assertThrows(IOException::class.java) { store.renameGroup("Renegade", "platinum hacks") }

        store.deleteGroup("Renegade")
        assertEquals(listOf("Platinum hacks"), store.groups()) // the empty group made by hand stays
        assertTrue(store.list().all { it.group == null })
        assertEquals(listOf("R", "Renegade"), store.names().sorted())

        store.setGroup("R", "New")
        store.delete("R")
        assertFalse(root.list()!!.any { it.endsWith(".group") && it.startsWith("R.") })
    }

    @Test fun patchesKeepTheOrderGivenWithinTheirGroup() {
        store.add("A", patch("BPS1", "a"), "Hack")
        store.add("B", patch("BPS1", "b"), "Hack")
        store.add("C", patch("BPS1", "c"), "Hack")
        store.add("Other", patch("BPS1", "o"))
        assertEquals(listOf("A", "B", "C", "Other"), store.names())
        store.reorder("C", -1)
        store.reorder("C", -1)
        store.reorder("C", -1) // already first: nothing
        store.reorder("Other", -1) // alone in "no group": nothing
        assertEquals(listOf("C", "A", "B"), store.list().filter { it.group == "Hack" }.map { it.name })
        assertEquals("D", store.rename("A", "D"))
        assertEquals(listOf("C", "D", "B"), store.list().filter { it.group == "Hack" }.map { it.name })
        store.delete("C")
        store.add("E", patch("BPS1", "e"), "Hack") // new ones go last
        assertEquals(listOf("D", "B", "E"), store.list().filter { it.group == "Hack" }.map { it.name })
        assertThrows(IOException::class.java) { store.reorder("gone", 1) }
        store.arrange(listOf("E", "D", "gone", "B")) // after a drag
        assertEquals(listOf("E", "D", "Other", "B"), store.names()) // Other keeps its place
    }

    @Test fun oldSharedPatchesMoveToTheirGame() {
        // 1.2.0 layout: everything at the top level.
        store.add("Renegade", patch("BPS1", "a"), "Renegade Platinum")
        store.add("Speed", patch("BPS1", "b"), "Renegade Platinum")
        store.add("Fix", patch("BPS1", "c"))
        store.add("Loose", patch("BPS1", "d"))
        store.createGroup("Empty")
        store.setGame("Renegade", "Pokemon Platinum (U)")
        store.setGame("Fix", "Pokemon Emerald (U)")
        store.arrange(listOf("Speed", "Renegade", "Fix", "Loose"))

        assertEquals(3, PatchStore.migrate(root, null)) // opening a game: only patches with a known game move
        assertEquals(listOf("Loose"), PatchStore.unsorted(root))
        assertEquals(1, PatchStore.migrate(root, "Pokemon Red (U)")) // the user said they are for Red
        assertEquals(emptyList<String>(), store.names())
        val plat = PatchStore.forGame(root, "Pokemon Platinum (U)")
        assertEquals(listOf("Speed", "Renegade"), plat.names()) // with its group-mate, order kept
        assertEquals(listOf("Renegade Platinum"), plat.groups())
        assertEquals(listOf("Fix"), PatchStore.forGame(root, "Pokemon Emerald (U)").names())
        val red = PatchStore.forGame(root, "Pokemon Red (U)")
        assertEquals(listOf("Loose"), red.names()) // used with no game: goes to the one being opened
        assertEquals(listOf("Empty"), red.groups())
        assertEquals(0, PatchStore.migrate(root, "Pokemon Red (U)"))
        assertEquals(listOf("Speed", "Renegade"), plat.names())
    }

    @Test fun patchedGameNames() {
        assertEquals("Platinum.nds", Names.patchedName("Platinum.nds", emptyList()))
        assertEquals("Platinum (Renegade + Fix).nds", Names.patchedName("Platinum.nds", listOf("Renegade", "Fix")))
        assertEquals("Platinum (a_b).nds", Names.savedPatchedName("Platinum (a/b).nds"))
    }
}
