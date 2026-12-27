/*
 * The patches folder (1.5.0, Joshua): a folder the user picks, with a folder for each game in it. A game's folder holds
 * its patch files, and the folders in it are its patch groups, so groups can be made here or in a file explorer. The
 * folder is the list: nothing about it is kept in the app except the order the user drags patches into.
 * No Android dependency: PatchNode is the file system, so this is unit tested on the PC.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import uprzx.core.patch.PatchFormat
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** A file or folder in the patches folder. */
interface PatchNode {
    /** Tells it apart from every other file there. */
    val id: String
    val name: String
    val isDir: Boolean
    /** -1 if not known. */
    val size: Long
    val modified: Long
    /** Throws if the folder cannot be read: never an empty list for a folder that is gone. */
    fun children(): List<PatchNode>
    fun openInput(): InputStream
    fun openOutput(): OutputStream
    fun createDir(name: String): PatchNode
    fun createFile(name: String): PatchNode
    fun rename(name: String): PatchNode
    /** A folder goes with everything in it. */
    fun delete()
}

/** One game's patches in the patches folder [root]. [scratch] is the app's own working folder. */
class FolderPatches(private val root: PatchNode, private val game: String, private val scratch: File, private val orderFile: File) : PatchLibrary {

    private class Found(val node: PatchNode, val group: String?, val path: String, val format: PatchFormat, val name: String)
    private class Scan(val dir: PatchNode, val groups: List<PatchNode>, val files: List<Found>)

    private fun format(n: PatchNode): PatchFormat? {
        if (n.size == 0L || n.size > PatchStore.MAX_SIZE) return null
        val key = "${n.id}\n${n.size}\n${n.modified}"
        formats[key]?.let { return it.orElse(null) }
        return try {
            n.openInput().use { PatchStore.formatOf(it) }.also { formats[key] = java.util.Optional.ofNullable(it) }
        } catch (_: Exception) {
            null // cannot be read now, so not remembered
        }
    }

