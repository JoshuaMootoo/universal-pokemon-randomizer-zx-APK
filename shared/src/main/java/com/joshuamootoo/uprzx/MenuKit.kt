/*
 * The building blocks of every screen, drawn in the current menu style (MenuStyle, 1.4.0): bars, frames, buttons, ticks, tabs.
 *
 * Button, OutlinedButton, Checkbox, RadioButton, Switch, Slider, AlertDialog and LinearProgressIndicator have the names of
 * their Material counterparts on purpose: Kotlin prefers a function of this package over one from a star import
 * (androidx.compose.material3.*), so every screen gets the styled version without having to ask for it.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.floor
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.material3.LinearProgressIndicator as MaterialProgress
import androidx.compose.material3.Slider as MaterialSlider

internal val LocalMenu = staticCompositionLocalOf { MenuColors(MenuStyle.TOUCH, AppTheme.STANDARD, false) }

/** True inside a frame, where rows need no frame of their own. */
private val LocalFramed = compositionLocalOf { false }

/** True while no game is open: DS and 3DS buttons are then squarer, with rounded corners, instead of pills (Joshua). */
private val LocalSquarer = staticCompositionLocalOf { false }

/** Shadow of the text on the current surface, 0 = none. */
private val LocalInkShadow = compositionLocalOf { 0 }

// ---------------------------------------------------------------- theme

private fun scheme(m: MenuColors): ColorScheme {
    val base = if (m.dark) darkColorScheme() else lightColorScheme()
    val text = Color(m.text)
    val card = Color(m.card)
    return base.copy(
        primary = Color(m.accent), onPrimary = Color(m.onAccent),
        primaryContainer = Color(m.slot), onPrimaryContainer = Color(m.onSlot),
        secondary = Color(m.accent), onSecondary = Color(m.onAccent), secondaryContainer = card, onSecondaryContainer = text,
        tertiary = Color(m.accent), onTertiary = Color(m.onAccent),
        background = Color(m.page), onBackground = text, surface = Color(m.page), onSurface = text, surfaceTint = Color.Transparent,
        surfaceVariant = card, onSurfaceVariant = text,
        surfaceContainerLowest = card, surfaceContainerLow = card, surfaceContainer = card, surfaceContainerHigh = card,
        surfaceContainerHighest = card,
        outline = Color(m.accent), outlineVariant = Color(m.accent), error = Color(m.error), onError = Color(m.onAccent),
    )
}

private fun typography(style: MenuStyle): Typography {
    fun t(family: FontFamily, size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)
    return when (style) {
        MenuStyle.GAME_BOY -> {
            val title = MenuFonts.pixelTitle
            val text = MenuFonts.pixelText
            Typography(headlineSmall = t(title, 15, 22), titleLarge = t(title, 14, 21), titleMedium = t(title, 12, 18), titleSmall = t(title, 12, 18),
                bodyLarge = t(text, 21, 24), bodyMedium = t(text, 21, 24), bodySmall = t(text, 18, 20),
                labelLarge = t(title, 12, 18), labelMedium = t(text, 19, 21), labelSmall = t(text, 18, 20))
        }
        MenuStyle.ADVANCE -> {
            val f = MenuFonts.advance
            Typography(headlineSmall = t(f, 27, 30), titleLarge = t(f, 26, 29), titleMedium = t(f, 23, 26), titleSmall = t(f, 21, 24),
                bodyLarge = t(f, 21, 25), bodyMedium = t(f, 21, 25), bodySmall = t(f, 18, 21),
                labelLarge = t(f, 22, 25), labelMedium = t(f, 18, 20), labelSmall = t(f, 17, 19))
        }
        MenuStyle.TOUCH -> {
            val f = MenuFonts.touch
            val b = FontWeight.Bold
            val m = FontWeight.Medium
            Typography(headlineSmall = t(f, 21, 27, b), titleLarge = t(f, 20, 25, b), titleMedium = t(f, 17, 22, b), titleSmall = t(f, 15, 20, b),
                bodyLarge = t(f, 16, 22, m), bodyMedium = t(f, 15, 21, m), bodySmall = t(f, 13, 18, m),
                labelLarge = t(f, 16, 21, b), labelMedium = t(f, 13, 17, m), labelSmall = t(f, 12, 16, m))
        }
    }
}

