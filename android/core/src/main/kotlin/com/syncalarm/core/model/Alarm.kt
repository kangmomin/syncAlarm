package com.syncalarm.core.model

/**
 * 동기화 대상 알람. updatedAt은 서버가 준 RFC3339Nano 원문을 보존한다(LWW 비교/재전송용, 절삭 금지).
 * Windows SyncAlarm.Core/Models/Alarm.cs 미러.
 */
data class Alarm(
    val id: String,
    val timeOfDay: String,                    // "HH:MM" (로컬 시간)
    val repeatDays: List<Int> = emptyList(),  // 0=일..6=토, 빈=일회성
    val label: String = "",
    val enabled: Boolean = true,
    val missions: List<Mission> = emptyList(),
    val location: LocationConfig? = null,     // 모바일 위치 억제(PC는 무시)
    val snooze: SnoozeConfig = SnoozeConfig(),
    val maxDurationMin: Int = 15,
    val updatedAt: String = "",               // RFC3339Nano 원문(절삭 금지)
    val deletedAt: String? = null,
) {
    val isDeleted: Boolean get() = !deletedAt.isNullOrEmpty()
}
