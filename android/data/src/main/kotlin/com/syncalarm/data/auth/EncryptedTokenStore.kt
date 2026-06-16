package com.syncalarm.data.auth

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.syncalarm.core.contract.SyncJson
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

/**
 * 세션을 EncryptedSharedPreferences(AndroidX Security, Keystore 기반)로 암호화 저장한다.
 * Windows의 DPAPI(ProtectedData) 대응. 평문 토큰을 디스크에 두지 않는다.
 */
class EncryptedTokenStore(context: Context) : TokenStore {

    private val prefs by lazy {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    override fun load(): StoredSession? {
        val json = prefs.getString(KEY_SESSION, null) ?: return null
        // 손상/스키마 변경 시 null → 재로그인 유도
        return runCatching { SyncJson.decodeFromString<StoredSession>(json) }.getOrNull()
    }

    override fun save(session: StoredSession) {
        prefs.edit().putString(KEY_SESSION, SyncJson.encodeToString(session)).apply()
    }

    override fun clear() {
        prefs.edit().remove(KEY_SESSION).apply()
    }

    private companion object {
        const val PREFS_NAME = "syncalarm_session"
        const val KEY_SESSION = "session_json"
    }
}
