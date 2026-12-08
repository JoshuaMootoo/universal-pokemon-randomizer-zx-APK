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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

    val drag = remember { Drag() }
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
                    val shown = drag.shown(draft)
                    shown.forEachIndexed { i, name ->
                        key(name) {
                            Row(Modifier.dragged(drag, name), verticalAlignment = Alignment.CenterVertically) {
                                DragHandle(drag, name, { draft }, true) { setDraft(it) }
                                Text("${i + 1}. $name", Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                TextButton({ move(i, -1) }, enabled = i > 0) { Text("Up") }
                                TextButton({ move(i, 1) }, enabled = i < draft.size - 1) { Text("Down") }
                                TextButton({ setDraft(draft - name) }) { Text("Remove") }
                            }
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
                    Text("Drag ≡, or use ▲ and ▼, to sort the patches in a group, for example in the order the hack's readme applies them. " +
                        "Ticked patches go into Patches to apply in that order.", style = MaterialTheme.typography.bodySmall)
                    if (s.patchList.isEmpty()) Text("No patches yet.")
                    Text("Patches are kept in the app and are deleted if you uninstall it.", style = MaterialTheme.typography.bodySmall)
                }
            }
            val row: @Composable (PatchStore.Entry, Int, List<PatchStore.Entry>) -> Unit = { p, i, mates ->
                PatchRow(p, p.name in draft, p.name in applied, idle, { on -> tick(p, on) },
                    up = if (i > 0) { { c.reorderPatch(p.name, -1) } } else null,
                    down = if (i < mates.size - 1) { { c.reorderPatch(p.name, 1) } } else null,
                    modifier = Modifier.dragged(drag, p.name),
                    handle = { DragHandle(drag, p.name, { mates.map { it.name } }, idle) { c.arrangePatches(it) } }) { managing = p.name }
            }
            // With no groups at all, the patches are listed on their own.
            if (s.patchGroups.isEmpty()) drag.shown(s.patchList).let { list ->
                itemsIndexed(list, key = { _, p -> "patch:" + p.name }) { i, p -> row(p, i, list) }
            }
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
                    val list = drag.shown(entries)
                    itemsIndexed(list, key = { _, p -> "patch:" + p.name }) { i, p -> row(p, i, list) }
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

/** One patch: the tick puts it in (or takes it out of) the list to apply; the handle and arrows move it within its group. */
@Composable
private fun PatchRow(p: PatchStore.Entry, ticked: Boolean, applied: Boolean, idle: Boolean, tick: (Boolean) -> Unit,
                     up: (() -> Unit)?, down: (() -> Unit)?, modifier: Modifier, handle: @Composable () -> Unit, more: () -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        handle()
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

/**
 * Drag to reorder (1.3.0, Joshua asked for it): one row at a time on the page. While a row is held, [order] is the
 * list as it will be when let go; the row follows the finger and swaps past a neighbour once over half of it.
 * Rows are assumed to be about the same height, which they are in these lists.
 */
private class Drag {
    var key by mutableStateOf<String?>(null)
    var offset by mutableFloatStateOf(0f)
    var order by mutableStateOf<List<String>>(emptyList())
    var height = 1f

    fun by(dy: Float) {
        offset += dy
        val k = key ?: return
        val i = order.indexOf(k)
        if (offset > height / 2 && i in 0 until order.size - 1) {
            order = order.toMutableList().also { it.add(i + 1, it.removeAt(i)) }
            offset -= height
        } else if (offset < -height / 2 && i > 0) {
            order = order.toMutableList().also { it.add(i - 1, it.removeAt(i)) }
            offset += height
        }
    }

    /** The list as shown: in the dragged order if the held row is in it. */
    fun shown(names: List<String>): List<String> =
        if (key != null && key in names && order.toSet() == names.toSet()) order else names

    @JvmName("shownEntries")
    fun shown(entries: List<PatchStore.Entry>): List<PatchStore.Entry> {
        val names = entries.map { it.name }
        val order = shown(names)
        if (order === names) return entries
        val by = entries.associateBy { it.name }
        return order.map { by.getValue(it) }
    }
}

private fun Modifier.dragged(d: Drag, key: String): Modifier =
    zIndex(if (d.key == key) 1f else 0f).graphicsLayer { translationY = if (d.key == key) d.offset else 0f }

/** Hold and drag to move the row. [done] gets the new order when let go, if it changed. */
@Composable
private fun DragHandle(d: Drag, key: String, order: () -> List<String>, enabled: Boolean, done: (List<String>) -> Unit) {
    val currentOrder by rememberUpdatedState(order)
    val currentDone by rememberUpdatedState(done)
    var rowHeight by remember { mutableFloatStateOf(1f) }
    Box(Modifier.size(40.dp, 48.dp).onGloballyPositioned { c -> c.parentLayoutCoordinates?.let { rowHeight = it.size.height.toFloat() } }
        .pointerInput(key, enabled) {
            if (!enabled) return@pointerInput
            fun end() {
                val before = currentOrder()
                val after = d.order
                d.key = null
                d.offset = 0f
                if (after != before && after.toSet() == before.toSet()) currentDone(after)
            }
            detectDragGestures(
                onDragStart = { d.order = currentOrder(); d.height = rowHeight; d.offset = 0f; d.key = key },
                onDragEnd = { end() }, onDragCancel = { end() }) { change, amount ->
                change.consume()
                d.by(amount.y)
            }
        }.semantics { contentDescription = "Drag to move" }, contentAlignment = Alignment.Center) {
        Text("≡", style = MaterialTheme.typography.titleLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline)
    }
}
