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
import uprzx.core.Engine
import uprzx.core.LoadedRom
import uprzx.core.ProgressListener
import uprzx.golden.GuiVisibility
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** A failure with a message ready for the screen. */
class AppException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** A file being created in the folder the user chose. */
interface OutputDoc {
    val name: String
    /** Identifies the file after a restart, to clean up an interrupted run. */
    val key: String
    fun openOutput(): OutputStream
    fun openInput(): InputStream
    fun delete(): Boolean
}

interface OutputFolder {
    /** Never overwrites: if the name exists, the file gets a different name. */
    fun create(name: String): OutputDoc
}

class PreparedSettings(val settings: Settings, val warnings: List<String>)

class JobResult(
    val romName: String, val logName: String?, val seed: Long, val checkValue: Int, val sha256: String,
    val settingsString: String, val raceMode: Boolean, val warnings: List<String>, val logBytes: ByteArray,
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
        folder: OutputFolder, onStage: (String) -> Unit, onCreated: (OutputDoc) -> Unit, onSeed: (Long) -> Unit = {},
    ): JobResult {
        val info = rom.info()
        val s = prepared.settings
        validate(s)
        val actualSeed = seed ?: RandomSource.pickSeed()
        onSeed(actualSeed)
        val local = File(workDir, "output." + info.defaultExtension)
        local.delete()
        val created = mutableListOf<OutputDoc>()
        var ok = false
        try {
            onStage("Randomizing")
            val settingsString = s.toString()
            val r = rom.randomize(s, actualSeed, local, false, ProgressListener.NONE)

            onStage("Saving the ROM to your folder")
            val romDoc = newDoc(folder, Names.outputName(romDisplayName, actualSeed, info.defaultExtension), created, onCreated)
            val sha = local.inputStream().use { input -> save(romDoc) { Streams.copyHashing(input, it) } }
            onStage("Checking the saved ROM")
            verify(romDoc, sha)

            // Race mode: desktop does not offer the log, because it would give the answers away.
            var logDoc: OutputDoc? = null
            if (!s.isRaceMode) {
                onStage("Saving the log")
                val log = ByteArrayOutputStream().also { r.writeLog(it) }.toByteArray()
                logDoc = newDoc(folder, romDoc.name + ".log", created, onCreated)
                val logSha = save(logDoc) { Streams.copyHashing(log.inputStream(), it) }
                verify(logDoc, logSha)
            }
            ok = true
            return JobResult(romDoc.name, logDoc?.name, actualSeed, r.checkValue, sha, settingsString, s.isRaceMode,
                prepared.warnings, r.logBytes())
        } finally {
            local.delete()
            if (!ok) created.forEach { doc -> try { doc.delete() } catch (_: Exception) { } }
        }
    }

    private fun newDoc(folder: OutputFolder, name: String, created: MutableList<OutputDoc>, onCreated: (OutputDoc) -> Unit): OutputDoc {
        try {
            return folder.create(name).also { created += it; onCreated(it) }
        } catch (e: Exception) {
            throw AppException("Could not create a file in the chosen folder. Choose the folder again, or another one.", e)
        }
    }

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
        if (actual != expected) throw AppException("The saved file does not match what was written, so it was not kept. The phone " +
            "or the chosen folder may be full.")
    }

    const val MAX_RNQS = 1_000_000
}
