package com.wakeupapp.routine

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

// 루틴이 진행 중인 동안 "다음 일정" 알림을 포그라운드 서비스로 고정해서
// 알림창의 "전체 지우기"로도 사라지지 않게 함
class RoutineStatusService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val placeholder = OngoingNotifier.buildPlaceholder(this)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(OngoingNotifier.NOTIF_ID, placeholder, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(OngoingNotifier.NOTIF_ID, placeholder)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        OngoingNotifier.cancel(this)
    }
}
