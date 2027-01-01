/*
 * The Android app's start: one Activity that shows Home (in the shared folder).
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class UprzxApp : Application() {
    /** Created on first use (by the screen or the service), not by the on-device tests, which drive the engine themselves. */
    val controller by lazy { Controller(AndroidPlatform(this)) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val controller = (application as UprzxApp).controller
        setContent { UprzxScreen(controller) }
    }

    /** Back from a file explorer, perhaps: the folders may have changed. */
    override fun onStart() {
        super.onStart()
        (application as UprzxApp).controller.returned()
    }
}
