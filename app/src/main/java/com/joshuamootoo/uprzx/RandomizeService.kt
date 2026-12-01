/*
 * Foreground service: tells Android a job is running, so it is not stopped when the user leaves the app.
 * Type dataSync covers local file processing. The work itself is in Controller and RomJob.
 * Part of "UPR ZX for Android (unofficial)", GPLv3, built on "Universal Pokemon Randomizer ZX"
 * by Dabomstew, Ajarmar and contributors.
 */
package com.joshuamootoo.uprzx

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class RandomizeService : Service() {
    private val manager by lazy { getSystemService(NotificationManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Randomizing", NotificationManager.IMPORTANCE_LOW))
        val controller = (application as UprzxApp).controller
        try {
            val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            ServiceCompat.startForeground(this, ID, notification("Randomizing", true), type)
        } catch (e: Exception) {
            controller.jobStartFailed(e)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        controller.runJob(
            onStage = { manager.notify(ID, notification(it, true)) },
            onDone = { ok ->
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                val text = if (ok) "Randomized ROM saved" else "Randomizing failed. Open the app for details."
                manager.notify(ID_DONE, notification(text, false))
                stopSelf(startId)
            })
        return START_NOT_STICKY // if Android kills the process, do not rerun silently: the app reports the interruption
    }

    private fun notification(text: String, running: Boolean): Notification {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.app_name)).setContentText(text)
            .setContentIntent(open).setOngoing(running).setAutoCancel(!running)
        if (running) b.setProgress(0, 0, true)
        return b.build()
    }

    private companion object {
        const val CHANNEL = "job"
        const val ID = 1
        const val ID_DONE = 2
    }
}
