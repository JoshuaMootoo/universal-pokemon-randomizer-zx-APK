/*
 * What the app needs from the system it runs on. This folder (shared) is compiled into both apps, like a Shared Project in
 * Visual Studio: :app gives AndroidPlatform, :desktop gives DesktopPlatform.
 *
 * Each app also has its own version of these, with the same names, as they are part of its screens:
 *   Words (what the device is called), MenuFonts, BackHandler, Scrollbar, SystemBarIcons, rememberCopy, rememberOpenFile,
 *   rememberOpenFiles, rememberSaveFile, rememberPickFolder, rememberPickHome, rememberShare, rememberPlay,
 *   rememberShareReport, rememberStart.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.compose.ui.graphics.ImageBitmap
import java.io.File
import java.io.InputStream

/** A file or folder the user chose: a content URI on Android, a full path on a PC. */
@JvmInline
value class FileRef(val key: String)

/** Small settings, kept between starts. Has the shape of Android's SharedPreferences. */
interface Prefs {
    fun getString(key: String, default: String?): String?
    fun getBoolean(key: String, default: Boolean): Boolean
    fun getInt(key: String, default: Int): Int
    fun edit(): Editor

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun putInt(key: String, value: Int): Editor
        fun remove(key: String): Editor
        fun apply()
    }
}

interface Platform {
    /** Saved settings and patches. */
    val filesDir: File
    /** The app's working folder: copies of games, the engine's files. */
    val workDir: File
    /** Copies made for sharing. */
    val shareDir: File
    val prefs: Prefs
    val version: String
    /** The device line of an error report. No names of people or computers. */
    val device: String

    /** Runs on the thread that draws the screens. */
    fun onMain(block: () -> Unit)
    fun picture(pixels: IntArray, width: Int, height: Int): ImageBitmap
    fun freeBytes(dir: File): Long

    // --- One file ---

    /** Its name, or null if it is gone. */
    fun name(file: FileRef): String?
    /** -1 if not known. */
    fun size(file: FileRef): Long
    fun open(file: FileRef): InputStream
    /** For writing to a file the user picked a place for. */
    fun doc(file: FileRef, name: String): OutputDoc
    /** Lets [use] read any part of the file. */
    fun <T> read(file: FileRef, size: Long, use: (Long, ByteSource) -> T): T?

    // --- One folder ---

    fun output(folder: FileRef): OutputFolder
    fun node(folder: FileRef): PatchNode
    /** Its name as shown, or null if it is gone. */
    fun folderName(folder: FileRef): String?
    fun same(a: FileRef?, b: FileRef?): Boolean

    /** Keeps the access the user just gave, also after a restart. */
    fun keepAccess(folder: FileRef, write: Boolean)
    fun hasAccess(folder: FileRef, write: Boolean): Boolean
    /** Gives access back, except what [writeUses] and [readUse] still need. */
    fun releaseAccess(folder: FileRef, writeUses: List<FileRef>, readUse: FileRef?)

    /** Documents/UPRZX where the app may simply make it (a PC); null where the user is asked first (Android). */
    fun makeHome(): FileRef?

    // --- Jobs and sharing ---

    /** Calls [Controller.runJob], in a way that lets it finish while the user does something else. */
    fun startJob(controller: Controller)
    /** Joshua's emulator is there to play a saved game in (rememberPlay). */
    fun hasPokemulator(): Boolean
    /** A file of the app, in a form rememberShare takes. */
    fun shareable(file: File): FileRef
}
