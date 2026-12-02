/*
 * Colour theme for the whole app, and the page where it is chosen. The colours come from Palette.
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

private fun scheme(p: Palette): ColorScheme {
    val base = if (p.dark) darkColorScheme() else lightColorScheme()
    fun c(v: Int) = Color(v)
    return base.copy(
        primary = c(p.primary), onPrimary = c(p.onPrimary),
        primaryContainer = c(p.primaryContainer), onPrimaryContainer = c(p.onPrimaryContainer),
        secondary = c(p.primary), onSecondary = c(p.onPrimary),
        secondaryContainer = c(p.secondaryContainer), onSecondaryContainer = c(p.onSecondaryContainer),
        tertiary = c(p.primary), onTertiary = c(p.onPrimary),
        background = c(p.background), onBackground = c(p.onBackground),
        surface = c(p.background), onSurface = c(p.onBackground), surfaceTint = c(p.primary),
        surfaceVariant = c(p.surface), onSurfaceVariant = c(p.onSurfaceVariant),
        surfaceContainerLowest = c(p.background), surfaceContainerLow = c(p.background), surfaceContainer = c(p.dialog),
        surfaceContainerHigh = c(p.dialog), surfaceContainerHighest = c(p.surface),
        outline = c(p.outline), outlineVariant = c(p.outline), error = c(p.error), onError = c(p.onError),
    )
}

@Composable
internal fun UprzxTheme(s: UiState, content: @Composable () -> Unit) {
    val theme = AppTheme.resolve(s.theme, s.rom?.name)
    val dark = ThemeRules.dark(theme, s.brightness, isSystemInDarkTheme())
    val view = LocalView.current
    SideEffect { // status and navigation bar icons must suit this theme, which may differ from the phone's
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = remember(theme, dark) { scheme(Palette(theme, dark)) }, content = content)
}

@Composable
internal fun AppSettingsPage(s: UiState, c: Controller, idle: Boolean, modifier: Modifier, home: () -> Unit,
                             chooseFolder: () -> Unit, chooseRoms: () -> Unit, go: (String) -> Unit) {
    val phoneDark = isSystemInDarkTheme()
    Column(modifier) {
        PageTitle(APP_SETTINGS, home)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Section("Output folder") {
                    Text(s.folderName ?: "Not chosen yet")
                    Button(chooseFolder, Modifier.fillMaxWidth(), enabled = idle) {
                        Text(if (s.folderName == null) "Choose folder" else "Change folder")
                    }
                }
            }
            item {
                Section("ROMs folder") {
                    Text(s.romsFolderName ?: "Not chosen. Choose the folder with your games to list them on the main screen.")
                    Button(chooseRoms, Modifier.fillMaxWidth(), enabled = idle) {
                        Text(if (s.romsFolderName == null) "Choose ROMs folder" else "Change ROMs folder")
                    }
                    if (s.romsFolderName != null) OutlinedButton({ c.forgetRomsFolder() }, enabled = idle) { Text("Stop listing my games") }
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
    Color(Palette(t, ThemeRules.dark(t, s.brightness, phoneDark)).primary)

@Composable
internal fun Choice(label: String, selected: Boolean, swatch: Color?, choose: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = choose),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, null)
        Text(label, Modifier.weight(1f).padding(start = 12.dp))
        if (swatch != null) Box(Modifier.size(28.dp).clip(CircleShape).background(swatch))
    }
