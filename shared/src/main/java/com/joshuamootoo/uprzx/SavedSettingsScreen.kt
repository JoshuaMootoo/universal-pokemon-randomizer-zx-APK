/*
 * The settings saved in the app for the game that is open: load, save, rename, delete, import, export, share.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

const val SAVED = "Saved settings"

@Composable
internal fun SavedSettingsPage(s: UiState, c: Controller, idle: Boolean, modifier: Modifier, import: () -> Unit, home: () -> Unit) {
    var managing by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var exporting by rememberSaveable { mutableStateOf<String?>(null) }
    var pasted by rememberSaveable { mutableStateOf("") }
    val copy = rememberCopy()
    val pc = LocalPc.current
    var saving by rememberSaveable { mutableStateOf(false) }
    val export = rememberSaveFile { uri ->
        val name = exporting
        exporting = null
        if (uri != null && name != null) c.exportSaved(name, uri)
    }

    Column(modifier) {
        PageTitle(SAVED, home)
        ScrollList(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Tiles(340.dp, level = true) {
                Section(s.rom?.name?.let { GameNames.shown(it).title } ?: "") {
                    Buttons {
                        Button({ saving = true }, Modifier.across(), enabled = idle) { Text("Save the current options") }
                        Button(import, Modifier.across(), enabled = idle) { Text("Import a settings file") }
                    }
                    if (s.saved.isEmpty()) Text("Nothing is saved for this game yet.")
                    Text(Words.SETTINGS_KEPT,
                        style = MaterialTheme.typography.bodySmall)
                }
                Section("Settings string") {
                    Text("The same text ${Words.ORIGINAL} gives for \"Get/Load Settings String\".", style = MaterialTheme.typography.bodySmall)
                    Button({ c.settingsString { copy("Settings string", it) } }, Modifier.across(), enabled = idle) {
                        Text("Copy the current options as text")
                    }
                    OutlinedTextField(pasted, { pasted = it }, Modifier.fillMaxWidth(), enabled = idle, label = { Text("Paste a settings string") }, maxLines = 4)
                    Button({ c.loadSettingsString(pasted); home() }, Modifier.across(), enabled = idle && pasted.isNotBlank()) { Text("Load this string") }
                }
            } } }
            val row: @Composable (String) -> Unit = { name ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PickButton(name, { c.loadSaved(name); home() }, Modifier.weight(1f), idle,
                        if (name == s.settingsName && !s.optionsChanged) "Loaded" else "${Words.TAP} to load")
                    OutlinedButton({ managing = name }, enabled = idle) { Text("More") }
                }
            }
            if (pc) item { Grid(330.dp) { s.saved.forEach { row(it) } } }
            else items(s.saved, key = { it }) { row(it) }
        }
    }

    managing?.let { name ->
        AlertDialog({ managing = null }, title = { Text(name) },
            confirmButton = { TextButton({ managing = null }) { Text("Cancel") } },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (Words.CAN_SHARE) PickButton("Share", { managing = null; c.shareSaved(name) }, Modifier.across())
                    PickButton("Export to a file", {
                        managing = null; exporting = name; export(SettingsStore.exportName(name))
                    }, Modifier.across())
                    PickButton("Rename", { managing = null; renaming = name }, Modifier.across())
                    PickButton("Delete", { managing = null; deleting = name }, Modifier.across())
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

/** Also used from the home screen. */
@Composable
internal fun SaveDialog(s: UiState, close: () -> Unit, save: (String) -> Unit) =
    NameDialog("Save the current options", s.settingsName?.takeIf { it in s.saved } ?: "",
        { n -> s.saved.firstOrNull { it.equals(n, true) }?.let { "This replaces $it" } }, blocked = false, close, ok = save)

@Composable
internal fun NameDialog(title: String, start: String, note: (String) -> String?, blocked: Boolean, close: () -> Unit,
                        validName: (String) -> Boolean = SettingsStore::validName, ok: (String) -> Unit) {
    // All selected, so typing replaces it.
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(start, TextRange(0, start.length))) }
    val text = field.text
    val message = note(text.trim())
    val valid = validName(text)
    val ready = valid && !(blocked && message != null)
    val pc = LocalPc.current
    val focus = remember { FocusRequester() }
    if (pc) LaunchedEffect(Unit) { // on a phone it would bring up the keyboard unasked
        withFrameNanos { } // the dialog is there from the next frame
        focus.requestFocus()
    }
    AlertDialog(close, title = { Text(title) },
        text = {
            OutlinedTextField(field, { field = it }, Modifier.focusRequester(focus), singleLine = true, label = { Text("Name") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (ready) ok(text.trim()) }),
                isError = text.isNotBlank() && !valid,
                supportingText = { Text(if (text.isNotBlank() && !valid) "That name is too long" else message ?: "") })
        },
        confirmButton = { TextButton({ ok(text.trim()) }, enabled = ready) { Text("OK") } },
        dismissButton = { TextButton(close) { Text("Cancel") } })
}
