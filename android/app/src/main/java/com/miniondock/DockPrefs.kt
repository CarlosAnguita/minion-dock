package com.miniondock

import android.content.Context
import android.content.SharedPreferences

class DockPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var avatarStyle: String
        get() = prefs.getString(KEY_STYLE, STYLE_BLOB) ?: STYLE_BLOB
        set(value) { prefs.edit().putString(KEY_STYLE, value).apply() }

    var customImageUri: String?
        get() = prefs.getString(KEY_IMAGE, null)
        set(value) { prefs.edit().putString(KEY_IMAGE, value).apply() }

    var grokPackage: String
        get() = prefs.getString(KEY_PACKAGE, DEFAULT_GROK_PACKAGE) ?: DEFAULT_GROK_PACKAGE
        set(value) { prefs.edit().putString(KEY_PACKAGE, value).apply() }

    var idleTimeoutMs: Long
        get() = prefs.getLong(KEY_IDLE, 60_000L)
        set(value) { prefs.edit().putLong(KEY_IDLE, value.coerceAtLeast(5_000L)).apply() }

    var lanHost: String
        get() = prefs.getString(KEY_LAN, "") ?: ""
        set(value) { prefs.edit().putString(KEY_LAN, value.trim()).apply() }

    var useRoot: Boolean
        get() = prefs.getBoolean(KEY_ROOT, false)
        set(value) { prefs.edit().putBoolean(KEY_ROOT, value).apply() }

    var floatingButton: Boolean
        get() = prefs.getBoolean(KEY_FLOAT, true)
        set(value) { prefs.edit().putBoolean(KEY_FLOAT, value).apply() }

    var weatherJson: String?
        get() = prefs.getString(KEY_WEATHER, null)
        set(value) { prefs.edit().putString(KEY_WEATHER, value).apply() }

    var weatherFetchedAt: Long
        get() = prefs.getLong(KEY_WEATHER_AT, 0L)
        set(value) { prefs.edit().putLong(KEY_WEATHER_AT, value).apply() }

    companion object {
        const val PREFS = "minion_dock"
        const val STYLE_BLOB = "blob"
        const val STYLE_CLASSIC = "classic"
        const val STYLE_CUSTOM = "custom"
        const val DEFAULT_GROK_PACKAGE = "ai.x.grok.bot"
        const val PING_PORT = 18492
        private const val KEY_STYLE = "avatar_style"
        private const val KEY_IMAGE = "custom_image"
        private const val KEY_PACKAGE = "grok_package"
        private const val KEY_IDLE = "idle_timeout_ms"
        private const val KEY_LAN = "lan_host"
        private const val KEY_ROOT = "use_root"
        private const val KEY_FLOAT = "floating_button"
        private const val KEY_WEATHER = "weather_json"
        private const val KEY_WEATHER_AT = "weather_fetched_at"
    }
}
