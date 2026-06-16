package com.syncalarm.core.missions

import com.syncalarm.core.model.Difficulty
import kotlin.random.Random

data class MathProblem(val question: String, val answer: Long)

/**
 * 난이도별 사칙연산 문제를 생성한다. Random을 주입받아 테스트 가능.
 *
 * 주의: C# System.Random과 Kotlin Random은 알고리즘이 달라 같은 시드라도 수열이 일치하지 않는다.
 * 그러나 수학 문제는 기기별 로컬 생성이고 동기화 대상이 아니므로, 규칙(범위·연산자·음수 회피·연산 정확성)만
 * Windows MathMission.cs와 동일하면 된다.
 */
class MathMissionGenerator(private val rng: Random) {
    constructor(seed: Int) : this(Random(seed))

    fun generate(count: Int, difficulty: Difficulty): List<MathProblem> {
        val n = maxOf(1, count)
        return (0 until n).map { next(difficulty) }
    }

    private fun next(d: Difficulty): MathProblem {
        val (min, max, ops) = when (d) {
            Difficulty.EASY -> Triple(1, 9, charArrayOf('+', '-'))
            Difficulty.HARD -> Triple(10, 99, charArrayOf('+', '-', '*'))
            else -> Triple(1, 20, charArrayOf('+', '-', '*'))
        }
        val op = ops[rng.nextInt(ops.size)]
        var a = rng.nextInt(min, max + 1).toLong()
        var b = rng.nextInt(min, max + 1).toLong()
        if (op == '-' && b > a) {
            val t = a; a = b; b = t // 음수 답 회피
        }
        val ans = when (op) {
            '+' -> a + b
            '-' -> a - b
            '*' -> a * b
            else -> a + b
        }
        return MathProblem("$a $op $b", ans)
    }
}
