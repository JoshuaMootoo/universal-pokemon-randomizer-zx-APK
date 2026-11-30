/*
 * Phase 3 feasibility spike screen (BUILD_SPEC 8, Phase 3): load a ROM, apply a .rnqs (or unchanged settings)
 * with a seed, randomize, show hash, time and memory. Not the real app UI (that starts in Phase 4).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.StatFs
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dabomstew.pkrandom.Settings
import com.dabomstew.pkrandom.pokemon.ExpCurve
import uprzx.core.Engine
import uprzx.core.EngineException
import uprzx.core.LoadedRom
import uprzx.core.ProgressListener
import java.io.File
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {

    /** BUILD_SPEC 5.2: one engine job at a time, on one dedicated thread. */
    private val engineThread = Executors.newSingleThreadExecutor { r -> Thread(r, "uprzx-engine") }

    private val status = mutableStateOf("Starting engine...")
    private val romText = mutableStateOf("")
    private val mascot = mutableStateOf<Bitmap?>(null)
    private val settingsText = mutableStateOf("Settings: unchanged (no .rnqs picked)")
    private val result = mutableStateOf("")
    private val busy = mutableStateOf(true)

    private val engineRoot by lazy { File(noBackupFilesDir, "engine") }
    private val workDir by lazy { File(noBackupFilesDir, "work").apply { mkdirs() } }
    private var romFile: File? = null
    private var rnqsFile: File? = null
    private var loaded: LoadedRom? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engineThread.execute {
            val msg = try {
                Engine.initialize(engineRoot)
                "Engine ready. Resources and text bundle loaded (" +
                        Engine.bundle().getString("GUI.unsupportedRom").length + " chars test)."
            } catch (t: Throwable) {
                "Engine failed to start: $t"
            }
            ui { status.value = msg; busy.value = false }
        }
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { Surface { Screen() } } }
    }

    private fun ui(block: () -> Unit) = runOnUiThread(block)

    @Composable
    private fun Screen() {
        var seed by remember { mutableStateOf("1234567890") }
        val pickRom = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) loadRom(uri)
        }
        val pickRnqs = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) pickSettings(uri)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("UPR ZX for Android (unofficial) - feasibility spike", style = MaterialTheme.typography.titleMedium)
            Text(status.value)
            Button(onClick = { pickRom.launch(arrayOf("*/*")) }, enabled = !busy.value) { Text("Pick ROM") }
            if (romText.value.isNotEmpty()) Text(romText.value, fontFamily = FontFamily.Monospace)
            mascot.value?.let {
                Image(it.asImageBitmap(), contentDescription = "Mascot", filterQuality = FilterQuality.None,
                    modifier = Modifier.size(144.dp))
            }
            Button(onClick = { pickRnqs.launch(arrayOf("*/*")) }, enabled = !busy.value) { Text("Pick settings (.rnqs, optional)") }
            Text(settingsText.value)
            OutlinedTextField(seed, { seed = it.filter { c -> c.isDigit() || c == '-' } }, label = { Text("Seed") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            Button(onClick = { randomize(seed.toLongOrNull() ?: 0L) }, enabled = !busy.value && romFile != null) {
                Text("Randomize (output is hashed, then deleted)")
            }
            if (busy.value) LinearProgressIndicator(Modifier.fillMaxWidth()) // indeterminate: no invented percentages
            if (result.value.isNotEmpty()) Text(result.value, fontFamily = FontFamily.Monospace)
        }
    }

    private fun displayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0) ?: "rom.bin"
        }
        return "rom.bin"
    }

    /** Keeps letters, digits, dot, dash, underscore and the extension (NDSRom/NCCH need one). */
    private fun sanitise(name: String): String {
        val clean = name.replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_')
        return if (clean.contains('.')) clean else "$clean.bin"
    }

    private fun copyToWork(uri: Uri, name: String): File {
        val out = File(workDir, name)
        contentResolver.openInputStream(uri)!!.use { input -> out.outputStream().use { input.copyTo(it, 1 shl 20) } }
        return out
    }

    private fun loadRom(uri: Uri) {
        busy.value = true
        status.value = "Copying ROM into app storage..."
        engineThread.execute {
            try {
                closeLoaded()
                workDir.listFiles()?.forEach { if (it.name != rnqsFile?.name) it.delete() }
                val name = sanitise(displayName(uri))
                val size = contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
                val free = StatFs(workDir.path).availableBytes
                if (size > 0 && free < 4 * size) {
                    ui { status.value = "Not enough free space: need about ${SpikeUtil.mb(4 * size)} MB, have ${SpikeUtil.mb(free)} MB" }
                    return@execute
                }
                val file = copyToWork(uri, name)
                romFile = file
                ui { status.value = "Loading..." }
                val rom = Engine.load(file)
                loaded = rom
                val i = rom.info()
                val img = rom.mascot()
                val bmp = img?.let { Bitmap.createBitmap(it.pixels, it.width, it.height, Bitmap.Config.ARGB_8888) }
                ui {
                    romText.value = "${i.name} (${i.code}), Gen ${i.generation}\nSupport: ${i.supportLevel}, " +
                            "recognised unmodified: ${i.valid}\nSize: ${SpikeUtil.mb(file.length())} MB"
                    mascot.value = bmp
                    status.value = "ROM loaded."
                }
            } catch (e: EngineException) {
                ui { status.value = "Could not load (${e.kind}): ${e.message}" }
            } catch (t: Throwable) {
                ui { status.value = "Could not load: $t" }
            } finally {
                ui { busy.value = false }
            }
        }
    }

    private fun pickSettings(uri: Uri) {
        engineThread.execute {
            try {
                val f = copyToWork(uri, "settings.rnqs")
                val s = Engine.readSettings(f)
                rnqsFile = f
                ui { settingsText.value = "Settings: ${displayName(uri)}" + if (s.isUpdatedFromOldVersion) " (from an older version)" else "" }
            } catch (t: Throwable) {
                ui { settingsText.value = "Could not read settings: $t" }
            }
        }
    }

    private fun closeLoaded() {
        try { loaded?.close() } catch (_: Throwable) { }
        loaded = null
    }

    private fun randomize(seed: Long) {
        val file = romFile ?: return
        busy.value = true
        result.value = ""
        status.value = "Randomizing and saving..."
        engineThread.execute {
            val sampler = MemorySampler(engineRoot)
            var text: String
            val start = System.currentTimeMillis()
            try {
                // The engine changes its data while randomizing: always start from a fresh load (desktop reinitializeRomHandler).
                if (loaded == null) loaded = Engine.load(file)
                val rom = loaded!!
                val settings = rnqsFile?.let { Engine.readSettings(it) } ?: Settings().apply {
                    selectedEXPCurve = ExpCurve.MEDIUM_FAST // the GUI's default; romName is set by the facade
                }
                val tweak = rom.tweakForRom(settings)
                val out = File(workDir, "output." + rom.info().defaultExtension)
                out.delete()
                sampler.start()
                val r = rom.randomize(settings, seed, out, false, ProgressListener.NONE)
                sampler.stop()
                val seconds = (System.currentTimeMillis() - start) / 1000.0
                text = "Done in %.1f s\nOutput SHA-256: %s\nOutput size: %d MB\nCheck value: %d\nLog SHA-256 (normalised): %s\n".format(
                    seconds, SpikeUtil.sha256(out), SpikeUtil.mb(out.length()), r.checkValue,
                    SpikeUtil.sha256(SpikeUtil.normaliseLog(r.logBytes()))) +
                        "Peak Java heap: ${SpikeUtil.mb(sampler.peakJavaHeapBytes)} MB (limit ${SpikeUtil.mb(Runtime.getRuntime().maxMemory())} MB)\n" +
                        "Peak process memory (PSS): ${sampler.peakPssKb / 1024} MB\n" +
                        "Peak native heap: ${SpikeUtil.mb(sampler.peakNativeHeapBytes)} MB\n" +
                        "Peak temp files: ${SpikeUtil.mb(sampler.peakWorkDirBytes)} MB\n" +
                        (if (tweak.isChangedStarter) "Note: a custom starter was changed for this ROM.\n" else "")
                out.delete()
            } catch (e: EngineException) {
                sampler.stop()
                text = "FAILED (${e.kind}): ${e.message}\nPeak Java heap: ${SpikeUtil.mb(sampler.peakJavaHeapBytes)} MB"
            } catch (t: Throwable) {
                sampler.stop()
                text = "FAILED: $t"
            } finally {
                closeLoaded() // also deletes the engine's extracted files
            }
            ui { result.value = text; status.value = "Ready."; busy.value = false }
        }
    }

    override fun onDestroy() {
        engineThread.execute { closeLoaded() }
        engineThread.shutdown()
        super.onDestroy()
    }
}
