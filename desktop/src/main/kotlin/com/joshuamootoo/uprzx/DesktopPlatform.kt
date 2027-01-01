/*
 * The Windows side of Platform. The app's own files are in %LOCALAPPDATA%\UPRZX; chosen files and folders are plain paths,
 * which need no permission.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.compose.ui.graphics.toComposeImageBitmap
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileSystemView

internal val FileRef.file: File get() = File(key)
internal val File.ref get() = FileRef(absolutePath)

class DesktopPlatform(private val home: File = defaultHome(), private val documents: File = documentsFolder()) : Platform {
    /** Set by the window: a finished job asks for attention there. */
    var onJobDone: () -> Unit = {}

    override val filesDir = File(home, "files").apply { mkdirs() }
    override val workDir = File(home, "work").apply { mkdirs() }
    override val shareDir = File(workDir, "share")
    override val prefs: Prefs = FilePrefs(File(home, "app.properties"))
    override val version: String get() = System.getProperty("uprzx.version") ?: "?"
    override val device: String get() = "${System.getProperty("os.name")} ${System.getProperty("os.version")}, Java ${System.getProperty("java.version")}"

    override fun onMain(block: () -> Unit) = SwingUtilities.invokeLater(block)
    override fun picture(pixels: IntArray, width: Int, height: Int) = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        .apply { setRGB(0, 0, width, height, pixels, 0, width) }.toComposeImageBitmap()
    override fun freeBytes(dir: File) = dir.usableSpace

    override fun name(file: FileRef) = file.file.takeIf { it.exists() }?.name
    override fun size(file: FileRef) = file.file.let { if (it.isFile) it.length() else -1L }
    override fun open(file: FileRef) = file.file.inputStream()
    override fun doc(file: FileRef, name: String): OutputDoc = DiskDoc(file.file)
    override fun <T> read(file: FileRef, size: Long, use: (Long, ByteSource) -> T): T? = RandomAccessFile(file.file, "r").use { f ->
        val length = f.length()
        use(length) { offset, n ->
            if (offset >= length) ByteArray(0)
            else ByteArray(minOf(n.toLong(), length - offset).toInt()).also { f.seek(offset); f.readFully(it) }
        }
    }

    override fun output(folder: FileRef): OutputFolder {
        if (!folder.file.isDirectory) throw IOException("the folder is gone")
        return DiskFolder(folder.file)
    }
    override fun node(folder: FileRef): PatchNode = DiskNode(folder.file)

    /** The app's own folders by their short name, others with where they are. */
    override fun folderName(folder: FileRef): String? {
        val f = folder.file
        if (!f.isDirectory) return null
        return if (f.parentFile == File(documents, DEFAULT_HOME)) "$DEFAULT_HOME/${f.name}" else f.path
    }
    override fun same(a: FileRef?, b: FileRef?) = a != null && b != null &&
        try { a.file.canonicalFile == b.file.canonicalFile } catch (_: IOException) { a == b }

    override fun keepAccess(folder: FileRef, write: Boolean) {
        val f = folder.file
        if (!f.isDirectory || f.listFiles() == null) throw AppException("This folder cannot be opened.")
        if (!write) return
        // Some folders look writable but are not (Program Files, a read-only share), so try.
        try {
            Files.delete(Files.createTempFile(f.toPath(), "uprzx", ".tmp"))
        } catch (_: IOException) {
            throw AppException("Windows does not let the app save files in this folder. Choose another one.")
        }
    }
    override fun hasAccess(folder: FileRef, write: Boolean) = folder.file.isDirectory
    override fun releaseAccess(folder: FileRef, writeUses: List<FileRef>, readUse: FileRef?) {}

    override fun makeHome(): FileRef? = File(documents, DEFAULT_HOME).takeIf { it.isDirectory || it.mkdirs() }?.ref

    /** Nothing stops a PC app that is in the background, so the job simply runs. */
    override fun startJob(controller: Controller) = controller.runJob(onStage = {}, onDone = { onJobDone() })
    override fun hasPokemulator() = false // it is an Android app
    override fun shareable(file: File) = file.ref

    companion object {
        /** -Duprzx.home=<folder> keeps a test away from the real settings. */
        fun defaultHome(): File = System.getProperty("uprzx.home")?.let(::File)
            ?: System.getenv("LOCALAPPDATA")?.let { File(it, DEFAULT_HOME) }
            ?: File(System.getProperty("user.home"), ".uprzx")

        /** Where Windows has Documents, which may be another drive or OneDrive. */
        fun documentsFolder(): File = System.getProperty("uprzx.documents")?.let(::File) ?: FileSystemView.getFileSystemView().defaultDirectory
    }
}

/** Settings in a small text file, written whole each time, so a crash leaves the old or the new one. */
internal class FilePrefs(private val file: File) : Prefs {
    private val values = Properties().apply {
        try { if (file.isFile) file.reader().use(::load) } catch (_: Exception) { } // damaged: start again
    }

    @Synchronized override fun getString(key: String, default: String?): String? = values.getProperty(key) ?: default
    override fun getBoolean(key: String, default: Boolean) = getString(key, null)?.toBooleanStrictOrNull() ?: default
    override fun getInt(key: String, default: Int) = getString(key, null)?.toIntOrNull() ?: default
    override fun edit(): Prefs.Editor = Edit()

    @Synchronized private fun change(changes: Map<String, String?>) {
        changes.forEach { (k, v) -> if (v == null) values.remove(k) else values.setProperty(k, v) }
        file.parentFile.mkdirs()
        val new = File(file.path + ".new")
        new.writer().use { values.store(it, null) }
        Files.move(new.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private inner class Edit : Prefs.Editor {
        private val changes = mutableMapOf<String, String?>()
        override fun putString(key: String, value: String?) = apply { changes[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { changes[key] = "$value" }
        override fun putInt(key: String, value: Int) = apply { changes[key] = "$value" }
        override fun remove(key: String) = apply { changes[key] = null }
        override fun apply() = change(changes)
    }
}
