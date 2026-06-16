package com.syncalarm.core.scheduling

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** firedAt 키가 Windows와 비트 동일(초 단위·소수초 없음·UTC Z)인지 고정한다. */
class FiredAtKeyTest {

    @Test
    fun `KST 0700 maps to previous-day 2200Z`() {
        // KST(UTC+9, 서머타임 없음) 07:00 → UTC 전날 22:00. 결정성 위해 존을 고정.
        val local = LocalDateTime.of(2026, 6, 16, 7, 0, 0)
        assertEquals("2026-06-15T22:00:00Z", FiredAtKey.from(local, ZoneId.of("Asia/Seoul")))
    }

    @Test
    fun `UTC zone passes through unchanged`() {
        val local = LocalDateTime.of(2026, 6, 16, 7, 0, 0)
        assertEquals("2026-06-16T07:00:00Z", FiredAtKey.from(local, ZoneId.of("UTC")))
    }

    @Test
    fun `format is 20 chars, seconds precision, ends with Z`() {
        val key = FiredAtKey.from(LocalDateTime.of(2026, 1, 2, 3, 4, 5), ZoneId.of("UTC"))
        assertEquals("2026-01-02T03:04:05Z", key)
        assertEquals(20, key.length)
    }
}
