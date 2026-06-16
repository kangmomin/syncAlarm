package com.syncalarm.core.scheduling

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * firedAt = 양 기기가 공유하는 발령 회차 식별자(결정론적). 실제 발령 순간이 아니라
 * "스케줄된 발령 시각"을 UTC 초 단위 'Z' 포맷으로 직렬화한다.
 * Windows(SyncAlarm.Core/Scheduling/FiredAtKey.cs)와 반드시 동일해야 해제 동기화가 성립한다.
 * 규칙: 초 단위, 소수초 없음, 항상 UTC 'Z'. 스누즈 재발령도 원 회차 키를 유지한다.
 */
object FiredAtKey {
    // Java DateTimeFormatter는 'T'도 예약문자이므로 인용한다. 소수초/존 정보는 포함하지 않는다.
    private val FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT)

    private val UTC: ZoneId = ZoneId.of("UTC")

    /**
     * @param localFireTime 스케줄된 로컬 발령 시각(벽시계)
     * @param zone 기기 타임존(테스트에서 고정 가능). 기본은 시스템 기본 존.
     */
    fun from(localFireTime: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): String =
        localFireTime.atZone(zone).withZoneSameInstant(UTC).format(FORMAT)
}
