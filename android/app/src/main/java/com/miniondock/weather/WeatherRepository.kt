package com.miniondock.weather

import com.miniondock.DockPrefs
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

data class WeatherSnapshot(
    val temperatureC: Int?,
    val description: String,
    val minC: Int?,
    val maxC: Int?,
    val fromCache: Boolean,
)

class WeatherRepository(private val prefs: DockPrefs) {

    fun load(nowMs: Long = System.currentTimeMillis()): WeatherSnapshot {
        val cached = prefs.weatherJson?.let { parse(it, fromCache = true) }
        val stale = nowMs - prefs.weatherFetchedAt > REFRESH_MS
        if (cached != null && !stale) return cached
        return try {
            val json = fetch()
            prefs.weatherJson = json
            prefs.weatherFetchedAt = nowMs
            parse(json, fromCache = false)
        } catch (_: Exception) {
            cached ?: WeatherSnapshot(null, "Sin datos del tiempo", null, null, true)
        }
    }

    private fun fetch(): String {
        val url = URL(ENDPOINT)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            requestMethod = "GET"
        }
        try {
            conn.inputStream.bufferedReader().use { return it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(json: String, fromCache: Boolean): WeatherSnapshot {
        val root = JSONObject(json)
        if (root.optBoolean("error", false)) {
            throw IllegalStateException(root.optString("reason", "weather error"))
        }
        val current = root.optJSONObject("current")
        val daily = root.optJSONObject("daily")
        val temp = current?.optDouble("temperature_2m")?.takeIf { !it.isNaN() }?.roundToInt()
        val code = current?.optInt("weather_code") ?: -1
        val min = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)?.takeIf { !it.isNaN() }?.roundToInt()
        val max = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)?.takeIf { !it.isNaN() }?.roundToInt()
        return WeatherSnapshot(temp, describe(code), min, max, fromCache)
    }

    companion object {
        const val ENDPOINT =
            "https://api.open-meteo.com/v1/forecast?latitude=39.5696&longitude=2.6502&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=Europe%2FMadrid&forecast_days=1"
        const val REFRESH_MS = 30 * 60 * 1000L

        fun describe(code: Int): String = when (code) {
            0 -> "Despejado"
            1 -> "Mayormente despejado"
            2 -> "Parcialmente nublado"
            3 -> "Nublado"
            45, 48 -> "Niebla"
            in 51..57 -> "Llovizna"
            in 61..67 -> "Lluvia"
            in 71..77 -> "Nieve"
            in 80..82 -> "Chubascos"
            in 85..86 -> "Chubascos de nieve"
            in 95..99 -> "Tormenta"
            else -> "Tiempo actual"
        }
    }
}
