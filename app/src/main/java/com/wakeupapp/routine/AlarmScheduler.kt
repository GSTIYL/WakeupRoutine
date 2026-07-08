package com.wakeupapp.routine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object AlarmScheduler {
    const val WAKE_ALARM_REQUEST_CODE = 999001

    fun computeTargets(items: List<RoutineItem>, sessionStart: Long): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        var cursor = sessionStart
        for (item in items) {
            cursor += item.offsetMin * 60_000L
            result[item.id] = cursor
        }
        return result
    }

    fun scheduleItemAlarms(context: Context, items: List<RoutineItem>, targets: Map<String, Long>) {
        ensureStatusService(context)

        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()

        for (i in items.indices) {
            val item = items[i]
            val targetTime = targets[item.id] ?: continue
            if (targetTime <= now) continue

            // 이 알람이 울린 뒤 상단 알림에 보여줄 '다음' 항목 찾기
            var nextLabel: String? = null
            var nextTs = -1L
            for (j in i + 1 until items.size) {
                val t = targets[items[j].id] ?: continue
                nextLabel = items[j].label
                nextTs = t
                break
            }

            val intent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("label", item.label)
                putExtra("vibrate", item.vibrate)
                if (nextLabel != null) {
                    putExtra("nextLabel", nextLabel)
                    putExtra("nextTs", nextTs)
                }
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context, item.id.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                if (Build.VERSION.SDK_INT >= 23) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetTime, pendingIntent)
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, targetTime, pendingIntent)
                }
            } catch (e: SecurityException) { }
        }

        // 지금 시점 기준 가장 가까운 다음 일정으로 상단 알림 갱신 (없으면 완료 상태로 유지)
        val upcoming = items.firstOrNull { (targets[it.id] ?: -1L) > now }
        val upcomingTs = upcoming?.let { targets[it.id] }
        if (upcoming != null && upcomingTs != null) {
            OngoingNotifier.show(context, upcoming.label, upcomingTs)
        } else {
            OngoingNotifier.showCompleted(context)
        }
    }

    fun cancelItemAlarms(context: Context, items: List<RoutineItem>) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (item in items) {
            val intent = Intent(context, AlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context, item.id.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pendingIntent)
        }
        stopStatusService(context)
    }

    private fun ensureStatusService(context: Context) {
        val intent = Intent(context, RoutineStatusService::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    private fun stopStatusService(context: Context) {
        context.stopService(Intent(context, RoutineStatusService::class.java))
    }

    fun scheduleWakeAlarm(context: Context, targetTs: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, WakeAlarmReceiver::class.java).apply {
            putExtra("targetTs", targetTs)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context, WAKE_ALARM_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (Build.VERSION.SDK_INT >= 23) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, targetTs, pendingIntent)
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, targetTs, pendingIntent)
        }
    }

    fun cancelWakeAlarm(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, WakeAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context, WAKE_ALARM_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pendingIntent)
    }
}
