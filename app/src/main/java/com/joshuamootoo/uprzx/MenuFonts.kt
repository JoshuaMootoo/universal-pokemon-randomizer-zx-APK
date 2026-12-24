/*
 * The fonts of the menu styles: free fonts (SIL Open Font License, see Other people's work), Latin letters only, so other
 * alphabets use the phone's font.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

internal object MenuFonts {
    val pixelTitle = FontFamily(Font(R.font.menu_pixel_title))
    val pixelText = FontFamily(Font(R.font.menu_pixel_text))
    val advance = FontFamily(Font(R.font.menu_advance))
    val touch = FontFamily(Font(R.font.menu_touch_medium, FontWeight.Medium), Font(R.font.menu_touch_bold, FontWeight.Bold))
}
