/*
 * ROM patches kept inside the app (1.2.0): one list for all games, since a patch says which ROM it fits only when
 * it is applied. Each entry is the patch file unchanged, so exporting is a copy.
 * No Android dependency: unit tested on the PC (app/src/test).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import uprzx.core.patch.PatchFormat
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder

class PatchStore(private val root: File) {

    /** [game]: the game it was last applied to, so the list can say what each patch is for. */
    data class Entry(val name: String, val format: PatchFormat?, val size: Long, val game: String?)

    private fun file(name: String) = File(root, encode(name) + EXT)
    private fun gameFile(name: String) = File(root, encode(name) + GAME_EXT)

    fun list(): List<Entry> = (root.listFiles() ?: emptyArray())
        .filter { it.isFile && it.name.endsWith(EXT) }
        .map { f ->
            val name = decode(f.name.removeSuffix(EXT))
            Entry(name, formatOf(f), f.length(), gameFile(name).takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null })
        }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { e: Entry -> e.name }.thenBy { it.name })

    fun names(): List<String> = list().map { it.name }

    fun existing(name: String): String? = names().firstOrNull { it.equals(name.trim(), true) }

    fun get(name: String): File = file(name).takeIf { it.isFile } ?: throw IOException("This patch is no longer in the app")

    /** Adds an imported patch; a different patch with the same name gets a number, the same file is not added twice. */
    fun add(name: String, content: File): String {
        if (formatOf(content) == null) throw IOException("not a patch")
        val base = name.trim().take(MAX_NAME).trim().takeIf(::validName) ?: "Imported patch"
        var candidate = base
        var n = 2
        while (true) {
            val there = existing(candidate) ?: return put(candidate, content)
            if (sameContent(get(there), content)) return there
            candidate = "${base.take(MAX_NAME - 6).trim()} ($n)"
            n++
        }
    }

    /** The name of a patch already in the app with exactly this content, or null. */
    fun find(content: File): String? = names().firstOrNull { sameContent(get(it), content) }

    private fun put(name: String, content: File): String {
        if (!root.isDirectory && !root.mkdirs()) throw IOException("cannot create the patches folder")
        val temp = File(root, "saving.tmp")
        try {
            content.copyTo(temp, overwrite = true)
            if (!sameContent(temp, content)) throw IOException("the saved patch is damaged")
            move(temp, file(name))
        } finally {
            temp.delete()
        }
        return name
    }

    fun rename(from: String, to: String): String {
        val clean = to.trim()
        require(validName(clean)) { "bad name" }
        val there = existing(clean)
        if (there != null && there != from) throw IOException("There is already a patch called $there")
        if (clean != from) {
            move(get(from), file(clean))
            gameFile(clean).delete()
            gameFile(from).takeIf { it.isFile }?.let { move(it, gameFile(clean)) }
        }
        return clean
    }

    fun delete(name: String) {
        if (!get(name).delete()) throw IOException("cannot delete")
        gameFile(name).delete()
    }

    /** Remembers the game the patch applied to. */
    fun setGame(name: String, game: String) {
        if (file(name).isFile) gameFile(name).writeText(game)
    }

    private fun move(from: File, to: File) {
        if (!from.renameTo(to)) { // Windows (unit tests) does not replace an existing file
            if (!to.delete() || !from.renameTo(to)) throw IOException("cannot write the patch")
        }
    }

    companion object {
        const val MAX_NAME = 60
        /** Patches are read into memory to apply them; real ones are a few MB. */
        const val MAX_SIZE = 128L shl 20
        private const val EXT = ".patch"
        private const val GAME_EXT = ".game"

        fun validName(name: String): Boolean {
            val t = name.trim()
            return t.isNotEmpty() && t.length <= MAX_NAME && t.none { it < ' ' } && encode(t).length <= 200
        }

        fun formatOf(f: File): PatchFormat? = try {
            f.inputStream().use { input ->
                val head = ByteArray(PatchFormat.HEAD_LENGTH)
                var n = 0
                while (n < head.size) { val r = input.read(head, n, head.size - n); if (r < 0) break; n += r }
                PatchFormat.detect(head.copyOf(n))
            }
        } catch (_: IOException) {
            null
        }

        fun extension(format: PatchFormat?): String = when (format) {
            PatchFormat.IPS -> "ips"
            PatchFormat.UPS -> "ups"
            PatchFormat.BPS -> "bps"
            PatchFormat.XDELTA -> "xdelta"
            null -> "patch"
        }

        /** File name to suggest when exporting or sharing. */
        fun exportName(name: String, format: PatchFormat?) =
            name.replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1f]+"), "_").trim(' ', '.').ifEmpty { "patch" } + "." + extension(format)

        /** A name for an imported file: its name without the extension. */
        fun nameFor(fileName: String): String {
            val stem = fileName.substringBeforeLast('.').trim()
            return stem.ifEmpty { fileName.trim() }
        }

        /** Compared in chunks: two large patches need not be in memory at once. */
        private fun sameContent(a: File, b: File): Boolean {
            if (a.length() != b.length()) return false
            a.inputStream().buffered().use { x ->
                b.inputStream().buffered().use { y ->
                    val bx = ByteArray(65536)
                    val by = ByteArray(65536)
                    while (true) {
                        val n = x.readNBytesCompat(bx)
                        if (n != y.readNBytesCompat(by)) return false
                        if (n == 0) return true
                        for (i in 0 until n) if (bx[i] != by[i]) return false
                    }
                }
            }
        }

        private fun java.io.InputStream.readNBytesCompat(b: ByteArray): Int {
            var n = 0
            while (n < b.size) { val r = read(b, n, b.size - n); if (r < 0) break; n += r }
            return n
        }

        private fun encode(s: String) = URLEncoder.encode(s, "UTF-8").replace("*", "%2A").replace(".", "%2E")
        private fun decode(s: String) = URLDecoder.decode(s, "UTF-8")
    }
}
