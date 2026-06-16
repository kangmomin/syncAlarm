package com.syncalarm.core.contract

import com.syncalarm.core.model.Alarm
import com.syncalarm.core.model.Difficulty
import com.syncalarm.core.model.LocationConfig
import com.syncalarm.core.model.MathConfig
import com.syncalarm.core.model.Mission
import com.syncalarm.core.model.MissionType
import com.syncalarm.core.model.PhotoConfig
import com.syncalarm.core.model.SnoozeConfig
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * 서버 DTO ↔ Core 도메인 변환. 미션 JSON 스키마(클라 소유)를 여기서 해석한다.
 * Windows SyncAlarm.ApiClient/Mapping/AlarmMapper.cs 포팅.
 */
object AlarmMapper {

    fun toDomain(d: AlarmDto): Alarm = Alarm(
        id = d.id,
        timeOfDay = d.timeOfDay,
        repeatDays = d.repeatDays,
        label = d.label,
        enabled = d.enabled,
        missions = d.missions.map(::toDomainMission),
        location = d.location?.let { LocationConfig(it.lat, it.lng, it.radiusM, it.enabled) },
        snooze = d.snooze?.let { SnoozeConfig(it.enabled, it.intervalMin, it.maxCount) } ?: SnoozeConfig(),
        maxDurationMin = d.maxDurationMin,
        updatedAt = d.updatedAt,
        deletedAt = d.deletedAt,
    )

    /** @param expectedUpdatedAt PUT(LWW) 시 보유 updatedAt. null이면 알람의 updatedAt 사용. */
    fun toDto(a: Alarm, expectedUpdatedAt: String? = null): AlarmDto = AlarmDto(
        id = a.id,
        timeOfDay = a.timeOfDay,
        repeatDays = a.repeatDays,
        label = a.label,
        enabled = a.enabled,
        missions = a.missions.map(::toDtoMission),
        location = a.location?.let { LocationDto(it.lat, it.lng, it.radiusM, it.enabled) },
        snooze = SnoozeDto(a.snooze.enabled, a.snooze.intervalMin, a.snooze.maxCount),
        maxDurationMin = a.maxDurationMin,
        updatedAt = expectedUpdatedAt ?: a.updatedAt,
    )

    private fun toDomainMission(m: MissionDto): Mission {
        val type = if (m.type.equals("photo", ignoreCase = true)) MissionType.PHOTO else MissionType.MATH
        val math: MathConfig?
        val photo: PhotoConfig?
        if (type == MissionType.MATH) {
            math = MathConfig(
                count = prim(m.config, "count")?.intOrNull ?: 3,
                difficulty = parseDifficulty(prim(m.config, "difficulty")?.contentOrNull),
            )
            photo = null
        } else {
            photo = PhotoConfig(
                baselineRef = prim(m.config, "baselineRef")?.contentOrNull,
                threshold = prim(m.config, "threshold")?.doubleOrNull ?: 0.8,
                maxFailToFallback = prim(m.config, "maxFailToFallback")?.intOrNull ?: 5,
            )
            math = null
        }
        return Mission(
            type = type,
            math = math,
            photo = photo,
            fallback = m.fallback?.let(::toDomainMission),
        )
    }

    private fun toDtoMission(m: Mission): MissionDto {
        val config: JsonObject = if (m.type == MissionType.MATH) {
            val mc = m.math ?: MathConfig()
            buildJsonObject {
                put("count", mc.count)
                put("difficulty", difficultyWire(mc.difficulty))
            }
        } else {
            val pc = m.photo ?: PhotoConfig()
            buildJsonObject {
                pc.baselineRef?.let { put("baselineRef", it) } // null이면 키 생략(C# WhenWritingNull과 동일)
                put("threshold", pc.threshold)
                put("maxFailToFallback", pc.maxFailToFallback)
            }
        }
        return MissionDto(
            type = if (m.type == MissionType.PHOTO) "photo" else "math",
            config = config,
            fallback = m.fallback?.let(::toDtoMission),
        )
    }

    private fun prim(o: JsonObject, key: String): JsonPrimitive? = o[key] as? JsonPrimitive

    private fun parseDifficulty(s: String?): Difficulty = when (s?.lowercase()) {
        "easy" -> Difficulty.EASY
        "hard" -> Difficulty.HARD
        else -> Difficulty.NORMAL
    }

    private fun difficultyWire(d: Difficulty): String = when (d) {
        Difficulty.EASY -> "easy"
        Difficulty.HARD -> "hard"
        else -> "normal"
    }
}
