/*
 * The games list (1.1.0): the ROMs folder the user chose, read only, with the name of each game remembered until its file
 * changes. The file system is behind Platform; the rest is unit tested on the PC.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import java.io.File
import java.io.IOException

/** One file of the ROMs folder. [game] is null for a file no handler would take. */
data class LibraryGame(val uri: FileRef, val fileName: String, val folder: String, val game: GameId?, val saved: List<String>)

object GameLibrary {
    /** A file whose game is already known: same document, same size and date. */
    data class Known(val key: String, val size: Long, val modified: Long, val game: GameId?)

    private val extensions = setOf("gb", "sgb", "gbc", "gba", "nds", "3ds", "cci", "cxi", "cia", "app")

    fun encode(list: List<Known>) = list.joinToString("") {
        listOf(it.key.replace('\t', ' ').replace('\n', ' '), it.size, it.modified, it.game?.name ?: "", it.game?.generation ?: 0)
            .joinToString("\t") + "\n"
    }

    fun decode(text: String): List<Known> = text.lines().mapNotNull { line ->
        val c = line.split("\t")
        if (c.size != 5) return@mapNotNull null
        val size = c[1].toLongOrNull() ?: return@mapNotNull null
        val modified = c[2].toLongOrNull() ?: return@mapNotNull null
        val gen = c[4].toIntOrNull() ?: return@mapNotNull null
        Known(c[0], size, modified, if (c[3].isEmpty()) null else GameId(c[3], gen))
    }

    /**
     * Every ROM file in [folder] and its folders (3 levels down), named from the cache in [cacheFile] or from the first bytes
     * of the file. Games first, alphabetically; other files after them.
     */
    fun scan(os: Platform, folder: FileRef, cacheFile: File, savedFor: (String) -> List<String>): List<LibraryGame> {
        val cache = (if (cacheFile.isFile) decode(cacheFile.readText()) else emptyList()).associateBy { it.key }
        val seen = mutableListOf<Known>()
        val out = mutableListOf<LibraryGame>()
        fun visit(files: List<PatchNode>, path: String, depth: Int) {
            for (f in files) {
                if (f.isDir) {
                    if (depth < 3) visit(try { f.children() } catch (_: IOException) { continue }, if (path.isEmpty()) f.name else "$path/${f.name}", depth + 1)
                    continue
                }
                if (f.name.substringAfterLast('.', "").lowercase() !in extensions) continue
                val known = cache[f.id]?.takeIf { it.size == f.size && it.modified == f.modified }
                val ref = FileRef(f.id)
                val game = if (known != null) known.game else identify(os, ref, f.size)
                seen += Known(f.id, f.size, f.modified, game)
                out += LibraryGame(ref, f.name, path, game, game?.let { savedFor(it.name) } ?: emptyList())
            }
        }
        visit(os.node(folder).children(), "", 0)
        try {
            cacheFile.writeText(encode(seen))
        } catch (_: Exception) {
            // only a cache
        }
        return out.sortedWith(compareBy<LibraryGame>({ it.game?.generation ?: 99 }, { it.game?.let(RomCatalog::order) ?: 0 }, { it.fileName.lowercase() }))
    }

    private fun identify(os: Platform, file: FileRef, size: Long): GameId? = try {
        os.read(file, size) { length, source -> RomCatalog.identify(length, source) }
    } catch (_: Exception) {
        null
    }
}
