/*
 * Phase 4 screen (BUILD_SPEC 8): ROM, settings file, seed, output folder, randomize.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val controller = (application as UprzxApp).controller
        setContent {
            val s by controller.state.collectAsState()
            UprzxTheme(s) {
                Surface(Modifier.fillMaxSize(), color = Color.Transparent) { Home(controller) }
            }
        }
    }

    /** Back from a file explorer, perhaps: the folders may have changed. */
    override fun onStart() {
        super.onStart()
        (application as UprzxApp).controller.returned()
    }
}

@Composable
private fun Home(c: Controller) {
    val s by c.state.collectAsState()
    val context = LocalContext.current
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
    var askNotifications by rememberSaveable { mutableStateOf(true) }
    val seed = Names.parseSeed(seedText)
    val idle = s.engineReady && s.stage == null

    val pickRom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) c.chooseRom(it) }
    val pickSettings = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) c.chooseSettings(it) }
    val pickUpdate = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) c.chooseUpdate(it) }
    val pickRomsFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { if (it != null) c.chooseRomsFolder(it) }
    val pickPatchesFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { if (it != null) c.choosePatchesFolder(it) }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { if (it != null) c.chooseFolder(it) }
    /** The default folders to use once Android's picker comes back with an OK. */
    var wanted by rememberSaveable { mutableStateOf("") }
    val pickHome = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) c.useDefaults(uri, DefaultFolder.entries.filter { it.name in wanted.split(",") }.toSet())
    }
    fun setUp(vararg which: DefaultFolder) {
        if (c.hasHome()) c.useDefaults(null, which.toSet())
        else { wanted = which.joinToString(",") { it.name }; pickHome.launch(c.homeHint()) }
    }
    /** Folders the user chose stay as they are. */
    fun setUpMissing() = setUp(*DefaultFolder.entries.filter {
        when (it) { DefaultFolder.ROMS -> s.romsFolderName; DefaultFolder.OUTPUT -> s.folderName; DefaultFolder.PATCHES -> s.patchesFolderName } == null
    }.toTypedArray())
    fun start() { if (s.batch.enabled || s.preset != null) c.startJob(context, null) else (Names.parseSeed(seedText) as? Names.SeedInput.Ok)?.let { c.startJob(context, it.seed) } }
    // The job runs whether or not notifications are allowed; without them only the progress line is missing.
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    var saving by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(s.share) {
        val uri = s.share ?: return@LaunchedEffect
        c.shareOpened()
        val send = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri("", uri)
        context.startActivity(Intent.createChooser(send, "Share"))
    }
    LaunchedEffect(s.play) {
        val uri = s.play ?: return@LaunchedEffect
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/octet-stream").setPackage(POKEMULATOR)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        c.playOpened(try { context.startActivity(view); true } catch (_: ActivityNotFoundException) { false })
    }
    /** "" = home, otherwise the title of the options section on screen. */
    var page by rememberSaveable { mutableStateOf("") }
    // A patched game the randomizer cannot read has no options, but its Patches page stays open.
    if (s.options.isEmpty() && idle && page !in APP_PAGES && !(page == PATCHES && s.rom != null)) page = ""
    val canRandomize = s.rom?.randomizable == true
    BackHandler(page.isNotEmpty()) { page = parentOf(page) }

    // No separate "Apply" (Joshua, 1.4.0): leaving the Patches page patches the game and shows what can be randomized.
    val patchesPending = s.rom != null && s.ticked != s.rom?.patches
    LaunchedEffect(page, idle, patchesPending) { if (page != PATCHES && idle && patchesPending) c.setPatches(s.ticked) }
    val savePreset = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { if (it != null) c.savePreset(it) }

    // The pages behind the cog are not about this game.
    val offerRandomize = page !in APP_PAGES && (s.welcomed || s.folderName != null)
    val footer = offerRandomize || s.stage != null || s.canStop
    NavigationBarIcons(onFooter = footer)
    // The bars at the top and bottom reach under the phone's own bars, and keep their content clear of them.
    val belowPage = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    Column(Modifier.fillMaxSize().menuPage().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        val body = Modifier.weight(1f).consumeWindowInsets(belowPage)
        if (s.engineReady && !s.welcomed && s.folderName == null)
            WelcomePage(s, idle, body, { setUpMissing() }, { pickFolder.launch(null) }, { pickRomsFolder.launch(null) }) { c.welcomeDone() }
        else if (page == APP_SETTINGS) AppSettingsPage(s, c, idle, body, { page = "" }, { pickFolder.launch(null) }, { pickRomsFolder.launch(null) },
            { pickPatchesFolder.launch(null) }, { setUp(it) }) { page = it }
        else if (page == NAMES) NamesPage(s, c, idle, body) { page = APP_SETTINGS }
        else if (page == BATCH) BatchPage(s, c, idle, body) { page = APP_SETTINGS }
        else if (page == ABOUT) AboutPage(c.version, body, { page = APP_SETTINGS }) { page = it }
        else if (page == LICENCE || page == THIRD_PARTY) LicencePage(page, body) { page = ABOUT }
        else if (page == PRESET) PresetPage(c, idle, body) { page = "" }
        else if (page == PATCHES && s.rom != null) PatchesPage(s, c, idle, body, { pickPatchesFolder.launch(null) }, { setUp(DefaultFolder.PATCHES) }) { page = "" }
        else if (page == SAVED && s.options.isNotEmpty()) SavedSettingsPage(s, c, idle, body,
            { pickSettings.launch(arrayOf("*/*")) }) { page = "" }
        else if (page.isNotEmpty() && s.options.isNotEmpty()) OptionsPage(page, s, c, idle, body) { page = it }
        else {
            // Outside the scrolling part, so the cog is always in reach.
            HeaderBar("UPR ZX for Android (unofficial)") { CogButton(APP_SETTINGS) { page = APP_SETTINGS } }
            if (onList) GamesBar(s, c, idle) { pickRom.launch(arrayOf("*/*")) }
            Column(
            body.verticalScroll(if (onList) listScroll else gameScroll).onGloballyPositioned {
                homeContent = it
                if (onList && cameFrom == -1) {
                    listTop = listScroll.value
                    listWidth = it.size.width
                    listHeight = it.size.height
                }
            }.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            s.notice?.let { Section("Notice") { Text(it); OutlinedButton({ c.dismissNotice() }) { Text("OK") } } }

            // Skipped at the first start, or the folder was deleted: nothing can be saved without one.
            if (s.engineReady && s.folderName == null) Section("No output folder") {
                Text("No output folder is chosen, or it cannot be found any more. Your randomized games need a place to be saved.")
                Button({ setUp(DefaultFolder.OUTPUT) }, Modifier.fillMaxWidth(), enabled = idle) { Text("Use ${DefaultFolder.OUTPUT.shown}") }
                OutlinedButton({ pickFolder.launch(null) }, Modifier.fillMaxWidth(), enabled = idle) { Text("Choose another folder") }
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
                        OutlinedButton({ copyText(context, "Race check value", it) }) { Text("Copy the check value") }
                    }
                    if (r.file != null) {
                        if (r.playable && s.pokemulatorInstalled) PickButton("Play in Pokemulator", { c.playGame() }, Modifier.fillMaxWidth(), idle)
                        PickButton("Share this game", { c.shareGame() }, Modifier.fillMaxWidth(), idle)
                        Text("For moving it to your own devices. To play the same game with other people, share the preset: it contains " +
                            "no game data.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (r.preset != null && r.settingsString != null) {
                        Text("To let someone else make exactly this game, give them the preset file, or the seed and settings.",
                            style = MaterialTheme.typography.bodySmall)
                        PickButton("Share the preset file", { c.sharePreset() }, Modifier.fillMaxWidth(), idle)
                        PickButton("Save the preset file", { savePreset.launch(r.romName.substringBeforeLast('.') + ".rndp") }, Modifier.fillMaxWidth(), idle)
                        OutlinedButton({ copyText(context, "Seed and settings", "Random seed: ${r.seed}\nSettings: ${r.settingsString}") }) {
                            Text("Copy the seed and settings")
                        }
                    }
                }
            }

            if (onList) GamesList(s, c, idle, headings)
            else Section("ROM") {
                s.rom?.let { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        r.mascot?.let {
                            Image(it.asImageBitmap(), "A Pokemon from this game", Modifier.size(80.dp), filterQuality = FilterQuality.None)
                        }
                        Column {
                            val shown = GameNames.shown(r.name)
                            Text(shown.title, style = MaterialTheme.typography.titleMedium)
                            if (shown.details.isNotEmpty()) Text(shown.details)
                            if (r.randomizable) {
                                Text("${r.code}, generation\u00A0${r.generation}") // the number stays with its word
                                Text("Support: " + if (r.valid) r.support else "Unofficial ROM")
                            }
                        }
                    }
                    if (!r.valid && r.patches.isEmpty()) Warning("This does not appear to be a clean, official ROM. You can still randomize it, but you may have problems.")
                    PickButton(if (s.ticked.isEmpty()) "None" else s.ticked.joinToString(" + "), { page = PATCHES }, Modifier.fillMaxWidth(),
                        idle, heading = PATCHES)
                    if (s.patchesFolderLost) Warning(PATCHES_LOST)
                    if (patchesPending) Text(if (s.ticked.isEmpty()) "Taking the patches off." else "Checking what can be randomized.")
                    else if (r.patches.isNotEmpty()) {
                        PatchedNote(r)
                        OutlinedButton({ c.savePatched() }, Modifier.fillMaxWidth(), enabled = idle && s.folderName != null) {
                            Text("Save without randomizing")
                        }
                    }
                    if (r.is3DS && r.randomizable) {
                        Text("Game update: " + (r.updateVersion ?: "none"))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ pickUpdate.launch(arrayOf("*/*")) }, enabled = idle) { Text("Load game update") }
                            if (r.updateVersion != null) OutlinedButton({ c.removeUpdate() }, enabled = idle) { Text("Unload") }
                        }
                    }
                }
                // With a ROMs folder, "another game" is the list (Joshua, 1.1.0); files from elsewhere are at the top of it.
                if (s.rom != null && s.romsFolderName != null) Button({ c.closeRom() }, Modifier.fillMaxWidth(), enabled = idle) {
                    Text("Back to my games")
                } else Button({ pickRom.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = idle) {
                    Text(if (s.rom == null) "Choose ROM" else "Choose another ROM")
                }
                if (s.rom == null && s.romsFolderName == null) {
                    Text("To list your games here, keep them in one folder.")
                    OutlinedButton({ setUp(DefaultFolder.ROMS) }, Modifier.fillMaxWidth(), enabled = idle) { Text("Use ${DefaultFolder.ROMS.shown}") }
                    OutlinedButton({ pickRomsFolder.launch(null) }, Modifier.fillMaxWidth(), enabled = idle) { Text("Choose your ROMs folder") }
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
            if (s.preset == null && canRandomize) {
                MenuTabs(listOf("Settings", "Options", "Seed"), tab.coerceAtMost(2)) { tab = it }
            }

            if (s.preset == null && canRandomize && tab == 0) Section("") {
                Text(when {
                    s.settingsName != null -> s.settingsName + if (s.optionsChanged) " (changed)" else ""
                    s.optionsChanged -> "Your own options"
                    else -> "Nothing will be randomized yet. Set the options in the Options tab, or load saved settings."
                })
                s.warnings.forEach { Warning(it) }
                if (s.options.isEmpty()) Button({ pickSettings.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = idle) {
                    Text("Import a settings file")
                } else PickButton("Saved settings (${s.saved.size})", { page = SAVED }, Modifier.fillMaxWidth(), idle)
                if (s.options.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ saving = true }, enabled = idle) { Text("Save") }
                    OutlinedButton({ c.resetOptions() }, enabled = idle) { Text("Reset options") }
                }
            }

            if (s.options.isNotEmpty() && s.preset == null && tab == 1) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OptionCategories(s, c, idle, category, { category = it }, { header ->
                    // The opened category to the top of the screen (Joshua): its place in the scrolling content.
                    val content = homeContent
                    if (content != null && header.isAttached && content.isAttached) {
                        val y = content.localPositionOf(header, Offset.Zero).y
                        scope.launch { gameScroll.animateScrollTo(y.toInt().coerceAtLeast(0)) }
                    }
                }) { page = SEARCH }
            }

            if (s.preset == null && canRandomize && tab == 2) Section("") {
                if (s.batch.enabled) Text("Batch randomizing is on: each game gets its own random seed.")
                else OutlinedTextField(seedText, { seedText = it }, Modifier.fillMaxWidth(), singleLine = true, enabled = idle,
                    label = { Text("Leave empty for a random seed") },
                    isError = seed is Names.SeedInput.Invalid,
                    supportingText = { if (seed is Names.SeedInput.Invalid) Text("Enter a whole number") })
                PickButton("Use a premade seed", { page = PRESET }, Modifier.fillMaxWidth(), idle)
            }

            if (s.rom?.is3DS == true && canRandomize) Section("Save as") {
                val kind = c.effectiveKind(s)
                OutputKind.entries.forEach { k ->
                    val possible = k != OutputKind.FILE || s.rom?.updateVersion == null
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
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

            Text("Free software under the GPLv3. Built on Universal Pokemon Randomizer ZX by Dabomstew, Ajarmar and contributors.",
                style = MaterialTheme.typography.bodySmall)
        }
        }

        if (!footer) Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
        else FooterBar {
            s.stage?.let {
                Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (s.canStop) OutlinedButton({ c.stopBatch() }, Modifier.fillMaxWidth(), enabled = !s.stopping) {
                Text(if (s.stopping) "Stopping after this game" else "Stop after this game")
            }
            // The Game Boy style asks, as the games do.
            if (offerRandomize && idle && LocalMenu.current.style == MenuStyle.GAME_BOY && !shortScreen()) Text(when {
                s.rom == null -> "Choose a game first."
                s.folderName == null -> "Choose an output folder first."
                else -> "What will you do?"
            })
            if (page == PATCHES && patchesPending) ActionButton({ page = "" }, Modifier.fillMaxWidth(), enabled = idle) {
                Text(when (s.ticked.size) { 0 -> "Use no patches"; 1 -> "Use this patch"; else -> "Use these ${s.ticked.size} patches" })
            } else if (offerRandomize) ActionButton(
                onClick = {
                    if (Build.VERSION.SDK_INT >= 33 && askNotifications) {
                        askNotifications = false
                        askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else start()
                },
                modifier = Modifier.fillMaxWidth(),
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
                if (e.report != null) TextButton({
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, e.report)
                    context.startActivity(Intent.createChooser(send, "Share error report"))
                }) { Text("Share report") }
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
        Text("The Options tab only shows what can be randomized. Anything you leave unchanged also keeps the hack's version.", style = small)
    } else {
        Text("Can be randomized", style = MaterialTheme.typography.titleSmall)
        Text("The randomizer can read this patched game, so every option for " + GameNames.shown(r.name).title + " is available.")
        Warning("It was made for the original games, so a hack that changes a lot may still fail or come out broken in places.")
    }
}
