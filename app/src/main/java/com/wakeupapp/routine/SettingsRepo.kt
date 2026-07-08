package com.wakeupapp.routine

import android.content.Context

data class NotifySettings(
    val vibrationEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val intensity: String = "medium", // weak, medium, strong
    val sleepHour: Int = 8,
    val sleepMin: Int = 0
)

object SettingsRepo {
    private const val PREF = "routine_settings"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun get(context: Context): NotifySettings {
        val p = prefs(context)
        return NotifySettings(
            vibrationEnabled = p.getBoolean("vibration", true),
            soundEnabled = p.getBoolean("sound", true),
            intensity = p.getString("intensity", "medium") ?: "medium",
            sleepHour = p.getInt("sleepHour", 8),
            sleepMin = p.getInt("sleepMin", 0)
        )
    }

    fun setSleepDuration(context: Context, hour: Int, min: Int) {
        prefs(context).edit().putInt("sleepHour", hour).putInt("sleepMin", min).apply()
    }

    fun setVibrationEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("vibration", enabled).apply()
    }

    fun setSoundEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("sound", enabled).apply()
    }

    fun setIntensity(context: Context, intensity: String) {
        prefs(context).edit().putString("intensity", intensity).apply()
    }
}
