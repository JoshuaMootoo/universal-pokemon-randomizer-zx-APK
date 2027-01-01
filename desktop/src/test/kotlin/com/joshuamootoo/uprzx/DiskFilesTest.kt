/*
 * Files on a PC's disk, on made-up files. Runs on GitHub's Windows machine too, where open files cannot be deleted.
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uprzx.core.patch.RomPatcher
import java.io.File

class DiskFilesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun neverOverwrites() {
        val f = DiskFolder(temp.root)
        assertEquals("a.nds", f.create("a.nds").name)
        assertEquals("a (1).nds", f.create("a.nds").name)
        assertEquals("b.c", f.createDir("b.c").name)
        assertEquals("b.c (1)", f.createDir("b.c").name)
    }

    @Test fun deletingAFolderTakesWhatIsInIt() {
        val d = DiskFolder(temp.root).createDir("x")
        d.createDir("y").create("z")
        assertTrue(d.delete())
        assertEquals(0, temp.root.list()!!.size)
    }

    @Test fun prefsAreKept() {
        val file = File(temp.root, "p/app.properties")
        FilePrefs(file).edit().putString("a", "C:\\Games\\Pokémon é").putInt("b", 7).putBoolean("c", true).putString("d", "x").apply()
        FilePrefs(file).edit().remove("d").apply()
        val p = FilePrefs(file)
        assertEquals("C:\\Games\\Pokémon é", p.getString("a", null))
        assertEquals(7, p.getInt("b", 0))
        assertTrue(p.getBoolean("c", false))
        assertNull(p.getString("d", null))
    }

    @Test fun theAppsOwnFoldersHaveShortNames() {
        val os = DesktopPlatform(File(temp.root, "home"), File(temp.root, "docs").apply { mkdirs() })
        val home = os.makeHome()!!
        val output = File(home.file, "Output").apply { mkdirs() }
        assertEquals("UPRZX/Output", os.folderName(output.ref))
        assertEquals(temp.root.path, os.folderName(temp.root.ref))
        assertNull(os.folderName(File(temp.root, "gone").ref))
        assertTrue(os.same(output.ref, File(output, "../Output").ref))
    }

    /** Taking a patch off and putting it on again writes the same files again: Windows refuses that while they are still mapped. */
    @Test fun aPatchedFileCanBeReplacedAndDeletedStraightAway() {
        fun fixture(n: String) = File("../core/src/test/resources/uprzx/patch/$n").readBytes()
        val rom = File(temp.root, "rom.gba")
        val out = File(temp.root, "patched.gba")
        for (ext in listOf("ips", "ups", "bps", "xdelta")) repeat(2) {
            rom.writeBytes(fixture("source.dat"))
            RomPatcher.apply(rom, fixture("short.$ext"), out)
            assertArrayEquals(ext, fixture("short.dat"), out.readBytes())
            assertTrue(rom.delete())
        }
        assertTrue(out.delete())
    }
}
