/*
 * Batch randomization settings, as desktop BatchRandomizationSettings (same defaults and limits). The output folder is
 * the app's own. No Android dependency: unit tested on the PC.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

data class BatchSettings(
    val enabled: Boolean = false, val logs: Boolean = false, val advance: Boolean = true,
    val count: Int = 10, val start: Int = 0, val prefix: String = "random",
) {
    /** Name without extension of one game. Long, because the last index may pass Int.MAX_VALUE. */
    fun name(index: Long) = "$prefix$index"
    fun name(index: Int) = name(index.toLong())

    /** After [done] games. Desktop moves on after a whole batch; after a stopped one this skips only what was made. */
    fun advanced(done: Int) = if (advance) copy(start = (start.toLong() + done).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) else this

    companion object {
        fun parseCount(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it >= 1 }
        fun parseStart(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it >= 0 }
        fun validPrefix(text: String) = text.length <= 80 && text.none { it in "\\/:*?\"<>|" || it < ' ' } && !text.startsWith(".")
    }
}
