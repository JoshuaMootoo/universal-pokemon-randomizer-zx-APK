/*
 * Files and folders on a PC's disk, the way the shared code asks for them (what SafFiles is on Android).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import java.io.File
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path

/** Deletes a file, or a folder with everything in it. A link to another folder is deleted itself, not what it points to. */
internal fun deleteTree(file: File) {
    val all = mutableListOf<Path>()
    if (!Files.exists(file.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)) return
    Files.walk(file.toPath()).use { s -> s.forEach { all.add(it) } }
    all.asReversed().forEach { Files.deleteIfExists(it) }
}

/** Makes something new called [name], or "name (1)" and so on if that is taken, as Android does. Never overwrites. */
private fun make(folder: File, name: String, isDir: Boolean): File {
    val dot = if (isDir) -1 else name.lastIndexOf('.')
    val stem = if (dot > 0) name.substring(0, dot) else name
    val ext = if (dot > 0) name.substring(dot) else ""
    for (i in 0..9999) {
        val f = File(folder, if (i == 0) name else "$stem ($i)$ext")
        try {
            if (isDir) Files.createDirectory(f.toPath()) else Files.createFile(f.toPath())
            return f
        } catch (_: FileAlreadyExistsException) {
        }
    }
    throw IOException("cannot make $name")
}

internal open class DiskFolder(private val dir: File) : OutputFolder {
    override fun create(name: String): OutputDoc = DiskDoc(make(dir, name, false))
    override fun createDir(name: String): OutputDir = DiskDir(make(dir, name, true))
}

internal class DiskDir(private val dir: File) : DiskFolder(dir), OutputDir {
    override val name: String get() = dir.name
    override val key: String get() = dir.path
    override fun delete(): Boolean { deleteTree(dir); return !dir.exists() }
}

internal class DiskDoc(private val file: File) : OutputDoc {
    override val name: String get() = file.name
    override val key: String get() = file.path
    override fun openOutput() = file.outputStream()
    override fun openInput() = file.inputStream()
    /** Also for an interrupted save, where it may be a folder. */
    override fun delete(): Boolean { deleteTree(file); return !file.exists() }
}

internal class DiskNode(private val file: File) : PatchNode {
    override val id: String get() = file.path
    override val name: String get() = file.name
    override val isDir: Boolean = file.isDirectory
    override val size: Long = if (isDir) -1 else file.length()
    override val modified: Long = file.lastModified()

    override fun children(): List<PatchNode> = (file.listFiles() ?: throw IOException("cannot read the folder $name"))
        .filter { !it.isHidden }.map(::DiskNode)

    override fun openInput() = file.inputStream()
    override fun openOutput() = file.outputStream()
    override fun createDir(name: String): PatchNode = DiskNode(make(file, name, true))
    override fun createFile(name: String): PatchNode = DiskNode(make(file, name, false))
    override fun rename(name: String): PatchNode = DiskNode(Files.move(file.toPath(), file.toPath().resolveSibling(name)).toFile())
    override fun delete() = deleteTree(file)
}
