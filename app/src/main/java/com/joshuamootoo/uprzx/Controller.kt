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
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.dabomstew.pkrandom.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import uprzx.core.CustomNames
import uprzx.core.Engine
import uprzx.core.EngineException
import uprzx.core.HackTransplant
import uprzx.core.LoadedRom
import uprzx.core.Presets
import uprzx.core.options.OptionModel
import uprzx.core.patch.PatchException
import uprzx.core.patch.PatchFormat
import uprzx.core.patch.RomPatcher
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
    /** Patches applied to this copy of the ROM, in order (1.2.0). */
    val patches: List<String> = emptyList(),
    /** False for a patched game the engine cannot read and no hack method covers: it can only be saved patched. */
    val randomizable: Boolean = true,
    /**
     * A patched game the engine cannot read, randomized by its hack's method (Renegade Platinum): the options apply to
     * the original game, and these parts are copied into the patched one. Null otherwise.
     */
    val hack: HackUi? = null,
)

/** A recognised hack: what can be randomized in it ([parts]) and what stays as the hack has it ([notCarried]). */
data class HackUi(val name: String, val parts: List<String>, val notCarried: List<String>)

data class ResultUi(
    val romName: String, val logName: String?, val folder: String, val seed: Long, val checkValue: String?,
    val warnings: List<String>,
    /** "322..." as desktop shows it, and a .rndp file; null after a premade seed, where desktop offers neither. */
    val settingsString: String?, val preset: ByteArray?,
    /** Batch: how many games were made, of how many. */
    val made: Int = 1, val wanted: Int = 1,
    /** The saved game, for sharing; null for a LayeredFS folder and after a batch. */
    val file: Uri? = null,
    /** The kind of game Pokemulator plays: not 3DS. */
    val playable: Boolean = false,
)

/** Joshua's emulator. */
const val POKEMULATOR = "com.joshuamootoo.pokemulator"

/** A premade seed that is waiting for its game, or ready. */
data class PresetUi(val seed: Long, val romName: String, val warning: String?, val ready: Boolean)

/** What is being typed in the custom names editor. Screen-side state, kept here so rotating does not lose it. */
class NamesDraft {
    val texts = List(CustomNames.TITLE_KEYS.size) { mutableStateOf("") }
    var changed by mutableStateOf(false)
    var loaded by mutableStateOf(false)
}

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
    /** Patches kept in the app, for every game (1.2.0), and their groups (1.3.0). */
    val patchList: List<PatchStore.Entry> = emptyList(),
    val patchGroups: List<String> = emptyList(),
    /** Patches from 1.2.0 not linked to a game yet (1.3.0). */
    val unsortedPatches: List<String> = emptyList(),
    /** The patches folder (1.5.0), null while patches are kept in the app; [patchesFolderLost]: one was chosen but cannot be read. */
    val patchesFolderName: String? = null,
    val patchesFolderLost: Boolean = false,
    /** The open game's own folder in it. */
    val gameFolderName: String = "",
    /**
     * The patches ticked on the Patches page, in order (1.4.0). The same as the open game's, except between ticking and
     * leaving the page, when they are used.
     */
    val ticked: List<String> = emptyList(),
    /** A file ready for Android's share sheet; the screen opens it and calls shareOpened. */
    val share: Uri? = null,
    /** The same for a game to open in Pokemulator. */
    val play: Uri? = null,
    val pokemulatorInstalled: Boolean = false,
    val options: List<OptionModel.Section> = emptyList(),
    val limit: LimitUi? = null,
    val folderName: String? = null,
    /** The ROMs folder (1.1.0), read only, and the games in it. */
    val romsFolderName: String? = null,
    val library: List<LibraryGame> = emptyList(),
    val libraryScanning: Boolean = false,
    /** False until the first start's folder question has been answered or skipped. */
    val welcomed: Boolean = true,
    val warnings: List<String> = emptyList(),
    val result: ResultUi? = null,
    val error: ErrorUi? = null,
    val notice: String? = null,
    /** AppTheme name, or null to match the game. */
    val theme: String? = null,
    val brightness: Brightness = Brightness.AUTO,
    /** MenuStyle name, or null to match the game (1.4.0). */
    val menuStyle: String? = null,
    /** 3DS only. */
    val outputKind: OutputKind = OutputKind.FILE,
    val batch: BatchSettings = BatchSettings(),
    /** Desktop "Unload Game After Randomizing". */
    val unload: Boolean = false,
    /** Save the log next to the game. A batch has its own switch, as on desktop. */
    val saveLog: Boolean = true,
    val preset: PresetUi? = null,
    /** A batch is running and can be stopped between two games. */
    val canStop: Boolean = false, val stopping: Boolean = false,
)

/** The folders the app can make for you (1.5.0, Joshua): Documents/UPRZX with one for each use. Each can be changed. */
const val DEFAULT_HOME = "UPRZX"
enum class DefaultFolder(val folder: String) {
    ROMS("Roms"), OUTPUT("Output"), PATCHES("Patches");
    val shown get() = "$DEFAULT_HOME/$folder"
}

private const val SEPARATE_FOLDERS = "The ROMs folder and the patches folder must be different folders, because the app never changes " +
    "anything in your ROMs folder. You can make a new folder for patches in Android's folder picker."

/** Load failures of a patched game that leave it open for saving (the hack changed what the engine reads). */
private val UNREADABLE = setOf(EngineException.Kind.LOAD_FAILED, EngineException.Kind.UNSUPPORTED, EngineException.Kind.UNREADABLE,
    EngineException.Kind.TOO_SHORT)

class Controller(private val app: Application) {
    private val engineThread = Executors.newSingleThreadExecutor { r -> Thread(null, r, "uprzx-engine", 16L shl 20) }
    private val prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(UiState(theme = prefs.getString("theme", null), menuStyle = prefs.getString("menuStyle", null),
        brightness = Brightness.entries.firstOrNull { it.name == prefs.getString("brightness", null) } ?: Brightness.AUTO,
        outputKind = OutputKind.entries.firstOrNull { it.name == prefs.getString("outputKind", null) } ?: OutputKind.FILE,
        saveLog = prefs.getBoolean("saveLog", true), welcomed = prefs.getBoolean("welcomed", false), unload = prefs.getBoolean("unload", false), batch = BatchSettings().let { d -> BatchSettings(
            prefs.getBoolean("batch.enabled", d.enabled), prefs.getBoolean("batch.logs", d.logs), prefs.getBoolean("batch.advance", d.advance),
            prefs.getInt("batch.count", d.count), prefs.getInt("batch.start", d.start), prefs.getString("batch.prefix", d.prefix)!!) }))
    val names = NamesDraft()
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val workDir = File(app.noBackupFilesDir, "work")
    private val romDir = File(workDir, "rom")
    private val outDir = File(workDir, "out")
    private val settingsFile = File(workDir, "settings.rnqs")
    private val store = SettingsStore(File(app.filesDir, "settings"))
    /** Patches, one folder per game like saved settings (1.3.0, Joshua). */
    private val patchRoot = File(app.filesDir, "patches")
    /** The open game's patches; before a game is open, an empty list (workDir is cleared at start). */
    private var patchStore: PatchLibrary = PatchStore(File(workDir, "no-game"))
    /** The open game before patching, whose patch list is shown. */
    private var currentGame: String? = null
    /** Game updates, one per game code, kept until unloaded (desktop remembers their paths instead). */
    private val updateDir = File(app.noBackupFilesDir, "updates")
    private val marker = File(app.noBackupFilesDir, "job.running")
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val resolver get() = app.contentResolver

