package com.syncalarm.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 세션 보유/영속/복원/만료 로직(Android 비의존)을 검증한다. */
class SessionProviderTest {

    private class FakeStore(var saved: StoredSession? = null) : TokenStore {
        override fun load(): StoredSession? = saved
        override fun save(session: StoredSession) { saved = session }
        override fun clear() { saved = null }
    }

    private fun session(token: String = "t", expiresAt: Long = 9999) = StoredSession(
        token = token, expiresAtEpochSec = expiresAt,
        userId = "u", email = "e", deviceId = "d", deviceType = "android",
    )

    @Test
    fun `restores from store on construction`() {
        val store = FakeStore(saved = session(token = "restored"))
        val sp = SessionProvider(store)
        assertTrue(sp.isAuthenticated)
        assertEquals("restored", sp.token)
    }

    @Test
    fun `set persists and exposes token`() {
        val store = FakeStore()
        val sp = SessionProvider(store)
        assertFalse(sp.isAuthenticated)
        sp.set(session(token = "new"))
        assertEquals("new", sp.token)
        assertEquals("new", store.saved?.token)
    }

    @Test
    fun `clear wipes memory and store`() {
        val store = FakeStore(saved = session())
        val sp = SessionProvider(store)
        sp.clear()
        assertNull(sp.token)
        assertNull(store.saved)
        assertFalse(sp.isAuthenticated)
    }

    @Test
    fun `isExpired compares absolute expiry`() {
        val s = session(expiresAt = 1000)
        assertFalse(s.isExpired(999))
        assertTrue(s.isExpired(1000))
        assertTrue(s.isExpired(1001))
    }
}
