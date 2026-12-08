/*
 * ROM patches (1.2.0): kept in the app for every game, applied in order to the open game before randomizing,
 * and the patched game can be saved without randomizing (Joshua's choice).
 * 1.3.0: patches sorted into groups, and a list to tick patches into and put in order before applying them.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

const val PATCHES = "Patches"

internal fun sizeText(bytes: Long): String = when {
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / 1048576.0)
    bytes >= 1L shl 10 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes bytes"
}

private const val SEP = "\n"

@Composable
internal fun PatchesPage(s: UiState, c: Controller, idle: Boolean, modifier: Modifier, home: () -> Unit) {
    val rom = s.rom ?: return
    val applied = rom.patches
    // The list being put together: starts as what is applied, and starts again whenever that changes.
    var draftText by rememberSaveable(applied.joinToString(SEP)) { mutableStateOf(applied.joinToString(SEP)) }
    val known = s.patchList.map { it.name }.toSet()
    val draft = draftText.split(SEP).filter { it.isNotEmpty() && it in known }
    fun setDraft(list: List<String>) { draftText = list.joinToString(SEP) }
    /**
     * Ticking a patch adds it to the list in its group's order: just before the first listed patch of the same group
     * that comes after it there, otherwise at the end (1.3.0, Joshua: groups hold a hack's patches in order).
     */
    fun tick(p: PatchStore.Entry, on: Boolean) {
        if (!on) return setDraft(draft - p.name)
        val mates = s.patchList.filter { it.group == p.group }.map { it.name }
        val after = mates.drop(mates.indexOf(p.name) + 1).toSet()
        val at = draft.indexOfFirst { it in after }
        setDraft(if (at < 0) draft + p.name else draft.toMutableList().also { it.add(at, p.name) })
    }
    fun move(i: Int, by: Int) = setDraft(draft.toMutableList().also { val p = it.removeAt(i); it.add(i + by, p) })

    var managing by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var exporting by rememberSaveable { mutableStateOf<String?>(null) }
    var moving by rememberSaveable { mutableStateOf<String?>(null) }
    var groupMenu by rememberSaveable { mutableStateOf<String?>(null) }
    var renamingGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingGroup by rememberSaveable { mutableStateOf<String?>(null) }
    /** Not null while a new group is being named: "" for one made on its own, else the patch to put in it ("\n" = the import). */
    var naming by rememberSaveable { mutableStateOf<String?>(null) }
    var closed by rememberSaveable { mutableStateOf("") } // group names folded away, "\n"-joined
    val closedSet = closed.split(SEP).toSet()
    /** Files picked to import, waiting for a group. */
    var importing by remember { mutableStateOf<List<android.net.Uri>?>(null) }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) { if (s.patchGroups.isEmpty()) c.importPatches(it, null) else importing = it }
    }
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
                    Text(when {
                        applied.isEmpty() -> "No patch: the game is used as it is."
                        applied.size == 1 -> "Patched with ${applied[0]}."
                        else -> "Patched with, in this order: " + applied.joinToString(", then ") + "."
                    })
                    if (applied.isNotEmpty()) {
                        if (rom.hack != null) HackNote(rom.hack)
                        else Warning(if (!rom.randomizable) "The randomizer cannot read this patched game, so it cannot be randomized. " +
                            "You can still save it patched." else
                            "The randomizer was made for the original games. A ROM hack may fail to randomize, or come out broken in places.")
                        Button({ c.savePatched() }, Modifier.fillMaxWidth(), enabled = idle && s.folderName != null && draft == applied) {
                            Text("Save the patched game")
                        }
                        Text("Saves it to your output folder without randomizing it.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Section("Patches to apply") {
                    if (draft.isEmpty()) Text("Tick patches below to add them here.", style = MaterialTheme.typography.bodySmall)
                    else Text("They are applied from top to bottom. Put the hack's main patch first and its add-ons after it. " +
                        "Only the first one is checked against the ROM.", style = MaterialTheme.typography.bodySmall)
                    draft.forEachIndexed { i, name ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}. $name", Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            TextButton({ move(i, -1) }, enabled = i > 0) { Text("Up") }
                            TextButton({ move(i, 1) }, enabled = i < draft.size - 1) { Text("Down") }
                            TextButton({ setDraft(draft - name) }) { Text("Remove") }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ c.setPatches(draft) }, Modifier.weight(1f), enabled = idle && draft != applied) {
                            Text(if (draft.isEmpty()) "Remove all patches" else "Apply")
                        }
                        OutlinedButton({ setDraft(applied) }, Modifier.weight(1f), enabled = draft != applied) { Text("Undo changes") }
                    }
                    if (draft != applied && draft.isNotEmpty()) Text("Not applied yet.", style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                Section("Patches in the app") {
                    Button({ import.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = idle) { Text("Import patch files") }
                    OutlinedButton({ naming = "" }, Modifier.fillMaxWidth(), enabled = idle) { Text("New group") }
                    Text("IPS, UPS, BPS and xdelta patches. You can pick several files at once. Most need a clean, unmodified ROM: " +
                        "the hack's readme says which version.", style = MaterialTheme.typography.bodySmall)
                    Text("▲ and ▼ sort the patches in a group, for example in the order the hack's readme applies them. " +
                        "Ticked patches go into Patches to apply in that order.", style = MaterialTheme.typography.bodySmall)
                    if (s.patchList.isEmpty()) Text("No patches yet.")
                    Text("Patches are kept in the app and are deleted if you uninstall it.", style = MaterialTheme.typography.bodySmall)
                }
            }
            val row: @Composable (PatchStore.Entry, Int, Int) -> Unit = { p, i, n ->
                PatchRow(p, p.name in draft, p.name in applied, idle, { on -> tick(p, on) },
                    up = if (i > 0) { { c.reorderPatch(p.name, -1) } } else null,
                    down = if (i < n - 1) { { c.reorderPatch(p.name, 1) } } else null) { managing = p.name }
            }
            // With no groups at all, the patches are listed on their own.
            if (s.patchGroups.isEmpty()) itemsIndexed(s.patchList, key = { _, p -> "patch:" + p.name }) { i, p -> row(p, i, s.patchList.size) }
            val sections = s.patchGroups.map { g -> g to s.patchList.filter { it.group == g } } +
                listOf<Pair<String?, List<PatchStore.Entry>>>(null to s.patchList.filter { it.group == null || it.group !in s.patchGroups })
            if (s.patchGroups.isNotEmpty()) sections.forEach { (group, entries) ->
                if (group == null && entries.isEmpty()) return@forEach
                val key = group ?: SEP
                val open = key !in closedSet
                item(key = "group:$key") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ closed = (if (open) closedSet + key else closedSet - key).filter { it.isNotEmpty() }.joinToString(SEP) },
                            Modifier.weight(1f)) {
                            Text((if (open) "▾ " else "▸ ") + (group ?: "No group") + " (${entries.size})", Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.titleMedium)
                        }
                        if (group != null) OutlinedButton({ groupMenu = group }, enabled = idle) { Text("Group") }
                    }
                }
                if (open) {
                    if (entries.isEmpty()) item(key = "empty:$key") {
                        Text("Empty. Import patches into it, or use a patch's More, then Move to a group.", style = MaterialTheme.typography.bodySmall)
                    }
                    itemsIndexed(entries, key = { _, p -> "patch:" + p.name }) { i, p -> row(p, i, entries.size) }
                }
            }
        }
    }

    importing?.let { uris ->
        AlertDialog({ importing = null }, title = { Text(if (uris.size == 1) "Import 1 patch" else "Import ${uris.size} patches") },
            confirmButton = { TextButton({ importing = null }) { Text("Cancel") } },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Put it in a group?")
                    s.patchGroups.forEach { g -> PickButton(g, { importing = null; c.importPatches(uris, g) }, Modifier.fillMaxWidth()) }
                    PickButton("New group", { naming = SEP }, Modifier.fillMaxWidth())
                    PickButton("No group", { importing = null; c.importPatches(uris, null) }, Modifier.fillMaxWidth())
                }
            })
    }
    managing?.let { name ->
        AlertDialog({ managing = null }, title = { Text(name) },
            confirmButton = { TextButton({ managing = null }) { Text("Cancel") } },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickButton("Move to a group", { managing = null; moving = name }, Modifier.fillMaxWidth())
                    PickButton("Share", { managing = null; c.sharePatch(name) }, Modifier.fillMaxWidth())
                    PickButton("Export to a file", {
                        managing = null; exporting = name; export.launch(c.patchExportName(name))
                    }, Modifier.fillMaxWidth())
                    PickButton("Rename", { managing = null; renaming = name }, Modifier.fillMaxWidth())
                    PickButton("Delete", { managing = null; deleting = name }, Modifier.fillMaxWidth())
                }
            })
    }
    moving?.let { name ->
        val now = s.patchList.firstOrNull { it.name == name }?.group
        AlertDialog({ moving = null }, title = { Text("Move $name") },
            confirmButton = { TextButton({ moving = null }) { Text("Cancel") } },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.patchGroups.forEach { g ->
                        PickButton(g, { moving = null; c.movePatch(name, g) }, Modifier.fillMaxWidth(), enabled = g != now)
                    }
                    PickButton("New group", { naming = name; moving = null }, Modifier.fillMaxWidth())
                    PickButton("No group", { moving = null; c.movePatch(name, null) }, Modifier.fillMaxWidth(), enabled = now != null)
                }
            })
    }
    groupMenu?.let { g ->
        AlertDialog({ groupMenu = null }, title = { Text(g) },
            confirmButton = { TextButton({ groupMenu = null }) { Text("Cancel") } },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickButton("Add all to Patches to apply, in order", {
                        groupMenu = null; setDraft(draft + s.patchList.filter { it.group == g && it.name !in draft }.map { it.name })
                    }, Modifier.fillMaxWidth())
                    PickButton("Rename", { groupMenu = null; renamingGroup = g }, Modifier.fillMaxWidth())
                    PickButton("Delete", { groupMenu = null; deletingGroup = g }, Modifier.fillMaxWidth())
                }
            })
    }
    deletingGroup?.let { g ->
        AlertDialog({ deletingGroup = null }, title = { Text("Delete the group $g?") },
            text = { Text("Only the group goes. Its patches stay in the app, under No group.") },
            confirmButton = { TextButton({ deletingGroup = null; c.deletePatchGroup(g) }) { Text("Delete") } },
            dismissButton = { TextButton({ deletingGroup = null }) { Text("Cancel") } })
    }
    val groupTaken = { from: String?, n: String -> s.patchGroups.firstOrNull { it != from && it.equals(n, true) }?.let { "$it already exists" } }
    renamingGroup?.let { g ->
        NameDialog("Rename the group", g, { n -> groupTaken(g, n) }, blocked = true, { renamingGroup = null }, PatchStore::validName) {
            renamingGroup = null; c.renamePatchGroup(g, it)
        }
    }
    naming?.let { what ->
        NameDialog("New group", "", { n -> groupTaken(null, n) }, blocked = true, { naming = null }, PatchStore::validName) { n ->
            naming = null
            when (what) {
                "" -> c.createPatchGroup(n)
                SEP -> { val uris = importing; importing = null; if (uris != null) c.importPatches(uris, n) }
                else -> c.movePatch(what, n)
            }
        }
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

/** One patch: the tick puts it in (or takes it out of) the list to apply; the arrows move it within its group. */
@Composable
private fun PatchRow(p: PatchStore.Entry, ticked: Boolean, applied: Boolean, idle: Boolean, tick: (Boolean) -> Unit,
                     up: (() -> Unit)?, down: (() -> Unit)?, more: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(ticked, tick)
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(p.name, style = MaterialTheme.typography.bodyLarge)
            Text(listOfNotNull(if (applied) "Applied" else null, p.format?.label ?: "Unknown", sizeText(p.size),
                p.game?.let { "last used with " + GameNames.shown(it).title }).joinToString(", "), style = MaterialTheme.typography.bodySmall)
        }
        Column {
            TextButton({ up?.invoke() }, enabled = idle && up != null, contentPadding = PaddingValues(0.dp)) { Text("▲") }
            TextButton({ down?.invoke() }, enabled = idle && down != null, contentPadding = PaddingValues(0.dp)) { Text("▼") }
        }
        OutlinedButton(more, enabled = idle) { Text("More") }
    }
}
