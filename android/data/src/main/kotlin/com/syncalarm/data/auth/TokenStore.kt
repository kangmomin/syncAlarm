package com.syncalarm.data.auth

/** 세션 영속 저장소. 구현은 EncryptedSharedPreferences. Windows ITokenStore 미러. */
interface TokenStore {
    fun load(): StoredSession?
    fun save(session: StoredSession)
    fun clear()
}
