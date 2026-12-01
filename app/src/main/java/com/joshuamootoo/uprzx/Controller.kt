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
import androidx.core.content.FileProvider
import com.dabomstew.pkrandom.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import uprzx.core.Engine
import uprzx.core.EngineException
import uprzx.core.LoadedRom
import uprzx.core.options.OptionModel
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

class UprzxApp : Application() {
    /** Created on first use (by the screen or the service), not by the on-device tests, which drive the engine themselves. */
    val controller by lazy { Controller(this) }
}

data class RomUi(
    val fileName: String, val name: String, val code: String, val generation: Int, val support: String,
    val valid: Boolean, val mascot: Bitmap?, val is3DS: Boolean, val updateVersion: String?,
)

data class ResultUi(
    val romName: String, val logName: String?, val folder: String, val seed: Long, val checkValue: String?,
    val warnings: List<String>,
)

/** The Limit Pokemon dialog: which generations are ticked (see OptionModel.limitBits). */
data class LimitUi(val on: Boolean, val bits: Int, val generation: Int, val needsEarly: Boolean)

data class ErrorUi(val message: String, val report: String?)

data class UiState(
    val engineReady: Boolean = false,
    /** Non-null while the engine thread is working: what it is doing (no invented percentages). */
    val stage: String? = "Starting",
    val rom: RomUi? = null,
    /** The settings file loaded last, and whether options were changed since. */
    val settingsName: String? = null,
    val optionsChanged: Boolean = false,
    /** Settings saved in the app for the open game. */
    val saved: List<String> = emptyList(),
    /** A file ready for Android's share sheet; the screen opens it and calls shareOpened. */
    val share: Uri? = null,
    val options: List<OptionModel.Section> = emptyList(),
    val limit: LimitUi? = null,
    val folderName: String? = null,
    val warnings: List<String> = emptyList(),
    val result: ResultUi? = null,
    val error: ErrorUi? = null,
    val notice: String? = null,
    /** AppTheme name, or null to match the game. */
    val theme: String? = null,
    val brightness: Brightness = Brightness.AUTO,
    /** 3DS only. */
    val outputKind: OutputKind = OutputKind.FILE,
)

class Controller(private val app: Application) {
    private val engineThread = Executors.newSingleThreadExecutor { r -> Thread(null, r, "uprzx-engine", 16L shl 20) }
    private val prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(UiState(theme = prefs.getString("theme", null),
        brightness = Brightness.entries.firstOrNull { it.name == prefs.getString("brightness", null) } ?: Brightness.AUTO,
        outputKind = OutputKind.entries.firstOrNull { it.name == prefs.getString("outputKind", null) } ?: OutputKind.FILE))
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val workDir = File(app.noBackupFilesDir, "work")
    private val romDir = File(workDir, "rom")
    private val outDir = File(workDir, "out")
    private val settingsFile = File(workDir, "settings.rnqs")
    private val store = SettingsStore(File(app.filesDir, "settings"))
    /** Game updates, one per game code, kept until unloaded (desktop remembers their paths instead). */
    private val updateDir = File(app.noBackupFilesDir, "updates")
    private val marker = File(app.noBackupFilesDir, "job.running")
    private val resolver get() = app.contentResolver

    // Engine thread only:
    private var romFile: File? = null
    private var loaded: LoadedRom? = null
    private var model: OptionModel? = null
    /** The settings on screen came from this game's saved list, so they are not carried over to another ROM. */
    private var fromList = false
    private var importPending = false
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
    /** Appearance only, so it is allowed while a job runs. */
    fun setTheme(theme: AppTheme?) {
        prefs.edit().putString("theme", theme?.name).apply()
        _state.update { it.copy(theme = theme?.name) }
    }

