/*
 * The menu styles (Joshua, 1.4.0): the app looks like the menus of the open game's console. Which style, and every colour
 * in it. Drawn for this app: nothing is copied from the games. No Android dependency; unit tests check all text is readable.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

enum class MenuStyle(val label: String) {
    GAME_BOY("Game Boy"), ADVANCE("Game Boy Advance"), TOUCH("DS and 3DS");

    companion object {
        /** With no game open: the DS and 3DS style, the easiest to read. */
        fun forGeneration(generation: Int?) = when (generation) {
            1, 2 -> GAME_BOY
            3 -> ADVANCE
            else -> TOUCH
        }

        /** What the user chose: a style's name, or null for "match the game". */
        fun resolve(chosen: String?, generation: Int?) =
            if (chosen == null) forGeneration(generation) else entries.firstOrNull { it.name == chosen } ?: forGeneration(generation)
    }
}

/** The colours of one style in one theme, all as 0xAARRGGBB. "on" = text and icons on that colour. */
class MenuColors(val style: MenuStyle, theme: AppTheme, val dark: Boolean) {
    private val h = theme.hue
    private val s = theme.strength
    private val white = 0xFFFFFFFF.toInt()

    /** Behind everything, with a second (and third) shade for the stripes. */
    val page: Int
    val page2: Int
    val page3: Int
    /** Framed boxes and dialogs. */
    val card: Int
    /** Text on the page and on cards. */
    val text: Int
    /** Outer line, main line and highlight of a frame. */
    val frameDark: Int
    val frame: Int
    val frameLight: Int
    /** Filled buttons: upper and lower half. */
    val slot: Int
    val slotLow: Int
    val onSlot: Int
    /** The chosen or pressed row: the cursor or the ring around it. */
    val select: Int
    /** The main button: upper and lower half. */
    val action: Int
    val actionLow: Int
    val onAction: Int
    /** The bars at the top and bottom. On Game Boy the bottom one is a text box on the page. */
    val header: Int
    val onHeader: Int
    val footer: Int
    val onFooter: Int
    /** Soft text shadow, or 0 for none: on cards, and on filled buttons. */
    val textShadow: Int
    val slotShadow: Int

    init {
        fun c(strength: Float, light: Float) = Shades.hsl(h, s * strength, light)
        when (style) {
            MenuStyle.GAME_BOY -> { // four shades, like the console
                val c0 = if (dark) c(0.45f, 0.09f) else c(0.35f, 0.975f)
                val c1 = if (dark) c(0.5f, 0.17f) else c(0.75f, 0.83f)
                val c2 = if (dark) c(0.6f, 0.62f) else c(0.75f, 0.40f)
                val c3 = if (dark) c(0.5f, 0.93f) else c(0.5f, 0.09f)
                page = c1; page2 = c1; page3 = c1
                card = c0; text = c3
                frameDark = c3; frame = c2; frameLight = c0
                slot = c3; slotLow = c3; onSlot = c0
                select = c3
                action = c3; actionLow = c3; onAction = c0
                header = if (dark) c0 else c3
                onHeader = if (dark) c3 else c0
                footer = c0; onFooter = c3
                textShadow = 0; slotShadow = 0
            }
            MenuStyle.ADVANCE -> {
                page = if (dark) c(0.8f, 0.11f) else c(0.65f, 0.80f)
                page2 = if (dark) c(0.8f, 0.135f) else c(0.65f, 0.77f)
                page3 = page
                card = if (dark) c(0.3f, 0.16f) else 0xFFFBFBF6.toInt()
                text = if (dark) 0xFFF2F4F0.toInt() else 0xFF26282D.toInt()
                frameDark = c(0.8f, 0.20f)
                frame = under(if (dark) 0.5f else 0.75f, if (dark) 0.42f else 0.34f)
                frameLight = c(0.75f, 0.62f)
                slot = frame; slotLow = under(0.8f, 0.27f); onSlot = white
                select = 0xFFF08030.toInt()
                action = 0xFFC04A18.toInt(); actionLow = 0xFFA83A0E.toInt(); onAction = white
                header = frameDark; onHeader = white
                footer = frameDark; onFooter = white
                textShadow = if (dark) 0x88000000.toInt() else 0xFFE2E2D8.toInt()
                slotShadow = frameDark
            }
            MenuStyle.TOUCH -> {
                page = if (dark) c(0.35f, 0.13f) else c(0.5f, 0.90f)
                page2 = if (dark) c(0.35f, 0.155f) else c(0.5f, 0.87f)
                page3 = if (dark) c(0.35f, 0.18f) else c(0.5f, 0.935f)
                card = if (dark) c(0.25f, 0.23f) else white
                text = if (dark) 0xFFF3F6F8.toInt() else 0xFF1D2026.toInt()
                val bar = if (dark) 0xFF05070A.toInt() else 0xFF1D2026.toInt()
                frameDark = bar
                frame = if (dark) c(0.3f, 0.48f) else c(0.3f, 0.70f)
                frameLight = if (dark) c(0.9f, 0.70f) else c(0.9f, 0.86f)
                onSlot = if (dark) 0xFF0B0D10.toInt() else white
                // Themes with little or no colour go further from grey, which would look switched off.
                val grey = s < 0.2f
                slot = if (dark) over(1f, if (grey) 0.85f else 0.60f, onSlot) else under(1f, if (grey) 0.18f else 0.42f)
                slotLow = slot
                select = slot
                // The main button and the chosen tab are always on a dark bar, where a dark grey would not stand out.
                action = if (grey && !dark) 0xFFE4E6EA.toInt() else slot
                actionLow = action
                onAction = if (grey && !dark) bar else onSlot
                header = bar; onHeader = white
                footer = bar; onFooter = white
                textShadow = 0; slotShadow = 0
            }
        }
    }

    /** Coloured text: titles, links, "?". */
    val accent = legible(h, s * 0.85f, if (dark) 0.70f else 0.34f)
    val onAccent = if (dark) 0xFF0B0D10.toInt() else white
    val error = legible(4f, 0.85f, if (dark) 0.78f else 0.34f)

    /** Moves the lightness away from the backgrounds until the colour is readable as text on the page, stripes and cards. */
    private fun legible(hue: Float, strength: Float, start: Float): Int {
        var l = start
        while (true) {
            val c = Shades.hsl(hue, strength, l)
            if (listOf(page, page2, page3, card).all { Shades.contrast(c, it) >= 4.6 } || l <= 0f || l >= 1f) return c
            l = (l + if (dark) 0.02f else -0.02f).coerceIn(0f, 1f)
        }
    }

    /** The colour, darkened until white text on it is readable. */
    private fun under(strength: Float, start: Float): Int {
        var l = start
        while (l > 0f && Shades.contrast(white, Shades.hsl(h, s * strength, l)) < 4.6) l -= 0.01f
        return Shades.hsl(h, s * strength, l)
    }

    /** The colour, lightened until [ink] on it is readable. */
    private fun over(strength: Float, start: Float, ink: Int): Int {
        var l = start
        while (l < 1f && Shades.contrast(ink, Shades.hsl(h, s * strength, l)) < 4.6) l += 0.01f
        return Shades.hsl(h, s * strength, l)
    }
}