    private fun scan(): Scan {
        val dir = gameFolder(root, game)
        val groups = mutableListOf<PatchNode>()
        val raw = mutableListOf<Pair<PatchNode, Pair<String?, String>>>() // file, group, path
        fun visit(folder: PatchNode, group: String?, path: String, depth: Int) {
            for (n in folder.children()) {
                if (n.name.startsWith(".")) continue
                val p = path + n.name
                if (!n.isDir) raw += n to (group to p)
                // Folders inside a group (an unpacked download often has some) are part of that group.
                else if (group == null) { groups += n; visit(n, n.name, "$p/", 1) }
                else if (depth < MAX_DEPTH) visit(n, group, "$p/", depth + 1)
            }
        }
        visit(dir, null, "", 0)
        val patches = raw.mapNotNull { (n, at) -> format(n)?.let { Triple(n, at, it) } }.sortedBy { it.second.second }
        // The app goes by name, but two groups may have a file of the same name: those are shown with their group.
        val same = patches.groupingBy { stem(it.first).lowercase() }.eachCount()
        val used = mutableSetOf<String>()
        val files = patches.map { (n, at, format) ->
            val stem = stem(n)
            val base = if (same.getValue(stem.lowercase()) > 1 && at.first != null) "$stem (${at.first})" else stem
            var name = base
            var i = 2
            while (!used.add(name.lowercase())) name = "$base (${i++})"
            Found(n, at.first, at.second, format, name)
        }
        val order = savedOrder().withIndex().associate { (i, p) -> p to i }
        return Scan(dir, groups.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }),
            files.sortedWith(compareBy<Found> { order[it.path] ?: Int.MAX_VALUE }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }))
    }

    private fun stem(n: PatchNode) = PatchStore.nameFor(n.name).replace(Regex("[\\x00-\\x1f]"), " ")

    private fun savedOrder() = if (orderFile.isFile) orderFile.readLines().filter { it.isNotEmpty() } else emptyList()

    private fun saveOrder(paths: List<String>) {
        orderFile.parentFile?.mkdirs()
        orderFile.writeText(paths.filter { '\n' !in it }.joinToString("") { "$it\n" })
    }

    /** Paths changed here, in turn; one ending in "/" is a whole folder. */
    private val changes = mutableListOf<Pair<String, String>>()

    private fun relocated(path: String, change: Pair<String, String>): String {
        val (from, to) = change
        return if (path == from) to else if (from.endsWith("/") && path.startsWith(from)) to + path.removePrefix(from) else path
    }

    private fun changed(from: String, to: String) {
        changes += from to to
        saveOrder(savedOrder().map { relocated(it, from to to) })
    }

    override fun follow(key: String): String = changes.fold(key, ::relocated)

    override fun followed() = changes.clear()

    private fun Scan.find(name: String) = files.firstOrNull { it.name == name } ?: throw IOException("This patch is no longer in your patches folder")

    private fun Scan.group(name: String) = groups.firstOrNull { it.name.equals(name, true) }

    override fun read(): PatchLibrary.Lists = scan().let { s ->
        PatchLibrary.Lists(s.files.map { PatchStore.Entry(it.name, it.format, it.node.size.coerceAtLeast(0), game, it.group, it.path) }, s.groups.map { it.name })
    }

    /** A copy in the app, overwritten by the next one. */
    override fun get(name: String): File = fetch(scan().find(name).node)

    private fun fetch(n: PatchNode): File {
        scratch.mkdirs()
        val copy = File(scratch, "picked.patch")
        n.openInput().use { input -> copy.outputStream().use { Streams.copyLimited(input, it, PatchStore.MAX_SIZE) } }
        return copy
    }

    override fun find(content: File): String? {
        val wanted by lazy { content.inputStream().use { Streams.sha256(it) } }
        return scan().files.firstOrNull { f ->
            (f.node.size < 0 || f.node.size == content.length()) && f.node.openInput().use { Streams.sha256(it) } == wanted
        }?.name
    }

    override fun add(name: String, content: File, group: String?): String {
        val format = content.inputStream().use { PatchStore.formatOf(it) } ?: throw IOException("not a patch")
        val s = scan()
        val target = if (group == null) s.dir else s.group(group) ?: s.dir.createDir(safe(group))
        val made = write(target, PatchStore.exportName(name.trim().take(PatchStore.MAX_NAME), format), content)
        val path = (if (group == null) "" else target.name + "/") + made.name
        return scan().files.firstOrNull { it.path == path }?.name ?: throw IOException("the patch was not saved")
    }

    /** Writes a new file and reads it back; an incomplete one is removed. */
    private fun write(folder: PatchNode, name: String, content: File): PatchNode {
        val node = folder.createFile(free(folder, name))
        try {
            val sha = content.inputStream().use { input -> node.openOutput().use { Streams.copyHashing(input, it) } }
            if (node.openInput().use { Streams.sha256(it) } != sha) throw IOException("the saved patch is damaged")
            return node
        } catch (e: Exception) {
            try { node.delete() } catch (_: Exception) { }
            throw e
        }
    }

    /** [name], or with a number if the folder already has one. */
    private fun free(folder: PatchNode, name: String): String {
        val there = folder.children().map { it.name.lowercase() }.toSet()
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        var out = name
        var i = 2
        while (out.lowercase() in there) out = "${name.substring(0, dot)} (${i++})${name.substring(dot)}"
        return out
    }

    /** Copies, checks, and only then deletes, as not every storage can move a file. */
    private fun move(node: PatchNode, path: String, folder: PatchNode, folderPath: String) {
        val made = write(folder, node.name, fetch(node))
        node.delete()
        changed(path, folderPath + made.name)
    }

    override fun setGroup(patch: String, group: String?) {
        val s = scan()
        val f = s.find(patch)
        if (f.group.equals(group, true)) return
        val target = if (group == null) s.dir else s.group(group) ?: s.dir.createDir(safe(group))
        move(f.node, f.path, target, if (group == null) "" else target.name + "/")
    }

    override fun createGroup(name: String): String {
        val s = scan()
        return (s.group(safe(name)) ?: s.dir.createDir(safe(name))).name
    }

    override fun renameGroup(from: String, to: String): String {
        val s = scan()
        val g = s.group(from) ?: throw IOException("This group is no longer in your patches folder")
        val clean = safe(to)
        if (clean == g.name) return clean
        s.group(clean)?.let { if (it.id != g.id) throw IOException("There is already a group called ${it.name}") }
        val made = renameNode(g, clean)
        changed(g.name + "/", made.name + "/")
        return made.name
    }

    /** Everything in the group goes to the game's folder, files that are not patches (a readme) too: only the folder is deleted. */
    override fun deleteGroup(name: String) {
        val s = scan()
        val g = s.group(name) ?: return
        fun empty(folder: PatchNode, path: String) {
            for (n in folder.children()) {
                if (n.isDir) empty(n, "$path${n.name}/")
                else {
                    if (n.size > PatchStore.MAX_SIZE) throw IOException("${n.name} in it is too large to move. Move it with your phone's file explorer first")
                    move(n, path + n.name, s.dir, "")
                }
            }
        }
        fun hasFiles(folder: PatchNode): Boolean = folder.children().any { !it.isDir || hasFiles(it) }
        empty(g, g.name + "/")
        if (hasFiles(g)) throw IOException("the folder is not empty")
        g.delete()
    }

    override fun rename(from: String, to: String): String {
        val s = scan()
        val f = s.find(from)
        s.files.firstOrNull { it !== f && it.name.equals(to.trim(), true) }?.let { throw IOException("There is already a patch called ${it.name}") }
        val ext = f.node.name.substringAfterLast('.', "")
        val file = safe(to) + if (ext.isEmpty()) "" else ".$ext"
        if (file == f.node.name) return f.name
        val made = renameNode(f.node, file)
        val path = f.path.removeSuffix(f.node.name) + made.name
        changed(f.path, path)
        return scan().files.firstOrNull { it.path == path }?.name ?: throw IOException("cannot rename")
    }

    /** Phone storage ignores capitals, so changing only those needs a name in between. */
    private fun renameNode(n: PatchNode, name: String): PatchNode =
        if (n.name.equals(name, true)) n.rename("$name renaming").rename(name) else n.rename(name)

    override fun delete(name: String) {
        val f = scan().find(name)
        f.node.delete()
        saveOrder(savedOrder() - f.path)
    }

    override fun arrange(names: List<String>) {
        val files = scan().files
        val wanted = names.filter { n -> files.any { it.name == n } }.distinct()
        val set = wanted.toSet()
        val next = wanted.iterator()
        val path = files.associate { it.name to it.path }
        saveOrder(files.map { path.getValue(if (it.name in set) next.next() else it.name) })
    }

    /** The folder says which game a patch is for. */
    override fun setGame(name: String, game: String) {}

    companion object {
        private const val MAX_DEPTH = 3

        /** The format of files already looked at, so listing a folder again does not open every file. */
        private val formats = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<PatchFormat>>()

        /** A name every storage takes. */
        fun safe(name: String) = name.trim().replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1f]+"), "_").trim(' ', '.').ifEmpty { "Unnamed" }

        /** "Pokemon Platinum (USA, revision 1)": patches are made for one version of a game, so each version has its own folder. */
        fun folderName(game: String): String = GameNames.shown(game).let { safe(if (it.details.isEmpty()) it.title else "${it.title} (${it.details})") }

        /** The game's folder, made if it is not there. Two threads ask for it, and must not make it twice. */
        @Synchronized
        fun gameFolder(root: PatchNode, game: String): PatchNode = gameFolders(root, listOf(game)).getValue(game)

        @Synchronized
        fun gameFolders(root: PatchNode, games: List<String>): Map<String, PatchNode> {
            val there = root.children().filter { it.isDir }.associateBy { it.name.lowercase() }.toMutableMap()
            return games.distinct().associateWith { g ->
                val name = folderName(g)
                there.getOrPut(name.lowercase()) { root.createDir(name) }
            }
        }

        /**
         * Moves the patches kept in the app ([patchRoot], up to 1.4.0) into the patches folder, with their groups and
         * order. Each is deleted from the app only once its copy has been read back. Returns how many moved. Safe to
         * call every time.
         */
        fun moveIn(patchRoot: File, folder: (String) -> FolderPatches): Int {
            var moved = 0
            for (game in PatchStore.games(patchRoot)) {
                val old = PatchStore.forGame(patchRoot, game)
                val target = folder(game)
                val lists = old.read()
                lists.groups.forEach { target.createGroup(it) }
                val names = lists.patches.map { p ->
                    val file = old.get(p.name)
                    (target.find(file) ?: target.add(p.name, file, p.group)).also { moved++ }
                }
                target.arrange(names)
                PatchStore.remove(patchRoot, game)
            }
            return moved
        }
    }
}
