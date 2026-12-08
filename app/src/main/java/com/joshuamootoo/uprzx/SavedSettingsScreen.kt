/*
 * The settings saved in the app for the game that is open: load, save, rename, delete, import, export, share.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

const val SAVED = "Saved settings"

@Composable
internal fun SavedSettingsPage(s: UiState, c: Controller, idle: Boolean, modifier: Modifier, import: () -> Unit, home: () -> Unit) {
    var managing by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var exporting by rememberSaveable { mutableStateOf<String?>(null) }
    var pasted by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    var saving by rememberSaveable { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val name = exporting
        exporting = null
        if (uri != null && name != null) c.exportSaved(name, uri)
    }

    Column(modifier) {
        PageTitle(SAVED, home)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Section(s.rom?.name?.let { GameNames.shown(it).title } ?: "") {
                    Button({ saving = true }, Modifier.fillMaxWidth(), enabled = idle) { Text("Save the current options") }
                    Button(import, Modifier.fillMaxWidth(), enabled = idle) { Text("Import a settings file") }
                    if (s.saved.isEmpty()) Text("Nothing is saved for this game yet.")
                    Text("These settings are kept in the app and are deleted if you uninstall it. Export the ones you want to keep.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                Section("Settings string") {
                    Text("The same text the PC version gives for \"Get/Load Settings String\".", style = MaterialTheme.typography.bodySmall)
                    Button({ c.settingsString { copyText(context, "Settings string", it) } }, Modifier.fillMaxWidth(), enabled = idle) {
                        Text("Copy the current options as text")
                    }
                    OutlinedTextField(pasted, { pasted = it }, Modifier.fillMaxWidth(), enabled = idle, label = { Text("Paste a settings string") }, maxLines = 4)
                    Button({ c.loadSettingsString(pasted); home() }, Modifier.fillMaxWidth(), enabled = idle && pasted.isNotBlank()) { Text("Load this string") }
                }
            }
            items(s.saved, key = { it }) { name ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PickButton(name, { c.loadSaved(name); home() }, Modifier.weight(1f), idle,
                        if (name == s.settingsName && !s.optionsChanged) "Loaded" else "Tap to load")
                    OutlinedButton({ managing = name }, enabled = idle) { Text("More") }
                }
            }
        }
    }

    managing?.let { name ->
        AlertDialog({ managing = null }, title = { Text(name) },
            confirmButton = { TextButton({ managing = null }) { Text("Cancel") } },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickButton("Share", { managing = null; c.shareSaved(name) }, Modifier.fillMaxWidth())
                    PickButton("Export to a file", {
                        managing = null; exporting = name; export.launch(SettingsStore.exportName(name))
                    }, Modifier.fillMaxWidth())
                    PickButton("Rename", { managing = null; renaming = name }, Modifier.fillMaxWidth())
                    PickButton("Delete", { managing = null; deleting = name }, Modifier.fillMaxWidth())
                }
            })
    }
    deleting?.let { name ->
        AlertDialog({ deleting = null }, title = { Text("Delete $name?") }, text = { Text("This cannot be undone.") },
            confirmButton = { TextButton({ deleting = null; c.deleteSaved(name) }) { Text("Delete") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancel") } })
    }
    renaming?.let { name ->
        NameDialog("Rename", name, { n -> s.saved.firstOrNull { it != name && it.equals(n, true) }?.let { "$it already exists" } },
            blocked = true, { renaming = null }) { renaming = null; c.renameSaved(name, it) }
    }
    if (saving) SaveDialog(s, { saving = false }) { saving = false; c.saveToList(it) }
}

internal fun copyText(context: android.content.Context, label: String, text: String) {
    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
    clipboard.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
    // Android 13 and newer show their own message.
    if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, "Copied", android.widget.Toast.LENGTH_SHORT).show()
}

/** Also used from the home screen. */
@Composable
internal fun SaveDialog(s: UiState, close: () -> Unit, save: (String) -> Unit) =
    NameDialog("Save the current options", s.settingsName?.takeIf { it in s.saved } ?: "",
        { n -> s.saved.firstOrNull { it.equals(n, true) }?.let { "This replaces $it" } }, blocked = false, close, ok = save)

@Composable
internal fun NameDialog(title: String, start: String, note: (String) -> String?, blocked: Boolean, close: () -> Unit,
                        validName: (String) -> Boolean = SettingsStore::validName, ok: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(start) }
    val message = note(text.trim())
    val valid = validName(text)
    AlertDialog(close, title = { Text(title) },
        text = {
            OutlinedTextField(text, { text = it }, singleLine = true, label = { Text("Name") },
                isError = text.isNotBlank() && !valid,
                supportingText = { Text(if (text.isNotBlank() && !valid) "That name is too long" else message ?: "") })
        },
        confirmButton = { TextButton({ ok(text.trim()) }, enabled = valid && !(blocked && message != null)) { Text("OK") } },
        dismissButton = { TextButton(close) { Text("Cancel") } })
}
