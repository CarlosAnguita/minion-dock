package com.miniondock.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.miniondock.DockPrefs
import com.miniondock.MinionDockApp
import com.miniondock.R
import com.miniondock.dock.DockEvent
import com.miniondock.dock.DockResult
import com.miniondock.ui.MainActivity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class DockMonitorService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var overlay: TextView? = null
    private var lastHeartbeatAlive = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON -> handle(DockEvent.ScreenTurnedOn)
                Intent.ACTION_SCREEN_OFF -> handle(DockEvent.ScreenTurnedOff)
                Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED,
                Intent.ACTION_BATTERY_CHANGED, ACTION_USB_STATE -> handleUsb()
            }
        }
    }

    private val poll = object : Runnable {
        override fun run() {
            thread {
                val alive = pingPc()
                handler.post {
                    if (alive != lastHeartbeatAlive) {
                        lastHeartbeatAlive = alive
                        handle(DockEvent.Heartbeat(alive))
                    }
                    handle(DockEvent.IdleCheck)
                    handler.postDelayed(this, POLL_MS)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIF_ID,
                buildNotification(),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIF_ID, buildNotification())
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(ACTION_USB_STATE)
        }
        registerReceiver(screenReceiver, filter)
        handler.post(poll)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_RETURN) {
            handle(DockEvent.ReturnToMinion)
        }
        if (intent?.action == ACTION_ACTIVITY) {
            handle(DockEvent.UserActivity)
        }
        refreshOverlay()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(screenReceiver)
        releaseWakeLock()
        removeOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun handleUsb() {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val usb = plugged == BatteryManager.BATTERY_PLUGGED_USB || plugged == BatteryManager.BATTERY_PLUGGED_AC
        handle(DockEvent.Usb(usb))
    }

    private fun handle(event: DockEvent) {
        val app = application as MinionDockApp
        app.stateMachine.updateConfig(app.prefs.idleTimeoutMs, app.prefs.useRoot)
        val result = app.stateMachine.onEvent(event, System.currentTimeMillis())
        apply(result)
    }

    private fun apply(result: DockResult) {
        if (result.keepScreenOnFlag) acquireWakeLock() else releaseWakeLock()
        if (result.shouldWake) wakeScreen()
        if (result.shouldSleep) sleepScreen()
        if (result.bringScreensaverFront || result.shouldWake) bringMain()
        sendBroadcast(Intent(ACTION_STATE).setPackage(packageName))
        refreshOverlay()
    }

    private fun pingPc(): Boolean {
        val prefs = (application as MinionDockApp).prefs
        val hosts = mutableListOf("127.0.0.1")
        if (prefs.lanHost.isNotBlank()) hosts += prefs.lanHost
        for (host in hosts) {
            if (pingHost(host)) return true
        }
        return false
    }

    private fun pingHost(host: String): Boolean {
        return try {
            val url = URL("http://$host:${DockPrefs.PING_PORT}/ping")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 1_200
                readTimeout = 1_200
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode != 200) return false
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                json.optBoolean("awake", json.optBoolean("ok", false))
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "miniondock:screen",
        ).apply { acquire(10 * 60 * 60 * 1000L) }
    }

    private fun releaseWakeLock() {
        if (wakeLock?.isHeld == true) wakeLock?.release()
        wakeLock = null
    }

    private fun wakeScreen() {
        acquireWakeLock()
        val prefs = (application as MinionDockApp).prefs
        if (prefs.useRoot) runRoot("input keyevent KEYCODE_WAKEUP")
        bringMain()
    }

    private fun sleepScreen() {
        val prefs = (application as MinionDockApp).prefs
        if (prefs.useRoot) runRoot("input keyevent KEYCODE_SLEEP")
        releaseWakeLock()
    }

    private fun runRoot(cmd: String) {
        try {
            Runtime.getRuntime().exec(arrayOf("su", "-c", cmd)).waitFor()
        } catch (_: Exception) {
        }
    }

    private fun bringMain() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
    }

    private fun refreshOverlay() {
        val prefs = (application as MinionDockApp).prefs
        val grok = (application as MinionDockApp).stateMachine.snapshot.grokBotSession
        if (prefs.floatingButton && grok && Settings.canDrawOverlays(this)) {
            showOverlay()
        } else {
            removeOverlay()
        }
    }

    private fun showOverlay() {
        if (overlay != null) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val view = TextView(this).apply {
            text = getString(R.string.return_to_minion)
            setTextColor(0xFFA1A1AA.toInt())
            setBackgroundColor(0x66000000)
            setPadding(24, 12, 24, 12)
            setOnClickListener {
                handle(DockEvent.ReturnToMinion)
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = 24
            y = 24
        }
        try {
            wm.addView(view, params)
            overlay = view
        } catch (_: Exception) {
        }
    }

    private fun removeOverlay() {
        val view = overlay ?: return
        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(view)
        } catch (_: Exception) {
        }
        overlay = null
    }

    private fun buildNotification(): Notification {
        val pending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, MinionDockApp.CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_USB_STATE = "android.hardware.usb.action.USB_STATE"
        const val ACTION_RETURN = "com.miniondock.RETURN"
        const val ACTION_ACTIVITY = "com.miniondock.ACTIVITY"
        const val ACTION_STATE = "com.miniondock.STATE"
        private const val NOTIF_ID = 42
        private const val POLL_MS = 2_000L

        fun start(context: Context) {
            val intent = Intent(context, DockMonitorService::class.java)
            context.startForegroundService(intent)
        }
    }
}
