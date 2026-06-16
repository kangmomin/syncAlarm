package com.syncalarm.core.contract

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * 서버 alarmDTO(camelCase). missions/location/sound/snooze는 서버에서 opaque JSON이며 스키마는 클라가 소유.
 * Kotlin 프로퍼티명이 camelCase라 서버 키와 그대로 일치한다(별도 네이밍 정책 불필요).
 * Windows SyncAlarm.ApiClient/Contracts/AlarmDto.cs 미러.
 */
@Serializable
data class AlarmDto(
    val id: String = "",
    val timeOfDay: String = "",
    val repeatDays: List<Int> = emptyList(),
    val label: String = "",
    val enabled: Boolean = false,
    val missions: List<MissionDto> = emptyList(),
    val location: LocationDto? = null,  // 모바일 전용 위치 조건(Windows는 미사용)
    val sound: JsonObject? = null,
    val maxDurationMin: Int = 0,
    val snooze: SnoozeDto? = null,
    val updatedAt: String = "",         // PUT 시 LWW expected로 재전송
    val deletedAt: String? = null,
)

@Serializable
data class MissionDto(
    val type: String = "",                          // "math" | "photo"
    val config: JsonObject = JsonObject(emptyMap()), // type별 구조(MathConfig/PhotoConfig)
    val fallback: MissionDto? = null,
)

@Serializable
data class SnoozeDto(
    val enabled: Boolean = false,
    val intervalMin: Int = 5,
    val maxCount: Int = 3,
)

@Serializable
data class LocationDto(
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val radiusM: Double = 0.0,
    val enabled: Boolean = false,
)
