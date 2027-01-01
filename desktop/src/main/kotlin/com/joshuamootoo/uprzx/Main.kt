/*
 * The Windows app's start: one window that shows the shared screens.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.Taskbar
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import javax.swing.JOptionPane

/** Two copies of the app would use the same working folder. The lock goes when the app ends, however it ends. */
private fun lock(home: File): FileLock? {
    home.mkdirs()
    return try { RandomAccessFile(File(home, "app.lock"), "rw").channel.tryLock() } catch (_: java.io.IOException) { null }
}

fun main() {
    val held = lock(DesktopPlatform.defaultHome())
    if (held == null) {
        JOptionPane.showMessageDialog(null, "${Words.APP} is already open.", Words.APP, JOptionPane.INFORMATION_MESSAGE)
        return
    }
    val platform = DesktopPlatform()
    val controller = Controller(platform)
    val p = platform.prefs
    application {
        val screen = remember { GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }
        val window = rememberWindowState(
            placement = if (p.getBoolean("window.maximized", false)) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = DpSize(p.getInt("window.width", 1180).coerceIn(480, maxOf(480, screen.width)).dp, p.getInt("window.height", 820).coerceIn(420, maxOf(420, screen.height)).dp),
            position = androidx.compose.ui.window.WindowPosition(androidx.compose.ui.Alignment.Center))
        fun close() {
            val s = controller.state.value
            if (s.engineReady && s.stage != null && JOptionPane.showConfirmDialog(null, "${s.stage}. Close anyway? Nothing incomplete is kept.",
                    Words.APP, JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return
            val e = p.edit().putBoolean("window.maximized", window.placement == WindowPlacement.Maximized)
            if (window.placement == WindowPlacement.Floating) e.putInt("window.width", window.size.width.value.toInt()).putInt("window.height", window.size.height.value.toInt())
            try { e.apply() } catch (_: Exception) { }
            exitApplication()
        }
        Window(::close, window, title = Words.APP, icon = painterResource("uprzx/icon.png"),
            onKeyEvent = { it.type == KeyEventType.KeyDown && it.key == Key.Escape && Back.press() }) {
            val awt = this.window
            LaunchedEffect(Unit) {
                awt.minimumSize = Dimension(480, 420)
                /** Back from File Explorer, perhaps: the folders may have changed. */
                awt.addWindowListener(object : WindowAdapter() {
                    override fun windowActivated(e: WindowEvent) { if (e.oppositeWindow == null) controller.returned() }
                })
                platform.onJobDone = {
                    platform.onMain {
                        if (!awt.isActive && Taskbar.isTaskbarSupported()) Taskbar.getTaskbar().run {
                            if (isSupported(Taskbar.Feature.USER_ATTENTION_WINDOW)) requestWindowUserAttention(awt)
                        }
                    }
                }
            }
            CompositionLocalProvider(LocalWindow provides awt) { UprzxScreen(controller, pc = true) }
        }
    }
    held.channel().close()
    kotlin.system.exitProcess(0) // the engine's threads would keep it running
}
