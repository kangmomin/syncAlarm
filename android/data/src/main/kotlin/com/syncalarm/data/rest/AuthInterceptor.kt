package com.syncalarm.data.rest

import com.syncalarm.data.auth.AuthTokenProvider
import okhttp3.Interceptor
import okhttp3.Response

/** 매 요청에 Bearer 토큰을 부착한다(있을 때만). 로그인 요청은 토큰이 없으므로 자연히 미부착. */
class AuthInterceptor(private val tokens: AuthTokenProvider) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokens.token
        val request = if (!token.isNullOrEmpty()) {
            chain.request().newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            chain.request()
        }
        return chain.proceed(request)
    }
}
