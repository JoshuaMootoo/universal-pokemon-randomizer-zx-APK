/*
 * ROM patches (1.2.0): kept in the app for every game, applied in order to the open game before randomizing,
 * and the patched game can be saved without randomizing (Joshua's choice).
 * 1.3.0: patches sorted into groups shown as drop-downs like the option categories, and a list to tick patches into
 * and put in order before applying them. Patches are reordered by holding and dragging (Joshua).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

const val PATCHES = "Patches"

internal fun sizeText(bytes: Long): String = when {
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / 1048576.0)
    bytes >= 1L shl 10 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes bytes"
}

private const val SEP = "\n"
/** Keys of the rows that can be dragged: the list to apply, and the patches of a group. */
private const val DRAFT = "draft:"
private const val PATCH = "patch:"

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
    /** The one group open, like the option categories (Joshua): its name, SEP for "No group", null for none. */
    var openGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf(false) } // scroll only after a tap, not when coming back to the page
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

    // The patch lists, in the order they are shown: with no groups at all, every patch in one list.
    val sections: List<Pair<String?, List<PatchStore.Entry>>> =
        if (s.patchGroups.isEmpty()) emptyList()
        else s.patchGroups.map { g -> g to s.patchList.filter { it.group == g } } +
            listOf<Pair<String?, List<PatchStore.Entry>>>(null to s.patchList.filter { it.group == null || it.group !in s.patchGroups })
                .filter { it.second.isNotEmpty() }
    val byName = s.patchList.associateBy { it.name }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val drag = remember { Reorder(listState, scope) }
    drag.lists = {
        listOf(draft.map { DRAFT + it }) + (if (s.patchGroups.isEmpty()) listOf(s.patchList) else sections.map { it.second })
            .map { l -> l.map { PATCH + it.name } }
    }
    drag.canDrag = { k -> k.startsWith(DRAFT) || idle }
    drag.done = { keys ->
        if (keys.first().startsWith(DRAFT)) setDraft(keys.map { it.removePrefix(DRAFT) })
        else c.arrangePatches(keys.map { it.removePrefix(PATCH) })
    }
    LaunchedEffect(s.patchList, draftText) { drag.settled = null }
    LaunchedEffect(openGroup) {
        // The group opened goes to the top of the screen, as the option categories do (Joshua). Rows before it:
        // the game, the "Patches to apply" title, its rows and buttons, the library card, then one row per closed group.
        val at = sections.indexOfFirst { (it.first ?: SEP) == openGroup }
        if (opened && at >= 0) {
            withFrameNanos { }
            listState.animateScrollToItem(4 + draft.size + at + if (s.unsortedPatches.isEmpty()) 0 else 1)
        }
    }

    Column(modifier) {
        PageTitle(PATCHES, home)
        LazyColumn(Modifier.weight(1f).pointerInput(Unit) {
            // Hold anywhere on a patch, then drag it.
            detectDragGesturesAfterLongPress(
                onDragStart = { if (drag.start(it.y)) haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                onDrag = { change, amount -> if (drag.key != null) { change.consume(); drag.drag(amount.y) } },
                onDragEnd = { drag.end() }, onDragCancel = { drag.end() })
        }, listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "game") {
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
            if (s.unsortedPatches.isNotEmpty()) item(key = "unsorted") {
                Section("Patches from an older version") {
                    Text("Patches now belong to a game, like saved settings. These were never used with a game, so the app " +
                        "does not know which one they are for: " + s.unsortedPatches.joinToString(", ") + ".")
                    Button({ c.adoptOldPatches() }, Modifier.fillMaxWidth(), enabled = idle) {
                        Text("They are for " + GameNames.shown(rom.name).title)
                    }
                    Text("Otherwise open their game and choose this there. Until then they are not shown in any game.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "draftTitle") {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Patches to apply", style = MaterialTheme.typography.titleMedium)
                    Text(if (draft.isEmpty()) "Tick patches below to add them here."
                        else "Applied from top to bottom: the hack's main patch first, then its add-ons. Hold a patch and drag it " +
                            "to change the order. Only the first one is checked against the ROM.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            val shownDraft = drag.shown(draft.map { DRAFT + it })
            itemsIndexed(shownDraft, key = { _, k -> k }) { i, k ->
                val name = k.removePrefix(DRAFT)
                DraftRow(i + 1, name, drag, k, Modifier.dragged(drag, k)) { setDraft(draft - name) }
            }
            item(key = "draftButtons") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ c.setPatches(draft) }, Modifier.weight(1f), enabled = idle && draft != applied) {
                            Text(if (draft.isEmpty()) "Remove all patches" else "Apply")
                        }
                        OutlinedButton({ setDraft(applied) }, Modifier.weight(1f), enabled = draft != applied) { Text("Undo changes") }
                    }
                    if (draft != applied && draft.isNotEmpty()) Text("Not applied yet.", style = MaterialTheme.typography.bodySmall)
                }
            }
            item(key = "library") {
                Section("Patches for " + GameNames.shown(rom.name).title) {
                    Button({ import.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = idle) { Text("Import patch files") }
                    OutlinedButton({ naming = "" }, Modifier.fillMaxWidth(), enabled = idle) { Text("New group") }
                    Text("IPS, UPS, BPS and xdelta patches. You can pick several files at once. Most need a clean, unmodified ROM: " +
                        "the hack's readme says which version.", style = MaterialTheme.typography.bodySmall)
                    Text("Hold a patch and drag it to sort a group, for example in the order the hack's readme applies them. " +
                        "Ticked patches go into Patches to apply in that order.", style = MaterialTheme.typography.bodySmall)
                    if (s.patchList.isEmpty()) Text("No patches yet.")
                    Text("Each game has its own patches and groups, like saved settings. They are kept in the app and are deleted " +
                        "if you uninstall it.", style = MaterialTheme.typography.bodySmall)
                }
            }
            val row: @Composable (PatchStore.Entry) -> Unit = { p ->
                PatchRow(p, p.name in draft, p.name in applied, idle, drag, PATCH + p.name, { on -> tick(p, on) },
                    Modifier.dragged(drag, PATCH + p.name)) { managing = p.name }
            }
            if (s.patchGroups.isEmpty()) {
                items(drag.shown(s.patchList.map { PATCH + it.name }), key = { it }) { k -> byName[k.removePrefix(PATCH)]?.let { row(it) } }
            }
            sections.forEach { (group, entries) ->
                val key = group ?: SEP
                val open = key == openGroup
                item(key = "group:$key") {
                    PickButton(group ?: "No group", { opened = true; openGroup = if (open) null else key },
                        Modifier.fillMaxWidth().semantics { stateDescription = if (open) "Open" else "Closed" },
                        heading = if (entries.size == 1) "1 patch" else "${entries.size} patches", arrow = if (open) "▲" else "▼")
                }
                if (open) {
                    if (group != null) item(key = "groupMenu:$key") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ setDraft(draft + entries.map { it.name }.filter { it !in draft }) }, Modifier.weight(1f),
                                enabled = entries.any { it.name !in draft }) { Text("Tick all") }
                            OutlinedButton({ groupMenu = group }, Modifier.weight(1f), enabled = idle) { Text("Group options") }
                        }
                    }
                    if (entries.isEmpty()) item(key = "empty:$key") {
                        Text("Empty. Import patches into it, or use a patch's ⋮ menu, then Move to a group.", style = MaterialTheme.typography.bodySmall)
                    }
                    items(drag.shown(entries.map { PATCH + it.name }), key = { it }) { k -> byName[k.removePrefix(PATCH)]?.let { row(it) } }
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


