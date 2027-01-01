/*
 * The Android side of Platform: the app's private folders, and files through Android's Storage Access Framework (SafFiles).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.DocumentsContract
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.IOException

internal val FileRef.uri: Uri get() = Uri.parse(key)
internal val Uri.ref get() = FileRef(toString())

class AndroidPlatform(private val app: Application) : Platform {
    private val resolver get() = app.contentResolver
    private val main = Handler(Looper.getMainLooper())

    override val filesDir: File get() = app.filesDir
    override val workDir: File get() = app.noBackupFilesDir
    override val shareDir get() = File(app.cacheDir, "share")
    override val prefs: Prefs = AndroidPrefs(app.getSharedPreferences("app", Context.MODE_PRIVATE))
    override val version: String get() = try {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }
    override val device get() = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"

    override fun onMain(block: () -> Unit) { main.post(block) }
    override fun picture(pixels: IntArray, width: Int, height: Int) =
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
    override fun freeBytes(dir: File) = StatFs(dir.path).availableBytes

    /** A folder as the picker gives it (a tree) has no name itself: the folder in it does. */
    override fun name(file: FileRef) =
        Saf.displayName(resolver, if (DocumentsContract.isTreeUri(file.uri)) Saf.folderDocument(file.uri) else file.uri)
    override fun size(file: FileRef) = try {
        resolver.openFileDescriptor(file.uri, "r")?.use { it.statSize } ?: -1L
    } catch (_: Exception) {
        -1L
    }
    override fun open(file: FileRef) = resolver.openInputStream(file.uri) ?: throw IOException("The file could not be opened")
    override fun doc(file: FileRef, name: String): OutputDoc = SafDoc(resolver, file.uri, name)

    override fun <T> read(file: FileRef, size: Long, use: (Long, ByteSource) -> T): T? =
        resolver.openFileDescriptor(file.uri, "r")?.use { pfd ->
            FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                val length = if (size >= 0) size else ch.size()
                use(length) { offset, n ->
                    if (offset >= length) ByteArray(0) else {
                        val buf = java.nio.ByteBuffer.allocate(minOf(n.toLong(), length - offset).toInt())
                        var at = offset
                        while (buf.hasRemaining()) {
                            val got = ch.read(buf, at)
                            if (got <= 0) break
                            at += got
                        }
                        buf.array().copyOf(buf.position())
                    }
                }
            }
        }

    override fun output(folder: FileRef): OutputFolder = SafFolder(resolver, folder.uri)
    override fun node(folder: FileRef): PatchNode = SafNode.root(resolver, folder.uri)
    override fun folderName(folder: FileRef) = Saf.folderName(resolver, folder.uri)
    override fun same(a: FileRef?, b: FileRef?) = Saf.same(a?.uri, b?.uri)

    override fun keepAccess(folder: FileRef, write: Boolean) = resolver.takePersistableUriPermission(folder.uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION or if (write) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)

    override fun hasAccess(folder: FileRef, write: Boolean) = Saf.grant(folder.uri).let { g ->
        resolver.persistedUriPermissions.any { it.uri == g && if (write) it.isWritePermission else it.isReadPermission }
    }

    /** One tree can have two uses: Documents/UPRZX holds all the default folders. */
    override fun releaseAccess(folder: FileRef, writeUses: List<FileRef>, readUse: FileRef?) {
        val grant = Saf.grant(folder.uri)
        fun uses(f: FileRef?) = f != null && Saf.grant(f.uri) == grant
        if (writeUses.any(::uses)) return
        val held = resolver.persistedUriPermissions.firstOrNull { it.uri == grant } ?: return
        val flags = (if (held.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0) or
            (if (held.isReadPermission && !uses(readUse)) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0)
        if (flags != 0) try { resolver.releasePersistableUriPermission(grant, flags) } catch (_: SecurityException) { }
    }

    override fun makeHome(): FileRef? = null

    /** The work runs inside a foreground service, so Android keeps it alive in the background. */
    override fun startJob(controller: Controller) {
        ContextCompat.startForegroundService(app, Intent(app, RandomizeService::class.java))
    }

    override fun hasPokemulator() = try { app.packageManager.getPackageInfo(POKEMULATOR, 0); true } catch (_: PackageManager.NameNotFoundException) { false }
    override fun shareable(file: File) = FileProvider.getUriForFile(app, app.packageName + ".share", file).ref
}

private class AndroidPrefs(private val p: SharedPreferences) : Prefs {
    override fun getString(key: String, default: String?) = p.getString(key, default)
    override fun getBoolean(key: String, default: Boolean) = p.getBoolean(key, default)
    override fun getInt(key: String, default: Int) = p.getInt(key, default)
    override fun edit(): Prefs.Editor = Edit(p.edit())

    private class Edit(private val e: SharedPreferences.Editor) : Prefs.Editor {
        override fun putString(key: String, value: String?) = apply { e.putString(key, value) }
        override fun putBoolean(key: String, value: Boolean) = apply { e.putBoolean(key, value) }
        override fun putInt(key: String, value: Int) = apply { e.putInt(key, value) }
        override fun remove(key: String) = apply { e.remove(key) }
        override fun apply() = e.apply()
    }
}
