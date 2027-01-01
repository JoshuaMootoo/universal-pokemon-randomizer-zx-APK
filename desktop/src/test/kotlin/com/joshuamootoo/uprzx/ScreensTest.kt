/*
 * Opens every page in PC windows of different sizes and saves a picture of each in desktop/build/screens, to look at.
 * No ROMs: the open game is a stand-in that only has a name, so its options are the ones the rules show for it.
 * Part of "UPR ZX for Android (unofficial)", GPLv3.
 */
package com.joshuamootoo.uprzx

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import com.dabomstew.pkrandom.pokemon.Pokemon
import com.dabomstew.pkrandom.romhandlers.RomHandler
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import uprzx.core.options.OptionModel
import java.io.File
import java.lang.reflect.Proxy
import javax.imageio.ImageIO

@OptIn(ExperimentalTestApi::class)
class ScreensTest {
    @get:Rule val temp = TemporaryFolder()
    private val out = File("build/screens").apply { mkdirs() }

    private val pokes = listOf(null) + (1..30).map { i -> Pokemon().apply { number = i; name = "P$i" } }

    /** As in OptionModelTest. */
    private fun handler(gen: Int): RomHandler = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(RomHandler::class.java)) { _, m, _ ->
        when (m.name) {
            "generationOfPokemon" -> gen
            "getROMName" -> "Test"
            "getPokemon", "getPokemonInclFormes" -> pokes
            "getStarters" -> pokes.subList(1, 4)
            "abilitiesPerPokemon" -> if (gen >= 3) 2 else 0
            "canChangeStaticPokemon", "hasShopRandomization", "hasMoveTutors" -> gen >= 3
            "miscTweaksAvailable" -> -1
            else -> when (m.returnType) { java.lang.Boolean.TYPE -> false; Integer.TYPE -> 0; else -> null }
        }
    } as RomHandler

    private fun controller(): Controller {
        // One folder for the whole run: the engine can only be started once in a process.
        val c = Controller(DesktopPlatform(File(System.getProperty("java.io.tmpdir"), "uprzx-screens"), temp.root))
        val end = System.currentTimeMillis() + 30_000
        while (!c.state.value.engineReady && System.currentTimeMillis() < end) Thread.sleep(20)
        assertNull(c.state.value.error?.report)
        assertTrue(c.state.value.engineReady)
        return c
    }

    @Suppress("UNCHECKED_CAST")
    private fun Controller.pretend(change: (UiState) -> UiState) =
        (javaClass.getDeclaredField("_state").apply { isAccessible = true }.get(this) as MutableStateFlow<UiState>).let { it.value = change(it.value) }

    private fun game(gen: Int, name: String, is3DS: Boolean = false) =
        RomUi("$name.rom", name, "CPUE", gen, "Complete", true, null, is3DS, null)

    private fun window(width: Int, height: Int, c: Controller, use: ComposeUiTest.((String) -> Unit) -> Unit) = runDesktopComposeUiTest(width = width, height = height) {
        setContent { UprzxScreen(c, pc = true) }
        use { name ->
            waitForIdle()
            ImageIO.write((this as DesktopComposeUiTest).captureToImage().toAwtImage(), "png", File(out, "$name-$width.png"))
        }
    }

    private val library = listOf("Pokemon Red (U)" to 1, "Pokemon Crystal (U)" to 2, "Emerald (U)" to 3, "Fire Red (U) 1.0" to 3, "Pokemon Diamond (U)" to 4,
        "Pokemon Platinum (U)" to 4, "Pokemon HeartGold (U)" to 4, "Pokemon Black (U)" to 5, "Pokemon White 2 (U)" to 5, "Pokemon X" to 6, "Pokemon Ultra Sun" to 7)
        .mapIndexed { i, (n, g) -> LibraryGame(FileRef("/$n"), "$n.rom", "", GameId(n, g), List(i % 3) { "Settings $it" }) }

    @Test fun aNameCanBeTypedAndEnteredWithoutTheMouse() = runDesktopComposeUiTest {
        var saved: String? = null
        setContent { PcWindow { NameDialog("Rename", "Old", { null }, blocked = false, close = {}) { saved = it } } }
        val box = onNode(hasSetTextAction())
        waitForIdle()
        box.assertIsFocused()
        box.performTextInput("New")
        box.performKeyInput { pressKey(Key.Enter) }
        runOnIdle { assertEquals("New", saved) } // typing replaced the old name
    }

    @Test fun aSavedFolderCanBeShown() {
        val c = controller()
        c.pretend { it.copy(welcomed = true, folderName = "UPRZX/Output", rom = game(6, "Pokemon X", true),
            result = ResultUi("X", null, "UPRZX/Output", 1, null, emptyList(), null, null, file = FileRef("/X"), isFolder = true)) }
        window(1180, 820, c) { onNodeWithText("Show in folder").assertExists() }
    }

    @Test fun everyPageOpens() {
        for ((w, h) in listOf(1180 to 820, 1600 to 900, 560 to 760)) {
            val c = controller()
            c.pretend { it.copy(welcomed = false, folderName = null) }
            window(w, h, c) { shot ->
                shot("1-welcome")
                c.pretend { it.copy(welcomed = true, folderName = "UPRZX/Output", romsFolderName = "UPRZX/Roms", library = library) }
                shot("2-games")
                onNodeWithContentDescription(APP_SETTINGS).performClick()
                shot("3-app-settings")
                onNodeWithText(NAMES).performScrollTo().performClick()
                waitUntil(timeoutMillis = 10_000) { c.names.loaded }
                shot("4-names")
                onNodeWithText("Back").performClick()
                onNodeWithText(BATCH).performScrollTo().performClick()
                shot("5-batch")
                onNodeWithText("Back").performClick()
                onNodeWithText("Version, credits and licences").performScrollTo().performClick()
                shot("6-about")
                onNodeWithText("Back").performClick()
                runOnIdle { assertTrue(Back.press()) } // Esc
                onNodeWithText("Your games").assertExists()

                for ((gen, name) in listOf(4 to "Pokemon Platinum (U)", 1 to "Pokemon Red (U)", 3 to "Emerald (U)", 6 to "Pokemon X")) {
                    val model = OptionModel(handler(gen))
                    c.pretend { it.copy(rom = game(gen, name, gen == 6), options = model.snapshot(null), saved = listOf("Nuzlocke", "Race"),
                        patchList = listOf("Main patch", "Faster text", "Shiny rate").map { n -> PatchStore.Entry(n, uprzx.core.patch.PatchFormat.XDELTA, 2_000_000, name, null) }) }
                    shot("7-game-gen$gen")
                    if (gen != 4) continue
                    onAllNodesWithText(model.snapshot(null)[3].title)[0].performScrollTo().performClick()
                    shot("8-options")
                    onNodeWithText("Saved settings (2)").performScrollTo().performClick()
                    shot("9-saved")
                    onNodeWithText("Back").performClick()
                    onNodeWithText("None").performScrollTo().performClick()
                    shot("10-patches")
                    onNodeWithText("Back").performClick()
                    onNodeWithText("Use a premade seed").performScrollTo().performClick()
                    shot("11-preset")
                    onNodeWithText("Back").performClick()
                    // With a picture, and with patches in use.
                    val picture = androidx.compose.ui.graphics.ImageBitmap(80, 80)
                    androidx.compose.ui.graphics.Canvas(picture).drawCircle(androidx.compose.ui.geometry.Offset(40f, 40f), 36f, androidx.compose.ui.graphics.Paint())
                    c.pretend { it.copy(rom = it.rom!!.copy(mascot = picture)) }
                    shot("12-picture")
                    c.pretend { it.copy(rom = it.rom!!.copy(patches = listOf("Main patch", "Faster text")), ticked = listOf("Main patch", "Faster text")) }
                    shot("13-patched")
                    c.pretend { it.copy(ticked = emptyList()) }
                }
            }
        }
    }
}
