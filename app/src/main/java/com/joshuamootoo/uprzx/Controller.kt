/*
 * App state and the single engine thread. Lives as long as the process, so rotating the phone or leaving the
 * screen does not touch a running job (Android recreates the Activity on rotation; think of this as a C#
 * singleton service the screen data-binds to).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.StatFs
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import uprzx.core.Engine
import uprzx.core.EngineException
import uprzx.core.LoadedRom
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

class UprzxApp : Application() {
    /** Created on first use (by the screen or the service), not by the on-device tests, which drive the engine themselves. */
    val controller by lazy { Controller(this) }
}

data class RomUi(
    val fileName: String, val name: String, val code: String, val generation: Int, val support: String,
    val valid: Boolean, val mascot: Bitmap?,
)

data class ResultUi(
    val romName: String, val logName: String?, val folder: String, val seed: Long, val checkValue: String?,
    val warnings: List<String>,
)

data class ErrorUi(val message: String, val report: String?)

data class UiState(
    val engineReady: Boolean = false,
    /** Non-null while the engine thread is working: what it is doing (no invented percentages). */
    val stage: String? = "Starting",
    val rom: RomUi? = null,
    val settingsName: String? = null,
    val folderName: String? = null,
    val warnings: List<String> = emptyList(),
    val result: ResultUi? = null,
    val error: ErrorUi? = null,
    val notice: String? = null,
)

class Controller(private val app: Application) {
    private val engineThread = Executors.newSingleThreadExecutor { r -> Thread(null, r, "uprzx-engine") }
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val workDir = File(app.noBackupFilesDir, "work")
    private val romDir = File(workDir, "rom")
    private val outDir = File(workDir, "out")
    private val settingsFile = File(workDir, "settings.rnqs")
    private val marker = File(app.noBackupFilesDir, "job.running")
    private val prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val resolver get() = app.contentResolver

    // Engine thread only:
    private var romFile: File? = null
    private var loaded: LoadedRom? = null
    private var pendingSeed: Long? = null
    private var outOfMemory = false

    private fun stage(text: String) = _state.update { it.copy(stage = text) }

    init {
        engineThread.execute {
            try {
                Engine.initialize(File(app.noBackupFilesDir, "engine"))
                workDir.deleteRecursively()
                romDir.mkdirs()
                outDir.mkdirs()
                val notice = recoverInterruptedJob()
                val folder = restoreFolder()
                _state.update { it.copy(engineReady = true, stage = null, folderName = folder, notice = notice) }
            } catch (t: Throwable) {
                _state.update { it.copy(stage = null, error = error("The randomizer could not start.", t)) }
            }
        }
    }

    /** The process died during a run (Android can do that): never leave a half-written ROM looking finished. */
    private fun recoverInterruptedJob(): String? {
        if (!marker.exists()) return null
        var left = false
        for (key in marker.readLines().filter { it.isNotBlank() }) {
            try {
                if (!SafDoc(resolver, Uri.parse(key), "").delete()) left = true
            } catch (_: Exception) {
                left = true
            }
        }
        marker.delete()
        return "The last run was interrupted before it finished." +
            if (left) " An incomplete file may be left in your output folder; do not use it."
            else " No incomplete files were kept."
    }

    private fun folderUri(): Uri? = prefs.getString("folder", null)?.let { Uri.parse(it) }

    private fun restoreFolder(): String? {
        val uri = folderUri() ?: return null
        if (resolver.persistedUriPermissions.none { it.uri == uri && it.isWritePermission }) return null
        return Saf.displayName(resolver, Saf.folderDocument(uri)) // null if the folder was deleted: choose again
    }

    /** Claims the engine for one task; false if something is already running. */
    private fun begin(text: String): Boolean {
        while (true) {
            val s = _state.value
            if (!s.engineReady || s.stage != null) return false
            if (_state.compareAndSet(s, s.copy(stage = text, error = null, notice = null))) return true
        }
    }

    private fun submit(text: String, failure: String, block: () -> Unit) {
        if (!begin(text)) return
        engineThread.execute {
            try {
                block()
                _state.update { it.copy(stage = null) }
            } catch (t: Throwable) {
                val e = describe(failure, t)
                _state.update { it.copy(stage = null, error = e) }
            }
        }
    }

