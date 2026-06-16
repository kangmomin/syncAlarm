package com.syncalarm.core.contract

import kotlinx.serialization.json.Json

/**
 * 서버와 동일한 직렬화 규약:
 * - 프로퍼티명 = camelCase(Kotlin 관례와 일치)
 * - null 생략(explicitNulls=false ↔ C# WhenWritingNull)
 * - 기본값 포함(encodeDefaults=true ↔ C# System.Text.Json 기본 동작: 기본값도 기록)
 * - 알 수 없는 키 무시(서버가 필드를 추가해도 안전)
 */
val SyncJson: Json = Json {
    encodeDefaults = true
    explicitNulls = false
    ignoreUnknownKeys = true
}
