package com.wakeupapp.routine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// 폰이 재부팅되면 예약된 알람이 사라집니다.
// 재부팅 후 앱을 한 번 열면 진행 중이던 루틴 알람이 자동으로 다시 예약됩니다 (MainActivity에서 처리).
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // 현재 버전은 별도 동작 없음 (다음 앱 실행 시 MainActivity가 재예약)
    }
}
