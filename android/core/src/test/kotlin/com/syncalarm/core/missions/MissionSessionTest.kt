package com.syncalarm.core.missions

import com.syncalarm.core.model.MathConfig
import com.syncalarm.core.model.Mission
import com.syncalarm.core.model.MissionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionSessionTest {
    private fun math() = Mission(type = MissionType.MATH, math = MathConfig())

    @Test
    fun `advances through all missions then completes`() {
        val s = MissionSession(listOf(math(), math()))
        assertEquals(2, s.total)
        assertFalse(s.isComplete)
        assertEquals(0, s.currentIndex)
        s.completeCurrent()
        assertEquals(1, s.currentIndex)
        assertFalse(s.isComplete)
        s.completeCurrent()
        assertTrue(s.isComplete)
        assertNull(s.current)
    }

    @Test
    fun `empty mission list is immediately complete`() {
        val s = MissionSession(emptyList())
        assertTrue(s.isComplete)
        assertNull(s.current)
        s.completeCurrent() // 무해
        assertTrue(s.isComplete)
    }
}
