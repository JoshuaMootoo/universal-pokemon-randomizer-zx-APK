/*
 * Pure helpers with no Android dependency, unit tested on the PC (app/src/test).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest

object Names {
    /** Safe file name with an extension: NDSRom names its temp folder after the file and needs a '.' (BUILD_SPEC 5.1). */
    fun sanitise(displayName: String): String {
        val dot = displayName.lastIndexOf('.')
        val rawStem = if (dot >= 0) displayName.substring(0, dot) else displayName
        val rawExt = if (dot >= 0) displayName.substring(dot + 1) else ""
        val stem = rawStem.replace(Regex("[^A-Za-z0-9_-]+"), "_").trim('_').take(80).ifEmpty { "rom" }
        val ext = rawExt.replace(Regex("[^A-Za-z0-9]+"), "").take(8).ifEmpty { "bin" }
        return "$stem.$ext"
    }

    /** Name for the randomized ROM. Keeps the readable name, drops only characters file systems reject. */
    fun outputName(romDisplayName: String, seed: Long, extension: String): String {
        return outputStem(romDisplayName, seed) + ".$extension"
    }

    /** The open game's name with its patches (1.2.0): "Pokemon Platinum (Renegade Platinum).nds". */
    fun patchedName(displayName: String, patches: List<String>): String {
        if (patches.isEmpty()) return displayName
        val dot = displayName.lastIndexOf('.')
        val stem = if (dot > 0) displayName.substring(0, dot) else displayName
        val ext = if (dot > 0) displayName.substring(dot) else ""
        return "$stem (${patches.joinToString(" + ")})$ext"
    }

    /** File name for a patched game saved without randomizing. */
    fun savedPatchedName(displayName: String): String {
        val dot = displayName.lastIndexOf('.')
        val ext = if (dot > 0) displayName.substring(dot + 1).replace(Regex("[^A-Za-z0-9]+"), "").ifEmpty { "bin" } else "bin"
        val stem = (if (dot > 0) displayName.substring(0, dot) else displayName).replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1f]+"), "_")
            .trim(' ', '.').take(150).ifEmpty { "rom" }
        return "$stem.$ext"
    }

    fun outputStem(romDisplayName: String, seed: Long): String {
        val stem = romDisplayName.substringBeforeLast('.').replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1f]+"), "_")
            .trim(' ', '.').take(100).ifEmpty { "rom" }
        return "$stem randomized $seed"
    }

    /** Blank = pick a random seed (null in Ok). Any long is accepted, as the engine takes a long. */
    sealed interface SeedInput {
        data class Ok(val seed: Long?) : SeedInput
        data object Invalid : SeedInput
    }

    fun parseSeed(text: String): SeedInput {
        val t = text.trim()
        if (t.isEmpty()) return SeedInput.Ok(null)
        return t.toLongOrNull()?.let { SeedInput.Ok(it) } ?: SeedInput.Invalid
    }

    /** 3DS containers carry "NCSD" or "NCCH" at 0x100; .cia has neither there, so the extension counts too. */
    fun looksLike3DS(displayName: String, header: ByteArray): Boolean {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        if (ext in setOf("3ds", "cci", "cxi", "cia", "app")) return true
        if (header.size < 0x104) return false
        val magic = String(header, 0x100, 4, Charsets.ISO_8859_1)
        return magic == "NCSD" || magic == "NCCH"
    }

    /**
     * Working copy + randomized file + saved file, each at most the ROM's size, plus the engine's extracted files
     * (DS: at most 18 MB measured) and the log. Game Boy to DS; 3DS below.
     */
    fun freeSpaceNeeded(romBytes: Long): Long = 3 * romBytes + (64L shl 20)

    /** 3DS, before opening: the working copy and the engine's extracted files. */
    fun freeSpaceToOpen3DS(romBytes: Long): Long = romBytes + EXTRACTED_3DS

    /** 3DS, before a run (the working copy is already there): extracted files, output and saved output. */
    fun freeSpaceToRun3DS(romBytes: Long, kind: OutputKind): Long =
        if (kind == OutputKind.FILE) 2 * romBytes + EXTRACTED_3DS else 3 * EXTRACTED_3DS

    /** Ultra Sun and Ultra Moon extract about 1.2 GB (measured), and their changed files are less than that. */
    private const val EXTRACTED_3DS = 1536L shl 20

    /** "No space left on device", anywhere in the chain of causes. */
    fun isOutOfSpace(t: Throwable): Boolean =
        generateSequence(t) { it.cause }.take(20).any { it.message?.contains("ENOSPC") == true || it.message?.contains("No space left") == true ||
            it.message?.contains("not enough space on the disk") == true } // Windows, in English

    /** Error reports never contain file paths (BUILD_SPEC 6.5). */
    fun scrubPaths(text: String): String = text
        .replace(Regex("content://\\S+"), "<uri>")
        .replace(Regex("(?<![\\w<])/(?:data|storage|sdcard|mnt)/\\S*"), "<path>")
        // Windows: C:\\Users\\name\\... may hold spaces, so everything after it on the line goes too.
        .replace(Regex("(?<![A-Za-z])[A-Za-z]:[\\\\/][^\\r\\n]*|\\\\\\\\[A-Za-z0-9][^\\r\\n]*"), "<path>")

    /** Desktop messages can be Swing HTML. */
    fun plain(bundleText: String): String = bundleText
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("</?[a-zA-Z][^>]*>"), "").trim()

    /**
     * A .rnqs is: version (int), length (int), that many bytes. Settings.read allocates "length" bytes unchecked,
     * so a wrong file could ask for 2 GB; check it first.
     */
    fun rnqsLengthOk(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val length = ByteBuffer.wrap(bytes).getInt(4)
        return length in 1..(bytes.size - 8)
    }
}

