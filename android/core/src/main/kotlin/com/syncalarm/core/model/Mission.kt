package com.syncalarm.core.model

enum class MissionType { MATH, PHOTO }

enum class Difficulty { EASY, NORMAL, HARD }

/**
 * 미션. 서버는 missions를 opaque JSON으로 다루므로 스키마는 클라이언트가 소유한다.
 * Windows·Android가 동일한 JSON을 읽고 써야 한다(원본 SyncAlarm.Core/Models/Mission.cs).
 */
data class Mission(
    val type: MissionType,
    val math: MathConfig? = null,
    val photo: PhotoConfig? = null,
    val fallback: Mission? = null,
)

data class MathConfig(
    val count: Int = 3,
    val difficulty: Difficulty = Difficulty.NORMAL,
)

data class PhotoConfig(
    val baselineRef: String? = null,
    val threshold: Double = 0.8,
    val maxFailToFallback: Int = 5,
)
