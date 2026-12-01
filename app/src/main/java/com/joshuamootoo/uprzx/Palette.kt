/*
 * App colour themes. Each is a hue and a strength; every shade is computed from them, light and dark, and unit tests
 * check that all text stays readable. Colours only: no artwork or logos. No Android dependency.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

enum class Brightness(val label: String) { AUTO("Automatic"), LIGHT("Light"), DARK("Dark") }

/**
 * [match] = the game's name in RomHandler.getROMName, lower case, without spaces, "Pokemon" and the region. [prefers] = what Automatic brightness
 * means for this theme; null follows the phone.
 */
enum class AppTheme(val label: String, val hue: Float, val strength: Float, val match: String? = null, val prefers: Brightness? = null) {
    STANDARD("Standard purple", 262f, 0.55f),
    RED("Red", 2f, 0.75f, "red"),
    BLUE("Blue", 222f, 0.75f, "blue"),
    YELLOW("Yellow", 50f, 0.85f, "yellow"),
    GOLD("Gold", 42f, 0.70f, "gold"),
    SILVER("Silver", 212f, 0.14f, "silver"),
    CRYSTAL("Crystal", 188f, 0.65f, "crystal"),
    RUBY("Ruby", 348f, 0.75f, "ruby"),
    SAPPHIRE("Sapphire", 228f, 0.70f, "sapphire"),
    EMERALD("Emerald", 152f, 0.70f, "emerald"),
    FIRE_RED("FireRed", 14f, 0.85f, "firered"),
    LEAF_GREEN("LeafGreen", 105f, 0.60f, "leafgreen"),
    DIAMOND("Diamond", 206f, 0.60f, "diamond"),
    PEARL("Pearl", 330f, 0.50f, "pearl"),
    PLATINUM("Platinum", 268f, 0.16f, "platinum"),
    HEART_GOLD("HeartGold", 34f, 0.85f, "heartgold"),
    SOUL_SILVER("SoulSilver", 216f, 0.28f, "soulsilver"),
    BLACK("Black", 0f, 0f, "black", Brightness.DARK),
    WHITE("White", 0f, 0f, "white", Brightness.LIGHT),
    BLACK_2("Black 2", 205f, 0.45f, "black2", Brightness.DARK),
    WHITE_2("White 2", 355f, 0.45f, "white2", Brightness.LIGHT),
    X("X", 218f, 0.80f, "x"),
    Y("Y", 356f, 0.80f, "y"),
    OMEGA_RUBY("Omega Ruby", 8f, 0.80f, "omegaruby"),
    ALPHA_SAPPHIRE("Alpha Sapphire", 214f, 0.80f, "alphasapphire"),
    SUN("Sun", 28f, 0.90f, "sun"),
    MOON("Moon", 248f, 0.50f, "moon"),
    ULTRA_SUN("Ultra Sun", 20f, 0.90f, "ultrasun"),
    ULTRA_MOON("Ultra Moon", 275f, 0.60f, "ultramoon");

    companion object {
        /** The theme for a game, by the longest name that fits ("Fire Red" is FireRed, not Red). */
        fun forGame(romName: String?): AppTheme {
            val n = romName?.lowercase()?.substringBefore('(')?.replace("pokemon", "")?.replace(" ", "") ?: return STANDARD
            return entries.filter { it.match != null && (if (it.match.length == 1) n == it.match else n.contains(it.match)) }.maxByOrNull { it.match!!.length } ?: STANDARD
        }

        /** What the user chose: a theme's name, or null for "match the game". */
        fun resolve(chosen: String?, romName: String?): AppTheme =
            if (chosen == null) forGame(romName) else entries.firstOrNull { it.name == chosen } ?: STANDARD
    }
}

object ThemeRules {
    fun dark(theme: AppTheme, brightness: Brightness, phoneIsDark: Boolean): Boolean = when (brightness) {
        Brightness.DARK -> true
        Brightness.LIGHT -> false
        Brightness.AUTO -> theme.prefers?.let { it == Brightness.DARK } ?: phoneIsDark
    }
}

