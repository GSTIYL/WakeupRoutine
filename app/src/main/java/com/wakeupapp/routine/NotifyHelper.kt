package com.wakeupapp.routine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object NotifyHelper {
    private val vibratePattern = longArrayOf(0, 600, 300, 600, 300, 600, 300, 600)

    fun fire(context: Context, title: String, text: String, notifId: Int, itemVibrateEnabled: Boolean = true) {
        val settings = SettingsRepo.get(context)
        val shouldVibrate = settings.vibrationEnabled && itemVibrateEnabled
        if (shouldVibrate) vibrate(context, settings.intensity)
        showNotification(context, title, text, notifId, settings.copy(vibrationEnabled = shouldVibrate))
    }

    private fun amplitudeFor(intensity: String): Int = when (intensity) {
        "weak" -> 70
        "strong" -> 255
        else -> 160
    }

    private fun vibrate(context: Context, intensity: String) {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val amp = amplitudeFor(intensity)
            val amplitudes = IntArray(vibratePattern.size) { i -> if (i % 2 == 0) 0 else amp }
            vibrator.vibrate(VibrationEffect.createWaveform(vibratePattern, amplitudes, -1))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(vibratePattern, -1)
        }
    }

    private fun showNotification(
        context: Context,
        title: String,
        text: String,
        notifId: Int,
        settings: NotifySettings
    ) {
        val channelId = "routine_channel_s${settings.soundEnabled}_v${settings.vibrationEnabled}"
        val alarmSoundUri = if (settings.soundEnabled) {
            RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        } else null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "기상 루틴 알람",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "루틴 항목 시간 알림"
                enableVibration(settings.vibrationEnabled)
                if (settings.vibrationEnabled) vibrationPattern = vibratePattern
                if (alarmSoundUri != null) {
                    val audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    setSound(alarmSoundUri, audioAttributes)
                } else {
                    setSound(null, null)
                }
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)

        if (settings.vibrationEnabled) builder.setVibrate(vibratePattern)
        if (alarmSoundUri != null) builder.setSound(alarmSoundUri)

        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }
}
