package com.syncalarm.core.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoUtilsTest {

    @Test
    fun `same point is zero`() {
        assertEquals(0.0, GeoUtils.distanceMeters(37.5665, 126.9780, 37.5665, 126.9780), 0.001)
    }

    @Test
    fun `one degree latitude is about 111km`() {
        val d = GeoUtils.distanceMeters(37.0, 127.0, 38.0, 127.0)
        assertTrue("expected ~111km, got $d", d in 110_000.0..112_000.0)
    }

    @Test
    fun `short distance within radius`() {
        // 서울시청 근처 약 150m 이동
        val d = GeoUtils.distanceMeters(37.5665, 126.9780, 37.5678, 126.9782)
        assertTrue("expected ~150m, got $d", d in 100.0..200.0)
    }
}
