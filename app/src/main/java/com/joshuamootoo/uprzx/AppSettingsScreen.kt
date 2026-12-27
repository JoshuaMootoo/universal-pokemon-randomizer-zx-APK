/*
 * The look of the whole app (menu style, colours, brightness), and the page where it is chosen. Drawn by MenuKit.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

const val APP_SETTINGS = "App settings"

@Composable
internal fun UprzxTheme(s: UiState, content: @Composable () -> Unit) {
    val theme = AppTheme.resolve(s.theme, s.rom?.name)
    val dark = ThemeRules.dark(theme, s.brightness, isSystemInDarkTheme())
    val style = MenuStyle.resolve(s.menuStyle, s.rom?.generation)
    val view = LocalView.current
    SideEffect { // the top bar is dark in every style
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
    }
    MenuTheme(remember(theme, dark, style) { MenuColors(style, theme, dark) }, squarer = s.rom == null, content)
}

/** The icons of the phone's navigation bar must suit what is behind them: the bottom bar if there is one, else the page. */
@Composable
internal fun NavigationBarIcons(onFooter: Boolean) {
    val m = LocalMenu.current
    val lightBehind = !m.dark && !(onFooter && m.style != MenuStyle.GAME_BOY)
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = lightBehind
    }
}

@Composable
internal fun AppSettingsPage(s: UiState, c: Controller, idle: Boolean, modifier: Modifier, home: () -> Unit,
                             chooseFolder: () -> Unit, chooseRoms: () -> Unit, choosePatches: () -> Unit, useDefault: (DefaultFolder) -> Unit, go: (String) -> Unit) {
    val phoneDark = isSystemInDarkTheme()
    /** Back to the app's own folder, unless it is the one in use. */
    val defaultButton: @Composable (DefaultFolder, String?) -> Unit = { d, now ->
        if (now != d.shown) OutlinedButton({ useDefault(d) }, Modifier.fillMaxWidth(), enabled = idle) { Text("Use ${d.shown}") }
    }
    Column(modifier) {
        PageTitle(APP_SETTINGS, home)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Section("Output folder") {
                    Text(s.folderName ?: "Not chosen yet")
                    Button(chooseFolder, Modifier.fillMaxWidth(), enabled = idle) {
                        Text(if (s.folderName == null) "Choose folder" else "Change folder")
                    }
                    defaultButton(DefaultFolder.OUTPUT, s.folderName)
                    Text("$DEFAULT_HOME is a folder the app makes in Documents. Changing a folder does not move the files in the old one.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                Section("ROMs folder") {
                    Text(s.romsFolderName ?: "Not chosen. Choose the folder with your games to list them on the main screen.")
                    Button(chooseRoms, Modifier.fillMaxWidth(), enabled = idle) {
                        Text(if (s.romsFolderName == null) "Choose ROMs folder" else "Change ROMs folder")
                    }
                    defaultButton(DefaultFolder.ROMS, s.romsFolderName)
                    if (s.romsFolderName != null) OutlinedButton({ c.forgetRomsFolder() }, enabled = idle) { Text("Stop listing my games") }
                }
            }
            item {
                Section("Patches folder") {
                    Text(s.patchesFolderName ?: if (s.patchesFolderLost) PATCHES_LOST else PATCHES_FOLDER_HELP)
                    Button(choosePatches, Modifier.fillMaxWidth(), enabled = idle) {
                        Text(if (s.patchesFolderName == null) "Choose patches folder" else "Change patches folder")
                    }
                    defaultButton(DefaultFolder.PATCHES, s.patchesFolderName)
                    if (s.patchesFolderName != null || s.patchesFolderLost) {
                        OutlinedButton({ c.forgetPatchesFolder() }, enabled = idle) { Text("Stop using this folder") }
                        Text("The patches in it stay there. The app only lists them while the folder is chosen.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Section("Randomizing") {
                    PickButton(NAMES, { go(NAMES) }, Modifier.fillMaxWidth())
                    PickButton(BATCH, { go(BATCH) }, Modifier.fillMaxWidth(), heading = if (s.batch.enabled) "On, ${s.batch.count} games" else "Off")
                    Switchable("Save a log file with each game", s.saveLog) { c.setSaveLog(it) }
                    Text("The log lists everything that was randomized. Batch randomizing has its own switch, and race mode never saves one.",
                        style = MaterialTheme.typography.bodySmall)
                    Switchable("Close the game and its options after saving", s.unload) { c.setUnload(it) }
                }
            }
            item { PickButton(ABOUT, { go(ABOUT) }, Modifier.fillMaxWidth()) }
            item {
                Section("Menu style") {
                    Choice("Match the game", s.menuStyle == null, null) { c.setMenuStyle(null) }
                    MenuStyle.entries.forEach { m -> Choice(m.label, s.menuStyle == m.name, null) { c.setMenuStyle(m) } }
                    Text("Match the game looks like the menus of the console the open game is for: Game Boy for generations 1 and 2, " +
                        "Game Boy Advance for generation 3, DS and 3DS for later games and while no game is open.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                Section("Brightness") {
                    Brightness.entries.forEach { b -> Choice(b.label, s.brightness == b, null) { c.setBrightness(b) } }
                    Text("Automatic follows the phone, except that Black themes are dark and White themes are light.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                Section("Colour theme") {
                    Choice("Match the game", s.theme == null, swatch(AppTheme.forGame(s.rom?.name), s, phoneDark)) { c.setTheme(null) }
                    AppTheme.entries.forEach { t ->
                        Choice(t.label, s.theme == t.name, swatch(t, s, phoneDark)) { c.setTheme(t) }
                    }
                }
            }
        }
    }
}

private fun swatch(t: AppTheme, s: UiState, phoneDark: Boolean) =
    Color(MenuColors(MenuStyle.TOUCH, t, ThemeRules.dark(t, s.brightness, phoneDark)).slot)

@Composable
internal fun Choice(label: String, selected: Boolean, swatch: Color?, choose: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = choose),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, null)
        Text(label, Modifier.weight(1f).padding(start = 12.dp))
        if (swatch != null) Box(Modifier.size(28.dp).clip(CircleShape).background(swatch))
    }
