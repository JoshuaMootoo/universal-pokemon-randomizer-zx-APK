/*
 * Settings saved inside the app, one folder per game. Each entry is an ordinary .rnqs file, so exporting is a copy.
 * No Android dependency: unit tested on the PC (app/src/test).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder

class SettingsStore(private val root: File) {

    private fun dir(game: String) = File(root, encode(game))
    private fun file(game: String, name: String) = File(dir(game), encode(name) + EXT)

    /** Saved names for this game, alphabetical. */
    fun list(game: String): List<String> = (dir(game).listFiles() ?: emptyArray())
        .filter { it.isFile && it.name.endsWith(EXT) }
        .map { decode(it.name.removeSuffix(EXT)) }
        .sortedWith(String.CASE_INSENSITIVE_ORDER.thenBy { it })

    /** The existing entry with this name, ignoring case ("Nuzlocke" and "nuzlocke" are the same entry to a person). */
    fun existing(game: String, name: String): String? = list(game).firstOrNull { it.equals(name.trim(), true) }

    fun get(game: String, name: String): File =
        file(game, name).takeIf { it.isFile } ?: throw IOException("These saved settings no longer exist")

    /** Writes the entry, replacing one of the same name. A failure part-way leaves the old entry untouched. */
    fun put(game: String, name: String, content: File): String {
        val clean = name.trim()
        require(validName(clean)) { "bad name" }
        val old = existing(game, clean)
        val d = dir(game)
        if (!d.isDirectory && !d.mkdirs()) throw IOException("cannot create the settings folder")
        val temp = File(d, "saving.tmp")
        try {
            content.copyTo(temp, overwrite = true)
            if (!temp.readBytes().contentEquals(content.readBytes())) throw IOException("the saved settings are damaged")
            move(temp, file(game, old ?: clean))
        } finally {
            temp.delete()
        }
        if (old != null && old != clean) move(file(game, old), file(game, clean)) // new capitals
        return clean
    }

    /** Adds an imported file; a different entry with the same name is kept and the new one gets a number. */
    fun add(game: String, name: String, content: File): String {
        val base = name.trim().take(MAX_NAME).trim().takeIf(::validName) ?: "Imported settings"
        var candidate = base
        var n = 2
        while (true) {
            val there = existing(game, candidate) ?: return put(game, candidate, content)
            if (get(game, there).readBytes().contentEquals(content.readBytes())) return there
            candidate = "${base.take(MAX_NAME - 6).trim()} ($n)"
            n++
        }
    }

    fun rename(game: String, from: String, to: String): String {
        val clean = to.trim()
        require(validName(clean)) { "bad name" }
        val there = existing(game, clean)
        if (there != null && there != from) throw IOException("There are already saved settings called $there")
        if (clean != from) move(get(game, from), file(game, clean))
        return clean
    }

    fun delete(game: String, name: String) {
        if (!get(game, name).delete()) throw IOException("cannot delete")
    }

    private fun move(from: File, to: File) {
        if (!from.renameTo(to)) { // Windows (unit tests) does not replace an existing file
            if (!to.delete() || !from.renameTo(to)) throw IOException("cannot write the saved settings")
        }
    }

    companion object {
        const val MAX_NAME = 40
        private const val EXT = ".rnqs"

        fun validName(name: String): Boolean {
            val t = name.trim()
            return t.isNotEmpty() && t.length <= MAX_NAME && t.none { it < ' ' } && encode(t).length <= 200
        }

        /** Any name becomes a safe file name, and back. Dots are encoded too, so "." and ".." cannot occur. */
        private fun encode(s: String) = URLEncoder.encode(s, "UTF-8").replace("*", "%2A").replace(".", "%2E")
        private fun decode(s: String) = URLDecoder.decode(s, "UTF-8")

        /** File name to suggest when exporting or sharing. */
        fun exportName(name: String) = name.replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1f]+"), "_").trim(' ', '.').ifEmpty { "settings" } + EXT
    }
}
