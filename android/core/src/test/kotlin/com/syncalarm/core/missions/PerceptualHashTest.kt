package com.syncalarm.core.missions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerceptualHashTest {

    @Test
    fun `identical images have similarity 1`() {
        val img = IntArray(64) { (it * 4) % 256 }
        val h = PerceptualHash.aHash(img)
        assertEquals(1.0, PerceptualHash.similarity(h, h), 0.0)
    }

    @Test
    fun `inverted pattern is far apart`() {
        // 절반은 어둡고 절반은 밝은 패턴 vs 그 반전 → 해시 비트가 크게 달라짐
        val a = IntArray(64) { if (it < 32) 0 else 255 }
        val b = IntArray(64) { if (it < 32) 255 else 0 }
        val sim = PerceptualHash.similarity(PerceptualHash.aHash(a), PerceptualHash.aHash(b))
        assertTrue("expected low similarity, got $sim", sim <= 0.1)
    }

    @Test
    fun `small noise keeps high similarity above typical threshold`() {
        val base = IntArray(64) { (it * 3) % 256 }
        val noisy = IntArray(64) { (base[it] + if (it % 16 == 0) 5 else 0).coerceIn(0, 255) }
        val sim = PerceptualHash.similarity(PerceptualHash.aHash(base), PerceptualHash.aHash(noisy))
        assertTrue("expected high similarity, got $sim", sim >= 0.8)
    }

    @Test
    fun `rejects wrong sample size`() {
        try {
            PerceptualHash.aHash(IntArray(63))
            throw AssertionError("expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }
}