    // Engine thread only:
    private var romFile: File? = null
    /** Where the open ROM came from: patching starts again from it, as the copy in the app may be patched. */
    private var romUri: Uri? = null
    /** A hack the engine cannot read (1.2.0): the patched game, its method, and the original game's files for it. */
    private var hackTarget: File? = null
    private var hackProfile: HackTransplant.Profile? = null
    private var hackBase: Map<String, ByteArray>? = null
    /** The options from before a patched game that cannot be randomized was opened: it has none, but they come back without it. */
    private var keptSettings: String? = null
    private var loaded: LoadedRom? = null
    private var model: OptionModel? = null
    /** The settings on screen came from this game's saved list, so they are not carried over to another ROM. */
    private var fromList = false
    private var importPending = false
    private var pendingSeed: Long? = null
    private var outOfMemory = false
    private var preset: Presets.Preset? = null
    @Volatile private var stopRequested = false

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
                _state.update { it.copy(engineReady = true, stage = null, folderName = folder, notice = notice, romsFolderName = restoreRomsFolder()) }
                restorePatchesFolder()
                scanLibrary()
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

    private fun romsUri(): Uri? = prefs.getString("romsFolder", null)?.let { Uri.parse(it) }

    private fun restoreRomsFolder(): String? {
        val uri = romsUri() ?: return null
        if (!held(uri, write = false)) return null
        return Saf.folderName(resolver, uri)
    }

    private fun held(folder: Uri, write: Boolean) = Saf.grant(folder).let { g ->
        resolver.persistedUriPermissions.any { it.uri == g && if (write) it.isWritePermission else it.isReadPermission }
    }

    /** Listing a folder and reading the start of each file, on its own thread so the randomizer is never kept waiting. */
    private val libraryThread = Executors.newSingleThreadExecutor { r -> Thread(null, r, "uprzx-library") }
    private val libraryCache = File(app.noBackupFilesDir, "library.tsv")

    fun scanLibrary() {
        if (_state.value.romsFolderName == null) {
            _state.update { it.copy(library = emptyList()) }
            return
        }
        val uri = romsUri() ?: return
        _state.update { it.copy(libraryScanning = true) }
        libraryThread.execute {
            val games = try {
                GameLibrary.scan(resolver, uri, libraryCache) { store.list(it) }
            } catch (_: Exception) {
                null // the folder went away: the list says so
            }
            try { games?.let(::makeGameFolders) } catch (_: Exception) { } // made when the game is opened instead
            _state.update { it.copy(library = games ?: emptyList(), libraryScanning = false,
                romsFolderName = if (games == null) null else it.romsFolderName) }
        }
    }

    /** The saved settings counts change without a new scan. */
    private fun refreshLibraryCounts() = _state.update { s ->
        s.copy(library = s.library.map { g -> g.copy(saved = g.game?.let { store.list(it.name) } ?: emptyList()) })
    }

    fun chooseRomsFolder(uri: Uri) = submit("Opening the folder", "That folder could not be used.") {
        if (Saf.same(uri, patchesUri())) throw AppException(SEPARATE_FOLDERS)
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        useRomsFolder(uri)
    }

    private fun useRomsFolder(uri: Uri) {
        if (Saf.same(uri, patchesUri())) throw AppException(SEPARATE_FOLDERS)
        val old = romsUri()
        prefs.edit().putString("romsFolder", uri.toString()).apply()
        release(old)
        _state.update { it.copy(romsFolderName = Saf.folderName(resolver, uri) ?: "Chosen folder") }
        libraryCache.delete()
        scanLibrary()
    }

    fun forgetRomsFolder() {
        val old = romsUri()
        prefs.edit().remove("romsFolder").apply()
        release(old)
        libraryCache.delete()
        _state.update { it.copy(romsFolderName = null, library = emptyList()) }
    }

    /** Gives back the access to a folder no longer chosen, except what it is still needed for: one folder can have two uses. */
    private fun release(old: Uri?) {
        val grant = Saf.grant(old ?: return)
        fun uses(folder: Uri?) = folder != null && Saf.grant(folder) == grant
        if (uses(folderUri()) || uses(patchesUri())) return
        val held = resolver.persistedUriPermissions.firstOrNull { it.uri == grant } ?: return
        val flags = (if (held.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0) or
            (if (held.isReadPermission && !uses(romsUri())) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0)
        if (flags != 0) try { resolver.releasePersistableUriPermission(grant, flags) } catch (_: SecurityException) { }
    }

    // --- Documents/UPRZX (1.5.0, Joshua): the app makes the folders, and Android asks the user to allow it once. ---

    /** The UPRZX folder, if the app may still write in it. */
    private fun homeUri(): Uri? = prefs.getString("home", null)?.let { Uri.parse(it) }
        ?.takeIf { held(it, write = true) && Saf.displayName(resolver, Saf.folderDocument(it)) != null }

    fun hasHome(): Boolean = homeUri() != null

    /**
     * Where Android's folder picker should open: in Documents/UPRZX, made here, so the user only has to allow it. Android 11
     * and later let an app make a folder in Documents, but not read what others put in it. Before that it opens at Documents,
     * and the folder is made after the user's OK.
     */
    fun homeHint(): Uri {
        val documents = android.os.Environment.DIRECTORY_DOCUMENTS
        @Suppress("DEPRECATION")
        val home = File(android.os.Environment.getExternalStoragePublicDirectory(documents), DEFAULT_HOME)
        val made = try { home.mkdirs() || home.isDirectory } catch (_: SecurityException) { false }
        return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents",
            "primary:$documents" + if (made) "/$DEFAULT_HOME" else "")
    }

