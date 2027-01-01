/*
 * The main screen: ROM, settings file, seed, output folder, randomize.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Everything the app shows; each app puts it in its own window. */
@Composable
fun UprzxScreen(controller: Controller, pc: Boolean = false) {
    val s by controller.state.collectAsState()
    UprzxTheme(s) {
        Surface(Modifier.fillMaxSize(), color = Color.Transparent) {
            if (pc) PcWindow { Home(controller) } else Home(controller)
        }
    }
}

@Composable
private fun Home(c: Controller) {
    val s by c.state.collectAsState()
    val copy = rememberCopy()
    val side = LocalSide.current
    val pc = LocalPc.current
    var seedText by rememberSaveable { mutableStateOf("") }
    /** 0 Settings, 1 Options, 2 Seed. */
    var tab by rememberSaveable { mutableIntStateOf(0) }
    /** Open option category, or -1; kept here so it survives switching to Settings or Seed. Closed for a recognised hack, whose list is shorter. */
    var category by rememberSaveable(s.rom?.hack?.name) { mutableIntStateOf(-1) }
    /** The games list and an open game each keep their own place, so going back to the list lands where it was (Joshua). */
    val onList = s.rom == null && s.romsFolderName != null
    val listScroll = rememberScrollState()
    val gameScroll = rememberScrollState()
    val headings = remember { mutableMapOf<Int, LayoutCoordinates>() }
    /** The list as last seen: how far down, and its size, which tells whether that place still means the same. */
    var listTop by rememberSaveable { mutableIntStateOf(0) }
    var listWidth by rememberSaveable { mutableIntStateOf(0) }
    var listHeight by rememberSaveable { mutableIntStateOf(0) }
    /** The generation of the game that was open, 0 if not recognised; -1 when there is no game to come back from. */
    var cameFrom by rememberSaveable { mutableIntStateOf(-1) }
    var homeContent by remember { mutableStateOf<LayoutCoordinates?>(null) }
    LaunchedEffect(onList, s.rom?.generation, s.libraryScanning) {
        s.rom?.let { cameFrom = it.generation }
        if (!onList) return@LaunchedEffect
        gameScroll.scrollTo(0) // the next game starts at its top
        if (cameFrom == -1 || s.libraryScanning) return@LaunchedEffect
        repeat(2) { withFrameNanos { } } // until the list has been laid out
        val content = homeContent?.takeIf { it.isAttached }
        if (content != null) {
            val heading = headings[cameFrom]?.takeIf { it.isAttached }
            // Turned or unfolded since, or other games in the folder: the old place is somewhere else now, so go to the generation.
            val moved = content.size.width != listWidth || content.size.height != listHeight
            listScroll.scrollTo(if (s.result != null) 0 // the game closed itself after saving: show the Saved box above the list
                else if (moved && heading != null) content.localPositionOf(heading, Offset.Zero).y.toInt() else listTop)
            listTop = listScroll.value
            listWidth = content.size.width
            listHeight = content.size.height
        }
        cameFrom = -1
    }
    /** The last result that was scrolled to, by identity, so turning the phone does not scroll to it again. */
    var shownResult by rememberSaveable { mutableIntStateOf(0) }
    val result = s.result?.let { System.identityHashCode(it) } ?: 0
    LaunchedEffect(result) {
        if (result == 0 || result == shownResult) return@LaunchedEffect
        shownResult = result
        gameScroll.animateScrollTo(0) // the Saved box is at the top of the page
    }
    /** The same for a notice, which is also at the top: "Save without randomizing" is further down. */
    var shownNotice by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(s.notice) {
        if (s.notice != null && s.notice != shownNotice && s.rom != null) gameScroll.animateScrollTo(0)
        shownNotice = s.notice
    }
    val scope = rememberCoroutineScope()
    val seed = Names.parseSeed(seedText)
    val idle = s.engineReady && s.stage == null

    val pickRom = rememberOpenFile(c::chooseRom)
    val pickSettings = rememberOpenFile(c::chooseSettings)
    val pickUpdate = rememberOpenFile(c::chooseUpdate)
    val pickRomsFolder = rememberPickFolder(c::chooseRomsFolder)
    val pickPatchesFolder = rememberPickFolder(c::choosePatchesFolder)
    val pickFolder = rememberPickFolder(c::chooseFolder)
    /** The default folders to use once Android's picker comes back with an OK. */
    var wanted by rememberSaveable { mutableStateOf("") }
    val pickHome = rememberPickHome { uri ->
        c.useDefaults(uri, DefaultFolder.entries.filter { it.name in wanted.split(",") }.toSet())
    }
    fun setUp(vararg which: DefaultFolder) {
        if (c.hasHome()) c.useDefaults(null, which.toSet())
        else { wanted = which.joinToString(",") { it.name }; pickHome() }
    }
    /** Folders the user chose stay as they are. */
    fun setUpMissing() = setUp(*DefaultFolder.entries.filter {
        when (it) { DefaultFolder.ROMS -> s.romsFolderName; DefaultFolder.OUTPUT -> s.folderName; DefaultFolder.PATCHES -> s.patchesFolderName } == null
    }.toTypedArray())
    fun start() { if (s.batch.enabled || s.preset != null) c.startJob(null) else (Names.parseSeed(seedText) as? Names.SeedInput.Ok)?.let { c.startJob(it.seed) } }
    val randomize = rememberStart(::start)
    val share = rememberShare()
    val play = rememberPlay()
    val shareReport = rememberShareReport()

    var saving by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(s.share) {
        val uri = s.share ?: return@LaunchedEffect
        c.shareOpened()
        share(uri)
    }
    LaunchedEffect(s.play) { s.play?.let { c.playOpened(play(it)) } }
    /** "" = home, otherwise the title of the options section on screen. */
    var page by rememberSaveable { mutableStateOf("") }
    // A patched game the randomizer cannot read has no options, but its Patches page stays open.
    if (s.options.isEmpty() && idle && page !in APP_PAGES && !(page == PATCHES && s.rom != null)) page = ""
    val canRandomize = s.rom?.randomizable == true
    BackHandler(page.isNotEmpty()) { page = parentOf(page) }

    // No separate "Apply" (Joshua, 1.4.0): leaving the Patches page patches the game and shows what can be randomized.
    val patchesPending = s.rom != null && s.ticked != s.rom?.patches
    LaunchedEffect(page, idle, patchesPending) { if (page != PATCHES && idle && patchesPending) c.setPatches(s.ticked) }
    val savePreset = rememberSaveFile { if (it != null) c.savePreset(it) }

    // The pages behind the cog are not about this game.
    val offerRandomize = page !in APP_PAGES && (s.welcomed || s.folderName != null)
    val footer = offerRandomize || s.stage != null || s.canStop
    NavigationBarIcons(onFooter = footer)
    // The bars at the top and bottom reach under the phone's own bars, and keep their content clear of them.
    val belowPage = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    Column(Modifier.fillMaxSize().menuPage().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        val body = Modifier.weight(1f).consumeWindowInsets(belowPage)
        if (s.engineReady && !s.welcomed && s.folderName == null)
            WelcomePage(s, idle, body, { setUpMissing() }, pickFolder, pickRomsFolder) { c.welcomeDone() }
        else if (page == APP_SETTINGS) AppSettingsPage(s, c, idle, body, { page = "" }, pickFolder, pickRomsFolder,
            pickPatchesFolder, { setUp(it) }) { page = it }
        else if (page == NAMES) NamesPage(s, c, idle, body) { page = APP_SETTINGS }
        else if (page == BATCH) BatchPage(s, c, idle, body) { page = APP_SETTINGS }
        else if (page == ABOUT) AboutPage(c.version, body, { page = APP_SETTINGS }) { page = it }
        else if (page == LICENCE || page == THIRD_PARTY) LicencePage(page, body) { page = ABOUT }
        else if (page == PRESET) PresetPage(c, idle, body) { page = "" }
        else if (page == PATCHES && s.rom != null) PatchesPage(s, c, idle, body, pickPatchesFolder, { setUp(DefaultFolder.PATCHES) }) { page = "" }
        else if (page == SAVED && s.options.isNotEmpty()) SavedSettingsPage(s, c, idle, body,
            pickSettings) { page = "" }
        else if (page.isNotEmpty() && s.options.isNotEmpty()) OptionsPage(page, s, c, idle, body) { page = it }
        else {
            // Outside the scrolling part, so the cog is always in reach.
            HeaderBar(Words.APP) { CogButton(APP_SETTINGS) { page = APP_SETTINGS } }
            if (onList) GamesBar(s, c, idle, pickRom)
            val scroll = if (onList) listScroll else gameScroll
            Box(body) { Column(
            Modifier.fillMaxSize().verticalScroll(scroll).onGloballyPositioned {
                homeContent = it
                if (onList && cameFrom == -1) {
                    listTop = listScroll.value
                    listWidth = it.size.width
                    listHeight = it.size.height
                }
            }.padding(start = side, end = side, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            s.notice?.let { Section("Notice") { Text(it); OutlinedButton({ c.dismissNotice() }) { Text("OK") } } }

            // Skipped at the first start, or the folder was deleted: nothing can be saved without one.
            if (s.engineReady && s.folderName == null) Section("No output folder") {
                Text("No output folder is chosen, or it cannot be found any more. Your randomized games need a place to be saved.")
                Buttons {
                    Button({ setUp(DefaultFolder.OUTPUT) }, Modifier.across(), enabled = idle) { Text("Use ${DefaultFolder.OUTPUT.shown}") }
                    OutlinedButton(pickFolder, Modifier.across(), enabled = idle) { Text("Choose another folder") }
                }
            }

            s.result?.let { r ->
                Section("Saved") {
                    if (r.wanted > 1) Text("${r.made} of ${r.wanted} games. The last one:")
                    Text("ROM: ${r.romName}")
                    Text(r.logName?.let { "Log: $it" } ?: if (r.checkValue != null) "No log, because race mode is on." else "No log.")
                    Text("Folder: ${r.folder}")
                    Text("Seed: ${r.seed}")
                    r.checkValue?.let {
                        Text("Race check value: $it", style = MaterialTheme.typography.titleMedium)
                        Text("Everyone in the race should have the same value. If you are making the race, send it with the preset file.",
                            style = MaterialTheme.typography.bodySmall)
                        OutlinedButton({ copy("Race check value", it) }) { Text("Copy the check value") }
                    }
                    if (r.file != null && !(r.isFolder && Words.CAN_SHARE)) {
                        if (r.playable && s.pokemulatorInstalled) PickButton("Play in Pokemulator", { c.playGame() }, Modifier.across(), idle)
                        PickButton(Words.SHARE_GAME, { c.shareGame() }, Modifier.across(), idle)
                        if (Words.CAN_SHARE) Text("For moving it to your own devices. To play the same game with other people, share the preset: it contains " +
                            "no game data.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (r.preset != null && r.settingsString != null) {
                        Text("To let someone else make exactly this game, give them the preset file, or the seed and settings.",
                            style = MaterialTheme.typography.bodySmall)
                        Buttons {
                            if (Words.CAN_SHARE) PickButton("Share the preset file", { c.sharePreset() }, Modifier.across(), idle)
                            PickButton("Save the preset file", { savePreset(r.romName.substringBeforeLast('.') + ".rndp") }, Modifier.across(), idle)
                            OutlinedButton({ copy("Seed and settings", "Random seed: ${r.seed}\nSettings: ${r.settingsString}") }) {
                                Text("Copy the seed and settings")
                            }
                        }
                    }
                }
            }

            if (onList) GamesList(s, c, idle, headings)

            // With a ROMs folder, "another game" is the list (Joshua, 1.1.0); files from elsewhere are at the top of it.
            val another: @Composable () -> Unit = {
                if (s.rom != null && s.romsFolderName != null) Button({ c.closeRom() }, Modifier.across(), enabled = idle) {
                    Text("Back to my games")
                } else Button(pickRom, Modifier.across(), enabled = idle) {
                    Text(if (s.rom == null) "Choose ROM" else "Choose another ROM")
                }
            }

            val patched: @Composable (RomUi) -> Unit = { r ->
                if (patchesPending) Text(if (s.ticked.isEmpty()) "Taking the patches off." else "Checking what can be randomized.")
                else if (r.patches.isNotEmpty()) {
                    PatchedNote(r)
                    OutlinedButton({ c.savePatched() }, Modifier.across(), enabled = idle && s.folderName != null) {
                        Text("Save without randomizing")
                    }
                }
            }

            // In a PC window: the game, its settings, the seed and so on from left to right, and the options under them.
            Tiles(340.dp, level = true) {
            if (!onList) Section("ROM") {
                s.rom?.let { r ->
                    val patches: @Composable () -> Unit = {
                        PickButton(when {
                            s.ticked.isEmpty() -> "None"
                            pc -> "${s.ticked.size}" // beside the game's details there is no room for the names
                            else -> s.ticked.joinToString(" + ")
                        }, { page = PATCHES }, Modifier.across(), idle, heading = PATCHES)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        r.mascot?.let {
                            Image(it, "A Pokemon from this game", Modifier.size(if (pc) 64.dp else 80.dp), filterQuality = FilterQuality.None)
                        }
                        Column(if (pc) Modifier.weight(1f) else Modifier) {
                            val shown = GameNames.shown(r.name)
                            Text(shown.title, style = MaterialTheme.typography.titleMedium)
                            if (shown.details.isNotEmpty()) Text(shown.details)
                            if (r.randomizable) {
                                Text("${r.code}, generation\u00A0${r.generation}") // the number stays with its word
                                Text("Support: " + if (r.valid) r.support else "Unofficial ROM")
                            }
                        }
                        if (pc) patches()
                    }
                    if (!r.valid && r.patches.isEmpty()) Warning("This does not appear to be a clean, official ROM. You can still randomize it, but you may have problems.")
                    if (!pc) patches()
                    if (s.patchesFolderLost) Warning(PATCHES_LOST)
                    if (!pc) patched(r)
                    if (r.is3DS && r.randomizable) {
                        Text("Game update: " + (r.updateVersion ?: "none"))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(pickUpdate, enabled = idle) { Text("Load game update") }
                            if (r.updateVersion != null) OutlinedButton({ c.removeUpdate() }, enabled = idle) { Text("Unload") }
                        }
                    }
                }
                another()
                if (s.rom == null && s.romsFolderName == null) {
                    Text("To list your games here, keep them in one folder.")
                    Buttons {
                        OutlinedButton({ setUp(DefaultFolder.ROMS) }, Modifier.across(), enabled = idle) { Text("Use ${DefaultFolder.ROMS.shown}") }
                        OutlinedButton(pickRomsFolder, Modifier.across(), enabled = idle) { Text("Choose your ROMs folder") }
                    }
                }
            }

            s.preset?.let { p ->
                Section(PRESET) {
                    Text("Game: " + GameNames.shown(p.romName).let { if (it.details.isEmpty()) it.title else "${it.title} (${it.details})" })
                    Text("Seed: ${p.seed}")
                    Text(if (p.ready) "Ready. The options are fixed by the premade seed." else "Choose this game to continue.")
                    p.warning?.let { Warning(it) }
                    s.warnings.forEach { Warning(it) }
                    OutlinedButton({ c.cancelPreset() }, enabled = idle) { Text("Cancel the premade seed") }
                }
            }

            // Settings and seed belong to a game (Joshua): shown once one is open.
            // Settings, Options and Seed as tabs under the ROM (Joshua), shown once a game is open.
            // A PC window has room for all three.
            if (s.preset == null && canRandomize && !pc) {
                MenuTabs(listOf("Settings", "Options", "Seed"), tab.coerceAtMost(2)) { tab = it }
            }

            if (s.preset == null && canRandomize && (pc || tab == 0)) Section(if (pc) "Settings" else "") {
                Text(when {
                    s.settingsName != null -> s.settingsName + if (s.optionsChanged) " (changed)" else ""
                    s.optionsChanged -> "Your own options"
                    else -> "Nothing will be randomized yet. Set the options ${if (pc) "below" else "in the Options tab"}, or load saved settings."
                })
                s.warnings.forEach { Warning(it) }
                if (s.options.isEmpty()) Button(pickSettings, Modifier.across(), enabled = idle) {
                    Text("Import a settings file")
                } else PickButton("Saved settings (${s.saved.size})", { page = SAVED }, Modifier.across(), idle)
                if (s.options.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ saving = true }, enabled = idle) { Text("Save") }
                    OutlinedButton({ c.resetOptions() }, enabled = idle) { Text("Reset options") }
                }
            }

            if (s.preset == null && canRandomize && (pc || tab == 2)) Section(if (pc) "Seed" else "") {
                if (s.batch.enabled) Text("Batch randomizing is on: each game gets its own random seed.")
                else OutlinedTextField(seedText, { seedText = it }, Modifier.fillMaxWidth(), singleLine = true, enabled = idle,
                    label = { Text("Leave empty for a random seed") },
                    isError = seed is Names.SeedInput.Invalid,
                    supportingText = { if (seed is Names.SeedInput.Invalid) Text("Enter a whole number") })
                PickButton("Use a premade seed", { page = PRESET }, Modifier.across(), idle)
            }

            if (s.rom?.is3DS == true && canRandomize) Section("Save as") {
                val kind = c.effectiveKind(s)
                OutputKind.entries.forEach { k ->
                    val possible = k != OutputKind.FILE || s.rom?.updateVersion == null
                    Row(Modifier.fillMaxWidth().heightIn(min = rowHeight())
                        .selectable(kind == k, idle && possible, Role.RadioButton) { c.setOutputKind(k) },
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(kind == k, null, enabled = idle && possible)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(k.label)
                            Text(k.explanation, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (s.rom?.updateVersion != null) Text("With a game update loaded, only LayeredFS is possible. Install the same " +
                    "update where you play the game.", style = MaterialTheme.typography.bodySmall)
            }

            }

            // In its own box on a PC: it is long, and would make the boxes above as high.
            s.rom?.takeIf { pc && (patchesPending || it.patches.isNotEmpty()) }?.let { r ->
                Section(PATCHES) {
                    if (s.ticked.isNotEmpty()) Text(s.ticked.joinToString(" + "))
                    patched(r)
                }
            }

            if (s.options.isNotEmpty() && s.preset == null && (pc || tab == 1)) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OptionCategories(s, c, idle, category, { category = it }, { header ->
                    // The opened category to the top of the screen (Joshua): its place in the scrolling content.
                    val content = homeContent
                    if (content != null && header.isAttached && content.isAttached) {
                        val y = content.localPositionOf(header, Offset.Zero).y
                        scope.launch { gameScroll.animateScrollTo(y.toInt().coerceAtLeast(0)) }
                    }
                }) { page = SEARCH }
            }

            Text("Free software under the GPLv3. Built on Universal Pokemon Randomizer ZX by Dabomstew, Ajarmar and contributors.",
                style = MaterialTheme.typography.bodySmall)
        }
            Scrollbar(scroll, Modifier.align(Alignment.CenterEnd))
        }
        }

        if (!footer) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
        else FooterBar {
            val actionWidth = if (pc) Modifier.widthIn(min = 280.dp) else Modifier.fillMaxWidth()
            s.stage?.let {
                Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (s.canStop) OutlinedButton({ c.stopBatch() }, Modifier.across(), enabled = !s.stopping) {
                Text(if (s.stopping) "Stopping after this game" else "Stop after this game")
            }
            // The Game Boy style asks, as the games do.
            if (offerRandomize && idle && LocalMenu.current.style == MenuStyle.GAME_BOY && !shortScreen()) Text(when {
                s.rom == null -> "Choose a game first."
                s.folderName == null -> "Choose an output folder first."
                else -> "What will you do?"
            })
            if (page == PATCHES && patchesPending) ActionButton({ page = "" }, actionWidth, enabled = idle) {
                Text(when (s.ticked.size) { 0 -> "Use no patches"; 1 -> "Use this patch"; else -> "Use these ${s.ticked.size} patches" })
            } else if (offerRandomize) ActionButton(
                onClick = randomize,
                modifier = actionWidth,
                enabled = idle && canRandomize && !patchesPending && s.folderName != null && (s.batch.enabled || s.preset != null || seed is Names.SeedInput.Ok) &&
                    s.preset?.ready != false,
            ) { Text(if (s.batch.enabled && s.preset == null) "Randomize and save ${s.batch.count} games" else "Randomize and save") }
        }
    }

    if (saving) SaveDialog(s, { saving = false }) { saving = false; c.saveToList(it) }

    s.error?.let { e ->
        var details by remember(e) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { c.dismissError() },
            title = { Text("Something went wrong") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(e.message)
                    if (e.report != null) {
                        TextButton({ details = !details }) { Text(if (details) "Hide details" else "Show details") }
                        if (details) Text(e.report, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = { TextButton({ c.dismissError() }) { Text("OK") } },
            dismissButton = {
                if (e.report != null) TextButton({ shareReport(e.report) }) { Text(Words.SHARE_REPORT) }
            },
        )
    }
}

@Composable
internal fun Warning(text: String) = Text(text, color = MaterialTheme.colorScheme.error)

/** Labels in the middle of a sentence: "Gift and static Pokemon", "TMs" becomes "gift and static Pokemon, TMs". */
internal fun listed(labels: List<String>) =
    labels.joinToString(", ") { if (it.length > 1 && it[1].isUpperCase()) it else it.replaceFirstChar(Char::lowercase) }

/** What can and cannot be randomized in the open patched game (1.4.0, Joshua: the app should know, so the user need not). */
@Composable
internal fun PatchedNote(r: RomUi) {
    val small = MaterialTheme.typography.bodySmall
    if (!r.randomizable) {
        Text("Cannot be randomized", style = MaterialTheme.typography.titleSmall)
        Warning("The randomizer cannot read this patched game, and it is not a hack the app knows another way for. You can still " +
            "save it patched.")
    } else if (r.hack != null) {
        Text("Recognised: ${r.hack.name}", style = MaterialTheme.typography.titleSmall)
        Text("Can be randomized: " + listed(r.hack.parts) + ".")
        Text("Stays as the hack has it: " + listed(r.hack.notCarried) + ".")
        Text("${if (LocalPc.current) "The options below only show" else "The Options tab only shows"} what can be randomized. Anything you leave unchanged also keeps the hack's version.", style = small)
    } else {
        Text("Can be randomized", style = MaterialTheme.typography.titleSmall)
        Text("The randomizer can read this patched game, so every option for " + GameNames.shown(r.name).title + " is available.")
        Warning("It was made for the original games, so a hack that changes a lot may still fail or come out broken in places.")
    }
}
