package com.syncalarm.core.sync

import com.syncalarm.core.model.Alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Windows LwwMerger.cs와 동일한 비교/채택 규칙을 고정한다. */
class LwwMergerTest {

    @Test
    fun `nano precision compared correctly`() {
        val a = "2026-06-15T10:30:45.123456789Z"
        val b = "2026-06-15T10:30:45.123456788Z"
        assertTrue(LwwMerger.compareUpdatedAt(a, b) > 0)
    }

    @Test
    fun `Z and equivalent offset are equal instant`() {
        assertEquals(0, LwwMerger.compareUpdatedAt("2026-06-15T10:30:45Z", "2026-06-15T19:30:45+09:00"))
    }

    @Test
    fun `unparseable treated as oldest`() {
        assertTrue(LwwMerger.compareUpdatedAt("garbage", "2026-06-15T10:30:45Z") < 0)
        assertEquals(0, LwwMerger.compareUpdatedAt("garbage", ""))
    }

    @Test
    fun `server wins on tie`() {
        val local = Alarm(id = "1", timeOfDay = "07:00", updatedAt = "2026-06-15T10:30:45Z")
        val server = Alarm(id = "1", timeOfDay = "08:00", updatedAt = "2026-06-15T10:30:45Z")
        assertSame(server, LwwMerger.pickLatest(local, server))
    }

    @Test
    fun `newer local wins`() {
        val local = Alarm(id = "1", timeOfDay = "07:00", updatedAt = "2026-06-15T10:30:46Z")
        val server = Alarm(id = "1", timeOfDay = "08:00", updatedAt = "2026-06-15T10:30:45Z")
        assertSame(local, LwwMerger.pickLatest(local, server))
    }
}
