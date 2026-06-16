package com.syncalarm.core.scheduling

import java.time.LocalDateTime
import java.time.LocalTime

/**
 * 알람의 다음/이전 발령(로컬) 시각을 계산한다. repeatDays가 비면 일회성(다음 1회).
 * Windows OccurrenceCalculator.cs를 그대로 포팅 — 양방향 최대 8일(0..7) 스캔.
 */
class OccurrenceCalculator {

    /**
     * @param repeatDays 0=일..6=토
     * @param afterLocal 이 시각 이후의 발령을 찾는다
     */
    fun nextOccurrence(timeOfDay: String, repeatDays: List<Int>, afterLocal: LocalDateTime): LocalDateTime? {
        val hm = parseHourMin(timeOfDay) ?: return null
        for (i in 0..7) {
            val d = afterLocal.toLocalDate().plusDays(i.toLong())
            val cand = LocalDateTime.of(d, LocalTime.of(hm.first, hm.second))
            if (!cand.isAfter(afterLocal)) continue
            val dow = cand.dayOfWeek.value % 7 // Java 월=1..일=7 → 일=0..토=6
            if (repeatDays.isEmpty() || repeatDays.contains(dow)) return cand
        }
        return null
    }

    /** beforeLocal 이전(또는 같은) 가장 최근 발령 시각. 크래시/재부팅 복구용(PRD E9). */
    fun previousOccurrence(timeOfDay: String, repeatDays: List<Int>, beforeLocal: LocalDateTime): LocalDateTime? {
        val hm = parseHourMin(timeOfDay) ?: return null
        for (i in 0..7) {
            val d = beforeLocal.toLocalDate().minusDays(i.toLong())
            val cand = LocalDateTime.of(d, LocalTime.of(hm.first, hm.second))
            if (cand.isAfter(beforeLocal)) continue
            val dow = cand.dayOfWeek.value % 7
            if (repeatDays.isEmpty() || repeatDays.contains(dow)) return cand
        }
        return null
    }

    companion object {
        /** "HH:MM" → (hour, minute). 형식 오류/범위 밖은 null. */
        fun parseHourMin(timeOfDay: String?): Pair<Int, Int>? {
            val parts = (timeOfDay ?: "").split(":")
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return h to m
        }
    }
}
