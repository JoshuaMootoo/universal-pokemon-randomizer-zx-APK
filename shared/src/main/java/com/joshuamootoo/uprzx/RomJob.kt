/*
 * One randomize-and-save run: engine output into private storage, then a checked copy into the chosen folder.
 * Knows nothing about screens or services, so the on-device tests run exactly this code.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import com.dabomstew.pkrandom.RandomSource
import com.dabomstew.pkrandom.Settings
import com.dabomstew.pkrandom.pokemon.ExpCurve
import uprzx.core.CustomNames
import uprzx.core.Engine
import uprzx.core.LoadedRom
import uprzx.core.Presets
import uprzx.core.ProgressListener
import uprzx.golden.GuiVisibility
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** A failure with a message ready for the screen. */
class AppException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** A file or folder being created in the folder the user chose. */
interface OutputItem {
    val name: String
    /** Identifies it after a restart, to clean up an interrupted run. */
    val key: String
    fun delete(): Boolean
}

interface OutputDoc : OutputItem {
    fun openOutput(): OutputStream
    fun openInput(): InputStream
}

interface OutputFolder {
    /** Never overwrites: if the name exists, the file gets a different name. */
    fun create(name: String): OutputDoc
    /** The same for a folder. */
    fun createDir(name: String): OutputDir = throw UnsupportedOperationException()
}

/** delete() removes everything in it. */
interface OutputDir : OutputItem, OutputFolder

/** What a 3DS game is saved as. Other games are always FILE. */
enum class OutputKind(val label: String, val explanation: String) {
    FILE("Full game (.cxi)", "A complete game file, about the size of the game."),
    FOLDER("LayeredFS folder", "Only the changed files, in a folder named after the game's title ID, for a mod folder."),
    ZIP("LayeredFS ZIP", "The same changed files in one ZIP, easier to move to another device."),
}

class PreparedSettings(val settings: Settings, val warnings: List<String>)

class JobResult(
    val romName: String, val logName: String?, val seed: Long, val checkValue: Int, val sha256: String,
    val settingsString: String, /** A .rndp file that gives the same game. */ val preset: ByteArray, val raceMode: Boolean, val warnings: List<String>, val logBytes: ByteArray,
    /** The saved game's key. */ val romKey: String, /** A LayeredFS folder, which cannot be shared as one file. */ val isFolder: Boolean,
)

object RomJob {
    private fun text(key: String) = Names.plain(Engine.bundle().getString(key))

    /** The settings file, adjusted to this ROM as desktop does when loading one; or unchanged settings if null. */
    fun prepare(rnqs: File?, rom: LoadedRom): PreparedSettings =
        prepare(if (rnqs != null) readSettings(rnqs) else Settings().apply { selectedEXPCurve = ExpCurve.MEDIUM_FAST }, rom)

    fun prepare(s: Settings, rom: LoadedRom): PreparedSettings {
        val warnings = tweak(s, rom)
        s.currentRestrictions?.limitToGen(rom.info().generation) // desktop restoreStateFromSettings
        s.romName = rom.info().name
        // Options the desktop GUI hides for this game never reach the engine there; some of them crash it.
        GuiVisibility.apply(s, rom.handler())
        return PreparedSettings(s, warnings)
    }

    /** Adjusts settings to this ROM as desktop loadQS does, and returns the warnings desktop shows. */
    fun tweak(s: Settings, rom: LoadedRom): List<String> {
        val warnings = mutableListOf<String>()
        val feedback = s.tweakForRom(rom.handler())
        if (feedback.isChangedStarter && s.startersMod == Settings.StartersMod.CUSTOM) warnings += text("GUI.starterUnavailable")
        if (feedback.isRemovedCodeTweaks) {
            warnings += "Some misc. tweaks in the settings file are not available for this game and were left out."
        }
        if (s.isUpdatedFromOldVersion) warnings += text("GUI.settingsFileOlder")
        return warnings
    }

    /** The desktop checks before saving (NewRandomizerGUI.saveROM), for settings that came from a file. */
    fun validate(s: Settings) {
        if (s.isRaceMode && s.trainersMod == Settings.TrainersMod.UNCHANGED && s.wildPokemonMod == Settings.WildPokemonMod.UNCHANGED) {
            throw AppException(text("GUI.raceModeRequirements"))
        }
        if (s.isLimitPokemon && (s.currentRestrictions == null || s.currentRestrictions.nothingSelected())) {
            throw AppException("The settings file limits which Pokemon appear, but allows none for this game.")
        }
    }

