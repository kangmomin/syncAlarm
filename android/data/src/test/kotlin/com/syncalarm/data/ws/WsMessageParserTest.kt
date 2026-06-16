package com.syncalarm.data.ws

import com.syncalarm.core.contract.SyncJson
import com.syncalarm.core.model.MissionType
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** WS Envelope 해석을 검증한다(Windows WsMessageParserTests 대응). */
class WsMessageParserTest {

    private fun envelope(json: String): WsEnvelope = SyncJson.decodeFromString(json)

    @Test
    fun `parses dismiss`() {
        val env = envelope("""{"type":"dismiss","payload":{"alarmId":"a1","firedAt":"2026-06-16T07:00:00Z","byDeviceId":"dev2"}}""")
        val d = WsMessageParser.asDismiss(env.payload)
        assertNotNull(d)
        assertEquals("a1", d!!.alarmId)
        assertEquals("2026-06-16T07:00:00Z", d.firedAt)
        assertEquals("dev2", d.byDeviceId)
    }

    @Test
    fun `parses snooze with defaults`() {
        val env = envelope("""{"type":"snooze","payload":{"alarmId":"a1","firedAt":"f","byDeviceId":"d","snoozeUntil":"2026-06-16T07:05:00Z","snoozeCount":2}}""")
        val s = WsMessageParser.asSnooze(env.payload)!!
        assertEquals(2, s.snoozeCount)
        assertEquals("2026-06-16T07:05:00Z", s.snoozeUntil)
    }

    @Test
    fun `parses alarm updated into domain`() {
        val env = envelope(
            """{"type":"alarm.updated","payload":{"alarm":{"id":"a1","timeOfDay":"07:00","repeatDays":[1],"enabled":true,"missions":[{"type":"math","config":{"count":2,"difficulty":"easy"}}],"maxDurationMin":15,"updatedAt":"2026-06-16T07:00:00Z"}}}""",
        )
        val alarm = WsMessageParser.asAlarmUpdated(env.payload)!!
        assertEquals("a1", alarm.id)
        assertEquals(1, alarm.missions.size)
        assertEquals(MissionType.MATH, alarm.missions[0].type)
        assertEquals(2, alarm.missions[0].math!!.count)
    }

    @Test
    fun `null payload yields null`() {
        assertNull(WsMessageParser.asDismiss(null))
        assertNull(WsMessageParser.asAlarmUpdated(envelope("""{"type":"pong"}""").payload))
    }
}