object Streams {
    /** Copies everything and returns the SHA-256 of what was read. */
    fun copyHashing(input: InputStream, output: OutputStream?): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(1 shl 20)
        val fd = (output as? java.io.FileOutputStream)?.fd
        var unsynced = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
            output?.write(buf, 0, n)
            // Written data waits in memory until Android stores it. With files of several GB that can fill a phone
            // with 4 GB of memory, and Android then stops the app: so store it in steps.
            unsynced += n
            if (fd != null && unsynced >= SYNC_EVERY) {
                unsynced = 0
                try { fd.sync() } catch (e: java.io.SyncFailedException) { if (Names.isOutOfSpace(e)) throw e }
            }
        }
        output?.flush()
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Writes a ZIP of everything in [dir] and returns the SHA-256 of the ZIP's bytes. */
    fun zipHashing(dir: java.io.File, output: OutputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val zip = java.util.zip.ZipOutputStream(java.security.DigestOutputStream(java.io.BufferedOutputStream(output, 1 shl 20), md))
        zip.setLevel(1) // game data barely compresses; be quick
        for (f in dir.walkTopDown().filter { it.isFile }.sortedBy { it.path }) {
            zip.putNextEntry(java.util.zip.ZipEntry(f.relativeTo(dir).invariantSeparatorsPath))
            f.inputStream().use { it.copyTo(zip, 1 shl 20) }
            zip.closeEntry()
        }
        zip.finish()
        zip.flush()
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** What RomJob.treeSha256 gives for the unzipped folder. */
    fun zipTreeSha256(input: InputStream): String {
        val lines = sortedSetOf<String>()
        val zip = java.util.zip.ZipInputStream(java.io.BufferedInputStream(input, 1 shl 20))
        while (true) {
            val e = zip.nextEntry ?: break
            lines += e.name + "\t" + sha256(zip) + "\n"
        }
        return sha256(lines.joinToString("").byteInputStream())
    }

    private const val SYNC_EVERY = 64L shl 20

    fun sha256(input: InputStream): String = copyHashing(input, null)

    /** Copies at most [limit] bytes; more is an error, so a huge file chosen by mistake is not copied in full. */
    fun copyLimited(input: InputStream, output: OutputStream, limit: Long) {
        val buf = ByteArray(1 shl 16)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) return
            total += n
            if (total > limit) throw java.io.IOException("file larger than $limit bytes")
            output.write(buf, 0, n)
        }
    }

    /** Reads up to n bytes (InputStream.readNBytes is not on older Android). */
    fun head(input: InputStream, n: Int): ByteArray {
        val buf = ByteArray(n)
        var got = 0
        while (got < n) {
            val r = input.read(buf, got, n - got)
            if (r < 0) break
            got += r
        }
        return buf.copyOf(got)
    }
}
