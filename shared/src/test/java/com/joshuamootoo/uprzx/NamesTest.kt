/*
 * Unit tests for the helpers (no ROM, no phone).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class NamesTest {
    @Test fun sanitisedNamesAlwaysHaveAStemAndAnExtension() {
        assertEquals("Pokemon_-_Red_Version_USA.gb", Names.sanitise("Pokemon - Red Version (USA).gb"))
        assertEquals("rom.nds", Names.sanitise("ポケモン.nds"))
        assertEquals("noext.bin", Names.sanitise("noext"))
        assertEquals("rom.bin", Names.sanitise(""))
        assertEquals("rom.gba", Names.sanitise(".gba"))
        assertFalse(Names.sanitise("../../etc/x.gb").contains('/'))
    }

    @Test fun outputNameKeepsTheReadableName() {
        assertEquals("Pokémon Red (USA) randomized -5.gb", Names.outputName("Pokémon Red (USA).gb", -5, "gb"))
        assertEquals("a_b randomized 1.nds", Names.outputName("a/b.nds", 1, "nds"))
        assertEquals("rom randomized 1.gba", Names.outputName(".gba", 1, "gba"))
    }

    @Test fun layeredFsZipHoldsExactlyTheFolder() {
        val dir = java.nio.file.Files.createTempDirectory("uprzx").toFile()
        try {
            java.io.File(dir, "0004/romfs/a/0").mkdirs()
            java.io.File(dir, "0004/code.bin").writeBytes(ByteArray(3_000_000) { (it * 7).toByte() })
            java.io.File(dir, "0004/romfs/a/0/1").writeBytes(byteArrayOf(1, 2, 3))
            java.io.File(dir, "0004/romfs/empty").writeBytes(ByteArray(0))
            val zip = ByteArrayOutputStream()
            val sha = Streams.zipHashing(dir, zip)
            assertEquals(sha, Streams.sha256(zip.toByteArray().inputStream()))
            assertEquals(RomJob.treeSha256(dir), Streams.zipTreeSha256(zip.toByteArray().inputStream()))
            java.io.File(dir, "0004/romfs/a/0/1").writeBytes(byteArrayOf(1, 2, 4))
            assertNotEquals(RomJob.treeSha256(dir), Streams.zipTreeSha256(zip.toByteArray().inputStream()))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun freeSpace3DS() {
        val gb = 1L shl 30
        assertEquals(4 * gb + gb * 3 / 2, Names.freeSpaceToOpen3DS(4 * gb))
        assertEquals(8 * gb + gb * 3 / 2, Names.freeSpaceToRun3DS(4 * gb, OutputKind.FILE))
        assertTrue(Names.freeSpaceToRun3DS(4 * gb, OutputKind.ZIP) < Names.freeSpaceToRun3DS(4 * gb, OutputKind.FILE))
    }

    @Test fun seeds() {
        assertEquals(Names.SeedInput.Ok(null), Names.parseSeed("  "))
        assertEquals(Names.SeedInput.Ok(-987654321012345), Names.parseSeed("-987654321012345"))
        assertEquals(Names.SeedInput.Ok(Long.MAX_VALUE), Names.parseSeed("9223372036854775807"))
        assertEquals(Names.SeedInput.Invalid, Names.parseSeed("9223372036854775808"))
        assertEquals(Names.SeedInput.Invalid, Names.parseSeed("12a"))
    }

    @Test fun detects3DS() {
        val h = ByteArray(0x104)
        assertFalse(Names.looksLike3DS("a.nds", h))
        assertTrue(Names.looksLike3DS("a.CCI", ByteArray(0)))
        "NCSD".toByteArray().copyInto(h, 0x100)
        assertTrue(Names.looksLike3DS("a.bin", h))
        assertFalse(Names.looksLike3DS("a.bin", ByteArray(10)))
    }

    @Test fun reportsHavePathsRemoved() {
        assertEquals("x <path> (open failed) <uri> y",
            Names.scrubPaths("x /data/user/0/com.x/no_backup/work/a.nds (open failed) content://a/b?c y"))
        assertEquals("<path>", Names.scrubPaths("/storage/emulated/0/x"))
    }

    @Test fun swingHtmlBecomesPlainText() = assertEquals("a\nb", Names.plain("<html>a<br />b</b>"))

    @Test fun rnqsLength() {
        fun file(len: Int, payload: Int) = ByteBuffer.allocate(8 + payload).putInt(322).putInt(len).array()
        assertTrue(Names.rnqsLengthOk(file(10, 10)))
        assertFalse(Names.rnqsLengthOk(file(11, 10)))
        assertFalse(Names.rnqsLengthOk(file(-1, 10)))
        assertFalse(Names.rnqsLengthOk(file(Int.MAX_VALUE, 10)))
        assertFalse(Names.rnqsLengthOk(ByteArray(7)))
    }

    @Test fun outOfSpace() {
        assertTrue(Names.isOutOfSpace(RuntimeException("x", java.io.IOException("write failed: ENOSPC (No space left on device)"))))
        assertFalse(Names.isOutOfSpace(java.io.IOException("read failed: EIO")))
    }

    @Test fun copyHashes() {
        val data = ByteArray(3_000_000) { it.toByte() }
        val out = ByteArrayOutputStream()
        val h = Streams.copyHashing(data.inputStream(), out)
        assertArrayEquals(data, out.toByteArray())
        assertEquals(h, Streams.sha256(data.inputStream()))
        assertEquals(260, Streams.head(data.inputStream(), 260).size)
        assertEquals(3, Streams.head(ByteArray(3).inputStream(), 260).size)
    }

    @Test fun errorReportsHoldNoWindowsPaths() {
        assertEquals("java.io.IOException: <path>\n\tat x.y(Z.kt:3)",
            Names.scrubPaths("java.io.IOException: C:\\Users\\some one\\Pokemon (USA).nds (Access is denied)\n\tat x.y(Z.kt:3)"))
        assertEquals("a <path>", Names.scrubPaths("a \\\\server\\share\\x.nds"))
        assertEquals("see https://example.com/a", Names.scrubPaths("see https://example.com/a"))
    }

    /** 1.5.0 named the order files with Android's Uri.encode; the names must stay the same. */
    @Test fun orderFileNames() {
        assertEquals("Pokemon%20Platinum%20(USA%2C%20revision%201)", orderName("Pokemon Platinum (USA, revision 1)"))
        assertEquals("%C3%A9", orderName("\u00e9"))
    }
}
