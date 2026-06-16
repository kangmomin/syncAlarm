package com.syncalarm.core.scheduling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

/** Windows OccurrenceCalculatorTests와 동일한 회차 계산을 고정한다. */
class OccurrenceCalculatorTest {
    private val calc = OccurrenceCalculator()

    @Test
    fun `oneshot before time returns same day`() {
        val r = calc.nextOccurrence("07:00", emptyList(), LocalDateTime.of(2026, 6, 16, 6, 0))
        assertEquals(LocalDateTime.of(2026, 6, 16, 7, 0), r)
    }

    @Test
    fun `oneshot after time returns next day`() {
        val r = calc.nextOccurrence("07:00", emptyList(), LocalDateTime.of(2026, 6, 16, 8, 0))
        assertEquals(LocalDateTime.of(2026, 6, 17, 7, 0), r)
    }

    @Test
    fun `invalid times return null`() {
        val after = LocalDateTime.of(2026, 6, 16, 6, 0)
        assertNull(calc.nextOccurrence("25:00", emptyList(), after))
        assertNull(calc.nextOccurrence("07:60", emptyList(), after))
        assertNull(calc.nextOccurrence("noon", emptyList(), after))
    }

    @Test
    fun `repeating finds next matching weekday`() {
        // 2026-06-16은 화요일(dow=2). 월요일(1)만 반복 → 화요일 이후 다음 월요일 2026-06-22.
        val r = calc.nextOccurrence("07:00", listOf(1), LocalDateTime.of(2026, 6, 16, 8, 0))
        assertEquals(LocalDateTime.of(2026, 6, 22, 7, 0), r)
    }

    @Test
    fun `previous occurrence at or before time`() {
        val r = calc.previousOccurrence("07:00", emptyList(), LocalDateTime.of(2026, 6, 16, 8, 0))
        assertEquals(LocalDateTime.of(2026, 6, 16, 7, 0), r)
    }
}
