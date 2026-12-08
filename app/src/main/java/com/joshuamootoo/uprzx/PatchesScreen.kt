/*
 * ROM patches (1.2.0): kept in the app for every game, applied in order to the open game before randomizing,
 * and the patched game can be saved without randomizing (Joshua's choice).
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
import androidx.compose.ui.unit.dp

const val PATCHES = "Patches"

internal fun sizeText(bytes: Long): String = when {
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / 1048576.0)
    bytes >= 1L shl 10 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes bytes"
}

@Composable
internal fun PatchesPage(s: UiState, c: Controller, idle: Boolean, modifier: Modifier, home: () -> Unit) {
    val rom = s.rom ?: return
    val applied = rom.patches
    var managing by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var exporting by rememberSaveable { mutableStateOf<String?>(null) }
    /** A patch tapped while others are applied: replace them, or go on top? */
    var choosing by rememberSaveable { mutableStateOf<String?>(null) }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) c.importPatch(it) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val name = exporting
        exporting = null
        if (uri != null && name != null) c.exportPatch(name, uri)
    }

    Column(modifier) {
        PageTitle(PATCHES, home)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Section(GameNames.shown(rom.name).title) {
                    if (applied.isEmpty()) Text("No patch: the game is used as it is.")
                    else {
                        Text(if (applied.size == 1) "Patched with:" else "Patched with, in this order:")
                        applied.forEachIndexed { i, name ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (applied.size == 1) name else "${i + 1}. $name", Modifier.weight(1f))
                                OutlinedButton({ c.setPatches(applied - name) }, enabled = idle) { Text("Remove") }
                            }
                        }
                        if (rom.hack != null) HackNote(rom.hack)
                        else Warning(if (!rom.randomizable) "The randomizer cannot read this patched game, so it cannot be randomized. " +
                            "You can still save it patched." else
                            "The randomizer was made for the original games. A ROM hack may fail to randomize, or come out broken in places.")
                        Button({ c.savePatched() }, Modifier.fillMaxWidth(), enabled = idle && s.folderName != null) {
                            Text("Save the patched game")
                        }
                        Text("Saves it to your output folder without randomizing it.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Section("Patches in the app") {
                    Button({ import.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = idle) { Text("Import a patch file") }
                    Text("IPS, UPS, BPS and xdelta patches. Most need a clean, unmodified ROM: the hack's readme says which version. " +
                        "If a hack has add-on patches, apply the main one first, then add the others on top. Only the first patch is " +
                        "checked against the ROM, as add-ons for the same hack do not match each other's checksums.",
                        style = MaterialTheme.typography.bodySmall)
                    if (s.patchList.isEmpty()) Text("No patches yet.")
                    Text("Patches are kept in the app and are deleted if you uninstall it.", style = MaterialTheme.typography.bodySmall)
                }
            }
            items(s.patchList, key = { it.name }) { p ->
                val on = p.name in applied
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PickButton(p.name, {
                        if (applied.isEmpty()) c.setPatches(listOf(p.name)) else choosing = p.name
                    }, Modifier.weight(1f), idle && !on,
                        heading = listOfNotNull(if (on) "Applied" else null, p.format?.label ?: "Unknown", sizeText(p.size),
                            p.game?.let { "last used with " + GameNames.shown(it).title }).joinToString(", "))
                    OutlinedButton({ managing = p.name }, enabled = idle) { Text("More") }
                }
            }
        }
    }

    choosing?.let { name ->
        AlertDialog({ choosing = null }, title = { Text(name) },
            text = { Text("The game already has ${applied.joinToString(" + ")}. Add this patch on top, or use it on its own?") },
            confirmButton = { TextButton({ choosing = null; c.setPatches(applied + name) }) { Text("Add on top") } },
            dismissButton = {
                Row {
                    TextButton({ choosing = null; c.setPatches(listOf(name)) }) { Text("Use on its own") }
                    TextButton({ choosing = null }) { Text("Cancel") }
                }
            })
    }
    managing?.let { name ->
        AlertDialog({ managing = null }, title = { Text(name) },
            confirmButton = { TextButton({ managing = null }) { Text("Cancel") } },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickButton("Share", { managing = null; c.sharePatch(name) }, Modifier.fillMaxWidth())
                    PickButton("Export to a file", {
                        managing = null; exporting = name; export.launch(c.patchExportName(name))
                    }, Modifier.fillMaxWidth())
                    PickButton("Rename", { managing = null; renaming = name }, Modifier.fillMaxWidth())
                    PickButton("Delete", { managing = null; deleting = name }, Modifier.fillMaxWidth())
                }
            })
    }
    deleting?.let { name ->
        AlertDialog({ deleting = null }, title = { Text("Delete $name?") },
            text = { Text("It is removed from the app. A game open with it stays patched until you close it.") },
            confirmButton = { TextButton({ deleting = null; c.deletePatch(name) }) { Text("Delete") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancel") } })
    }
    renaming?.let { name ->
        NameDialog("Rename", name, { n -> s.patchList.firstOrNull { it.name != name && it.name.equals(n, true) }?.let { "${it.name} already exists" } },
            blocked = true, { renaming = null }, PatchStore::validName) { renaming = null; c.renamePatch(name, it) }
    }
}