    fun setBrightness(b: Brightness) {
        prefs.edit().putString("brightness", b.name).apply()
        _state.update { it.copy(brightness = b) }
    }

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
        val ctr = Names.looksLike3DS(display, header)
        closeLoaded()
        romFile = null
        _state.update { it.copy(rom = null, warnings = emptyList(), result = null, options = emptyList(), limit = null) }
        model = null
        if (fromList) {
            settingsFile.delete()
            fromList = false
            _state.update { it.copy(settingsName = null) }
        }
        _state.update { it.copy(saved = emptyList()) }
        romDir.listFiles()?.forEach { it.delete() }
        val size = try {
            resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        } catch (_: Exception) {
            -1L
        }
        val free = StatFs(romDir.path).availableBytes
        val need = if (ctr) Names.freeSpaceToOpen3DS(size) else Names.freeSpaceNeeded(size)
        if (size > 0 && free < need) {
            throw AppException("Not enough free space: this ROM needs about ${mb(need)} MB free, and the phone has ${mb(free)} MB.")
        }
        val file = File(romDir, Names.sanitise(display))
        try {
            open(uri).use { input -> file.outputStream().use { Streams.copyHashing(input, it) } }
            stage("Reading the ROM")
            var rom = try {
                Engine.load(file)
            } catch (e: EngineException) {
                val key = e.kind.bundleKey ?: throw e
                throw AppException(Names.plain(Engine.bundle().getString(key)).replace("%s", display), e)
            }
            loaded = rom
            if (updateFile(rom.info().code).isFile) {
                stage("Applying the game update")
                try {
                    rom.applyGameUpdate(updateFile(rom.info().code))
                } catch (e: EngineException) { // the stored copy is damaged: carry on without it
                    if (e.kind == EngineException.Kind.OUT_OF_MEMORY) throw e
                    updateFile(rom.info().code).delete()
                    closeLoaded()
                    rom = Engine.load(file)
                    loaded = rom
                    _state.update { it.copy(notice = "The saved game update could not be loaded and was removed. Load it again.") }
                }
            }
            val i = rom.info()
            val mascot = try {
                rom.mascot()?.let { Bitmap.createBitmap(it.pixels, it.width, it.height, Bitmap.Config.ARGB_8888) }
            } catch (_: Exception) {
                null // decoration only
            }
            model = OptionModel(rom.handler())
            romFile = file
            publish(changed = false)
            _state.update { it.copy(rom = RomUi(display, i.name, i.code, i.generation, i.supportLevel, i.valid, mascot, i.is3DS, i.gameUpdateVersion)) }
        } catch (t: Throwable) {
            closeLoaded()
            model = null
            file.delete()
            throw t
        }
        refreshSaved()
        // A settings file chosen before this ROM is applied to it.
        if (_state.value.settingsName != null) applySettings()
    }

    private fun updateFile(code: String) = File(updateDir, "update_" + code.replace(Regex("[^A-Za-z0-9-]"), "_") + ".cia")

    /** Copies a game update into the app, checks that it fits the open game, and applies it. */
    fun chooseUpdate(uri: Uri) = submit("Copying the game update", "The game update could not be loaded.") {
        val rom = _state.value.rom ?: throw AppException("Choose a ROM first.")
        val display = Saf.displayName(resolver, uri) ?: "update.cia"
        val target = updateFile(rom.code)
        updateDir.mkdirs()
        // Same name in another folder, so the engine's temporary folder never collides with the ROM's.
        val candidate = File(outDir, target.name)
        try {
            val size = try {
                resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
            } catch (_: Exception) {
                -1L
            }
            val free = StatFs(outDir.path).availableBytes
            if (size > free) throw AppException("Not enough free space: this update needs ${mb(size)} MB, and the phone has ${mb(free)} MB.")
            open(uri).use { input -> candidate.outputStream().use { Streams.copyHashing(input, it) } }
            stage("Applying the game update")
            closeLoaded()
            val test = Engine.load(romFile!!)
            loaded = test
            try {
                test.applyGameUpdate(candidate)
            } catch (e: EngineException) {
                val key = e.kind.bundleKey ?: throw e
                // Two names in this text: the file, then the game.
                throw AppException(Names.plain(Engine.bundle().getString(key)).replaceFirst("%s", display).replaceFirst("%s", rom.name), e)
            }
            closeLoaded() // it was reading the candidate
            target.delete()
            if (!candidate.renameTo(target)) throw IOException("could not keep the update")
        } catch (t: Throwable) {
            closeLoaded()
            candidate.delete()
            throw t
        } finally {
            reloadAfterUpdate()
        }
    }

    fun removeUpdate() = submit("Unloading the game update", "The game update could not be unloaded.") {
        val rom = _state.value.rom ?: throw AppException("Choose a ROM first.")
        closeLoaded()
        updateFile(rom.code).delete()
        reloadAfterUpdate()
    }

    /** The ROM with or without its update is a new load; the options carry over to it. */
    private fun reloadAfterUpdate() {
        closeLoaded()
        val rom = ensureLoaded()
        val changed = _state.value.optionsChanged
        currentModel(rom)
        publish(changed)
        val i = rom.info()
        _state.update { it.copy(result = null, rom = it.rom?.copy(valid = i.valid, updateVersion = i.gameUpdateVersion)) }
    }

    fun setOutputKind(kind: OutputKind) {
        prefs.edit().putString("outputKind", kind.name).apply()
        _state.update { it.copy(outputKind = kind) }
    }

    /** What the open game will be saved as: the choice only exists for 3DS, and an update rules out the game file. */
    fun effectiveKind(s: UiState): OutputKind = when {
        s.rom?.is3DS != true -> OutputKind.FILE
        s.rom.updateVersion != null && s.outputKind == OutputKind.FILE -> OutputKind.FOLDER
        else -> s.outputKind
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
        _state.update { it.copy(settingsName = display, result = null, warnings = emptyList()) }
        fromList = false
        importPending = true
        if (romFile != null) applySettings()
    }

    /** Back to nothing randomized, as right after opening the ROM. */
    fun resetOptions() = submit("Resetting the options", "The options could not be reset.") {
        fromList = false
        importPending = false
        settingsFile.delete()
        model?.reset()
        publish(changed = false)
        _state.update { it.copy(settingsName = null, warnings = emptyList(), result = null) }
    }

    private fun applySettings() {
        val rom = ensureLoaded()
        val settings = RomJob.readSettings(settingsFile)
        val warnings = RomJob.tweak(settings, rom)
        try {
            currentModel(rom).load(settings)
        } catch (e: RuntimeException) {
            settingsFile.delete()
            importPending = false
            fromList = false
            _state.update { it.copy(settingsName = null) }
            publish(changed = false)
            throw AppException("This settings file does not fit this game, so it was not loaded.", e)
        }
        publish(changed = false)
        _state.update { it.copy(warnings = warnings) }
        if (importPending) { // an imported file that fits this game joins its list
            importPending = false
            val name = store.add(game(), (_state.value.settingsName ?: "").removeSuffix(".rnqs"), settingsFile)
            fromList = true
            refreshSaved()
            _state.update { it.copy(settingsName = name) }
        }
    }

    /** The game a saved list belongs to: its name, so a list survives a different copy or revision of the same ROM. */
    private fun game(): String = _state.value.rom?.name ?: throw AppException("Choose a ROM first.")

    private fun refreshSaved() {
        val names = _state.value.rom?.let { store.list(it.name) } ?: emptyList()
        _state.update { it.copy(saved = names) }
    }

    fun loadSaved(name: String) = submit("Loading the settings", "The saved settings could not be loaded.") {
        val file = store.get(game(), name)
        RomJob.readSettings(file)
        file.copyTo(settingsFile, overwrite = true)
        importPending = false
        fromList = true
        _state.update { it.copy(settingsName = name, result = null, warnings = emptyList()) }
        applySettings()
    }

    fun saveToList(name: String) = submit("Saving the settings", "The settings could not be saved.") {
        val m = model ?: throw AppException("Choose a ROM first.")
        val temp = File(outDir, "save.rnqs")
        try {
            Engine.writeSettings(m.settings(), temp)
            RomJob.readSettings(temp)
            val saved = store.put(game(), name, temp)
            temp.copyTo(settingsFile, overwrite = true)
            fromList = true
            importPending = false
            refreshSaved()
            _state.update { it.copy(settingsName = saved, optionsChanged = false) }
        } finally {
            temp.delete()
        }
    }

    fun renameSaved(from: String, to: String) = submit("Renaming", "The saved settings could not be renamed.") {
        val name = store.rename(game(), from, to)
        refreshSaved()
        if (fromList && _state.value.settingsName == from) _state.update { it.copy(settingsName = name) }
    }

    /** Removes it from the list. Options already loaded from it stay on screen. */
    fun deleteSaved(name: String) = submit("Deleting", "The saved settings could not be deleted.") {
        store.delete(game(), name)
        refreshSaved()
        if (fromList && _state.value.settingsName == name) {
            settingsFile.delete()
            fromList = false
            _state.update { it.copy(settingsName = null, optionsChanged = true) }
        }
    }

    fun exportSaved(name: String, uri: Uri) = submit("Exporting", "The settings could not be exported.") {
        val doc = export(store.get(game(), name), uri)
        _state.update { it.copy(notice = "Exported $name to ${doc.name}.") }
    }

    /** Hands a copy to Android's share sheet (cache folder only, through FileProvider). */
    fun shareSaved(name: String) = submit("Preparing to share", "The settings could not be shared.") {
        val dir = File(app.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val copy = store.get(game(), name).copyTo(File(dir, SettingsStore.exportName(name)), overwrite = true)
        _state.update { it.copy(share = FileProvider.getUriForFile(app, app.packageName + ".share", copy)) }
    }

    fun shareOpened() = _state.update { it.copy(share = null) }

    private fun export(file: File, uri: Uri): SafDoc {
        val doc = SafDoc(resolver, uri, Saf.displayName(resolver, uri) ?: "settings.rnqs")
        try {
            val sha = file.inputStream().use { input -> doc.openOutput().use { Streams.copyHashing(input, it) } }
            if (doc.openInput().use { Streams.sha256(it) } != sha) throw IOException("the exported file is damaged")
        } catch (e: Exception) {
            try { doc.delete() } catch (_: Exception) { }
            throw e
        }
        return doc
    }

    private fun ensureLoaded(): LoadedRom = loaded ?: Engine.load(romFile!!).also {
        loaded = it
        val update = updateFile(it.info().code)
        if (update.isFile) it.applyGameUpdate(update)
    }

    /** After a run the ROM is loaded again, so the options move to the new handler (and the used one can be freed). */
    private fun currentModel(rom: LoadedRom): OptionModel {
        val m = model
        if (m != null && m.isFor(rom.handler())) return m
        val settings = m?.settings()?.toString()
        model = null
        return OptionModel(rom.handler()).also {
            if (settings != null) it.load(Settings.fromString(settings))
            model = it
        }
    }

    private fun publish(changed: Boolean) {
        val m = model
        _state.update {
            it.copy(options = m?.snapshot() ?: emptyList(), optionsChanged = changed,
                limit = m?.let { x -> LimitUi(x.limitOn(), x.limitBits(), x.generation(), x.limitNeedsEarlyGeneration()) })
        }
    }

    /** One change on the options screen. Quick, so it shows no progress; ignored while a task runs. */
    private fun edit(change: (OptionModel) -> Unit) {
        if (_state.value.stage != null) return
        engineThread.execute {
            val m = model ?: return@execute
            try {
                change(m)
                publish(changed = true)
            } catch (e: Exception) {
                val err = describe("That option could not be changed.", e)
                _state.update { it.copy(error = err) }
            }
        }
    }

    fun tapOption(id: String) = edit { it.tap(id) }
    fun setOption(id: String, value: Int) = edit { it.set(id, value) }
    fun setLimit(bits: Int) = edit { it.setLimit(bits) }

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
            val kind = effectiveKind(_state.value)
            if (ui.is3DS) {
                val free = StatFs(outDir.path).availableBytes
                val need = Names.freeSpaceToRun3DS(romFile!!.length(), kind)
                if (free < need) {
                    throw AppException("Not enough free space: saving this game as ${kind.label} needs about ${mb(need)} MB free, " +
                        "and the phone has ${mb(free)} MB.")
                }
            }
            stage("Reading the ROM")
            val rom = ensureLoaded()
            marker.writeText("")
            val prepared = PreparedSettings(currentModel(rom).settings(), _state.value.warnings)
            settingsString = prepared.settings.toString()
            val r = RomJob.run(rom, ui.fileName, prepared, pendingSeed, outDir, SafFolder(resolver, folderUri()!!),
                onStage = { stage(it); onStage(it) },
                onCreated = { marker.appendText(it.key + "\n") },
                onSeed = { usedSeed = it }, kind = kind)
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
            outDir.listFiles()?.forEach { it.deleteRecursively() }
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
        Names.isOutOfSpace(t) ->
            error("The phone ran out of storage space, so nothing was saved. Free some space and try again.", t, seed, settings)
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
