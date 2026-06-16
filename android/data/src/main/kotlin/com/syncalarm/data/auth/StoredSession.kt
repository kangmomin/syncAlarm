package com.syncalarm.data.auth

import kotlinx.serialization.Serializable

/**
 * 영속되는 로그인 세션. JWT는 refresh 엔드포인트가 없으므로 만료 시 재-OAuth가 필요하다.
 * expiresAtEpochSec는 저장 시점 now + expiresInSec(서버)로 계산한 절대 만료 시각.
 * Windows StoredSession 미러.
 */
@Serializable
data class StoredSession(
    val token: String,
    val expiresAtEpochSec: Long,
    val userId: String,
    val email: String,
    val deviceId: String,
    val deviceType: String,
) {
    fun isExpired(nowEpochSec: Long): Boolean = nowEpochSec >= expiresAtEpochSec
}
