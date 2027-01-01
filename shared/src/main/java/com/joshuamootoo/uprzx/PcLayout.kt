/*
 * How pages are laid out. On a phone everything is one column of full-width buttons. In a PC window the boxes go from left
 * to right in as many columns as fit, and buttons are only as big as their text (Joshua, for the Windows version).
 * The screens are the same code: these building blocks do nothing on a phone.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Space between the edge of the screen and a page's content. A wide window has more, so lines do not get too long. */
val LocalSide = compositionLocalOf { 16.dp }

/** A PC window: a mouse is precise, so rows and buttons can be lower. */
val LocalPc = compositionLocalOf { false }

/** Buttons are as wide as their text and stand next to each other, instead of one full-width button under the other. */
val LocalFlow = compositionLocalOf { false }

private val WIDEST = 1240.dp
/** For a page that is one list. */
internal val WIDEST_LIST = 860.dp
private val WIDEST_BOX = 620.dp

@Composable
internal fun PcWindow(content: @Composable () -> Unit) = BoxWithConstraints {
    CompositionLocalProvider(LocalPc provides true, LocalFlow provides true, LocalMinimumInteractiveComponentSize provides 32.dp,
        LocalSide provides maxOf(16.dp, (maxWidth - WIDEST) / 2), content = content)
}

/** For a button on a page: the full width on a phone. */
@Composable
internal fun Modifier.across(): Modifier = if (LocalFlow.current) this else fillMaxWidth()

/** The least height of a row that can be tapped or clicked. */
@Composable
internal fun rowHeight(): Dp = if (LocalPc.current) 32.dp else 48.dp

/** Buttons that belong together: next to each other where there is room. */
@Composable
internal fun Buttons(content: @Composable () -> Unit) {
    if (LocalFlow.current) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    else content()
}

/**
 * Boxes from left to right, in as many equal columns of at least [min] as fit; each goes where there is most room, so low and
 * tall ones fill the page. A few boxes share the width, but never get wider than [WIDEST_BOX].
 * [level]: line by line instead, with all boxes of a line equally high, and no line with only one box after longer ones.
 */
@Composable
internal fun Tiles(min: Dp, level: Boolean = false, content: @Composable () -> Unit) {
    if (!LocalPc.current) return content()
    Layout(content, Modifier.fillMaxWidth()) { boxes, c ->
        val space = 12.dp.roundToPx()
        val fit = maxOf(1, (c.maxWidth + space) / (min.roundToPx() + space))
        val fewest = (c.maxWidth + space - 1) / (WIDEST_BOX.roundToPx() + space) + 1
        var columns = boxes.size.coerceIn(minOf(fewest, fit), fit)
        if (level && columns > 2 && boxes.size % columns == 1) columns--
        val width = (c.maxWidth - space * (columns - 1)) / columns
        val least = if (!level) IntArray(boxes.size) else
            boxes.chunked(columns).flatMap { line -> line.maxOf { it.minIntrinsicHeight(width) }.let { h -> line.map { h } } }.toIntArray()
        val bottoms = IntArray(columns)
        val placed = boxes.mapIndexed { n, b ->
            val p = b.measure(Constraints(width, width, least[n]))
            val at = if (level) n % columns else bottoms.indices.minBy { bottoms[it] }
            val y = bottoms[at]
            bottoms[at] += p.height + space
            Triple(p, at * (width + space), y)
        }
        layout(c.maxWidth, maxOf(0, bottoms.max() - space)) { placed.forEach { (p, x, y) -> p.placeRelative(x, y) } }
    }
}

/** Rows (buttons, choices) from left to right, line by line, in as many equal columns of at least [min] as fit. */
@Composable
internal fun Grid(min: Dp, gapX: Dp = 8.dp, gapY: Dp = 8.dp, content: @Composable () -> Unit) {
    if (!LocalPc.current) return content()
    CompositionLocalProvider(LocalFlow provides false) {
        Layout(content, Modifier.fillMaxWidth()) { cells, c ->
            val x = gapX.roundToPx()
            val y = gapY.roundToPx()
            val columns = maxOf(1, (c.maxWidth + x) / (min.roundToPx() + x))
            val width = (c.maxWidth - x * (columns - 1)) / columns
            // All in a line are as high as the highest.
            val lines = cells.chunked(columns).map { line ->
                val height = line.maxOf { it.minIntrinsicHeight(width) }
                line.map { it.measure(Constraints(width, width, height)) }
            }
            val heights = lines.map { l -> l.maxOf { it.height } }
            layout(c.maxWidth, heights.sum() + y * maxOf(0, lines.size - 1)) {
                var top = 0
                lines.forEachIndexed { n, line ->
                    line.forEachIndexed { i, p -> p.placeRelative(i * (width + x), top) }
                    top += heights[n] + y
                }
            }
        }
    }
}