    fun dismissError() = _state.update { it.copy(error = null) }
    fun dismissNotice() = _state.update { it.copy(notice = null) }

    fun chooseFolder(uri: Uri) = submit("Opening the folder", "That folder could not be used.") {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(uri, flags)
        val old = folderUri()
        if (old != null && old != uri) {
            try { resolver.releasePersistableUriPermission(old, flags) } catch (_: SecurityException) { }
        }
        prefs.edit().putString("folder", uri.toString()).apply()
        val name = Saf.displayName(resolver, Saf.folderDocument(uri)) ?: "Chosen folder"
        _state.update { it.copy(folderName = name) }
    }

    fun chooseRom(uri: Uri) = submit("Copying the ROM", "The ROM could not be loaded.") {
        val display = Saf.displayName(resolver, uri) ?: "rom.bin"
        val header = open(uri).use { Streams.head(it, 0x104) }
        // Checked before copying: 3DS files are up to 4 GB.
        if (Names.looksLike3DS(display, header)) {
            throw AppException("$display looks like a 3DS game. This version supports Game Boy, Game Boy Advance and DS " +
                "games. 3DS support comes later.")
        }
        closeLoaded()
        romFile = null
        _state.update { it.copy(rom = null, warnings = emptyList(), result = null) }
        romDir.listFiles()?.forEach { it.delete() }
        val size = try {
            resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        } catch (_: Exception) {
            -1L
        }
        val free = StatFs(romDir.path).availableBytes
        if (size > 0 && free < 4 * size) {
            throw AppException("Not enough free space: this ROM needs about ${mb(4 * size)} MB free, and the phone has ${mb(free)} MB.")
        }
        val file = File(romDir, Names.sanitise(display))
        try {
            open(uri).use { input -> file.outputStream().use { input.copyTo(it, 1 shl 20) } }
            stage("Reading the ROM")
            val rom = try {
                Engine.load(file)
            } catch (e: EngineException) {
                val key = e.kind.bundleKey ?: throw e
                throw AppException(Names.plain(Engine.bundle().getString(key)).replace("%s", display), e)
            }
            loaded = rom
            val i = rom.info()
            if (i.is3DS) throw AppException("3DS games are not supported in this version yet.")
            val mascot = try {
                rom.mascot()?.let { Bitmap.createBitmap(it.pixels, it.width, it.height, Bitmap.Config.ARGB_8888) }
            } catch (_: Exception) {
                null // decoration only
            }
            romFile = file
            _state.update { it.copy(rom = RomUi(display, i.name, i.code, i.generation, i.supportLevel, i.valid, mascot)) }
        } catch (t: Throwable) {
            closeLoaded()
            file.delete()
            throw t
        }
        refreshWarnings()
    }

    fun chooseSettings(uri: Uri) = submit("Reading the settings", "The settings file could not be loaded.") {
        val display = Saf.displayName(resolver, uri) ?: "settings.rnqs"
        val candidate = File(outDir, "candidate.rnqs")
        try {
            candidate.writeBytes(open(uri).use { Streams.head(it, RomJob.MAX_RNQS + 1) })
            RomJob.readSettings(candidate) // rejects bad files before replacing the current one
            candidate.copyTo(settingsFile, overwrite = true)
        } finally {
            candidate.delete()
        }
        _state.update { it.copy(settingsName = display, result = null) }
        refreshWarnings()
    }

    fun clearSettings() = submit("Clearing the settings", "The settings could not be cleared.") {
        settingsFile.delete()
        _state.update { it.copy(settingsName = null, warnings = emptyList(), result = null) }
    }

    private fun currentSettings(): File? = settingsFile.takeIf { _state.value.settingsName != null }

    private fun ensureLoaded(): LoadedRom = loaded ?: Engine.load(romFile!!).also { loaded = it }

    private fun refreshWarnings() {
        val settings = currentSettings()
        val w = if (romFile == null || settings == null) emptyList() else RomJob.prepare(settings, ensureLoaded()).warnings
        _state.update { it.copy(warnings = w) }
    }