    fun readSettings(rnqs: File): Settings {
        if (rnqs.length() > MAX_RNQS || !Names.rnqsLengthOk(rnqs.readBytes())) throw AppException(text("GUI.invalidSettingsFile"))
        try {
            return Engine.readSettings(rnqs)
        } catch (e: UnsupportedOperationException) {
            throw AppException(e.message ?: text("GUI.invalidSettingsFile"), e)
        } catch (e: IOException) {
            throw AppException(text("GUI.settingsLoadFailed"), e)
        } catch (e: RuntimeException) {
            throw AppException(text("GUI.invalidSettingsFile"), e)
        }
    }

    /**
     * Randomizes [rom] (freshly loaded, consumed by this call) and saves ROM and log into [folder].
     * Every created file is read back and compared before success is reported; on any failure they are deleted.
     * [onCreated] is called before bytes are written, so an interrupted run can be cleaned up later.
     */
    fun run(
        rom: LoadedRom, romDisplayName: String, prepared: PreparedSettings, seed: Long?, workDir: File,
        folder: OutputFolder, onStage: (String) -> Unit, onCreated: (OutputItem) -> Unit, onSeed: (Long) -> Unit = {},
        kind: OutputKind = OutputKind.FILE, /** Batch: file name without extension. */ outputName: String? = null, saveLog: Boolean = true,
        /** A ROM hack (1.2.0): turns the randomized original game into the file to save. Game files only. */
        hack: ((File) -> File)? = null,
    ): JobResult {
        val info = rom.info()
        val s = prepared.settings
        validate(s)
        if (kind == OutputKind.FILE && info.gameUpdateVersion != null) {
            // As desktop: the update's files cannot go into the game file.
            throw AppException(text("GUI.savingWithGameUpdate"))
        }
        val actualSeed = seed ?: RandomSource.pickSeed()
        onSeed(actualSeed)
        val local = File(workDir, "output." + info.defaultExtension)
        local.delete()
        val localDir = File(workDir, "output-layeredfs")
        localDir.deleteRecursively()
        val created = mutableListOf<OutputItem>()
        var ok = false
        try {
            onStage("Randomizing")
            val settingsString = s.toString()
            val preset = Presets.write(actualSeed, settingsString, CustomNames.bytes())
            val asDirectory = kind != OutputKind.FILE
            val r = rom.randomize(s, actualSeed, if (asDirectory) localDir else local, asDirectory, ProgressListener.NONE)

            onStage("Saving to your folder")
            val sha: String
            val savedName: String
            val romKey: String
            when (kind) {
                OutputKind.FILE -> {
                    val result = if (hack != null) {
                        onStage("Copying the randomized parts into the patched game")
                        hack(local).also { local.delete() }
                    } else local
                    val romDoc = newDoc(folder, (outputName?.let { "$it.${info.defaultExtension}" } ?: Names.outputName(romDisplayName, actualSeed, info.defaultExtension)), created, onCreated)
                    sha = try {
                        result.inputStream().use { input -> save(romDoc) { Streams.copyHashing(input, it) } }
                    } finally {
                        result.delete() // frees its space before the log and the checks
                    }
                    onStage("Checking the saved ROM")
                    verify(romDoc, sha)
                    savedName = romDoc.name
                    romKey = romDoc.key
                }
                OutputKind.FOLDER -> {
                    val dir = try {
                        folder.createDir(outputName ?: Names.outputStem(romDisplayName, actualSeed)).also { created += it; onCreated(it) }
                    } catch (e: Exception) {
                        throw AppException(CANNOT_CREATE, e)
                    }
                    sha = saveTree(localDir, dir) { onStage("Saving and checking $it") }
                    savedName = dir.name
                    romKey = dir.key
                }
                OutputKind.ZIP -> {
                    val doc = newDoc(folder, (outputName?.let { "$it.zip" } ?: Names.outputName(romDisplayName, actualSeed, "zip")), created, onCreated)
                    sha = treeSha256(localDir)
                    val zipSha = save(doc) { Streams.zipHashing(localDir, it) }
                    onStage("Checking the saved ZIP")
                    verify(doc, zipSha)
                    val inside = try {
                        doc.openInput().use { Streams.zipTreeSha256(it) }
                    } catch (e: Exception) {
                        throw AppException("The saved ZIP could not be read back, so it was not kept.", e)
                    }
                    if (inside != sha) throw AppException("The saved ZIP does not match the randomized files, so it was not kept.")
                    savedName = doc.name
                    romKey = doc.key
                }
            }

            // Race mode: desktop does not offer the log, because it would give the answers away.
            var logDoc: OutputDoc? = null
            if (!s.isRaceMode && saveLog) {
                onStage("Saving the log")
                val log = ByteArrayOutputStream().also { r.writeLog(it) }.toByteArray()
                logDoc = newDoc(folder, "$savedName.log", created, onCreated)
                val logSha = save(logDoc) { Streams.copyHashing(log.inputStream(), it) }
                verify(logDoc, logSha)
            }
            ok = true
            return JobResult(savedName, logDoc?.name, actualSeed, r.checkValue, sha, settingsString, preset, s.isRaceMode,
                prepared.warnings, r.logBytes(), romKey, kind == OutputKind.FOLDER)
        } finally {
            local.delete()
            localDir.deleteRecursively()
            if (!ok) created.forEach { doc -> try { doc.delete() } catch (_: Exception) { } }
        }
    }

