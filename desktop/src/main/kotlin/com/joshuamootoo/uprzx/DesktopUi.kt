/*
 * The Windows side of the screens: Windows' own file windows, scrollbars, Esc for Back, the clipboard, and the words for the
 * device. The Android app has its own version of each (see Platform.kt).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.*
import io.github.vinceglb.filekit.path
import kotlinx.coroutines.launch
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File

internal object Words {
    const val APP = "UPR ZX for Windows (unofficial)"
    const val VERSION_OF = "Windows version"
    const val DEVICE = "PC"
    /** Universal Pokemon Randomizer ZX itself. */
    const val ORIGINAL = "the original randomizer"
    const val EXPLORER = "File Explorer"
    const val NEW_FOLDER = "You can make a new folder for patches when you choose one."
    const val LOST_WHY = "It may have been moved or deleted, or be on a drive that is not connected."
    const val START_FAILED = "The job could not be started."
    const val HOME_IN = "The app makes a $DEFAULT_HOME folder in your Documents, with a place for everything:"
    const val HOME_ASKS = ""
    const val NO_INTERNET = "The app never goes online."
    const val SETTINGS_KEPT = "These settings are kept by the app on this PC. Export the ones you want to back up or use on your phone."
    const val PATCHES_KEPT = "They are kept by the app on this PC."
    const val TAP = "Click"
    const val CAN_SHARE = false
    const val SHARE_GAME = "Show in folder"
    const val SHARE_REPORT = "Copy report"
}

internal object MenuFonts {
    private fun font(name: String, weight: FontWeight = FontWeight.Normal) = Font("uprzx/font/$name.ttf", weight)
    val pixelTitle = FontFamily(font("menu_pixel_title"))
    val pixelText = FontFamily(font("menu_pixel_text"))
    val advance = FontFamily(font("menu_advance"))
    val touch = FontFamily(font("menu_touch_medium", FontWeight.Medium), font("menu_touch_bold", FontWeight.Bold))
}

/** What Esc and the mouse's Back button do: the newest handler that is on, as on Android. */
internal object Back {
    private val handlers = mutableStateListOf<State<(() -> Unit)?>>()
    fun add(h: State<(() -> Unit)?>) { handlers += h }
    fun remove(h: State<(() -> Unit)?>) { handlers -= h }
    fun press(): Boolean = (handlers.lastOrNull { it.value != null }?.value ?: return false).let { it(); true }
}

@Composable
internal fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val now = rememberUpdatedState(if (enabled) onBack else null)
    DisposableEffect(Unit) { Back.add(now); onDispose { Back.remove(now) } }
}

@Composable
internal fun Scrollbar(state: ScrollState, modifier: Modifier) = Bar(rememberScrollbarAdapter(state), modifier)

@Composable
internal fun Scrollbar(state: LazyListState, modifier: Modifier) = Bar(rememberScrollbarAdapter(state), modifier)

@Composable
private fun Bar(adapter: ScrollbarAdapter, modifier: Modifier) {
    val m = LocalMenu.current
    VerticalScrollbar(adapter, modifier.fillMaxHeight().padding(horizontal = 2.dp, vertical = 4.dp), style = LocalScrollbarStyle.current.copy(
        thickness = 10.dp, unhoverColor = Color(m.accent).copy(alpha = 0.45f), hoverColor = Color(m.accent)))
}

/** Windows draws its own title bar. */
@Composable
internal fun SystemBarIcons(lightNavigation: Boolean) {}

@Composable
internal fun rememberCopy(): (String, String) -> Unit = { _, text -> copyToClipboard(text) }

private fun copyToClipboard(text: String) {
    try {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    } catch (_: IllegalStateException) { // another program holds the clipboard just now
    }
}

/** The window the file windows belong to: they open over it and keep it from being used meanwhile. */
internal val LocalWindow = staticCompositionLocalOf<java.awt.Window?> { null }

@Composable
private fun rememberDialog(): (suspend (FileKitDialogSettings) -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    val window = LocalWindow.current
    var open by remember { mutableStateOf(false) }
    return { show ->
        if (!open) {
            open = true
            scope.launch { try { show(FileKitDialogSettings(parent = window?.let(FileKitDialogParent::awt))) } finally { open = false } }
        }
    }
}

private val PlatformFile.ref get() = File(path).ref

@Composable
internal fun rememberOpenFile(picked: (FileRef) -> Unit): () -> Unit {
    val dialog = rememberDialog()
    val now by rememberUpdatedState(picked)
    return { dialog { settings -> FileKit.openFilePicker(dialogSettings = settings)?.let { now(it.ref) } } }
}

@Composable
internal fun rememberOpenFiles(picked: (List<FileRef>) -> Unit): () -> Unit {
    val dialog = rememberDialog()
    val now by rememberUpdatedState(picked)
    return { dialog { settings -> now(FileKit.openFilePicker(mode = FileKitMode.Multiple(), dialogSettings = settings)?.map { it.ref } ?: emptyList()) } }
}

@Composable
internal fun rememberSaveFile(picked: (FileRef?) -> Unit): (String) -> Unit {
    val dialog = rememberDialog()
    val now by rememberUpdatedState(picked)
    return { name ->
        dialog { settings ->
            now(FileKit.openFileSaver(suggestedName = name.substringBeforeLast('.'), defaultExtension = name.substringAfterLast('.', ""), dialogSettings = settings)?.ref)
        }
    }
}

@Composable
internal fun rememberPickFolder(picked: (FileRef) -> Unit): () -> Unit {
    val dialog = rememberDialog()
    val now by rememberUpdatedState(picked)
    return { dialog { settings -> FileKit.openDirectoryPicker(dialogSettings = settings)?.let { now(it.ref) } } }
}

/** Only if Documents/UPRZX cannot be made: the user picks where it goes. */
@Composable
internal fun rememberPickHome(picked: (FileRef) -> Unit): () -> Unit = rememberPickFolder(picked)

/** "Show in folder": File Explorer, with the file selected. */
@Composable
internal fun rememberShare(): (FileRef) -> Unit = { ref ->
    try {
        // Explorer reads its own command line: the quotes go around the path only.
        if (System.getProperty("os.name").startsWith("Windows")) Runtime.getRuntime().exec("explorer.exe /select,\"${ref.file.path}\"")
        else Desktop.getDesktop().open(ref.file.parentFile)
    } catch (_: Exception) {
    }
}

/** Not offered on a PC (DesktopPlatform.hasPokemulator). */
@Composable
internal fun rememberPlay(): (FileRef) -> Boolean = { false }

@Composable
internal fun rememberShareReport(): (String) -> Unit = ::copyToClipboard

@Composable
internal fun rememberStart(start: () -> Unit): () -> Unit = start
