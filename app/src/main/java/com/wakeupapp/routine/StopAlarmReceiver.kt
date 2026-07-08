package com.wakeupapp.routine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// 알림의 "끄기" 버튼을 눌렀을 때 기상 알람 서비스를 중지
class StopAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.stopService(Intent(context, AlarmRingService::class.java))
    }
}
