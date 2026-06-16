package com.syncalarm.app.alarm

import android.content.Context
import com.syncalarm.core.scheduling.FiredAtKey
import com.syncalarm.core.scheduling.OccurrenceCalculator
import com.syncalarm.core.storage.AlarmStore
import java.time.Duration
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 크래시/재부팅/절전으로 놓친 회차 복구(PRD E9). 가장 최근 회차가 maxDuration 이내이고 미해제면 한 건만 발령한다.
 * Windows AlarmCoordinator.RecoverMissedFiring 미러.
 */
@Singleton
class MissedAlarmRecovery @Inject constructor(
    private val store: AlarmStore,
    private val calculator: OccurrenceCalculator,
) {
    fun recoverOnce(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        for (alarm in store.getActive()) {
            if (!alarm.enabled) continue
            val prev = calculator.previousOccurrence(alarm.timeOfDay, alarm.repeatDays, now) ?: continue
            val firedAt = FiredAtKey.from(prev)
            val maxDuration = Duration.ofMinutes(maxOf(1, alarm.maxDurationMin).toLong())
            val elapsed = Duration.between(prev, now)
            if (!elapsed.isNegative && elapsed <= maxDuration && !store.isDismissed(alarm.id, firedAt)) {
                AlarmForegroundService.start(context, alarm.id, firedAt, alarm.label)
                return // 한 번에 하나만 복구
            }
        }
    }
}
