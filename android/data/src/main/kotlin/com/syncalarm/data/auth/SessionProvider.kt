package com.syncalarm.data.auth

/**
 * 현재 세션을 메모리에 보유하고 TokenStore로 영속한다. 여러 스레드(UI·WS·HTTP)가 읽으므로 동기화한다.
 * Windows SessionProvider 미러.
 */
class SessionProvider(private val store: TokenStore) : AuthTokenProvider {
    private val lock = Any()
    private var current: StoredSession? = store.load() // 재기동 시 복원

    override val token: String?
        get() = synchronized(lock) { current?.token }

    val session: StoredSession?
        get() = synchronized(lock) { current }

    val isAuthenticated: Boolean
        get() = synchronized(lock) { current != null }

    fun set(session: StoredSession) = synchronized(lock) {
        current = session
        store.save(session)
    }

    fun clear() = synchronized(lock) {
        current = null
        store.clear()
    }
}
