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

/** The patches of one game: kept in the app (PatchStore), or in the patches folder (FolderPatches, 1.5.0). */
interface PatchLibrary {
    /** Patches in the user's order, and every group, also the empty ones. */
    data class Lists(val patches: List<PatchStore.Entry>, val groups: List<String>)

    fun read(): Lists
    /** The patch file. Use it before asking for another one. */
    fun get(name: String): File
    fun find(content: File): String?
    fun add(name: String, content: File, group: String? = null): String
    fun rename(from: String, to: String): String
    fun delete(name: String)
    fun arrange(names: List<String>)
    fun createGroup(name: String): String
    fun renameGroup(from: String, to: String): String
    fun deleteGroup(name: String)
    fun setGroup(patch: String, group: String?)
    fun setGame(name: String, game: String)
    /** The [Entry][PatchStore.Entry] key a patch has now, after what was moved and renamed here since [followed]. */
    fun follow(key: String): String = key
    /** The caller has the new keys. */
    fun followed() {}
}

class PatchStore(private val root: File) : PatchLibrary {

    /** [game]: the game it was last applied to, so the list can say what each patch is for. [group]: null = no group (1.3.0).
     * [key]: which file it is, for noticing that a file explorer renamed or removed it (1.5.0). */
    data class Entry(val name: String, val format: PatchFormat?, val size: Long, val game: String?, val group: String? = null,
                     val key: String = name)

    override fun read() = PatchLibrary.Lists(list(), groups())

    private fun file(name: String) = File(root, encode(name) + EXT)
    private fun gameFile(name: String) = File(root, encode(name) + GAME_EXT)
    private fun groupFile(name: String) = File(root, encode(name) + GROUP_EXT)
    /** Groups the user made, one per line, so an empty group stays until it is deleted. */
    private val groupsFile = File(root, "groups.txt")
    /** The order the user put patches in, one name per line (1.3.0). Patches not in it come after, alphabetical. */
    private val orderFile = File(root, "order.txt")

    private fun savedOrder(): List<String> =
        if (orderFile.isFile) orderFile.readLines().filter { it.isNotEmpty() } else emptyList()

    private fun saveOrder(names: List<String>) {
        if (!root.isDirectory && !root.mkdirs()) throw IOException("cannot create the patches folder")
        orderFile.writeText(names.joinToString("") { "$it\n" })
    }

