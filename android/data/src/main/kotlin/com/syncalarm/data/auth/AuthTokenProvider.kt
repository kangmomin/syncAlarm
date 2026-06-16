package com.syncalarm.data.auth

/** 현재 JWT를 제공한다. WS/HTTP가 매 요청에 Bearer로 사용. Windows IAuthTokenProvider 미러. */
interface AuthTokenProvider {
    val token: String?
}