private fun shapes(style: MenuStyle): Shapes {
    fun all(r: Dp) = RoundedCornerShape(r).let { Shapes(it, it, it, it, it) }
    return when (style) {
        MenuStyle.GAME_BOY -> all(0.dp)
        MenuStyle.ADVANCE -> all(8.dp)
        MenuStyle.TOUCH -> all(18.dp)
    }
}

@Composable
internal fun MenuTheme(colors: MenuColors, squarer: Boolean = false, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalMenu provides colors, LocalSquarer provides squarer) {
        MaterialTheme(remember(colors) { scheme(colors) }, remember(colors.style) { shapes(colors.style) },
            remember(colors.style) { typography(colors.style) }) {
            CompositionLocalProvider(LocalContentColor provides Color(colors.text), content = content)
        }
    }

/** Content on a surface of its own: text colour, text shadow, and whether rows are already inside a frame. */
@Composable
private fun Ink(color: Int, shadow: Int, framed: Boolean, style: TextStyle? = null, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalContentColor provides Color(color), LocalInkShadow provides shadow, LocalFramed provides framed) {
        CompositionLocalProvider(LocalTextStyle provides (style ?: LocalTextStyle.current).inked(), content = content)
    }

/** The style with the shadow that text has on the current surface. */
@Composable
internal fun TextStyle.inked(): TextStyle {
    val c = LocalInkShadow.current
    val by = with(LocalDensity.current) { 1.dp.toPx() }
    return copy(shadow = if (c == 0) null else Shadow(Color(c), Offset(by, by), 0f))
}

// ---------------------------------------------------------------- drawing

/** A small picture from rows of characters; every character except '.' is a square in [color]. Whole pixels, so it stays sharp. */
private fun DrawScope.pixels(rows: List<String>, color: (Char) -> Color) {
    val cell = floor(minOf(size.width / rows[0].length, size.height / rows.size)).coerceAtLeast(1f)
    val left = floor((size.width - cell * rows[0].length) / 2)
    val top = floor((size.height - cell * rows.size) / 2)
    rows.forEachIndexed { y, row ->
        var x = 0
        while (x < row.length) {
            var end = x
            while (end < row.length && row[end] == row[x]) end++
            if (row[x] != '.') drawRect(color(row[x]), Offset(left + x * cell, top + y * cell), Size((end - x) * cell, cell))
            x = end
        }
    }
}

private val RIGHT = listOf("k...", "kk..", "kkk.", "kkkk", "kkk.", "kk..", "k...")
private val DOWN = listOf("kkkkkkk", ".kkkkk.", "..kkk..", "...k...")
private val UP = DOWN.reversed()
private val COG = listOf("...kkk...", ".k.kkk.k.", ".kkkkkkk.", "kkk...kkk", "kkk...kkk", "kkk...kkk", ".kkkkkkk.", ".k.kkk.k.", "...kkk...")

// Little cartridges drawn for this app, one shape per console.
private val CART_GB = listOf("kkkkkkkkkkk", "kwwwwwwwwwk", "kwkkkkkkkwk", "kwkccccckwk", "kwkccccckwk", "kwkccccckwk", "kwkkkkkkkwk", "kwwwwwwwwwk",
    "kwwwkkkwwwk", "kwwwwkwwwwk", ".kkkkkkkkk.")
private val CART_GBA = listOf(".kkkkkkkkkkk.", "kwwwwwwwwwwwk", "kwkkkkkkkkkwk", "kwkccccccckwk", "kwkccccccckwk", "kwkkkkkkkkkwk", "kwwwwwwwwwwwk",
    ".kkkkkkkkkkk.")
private val CART_DS = listOf("kkkkkkkkk.", "kwwwwwwwkk", "kwkkkkkwwk", "kwkccckwwk", "kwkccckwwk", "kwkccckwwk", "kwkkkkkwwk", "kwwwwwwwwk", "kkkkkkkkkk")

