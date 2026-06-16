package com.syncalarm.data.auth

import android.content.Context
import com.syncalarm.data.rest.SyncApiClient

/**
 * 로그인 오케스트레이션: Google id_token 획득 → 백엔드 교환 → 세션 저장.
 * device는 (user,type) UNIQUE라 로그인마다 device.id가 갱신되므로 매번 저장한다.
 */
class LoginManager(
    private val google: GoogleAuthClient,
    private val api: SyncApiClient,
    private val session: SessionProvider,
    private val nowEpochSec: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    suspend fun login(
        activityContext: Context,
        deviceName: String,
        fcmToken: String? = null,
    ): StoredSession {
        val idToken = google.getIdToken(activityContext)
        val resp = api.loginGoogle(idToken, deviceName, fcmToken)
        val stored = StoredSession(
            token = resp.token,
            expiresAtEpochSec = nowEpochSec() + resp.expiresInSec,
            userId = resp.user.id,
            email = resp.user.email,
            deviceId = resp.device.id,
            deviceType = resp.device.type,
        )
        session.set(stored)
        return stored
    }

    fun logout() = session.clear()
}
