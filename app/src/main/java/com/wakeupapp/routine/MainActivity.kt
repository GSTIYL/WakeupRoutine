package com.wakeupapp.routine

import android.app.AlarmManager
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import com.wakeupapp.routine.databinding.ActivityMainBinding
import com.wakeupapp.routine.databinding.DialogAddItemBinding
import com.wakeupapp.routine.databinding.DialogEditItemBinding
import com.wakeupapp.routine.databinding.DialogSettingsBinding
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: RoutineAdapter
    private var state = RoutineState()
    private var tickTimer: Timer? = null

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        askNotificationPermission()
        checkBatteryOptimization()
        setupRecycler()
        setupWakeRow()

        binding.btnShowAddForm.setOnClickListener { showAddItemDialog() }
        binding.btnSleep.setOnClickListener { startSleep() }
        binding.btnReset.setOnClickListener { resetAll() }
        binding.btnSettings.setOnClickListener { showSettingsDialog() }
        binding.routineTrack.onSeek = { minute -> onTrackSeek(minute) }

        FirebaseRepo.listen { newState ->
            state = newState
            renderUi()
            if (newState.sessionActive) {
                rescheduleItemAlarms()
            }
        }

        startTicker()
    }

    override fun onDestroy() {
        super.onDestroy()
        tickTimer?.cancel()
    }

    override fun onResume() {
        super.onResume()
        // 앱을 열면 기상 알람(소리+진동)을 자동으로 끔
        stopService(Intent(this, AlarmRingService::class.java))
    }

    private fun setupRecycler() {
        adapter = RoutineAdapter(
            items = mutableListOf(),
            sessionActive = false,
            targetTimes = emptyMap(),
            now = System.currentTimeMillis(),
            onDelete = { item -> deleteItem(item) },
            onReorder = { newOrder -> FirebaseRepo.saveItems(newOrder) },
            onEdit = { item -> showEditDialog(item) },
            formatOffsetLabel = { index, item -> formatOffsetLabel(index, item) },
            formatTime = { formatTime(it) },
            formatCountdown = { formatCountdown(it) }
        )
        binding.itemsRecycler.layoutManager = LinearLayoutManager(this)
        binding.itemsRecycler.adapter = adapter

        val callback = RoutineDragCallback(adapter) { !state.sessionActive }
        ItemTouchHelper(callback).attachToRecyclerView(binding.itemsRecycler)
    }

    private fun setupWakeRow() {
        binding.wakeRow.ivDrag.visibility = View.GONE
        binding.wakeRow.btnDelete.visibility = View.GONE
        binding.wakeRow.tvItemName.text = "기상"
    }

    private fun showSettingsDialog() {
        val dialogBinding = DialogSettingsBinding.inflate(layoutInflater)
        val settings = SettingsRepo.get(this)

        dialogBinding.etSleepHour.setText(settings.sleepHour.toString())
        dialogBinding.etSleepMin.setText(settings.sleepMin.toString())
        dialogBinding.swVibration.isChecked = settings.vibrationEnabled
        dialogBinding.swSound.isChecked = settings.soundEnabled
        when (settings.intensity) {
            "weak" -> dialogBinding.rbWeak.isChecked = true
            "strong" -> dialogBinding.rbStrong.isChecked = true
            else -> dialogBinding.rbMedium.isChecked = true
        }

        dialogBinding.swVibration.setOnCheckedChangeListener { _, checked ->
            SettingsRepo.setVibrationEnabled(this, checked)
        }
        dialogBinding.swSound.setOnCheckedChangeListener { _, checked ->
            SettingsRepo.setSoundEnabled(this, checked)
        }
        dialogBinding.rgIntensity.setOnCheckedChangeListener { _, checkedId ->
            val intensity = when (checkedId) {
                dialogBinding.rbWeak.id -> "weak"
                dialogBinding.rbStrong.id -> "strong"
                else -> "medium"
            }
            SettingsRepo.setIntensity(this, intensity)
        }

        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogBinding.btnCloseSettings.setOnClickListener {
            val h = dialogBinding.etSleepHour.text.toString().toIntOrNull() ?: 8
            val m = dialogBinding.etSleepMin.text.toString().toIntOrNull() ?: 0
            SettingsRepo.setSleepDuration(this, h, m)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun showEditDialog(item: RoutineItem) {
        val idx = state.items.indexOfFirst { it.id == item.id }
        if (idx == -1) return

        val dialogBinding = DialogEditItemBinding.inflate(layoutInflater)
        dialogBinding.etEditLabel.setText(item.label)
        dialogBinding.etEditHour.setText((item.offsetMin / 60).toString())
        dialogBinding.etEditMin.setText((item.offsetMin % 60).toString())
        dialogBinding.swEditVibrate.isChecked = item.vibrate
        val baseLabel = if (idx == 0) "기상" else state.items[idx - 1].label
        dialogBinding.tvEditOffsetHint.text = "\"$baseLabel\" 후 기준 시간"

        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogBinding.btnSaveEdit.setOnClickListener {
            val label = dialogBinding.etEditLabel.text.toString().trim()
            val h = dialogBinding.etEditHour.text.toString().toIntOrNull() ?: 0
            val m = dialogBinding.etEditMin.text.toString().toIntOrNull() ?: 0
            if (label.isEmpty()) {
                Toast.makeText(this, "항목 이름을 입력해주세요", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (h == 0 && m == 0) {
                Toast.makeText(this, "0분 뒤는 입력할 수 없어요", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val updated = state.items.toMutableList()
            updated[idx] = item.copy(label = label, offsetMin = h * 60 + m, vibrate = dialogBinding.swEditVibrate.isChecked)
            FirebaseRepo.saveItems(updated)
            dialog.dismiss()
        }

        dialogBinding.btnDeleteInEdit.setOnClickListener {
            deleteItem(item)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun startTicker() {
        tickTimer = Timer()
        tickTimer?.scheduleAtFixedRate(object : TimerTask() {
            override fun run() {
                runOnUiThread { renderUi() }
            }
        }, 0, 30_000)
    }

    // ---------- 권한 관련 ----------

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun checkBatteryOptimization() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            Toast.makeText(
                this,
                "정확한 알람을 위해 다음 화면에서 '배터리 최적화 제외'를 허용해주세요",
                Toast.LENGTH_LONG
            ).show()
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (e: Exception) { }
        }
    }

    private fun ensureExactAlarmPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= 31) {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!am.canScheduleExactAlarms()) {
                Toast.makeText(this, "정확한 알람 권한을 허용해주세요", Toast.LENGTH_LONG).show()
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                startActivity(intent)
                return false
            }
        }
        return true
    }

    // ---------- 항목 조작 ----------

    private fun showAddItemDialog() {
        val dialogBinding = DialogAddItemBinding.inflate(layoutInflater)
        val lastLabel = state.items.lastOrNull()?.label ?: "기상"
        dialogBinding.tvAddOffsetHint.text = "\"$lastLabel\" 후 기준 시간"

        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogBinding.btnSaveAdd.setOnClickListener {
            val label = dialogBinding.etAddLabel.text.toString().trim()
            val h = dialogBinding.etAddHour.text.toString().toIntOrNull() ?: 0
            val m = dialogBinding.etAddMin.text.toString().toIntOrNull() ?: 0
            if (label.isEmpty()) {
                Toast.makeText(this, "항목 이름을 입력해주세요", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (h == 0 && m == 0) {
                Toast.makeText(this, "0분 뒤는 입력할 수 없어요. 최소 1분 이상 입력해주세요", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val newItem = RoutineItem(
                id = UUID.randomUUID().toString(),
                label = label,
                offsetMin = h * 60 + m,
                vibrate = dialogBinding.swAddVibrate.isChecked
            )
            FirebaseRepo.saveItems(state.items + newItem)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun deleteItem(item: RoutineItem) {
        FirebaseRepo.saveItems(state.items.filter { it.id != item.id })
    }

    // ---------- 취침 / 기상 / 항목별 시작 ----------

    private fun scheduleSleep(durationMin: Int) {
        if (durationMin <= 0) {
            Toast.makeText(this, "취침 시간을 선택해주세요", Toast.LENGTH_SHORT).show()
            return
        }
        if (!ensureExactAlarmPermission()) return
        try {
            val targetTs = System.currentTimeMillis() + durationMin * 60_000L
            AlarmScheduler.scheduleWakeAlarm(this, targetTs)
            FirebaseRepo.startSleep(targetTs)
            OngoingNotifier.show(this, "기상 알람", targetTs)
            Toast.makeText(this, "${formatTime(targetTs)}에 기상 알람이 울려요", Toast.LENGTH_LONG).show()
        } catch (e: Exception) { }
    }

    private fun startSleep() {
        val settings = SettingsRepo.get(this)
        scheduleSleep(settings.sleepHour * 60 + settings.sleepMin)
    }

    private fun startWakeNow() {
        if (state.items.isEmpty()) {
            Toast.makeText(this, "먼저 루틴 항목을 추가해주세요", Toast.LENGTH_SHORT).show()
        }
        if (!ensureExactAlarmPermission()) return

        if (state.sleepPending) {
            AlarmScheduler.cancelWakeAlarm(this)
        }
        FirebaseRepo.startSession(System.currentTimeMillis())
    }

    // 특정 항목부터 바로 시작 (실수로 놓쳤을 때 대비용)
    private fun startFromItem(item: RoutineItem) {
        val idx = state.items.indexOfFirst { it.id == item.id }
        if (idx == -1) return
        if (!ensureExactAlarmPermission()) return

        try {
            var cumulativeMin = 0
            for (i in 0..idx) cumulativeMin += state.items[i].offsetMin
            val sessionStart = System.currentTimeMillis() - cumulativeMin * 60_000L

            if (state.sleepPending) {
                AlarmScheduler.cancelWakeAlarm(this)
            }
            FirebaseRepo.startSession(sessionStart)
            Toast.makeText(this, "\"${item.label}\" 항목부터 시작합니다", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) { }
    }

    private fun resetAll() {
        if (state.sleepPending) {
            AlarmScheduler.cancelWakeAlarm(this)
            FirebaseRepo.cancelSleep()
            OngoingNotifier.cancel(this)
        }
        if (state.sessionActive) {
            AlarmScheduler.cancelItemAlarms(this, state.items)
            FirebaseRepo.resetSession()
        }
    }

    // ---------- 알람 예약 ----------

    private fun rescheduleItemAlarms() {
        AlarmScheduler.cancelItemAlarms(this, state.items)
        val targets = AlarmScheduler.computeTargets(state.items, state.sessionStart)
        AlarmScheduler.scheduleItemAlarms(this, state.items, targets)
    }

    // ---------- 화면 렌더링 ----------

    private fun renderUi() {
        val now = System.currentTimeMillis()
        val targets = if (state.sessionActive) AlarmScheduler.computeTargets(state.items, state.sessionStart) else emptyMap()

        adapter.updateData(state.items, state.sessionActive, targets, now)
        updateWakeRow(now)
        updateRoutineTrack(now)

        when {
            state.sessionActive -> {
                binding.idleActionGroup.visibility = View.GONE
                binding.activeActionGroup.visibility = View.VISIBLE
                binding.btnReset.text = "루틴 재설정"

                val next = state.items.firstOrNull { (targets[it.id] ?: 0L) > now }
                if (next != null) {
                    val target = targets[next.id] ?: now
                    binding.tvStatusLabel.text = "다음 일정"
                    binding.tvStatusValue.text = "${next.label} · ${formatCountdown(target - now)}"
                } else {
                    binding.tvStatusLabel.text = "오늘 루틴 완료"
                    binding.tvStatusValue.text = "수고했어요 🎉"
                }
                binding.tvSubtitle.text = "기상 시각 ${formatTime(state.sessionStart)} · 루틴 진행 중"
            }
            state.sleepPending -> {
                binding.idleActionGroup.visibility = View.GONE
                binding.activeActionGroup.visibility = View.VISIBLE
                binding.btnReset.text = "취침 취소"

                binding.tvStatusLabel.text = "취침 중"
                binding.tvStatusValue.text = "${formatTime(state.sleepTarget)} · ${formatCountdown(state.sleepTarget - now)} 기상"
                binding.tvSubtitle.text = "잘 자요 😴 설정한 시간에 진동 알람이 울려요"
            }
            else -> {
                binding.idleActionGroup.visibility = View.VISIBLE
                binding.activeActionGroup.visibility = View.GONE
                binding.tvSubtitle.text = "숙면 후, 정해진 흐름대로 하루를 시작하세요."
            }
        }
    }

    // 지금 화면에 보여줘야 할 '실제' 취침 구간 길이(분).
    // 취침 중/세션 진행 중이면 실제로 예약했던 시간(sleepTarget-sleepStart)을 쓰고,
    // 그 외(아직 아무것도 시작 안 함)에는 설정(⚙)의 기본 취침 시간을 사용.
    private fun computeEffectiveSleepMin(): Int {
        val settings = SettingsRepo.get(this)
        val defaultMin = settings.sleepHour * 60 + settings.sleepMin
        return when {
            state.sleepPending && state.sleepStart > 0 ->
                ((state.sleepTarget - state.sleepStart) / 60000L).toInt().coerceAtLeast(1)
            state.sessionActive && state.sleepStart > 0 && state.sleepTarget > state.sleepStart ->
                ((state.sleepTarget - state.sleepStart) / 60000L).toInt().coerceAtLeast(1)
            else -> defaultMin
        }
    }

    private fun updateRoutineTrack(now: Long) {
        val sleepMin = computeEffectiveSleepMin()

        val elapsedMin: Float = when {
            state.sessionActive -> sleepMin + (now - state.sessionStart) / 60000f
            state.sleepPending -> {
                if (state.sleepStart > 0) ((now - state.sleepStart) / 60000f).coerceAtLeast(0f) else 0f
            }
            else -> 0f
        }
        binding.routineTrack.setModel(sleepMin, state.items, elapsedMin)
    }

    private fun onTrackSeek(tappedMin: Int) {
        val sleepMin = computeEffectiveSleepMin()

        if (tappedMin <= sleepMin) {
            // 취침 구간에서 손을 뗌 → 그 시간만큼 후 기상 예약
            scheduleSleep(tappedMin)
        } else {
            // 항목 구간에서 손을 뗌 → 그 정확한 지점(연속 위치)부터 루틴 시작
            val itemMin = tappedMin - sleepMin
            if (!ensureExactAlarmPermission()) return
            if (state.sleepPending) {
                AlarmScheduler.cancelWakeAlarm(this)
            }
            try {
                val sessionStart = System.currentTimeMillis() - itemMin * 60_000L
                FirebaseRepo.startSession(sessionStart)
                Toast.makeText(this, "루틴을 시작합니다", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) { }
        }
    }

    private fun updateWakeRow(now: Long) {
        if (state.sessionActive) {
            binding.wakeRow.tvItemTime.text = "${formatTime(state.sessionStart)} · 완료"
            binding.wakeRow.root.alpha = 0.5f
        } else {
            binding.wakeRow.tvItemTime.text = "루틴 진행 칸에서 시작"
            binding.wakeRow.root.alpha = 1f
        }
    }

    private fun formatOffsetLabel(index: Int, item: RoutineItem): String {
        val baseLabel = if (index == 0) "기상" else state.items[index - 1].label
        return "$baseLabel ${formatOffset(item.offsetMin)}"
    }

    private fun formatTime(ts: Long): String {
        val sdf = SimpleDateFormat("a h:mm", Locale.KOREA)
        return sdf.format(Date(ts))
    }

    private fun formatOffset(min: Int): String {
        val h = min / 60
        val m = min % 60
        val sb = StringBuilder()
        if (h > 0) sb.append("${h}시간 ")
        if (m > 0 || h == 0) sb.append("${m}분")
        return sb.toString().trim() + " 후"
    }

    private fun formatCountdown(ms: Long): String {
        if (ms <= 0) return "지금"
        val totalMin = (ms / 60000L) + 1
        val h = totalMin / 60
        val m = totalMin % 60
        return if (h > 0) "${h}시간 ${m}분 후" else "${m}분 후"
    }
}