/** A cartridge or card with a label in the game's colour. Decoration: the row's text names the game. */
@Composable
internal fun Cartridge(game: String, generation: Int) {
    val theme = AppTheme.forGame(game)
    val label = Color(Shades.hsl(theme.hue, theme.strength, if (theme == AppTheme.BLACK || theme == AppTheme.BLACK_2) 0.25f else 0.55f))
    val rows = when (generation) { 1, 2 -> CART_GB; 3 -> CART_GBA; else -> CART_DS }
    Canvas(Modifier.size(39.dp, 33.dp)) {
        pixels(rows) { when (it) { 'k' -> Color(0xFF222222); 'w' -> Color.White; else -> label } }
    }
}

/** The arrow at the end of a row: "›", "▼" or "▲". */
@Composable
internal fun Arrow(which: String) {
    val color = LocalContentColor.current
    val touch = LocalMenu.current.style == MenuStyle.TOUCH
    Canvas(Modifier.size(16.dp)) {
        if (!touch) pixels(when (which) { "▼" -> DOWN; "▲" -> UP; else -> RIGHT }) { color }
        else rotate(when (which) { "▼" -> 90f; "▲" -> -90f; else -> 0f }) {
            val p = Path().apply { moveTo(size.width * 0.35f, size.height * 0.15f); lineTo(size.width * 0.7f, size.height * 0.5f); lineTo(size.width * 0.35f, size.height * 0.85f) }
            drawPath(p, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Game Boy corners: a box without its corner squares. */
private fun DrawScope.notched(color: Color, by: Float) {
    drawRect(color, Offset(by, 0f), Size(size.width - 2 * by, size.height))
    drawRect(color, Offset(0f, by), Size(size.width, size.height - 2 * by))
}

private fun DrawScope.round(color: Color, inset: Float, radius: Float, bottom: Float = inset) =
    drawRoundRect(color, Offset(inset, inset), Size(size.width - 2 * inset, size.height - inset - bottom), CornerRadius(maxOf(radius, 0f)))

private fun DrawScope.frame(m: MenuColors) {
    val u = 1.dp.toPx()
    when (m.style) {
        MenuStyle.GAME_BOY -> {
            notched(Color(m.frameDark), 3 * u)
            drawRect(Color(m.card), Offset(3 * u, 3 * u), Size(size.width - 6 * u, size.height - 6 * u))
            drawRect(Color(m.frame), Offset(7 * u, 7 * u), Size(size.width - 14 * u, size.height - 14 * u), style = Stroke(2 * u))
        }
        MenuStyle.ADVANCE -> {
            round(Color(m.frameDark), 0f, 14 * u)
            round(Color(m.frame), 2 * u, 12 * u)
            round(Color(m.card), 5 * u, 9 * u)
            round(Color(m.frameLight), 7 * u, 7 * u)
            round(Color(m.card), 9 * u, 5 * u)
        }
        MenuStyle.TOUCH -> {
            round(Color(m.frame), 0f, 18 * u)
            round(Color(m.card), 0f, 18 * u, bottom = 3 * u)
        }
    }
}

private fun MenuColors.framePadding() = when (style) {
    MenuStyle.GAME_BOY -> PaddingValues(18.dp)
    MenuStyle.ADVANCE -> PaddingValues(18.dp)
    MenuStyle.TOUCH -> PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 19.dp)
}

/** The page behind everything. */
@Composable
internal fun Modifier.menuPage(): Modifier {
    val m = LocalMenu.current
    return drawBehind {
        drawRect(Color(m.page))
        when (m.style) {
            MenuStyle.GAME_BOY -> {}
            MenuStyle.ADVANCE -> {
                val step = 8.dp.toPx()
                var y = step
                while (y < size.height) { drawRect(Color(m.page2), Offset(0f, y), Size(size.width, step)); y += 2 * step }
            }
            MenuStyle.TOUCH -> clipRect {
                val lean = size.height * 0.45f
                fun band(from: Float, to: Float, color: Int) = drawPath(Path().apply {
                    moveTo(from + lean, 0f); lineTo(to + lean, 0f); lineTo(to - lean * 0.2f, size.height); lineTo(from - lean * 0.2f, size.height); close()
                }, Color(color))
                band(-size.width - lean, 0f, m.page3)
                band(size.width * 0.35f, size.width * 0.65f, m.page2)
            }
        }
    }
}

// ---------------------------------------------------------------- bars and frames

/** Draws a bar over the full width of the screen: its content stays clear of a camera or side bar, its colour does not. */
@Composable
private fun Modifier.drawEdgeToEdge(draw: DrawScope.() -> Unit): Modifier {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val left = WindowInsets.safeDrawing.getLeft(density, direction).toFloat()
    val right = WindowInsets.safeDrawing.getRight(density, direction).toFloat()
    return drawBehind { inset(-left, 0f, -right, 0f) { draw() } }
}

/** A phone on its side: the bars are kept low, to leave room for the page. */
@Composable
internal fun shortScreen() = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp

/** The top bar, which also fills the space behind the phone's status bar. */
@Composable
internal fun HeaderBar(title: String, end: @Composable () -> Unit) {
    val m = LocalMenu.current
    val u = with(LocalDensity.current) { 1.dp.toPx() }
    val short = shortScreen()
    Box(Modifier.fillMaxWidth().drawEdgeToEdge {
        when (m.style) {
            MenuStyle.GAME_BOY -> {
                drawRect(Color(m.header))
                drawRect(Color(m.frameDark), Offset(0f, size.height - 3 * u), Size(size.width, 3 * u))
            }
            MenuStyle.ADVANCE -> {
                val bar = minOf(size.height, 64 * u)
                val top = size.height - bar
                drawRect(Color(m.header))
                drawRect(Color(m.frame), Offset(0f, top), Size(size.width, bar / 2))
                drawRect(Color(m.slotLow), Offset(0f, top + bar / 2), Size(size.width, bar / 2))
                drawRect(Color(m.frameLight), Offset(0f, top), Size(size.width, 3 * u))
                drawRect(Color(m.header), Offset(0f, size.height - 3 * u), Size(size.width, 3 * u))
            }
            MenuStyle.TOUCH -> {
                // A step near the right, with a line in the theme's colour under it.
                fun edge(color: Int, up: Float) = drawPath(Path().apply {
                    val low = size.height - up
                    val high = low - 12 * u
                    val x = size.width * 0.64f
                    moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, high); lineTo(x, high); lineTo(x - 12 * u, low); lineTo(0f, low); close()
                }, Color(color))
                edge(m.action, 0f)
                edge(m.header, 6 * u)
            }
        }
    }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
        Ink(m.onHeader, m.slotShadow, false) {
            Row(Modifier.fillMaxWidth().heightIn(min = if (short) 52.dp else 64.dp).padding(start = LocalSide.current, end = LocalSide.current - 8.dp, top = if (short) 2.dp else 6.dp,
                bottom = if (m.style == MenuStyle.TOUCH) 22.dp else 9.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                    // The app's name has a part in brackets, which goes under it.
                    Text(title.substringBefore(" ("), style = MaterialTheme.typography.titleLarge.inked())
                    if (" (" in title) Text("(" + title.substringAfter(" ("), style = MaterialTheme.typography.bodySmall.inked())
                }
                end()
            }
        }
    }
}

@Composable
internal fun CogButton(label: String, onClick: () -> Unit) {
    val touch = LocalMenu.current.style == MenuStyle.TOUCH
    val color = LocalContentColor.current
    Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) {
        Canvas(Modifier.size(if (touch) 26.dp else 28.dp)) {
            if (!touch) pixels(COG) { color }
            else {
                val u = size.width / 24
                for (a in 0 until 8) rotate(a * 45f) { drawRoundRect(color, Offset(10.2f * u, 1.2f * u), Size(3.6f * u, 5 * u), CornerRadius(u)) }
                drawCircle(color, 5.7f * u, style = Stroke(3.6f * u))
            }
        }
    }
}

/** The bottom bar, which also fills the space behind the phone's navigation bar. */
@Composable
internal fun FooterBar(content: @Composable ColumnScope.() -> Unit) {
    val m = LocalMenu.current
    val short = shortScreen()
    val inset = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
    if (m.style == MenuStyle.GAME_BOY) Box(inset.padding(start = LocalSide.current, end = LocalSide.current, top = if (short) 2.dp else 6.dp, bottom = if (short) 4.dp else 12.dp)) { Section("", content = content) }
    else Box(Modifier.fillMaxWidth().drawEdgeToEdge {
        drawRect(Color(m.footer))
        val line = if (m.style == MenuStyle.TOUCH) 6.dp.toPx() else 3.dp.toPx()
        drawRect(Color(if (m.style == MenuStyle.TOUCH) m.action else m.frameLight), size = Size(size.width, line))
    }.then(inset)) {
        Ink(m.onFooter, m.slotShadow, false) {
            Column(Modifier.padding(start = LocalSide.current, end = LocalSide.current, top = if (short) 10.dp else 16.dp, bottom = if (short) 6.dp else 12.dp), Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

/** A framed box with a title. */
@Composable
internal fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    val m = LocalMenu.current
    Box(Modifier.fillMaxWidth().drawBehind { frame(m) }) {
        Ink(m.text, m.textShadow, true) {
            Column(Modifier.fillMaxWidth().padding(m.framePadding()), Arrangement.spacedBy(10.dp)) {
                // Empty under a tab, which already names it.
                if (title.isNotEmpty()) Text(title, Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium.inked())
                content()
            }
        }
    }
}

@Composable
internal fun AlertDialog(onDismissRequest: () -> Unit, title: @Composable () -> Unit, confirmButton: @Composable () -> Unit,
                         text: @Composable () -> Unit, dismissButton: @Composable (() -> Unit)? = null) {
    val m = LocalMenu.current
    MaterialAlertDialog(onDismissRequest, confirmButton, Modifier.drawBehind { frame(m) }, dismissButton, title = title,
        text = { CompositionLocalProvider(LocalFlow provides false) { Ink(m.text, m.textShadow, true) { text() } } }, shape = RectangleShape, containerColor = Color.Transparent, tonalElevation = 0.dp)
}

// ---------------------------------------------------------------- buttons

private enum class Look { SLOT, QUIET, ACTION, ROW }

@Composable
private fun MenuButton(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, look: Look, chosen: Boolean, content: @Composable RowScope.() -> Unit) {
    val m = LocalMenu.current
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val lit = enabled && (chosen || pressed)
    val framed = LocalFramed.current
    val around = LocalContentColor.current
    val gameBoy = m.style == MenuStyle.GAME_BOY
    // Game Boy rows and quiet buttons, and DS quiet buttons, are only an outline (or nothing) on what is behind them.
    val bare = look == Look.QUIET && m.style != MenuStyle.ADVANCE || gameBoy && look == Look.ROW && framed
    // A switched-off button is dark on the dark bottom bar, and pale elsewhere.
    val paleOff = !enabled && m.style == MenuStyle.TOUCH && look == Look.SLOT
    val chosenRow = m.style == MenuStyle.TOUCH && look == Look.ROW && lit
    val ink = when {
        bare -> around.copy(alpha = if (enabled) 1f else 0.5f)
        look == Look.ROW && m.style != MenuStyle.ADVANCE -> if (chosenRow) Color(m.onHeader) else Color(m.text).copy(alpha = if (enabled) 1f else 0.5f)
        !enabled && gameBoy -> Color(m.accent)
        paleOff -> Color(m.text).copy(alpha = 0.6f)
        !enabled -> Color.White.copy(alpha = if (m.style == MenuStyle.TOUCH) 0.6f else 0.85f)
        look == Look.ACTION -> Color(m.onAction)
        else -> Color(m.onSlot)
    }
    val corner = if (LocalSquarer.current) 12.dp else 28.dp // 28: half the height of most buttons, so a pill
    val shadow = if (bare) LocalInkShadow.current else if (enabled) m.slotShadow else 0
    val pc = LocalPc.current
    Row(modifier.heightIn(min = if (pc) 36.dp else 50.dp).drawBehind {
        val u = 1.dp.toPx()
        when (m.style) {
            MenuStyle.GAME_BOY -> when {
                look == Look.ROW && framed -> {}
                look == Look.QUIET -> {
                    drawRect(ink, Offset(3 * u, 0f), Size(size.width - 6 * u, 3 * u))
                    drawRect(ink, Offset(3 * u, size.height - 3 * u), Size(size.width - 6 * u, 3 * u))
                    drawRect(ink, Offset(0f, 3 * u), Size(3 * u, size.height - 6 * u))
                    drawRect(ink, Offset(size.width - 3 * u, 3 * u), Size(3 * u, size.height - 6 * u))
                }
                look == Look.ROW -> frame(m)
                !enabled -> {
                    drawRect(Color(m.card))
                    drawRect(Color(m.accent), Offset(u, u), Size(size.width - 2 * u, size.height - 2 * u),
                        style = Stroke(2 * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6 * u, 6 * u))))
                }
                else -> {
                    notched(Color(m.slot), 3 * u)
                    drawRect(Color(m.frame), Offset(4 * u, 4 * u), Size(size.width - 8 * u, size.height - 8 * u), style = Stroke(2 * u))
                }
            }
            MenuStyle.ADVANCE -> {
                val top = when { !enabled -> Color(0xFF74746F); look == Look.ACTION -> Color(m.action); look == Look.QUIET -> Color(m.slotLow); else -> Color(m.slot) }
                val low = when { !enabled -> Color(0xFF666661); look == Look.ACTION -> Color(m.actionLow); look == Look.QUIET -> Color(m.frameDark); else -> Color(m.slotLow) }
                val ring = lit || enabled && look == Look.ACTION
                fun plate(color: Color, inset: Float) = drawPath(Path().apply {
                    val big = CornerRadius(maxOf(14 * u - inset, 0f))
                    val small = CornerRadius(maxOf(6 * u - inset, 0f))
                    addRoundRect(RoundRect(inset, inset, size.width - inset, size.height - inset, big, small, big, small))
                }, color)
                plate(if (ring) Color(m.select) else Color(m.frameDark), 0f)
                plate(if (enabled) Color(m.frameLight) else Color(0xFF9A9A94), if (ring) 3 * u else 2 * u)
                plate(low, 4 * u)
                // The upper half, cut from the same shape.
                clipRect(bottom = size.height / 2) { plate(top, 4 * u) }
            }
            MenuStyle.TOUCH -> {
                val r = minOf(size.height / 2, corner.toPx())
                when {
                    look == Look.QUIET -> drawRoundRect(ink, Offset(u, u), Size(size.width - 2 * u, size.height - 2 * u), CornerRadius(r), style = Stroke(2 * u))
                    chosenRow -> { round(Color(m.select), 0f, r); round(Color(m.header), 3 * u, r - 3 * u) }
                    look == Look.ROW && framed ->
                        drawRoundRect(Color(m.frame), Offset(u, u), Size(size.width - 2 * u, size.height - 2 * u), CornerRadius(r), style = Stroke(2 * u))
                    look == Look.ROW -> { round(Color(m.frame), 0f, r); round(Color(m.card), 0f, r, bottom = 3 * u) }
                    !enabled -> round(if (paleOff) Color(m.frame).copy(alpha = 0.45f) else Color(0xFF363A42), 0f, r)
                    look == Look.ACTION -> { round(Color.White, 0f, r); round(Color(m.action), 3 * u, r - 3 * u) }
                    else -> { round(Color(m.slot), 0f, r); if (pressed) round(Color.White.copy(alpha = 0.25f), 0f, r) }
                }
            }
        }
    }.then(if (pc && enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier).clickable(touches, null, enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = if (bare && look == Look.ROW) 0.dp else 14.dp, vertical = if (!pc) 8.dp else if (gameBoy && look == Look.ROW && !framed) 11.dp /* the frame */ else 5.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        CompositionLocalProvider(LocalContentColor provides ink, LocalInkShadow provides shadow) {
            // The cursor: always there on the main button, otherwise on the row that is pressed or open.
            if (gameBoy && (look == Look.ROW || look == Look.ACTION)) Canvas(Modifier.size(12.dp, 21.dp)) {
                if (lit || enabled && look == Look.ACTION) pixels(RIGHT) { ink }
            }
            CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.labelLarge.inked()) { content() }
        }
    }
}

/** An ordinary filled button. */
@Composable
internal fun Button(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    MenuButton(onClick, modifier, enabled, Look.SLOT, false, content)

/** A less important button. */
@Composable
internal fun OutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    MenuButton(onClick, modifier, enabled, Look.QUIET, false, content)

/** The one main button of the app. */
@Composable
internal fun ActionButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    MenuButton(onClick, modifier.heightIn(min = if (LocalPc.current) 44.dp else 58.dp), enabled, Look.ACTION, false, content)

/** A menu row: opens a page or a list ("›"), or folds out ("▼", "▲" when open). [heading] is a small line above the text. */
@Composable
internal fun PickButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                        heading: String? = null, arrow: String = "›", /** Text to the left and arrow to the right of a wide button. */ fill: Boolean = !LocalFlow.current,
                        icon: @Composable (() -> Unit)? = null) =
    MenuButton(onClick, modifier.heightIn(min = if (LocalPc.current) 40.dp else 56.dp), enabled, Look.ROW, arrow == "▲") {
        icon?.invoke()
        Column(Modifier.weight(1f, fill)) {
            if (heading != null) Text(heading, style = MaterialTheme.typography.labelMedium.inked())
            Text(text, style = MaterialTheme.typography.titleMedium.inked())
        }
        Arrow(arrow)
    }

@Composable
internal fun MenuTabs(labels: List<String>, selected: Int, choose: (Int) -> Unit) {
    val m = LocalMenu.current
    Row(Modifier.fillMaxWidth().then(when (m.style) {
        MenuStyle.GAME_BOY -> Modifier
        // The tabs stand on a line, also where nothing is directly under them.
        MenuStyle.ADVANCE -> Modifier.drawWithContent {
            drawContent()
            drawRect(Color(m.frame), Offset(0f, size.height - 4.dp.toPx()), Size(size.width, 4.dp.toPx()))
        }
        MenuStyle.TOUCH -> Modifier.drawBehind { round(Color(m.header), 0f, size.height / 2) }.padding(5.dp)
    }).selectableGroup(),
        Arrangement.spacedBy(4.dp), Alignment.Bottom) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            val ink = when (m.style) {
                MenuStyle.GAME_BOY -> if (on) m.onSlot else m.text
                MenuStyle.ADVANCE -> if (on) m.accent else m.onSlot
                MenuStyle.TOUCH -> if (on) m.onAction else m.onHeader
            }
            Box(Modifier.weight(if (m.style == MenuStyle.GAME_BOY) label.length + 3f else 1f)
                .heightIn(min = if (m.style == MenuStyle.ADVANCE && on) 54.dp else 48.dp).drawBehind {
                    val u = 1.dp.toPx()
                    when (m.style) {
                        MenuStyle.GAME_BOY -> {
                            drawRect(Color(m.frameDark))
                            if (!on) drawRect(Color(m.card), Offset(3 * u, 3 * u), Size(size.width - 6 * u, size.height - 6 * u))
                        }
                        MenuStyle.ADVANCE -> {
                            // Round at the top only: the rest is below the edge and cut off.
                            clipRect {
                                drawRoundRect(Color(m.frame), size = Size(size.width, size.height + 14 * u), cornerRadius = CornerRadius(12 * u))
                                drawRoundRect(Color(if (on) m.card else m.slotLow), Offset(3 * u, 3 * u), Size(size.width - 6 * u, size.height + 14 * u), CornerRadius(9 * u))
                            }
                        }
                        MenuStyle.TOUCH -> if (on) round(Color(m.action), 0f, size.height / 2)
                    }
                }.selectable(on, role = Role.Tab) { choose(i) }.padding(horizontal = 4.dp, vertical = 8.dp), Alignment.Center) {
                Ink(ink, if (on) 0 else m.slotShadow, false) {
                    Text(label, style = MaterialTheme.typography.labelLarge.let { if (m.style == MenuStyle.GAME_BOY) it.copy(fontSize = 11.sp) else it }.inked(), maxLines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- ticks, switches, sliders

@Composable
private fun markColors(enabled: Boolean): Pair<Color, Color> {
    val m = LocalMenu.current
    val alpha = if (enabled) 1f else 0.4f
    val line = if (m.style == MenuStyle.GAME_BOY) m.text else m.accent
    val mark = if (m.style == MenuStyle.GAME_BOY) m.text else m.select
    return Color(line).copy(alpha = alpha) to Color(mark).copy(alpha = alpha)
}

@Composable
internal fun Checkbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val (line, mark) = markColors(enabled)
    val radius = when (LocalMenu.current.style) { MenuStyle.GAME_BOY -> 0.dp; MenuStyle.ADVANCE -> 4.dp; MenuStyle.TOUCH -> 7.dp }
    Box(if (onCheckedChange == null) modifier else modifier.size(rowHeight()).toggleable(checked, enabled, Role.Checkbox, onValueChange = onCheckedChange), Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val u = 1.dp.toPx()
            drawRoundRect(line, Offset(1.5f * u, 1.5f * u), Size(21 * u, 21 * u), CornerRadius(radius.toPx()), style = Stroke(3 * u))
            if (checked) drawRoundRect(mark, Offset(6 * u, 6 * u), Size(12 * u, 12 * u), CornerRadius(radius.toPx() / 2))
        }
    }
}

@Composable
internal fun RadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val (line, mark) = markColors(enabled)
    val gameBoy = LocalMenu.current.style == MenuStyle.GAME_BOY
    Box(if (onClick == null) modifier else modifier.size(rowHeight()).selectable(selected, enabled, Role.RadioButton, onClick = onClick), Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val u = 1.dp.toPx()
            if (gameBoy) { // the cursor points at the chosen line, a dot marks the others
                if (selected) pixels(RIGHT) { mark } else drawRect(line, Offset(10 * u, 10 * u), Size(4 * u, 4 * u))
            } else {
                drawCircle(line, 10.5f * u, style = Stroke(3 * u))
                if (selected) drawCircle(mark, 6 * u)
            }
        }
    }
}

@Composable
internal fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val m = LocalMenu.current
    val (line, mark) = markColors(enabled)
    Canvas(if (onCheckedChange == null) modifier.size(48.dp, 28.dp) else modifier.toggleable(checked, enabled, Role.Switch, onValueChange = onCheckedChange).size(48.dp, 28.dp)) {
        val u = 1.dp.toPx()
        val r = when (m.style) { MenuStyle.GAME_BOY -> 0f; MenuStyle.ADVANCE -> 6 * u; MenuStyle.TOUCH -> 14 * u }
        if (checked) round(mark, 0f, r)
        else drawRoundRect(line, Offset(1.5f * u, 1.5f * u), Size(size.width - 3 * u, size.height - 3 * u), CornerRadius(maxOf(r - 1.5f * u, 0f)), style = Stroke(3 * u))
        val knob = Size(18 * u, 18 * u)
        drawRoundRect(if (checked) Color(m.card) else line, Offset(if (checked) size.width - 23 * u else 5 * u, 5 * u), knob,
            CornerRadius(if (m.style == MenuStyle.TOUCH) 9 * u else r / 2))
    }
}

/** A bar that fills up, like the games' HP bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Slider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                    valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0, onValueChangeFinished: (() -> Unit)? = null) {
    val m = LocalMenu.current
    val (line, mark) = markColors(enabled)
    val part = if (valueRange.endInclusive > valueRange.start) (value - valueRange.start) / (valueRange.endInclusive - valueRange.start) else 0f
    val state = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
    state.value = value
    MaterialSlider(state, onValueChange, modifier, enabled, onValueChangeFinished,
        thumb = {
            Canvas(Modifier.size(20.dp, 28.dp)) {
                val r = when (m.style) { MenuStyle.GAME_BOY -> 0f; MenuStyle.ADVANCE -> 5.dp.toPx(); MenuStyle.TOUCH -> 10.dp.toPx() }
                round(line, 0f, r)
                round(Color(m.card), 3.dp.toPx(), r - 3.dp.toPx())
            }
        },
        track = {
            Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                val u = 1.dp.toPx()
                val r = if (m.style == MenuStyle.GAME_BOY) 0f else size.height / 2
                round(line, 0f, r)
                round(Color(m.card), 2 * u, r - 2 * u)
                val full = (size.width - 8 * u) * part.coerceIn(0f, 1f)
                if (full > 0f) drawRoundRect(mark, Offset(4 * u, 4 * u), Size(full, size.height - 8 * u), CornerRadius(maxOf(r - 4 * u, 0f)))
            }
        })
}

@Composable
internal fun LinearProgressIndicator(modifier: Modifier = Modifier) {
    val m = LocalMenu.current
    val on = if (m.style == MenuStyle.GAME_BOY) m.text else m.select
    MaterialProgress(modifier.height(8.dp).clip(MaterialTheme.shapes.small), color = Color(on), trackColor = LocalContentColor.current.copy(alpha = 0.25f))
}
