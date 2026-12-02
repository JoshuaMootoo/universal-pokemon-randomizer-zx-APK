/*
 * The games list names each of Joshua's ROMs as the engine does (baseline.tsv has the engine's names). Skipped without
 * ROMs, so it passes on GitHub. Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class RomCatalogTest {
    private val root = File("..").canonicalFile

    private fun source(f: File) = ByteSource { offset, length ->
        RandomAccessFile(f, "r").use { r ->
            if (offset >= r.length()) ByteArray(0) else {
                val b = ByteArray(minOf(length.toLong(), r.length() - offset).toInt())
                r.seek(offset); r.readFully(b); b
            }
        }
    }

    @Test fun everyTestRomIsNamedAsTheEngineNamesIt() {
        val expected = File(root, "tools/golden/manifests/baseline.tsv").readLines().filter { !it.startsWith("#") }.drop(1)
            .map { it.split("\t") }.associate { it[0] to (it[6] to it[4]) }
        val roms = File(root, "testroms").listFiles()?.filter { it.isFile && it.name in expected } ?: emptyList()
        assumeTrue("SKIPPED: no ROMs in testroms", roms.isNotEmpty())
        val wrong = roms.mapNotNull { f ->
            val id = RomCatalog.identify(f.length(), source(f))
            val (name, gen) = expected.getValue(f.name)
            if (id == GameId(name, gen.toInt())) null else "${f.name}: $id, engine says $name"
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun releaseOrder() {
        val order = listOf("Ruby (U)", "Sapphire (U)", "Emerald (U)", "Fire Red (U) 1.0", "Leaf Green (U) 1.0").map { RomCatalog.order(GameId(it, 3)) }
        assertEquals(order.sorted(), order)
        assertTrue(RomCatalog.order(GameId("Pokemon X", 6)) < RomCatalog.order(GameId("Pokemon Alpha Sapphire", 6)))
        assertEquals(Int.MAX_VALUE, RomCatalog.order(GameId("Pokemon Nothing", 4)))
    }

    @Test fun otherFilesAreNotGames() {
        val rnd = java.util.Random(1)
        for (size in listOf(0, 3, 0x104, 0x150, 1 shl 20, 16 shl 20)) {
            val b = ByteArray(size).also { rnd.nextBytes(it) }
            assertNull(RomCatalog.identify(b.size.toLong()) { o, n -> b.copyOfRange(o.toInt().coerceAtMost(b.size), (o + n).toInt().coerceAtMost(b.size)) })
        }
        val cia = ByteArray(0x3000) // claims to be a CIA, points past its end
        cia[0] = 0x20; cia[1] = 0x20; cia[8] = 0xFF.toByte(); cia[9] = 0xFF.toByte(); cia[10] = 0xFF.toByte(); cia[11] = 0x7F
        assertNull(RomCatalog.identify(cia.size.toLong()) { o, n -> if (o >= cia.size) ByteArray(0) else cia.copyOfRange(o.toInt(), (o + n).toInt().coerceAtMost(cia.size)) })
    }

    @Test fun libraryCacheRoundTrip() {
        val e = listOf(GameLibrary.Known("content://x/1", 5, 6, GameId("Pokemon Red (U)", 1)), GameLibrary.Known("a b", 1, 2, null))
        assertEquals(e, GameLibrary.decode(GameLibrary.encode(e)))
        assertEquals(emptyList<GameLibrary.Known>(), GameLibrary.decode("rubbish\n\t\t\n"))
    }
}
