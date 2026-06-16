package com.syncalarm.data.sync

import com.syncalarm.core.model.Alarm
import com.syncalarm.core.storage.AlarmStore
import com.syncalarm.data.auth.AuthTokenProvider
import com.syncalarm.data.rest.SyncApiFactory
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 동기화의 전체/델타/LWW/커서 로직을 MockWebServer + 메모리 store로 검증한다. */
class SyncEngineTest {

    private class FakeAlarmStore : AlarmStore {
        val alarms = mutableMapOf<String, Alarm>()
        var cursor: String? = null
        private val dismissed = mutableSetOf<Pair<String, String>>()
        override fun upsert(alarm: Alarm) { alarms[alarm.id] = alarm }
        override fun delete(id: String) { alarms.remove(id) }
        override fun getActive() = alarms.values.filter { !it.isDeleted }
        override fun get(id: String) = alarms[id]
        override fun getSyncCursor() = cursor
        override fun setSyncCursor(updatedAt: String) { cursor = updatedAt }
        override fun markDismissed(alarmId: String, firedAt: String, byDeviceId: String?) { dismissed += alarmId to firedAt }
        override fun isDismissed(alarmId: String, firedAt: String) = (alarmId to firedAt) in dismissed
    }

    private lateinit var server: MockWebServer
    private lateinit var store: FakeAlarmStore
    private lateinit var engine: SyncEngine

    private val tokens = object : AuthTokenProvider { override val token = "t" }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        store = FakeAlarmStore()
        engine = SyncEngine(SyncApiFactory.create(server.url("/").toString(), tokens), store)
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun `full sync stores alarms and sets cursor to max updatedAt`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"alarms":[
                  {"id":"a1","timeOfDay":"07:00","repeatDays":[1],"enabled":true,"missions":[],"maxDurationMin":15,"updatedAt":"2026-06-16T07:00:00Z"},
                  {"id":"a2","timeOfDay":"08:00","repeatDays":[],"enabled":true,"missions":[],"maxDurationMin":15,"updatedAt":"2026-06-16T09:00:00Z"}
                ]}"""
            )
        )
        engine.sync()
        assertEquals(2, store.alarms.size)
        assertEquals("2026-06-16T09:00:00Z", store.cursor)
        assertEquals("/v1/alarms", server.takeRequest().path) // 최초엔 since 없음
    }

    @Test
    fun `delta sync sends since cursor`() = runTest {
        store.cursor = "2026-06-16T07:00:00Z"
        server.enqueue(MockResponse().setBody("""{"alarms":[]}"""))
        engine.sync()
        val path = server.takeRequest().path!!
        assertTrue("expected since query, got $path", path.startsWith("/v1/alarms?since="))
    }

    @Test
    fun `LWW keeps newer local over older server but advances cursor`() = runTest {
        store.alarms["a1"] = Alarm(id = "a1", timeOfDay = "09:00", updatedAt = "2026-06-16T10:00:00Z")
        server.enqueue(
            MockResponse().setBody(
                """{"alarms":[
                  {"id":"a1","timeOfDay":"07:00","repeatDays":[],"enabled":true,"missions":[],"maxDurationMin":15,"updatedAt":"2026-06-16T08:00:00Z"}
                ]}"""
            )
        )
        engine.sync()
        assertEquals("09:00", store.alarms["a1"]!!.timeOfDay) // 로컬이 더 최신 → 유지
        assertEquals("2026-06-16T08:00:00Z", store.cursor)    // 커서는 본 서버 updatedAt 최댓값으로 전진
    }
}
