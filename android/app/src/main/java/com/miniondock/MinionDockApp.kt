package com.miniondock

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.miniondock.dock.DockStateMachine

class MinionDockApp : Application() {
    lateinit var prefs: DockPrefs
        private set
    val stateMachine = DockStateMachine()

    override fun onCreate() {
        super.onCreate()
        prefs = DockPrefs(this)
        stateMachine.updateConfig(prefs.idleTimeoutMs, prefs.useRoot)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "minion_dock"
    }
}
