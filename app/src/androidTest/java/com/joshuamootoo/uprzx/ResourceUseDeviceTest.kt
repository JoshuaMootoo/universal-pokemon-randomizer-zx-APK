/*
 * Phase 6: memory, disk and time of the app's own path (copy, load, randomize, save, log), for every pushed Gen 1-5 ROM.
 * Uses the "max" profile, masked as the app does. Fails if a ROM needs more disk than the app's free-space check asks for.
 * Results: files/results/resource-use.tsv and logcat tag UPRZX-RESOURCES. Skipped without ROMs.
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dabomstew.pkrandom.Settings
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import uprzx.core.Engine
import java.io.File
import java.io.OutputStream

@RunWith(AndroidJUnit4::class)
class ResourceUseDeviceTest {
    @Test fun measure() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val base = ctx.getExternalFilesDir(null)!!
        val roms = (File(base, "testroms").listFiles() ?: emptyArray())
            .filter { it.extension.lowercase() in setOf("gb", "gbc", "gba", "nds", "cci") }
            .filter { r -> InstrumentationRegistry.getArguments().getString("rom")?.let { r.name.contains(it) } ?: true }.sortedBy { it.name }
        val profiles = File(base, "golden/profiles.tsv")
        assumeTrue("SKIPPED: no ROMs or profiles pushed", roms.isNotEmpty() && profiles.isFile)
        val max = profiles.readLines().first { it.startsWith("max\t") }.split("\t")[2]
        // Everything the app writes, in one folder, so one walk measures all of it (the engine's folder included).
        val all = ctx.noBackupFilesDir
        val work = File(all, "measure").apply { deleteRecursively(); mkdirs() }
        Engine.initialize(File(all, "engine"))
        val out = File(base, "results").apply { mkdirs() }.resolve("resource-use.tsv")
        out.writeText("rom\tromMB\tseconds\tpeakJavaHeapMB\theapLimitMB\tpeakPssMB\tpeakNativeMB\tpeakDiskMB\tcheckAsksMB\toutputMB\n")
        val problems = mutableListOf<String>()
        for (rom in roms) {
            System.gc()
            val before = SpikeUtil.dirBytes(all)
            val sampler = MemorySampler(all, 50)
            val start = System.currentTimeMillis()
            sampler.start()
            try {
                val copy = File(work, Names.sanitise(rom.name))
                rom.inputStream().use { i -> copy.outputStream().use { Streams.copyHashing(i, it) } }
                var outBytes = 0L
                Engine.load(copy).use { loaded ->
                    val folder = object : OutputFolder {
                        override fun create(name: String) = object : OutputDoc {
                            val f = File(work, "saved-$name")
                            override val name = name
                            override val key = name
                            override fun openOutput(): OutputStream = f.outputStream()
                            override fun openInput() = f.inputStream()
                            override fun delete() = f.delete()
                        }
                    }
                    val r = RomJob.run(loaded, rom.name, RomJob.prepare(Settings.fromString(max), loaded), 1, work, folder, {}, {})
                    outBytes = File(work, "saved-" + r.romName).length()
                }
                sampler.stop()
                val disk = sampler.peakWorkDirBytes - before
                val asks = if (rom.extension.lowercase() == "cci") rom.length() + Names.freeSpaceToRun3DS(rom.length(), OutputKind.FILE)
                    else Names.freeSpaceNeeded(rom.length())
                if (disk > asks) problems += "${rom.name} used ${SpikeUtil.mb(disk)} MB, the check asks for ${SpikeUtil.mb(asks)} MB"
                if (outBytes > rom.length()) problems += "${rom.name}: output bigger than the ROM"
                val row = listOf(rom.name, SpikeUtil.mb(rom.length()), (System.currentTimeMillis() - start) / 1000,
                    SpikeUtil.mb(sampler.peakJavaHeapBytes), SpikeUtil.mb(Runtime.getRuntime().maxMemory()), sampler.peakPssKb / 1024,
                    SpikeUtil.mb(sampler.peakNativeHeapBytes), SpikeUtil.mb(disk), SpikeUtil.mb(asks), SpikeUtil.mb(outBytes))
                    .joinToString("\t")
                out.appendText(row + "\n")
                Log.i("UPRZX-RESOURCES", row)
            } catch (t: Throwable) {
                sampler.stop()
                problems += "${rom.name}: $t"
            } finally {
                work.listFiles()?.forEach { it.delete() }
            }
        }
        work.deleteRecursively()
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
