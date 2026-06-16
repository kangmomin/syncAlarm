package com.syncalarm.core.missions

import com.syncalarm.core.model.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 수학 문제 생성 규칙을 고정한다. (시드 기반 수열은 C#과 일치하지 않으므로 규칙·정확성만 검증)
 */
class MathMissionTest {

    @Test
    fun `count respected with minimum of one`() {
        val g = MathMissionGenerator(Random(1))
        assertEquals(3, g.generate(3, Difficulty.NORMAL).size)
        assertEquals(1, g.generate(0, Difficulty.NORMAL).size)
        assertEquals(1, g.generate(-5, Difficulty.NORMAL).size)
    }

    @Test
    fun `answers are arithmetically correct and subtraction never negative`() {
        val g = MathMissionGenerator(Random(42))
        for (d in Difficulty.entries) {
            for (p in g.generate(300, d)) {
                val parts = p.question.split(" ")
                assertEquals(3, parts.size)
                val a = parts[0].toLong()
                val op = parts[1]
                val b = parts[2].toLong()
                val expected = when (op) {
                    "+" -> a + b
                    "-" -> a - b
                    "*" -> a * b
                    else -> error("unexpected op: $op")
                }
                assertEquals(p.question, expected, p.answer)
                if (op == "-") assertTrue("subtraction must be non-negative: ${p.question}", p.answer >= 0)
            }
        }
    }

    @Test
    fun `easy uses only plus minus within 1 to 9`() {
        val g = MathMissionGenerator(Random(7))
        for (p in g.generate(300, Difficulty.EASY)) {
            val parts = p.question.split(" ")
            val a = parts[0].toInt()
            val op = parts[1]
            val b = parts[2].toInt()
            assertTrue("easy ops are + or -: $op", op == "+" || op == "-")
            assertTrue("operands in 1..9: ${p.question}", a in 1..9 && b in 1..9)
        }
    }
}