/** A row of Patches to apply: its place, its name, and a button to take it out. */
@Composable
private fun DraftRow(number: Int, name: String, drag: Reorder, key: String, modifier: Modifier, remove: () -> Unit) {
    val held = drag.key == key
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline), shadowElevation = if (held) 8.dp else 0.dp) {
        Row(Modifier.padding(start = 4.dp, end = 4.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            DragHandle(drag, key, true)
            Box(Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                Text("$number", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
            }
            Text(name, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            TextButton(remove) { Text("Remove") }
        }
    }
}

/** One patch: the tick puts it in (or takes it out of) the list to apply; hold and drag to move it in its group. */
@Composable
private fun PatchRow(p: PatchStore.Entry, ticked: Boolean, applied: Boolean, idle: Boolean, drag: Reorder, key: String,
                     tick: (Boolean) -> Unit, modifier: Modifier, more: () -> Unit) {
    val held = drag.key == key
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline), shadowElevation = if (held) 8.dp else 0.dp) {
        Row(Modifier.padding(start = 4.dp, end = 4.dp).heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
            DragHandle(drag, key, idle)
            Checkbox(ticked, tick)
            Column(Modifier.weight(1f).padding(vertical = 8.dp, horizontal = 4.dp)) {
                Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(if (applied) "Applied" else null, p.format?.label ?: "Unknown", sizeText(p.size)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(more, enabled = idle, modifier = Modifier.semantics { contentDescription = "More for ${p.name}" }) {
                Text("⋮", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

/**
 * Drag to reorder (1.3.0, Joshua). The gesture belongs to the whole list (hold a row, or drag its handle straight
 * away), not to the row, so it carries on while the row changes place. While a row is held, [order] is its list as it
 * will be when let go; the row follows the finger and swaps with a neighbour once its middle is over it.
 */
private class Reorder(val state: LazyListState, val scope: CoroutineScope) {
    var key by mutableStateOf<String?>(null)
    var order by mutableStateOf<List<String>?>(null)
    /** The order just let go of, shown until the saved one arrives, so the row does not jump back meanwhile. */
    var settled by mutableStateOf<List<String>?>(null)
    var moved by mutableFloatStateOf(0f)
    private var startTop = 0f
    private var before: List<String> = emptyList()
    var lists: () -> List<List<String>> = { emptyList() }
    var canDrag: (String) -> Boolean = { true }
    var done: (List<String>) -> Unit = {}

    private fun item(k: String) = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == k }

    /** [y]: the finger, from the top of the list. */
    fun start(y: Float): Boolean {
        val at = y + state.layoutInfo.viewportStartOffset
        val hit = state.layoutInfo.visibleItemsInfo.firstOrNull { at >= it.offset && at < it.offset + it.size } ?: return false
        return startKey(hit.key as? String ?: return false)
    }

    fun startKey(k: String): Boolean {
        if (key != null || !canDrag(k)) return false
        val list = lists().firstOrNull { k in it } ?: return false
        val hit = item(k) ?: return false
        if (list.size < 2) return false
        before = list
        order = list
        moved = 0f
        startTop = hit.offset.toFloat()
        key = k
        return true
    }

    fun drag(dy: Float) {
        val k = key ?: return
        val list = order ?: return
        moved += dy
        val me = item(k) ?: return
        val mid = startTop + moved + me.size / 2f
        val target = state.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != k && it.key in list && mid > it.offset && mid < it.offset + it.size
        }
        if (target != null) {
            val first = state.firstVisibleItemIndex
            order = list.toMutableList().apply { add(list.indexOf(target.key as String), removeAt(list.indexOf(k))) }
            // Keep the list still when the first visible row is the one moving (LazyColumn would follow it).
            if (first == me.index || first == target.index) {
                val offset = state.firstVisibleItemScrollOffset
                scope.launch { state.scrollToItem(first, offset) }
            }
        }
        // Near the top or bottom edge, scroll so the row can go further.
        val top = startTop + moved
        val info = state.layoutInfo
        val below = top + me.size - info.viewportEndOffset
        val above = info.viewportStartOffset - top
        val by = when {
            below > 0 -> minOf(below, 60f)
            above > 0 -> -minOf(above, 60f)
            else -> 0f
        }
        if (by != 0f) scope.launch { state.scrollBy(by) }
    }

    fun end() {
        val now = order
        val wasBefore = before
        key = null
        order = null
        moved = 0f
        if (now != null && now != wasBefore) {
            settled = now
            done(now)
        }
    }

    /** Where the held row is drawn, from its place in the list. */
    fun offset(k: String): Float = if (k != key) 0f else item(k)?.let { startTop + moved - it.offset } ?: 0f

    /** The list as shown: in the dragged order while its row is held, or just after. */
    fun shown(keys: List<String>): List<String> {
        val o = order ?: settled ?: return keys
        return if (o.size == keys.size && o.toSet() == keys.toSet()) o else keys
    }
}

private fun Modifier.dragged(d: Reorder, key: String): Modifier =
    zIndex(if (d.key == key) 1f else 0f).graphicsLayer {
        translationY = d.offset(key)
        val s = if (d.key == key) 1.02f else 1f
        scaleX = s
        scaleY = s
    }

/** The ≡ handle: dragging it moves the row straight away, without holding first. */
@Composable
private fun DragHandle(d: Reorder, key: String, enabled: Boolean) {
    val haptic = LocalHapticFeedback.current
    Box(Modifier.size(40.dp, 56.dp).pointerInput(key) {
        detectDragGestures(
            onDragStart = { if (d.startKey(key)) haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
            onDragEnd = { d.end() }, onDragCancel = { d.end() }) { change, amount ->
            if (d.key == key) { change.consume(); d.drag(amount.y) }
        }
    }.semantics { contentDescription = "Drag to move" }, contentAlignment = Alignment.Center) {
        Text("≡", style = MaterialTheme.typography.headlineSmall,
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline)
    }
}
