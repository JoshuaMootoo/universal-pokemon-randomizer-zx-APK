/*
 * Pages behind the settings cog (custom names, batch, about) and the premade seed page.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import uprzx.core.CustomNames
import uprzx.core.Engine

const val NAMES = "Custom names"
const val BATCH = "Batch randomizing"
const val ABOUT = "About"
const val LICENCE = "Licence"
const val THIRD_PARTY = "Other people's work"
const val PRESET = "Premade seed"

/** Pages that do not need an open game. */
val APP_PAGES = setOf(APP_SETTINGS, NAMES, BATCH, ABOUT, LICENCE, THIRD_PARTY, PRESET)

/** Where Back goes. */
fun parentOf(page: String) = when (page) {
    NAMES, BATCH, ABOUT -> APP_SETTINGS
    LICENCE, THIRD_PARTY -> ABOUT
    else -> ""
}

/** The page's title, and Back where the main screen has the cog (Joshua's request), the same on every page. */
@Composable
internal fun PageTitle(title: String, back: () -> Unit) =
    HeaderBar(title) { OutlinedButton(back) { Text("Back") } }

@Composable
internal fun Switchable(label: String, on: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = rowHeight()).toggleable(on, enabled, Role.Switch) { change(it) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp))
        Switch(on, null, enabled = enabled)
    }

@Composable
internal fun ScrollPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(LocalSide.current, 16.dp), Arrangement.spacedBy(12.dp), content = content)
        Scrollbar(scroll, Modifier.align(Alignment.CenterEnd))
    }
}

/** The same for long lists. [listModifier] is for the list itself. */
@Composable
internal fun ScrollList(modifier: Modifier, listModifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(),
                        /** In a wide PC window: a page that is one list has it in the middle. */ narrow: Boolean = false,
                        verticalArrangement: Arrangement.Vertical, content: LazyListScope.() -> Unit) = BoxWithConstraints(modifier) {
    val side = if (narrow && LocalPc.current) maxOf(LocalSide.current, (maxWidth - WIDEST_LIST) / 2) else LocalSide.current
    LazyColumn(listModifier.fillMaxSize(), state, PaddingValues(side, 16.dp), verticalArrangement = verticalArrangement, content = content)
    Scrollbar(state, Modifier.align(Alignment.CenterEnd))
}

@Composable
internal fun NamesPage(s: UiState, c: Controller, idle: Boolean, modifier: Modifier, back: () -> Unit) {
    val draft = c.names
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var resetting by rememberSaveable { mutableStateOf(false) }
    val import = rememberOpenFile(c::importNames)
    val export = rememberSaveFile { if (it != null) c.exportNames(it) }
    LaunchedEffect(idle, draft.loaded) { if (idle && !draft.loaded) c.loadNames() }
    fun leave() { if (draft.changed) leaving = true else back() }
    BackHandler { leave() }

    Column(modifier.imePadding()) {
        PageTitle(NAMES, ::leave)
        ScrollPage {
            s.notice?.let { Section("Notice") { Text(it); OutlinedButton({ c.dismissNotice() }) { Text("OK") } } }
            Text("Used by options such as Randomize Trainer Names. Write one name per line.")
            Tiles(340.dp) {
            Section("List") {
                CustomNames.TITLE_KEYS.forEachIndexed { i, key ->
                    Choice(Engine.bundle().getString(key), tab == i, null) { tab = i }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(draft.texts[tab].value, { draft.texts[tab].value = it; draft.changed = true },
                Modifier.fillMaxWidth().heightIn(min = 160.dp), enabled = idle && draft.loaded,
                label = { Text(Engine.bundle().getString(CustomNames.TITLE_KEYS[tab])) }, minLines = 6, maxLines = 14,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false)) // names are not dictionary words
            Button({ c.saveNames() }, Modifier.across(), enabled = idle && draft.changed) { Text("Save names") }
            }
            Section("Names file") {
                Text("The same customnames.rncn file ${Words.ORIGINAL} uses.", style = MaterialTheme.typography.bodySmall)
                Buttons {
                    Button(import, Modifier.across(), enabled = idle) { Text("Import a names file") }
                    Button({ export("customnames.rncn") }, Modifier.across(), enabled = idle && !draft.changed) {
                        Text(if (draft.changed) "Save the names to export them" else "Export the names file")
                    }
                    OutlinedButton({ resetting = true }, enabled = idle) { Text("Back to the original names") }
                }
            }
            }
        }
    }
    if (leaving) AlertDialog({ leaving = false }, title = { Text("Save your changes?") },
        text = { Text("You have changed the custom names without saving them.") },
        confirmButton = { TextButton({ leaving = false; c.saveNames(); back() }, enabled = idle) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton({ leaving = false; draft.changed = false; draft.loaded = false; back() }) { Text("Don't save") }
                TextButton({ leaving = false }) { Text("Cancel") }
            }
        })
    if (resetting) AlertDialog({ resetting = false }, title = { Text("Back to the original names?") },
        text = { Text("This deletes your own names. It cannot be undone.") },
        confirmButton = { TextButton({ resetting = false; c.resetNames() }) { Text("Delete my names") } },
        dismissButton = { TextButton({ resetting = false }) { Text("Cancel") } })
}

