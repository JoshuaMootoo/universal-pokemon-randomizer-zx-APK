/*
 * The Android side of the screens: Android's file pickers and share sheet, Back, the colour of the system's own icons,
 * and the words for the device. The Windows app has its own version of each (see Platform.kt).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import java.io.File

internal object Words {
    const val APP = "UPR ZX for Android (unofficial)"
    const val VERSION_OF = "Android version"
    const val DEVICE = "phone"
    /** Universal Pokemon Randomizer ZX itself. */
    const val ORIGINAL = "the PC version"
    const val EXPLORER = "your phone's file explorer"
    const val NEW_FOLDER = "You can make a new folder for patches in Android's folder picker."
    const val LOST_WHY = "It may have been moved or deleted, or be on a card that is not in the phone."
    const val START_FAILED = "Android did not allow the job to start."
    const val HOME_IN = "The app makes a $DEFAULT_HOME folder in your phone's Documents, with a place for everything:"
    const val HOME_ASKS = "Android then shows the folder and asks if the app may use it. Tap \"Use this folder\", then \"Allow\"."
    const val NO_INTERNET = "The app has no internet permission."
    const val SETTINGS_KEPT = "These settings are kept in the app and are deleted if you uninstall it. Export the ones you want to keep."
    const val PATCHES_KEPT = "They are kept in the app and are deleted if you uninstall it."
    const val TAP = "Tap"
    /** There is an Export or Save next to every Share but the game's and the error report's. */
    const val CAN_SHARE = true
    const val SHARE_GAME = "Share this game"
    const val SHARE_REPORT = "Share report"
}

@Composable
internal fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)

/** Android shows none: pages are dragged. */
@Composable
internal fun Scrollbar(state: ScrollState, modifier: Modifier) {}

@Composable
internal fun Scrollbar(state: LazyListState, modifier: Modifier) {}

/** The status bar is over the top bar, which is dark in every style. The navigation bar's icons must suit what is behind them. */
@Composable
internal fun SystemBarIcons(lightNavigation: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = lightNavigation
        }
    }
}

/** Returns what copies a text to the clipboard. */
@Composable
internal fun rememberCopy(): (String, String) -> Unit {
    val context = LocalContext.current
    return { label, text ->
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
        // Android 13 and newer show their own message.
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
    }
}

@Composable
internal fun rememberOpenFile(picked: (FileRef) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) picked(it.ref) }
    return { launcher.launch(arrayOf("*/*")) }
}

/** An empty list if the user picked none. */
@Composable
internal fun rememberOpenFiles(picked: (List<FileRef>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { list -> picked(list.map { it.ref }) }
    return { launcher.launch(arrayOf("*/*")) }
}

/** Takes the suggested file name. Null if the user cancelled. */
@Composable
internal fun rememberSaveFile(picked: (FileRef?) -> Unit): (String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { picked(it?.ref) }
    return { launcher.launch(it) }
}

@Composable
internal fun rememberPickFolder(picked: (FileRef) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { if (it != null) picked(it.ref) }
    return { launcher.launch(null) }
}

@Composable
internal fun rememberPickHome(picked: (FileRef) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { if (it != null) picked(it.ref) }
    return { launcher.launch(homeHint()) }
}

/**
 * Where Android's folder picker should open: in Documents/UPRZX, made here, so the user only has to allow it. Android 11
 * and later let an app make a folder in Documents, but not read what others put in it. Before that it opens at Documents,
 * and the folder is made after the user's OK.
 */
private fun homeHint(): Uri {
    val documents = Environment.DIRECTORY_DOCUMENTS
    @Suppress("DEPRECATION")
    val home = File(Environment.getExternalStoragePublicDirectory(documents), DEFAULT_HOME)
    val made = try { home.mkdirs() || home.isDirectory } catch (_: SecurityException) { false }
    return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents",
        "primary:$documents" + if (made) "/$DEFAULT_HOME" else "")
}

/** Android's share sheet, for a file. */
@Composable
internal fun rememberShare(): (FileRef) -> Unit {
    val context = LocalContext.current
    return { file ->
        val send = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, file.uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri("", file.uri)
        context.startActivity(Intent.createChooser(send, "Share"))
    }
}

/** Joshua's emulator. */
internal const val POKEMULATOR = "com.joshuamootoo.pokemulator"

/** Opens a game in Pokemulator, which may only read that one file. False if it cannot open games from other apps. */
@Composable
internal fun rememberPlay(): (FileRef) -> Boolean {
    val context = LocalContext.current
    return { file ->
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(file.uri, "application/octet-stream").setPackage(POKEMULATOR)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(view); true } catch (_: ActivityNotFoundException) { false }
    }
}

@Composable
internal fun rememberShareReport(): (String) -> Unit {
    val context: Context = LocalContext.current
    return { report ->
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report)
        context.startActivity(Intent.createChooser(send, "Share error report"))
    }
}

/**
 * What the Randomize button does: asks once for notifications, then [start]. The job runs whether or not they are allowed;
 * without them only the progress line is missing.
 */
@Composable
internal fun rememberStart(start: () -> Unit): () -> Unit {
    var ask by rememberSaveable { mutableStateOf(true) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }
    return {
        if (Build.VERSION.SDK_INT >= 33 && ask) {
            ask = false
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else start()
    }
}