/** All colours as 0xAARRGGBB. */
class Palette(val theme: AppTheme, val dark: Boolean) {
    private val h = theme.hue
    private val s = theme.strength
    private val tint = s * 0.22f // surfaces carry a hint of the colour

    val background = if (dark) hsl(h, tint, if (theme == AppTheme.BLACK) 0.03f else 0.07f) else hsl(h, tint, 0.975f)
    val onBackground = if (dark) hsl(h, tint * 0.5f, 0.91f) else hsl(h, tint, 0.11f)
    /** Cards. */
    val surface = if (dark) hsl(h, tint, if (theme == AppTheme.BLACK) 0.12f else 0.20f) else hsl(h, tint, 0.90f)
    /** Dialogs. */
    val dialog = if (dark) hsl(h, tint, if (theme == AppTheme.BLACK) 0.14f else 0.16f) else hsl(h, tint, 0.93f)
    val onSurfaceVariant = if (dark) hsl(h, tint, 0.80f) else hsl(h, tint, 0.24f)
    val outline = if (dark) hsl(h, tint, 0.60f) else hsl(h, tint, 0.42f)

    /** Main buttons, and text links on cards, dialogs and the background. */
    val primary = readable(if (dark) 0.78f else 0.40f, listOf(surface, dialog, background))
    val onPrimary = textOn(primary)
    /** Selector buttons: must stand out from the card they are on. */
    val primaryContainer = standOut(if (dark) s * 0.75f else s * 0.9f, if (dark) 0.34f else 0.78f)
    val onPrimaryContainer = textOn(primaryContainer)
    val secondaryContainer = if (dark) hsl(h, s * 0.4f, 0.28f) else hsl(h, s * 0.5f, 0.84f)
    val onSecondaryContainer = textOn(secondaryContainer)

    /** Error text is always red, unless that would be unreadable. */
    val error = if (dark) 0xFFFFB4AB.toInt() else 0xFF93000A.toInt()
    val onError = textOn(error)

    /** Moves the lightness away from the backgrounds until the text is readable on all of them. */
    private fun readable(start: Float, on: List<Int>): Int {
        var l = start
        while (true) {
            val c = hsl(h, s, l)
            if (on.all { contrast(c, it) >= 4.5 } || l <= 0f || l >= 1f) return c
            l = (l + if (dark) 0.02f else -0.02f).coerceIn(0f, 1f)
        }
    }

    /** Moves the lightness until the colour is clearly different from the card and its text is readable. */
    private fun standOut(strength: Float, start: Float): Int {
        var l = start
        while (true) {
            val c = hsl(h, strength, l)
            if ((contrast(c, surface) >= 1.25 && contrast(textOn(c), c) >= 4.5) || l <= 0.1f || l >= 0.9f) return c
            l += if (dark) 0.01f else -0.01f
        }
    }

    private fun textOn(c: Int): Int {
        val light = hsl(h, s * 0.5f, 0.96f)
        val darkText = hsl(h, s * 0.6f, 0.07f)
        return if (contrast(light, c) >= contrast(darkText, c)) light else darkText
    }

    companion object {
        fun hsl(h: Float, s: Float, l: Float): Int {
            val c = (1 - abs(2 * l - 1)) * s
            val x = c * (1 - abs((h / 60f) % 2 - 1))
            val (r, g, b) = when ((h / 60f).toInt() % 6) {
                0 -> Triple(c, x, 0f)
                1 -> Triple(x, c, 0f)
                2 -> Triple(0f, c, x)
                3 -> Triple(0f, x, c)
                4 -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }
            val m = l - c / 2
            fun ch(v: Float) = ((v + m) * 255).roundToInt().coerceIn(0, 255)
            return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
        }

        private fun luminance(c: Int): Double {
            fun f(v: Int) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
            return 0.2126 * f(c shr 16 and 255) + 0.7152 * f(c shr 8 and 255) + 0.0722 * f(c and 255)
        }

        /** WCAG contrast ratio, 1 to 21. 4.5 is the usual minimum for text. */
        fun contrast(a: Int, b: Int): Double {
            val x = luminance(a)
            val y = luminance(b)
            return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
        }
    }
}
