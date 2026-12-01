/*
 * Phase 4 on-device test: runs the app's own path (.rnqs file, RomJob, saved ROM and log) on every Gen 1-5 ROM
 * pushed to the phone and compares with tools/golden/manifests/baseline.tsv.
 * The reference applies the desktop visibility rules to the max profiles only; the app always applies them. A case
 * whose settings therefore differ is listed as "not comparable", never as a pass.
 * Results: files/results/app-flow.tsv and logcat tag UPRZX-APPFLOW. Skipped without ROMs.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dabomstew.pkrandom.Settings
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import uprzx.core.CustomNames
import uprzx.core.Engine
import uprzx.core.Presets
import uprzx.core.options.OptionModel
import java.io.File
import java.io.IOException
import java.io.OutputStream

@RunWith(AndroidJUnit4::class)
class AppFlowDeviceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val base = ctx.getExternalFilesDir(null)!!
    private val work = File(ctx.noBackupFilesDir, "appflow-work")
    private val out = File(ctx.noBackupFilesDir, "appflow-out")

    /** A plain folder instead of the system file picker's. */
    private open inner class DirFolder : OutputFolder {
        override fun create(name: String): OutputDoc {
            val f = File(out, name)
            if (!f.createNewFile()) throw IOException("exists")
            return doc(f)
        }
        open fun doc(f: File): OutputDoc = Doc(f)
        override fun createDir(name: String): OutputDir = SubDir(File(out, name).apply { if (!mkdir()) throw IOException("exists") })
    }

    private inner class SubDir(val f: File) : OutputDir {
        override val name get() = f.name
        override val key get() = f.path
        override fun delete() = f.deleteRecursively()
        override fun create(name: String): OutputDoc = Doc(File(f, name).apply { if (!createNewFile()) throw IOException("exists") })
        override fun createDir(name: String): OutputDir = SubDir(File(f, name).apply { if (!mkdir()) throw IOException("exists") })
    }

    private open class Doc(val f: File) : OutputDoc {
        override val name get() = f.name
        override val key get() = f.path
        override fun openOutput(): OutputStream = f.outputStream()
        override fun openInput() = f.inputStream()
        override fun delete() = f.delete()
    }

    @Before fun setUp() {
        Engine.initialize(File(ctx.noBackupFilesDir, "engine"))
        listOf(work, out).forEach { it.deleteRecursively(); it.mkdirs() }
    }

    private fun roms() = (File(base, "testroms").listFiles() ?: emptyArray())
        .filter { it.extension.lowercase() in setOf("gb", "gbc", "gba", "nds", "cci", "cxi", "app", "cia") }
        .filter { r -> InstrumentationRegistry.getArguments().getString("rom")?.let { r.name.contains(it) } ?: true }.sortedBy { it.name }

    @Test fun savedFilesMatchTheDesktopReference() {
        val roms = roms()
        val profilesFile = File(base, "golden/profiles.tsv")
        val baselineFile = File(base, "golden/baseline.tsv")
        assumeTrue("SKIPPED: no ROMs or reference pushed", roms.isNotEmpty() && profilesFile.isFile && baselineFile.isFile)
        val rows = baselineFile.readLines().filter { it.isNotEmpty() && !it.startsWith("#") }.map { it.split("\t") }
        val head = rows[0]
        fun cell(r: List<String>, n: String) = r[head.indexOf(n)]
        val reference = rows.drop(1).associateBy { Triple(cell(it, "rom"), cell(it, "profile"), cell(it, "seed")) }
        val results = File(base, "results").apply { mkdirs() }.resolve("app-flow.tsv")
        results.writeText("rom\tprofile\tseed\tresult\tdetail\n")
        var identical = 0
        val problems = mutableListOf<String>()
        for (rom in roms) for (p in profilesFile.readLines().filter { it.isNotEmpty() && !it.startsWith("#") }.map { it.split("\t") }) {
            for (seed in p[1].split(",").map { it.trim() }) {
                val ref = reference[Triple(rom.name, p[0], seed)] ?: continue
                if (cell(ref, "status") != "OK") continue
                var result: String
                var detail = ""
                try {
                    // Through a real .rnqs file, as the app reads it.
                    val rnqs = File(work, "s.rnqs")
                    Engine.writeSettings(Settings.fromString(p[2]).apply { romName = "x" }, rnqs)
                    Engine.load(rom).use { loaded ->
                        val prepared = RomJob.prepare(rnqs, loaded)
                        val created = mutableListOf<OutputItem>()
                        val r = RomJob.run(loaded, rom.name, prepared, seed.toLong(), work, DirFolder(), {}, { created += it })
                        val saved = File(out, r.romName)
                        val sha = saved.inputStream().use { Streams.sha256(it) }
                        assertEquals("reported hash", sha, r.sha256)
                        assertEquals("race mode saves no log", r.raceMode, r.logName == null)
                        r.logName?.let {
                            val log = File(out, it).readBytes()
                            assertArrayEquals(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()), log.copyOf(3))
                            assertArrayEquals(r.logBytes, log.copyOfRange(3, log.size))
                        }
                        assertFalse("local output deleted", File(work, "output." + loaded.info().defaultExtension).exists())
                        if (cell(ref, "settings") != r.settingsString) {
                            result = "not comparable"
                            detail = "settings differ from the reference; output same: ${cell(ref, "outputSha256") == sha}"
                        } else {
                            val diffs = mutableListOf<String>()
                            if (cell(ref, "checkValue") != r.checkValue.toString()) diffs += "checkValue"
                            if (cell(ref, "outputSha256") != sha) diffs += "outputSha256"
                            if (cell(ref, "logSha256") != SpikeUtil.sha256(SpikeUtil.normaliseLog(r.logBytes))) diffs += "logSha256"
                            result = if (diffs.isEmpty()) "identical" else "DIFFERENT"
                            detail = diffs.joinToString(",")
                            if (diffs.isEmpty()) identical++
                        }
                        created.forEach { it.delete() }
                    }
                } catch (t: Throwable) {
                    result = "ERROR"
                    detail = t.toString().replace('\n', ' ').replace('\t', ' ')
                    out.listFiles()?.forEach { it.delete() }
                }
                if (result == "ERROR" || result == "DIFFERENT") problems += "${rom.name} ${p[0]} $seed: $result $detail"
                results.appendText("${rom.name}\t${p[0]}\t$seed\t$result\t$detail\n")
                Log.i("UPRZX-APPFLOW", "${rom.name} | ${p[0]} | $seed | $result | $detail")
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
        assumeTrue("SKIPPED: nothing could be compared", identical > 0)
    }

    /**
     * Phase 5: every test profile loaded into the option model on this device gives the settings string the real desktop
     * window gives on the PC (golden/expected-settings.tsv, made by tools/options/run-oracle.sh), and a ROM can be
     * randomized with settings that came from the model. Profile rows also go through a saved .rnqs and back.
     */
    @Test fun optionModelMatchesTheDesktopWindow() {
        val expectedFile = File(base, "golden/expected-settings.tsv")
        val profilesFile = File(base, "golden/profiles.tsv")
        val roms = roms()
        assumeTrue("SKIPPED: no ROMs or expected settings pushed", roms.isNotEmpty() && expectedFile.isFile)
        val expected = expectedFile.readLines().map { it.split("\t") }.associate { (it[0] to it[1]) to it[2] }
        val profiles = profilesFile.readLines().filter { it.isNotEmpty() && !it.startsWith("#") }.map { it.split("\t") }
        var compared = 0
        val problems = mutableListOf<String>()
        for (rom in roms) Engine.load(rom).use { loaded ->
            val m = OptionModel(loaded.handler())
            for (p in profiles) {
                val want = expected[rom.name to p[0]] ?: continue
                val s = Settings.fromString(p[2])
                RomJob.tweak(s, loaded)
                m.load(s)
                val got = m.settings().toString()
                val f = File(work, "m.rnqs")
                Engine.writeSettings(m.settings(), f)
                m.load(RomJob.readSettings(f))
                if (got != want) problems += "${rom.name} ${p[0]}: settings differ"
                if (m.settings().toString() != want) problems += "${rom.name} ${p[0]}: changed by saving and loading"
                compared++
            }
            m.snapshot()
            m.reset()
            m.tap("wpRandomRadioButton")
            m.set("tpComboBox", 1)
            val created = mutableListOf<OutputItem>()
            val r = RomJob.run(loaded, rom.name, PreparedSettings(m.settings(), emptyList()), 7, work, DirFolder(), {}, { created += it })
            if (File(out, r.romName).length() == 0L) problems += "${rom.name}: empty output"
            created.forEach { it.delete() }
        }
        Log.i("UPRZX-APPFLOW", "option model: $compared profiles compared, ${problems.size} problems")
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
        assumeTrue("SKIPPED: nothing compared", compared > 0)
    }

    private fun table(name: String): List<Map<String, String>> {
        val f = File(base, "golden/$name")
        if (!f.isFile) return emptyList()
        val rows = f.readLines().filter { it.isNotEmpty() && !it.startsWith("#") }.map { it.split("\t") }
        return rows.drop(1).map { r -> rows[0].indices.associate { rows[0][it] to r.getOrElse(it) { "" } } }
    }

    /**
     * Phase 7: LayeredFS output, as folder and as ZIP, against the desktop reference (baseline-layeredfs.tsv). With a
     * golden/update.cia (see tools/golden/make-3ds-variants.py), also that update, against baseline-update.tsv.
     */
    @Test fun layeredFsMatchesTheDesktopReference() {
        val profiles = File(base, "golden/profiles.tsv").takeIf { it.isFile }?.readLines()?.filter { it.isNotEmpty() && !it.startsWith("#") }
            ?.map { it.split("\t") }?.associate { it[0] to it[2] } ?: emptyMap()
        var compared = 0
        val problems = mutableListOf<String>()
        val update = File(base, "golden/update.cia")
        for ((reference, withUpdate) in listOf("baseline-layeredfs.tsv" to false, "baseline-update.tsv" to true)) {
            if (withUpdate && !update.isFile) continue
            for (row in table(reference)) {
                val rom = roms().firstOrNull { it.name == row["rom"] } ?: continue
                if (row["status"] != "OK") continue
                val what = "${rom.name} ${row["profile"]} ${row["seed"]} update=$withUpdate"
                // Every kind for the first profile; the folder, which is what the reference holds, for all.
                val kinds = if (row["profile"] == "none" || withUpdate) listOf(OutputKind.FOLDER, OutputKind.ZIP) else listOf(OutputKind.FOLDER)
                for (kind in kinds) try {
                    Engine.load(rom).use { loaded ->
                        if (withUpdate) loaded.applyGameUpdate(update)
                        val prepared = RomJob.prepare(Settings.fromString(profiles[row["profile"]]!!), loaded)
                        val created = mutableListOf<OutputItem>()
                        val r = RomJob.run(loaded, rom.name, prepared, row["seed"]!!.toLong(), work, DirFolder(), {}, { created += it }, kind = kind)
                        val saved = File(out, r.romName)
                        val sha = if (kind == OutputKind.FOLDER) RomJob.treeSha256(saved) else saved.inputStream().use(Streams::zipTreeSha256)
                        val diffs = mutableListOf<String>()
                        if (sha != r.sha256) diffs += "reported hash"
                        if (File(work, "output-layeredfs").exists()) diffs += "local output left"
                        val comparable = row["settings"] == r.settingsString
                        if (comparable) {
                            if (row["outputSha256"] != sha) diffs += "output"
                            if (row["checkValue"] != r.checkValue.toString()) diffs += "checkValue"
                            if (row["logSha256"] != SpikeUtil.sha256(SpikeUtil.normaliseLog(r.logBytes))) diffs += "log"
                            compared++
                        }
                        created.forEach { it.delete() }
                        if (out.list()!!.isNotEmpty()) diffs += "files left"
                        if (diffs.isNotEmpty()) problems += "$what $kind: $diffs"
                        Log.i("UPRZX-APPFLOW", "$what | $kind | ${if (diffs.isEmpty()) (if (comparable) "identical" else "not comparable") else diffs}")
                    }
                } catch (t: Throwable) {
                    problems += "$what $kind: $t"
                    Log.i("UPRZX-APPFLOW", "$what | $kind | ERROR | $t")
                    out.listFiles()?.forEach { it.deleteRecursively() }
                }
                if (withUpdate) Engine.load(rom).use { loaded ->
                    loaded.applyGameUpdate(update)
                    assertThrows("no game file with an update", AppException::class.java) {
                        RomJob.run(loaded, rom.name, RomJob.prepare(null as File?, loaded), 1, work, DirFolder(), {}, {})
                    }
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
        assumeTrue("SKIPPED: nothing compared", compared > 0)
    }

    /**
     * Phase 8: a run's own .rndp file, read back, gives the same ROM again; and presets with other custom names give what
     * the desktop engine gives with those names (golden/names.rncn and baseline-names.tsv, made by run-baseline --names).
     */
    @Test fun presetsGiveTheSameGame() {
        val namesFile = File(base, "golden/names.rncn")
        val reference = table("baseline-names.tsv").groupBy { it["rom"] }
        val profiles = File(base, "golden/profiles.tsv").takeIf { it.isFile }?.readLines()?.filter { it.isNotEmpty() && !it.startsWith("#") }
            ?.map { it.split("\t") }?.associate { it[0] to it[2] } ?: emptyMap()
        val roms = roms()
        assumeTrue("SKIPPED: no ROMs pushed", roms.isNotEmpty() && profiles.isNotEmpty())
        // The test needs the bundled names; the names on this phone are put back at the end.
        val mine = if (CustomNames.isCustomised()) CustomNames.bytes() else null
        CustomNames.reset()
        val problems = mutableListOf<String>()
        var compared = 0
        for (rom in roms) try {
            val created = mutableListOf<OutputItem>()
            val first = Engine.load(rom).use { l ->
                RomJob.run(l, rom.name, RomJob.prepare(Settings.fromString(profiles["typical"]!!), l), 99, work, DirFolder(), {}, { created += it })
            }
            created.forEach { it.delete() }
            val typed = Presets.parse("99", Presets.shareable(first.settingsString))
            for (p in listOf(Presets.read(first.preset), typed)) Engine.load(rom).use { l ->
                assertEquals(l.info().name, p.romName)
                created.clear()
                val m = OptionModel(l.handler())
                m.load(p.settings().also { RomJob.tweak(it, l) })
                val s = m.settings()
                if (p.customNames != null) s.customNames = p.customNames
                val r = RomJob.run(l, rom.name, PreparedSettings(s, emptyList()), p.seed, work, DirFolder(), {}, { created += it })
                created.forEach { it.delete() }
                if (r.sha256 != first.sha256 || r.checkValue != first.checkValue) problems += "${rom.name}: the preset gives another game"
                compared++
            }
            if (namesFile.isFile) for (row in reference[rom.name].orEmpty()) Engine.load(rom).use { l ->
                created.clear()
                val prepared = RomJob.prepare(Settings.fromString(profiles[row["profile"]]!!), l)
                val file = Presets.write(row["seed"]!!.toLong(), prepared.settings.toString(), namesFile.readBytes())
                val p = Presets.read(file)
                prepared.settings.customNames = p.customNames
                val r = RomJob.run(l, rom.name, prepared, p.seed, work, DirFolder(), {}, { created += it },
                    outputName = "random7", saveLog = false)
                val extension = l.info().defaultExtension
                if (r.romName != "random7.$extension" || r.logName != null || created.size != 1) problems += "${rom.name}: batch name or log"
                created.forEach { it.delete() }
                val same = r.sha256 == row["outputSha256"] && r.checkValue.toString() == row["checkValue"]
                if (row["settings"] == r.settingsString && !same) problems += "${rom.name} ${row["profile"]}: differs with custom names"
                Log.i("UPRZX-APPFLOW", "${rom.name} names ${row["profile"]} | ${if (same) "identical" else "DIFFERENT"}")
                compared++
            }
        } catch (t: Throwable) {
            problems += "${rom.name}: $t"
            out.listFiles()?.forEach { it.deleteRecursively() }
        }
        if (mine != null) CustomNames.importFile(mine)
        Log.i("UPRZX-APPFLOW", "presets: $compared compared, ${problems.size} problems")
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** Full storage, a lost SD card, a bad write: nothing half-written may stay behind. */
    @Test fun aFailedSaveLeavesNothingBehind() {
        val rom = roms().minByOrNull { it.length() }
        assumeTrue("SKIPPED: no ROMs pushed", rom != null)
        val breaks = listOf<(File) -> OutputDoc>(
            { f -> object : Doc(f) { override fun openOutput() = object : OutputStream() {
                override fun write(b: Int) = throw IOException("disk full")
            } } },
            { f -> object : Doc(f) { override fun openInput() = byteArrayOf(1).inputStream().let { java.io.FileInputStream(File(work, "bad").apply { writeBytes(byteArrayOf(1)) }) } } },
            // The ROM saves, the log fails: the ROM must go too.
            { f -> if (f.name.endsWith(".log")) object : Doc(f) { override fun openOutput(): OutputStream = throw IOException("gone") } else Doc(f) },
        )
        for (b in breaks) Engine.load(rom!!).use { loaded ->
            val folder = object : DirFolder() { override fun doc(f: File) = b(f) }
            assertThrows(AppException::class.java) {
                RomJob.run(loaded, rom.name, RomJob.prepare(null as File?, loaded), 1, work, folder, {}, {})
            }
            assertEquals(emptyList<String>(), out.list()!!.toList())
            assertEquals(emptyList<String>(), work.list()!!.filter { it.startsWith("output") })
        }
    }

    @Test fun badSettingsFilesAreRejected() {
        val f = File(work, "bad.rnqs")
        val bad = listOf(ByteArray(0), ByteArray(7), ByteArray(64) { 0x7f },
            java.nio.ByteBuffer.allocate(20).putInt(322).putInt(12).array(),
            java.nio.ByteBuffer.allocate(20).putInt(400).putInt(12).array())
        for (b in bad) {
            f.writeBytes(b)
            assertThrows(AppException::class.java) { RomJob.readSettings(f) }
        }
    }
}
