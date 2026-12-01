/*
 * The licence texts packaged with the app. No Android dependency: unit tested on the PC.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import uprzx.core.Engine

object Licences {
    fun text(page: String): String {
        val file = if (page == LICENCE) "LICENSE.txt" else "third-party.txt"
        return Engine::class.java.getResourceAsStream("/uprzx/licences/$file")!!.use { it.readBytes() }.toString(Charsets.UTF_8).replace("\r\n", "\n")
    }
}