    /** Called from the screen. The work runs inside a foreground service, so Android keeps it alive in the background. */
    fun startJob(context: Context, seed: Long?) {
        if (_state.value.rom == null || _state.value.folderName == null || !begin("Starting")) return
        _state.update { it.copy(result = null) }
        engineThread.execute { pendingSeed = seed }
        try {
            ContextCompat.startForegroundService(context, Intent(context, RandomizeService::class.java))
        } catch (e: Exception) {
            jobStartFailed(e)
        }
    }

    fun jobStartFailed(e: Exception) =
        _state.update { it.copy(stage = null, error = error("Android did not allow the job to start.", e)) }

    /** Called by the service once it is in the foreground. */
    fun runJob(onStage: (String) -> Unit, onDone: (Boolean) -> Unit) = engineThread.execute {
        var ok = false
        var usedSeed: Long? = null
        var settingsString: String? = null
        try {
            if (outOfMemory) throw AppException("Memory ran out earlier. Close and reopen the app, then try again.")
            val ui = _state.value.rom ?: throw AppException("Choose a ROM first.")
            stage("Reading the ROM")
            val rom = ensureLoaded()
            marker.writeText("")
            val prepared = RomJob.prepare(currentSettings(), rom)
            settingsString = prepared.settings.toString()
            val r = RomJob.run(rom, ui.fileName, prepared, pendingSeed, outDir, SafFolder(resolver, folderUri()!!),
                onStage = { stage(it); onStage(it) },
                onCreated = { marker.appendText(it.key + "\n") },
                onSeed = { usedSeed = it })
            marker.delete() // only now is the run complete
            ok = true
            val result = ResultUi(r.romName, r.logName, _state.value.folderName ?: "", r.seed,
                if (r.raceMode) "%08X".format(r.checkValue) else null, r.warnings)
            _state.update { it.copy(result = result) }
        } catch (t: Throwable) {
            marker.delete() // RomJob already removed its partial files
            val e = describe("Randomizing failed.", t, usedSeed, settingsString)
            _state.update { it.copy(error = e) }
        } finally {
            closeLoaded() // the engine changed its data: the next run starts from a fresh load
            outDir.listFiles()?.forEach { it.delete() }
            onDone(ok)
            _state.update { it.copy(stage = null) }
        }
    }

    private fun closeLoaded() {
        try { loaded?.close() } catch (_: Throwable) { }
        loaded = null
    }

    private fun open(uri: Uri) = resolver.openInputStream(uri) ?: throw IOException("The file could not be opened")

    private fun mb(bytes: Long) = bytes / (1024 * 1024)

    private fun describe(failure: String, t: Throwable, seed: Long? = null, settings: String? = null): ErrorUi = when {
        t is OutOfMemoryError || t.cause is OutOfMemoryError -> {
            outOfMemory = true
            error("The app ran out of memory and nothing was saved. Close and reopen the app, then try again.", t, seed, settings)
        }
        // The app closes its own ROM first, so this is the on-device test running in the same process.
        t is EngineException && t.kind == EngineException.Kind.BUSY ->
            error("The randomizer is in use, probably by a phone test. Wait for it to finish, then try again.", t, seed, settings)
        t is AppException && t.cause == null -> ErrorUi(t.message!!, null)
        t is AppException -> error(t.message!!, t, seed, settings)
        t is EngineException && t.kind == EngineException.Kind.RANDOMIZATION_FAILED ->
            error(Names.plain(Engine.bundle().getString(t.kind.bundleKey)).replace("%s", t.message ?: ""), t, seed, settings)
        else -> error(failure, t, seed, settings)
    }

    /** Error report: no ROM contents, no file paths (BUILD_SPEC 6.5). It leaves the phone only if the user shares it. */
    private fun error(message: String, t: Throwable, seed: Long? = null, settings: String? = null): ErrorUi {
        val version = try {
            app.packageManager.getPackageInfo(app.packageName, 0).versionName
        } catch (_: Exception) {
            "?"
        }
        return ErrorUi(message, "UPR ZX for Android (unofficial) $version\n" +
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" +
            "Generation: ${_state.value.rom?.generation ?: "-"}\nSeed: ${seed ?: "-"}\nSettings: ${settings ?: "-"}\n\n" +
            Names.scrubPaths(t.stackTraceToString()))
    }
}
