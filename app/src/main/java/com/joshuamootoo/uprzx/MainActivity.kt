/*
 * Phase 4 screen (BUILD_SPEC 8): ROM, settings file, seed, output folder, randomize.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.Manifest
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val controller = (application as UprzxApp).controller
        setContent {
            val s by controller.state.collectAsState()
            UprzxTheme(s) {
                Surface(Modifier.fillMaxSize()) { Home(controller) }
            }
        }
    }
}

@Composable
private fun Home(c: Controller) {
    val s by c.state.collectAsState()
    val context = LocalContext.current
    var seedText by rememberSaveable { mutableStateOf("") }
    var askNotifications by rememberSaveable { mutableStateOf(true) }
    val seed = Names.parseSeed(seedText)
    val idle = s.engineReady && s.stage == null

    val pickRom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) c.chooseRom(it) }
    val pickSettings = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) c.chooseSettings(it) }
    val pickUpdate = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) c.chooseUpdate(it) }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { if (it != null) c.chooseFolder(it) }
    fun start() { (Names.parseSeed(seedText) as? Names.SeedInput.Ok)?.let { c.startJob(context, it.seed) } }
    // The job runs whether or not notifications are allowed; without them only the progress line is missing.
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    var saving by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(s.share) {
        val uri = s.share ?: return@LaunchedEffect
        c.shareOpened()
        val send = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri("", uri)
        context.startActivity(Intent.createChooser(send, "Share settings"))
    }
    /** "" = home, otherwise the title of the options section on screen. */
    var page by rememberSaveable { mutableStateOf("") }
    if (s.options.isEmpty() && idle && page != APP_SETTINGS) page = ""
    BackHandler(page.isNotEmpty()) { page = "" }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (page == APP_SETTINGS) AppSettingsPage(s, c, Modifier.weight(1f)) { page = "" }
        else if (page == SAVED && s.options.isNotEmpty()) SavedSettingsPage(s, c, idle, Modifier.weight(1f),
            { pickSettings.launch(arrayOf("*/*")) }) { page = "" }
        else if (page.isNotEmpty() && s.options.isNotEmpty()) OptionsPage(page, s, c, idle, Modifier.weight(1f)) { page = it }
        else {
            // Outside the scrolling part, so the cog is always in reach.
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("UPR ZX for Android (unofficial)", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton({ page = APP_SETTINGS }) { Icon(painterResource(R.drawable.ic_cog), APP_SETTINGS) }
            }
            Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            s.notice?.let { Section("Notice") { Text(it); TextButton({ c.dismissNotice() }) { Text("OK") } } }

            s.result?.let { r ->
                Section("Saved") {
                    Text("ROM: ${r.romName}")
                    Text(r.logName?.let { "Log: $it" } ?: "No log, because race mode is on.")
                    Text("Folder: ${r.folder}")
                    Text("Seed: ${r.seed}")
                    r.checkValue?.let { Text("Race check value: $it") }
                }
            }

            Section("ROM") {
                s.rom?.let { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        r.mascot?.let {
                            Image(it.asImageBitmap(), "A Pokemon from this game", Modifier.size(80.dp), filterQuality = FilterQuality.None)
                        }
                        Column {
                            Text(r.name, style = MaterialTheme.typography.titleMedium)
                            Text("${r.code}, generation ${r.generation}")
                            Text("Support: " + if (r.valid) r.support else "Unofficial ROM")
                        }
                    }
                    if (!r.valid) Warning("This does not appear to be a clean, official ROM. You can still randomize it, but you may have problems.")
                    if (r.is3DS) {
                        Text("Game update: " + (r.updateVersion ?: "none"))
                        Row {
                            TextButton({ pickUpdate.launch(arrayOf("*/*")) }, enabled = idle) { Text("Load game update") }
                            if (r.updateVersion != null) TextButton({ c.removeUpdate() }, enabled = idle) { Text("Unload") }
                        }
                    }
                }
                Button({ pickRom.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = idle) {
                    Text(if (s.rom == null) "Choose ROM" else "Choose another ROM")
                }
            }

            Section("Settings") {
                Text(when {
                    s.settingsName != null -> s.settingsName + if (s.optionsChanged) " (changed)" else ""
                    s.optionsChanged -> "Your own options"
                    else -> "Nothing will be randomized yet. Set the options below, or load saved settings."
                })
                s.warnings.forEach { Warning(it) }
                if (s.options.isEmpty()) Button({ pickSettings.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = idle) {
                    Text("Import a settings file")
                } else PickButton("Saved settings (${s.saved.size})", { page = SAVED }, Modifier.fillMaxWidth(), idle)
                if (s.options.isNotEmpty()) Row {
                    TextButton({ saving = true }, enabled = idle) { Text("Save") }
                    TextButton({ c.resetOptions() }, enabled = idle) { Text("Reset options") }
                }
            }

            if (s.options.isNotEmpty()) Section("Options") {
                PickButton("Search options", { page = SEARCH }, Modifier.fillMaxWidth())
                s.options.forEach { o -> PickButton(o.title, { page = o.title }, Modifier.fillMaxWidth()) }
            }

            Section("Seed") {
                OutlinedTextField(seedText, { seedText = it }, Modifier.fillMaxWidth(), singleLine = true, enabled = idle,
                    label = { Text("Leave empty for a random seed") },
                    isError = seed is Names.SeedInput.Invalid,
                    supportingText = { if (seed is Names.SeedInput.Invalid) Text("Enter a whole number") })
            }

            if (s.rom?.is3DS == true) Section("Save as") {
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

            Section("Output folder") {
                Text(s.folderName ?: "Not chosen yet")
                Button({ pickFolder.launch(null) }, Modifier.fillMaxWidth(), enabled = idle) {
                    Text(if (s.folderName == null) "Choose folder" else "Change folder")
                }
            }

            Text("Free software under the GPLv3. Built on Universal Pokemon Randomizer ZX by Dabomstew, Ajarmar and contributors.",
                style = MaterialTheme.typography.bodySmall)
        }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.stage?.let { Text(it); LinearProgressIndicator(Modifier.fillMaxWidth()) }
            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= 33 && askNotifications) {
                        askNotifications = false
                        askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else start()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                enabled = idle && s.rom != null && s.folderName != null && seed is Names.SeedInput.Ok,
            ) { Text("Randomize and save") }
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
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            content()
        }
    }
}

@Composable
internal fun Warning(text: String) = Text(text, color = MaterialTheme.colorScheme.error)
