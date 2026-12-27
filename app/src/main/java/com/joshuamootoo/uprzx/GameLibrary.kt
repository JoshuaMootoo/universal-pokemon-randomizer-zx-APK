/*
 * The games list (1.1.0): the ROMs folder the user chose, read only, with the name of each game remembered until its file
 * changes. The file-system part is Android's; the remembering is plain Kotlin, unit tested on the PC.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.File
import java.io.FileInputStream

/** One file of the ROMs folder. [game] is null for a file no handler would take. */
data class LibraryGame(val uri: Uri, val fileName: String, val folder: String, val game: GameId?, val saved: List<String>)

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
     * Every ROM file in [tree] and its folders (3 levels down), named from the cache in [cacheFile] or from the first bytes
     * of the file. Games first, alphabetically; other files after them.
     */
    fun scan(resolver: ContentResolver, tree: Uri, cacheFile: File, savedFor: (String) -> List<String>): List<LibraryGame> {
        val cache = (if (cacheFile.isFile) decode(cacheFile.readText()) else emptyList()).associateBy { it.key }
        val seen = mutableListOf<Known>()
        val out = mutableListOf<LibraryGame>()
        fun visit(docId: String, path: String, depth: Int) {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
                Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED)
            resolver.query(children, columns, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    if (c.getString(2) == Document.MIME_TYPE_DIR) {
                        if (depth < 3) visit(id, if (path.isEmpty()) name else "$path/$name", depth + 1)
                        continue
                    }
                    if (name.substringAfterLast('.', "").lowercase() !in extensions) continue
                    val size = if (c.isNull(3)) -1 else c.getLong(3)
                    val modified = if (c.isNull(4)) 0 else c.getLong(4)
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    val key = uri.toString()
                    val known = cache[key]?.takeIf { it.size == size && it.modified == modified }
                    val game = if (known != null) known.game else identify(resolver, uri, size)
                    seen += Known(key, size, modified, game)
                    out += LibraryGame(uri, name, path, game, game?.let { savedFor(it.name) } ?: emptyList())
                }
            }
        }
        visit(DocumentsContract.getDocumentId(Saf.folderDocument(tree)), "", 0)
        try {
            cacheFile.writeText(encode(seen))
        } catch (_: Exception) {
            // only a cache
        }
        return out.sortedWith(compareBy<LibraryGame>({ it.game?.generation ?: 99 }, { it.game?.let(RomCatalog::order) ?: 0 }, { it.fileName.lowercase() }))
    }

    private fun identify(resolver: ContentResolver, uri: Uri, size: Long): GameId? = try {
        resolver.openFileDescriptor(uri, "r")?.use { pfd ->
            FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                val length = if (size >= 0) size else ch.size()
                RomCatalog.identify(length) { offset, n ->
                    if (offset >= length) ByteArray(0) else {
                        val buf = java.nio.ByteBuffer.allocate(minOf(n.toLong(), length - offset).toInt())
                        var at = offset
                        while (buf.hasRemaining()) {
                            val got = ch.read(buf, at)
                            if (got <= 0) break
                            at += got
                        }
                        buf.array().copyOf(buf.position())
                    }
                }
            }
        }
    } catch (_: Exception) {
        null
    }
}
