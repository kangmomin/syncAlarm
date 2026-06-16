package com.syncalarm.core.missions

import com.syncalarm.core.model.MathConfig
import com.syncalarm.core.model.Mission
import com.syncalarm.core.model.MissionType

/**
 * 미션 폴백 해석. 사진 미션이 maxFailToFallback회 실패하면 대체 미션으로 전환해 영구 잠김을 막는다(PRD F4.3.3).
 * Android는 Windows와 달리 사진 미션을 실제 수행하므로, 사전 일괄 대체가 아니라 실패 누적 시점에 이 폴백을 쓴다.
 */
object MissionResolver {
    /** 폴백 미션. 명시 fallback이 없으면 기본 수학(3문제, normal)으로. */
    fun fallbackFor(mission: Mission): Mission = mission.fallback ?: defaultMath()

    private fun defaultMath() = Mission(type = MissionType.MATH, math = MathConfig())
}
