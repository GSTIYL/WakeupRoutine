package com.wakeupapp.routine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// 하루 일과 중 개별 항목(식사, 약 등) 시간에 울리는 알람
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val label = intent.getStringExtra("label") ?: "루틴"
        val itemVibrate = intent.getBooleanExtra("vibrate", true)
        NotifyHelper.fire(context, "⏰ 기상 루틴", "$label 시간이에요", label.hashCode(), itemVibrate)

        // 이 항목이 울린 뒤 다음 일정으로 상단 알림 갱신 (없으면 완료 상태로 유지)
        val nextLabel = intent.getStringExtra("nextLabel")
        val nextTs = intent.getLongExtra("nextTs", -1L)
        if (nextLabel != null && nextTs > 0) {
            OngoingNotifier.show(context, nextLabel, nextTs)
        } else {
            OngoingNotifier.showCompleted(context)
        }
    }
}
