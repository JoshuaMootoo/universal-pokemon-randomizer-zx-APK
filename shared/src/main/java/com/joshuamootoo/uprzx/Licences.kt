/*
 * The licence texts packaged with the app. No Android dependency: unit tested on the PC.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import uprzx.core.Engine

object Licences {
    /** The same text for a narrow screen: lines that were only broken to fit 80 columns are joined again. */
    fun paragraphs(text: String): List<String> = text.split(Regex("\\n\\s*\\n")).map { block ->
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        lines.drop(1).fold(lines.firstOrNull() ?: "") { done, line ->
            val broken = done.substringAfterLast('\n').length >= 50 && !line.startsWith("- ")
            done + (if (broken) " " else "\n") + line
        }
    }

    fun text(page: String): String {
        val file = if (page == LICENCE) "LICENSE.txt" else "third-party.txt"
        return Engine::class.java.getResourceAsStream("/uprzx/licences/$file")!!.use { it.readBytes() }.toString(Charsets.UTF_8).replace("\r\n", "\n")
    }
}
