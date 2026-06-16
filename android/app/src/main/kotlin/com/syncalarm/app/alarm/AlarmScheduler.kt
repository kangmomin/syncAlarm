package com.syncalarm.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.syncalarm.app.MainActivity
import com.syncalarm.core.model.Alarm
import com.syncalarm.core.scheduling.FiredAtKey
import com.syncalarm.core.scheduling.OccurrenceCalculator
import com.syncalarm.core.storage.AlarmStore
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * AlarmManager.setAlarmClock로 다음 회차를 정확 발령한다(Doze에서도 정확). Windows TimerAlarmScheduler 대응.
 * firedAt 키는 :core FiredAtKey로 생성해 Windows와 동일(20자 UTC Z).
 */
class AlarmScheduler(
    private val context: Context,
    private val store: AlarmStore,
    private val calculator: OccurrenceCalculator,
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    /** 활성·enabled 알람 전부의 다음 회차를 (재)스케줄. 동기화/부팅/변경 후 호출. */
    fun rescheduleAll() {
        for (alarm in store.getActive()) {
            if (alarm.enabled) scheduleNext(alarm) else cancel(alarm.id)
        }
    }

    /** 알람의 다음 발령을 예약. 반복 알람이 계속 울리도록 발령 시 리시버가 다시 호출한다. */
    fun scheduleNext(alarm: Alarm, fromLocal: LocalDateTime = LocalDateTime.now()) {
        val next = calculator.nextOccurrence(alarm.timeOfDay, alarm.repeatDays, fromLocal) ?: return
        val firedAt = FiredAtKey.from(next) // 시스템 존 기준 UTC Z
        val triggerMillis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val operation = firePendingIntent(alarm.id, firedAt, alarm.label)
        val info = AlarmManager.AlarmClockInfo(triggerMillis, showPendingIntent())
        alarmManager.setAlarmClock(info, operation)
    }

    fun cancel(alarmId: String) {
        alarmManager.cancel(firePendingIntent(alarmId, firedAt = "", label = ""))
    }

    private fun firePendingIntent(alarmId: String, firedAt: String, label: String): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmIntents.ACTION_FIRE
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmIntents.EXTRA_FIRED_AT, firedAt)
            putExtra(AlarmIntents.EXTRA_LABEL, label)
        }
        return PendingIntent.getBroadcast(
            context,
            AlarmIntents.requestCode(alarmId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** AlarmClockInfo의 showIntent(시계 UI 탭 시 앱 열기). */
    private fun showPendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