    fun list(): List<Entry> = (root.listFiles() ?: emptyArray())
        .filter { it.isFile && it.name.endsWith(EXT) }
        .map { f ->
            val name = decode(f.name.removeSuffix(EXT))
            Entry(name, formatOf(f), f.length(), gameFile(name).takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null },
                groupFile(name).takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null })
        }
        .let { all ->
            val order = savedOrder().withIndex().associate { (i, n) -> n to i }
            all.sortedWith(compareBy<Entry> { order[it.name] ?: Int.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy { it.name })
        }

    /** Puts these patches in this order, in the places they already take in the list; others stay where they are (drag). */
    override fun arrange(names: List<String>) {
        val all = list().map { it.name }
        val wanted = names.filter { it in all }.distinct()
        val set = wanted.toSet()
        val next = wanted.iterator()
        saveOrder(all.map { if (it in set) next.next() else it })
    }

    /**
     * Moves a patch up ([by] = -1) or down (+1) among the patches of its own group (or of no group), so a group can
     * hold a hack's patches in the order they are applied (1.3.0). Does nothing at either end.
     */
    fun reorder(name: String, by: Int) {
        val all = list()
        val group = all.firstOrNull { it.name == name }?.group?.lowercase() ?: if (all.any { it.name == name }) null
            else throw IOException("This patch is no longer in the app")
        val mates = all.filter { it.group?.lowercase() == group }.map { it.name }
        val i = mates.indexOf(name)
        val j = i + by
        if (j !in mates.indices) return
        val other = mates[j]
        saveOrder(all.map { when (it.name) { name -> other; other -> name; else -> it.name } })
    }

    fun names(): List<String> = list().map { it.name }

    fun existing(name: String): String? = names().firstOrNull { it.equals(name.trim(), true) }

    override fun get(name: String): File = file(name).takeIf { it.isFile } ?: throw IOException("This patch is no longer in the app")

    /** Adds an imported patch; a different patch with the same name gets a number, the same file is not added twice. */
    override fun add(name: String, content: File, group: String?): String =
        addFile(name, content).also { if (group != null) setGroup(it, group) }

    private fun addFile(name: String, content: File): String {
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
    override fun find(content: File): String? = names().firstOrNull { sameContent(get(it), content) }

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

    override fun rename(from: String, to: String): String {
        val clean = to.trim()
        require(validName(clean)) { "bad name" }
        val there = existing(clean)
        if (there != null && there != from) throw IOException("There is already a patch called $there")
        if (clean != from) {
            move(get(from), file(clean))
            for (side in listOf(::gameFile, ::groupFile)) {
                side(clean).delete()
                side(from).takeIf { it.isFile }?.let { move(it, side(clean)) }
            }
            if (orderFile.isFile) saveOrder(savedOrder().map { if (it == from) clean else it })
        }
        return clean
    }

    override fun delete(name: String) {
        if (!get(name).delete()) throw IOException("cannot delete")
        gameFile(name).delete()
        groupFile(name).delete()
        if (orderFile.isFile) saveOrder(savedOrder() - name)
    }

    // --- Groups (1.3.0): a name for organising patches, such as one hack's patches. A patch is in one group or none. ---

    /** Every group: the ones made by the user and the ones patches are in, alphabetical. */
    fun groups(): List<String> = (savedGroups() + list().mapNotNull { it.group })
        .distinctBy { it.lowercase() }.sortedWith(String.CASE_INSENSITIVE_ORDER)

    private fun savedGroups(): List<String> =
        if (groupsFile.isFile) groupsFile.readLines().map { it.trim() }.filter { it.isNotEmpty() } else emptyList()

    private fun saveGroups(groups: List<String>) {
        if (!root.isDirectory && !root.mkdirs()) throw IOException("cannot create the patches folder")
        groupsFile.writeText(groups.distinctBy { it.lowercase() }.joinToString("") { "$it\n" })
    }

    private fun existingGroup(name: String): String? = groups().firstOrNull { it.equals(name.trim(), true) }

    /** Returns the group's name as stored: an existing group with other capitals is reused. */
    override fun createGroup(name: String): String {
        val clean = name.trim()
        require(validName(clean)) { "bad name" }
        existingGroup(clean)?.let { return it }
        saveGroups(savedGroups() + clean)
        return clean
    }

    override fun renameGroup(from: String, to: String): String {
        val clean = to.trim()
        require(validName(clean)) { "bad name" }
        val there = existingGroup(clean)
        if (there != null && !there.equals(from, true)) throw IOException("There is already a group called $there")
        list().filter { it.group == from }.forEach { groupFile(it.name).writeText(clean) }
        saveGroups(savedGroups().map { if (it == from) clean else it }.let { if (clean in it) it else it + clean })
        return clean
    }

    /** Removes the group; its patches stay, with no group. */
    override fun deleteGroup(name: String) {
        list().filter { it.group == name }.forEach { groupFile(it.name).delete() }
        saveGroups(savedGroups().filter { it != name })
    }

    /** Puts a patch in a group (created if needed), or in none. */
    override fun setGroup(patch: String, group: String?) {
        get(patch)
        if (group == null) {
            groupFile(patch).delete()
        } else {
            groupFile(patch).writeText(createGroup(group))
        }
    }

    /** Remembers the game the patch applied to. */
    override fun setGame(name: String, game: String) {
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
        private const val GROUP_EXT = ".group"

        fun validName(name: String): Boolean {
            val t = name.trim()
            return t.isNotEmpty() && t.length <= MAX_NAME && t.none { it < ' ' } && encode(t).length <= 200
        }

        fun formatOf(f: File): PatchFormat? = try {
            f.inputStream().use { formatOf(it) }
        } catch (_: IOException) {
            null
        }

        fun formatOf(input: java.io.InputStream): PatchFormat? {
            val head = ByteArray(PatchFormat.HEAD_LENGTH)
            return PatchFormat.detect(head.copyOf(input.readNBytesCompat(head)))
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

        /** Patches are kept per game, like saved settings (1.3.0, Joshua): one folder per game under [root]. */
        fun forGame(root: File, game: String) = PatchStore(File(root, encode(game)))

        /** The games with patches or groups kept in the app. */
        fun games(root: File): List<String> = (root.listFiles() ?: emptyArray()).filter { it.isDirectory }.map { decode(it.name) }.sorted()

        /** After its patches moved to the patches folder. */
        fun remove(root: File, game: String) { File(root, encode(game)).deleteRecursively() }

        /** Patches from 1.2.0 whose game is not known yet (never applied), by name. */
        fun unsorted(root: File): List<String> = PatchStore(root).names()

        /**
         * 1.2.0 kept every patch in one list at the top of [root]. Moves each one to the game it was last used with,
         * or that of a patch in the same group, keeping groups and order. With [adopt], patches with no known game go
         * to that game too; without, they stay at the top level until the user says which game they are for.
         * Returns how many moved. Safe to call every time.
         */
        fun migrate(root: File, adopt: String?): Int {
            val old = PatchStore(root)
            val entries = old.list()
            val emptyGroups = old.savedGroups().filter { g -> entries.none { it.group.equals(g, true) } }
            if (entries.isEmpty() && (emptyGroups.isEmpty() || adopt == null)) return 0
            val gameOfGroup = entries.filter { it.group != null && it.game != null }.associate { it.group!!.lowercase() to it.game!! }
            val moved = mutableMapOf<String, MutableList<String>>() // game -> names, in the old order
            for (e in entries) {
                val game = e.game ?: e.group?.let { gameOfGroup[it.lowercase()] } ?: adopt ?: continue
                val target = forGame(root, game)
                val name = target.add(e.name, old.get(e.name), e.group)
                e.game?.let { target.setGame(name, it) }
                moved.getOrPut(game) { mutableListOf() } += name
                old.delete(e.name)
            }
            moved.forEach { (game, names) -> forGame(root, game).let { t -> t.arrange(names + t.names().filter { it !in names }) } }
            // Groups that went with their patches are not left behind as empty ones.
            val left = old.list()
            val gone = entries.filter { e -> left.none { it.name == e.name } }.mapNotNull { it.group?.lowercase() }.toSet()
            old.saveGroups(old.savedGroups().filter { g -> g.lowercase() !in gone || left.any { it.group.equals(g, true) } })
            if (adopt != null) {
                val t = forGame(root, adopt)
                emptyGroups.forEach { t.createGroup(it) }
                File(root, "groups.txt").delete()
            }
            if (old.list().isEmpty()) File(root, "order.txt").delete()
            return moved.values.sumOf { it.size }
        }

        private fun encode(s: String) = URLEncoder.encode(s, "UTF-8").replace("*", "%2A").replace(".", "%2E")
        private fun decode(s: String) = URLDecoder.decode(s, "UTF-8")
    }
}