    /**
     * Makes and uses the default folders in [which]. [picked]: what the user allowed just now, UPRZX itself or the folder to
     * make it in; null when UPRZX is in use already. Nothing is moved out of folders used before, except patches in the app.
     */
    fun useDefaults(picked: Uri?, which: Set<DefaultFolder>) = submit("Setting up your folders", "The folders could not be set up.") {
        if (picked != null) resolver.takePersistableUriPermission(picked,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val made = try {
            val start = picked ?: homeUri() ?: throw AppException("The $DEFAULT_HOME folder cannot be found. Try again to make a new one.")
            val top = SafNode.root(resolver, start)
            fun folder(parent: PatchNode, name: String) =
                (parent.children().firstOrNull { it.isDir && it.name.equals(name, true) } ?: parent.createDir(name)) as SafNode
            val home = if (Saf.displayName(resolver, Saf.folderDocument(start)).equals(DEFAULT_HOME, true)) top else folder(top, DEFAULT_HOME)
            prefs.edit().putString("home", home.uri.toString()).apply()
            which.associateWith { folder(home, it.folder).uri }
        } catch (t: Throwable) {
            release(picked) // unless it was in use already
            throw t
        }
        made[DefaultFolder.OUTPUT]?.let(::useOutputFolder)
        val patches = made[DefaultFolder.PATCHES]?.let(::usePatchesFolder)
        made[DefaultFolder.ROMS]?.let(::useRomsFolder) // last: the scan makes a patches folder for each game
        _state.update { it.copy(notice = listOfNotNull(
            if (DefaultFolder.ROMS in which) "Put your games in ${DefaultFolder.ROMS.shown}." else null,
            if (DefaultFolder.OUTPUT in which) "Randomized games are saved in ${DefaultFolder.OUTPUT.shown}." else null,
            patches).joinToString(" ")) }
    }

    // --- The patches folder (1.5.0, Joshua): a folder per game, whose folders are the patch groups. ---

    private fun patchesUri(): Uri? = prefs.getString("patchesFolder", null)?.let { Uri.parse(it) }

    private fun restorePatchesFolder() {
        val uri = patchesUri() ?: return
        val name = if (held(uri, write = true)) Saf.folderName(resolver, uri) else null
        _state.update { it.copy(patchesFolderName = name, patchesFolderLost = name == null) }
    }

    private fun patchesRoot(): PatchNode? =
        if (_state.value.patchesFolderName == null) null else patchesUri()?.let { SafNode.root(resolver, it) }

    private fun folderPatches(root: PatchNode, game: String) =
        FolderPatches(root, game, workDir, File(app.filesDir, "patch-order/" + Uri.encode(FolderPatches.folderName(game)) + ".txt"))

    /** Where this game's patches are. A patches folder that cannot be read does not keep the game from opening. */
    private fun patchesOf(game: String): PatchLibrary {
        val root = patchesRoot() ?: return PatchStore.forGame(patchRoot, game)
        val patches = folderPatches(root, game)
        try {
            patches.read()
        } catch (_: IOException) {
            _state.update { it.copy(patchesFolderName = null, patchesFolderLost = true) }
            return PatchStore.forGame(patchRoot, game)
        }
        try {
            FolderPatches.moveIn(patchRoot) { folderPatches(root, it) }
        } catch (_: IOException) { // tried again the next time
            _state.update { it.copy(notice = "Some patches could not be moved to ${it.patchesFolderName} yet. They are still kept in the app.") }
        }
        return patches
    }

    /** An empty folder for each game in the ROMs folder. */
    private fun makeGameFolders(games: List<LibraryGame>) {
        val root = patchesRoot() ?: return
        FolderPatches.gameFolders(root, games.mapNotNull { it.game?.name })
    }

    fun choosePatchesFolder(uri: Uri) = submit("Preparing the patches folder", "That folder could not be used.") {
        if (Saf.same(uri, romsUri())) throw AppException(SEPARATE_FOLDERS)
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val text = usePatchesFolder(uri)
        _state.update { it.copy(notice = text) }
    }

    /** Returns what to tell the user. */
    private fun usePatchesFolder(uri: Uri): String {
        if (Saf.same(uri, romsUri())) throw AppException(SEPARATE_FOLDERS)
        val root = SafNode.root(resolver, uri)
        val games = _state.value.library.mapNotNull { it.game?.name }.distinct()
        try {
            FolderPatches.gameFolders(root, games)
        } catch (t: Throwable) {
            release(uri) // unless it was in use already
            throw t
        }
        val old = patchesUri()
        prefs.edit().putString("patchesFolder", uri.toString()).apply()
        release(old)
        val name = Saf.folderName(resolver, uri) ?: "Chosen folder"
        // In use from here on, so patches moved before a failure are still seen.
        _state.update { it.copy(patchesFolderName = name, patchesFolderLost = false) }
        val moved = try {
            PatchStore.migrate(patchRoot, null)
            FolderPatches.moveIn(patchRoot) { folderPatches(root, it) }
        } finally {
            reopenPatches()
        }
        return listOfNotNull("Your patches folder is $name.",
            if (games.isEmpty()) "Each of your games gets a folder there." else "It has a folder for each of your games.",
            when (moved) { 0 -> null; 1 -> "The patch from the app was moved there."; else -> "The $moved patches from the app were moved there." })
            .joinToString(" ")
    }

    /** The folder and everything in it stay as they are; the app keeps patches itself again. */
    fun forgetPatchesFolder() = submit("Closing the patches folder", "The patches folder could not be closed.") {
        val old = patchesUri()
        prefs.edit().remove("patchesFolder").apply()
        release(old)
        _state.update { it.copy(patchesFolderName = null, patchesFolderLost = false) }
        reopenPatches()
    }

    /** The open game's patches, after the place they are kept in changed. */
    private fun reopenPatches() {
        if (_state.value.rom == null) return
        patchStore = patchesOf(currentGame ?: return)
        refreshPatches()
    }

    /**
     * Back in the app: files may have been added, moved or removed in a file explorer. The games list looks again too:
     * names are remembered, so that is quick.
     */
    fun returned() {
        val installed = try { app.packageManager.getPackageInfo(POKEMULATOR, 0); true } catch (_: PackageManager.NameNotFoundException) { false }
        _state.update { it.copy(pokemulatorInstalled = installed) }
        rescanPatches()
        val s = _state.value
        if (s.rom == null && s.romsFolderName != null && !s.libraryScanning) scanLibrary()
    }

    /**
     * Reads the patches folder again. Without a progress line, so that a file picked just
     * now, which arrives at the same moment as the return to the app, is not turned away as "busy".
     */
    fun rescanPatches() {
        if (_state.value.rom == null) return
        engineThread.execute {
            if (patchesUri() == null) return@execute
            try {
                if (_state.value.patchesFolderName == null) restorePatchesFolder() // it may be back, such as an SD card
                reopenPatches()
            } catch (_: Exception) {
                // the list stays as it was
            }
        }
    }

    /** A game from the list, with one of its saved settings if [saved] is given. */
    fun openFromLibrary(game: LibraryGame, saved: String?) = submit("Copying the ROM", "The ROM could not be loaded.") {
        openRom(game.uri)
        if (saved != null) applySaved(saved)
    }

    /** Back to the games list. The options go with the game, as when the game is closed after saving. */
    fun closeRom() = submit("Closing the game", "The game could not be closed.") {
        _state.update { it.copy(result = null) } // first, so the games list does not open with the Saved box above it
        scanLibrary() // games may have been copied in while this one was open
        closeLoaded()
        unload()
    }

    private fun restoreFolder(): String? {
        val uri = folderUri() ?: return null
        if (!held(uri, write = true)) return null
        return Saf.folderName(resolver, uri) // null if the folder was deleted: choose again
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

    fun setMenuStyle(m: MenuStyle?) {
        prefs.edit().putString("menuStyle", m?.name).apply()
        _state.update { it.copy(menuStyle = m?.name) }
    }

    fun setBrightness(b: Brightness) {
        prefs.edit().putString("brightness", b.name).apply()
        _state.update { it.copy(brightness = b) }
    }

    fun welcomeDone() {
        prefs.edit().putBoolean("welcomed", true).apply()
        _state.update { it.copy(welcomed = true) }
    }

    fun setSaveLog(on: Boolean) {
        prefs.edit().putBoolean("saveLog", on).apply()
        _state.update { it.copy(saveLog = on) }
    }

    fun setUnload(on: Boolean) {
        prefs.edit().putBoolean("unload", on).apply()
        _state.update { it.copy(unload = on) }
    }

    fun setBatch(b: BatchSettings) {
        prefs.edit().putBoolean("batch.enabled", b.enabled).putBoolean("batch.logs", b.logs).putBoolean("batch.advance", b.advance)
            .putInt("batch.count", b.count).putInt("batch.start", b.start).putString("batch.prefix", b.prefix).apply()
        _state.update { it.copy(batch = b) }
    }

    /** A batch stops after the game being made. */
    fun stopBatch() {
        stopRequested = true
        _state.update { it.copy(stopping = true) }
    }

    val version: String get() = try {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }

    private fun showNames() {
        val texts = CustomNames.texts()
        main.post {
            texts.forEachIndexed { i, t -> names.texts[i].value = t }
            names.changed = false
            names.loaded = true
        }
    }

    fun loadNames() = submit("Reading the names", "The custom names could not be read.") {
        try {
            showNames()
        } catch (e: Exception) {
            main.post { names.loaded = true } // the lists stay empty and can be filled again
            throw AppException("Your custom names file is for a different randomizer version or otherwise corrupt.", e)
        }
    }

    fun saveNames() {
        val texts = names.texts.map { it.value }
        submit("Saving the names", "The custom names could not be saved.") {
            CustomNames.save(texts)
            showNames()
            _state.update { it.copy(notice = "Custom names saved.") }
        }
    }

    fun importNames(uri: Uri) = submit("Reading the names", "The custom names file could not be read.") {
        val data = open(uri).use { Streams.head(it, CustomNames.MAX_BYTES + 1) }
        try {
            if (data.size > CustomNames.MAX_BYTES) throw IOException("too big")
            CustomNames.importFile(data)
        } catch (e: IOException) {
            if (Names.isOutOfSpace(e)) throw e
            throw AppException("This is not a valid custom names file. Your names were not changed.", e)
        }
        showNames()
        _state.update { it.copy(notice = "Custom names imported.") }
    }

    fun exportNames(uri: Uri) = submit("Exporting the names", "The custom names could not be exported.") {
        val temp = File(outDir, "customnames.rncn")
        try {
            temp.writeBytes(CustomNames.bytes())
            val doc = export(temp, uri)
            _state.update { it.copy(notice = "Exported the custom names to ${doc.name}.") }
        } finally {
            temp.delete()
        }
    }

    fun resetNames() = submit("Resetting the names", "The custom names could not be reset.") {
        CustomNames.reset()
        showNames()
    }

    /** "Load Settings String", desktop's other way to share settings. */
    fun loadSettingsString(text: String) = submit("Loading the settings", "The settings string could not be loaded.") {
        val rom = ensureLoaded()
        val l = try {
            Presets.settingsFromString(text)
        } catch (e: Presets.PresetException) {
            throw AppException(Names.plain(e.message!!), e.cause)
        }
        val warnings = listOfNotNull(l.warning?.let(Names::plain)) + RomJob.tweak(l.settings, rom)
        try {
            currentModel(rom).load(l.settings)
        } catch (e: RuntimeException) {
            publish(changed = false)
            throw AppException("This settings string does not fit this game, so it was not loaded.", e)
        }
        settingsFile.delete()
        importPending = false
        fromList = false
        publish(changed = true)
        _state.update { it.copy(settingsName = null, warnings = warnings, result = null) }
    }

    /** The options on screen as a string, for copying. */
    fun settingsString(ready: (String) -> Unit) = engineThread.execute {
        val text = try { model?.settings()?.let { Presets.shareable(it.toString()) } } catch (_: Exception) { null }
        if (text != null) main.post { ready(text) }
    }

    fun choosePreset(uri: Uri, done: () -> Unit) = submit("Reading the preset", "The preset file could not be read.") {
        val data = open(uri).use { Streams.head(it, CustomNames.MAX_BYTES + 70_000) }
        usePreset(done) { Presets.read(data) }
    }

    fun typedPreset(seed: String, config: String, done: () -> Unit) = submit("Reading the settings", "The settings could not be read.") {
        usePreset(done) { Presets.parse(seed, config) }
    }

    private fun usePreset(done: () -> Unit, read: () -> Presets.Preset) {
        val p = try {
            read()
        } catch (e: Presets.PresetException) {
            throw AppException(Names.plain(e.message!!), e.cause)
        }
        preset = p
        _state.update { it.copy(result = null, preset = PresetUi(p.seed, p.romName, p.warning?.let(Names::plain), false)) }
        main.post(done)
        if (romFile != null) applyPreset()
    }

    /** Desktop PresetLoadDialog: only the game the preset was made for may be used. */
    private fun applyPreset() {
        val p = preset ?: return
        val rom = ensureLoaded()
        if (rom.info().name != p.romName) {
            _state.update { it.copy(preset = it.preset?.copy(ready = false)) }
            return
        }
        val settings = p.settings()
        val warnings = RomJob.tweak(settings, rom)
        try {
            currentModel(rom).load(settings)
        } catch (e: RuntimeException) {
            preset = null
            publish(changed = false)
            _state.update { it.copy(preset = null) }
            throw AppException("These settings do not fit this game.", e)
        }
        settingsFile.delete()
        fromList = false
        importPending = false
        publish(changed = true)
        _state.update { it.copy(settingsName = null, warnings = warnings, preset = it.preset?.copy(ready = true)) }
    }

    /** The options stay on screen, as desktop keeps them. */
    fun cancelPreset() = submit("Cancelling", "The premade seed could not be cancelled.") {
        preset = null
        _state.update { it.copy(preset = null) }
    }

    fun sharePreset() {
        val r = _state.value.result ?: return
        val bytes = r.preset ?: return
        submit("Preparing to share", "The preset could not be shared.") {
            val dir = File(app.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
            val f = File(dir, SettingsStore.exportName(r.romName.substringBeforeLast('.')).removeSuffix(".rnqs") + ".rndp")
            f.writeBytes(bytes)
            _state.update { it.copy(share = FileProvider.getUriForFile(app, app.packageName + ".share", f)) }
        }
    }

    /** Hands over the saved file itself, so nothing is copied: a game can be several GB. */
    fun shareGame() = handOver("Preparing to share", "The game could not be shared.") { copy(share = it) }

    /** Pokemulator makes its own copy, so the file can be moved or deleted afterwards. */
    fun playGame() = handOver("Opening Pokemulator", "The game could not be opened.") { copy(play = it) }

    private fun handOver(stage: String, failure: String, change: UiState.(Uri) -> UiState) {
        val r = _state.value.result ?: return
        val file = r.file ?: return
        submit(stage, failure) {
            if (Saf.displayName(resolver, file) == null) throw AppException("${r.romName} is no longer in your output folder.")
            _state.update { it.change(file) }
        }
    }

    fun playOpened(worked: Boolean) = _state.update {
        it.copy(play = null, error = if (worked) it.error else ErrorUi("This version of Pokemulator cannot open games from other apps. Update it and try again.", null))
    }

    fun savePreset(uri: Uri) {
        val bytes = _state.value.result?.preset ?: return
        submit("Saving the preset", "The preset could not be saved.") {
            val temp = File(outDir, "preset.rndp")
            try {
                temp.writeBytes(bytes)
                val doc = export(temp, uri)
                _state.update { it.copy(notice = "Preset file saved to ${doc.name}.") }
            } finally {
                temp.delete()
            }
        }
    }

    fun dismissNotice() = _state.update { it.copy(notice = null) }

    fun chooseFolder(uri: Uri) = submit("Opening the folder", "That folder could not be used.") {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        resolver.takePersistableUriPermission(uri, flags)
        useOutputFolder(uri)
    }

    private fun useOutputFolder(uri: Uri) {
        val old = folderUri()
        prefs.edit().putString("folder", uri.toString()).apply()
        release(old)
        val name = Saf.folderName(resolver, uri) ?: "Chosen folder"
        _state.update { it.copy(folderName = name) }
        welcomeDone() // if the folder is deleted later, the main screen says so instead of the first start's page
    }

    fun chooseRom(uri: Uri) = submit("Copying the ROM", "The ROM could not be loaded.") { openRom(uri) }

    /** The options on screen, carried over when the same game is opened again with other patches. */
    private class Carry(val settings: String?, val settingsName: String?, val changed: Boolean, val fromList: Boolean,
                        val importPending: Boolean, val warnings: List<String>)

    private fun openRom(uri: Uri, patches: List<String> = emptyList(), carry: Carry? = null) {
        val original = Saf.displayName(resolver, uri) ?: "rom.bin"
        val header = open(uri).use { Streams.head(it, 0x104) }
        if (PatchFormat.detect(header) != null) {
            throw AppException("That is a patch file, not a game. Open the game first, then add the patch under Patches on the game's screen.")
        }
        val ctr = Names.looksLike3DS(original, header)
        val display = Names.patchedName(original, patches)
        closeLoaded()
        romFile = null
        romUri = null
        hackTarget = null
        hackProfile = null
        hackBase = null
        keptSettings = carry?.settings
        // With other patches it is still the same game, so it stays on screen meanwhile.
        _state.update { if (carry != null) it.copy(result = null)
            else it.copy(rom = null, warnings = emptyList(), result = null, options = emptyList(), limit = null) }
        model = null
        if (carry != null) {
            fromList = carry.fromList
            importPending = carry.importPending
        } else if (fromList) {
            settingsFile.delete()
            fromList = false
            _state.update { it.copy(settingsName = null) }
        }
        if (carry == null) _state.update { it.copy(saved = emptyList()) }
        romDir.listFiles()?.forEach { it.delete() }
        val size = try {
            resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
        } catch (_: Exception) {
            -1L
        }
        val free = StatFs(romDir.path).availableBytes
        // A patch writes a second copy before the first is deleted.
        val need = (if (ctr) Names.freeSpaceToOpen3DS(size) else Names.freeSpaceNeeded(size)) + if (patches.isEmpty()) 0 else size
        if (size > 0 && free < need) {
            throw AppException("Not enough free space: this ROM needs about ${mb(need)} MB free, and the phone has ${mb(free)} MB.")
        }
        var file = File(romDir, Names.sanitise(original))
        try {
            open(uri).use { input -> file.outputStream().use { Streams.copyHashing(input, it) } }
            // The game as it was before patching picks its patch list, as saved settings are per game.
            val base = identify(file)?.name ?: original.substringBeforeLast('.')
            PatchStore.migrate(patchRoot, null)
            patchStore = patchesOf(base)
            currentGame = base
            _state.update { it.copy(gameFolderName = FolderPatches.folderName(base)) }
            var hack: HackUi? = null
            var readPatched: LoadedRom? = null
            if (patches.isNotEmpty()) {
                val patched = applyPatches(file, patches) // the original copy is kept for a hack method
                stage("Reading the ROM")
                readPatched = try {
                    Engine.load(patched)
                } catch (e: EngineException) {
                    if (e.kind !in UNREADABLE) { patched.delete(); throw e }
                    null
                }
                if (readPatched != null) {
                    file.delete()
                    file = patched
                } else {
                    stage("Checking what can be randomized")
                    val profile = HackTransplant.recognise(file, patched)
                    if (profile == null) {
                        file.delete()
                        keepUnreadable(patched, uri, display, original, patches, ctr)
                        return
                    }
                    // Randomize the original game and carry the randomized parts over, as the hack's guide does by hand.
                    stage("Reading the original game")
                    hackBase = HackTransplant.read(profile, file)
                    hackProfile = profile
                    hackTarget = patched
                    hack = HackUi(profile.name, profile.parts.map { it.label }, profile.notCarried)
                }
            }
            stage("Reading the ROM")
            var rom: LoadedRom = readPatched ?: try {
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
            model = OptionModel(rom.handler()).also { m -> carry?.settings?.let { m.load(Settings.fromString(it)) } }
            romFile = file
            romUri = uri
            publish(changed = carry?.changed ?: false)
            patches.forEach { patchStore.setGame(it, i.name) }
            val lists = patchLists()
            _state.update { it.copy(rom = RomUi(display, i.name, i.code, i.generation, i.supportLevel, i.valid, mascot, i.is3DS, i.gameUpdateVersion, patches,
                    hack = hack), ticked = patches,
                warnings = carry?.warnings ?: emptyList(), settingsName = if (carry != null) carry.settingsName else it.settingsName,
                patchList = lists.patches, patchGroups = lists.groups, unsortedPatches = PatchStore.unsorted(patchRoot)) }
        } catch (t: Throwable) {
            closeLoaded()
            model = null
            file.delete()
            hackTarget?.delete()
            hackTarget = null
            hackProfile = null
            hackBase = null
            throw t
        }
        refreshSaved()
        if (preset != null) {
            applyPreset()
            if (_state.value.preset?.ready == true) return
            throw AppException(Names.plain(Engine.bundle().getString("PresetLoadDialog.notRequiredROM"))
                .replaceFirst("%s", preset!!.romName).replaceFirst("%s", _state.value.rom!!.name))
        }
        // A settings file chosen before this ROM is applied to it.
        if (carry == null && _state.value.settingsName != null) applySettings()
    }

    /**
     * The patch applied but the engine cannot read the result (Renegade Platinum changes data the randomizer reads).
     * Keep it open anyway, so it can still be saved patched; it cannot be randomized.
     */
    /** The game in a ROM file, by its first bytes, as the games list names it; null if not recognised. */
    private fun identify(file: File) = try {
        java.io.RandomAccessFile(file, "r").use { f ->
            RomCatalog.identify(f.length()) { offset, n ->
                val len = minOf(n.toLong(), (f.length() - offset).coerceAtLeast(0)).toInt()
                ByteArray(len).also { f.seek(offset); f.readFully(it) }
            }
        }
    } catch (_: Exception) {
        null
    }

    private fun keepUnreadable(file: File, uri: Uri, display: String, original: String, patches: List<String>, ctr: Boolean) {
        val id = identify(file)
        val name = id?.name ?: original.substringBeforeLast('.')
        model = null
        romFile = file
        romUri = uri
        patches.forEach { patchStore.setGame(it, name) }
        val lists = patchLists()
        _state.update { it.copy(rom = RomUi(display, name, "", id?.generation ?: 0, "", false, null, ctr, null, patches, randomizable = false), ticked = patches,
            options = emptyList(), limit = null, warnings = emptyList(), saved = emptyList(), patchList = lists.patches, patchGroups = lists.groups, unsortedPatches = PatchStore.unsorted(patchRoot)) }
    }

    /** Applies [patches] in order to [file] (kept), each to the result of the one before. Returns the patched file. */
    private fun applyPatches(file: File, patches: List<String>): File {
        var current = file
        try {
            patches.forEachIndexed { i, name ->
                stage(if (patches.size == 1) "Applying the patch" else "Applying patch ${i + 1} of ${patches.size}")
                val patchFile = patchStore.get(name)
                if (patchFile.length() > PatchStore.MAX_SIZE) throw AppException("\"$name\" is too large to be a patch.")
                val out = File(romDir, "patched$i-" + file.name)
                try {
                    // Add-ons made for the same base cannot match each other's checksums once stacked: like Delta
                    // Patcher with "checksum validation" off, only the first patch checks the ROM (Renegade Platinum).
                    RomPatcher.apply(current, patchFile.readBytes(), out, i == 0)
                } catch (e: PatchException) {
                    throw AppException("\"$name\" could not be applied. " + e.message)
                }
                if (current != file) current.delete()
                current = out
            }
            return current
        } catch (t: Throwable) {
            if (current != file) current.delete()
            throw t
        }
    }

    /** Only ticks: they are used when the Patches page is left (setPatches). */
    fun tickPatches(patches: List<String>) = _state.update { it.copy(ticked = patches) }

    /**
     * Opens the same game again with these patches, in this order, keeping the options. This is also the check of what can
     * be randomized: only patching and reading the game tells. On failure the game stays as it was.
     */
    fun setPatches(patches: List<String>) = submit("Patching the game", "The patch could not be applied.") {
        val uri = romUri ?: throw AppException("Choose a ROM first.")
        val before = _state.value.rom?.patches ?: emptyList()
        if (patches == before) return@submit
        val s = _state.value
        val carry = Carry(model?.settings()?.toString() ?: keptSettings, s.settingsName, s.optionsChanged, fromList, importPending, s.warnings)
        try {
            openRom(uri, patches, carry)
        } catch (t: Throwable) {
            try {
                val there = patchLists().patches.map { it.name } // a file explorer may have removed one
                openRom(uri, before.filter { it in there }, carry)
            } catch (_: Throwable) { // the ROM itself is gone or unreadable: the first error says more
                if (romFile == null) unload()
            }
            throw t
        } finally {
            // Always what the game has now, so patches that failed are not tried again by themselves.
            _state.update { it.copy(ticked = it.rom?.patches ?: emptyList()) }
        }
    }

    /** A patches folder that went away while a game was being opened must not stop it from opening. */
    private fun patchLists() = try { patchStore.read() } catch (_: IOException) { PatchLibrary.Lists(emptyList(), emptyList()) }

    /**
     * Reads the list again. A patch keeps its tick if its file is still there, also where the app moved it. Otherwise a new file
     * of the same name gets it (moved by a file explorer), but never one that was in the list already: that is another patch.
     * One that is gone loses it, so the game is patched again without it. [renamed]: old and new name, by the app.
     * The open game still has a removed patch in it until then, under a name no patch in the list has.
     */
    private fun refreshPatches(renamed: Pair<String, String>? = null) {
        val lists = patchStore.read()
        val unsorted = PatchStore.unsorted(patchRoot)
        val byKey = lists.patches.associate { it.key to it.name }
        val from = patchStore
        _state.update { s ->
            val keys = s.patchList.associate { it.name to from.follow(it.key) }
            val known = keys.values.toSet()
            val arrived = lists.patches.filter { it.key !in known }.map { it.name }.toSet()
            fun now(name: String): String? =
                if (name == renamed?.first) renamed.second else byKey[keys[name]] ?: name.takeIf { it in arrived }
            s.copy(patchList = lists.patches, patchGroups = lists.groups, unsortedPatches = unsorted,
                ticked = s.ticked.mapNotNull(::now).distinct(), rom = s.rom?.let { r -> r.copy(patches = r.patches.map { now(it) ?: "$it (removed)" }) })
        }
        from.followed()
    }

    /** 1.2.0 patches never used with a game: the user says they are for the open game (1.3.0). */
    fun adoptOldPatches() = submit("Moving the patches", "The patches could not be moved.") {
        val game = currentGame ?: return@submit
        PatchStore.migrate(patchRoot, game)
        patchStore = patchesOf(game) // moves them on to the patches folder, if there is one
        refreshPatches()
    }

    /**
     * Copies patch files into the app or the patches folder, into [group] if given (1.3.0: several at once). Nothing is applied until chosen.
     * Files that are not patches, or already in the app, are skipped and named in the notice.
     */
    fun importPatches(uris: List<Uri>, group: String?) = submit("Adding the patches", "The patches could not be added.") {
        val added = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        var single: String? = null // the only file picked, now or already in the app
        val temp = File(outDir, "import.patch")
        try {
            for (uri in uris) {
                val display = Saf.displayName(resolver, uri) ?: "patch"
                stage("Adding $display")
                val size = try { resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L } catch (_: Exception) { -1L }
                if (size > PatchStore.MAX_SIZE) { skipped += "$display (too large to be a patch)"; continue }
                try {
                    open(uri).use { input -> temp.outputStream().use { out -> Streams.copyLimited(input, out, PatchStore.MAX_SIZE) } }
                } catch (e: IOException) {
                    skipped += "$display (could not be read)"; continue
                }
                if (PatchStore.formatOf(temp) == null) { skipped += "$display (not an IPS, UPS, BPS or xdelta patch)"; continue }
                val there = patchStore.find(temp)
                if (there != null) {
                    if (group != null) patchStore.setGroup(there, group)
                    if (uris.size == 1) single = there
                    skipped += "$display (already there as \"$there\")"
                    continue
                }
                added += patchStore.add(PatchStore.nameFor(display), temp, group)
                if (uris.size == 1) single = added.last()
            }
        } finally {
            temp.delete()
            refreshPatches()
        }
        // A patch imported on its own is wanted now. With others already ticked it may be an alternative, so that is left alone.
        single?.let { p -> _state.update { if (it.ticked.isEmpty()) it.copy(ticked = listOf(p)) else it } }
        if (single == null && skipped.size == 1 && uris.size == 1) throw AppException("Not added: ${skipped.single()}.")
        _state.update { it.copy(notice = listOfNotNull(
            if (added.isEmpty()) null else "Added ${added.size} " + (if (added.size == 1) "patch" else "patches") +
                (if (group != null) " to $group" else "") + ": " + added.joinToString(", ") + ".",
            if (skipped.isEmpty()) null else "Not added: " + skipped.joinToString("; ") + ".").joinToString(" ")) }
    }

    fun createPatchGroup(name: String) = submit("Creating the group", "The group could not be created.") {
        patchStore.createGroup(name)
        refreshPatches()
    }

    fun renamePatchGroup(from: String, to: String) = submit("Renaming", "The group could not be renamed.") {
        patchStore.renameGroup(from, to)
        refreshPatches()
    }

    /** The patches in it are kept, with no group. */
    fun deletePatchGroup(name: String) = submit("Deleting", "The group could not be deleted.") {
        patchStore.deleteGroup(name)
        refreshPatches()
    }

    /** The order after a drag (1.3.0). */
    fun arrangePatches(names: List<String>) = submit("Moving", "The patch could not be moved.") {
        patchStore.arrange(names)
        refreshPatches()
    }

    fun movePatch(name: String, group: String?) = submit("Moving", "The patch could not be moved.") {
        patchStore.setGroup(name, group)
        refreshPatches()
    }

    fun renamePatch(from: String, to: String) = submit("Renaming", "The patch could not be renamed.") {
        val name = patchStore.rename(from, to)
        refreshPatches(from to name)
    }

    /** Removes it from the app. A game open with it is patched again without it when the Patches page is left. */
    fun deletePatch(name: String) = submit("Deleting", "The patch could not be deleted.") {
        patchStore.delete(name)
        refreshPatches()
        _state.update { it.copy(ticked = it.ticked - name) }
    }

    fun exportPatch(name: String, uri: Uri) = submit("Exporting", "The patch could not be exported.") {
        val doc = export(patchStore.get(name), uri)
        _state.update { it.copy(notice = "Exported $name to ${doc.name}.") }
    }

    fun patchExportName(name: String): String = PatchStore.exportName(name, _state.value.patchList.firstOrNull { it.name == name }?.format)

    fun sharePatch(name: String) = submit("Preparing to share", "The patch could not be shared.") {
        val dir = File(app.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val copy = patchStore.get(name).copyTo(File(dir, patchExportName(name)), overwrite = true)
        _state.update { it.copy(share = FileProvider.getUriForFile(app, app.packageName + ".share", copy)) }
    }

    /** Saves the patched game, not randomized, into the output folder (Joshua's choice for 1.2.0). */
    fun savePatched() = submit("Saving the patched game", "The patched game could not be saved.") {
        val ui = _state.value.rom ?: throw AppException("Choose a ROM first.")
        if (ui.patches.isEmpty()) throw AppException("No patch is applied.")
        val folder = folderUri() ?: throw AppException("Choose an output folder first.")
        val file = hackTarget ?: romFile ?: throw AppException("Choose a ROM first.")
        closeLoaded() // the engine reads the file while it is loaded; a fresh load follows when needed
        marker.writeText("")
        val name = RomJob.saveCopy(file, SafFolder(resolver, folder), Names.savedPatchedName(ui.fileName)) { marker.appendText(it.key + "\n") }
        marker.delete()
        _state.update { it.copy(notice = "Saved $name to ${it.folderName}. It is the patched game, not randomized.") }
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
        refreshLibraryCounts()
        val names = _state.value.rom?.let { store.list(it.name) } ?: emptyList()
        _state.update { it.copy(saved = names) }
    }

    fun loadSaved(name: String) = submit("Loading the settings", "The saved settings could not be loaded.") { applySaved(name) }

    private fun applySaved(name: String) {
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
            it.copy(options = m?.snapshot(hackProfile?.optionHeadings) ?: emptyList(), optionsChanged = changed,
                limit = m?.let { x -> LimitUi(x.limitOn(), x.limitBits(), x.generation(), x.limitNeedsEarlyGeneration()) })
        }
    }

    /** One change on the options screen. Quick, so it shows no progress; ignored while a task runs. */
    private fun edit(change: (OptionModel) -> Unit) {
        if (_state.value.stage != null || _state.value.preset != null) return // a premade seed's settings are fixed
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
        var made = 0
        var batch: BatchSettings? = null
        /** Hack method: the parts copied into the patched game. */
        var carried: List<String>? = null
        stopRequested = false
        try {
            if (outOfMemory) throw AppException("Memory ran out earlier. Close and reopen the app, then try again.")
            val ui = _state.value.rom ?: throw AppException("Choose a ROM first.")
            if (!ui.randomizable) throw AppException("The randomizer cannot read this patched game.")
            val kind = effectiveKind(_state.value)
            val p = preset
            if (p != null && p.romName != ui.name) throw AppException("The premade seed is for ${p.romName}.")
            batch = _state.value.batch.takeIf { it.enabled && p == null }
            val wanted = batch?.count ?: 1
            var last: JobResult? = null
            while (made < wanted && !stopRequested) {
                val step = if (batch == null) "" else Engine.bundle().getString("GUI.batchRandomizationProgress").format(made + 1, wanted) + ": "
                if (ui.is3DS) {
                    val free = StatFs(outDir.path).availableBytes
                    val need = Names.freeSpaceToRun3DS(romFile!!.length(), kind)
                    if (free < need) {
                        throw AppException("Not enough free space: saving this game as ${kind.label} needs about ${mb(need)} MB free, " +
                            "and the phone has ${mb(free)} MB.")
                    }
                }
                stage(step + "Reading the ROM")
                val rom = ensureLoaded()
                val settings = currentModel(rom).settings()
                if (p?.customNames != null) settings.customNames = p.customNames // as desktop presetLoader
                if (batch != null && settings.isRaceMode) throw AppException(Names.plain(Engine.bundle().getString("GUI.batchRandomizationRequirements")))
                _state.update { it.copy(canStop = batch != null && wanted > 1) }
                marker.writeText("")
                val prepared = PreparedSettings(settings, _state.value.warnings)
                settingsString = settings.toString()
                usedSeed = null
                val target = hackTarget
                val hack: ((File) -> File)? = if (target == null) null else { randomized ->
                    val out = File(outDir, "hack-result." + target.extension)
                    try {
                        val parts = HackTransplant.apply(hackProfile!!, hackBase!!, randomized, target, out)
                        if (parts.isEmpty()) throw AppException("None of the chosen options can be carried into the patched game. Only these " +
                            "can: " + listed(ui.hack!!.parts) + ".")
                        carried = parts
                        out
                    } catch (t: Throwable) {
                        out.delete()
                        throw t
                    }
                }
                last = RomJob.run(rom, ui.fileName, prepared, p?.seed ?: pendingSeed.takeIf { batch == null }, outDir, SafFolder(resolver, folderUri()!!),
                    onStage = { stage(step + it); onStage(step + it) },
                    onCreated = { marker.appendText(it.key + "\n") },
                    onSeed = { usedSeed = it }, kind = kind,
                    outputName = batch?.let { it.name(it.start.toLong() + made) }, saveLog = batch?.logs ?: _state.value.saveLog, hack = hack)
                marker.delete() // only now is this game complete
                made++
                closeLoaded() // the engine changed its data: the next run starts from a fresh load
                outDir.listFiles()?.forEach { it.deleteRecursively() }
            }
            ok = true
            val r = last!!
            val result = ResultUi(r.romName, r.logName, _state.value.folderName ?: "", r.seed,
                if (r.raceMode) "%08X".format(r.checkValue) else null, r.warnings,
                // As desktop: only a single run that did not come from a premade seed offers them.
                Presets.shareable(r.settingsString).takeIf { p == null && batch == null },
                r.preset.takeIf { p == null && batch == null }, made, wanted,
                r.romKey?.takeIf { batch == null }?.let(Uri::parse), playable = !ui.is3DS)
            preset = null
            _state.update { it.copy(result = result, preset = null,
                notice = carried?.let { c -> "Copied into the patched game: " + listed(c) + ". Everything else is as the hack has it." }) }
        } catch (t: Throwable) {
            marker.delete() // RomJob already removed its partial files
            val e = describe("Randomizing failed.", t, usedSeed, settingsString)
            val kept = if (made > 0) " $made of ${batch?.count} games had already been saved and are complete." else ""
            _state.update { it.copy(error = e.copy(message = e.message + kept)) }
        } finally {
            closeLoaded()
            outDir.listFiles()?.forEach { it.deleteRecursively() }
            if (made > 0) batch?.let { setBatch(_state.value.batch.advanced(made)) }
            if (ok && _state.value.unload) unload()
            onDone(ok)
            _state.update { it.copy(stage = null, canStop = false, stopping = false) }
        }
    }

    /** Desktop "Unload Game After Randomizing": the game and its options are closed; the result stays on screen. */
    private fun unload() {
        model = null
        romFile = null
        hackTarget = null
        hackProfile = null
        hackBase = null
        keptSettings = null
        romDir.listFiles()?.forEach { it.delete() }
        settingsFile.delete()
        fromList = false
        importPending = false
        _state.update { it.copy(rom = null, ticked = emptyList(), options = emptyList(), limit = null, saved = emptyList(), settingsName = null,
            optionsChanged = false, warnings = emptyList()) }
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
        // As desktop error logs: which of the game's files differ from a clean copy (names and checksums only).
        val diagnostics = try { loaded?.diagnostics()?.let { "\n\nROM diagnostics:\n" + Names.scrubPaths(it) } ?: "" } catch (_: Throwable) { "" }
        return ErrorUi(message, "UPR ZX for Android (unofficial) $version\n" +
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" +
            "Generation: ${_state.value.rom?.generation ?: "-"}\nSeed: ${seed ?: "-"}\nSettings: ${settings ?: "-"}\n\n" +
            Names.scrubPaths(t.stackTraceToString()) + diagnostics)
    }
}
