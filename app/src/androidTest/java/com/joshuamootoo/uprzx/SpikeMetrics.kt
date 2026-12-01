/*
 * Phase 3 feasibility spike: measurements (BUILD_SPEC 8, Phase 3).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.os.Debug
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** Samples memory and disk use on a background thread while a job runs; keeps the peaks. */
class MemorySampler(private val watchDir: File?, private val intervalMs: Long = 250) {
    @Volatile private var running = false
    private var thread: Thread? = null

    @Volatile var peakJavaHeapBytes = 0L; private set
    @Volatile var peakNativeHeapBytes = 0L; private set
    /** Proportional set size of the whole process (Java + native + mapped), as Android counts it. */
    @Volatile var peakPssKb = 0L; private set
    @Volatile var peakWorkDirBytes = 0L; private set

    fun start() {
        running = true
        thread = Thread({
            var tick = 0
            while (running) {
                sample(tick++ % 8 == 0) // PSS and the folder walk are slower: every 8th sample
                try { Thread.sleep(intervalMs) } catch (e: InterruptedException) { return@Thread }
            }
        }, "uprzx-sampler").apply { isDaemon = true; start() }
    }

    private fun sample(slow: Boolean) {
        val rt = Runtime.getRuntime()
        peakJavaHeapBytes = maxOf(peakJavaHeapBytes, rt.totalMemory() - rt.freeMemory())
        peakNativeHeapBytes = maxOf(peakNativeHeapBytes, Debug.getNativeHeapAllocatedSize())
        if (slow || intervalMs < 100) {
            peakPssKb = maxOf(peakPssKb, Debug.getPss())
            if (watchDir != null) peakWorkDirBytes = maxOf(peakWorkDirBytes, dirBytes(watchDir))
        }
    }

    fun stop() {
        sample(true)
        running = false
        thread?.join(2000)
    }
}

object SpikeUtil {
    fun dirBytes(dir: File): Long =
        if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun sha256(file: File): String = file.inputStream().use { sha256(it) }

    fun sha256(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(1 shl 20)
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            md.update(buf, 0, n)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Same normalisation as the desktop harness: \r\n to \n, drop the "Time elapsed:" line. */
    fun normaliseLog(raw: ByteArray): ByteArray {
        val text = String(raw, Charsets.UTF_8).replace("\r\n", "\n")
        val sb = StringBuilder()
        for (line in text.split("\n")) {
            if (line.startsWith("Time elapsed: ")) continue
            sb.append(line).append('\n')
        }
        // split keeps a trailing empty element like Java's split(..., -1); the harness appends '\n' after each.
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun mb(bytes: Long) = bytes / (1024 * 1024)
}

private fun dirBytes(dir: File) = SpikeUtil.dirBytes(dir)
