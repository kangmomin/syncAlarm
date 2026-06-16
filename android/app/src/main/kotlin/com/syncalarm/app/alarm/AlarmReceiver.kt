package com.syncalarm.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.syncalarm.app.location.LocationGate
import com.syncalarm.core.storage.AlarmStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * AlarmManager 발령 수신. onReceive는 메인 스레드라 Room 접근은 goAsync()+IO에서 한다.
 * 반복 알람이 계속되도록 다음 회차를 재스케줄하고, 이미 해제된 회차면 스킵(F5.3), 아니면 발령 서비스 기동.
 */
@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var store: AlarmStore
    @Inject lateinit var scheduler: AlarmScheduler
    @Inject lateinit var locationGate: LocationGate

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmIntents.ACTION_FIRE) return
        val alarmId = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) ?: return
        val firedAt = intent.getStringExtra(AlarmIntents.EXTRA_FIRED_AT) ?: return
        val label = intent.getStringExtra(AlarmIntents.EXTRA_LABEL).orEmpty()

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val alarm = store.get(alarmId)
                // 다음 회차 재스케줄(반복 지속)
                alarm?.let { scheduler.scheduleNext(it) }
                // 이미 타 기기/이전에 해제된 회차면 발령하지 않음(F5.3)
                if (store.isDismissed(alarmId, firedAt)) return@launch
                // 9a 위치 억제: geofence 밖이면 모바일은 발령 스킵(권한/위치 미확보 시 안전하게 발령)
                if (alarm != null && !locationGate.shouldRing(alarm.location)) return@launch
                AlarmForegroundService.start(context, alarmId, firedAt, label)
            } finally {
                pending.finish()
            }
        }
    }
}
