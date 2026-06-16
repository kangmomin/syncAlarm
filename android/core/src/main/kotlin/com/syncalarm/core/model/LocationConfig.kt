package com.syncalarm.core.model

/**
 * 위치 기반 발령 조건(모바일 전용). enabled면 발령 시점에 지정 위치 반경 안에서만 울린다(PRD F6).
 * PC(Windows)는 이 조건을 무시하고 항상 발령한다.
 */
data class LocationConfig(
    val lat: Double,
    val lng: Double,
    val radiusM: Double,
    val enabled: Boolean = true,
)