    /** Saves a copy of [file] into [folder] as [name] (never overwriting), read back and checked. Returns the saved name. */
    fun saveCopy(file: File, folder: OutputFolder, name: String, onCreated: (OutputItem) -> Unit = {}): String {
        val created = mutableListOf<OutputItem>()
        var ok = false
        try {
            val doc = newDoc(folder, name, created, onCreated)
            val sha = file.inputStream().use { input -> save(doc) { Streams.copyHashing(input, it) } }
            verify(doc, sha)
            ok = true
            return doc.name
        } finally {
            if (!ok) created.forEach { doc -> try { doc.delete() } catch (_: Exception) { } }
        }
    }

    private fun newDoc(folder: OutputFolder, name: String, created: MutableList<OutputItem>, onCreated: (OutputItem) -> Unit): OutputDoc {
        try {
            return folder.create(name).also { created += it; onCreated(it) }
        } catch (e: Exception) {
            throw AppException(CANNOT_CREATE, e)
        }
    }

    /** Copies a folder, reading every file back. Returns the folder's hash (see treeSha256). */
    private fun saveTree(from: File, to: OutputDir, onFile: (String) -> Unit): String {
        val lines = sortedSetOf<String>()
        fun copy(dir: File, target: OutputFolder, path: String) {
            for (f in (dir.listFiles() ?: throw AppException("The randomized files could not be read."))) {
                try {
                    if (f.isDirectory) {
                        val d = target.createDir(f.name)
                        if (d.name != f.name) throw IOException("folder was named ${d.name} instead of ${f.name}")
                        copy(f, d, "$path${f.name}/")
                        continue
                    }
                    onFile(f.name)
                    val doc = target.create(f.name)
                    // The game only finds files with exactly these names.
                    if (doc.name != f.name) throw IOException("file was named ${doc.name} instead of ${f.name}")
                    val sha = f.inputStream().use { input -> save(doc) { Streams.copyHashing(input, it) } }
                    verify(doc, sha)
                    lines += "$path${f.name}\t$sha\n"
                } catch (e: AppException) {
                    throw e
                } catch (e: Exception) {
                    throw AppException(CANNOT_CREATE, e)
                }
            }
        }
        copy(from, to, "")
        return Streams.sha256(lines.joinToString("").byteInputStream())
    }

    /** One hash for a folder: the sorted lines "relative/path TAB sha256 LF", hashed. Same as GoldenCase.treeSha256. */
    fun treeSha256(dir: File): String = Streams.sha256(dir.walkTopDown().filter { it.isFile }
        .map { it.relativeTo(dir).invariantSeparatorsPath + "\t" + it.inputStream().use(Streams::sha256) + "\n" }
        .toSortedSet().joinToString("").byteInputStream())

    private fun save(doc: OutputDoc, write: (OutputStream) -> String): String =
        try {
            doc.openOutput().use { out ->
                val sha = write(out)
                // A full phone can accept writes into its cache and fail later: force them to disk now.
                (out as? java.io.FileOutputStream)?.fd?.let { fd -> try { fd.sync() } catch (e: java.io.SyncFailedException) {
                    if (Names.isOutOfSpace(e)) throw e // some folders (cloud) cannot sync; the read-back still checks them
                } }
                sha
            }
        } catch (e: Exception) {
            throw AppException("Saving to the chosen folder failed. Check that it has enough free space.", e)
        }

    private fun verify(doc: OutputDoc, expected: String) {
        val actual = try {
            doc.openInput().use { Streams.sha256(it) }
        } catch (e: Exception) {
            throw AppException("The saved file could not be read back, so it was not kept.", e)
        }
        if (actual != expected) throw AppException("The saved file does not match what was written, so it was not kept. The ${Words.DEVICE} " +
            "or the chosen folder may be full.")
    }

    private const val CANNOT_CREATE = "Could not create a file in the chosen folder. Choose the folder again, or another one."
    const val MAX_RNQS = 1_000_000
}
