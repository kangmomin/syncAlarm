package com.syncalarm.core.contract

import com.syncalarm.core.model.Alarm
import com.syncalarm.core.model.Difficulty
import com.syncalarm.core.model.MathConfig
import com.syncalarm.core.model.Mission
import com.syncalarm.core.model.MissionType
import com.syncalarm.core.model.PhotoConfig
import com.syncalarm.core.model.SnoozeConfig
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 미션 JSON 스키마(클라 소유)의 직렬화/역직렬화가 Windows AlarmMapper와 호환되는지 고정한다. */
class AlarmMapperTest {

    @Test
    fun `round-trip preserves all fields including nested fallback`() {
        val alarm = Alarm(
            id = "alarm-1",
            timeOfDay = "07:00",
            repeatDays = listOf(1, 2, 3),
            label = "기상",
            enabled = true,
            missions = listOf(
                Mission(type = MissionType.MATH, math = MathConfig(count = 4, difficulty = Difficulty.HARD)),
                Mission(
                    type = MissionType.PHOTO,
                    photo = PhotoConfig(baselineRef = "b123", threshold = 0.85, maxFailToFallback = 3),
                    fallback = Mission(type = MissionType.MATH, math = MathConfig(count = 2, difficulty = Difficulty.EASY)),
                ),
            ),
            snooze = SnoozeConfig(enabled = true, intervalMin = 5, maxCount = 3),
            maxDurationMin = 15,
            updatedAt = "2026-06-16T07:00:00.123456789Z",
        )
        val json = SyncJson.encodeToString(AlarmMapper.toDto(alarm))
        val back = AlarmMapper.toDomain(SyncJson.decodeFromString<AlarmDto>(json))
        assertEquals(alarm, back)
    }

    @Test
    fun `parses windows-style mission json`() {
        val json = """
            {"id":"a","timeOfDay":"07:00","repeatDays":[1,2,3,4,5],"label":"","enabled":true,
             "missions":[{"type":"math","config":{"count":3,"difficulty":"normal"},"fallback":null}],
             "maxDurationMin":15,"snooze":{"enabled":false,"intervalMin":5,"maxCount":3},
             "updatedAt":"2026-06-16T07:00:00Z"}
        """.trimIndent()
        val alarm = AlarmMapper.toDomain(SyncJson.decodeFromString<AlarmDto>(json))
        assertEquals(1, alarm.missions.size)
        assertEquals(MissionType.MATH, alarm.missions[0].type)
        assertEquals(3, alarm.missions[0].math!!.count)
        assertEquals(Difficulty.NORMAL, alarm.missions[0].math!!.difficulty)
        assertFalse(alarm.snooze.enabled)
    }

    @Test
    fun `math config falls back to defaults when fields missing`() {
        val json =
            """{"id":"a","timeOfDay":"07:00","repeatDays":[],"missions":[{"type":"math","config":{}}],"updatedAt":"x"}"""
        val alarm = AlarmMapper.toDomain(SyncJson.decodeFromString<AlarmDto>(json))
        assertEquals(3, alarm.missions[0].math!!.count)
        assertEquals(Difficulty.NORMAL, alarm.missions[0].math!!.difficulty)
    }

    @Test
    fun `photo config omits null baselineRef in wire json`() {
        val alarm = Alarm(
            id = "a",
            timeOfDay = "07:00",
            missions = listOf(Mission(type = MissionType.PHOTO, photo = PhotoConfig(baselineRef = null))),
            updatedAt = "x",
        )
        val json = SyncJson.encodeToString(AlarmMapper.toDto(alarm))
        assertFalse("baselineRef must be omitted when null", json.contains("baselineRef"))
    }
}
