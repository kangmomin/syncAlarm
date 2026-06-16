package com.syncalarm.app

/** 빌드 구성값. 서버 주소·OAuth 웹 클라이언트 ID는 BuildConfig(gradle 주입)에서 읽는다. */
object AppConfig {
    val serverBaseUrl: String get() = BuildConfig.SERVER_BASE_URL
    val googleServerClientId: String get() = BuildConfig.GOOGLE_SERVER_CLIENT_ID
}
