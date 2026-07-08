package com.wakeupapp.routine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

// 취침 버튼으로 예약된 기상 알람이 울릴 때 실행됨
// 1) 끄기 전까지(최대 2분) 소리+진동 재생  2) 루틴 자동 시작  3) 하루 일과 알람들 예약
class WakeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val targetTs = intent.getLongExtra("targetTs", System.currentTimeMillis())

        val serviceIntent = Intent(context, AlarmRingService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent)
        } else {
            context.startService(serviceIntent)
        }

        val pendingResult = goAsync()
        FirebaseRepo.getOnce { items ->
            try {
                FirebaseRepo.startSession(targetTs)
                val targets = AlarmScheduler.computeTargets(items, targetTs)
                AlarmScheduler.scheduleItemAlarms(context, items, targets)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
