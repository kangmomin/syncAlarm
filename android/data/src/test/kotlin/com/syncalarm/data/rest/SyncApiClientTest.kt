package com.syncalarm.data.rest

import com.syncalarm.core.model.Alarm
import com.syncalarm.data.auth.AuthTokenProvider
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** REST 클라이언트의 직렬화·Bearer 부착·409(LWW) 처리를 MockWebServer로 검증한다. */
class SyncApiClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: SyncApiClient

    private val tokens = object : AuthTokenProvider {
        override val token: String = "jwt-123"
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = SyncApiFactory.create(server.url("/").toString(), tokens)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `getAlarms parses envelope and attaches bearer`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"alarms":[{"id":"a1","timeOfDay":"07:00","repeatDays":[1],"enabled":true,"missions":[],"maxDurationMin":15,"updatedAt":"2026-06-16T07:00:00Z"}]}"""
            )
        )
        val alarms = client.getAlarms()
        assertEquals(1, alarms.size)
        assertEquals("a1", alarms[0].id)

        val req = server.takeRequest()
        assertEquals("Bearer jwt-123", req.getHeader("Authorization"))
        assertEquals("/v1/alarms", req.path)
    }

    @Test
    fun `update 409 returns server body as conflict`() = runTest {
        val serverBody =
            """{"id":"a1","timeOfDay":"09:00","repeatDays":[],"enabled":true,"missions":[],"maxDurationMin":15,"updatedAt":"2026-06-16T08:00:00Z"}"""
        server.enqueue(MockResponse().setResponseCode(409).setBody(serverBody))

        val local = Alarm(id = "a1", timeOfDay = "07:00", updatedAt = "2026-06-16T07:00:00Z")
        val result = client.updateAlarm(local, expectedUpdatedAt = "2026-06-16T07:00:00Z")

        assertEquals(UpdateOutcome.CONFLICT, result.outcome)
        assertEquals("09:00", result.alarm.timeOfDay)
        assertEquals("2026-06-16T08:00:00Z", result.alarm.updatedAt)
    }

    @Test
    fun `dismiss posts firedAt body`() = runTest {
        server.enqueue(MockResponse().setResponseCode(204))
        client.dismiss("a1", "2026-06-16T07:00:00Z")

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/v1/alarms/a1/dismiss", req.path)
        assertTrue(req.body.readUtf8().contains("2026-06-16T07:00:00Z"))
    }

    @Test
    fun `login sends idToken and deviceType android`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"token":"t","expiresInSec":3600,"user":{"id":"u","email":"e"},"device":{"id":"d","type":"android","name":"n","online":false,"lastSeenAt":""}}"""
            )
        )
        val resp = client.loginGoogle("idtok", "Galaxy")
        assertEquals("t", resp.token)
        assertEquals("android", resp.device.type)

        val sent = server.takeRequest().body.readUtf8()
        assertTrue(sent.contains("\"idToken\":\"idtok\""))
        assertTrue(sent.contains("\"deviceType\":\"android\""))
    }
}
