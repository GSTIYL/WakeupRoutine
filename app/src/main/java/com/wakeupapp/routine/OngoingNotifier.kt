package com.wakeupapp.routine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

// 상단 알림창에 "다음 일정까지 남은 시간"을 실시간으로 보여주는 상시 알림
// RoutineStatusService(포그라운드 서비스)와 같은 NOTIF_ID를 사용해 절대 지워지지 않게 함
object OngoingNotifier {
    const val NOTIF_ID = 20260711
    private const val CHANNEL_ID = "routine_ongoing_channel"

    private fun openPendingIntent(context: Context): PendingIntent {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, 1, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildPlaceholder(context: Context): Notification {
        ensureChannel(context)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle("루틴 진행 중")
            .setContentText("일정을 확인하는 중이에요")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent(context))
            .build()
    }

    fun show(context: Context, label: String, targetTs: Long) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle("다음 일정: $label")
            .setContentText("탭하면 루틴을 확인할 수 있어요")
            .setWhen(targetTs)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent(context))
            .build()
        NotificationManagerCompat.from(context).notify(NOTIF_ID, notification)
    }

    // 남은 항목이 없어도(루틴 완료) 진행 중인 동안은 상단 알림을 계속 띄워둠
    fun showCompleted(context: Context) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle("오늘 루틴 완료 🎉")
            .setContentText("수고했어요 · 탭하면 루틴을 확인할 수 있어요")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent(context))
            .build()
        NotificationManagerCompat.from(context).notify(NOTIF_ID, notification)
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID)
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "다음 루틴 안내", NotificationManager.IMPORTANCE_LOW
            ).apply {
                setSound(null, null)
                enableVibration(false)
                description = "진행 중인 루틴의 다음 일정을 상단 알림으로 보여줍니다"
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }
}
