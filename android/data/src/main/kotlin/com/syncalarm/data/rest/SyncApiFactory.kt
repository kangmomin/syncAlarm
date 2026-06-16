package com.syncalarm.data.rest

import com.syncalarm.core.contract.SyncJson
import com.syncalarm.data.auth.AuthTokenProvider
import kotlinx.serialization.ExperimentalSerializationApi
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/** Retrofit + OkHttp(Bearer 인터셉터 + kotlinx 컨버터)로 SyncApiClient를 만든다. */
object SyncApiFactory {

    @OptIn(ExperimentalSerializationApi::class)
    fun create(baseUrl: String, tokens: AuthTokenProvider): SyncApiClient {
        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(tokens))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(baseUrl) // 반드시 '/'로 끝나야 함
            .client(client)
            .addConverterFactory(SyncJson.asConverterFactory("application/json".toMediaType()))
            .build()

        return SyncApiClient(retrofit.create(SyncApi::class.java))
    }
}
