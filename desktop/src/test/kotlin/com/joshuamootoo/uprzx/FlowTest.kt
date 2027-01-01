/*
 * The Windows app's own path (settings file, RomJob, saving to a folder on disk) on the ROMs in testroms/, compared with
 * tools/golden/manifests/baseline.tsv, which the unmodified desktop engine made. Like AppFlowDeviceTest on the phone, a case
 * whose settings differ because the app applies the visibility rules is "not comparable", never a pass.
 * Results: desktop/build/flow.tsv. Skipped without ROMs. -Prom=<part of a name> and -Pprofiles=none,typical,max choose.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import com.dabomstew.pkrandom.Settings
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uprzx.core.Engine
import java.io.File

class FlowTest {
    @get:Rule val temp = TemporaryFolder()

    private fun lines(file: File) = file.readLines().filter { it.isNotEmpty() && !it.startsWith("#") }.map { it.split("\t") }

    /** As the reference was made: one kind of line ending, and without the time it took. */
    private fun logSha256(log: ByteArray) = String(log, Charsets.UTF_8).replace("\r\n", "\n").split("\n")
        .filter { !it.startsWith("Time elapsed: ") }.joinToString("") { "$it\n" }.byteInputStream().use { Streams.sha256(it) }

    @Test fun savedFilesMatchTheReference() {
        val part = System.getProperty("uprzx.test.rom") ?: ""
        val wanted = (System.getProperty("uprzx.test.profiles") ?: "none,typical,max").split(",")
        val roms = (File("../testroms").listFiles() ?: emptyArray()).filter { it.isFile && it.name.contains(part, ignoreCase = true) }
            .associateBy { it.name }
        val rows = lines(File("../tools/golden/manifests/baseline.tsv"))
        val cases = rows.drop(1).map { r -> rows[0].indices.associate { rows[0][it] to r.getOrElse(it) { "" } } }
            .filter { it["rom"] in roms && it["profile"] in wanted && it["status"] == "OK" }
        assumeTrue("SKIPPED: no ROMs in testroms", cases.isNotEmpty())
        val settings = lines(File("../tools/golden/profiles.tsv")).associate { it[0] to it[2] }

        Engine.initialize(temp.newFolder("engine"))
        val work = temp.newFolder("work")
        val out = temp.newFolder("out")
        val results = File("build/flow.tsv").apply { writeText("rom\tprofile\tseed\tresult\tdetail\n") }
        var identical = 0
        val problems = mutableListOf<String>()
        for (case in cases) {
            val rom = roms.getValue(case.getValue("rom"))
            var result: String
            var detail = ""
            try {
                val file = File(work, "s.rnqs")
                Engine.writeSettings(Settings.fromString(settings.getValue(case.getValue("profile"))).apply { romName = "x" }, file)
                Engine.load(rom).use { loaded ->
                    val r = RomJob.run(loaded, rom.name, RomJob.prepare(file, loaded), case.getValue("seed").toLong(), work, DiskFolder(out), {}, {})
                    val sha = File(out, r.romName).inputStream().use { Streams.sha256(it) }
                    assertEquals("reported hash", sha, r.sha256)
                    val diffs = listOf("checkValue" to r.checkValue.toString(), "outputSha256" to sha,
                        "logSha256" to logSha256(r.logBytes)).filter { (n, v) -> case[n] != v }.map { it.first }
                    result = when {
                        case["settings"] != r.settingsString -> "not comparable"
                        diffs.isEmpty() -> "identical".also { identical++ }
                        else -> "DIFFERENT".also { detail = diffs.joinToString(",") }
                    }
                }
            } catch (t: Throwable) {
                result = "ERROR"
                detail = t.toString().replace('\n', ' ').replace('\t', ' ')
            }
            // On Windows this fails if the engine still has the file open.
            out.listFiles()!!.forEach { if (!it.deleteRecursively()) { result = "ERROR"; detail += " cannot delete the output" } }
            val line = "${rom.name}\t${case["profile"]}\t${case["seed"]}\t$result\t$detail"
            if (result == "ERROR" || result == "DIFFERENT") problems += line
            results.appendText("$line\n")
            println(line)
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
        assumeTrue("SKIPPED: nothing could be compared", identical > 0)
    }
}