@Composable
internal fun BatchPage(s: UiState, c: Controller, idle: Boolean, modifier: Modifier, back: () -> Unit) {
    var count by rememberSaveable { mutableStateOf(s.batch.count.toString()) }
    // The starting index moves on by itself after a batch, so it is read again then.
    var start by rememberSaveable(s.batch.start) { mutableStateOf(s.batch.start.toString()) }
    var prefix by rememberSaveable { mutableStateOf(s.batch.prefix) }
    val on = idle && s.batch.enabled
    fun set(b: BatchSettings) = c.setBatch(b)
    Column(modifier.imePadding()) {
        PageTitle(BATCH, back)
        ScrollPage {
            Text("Makes several randomized games in one go, each with its own random seed and the same options.")
            Section(BATCH) {
                Switchable("Make several games", s.batch.enabled, idle) { set(s.batch.copy(enabled = it)) }
                Tiles(260.dp) {
                NumberField("Number of games", count, on, BatchSettings.parseCount(count) == null) {
                    count = it
                    BatchSettings.parseCount(it)?.let { n -> set(s.batch.copy(count = n)) }
                }
                NumberField("Starting number", start, on, BatchSettings.parseStart(start) == null) {
                    start = it
                    BatchSettings.parseStart(it)?.let { n -> set(s.batch.copy(start = n)) }
                }
                OutlinedTextField(prefix, { prefix = it; if (BatchSettings.validPrefix(it)) set(s.batch.copy(prefix = it)) },
                    Modifier.fillMaxWidth(), enabled = on, singleLine = true, label = { Text("File name starts with") },
                    isError = !BatchSettings.validPrefix(prefix),
                    supportingText = { Text("For example ${s.batch.name(s.batch.start)}, ${s.batch.name(s.batch.start + 1L)}") })
                }
                Switchable("Save a log for each game", s.batch.logs, on) { set(s.batch.copy(logs = it)) }
                Switchable("Move the starting number on after a batch", s.batch.advance, on) { set(s.batch.copy(advance = it)) }
            }
            Text("The games go to your output folder. The seed box is not used. Race mode and batch cannot be used together.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, enabled: Boolean, bad: Boolean, change: (String) -> Unit) =
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), enabled = enabled, singleLine = true, label = { Text(label) }, isError = bad,
        supportingText = { if (bad) Text("Not a valid number, so it was not kept") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

@Composable
internal fun AboutPage(version: String, modifier: Modifier, back: () -> Unit, go: (String) -> Unit) = Column(modifier) {
    PageTitle(ABOUT, back)
    ScrollPage {
        Tiles(340.dp) {
        Section(Words.APP) { Text("Version $version") }
        Section("Credits") {
            Text("Built on Universal Pokemon Randomizer ZX by Ajarmar and contributors, which continues the Universal Pokemon " +
                "Randomizer by Dabomstew. This ${Words.VERSION_OF} is not made or endorsed by them.")
            Text("Built with Claude Code.")
        }
        Section("Licence") {
            Text("Free software under the GNU General Public License, version 3 or later. It comes with no warranty. The source code " +
                "is at github.com/JoshuaMootoo/universal-pokemon-randomizer-zx-APK.")
            Buttons {
                PickButton(LICENCE, { go(LICENCE) }, Modifier.across(), heading = "The whole text")
                PickButton(THIRD_PARTY, { go(THIRD_PARTY) }, Modifier.across(), heading = "Credits and licences")
            }
        }
        Section("Privacy") { Text("No ads, no accounts, no tracking. ${Words.NO_INTERNET}") }
        }
        Text("Pokemon is a trademark of Nintendo, Creatures Inc. and GAME FREAK inc. This app is not affiliated with them.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun LicencePage(page: String, modifier: Modifier, back: () -> Unit) = Column(modifier) {
    val parts = remember(page) { Licences.paragraphs(Licences.text(page)) }
    PageTitle(page, back)
    ScrollList(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(parts) { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

/** First start: the app's own folders with one OK (Joshua, 1.5.0), or folders the user chooses. Changed later in App settings. */
@Composable
internal fun WelcomePage(s: UiState, idle: Boolean, modifier: Modifier, setUp: () -> Unit, choose: () -> Unit, chooseRoms: () -> Unit, done: () -> Unit) = Column(modifier) {
    HeaderBar("Welcome to ${Words.APP}") {}
    ScrollPage {
        Tiles(400.dp) {
        Section("Set up your folders") {
            Text(Words.HOME_IN)
            Text("${DefaultFolder.ROMS.folder}: put your games here.\n${DefaultFolder.OUTPUT.folder}: randomized games are saved here.\n" +
                "${DefaultFolder.PATCHES.folder}: ROM patches, with a folder for each game.")
            if (Words.HOME_ASKS.isNotEmpty()) Text(Words.HOME_ASKS)
            Button(setUp, Modifier.across().heightIn(min = if (LocalPc.current) 0.dp else 56.dp), enabled = idle) { Text("Set up the $DEFAULT_HOME folder") }
        }
        Section("Or choose your own") {
            Text("Your games, if you already have a folder with them. The app only reads it.")
            s.romsFolderName?.let { Text("Chosen: $it", style = MaterialTheme.typography.titleSmall) }
            OutlinedButton(chooseRoms, Modifier.across(), enabled = idle) { Text(if (s.romsFolderName == null) "Choose ROMs folder" else "Change ROMs folder") }
            Text("Where randomized games are saved. The app can change everything in that folder, so use one that is just for this.")
            OutlinedButton(choose, Modifier.across(), enabled = idle) { Text("Choose output folder") }
            Text("You can change every folder later in App settings, behind the cog.", style = MaterialTheme.typography.bodySmall)
        }
        }
        Button(done, Modifier.across().heightIn(min = if (LocalPc.current) 0.dp else 56.dp)) { Text("Skip for now") }
        Text("You need your own games. No ROMs are included, and the app never goes online.", style = MaterialTheme.typography.bodySmall)
    }
}

/** The games in the ROMs folder (Joshua, 1.1.0): tap to open, or open with saved settings from the drop-down. */
@Composable
internal fun GamesList(s: UiState, c: Controller, idle: Boolean, headings: MutableMap<Int, LayoutCoordinates>) = Section("Your games") {
    Text("In ${s.romsFolderName}", style = MaterialTheme.typography.bodySmall)
    if (s.library.isEmpty() && !s.libraryScanning) Text("No games here yet. Copy your games into ${s.romsFolderName} with " +
        "${Words.EXPLORER}, then come back.")
    // Grouped by generation (Joshua), in release order; files that are not games last.
    s.library.groupBy { it.game?.generation }.forEach { (gen, games) ->
        Text(if (gen == null) "Not recognised" else "Generation $gen",
            Modifier.onGloballyPositioned { headings[gen ?: 0] = it }.padding(top = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Grid(330.dp) { games.forEach { g -> key(g.uri.key) { GameRow(g, c, idle) } } }
    }
}

/** Above the games list, outside its scrolling, so it stays at the top (Joshua): a game from elsewhere, and Refresh. */
@Composable
internal fun GamesBar(s: UiState, c: Controller, idle: Boolean, pickFile: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(start = LocalSide.current, end = LocalSide.current, top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Button(pickFile, if (LocalFlow.current) Modifier else Modifier.weight(1f), enabled = idle) { Text("Open a file from somewhere else") }
        OutlinedButton({ c.scanLibrary() }, enabled = !s.libraryScanning) { Text(if (s.libraryScanning) "Looking..." else "Refresh") }
    }

@Composable
private fun GameRow(g: LibraryGame, c: Controller, idle: Boolean) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        val shown = g.game?.let { GameNames.shown(it.name) }
        PickButton(shown?.title ?: g.fileName, { c.openFromLibrary(g, null) }, Modifier.weight(1f), idle,
            heading = if (shown == null) "Not recognised: ${g.fileName}" else listOf(shown.details, g.folder).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { null },
            icon = g.game?.let { { Cartridge(it.name, it.generation) } })
        Box {
            val n = g.saved.size
            // The number of saved settings; greyed out at 0 (Joshua).
            OutlinedButton({ menu = true }, Modifier.padding(start = 8.dp).semantics {
                contentDescription = if (n == 0) "No saved settings" else "$n saved settings, choose one"
            }, enabled = idle && n > 0) { Text("$n"); Arrow("▼") }
            DropdownMenu(menu, { menu = false }) {
                g.saved.forEach { name -> DropdownMenuItem({ Text(name) }, { menu = false; c.openFromLibrary(g, name) }) }
            }
        }
    }
}

@Composable
internal fun PresetPage(c: Controller, idle: Boolean, modifier: Modifier, back: () -> Unit) {
    var seed by rememberSaveable { mutableStateOf("") }
    var config by rememberSaveable { mutableStateOf("") }
    val pick = rememberOpenFile { c.choosePreset(it, back) }
    Column(modifier.imePadding()) {
        PageTitle(PRESET, back)
        ScrollPage {
            Text("Makes exactly the same game as someone else, from the preset file or the seed and settings they gave you.")
            Tiles(340.dp) {
            Section("Preset file") {
                Button(pick, Modifier.across(), enabled = idle) { Text("Choose a preset file (.rndp)") }
            }
            Section("Or a seed and settings") {
                OutlinedTextField(seed, { seed = it }, Modifier.fillMaxWidth(), enabled = idle, singleLine = true, label = { Text("Random seed") })
                OutlinedTextField(config, { config = it }, Modifier.fillMaxWidth(), enabled = idle, label = { Text("Settings string") }, maxLines = 6,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
                Button({ c.typedPreset(seed, config, back) }, Modifier.across(), enabled = idle && seed.isNotBlank() && config.isNotBlank()) {
                    Text("Use this seed")
                }
            }
            }
        }
    }
}
