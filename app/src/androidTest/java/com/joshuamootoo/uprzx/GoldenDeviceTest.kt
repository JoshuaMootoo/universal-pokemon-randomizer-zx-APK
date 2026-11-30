/*
 * On-device golden-master test (BUILD_SPEC 7.1 / Phase 3). Runs reference cases through the facade on the
 * phone and compares each with tools/golden/manifests/baseline.tsv. Writes a results table with time,
 * memory and disk use. Skipped (not passed) when no ROMs or reference files have been pushed.
 *
 * Inputs, pushed with tools/device/push-testroms.ps1 into the app's external files folder
 *   /sdcard/Android/data/com.joshuamootoo.uprzx/files/
 *     testroms/<ROM files, same names as on the PC>
 *     golden/profiles.tsv, golden/baseline.tsv
 * Options (gradlew ... -Pandroid.testInstrumentationRunnerArguments.<name>=<value>):
 *   profiles=none,typical,max   (default none,typical,max)
 *   rom=<part of a file name>    (default: every ROM pushed)
 * Output: files/results/device-results.tsv (appended), and logcat tag UPRZX-GOLDEN.
 *
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dabomstew.pkrandom.Settings
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import uprzx.core.Engine
import uprzx.core.EngineException
import uprzx.core.ProgressListener
import uprzx.golden.GuiVisibility
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class GoldenDeviceTest {

    private val tag = "UPRZX-GOLDEN"
    private val romExtensions = setOf("gb", "sgb", "gbc", "gba", "nds", "3ds", "cci", "cxi", "cia", "app")

    private fun readTsv(file: File): List<Map<String, String>> {
        val lines = file.readLines(Charsets.UTF_8).filter { it.isNotEmpty() && !it.startsWith("#") }
        if (lines.isEmpty()) return emptyList()
        val header = lines[0].split("\t")
        return lines.drop(1).map { line ->
            val cells = line.split("\t")
            header.indices.associate { header[it] to cells.getOrElse(it) { "" } }
        }
    }

    @Test
    fun casesMatchTheDesktopReference() {
        val args = InstrumentationRegistry.getArguments()
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val base = ctx.getExternalFilesDir(null)!!
        val romDir = File(base, "testroms")
        val goldenDir = File(base, "golden")
        val profilesFile = File(goldenDir, "profiles.tsv")
        val baselineFile = File(goldenDir, "baseline.tsv")
        val romFilter = args.getString("rom")
        val roms = (romDir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.extension.lowercase(Locale.ROOT) in romExtensions }
            .filter { romFilter == null || it.name.contains(romFilter) }
            .sortedBy { it.name }
        assumeTrue("SKIPPED: no ROMs in $romDir (push them first). Nothing about randomization verified.", roms.isNotEmpty())
        assumeTrue("SKIPPED: $profilesFile or $baselineFile missing", profilesFile.isFile && baselineFile.isFile)

        val wanted = (args.getString("profiles") ?: "none,typical,max").split(",").map { it.trim() }.toSet()
        val profiles = profilesFile.readLines().filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.split("\t") }.filter { it[0] in wanted }
        val reference = readTsv(baselineFile).associateBy { Triple(it["rom"], it["profile"], it["seed"]) }

        val engineRoot = File(ctx.noBackupFilesDir, "engine")
        val outDir = File(ctx.noBackupFilesDir, "golden-out").apply { mkdirs() }
        Engine.initialize(engineRoot)

        val resultsDir = File(base, "results").apply { mkdirs() }
        val results = File(resultsDir, "device-results.tsv")
        val runId = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT).format(Date())
        if (!results.exists()) {
            results.writeText("run\tdevice\tandroid\tjavaHeapLimitMB\trom\tgen\tprofile\tseed\tstatus\tmatch\tseconds\t" +
                    "peakJavaHeapMB\tpeakPssMB\tpeakNativeMB\tpeakTempMB\toutputMB\toutputSha256\tdetail\n")
        }
        val device = "${Build.MANUFACTURER} ${Build.MODEL}"
        val heapLimitMb = Runtime.getRuntime().maxMemory() / (1024 * 1024)

        var compared = 0
        val problems = mutableListOf<String>()
        for (rom in roms) {
            for (p in profiles) {
                for (seedText in p[1].split(",")) {
                    val seed = seedText.trim().toLong()
                    val key = Triple(rom.name, p[0], seedText.trim())
                    val expected = reference[key]
                    val sampler = MemorySampler(engineRoot)
                    val start = System.currentTimeMillis()
                    var status = "ERROR"
                    var match = "n/a"
                    var gen = ""
                    var detail = ""
                    var outSha = ""
                    var outMb = 0L
                    val out = File(outDir, "out.bin")
                    try {
                        Engine.load(rom).use { loaded ->
                            gen = loaded.info().generation.toString()
                            if (p[0] == "max-everylevel" && loaded.info().generation < 3) {
                                status = "N/A"
                                return@use
                            }
                            val settings = Settings.fromString(p[2])
                            loaded.tweakForRom(settings)
                            settings.romName = loaded.handler().romName
                            if (p[0] == "max" || p[0] == "max-everylevel") GuiVisibility.apply(settings, loaded.handler())
                            val settingsString = settings.toString()
                            out.delete()
                            sampler.start()
                            val r = loaded.randomize(settings, seed, out, false, ProgressListener.NONE)
                            sampler.stop()
                            status = "OK"
                            outSha = SpikeUtil.sha256(out)
                            outMb = SpikeUtil.mb(out.length())
                            val logSha = SpikeUtil.sha256(SpikeUtil.normaliseLog(r.logBytes()))
                            if (expected != null) {
                                compared++
                                val diffs = mutableListOf<String>()
                                if (expected["status"] != "OK") diffs += "reference status ${expected["status"]}"
                                if (expected["settings"] != settingsString) diffs += "settings"
                                if (expected["checkValue"] != r.checkValue.toString()) diffs += "checkValue"
                                if (expected["outputSha256"] != outSha) diffs += "outputSha256"
                                if (expected["logSha256"] != logSha) diffs += "logSha256"
                                match = if (diffs.isEmpty()) "identical" else "DIFFERENT"
                                if (diffs.isNotEmpty()) {
                                    detail = diffs.joinToString(",")
                                    problems += "${rom.name} ${p[0]} $seed differs: $detail"
                                }
                            } else {
                                match = "no reference"
                            }
                        }
                    } catch (e: EngineException) {
                        sampler.stop()
                        detail = "${e.kind}: ${e.message}"
                        problems += "${rom.name} ${p[0]} $seed failed: $detail"
                    } catch (t: Throwable) {
                        sampler.stop()
                        detail = t.toString()
                        problems += "${rom.name} ${p[0]} $seed failed: $detail"
                    } finally {
                        out.delete()
                    }
                    val seconds = (System.currentTimeMillis() - start) / 1000.0
                    val row = listOf(runId, device, Build.VERSION.RELEASE, heapLimitMb, rom.name, gen, p[0], seed, status, match,
                        "%.1f".format(Locale.ROOT, seconds), SpikeUtil.mb(sampler.peakJavaHeapBytes), sampler.peakPssKb / 1024,
                        SpikeUtil.mb(sampler.peakNativeHeapBytes), SpikeUtil.mb(sampler.peakWorkDirBytes), outMb, outSha,
                        detail.replace('\t', ' ').replace('\n', ' '))
                    results.appendText(row.joinToString("\t") + "\n")
                    Log.i(tag, row.joinToString(" | "))
                }
            }
        }
        Log.i(tag, "Compared $compared case(s) with the reference; problems: ${problems.size}")
        assertTrue("Compared $compared case(s). Problems:\n" + problems.joinToString("\n"), problems.isEmpty())
        assumeTrue("SKIPPED: none of the pushed ROMs/profiles has a reference case", compared > 0)
    }
}
