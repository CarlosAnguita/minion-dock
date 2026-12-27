package com.miniondock.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.miniondock.DockPrefs
import com.miniondock.MinionDockApp
import com.miniondock.databinding.ActivityMainBinding
import com.miniondock.dock.DockEvent
import com.miniondock.service.DockMonitorService
import com.miniondock.weather.WeatherRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.random.Random

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: DockPrefs
    private lateinit var weather: WeatherRepository
    private val handler = Handler(Looper.getMainLooper())
    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            applyDim()
        }
    }
    private val clockTick = object : Runnable {
        override fun run() {
            renderClock()
            handler.postDelayed(this, 1_000L)
        }
    }
    private val weatherTick = object : Runnable {
        override fun run() {
            refreshWeather()
            handler.postDelayed(this, WeatherRepository.REFRESH_MS)
        }
    }
    private val burnTick = object : Runnable {
        override fun run() {
            val dx = Random.nextInt(-12, 13).toFloat()
            val dy = Random.nextInt(-12, 13).toFloat()
            binding.shiftLayer.animate().translationX(dx).translationY(dy).setDuration(1800).start()
            handler.postDelayed(this, 45_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = (application as MinionDockApp).prefs
        weather = WeatherRepository(prefs)
        hideSystemUi()
        DockMonitorService.start(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7)
        }

        binding.root.setOnClickListener { onScreenTapped() }
        binding.settingsHotspot.setOnLongClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
            true
        }
    }

    override fun onResume() {
        super.onResume()
        prefs = (application as MinionDockApp).prefs
        binding.minionView.applyStyle(prefs.avatarStyle, prefs.customImageUri)
        applyKeepScreenOn()
        renderClock()
        refreshWeather()
        handler.post(clockTick)
        handler.post(weatherTick)
        handler.postDelayed(burnTick, 8_000L)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, IntentFilter(DockMonitorService.ACTION_STATE), RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(stateReceiver, IntentFilter(DockMonitorService.ACTION_STATE))
        }
        applyDim()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacksAndMessages(null)
        try {
            unregisterReceiver(stateReceiver)
        } catch (_: Exception) {
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    fun applyDim() {
        val dimmed = (application as MinionDockApp).stateMachine.snapshot.dimmed
        binding.dimOverlay.visibility = if (dimmed) View.VISIBLE else View.GONE
        applyKeepScreenOn()
    }

    private fun applyKeepScreenOn() {
        val keep = (application as MinionDockApp).stateMachine.snapshot.keepAwake
        if (keep) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun onScreenTapped() {
        val app = application as MinionDockApp
        val result = app.stateMachine.onEvent(DockEvent.ScreenTapped, System.currentTimeMillis())
        if (result.launchGrokBot) {
            launchGrokBot()
        }
    }

    private fun launchGrokBot() {
        val pkg = prefs.grokPackage
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
        }
    }

    private fun renderClock() {
        val now = Date()
        binding.clockText.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
        val date = SimpleDateFormat("EEEE, d MMM", Locale("es", "ES")).format(now)
        binding.dateText.text = date.lowercase(Locale("es", "ES")).replace(".", "")
    }

    private fun refreshWeather() {
        thread {
            val snap = weather.load()
            handler.post {
                binding.weatherTemp.text = snap.temperatureC?.let { "$it°" } ?: "--°"
                binding.weatherDesc.text = if (snap.temperatureC == null) {
                    snap.description
                } else {
                    "${snap.description} · Palma de Mallorca"
                }
                val min = snap.minC?.toString() ?: "--"
                val max = snap.maxC?.toString() ?: "--"
                binding.weatherRange.text = "mín $min° · máx $max°"
            }
        }
    }

    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
    }
}
