/*
 * Names a game from the first bytes of its file, without loading it, for the games list (1.1.0). Uses the engine's own
 * tables (config/gen*_offsets.ini) and the same header checks as the engine's handlers. Only for display and the saved
 * settings count: opening the game still goes through the engine, which has the final word.
 * No Android dependency: unit tested on the PC.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import uprzx.core.Engine

/** Reads [length] bytes at [offset]; fewer at the end of the file. */
fun interface ByteSource {
    fun read(offset: Long, length: Int): ByteArray
}

data class GameId(val name: String, val generation: Int)

object RomCatalog {
    private class Entry(val name: String, val values: Map<String, String>) {
        fun int(key: String): Int? = values[key]?.let { v ->
            if (v.startsWith("0x", true)) v.substring(2).toIntOrNull(16) else v.toIntOrNull()
        }
    }

    private val tables: Map<Int, List<Entry>> by lazy { (1..7).associateWith { read("gen${it}_offsets.ini") } }

    private fun read(file: String): List<Entry> {
        val text = Engine::class.java.getResourceAsStream("/com/dabomstew/pkrandom/config/$file")!!.use { it.readBytes() }
            .toString(Charsets.UTF_8)
        val out = mutableListOf<Entry>()
        var name: String? = null
        var values = mutableMapOf<String, String>()
        for (raw in text.lineSequence()) {
            val line = raw.substringBefore("//").trim()
            if (line.startsWith("[") && line.endsWith("]")) {
                name?.let { out += Entry(it, values) }
                name = line.substring(1, line.length - 1)
                values = mutableMapOf()
            } else if ('=' in line && name != null) {
                val key = line.substringBefore('=').trim()
                if (key !in values) values[key] = line.substringAfter('=').trim() // the first line wins, as the engine reads it
            }
        }
        name?.let { out += Entry(it, values) }
        return out
    }

    /** Position in the engine's table, which lists the games in release order; for sorting the list. */
    fun order(id: GameId): Int = tables[id.generation]?.indexOfFirst { (if (id.generation == 3) it.name else "Pokemon " + it.name) == id.name }
        ?.takeIf { it >= 0 } ?: Int.MAX_VALUE

    private fun ascii(b: ByteArray, at: Int, n: Int) = if (b.size < at + n) null else String(b, at, n, Charsets.ISO_8859_1)

    /** The engine's name for the game in this file, or null if no handler would take it. */
    fun identify(size: Long, src: ByteSource): GameId? = try {
        gb(size, src) ?: gba(size, src) ?: nds(src) ?: ctr(src)
    } catch (_: Exception) {
        null
    }

    /** Gen1/Gen2RomHandler.checkRomEntry: exact header CRC first, then entries without one. */
    private fun gb(size: Long, src: ByteSource): GameId? {
        if (size > 8L shl 20 || size < 0x150) return null
        val h = src.read(0, 0x150)
        if (h.size < 0x150) return null
        val version = h[0x14C].toInt() and 0xFF
        val nonJap = h[0x14A].toInt() and 0xFF
        val crc = ((h[0x14E].toInt() and 0xFF) shl 8) or (h[0x14F].toInt() and 0xFF)
        for (gen in 1..2) {
            val matches = tables.getValue(gen).filter { e ->
                val game = e.values["Game"] ?: return@filter false
                val at = if (gen == 1) 0x134 else 0x13F
                ascii(h, at, game.length) == game && e.int("Version") == version && e.int("NonJapanese") == nonJap
            }
            val e = matches.firstOrNull { it.int("CRCInHeader") == crc } ?: matches.firstOrNull { it.int("CRCInHeader") == null }
            if (e != null) return GameId("Pokemon " + e.name, gen)
        }
        return null
    }

    /** Gen3RomHandler: size, code at 0xAC and version at 0xBC (the engine also checks the game data; this does not). */
    private fun gba(size: Long, src: ByteSource): GameId? {
        if (size != 8L shl 20 && size != 16L shl 20 && size != 32L shl 20) return null
        val h = src.read(0, 0xC0)
        val code = ascii(h, 0xAC, 4) ?: return null
        val version = h[0xBC].toInt() and 0xFF
        val e = tables.getValue(3).firstOrNull { it.values["Game"] == code && it.int("Version") == version } ?: return null
        return GameId(e.name, 3)
    }

    /** Gen4/Gen5RomHandler.entryFor: code at 0x0C, version at 0x1E. */
    private fun nds(src: ByteSource): GameId? {
        val h = src.read(0, 0x20)
        val code = ascii(h, 0x0C, 4) ?: return null
        if (h.size < 0x1F) return null
        val version = h[0x1E].toInt()
        for (gen in 4..5) {
            val e = tables.getValue(gen).firstOrNull { it.values["Game"] == code && it.int("Version")?.toByte()?.toInt() == version }
            if (e != null) return GameId("Pokemon " + e.name, gen)
        }
        return null
    }

    /** Gen6/Gen7RomHandler.entryFor, with the CXI found as NCCH.getCXIOffsetInFile does. */
    private fun ctr(src: ByteSource): GameId? {
        val start = cxiOffset(src) ?: return null
        val h = src.read(start + 0x118, 0x48)
        if (h.size < 0x48) return null
        val titleId = (7 downTo 0).joinToString("") { "%02X".format(h[it]) }
        val product = String(h, 0x38, 0x10, Charsets.UTF_8).trim { it <= ' ' || it == '\u0000' }
        for (gen in 6..7) {
            val e = tables.getValue(gen).firstOrNull { it.values["Game"] == product && it.values["TitleId"] == titleId }
            if (e != null) return GameId("Pokemon " + e.name, gen)
        }
        return null
    }

    private fun le32(b: ByteArray, at: Int) = (b[at].toLong() and 0xFF) or ((b[at + 1].toLong() and 0xFF) shl 8) or
        ((b[at + 2].toLong() and 0xFF) shl 16) or ((b[at + 3].toLong() and 0xFF) shl 24)

    private fun align64(n: Long) = (n + 63) / 64 * 64

    private fun cxiOffset(src: ByteSource): Long? {
        val head = src.read(0, 0x104)
        if (head.size < 0x104) return null
        if (le32(head, 0) == 0x2020L) { // maybe a CIA
            val content = align64(align64(align64(align64(0x2020) + le32(head, 8)) + le32(head, 0x0C)) + le32(head, 0x10))
            if (ascii(src.read(content + 0x100, 4), 0, 4) == "NCCH") return content
        }
        return when (ascii(head, 0x100, 4)) {
            "NCCH" -> 0L
            "NCSD" -> 0x4000L
            else -> null
        }
    }
}
