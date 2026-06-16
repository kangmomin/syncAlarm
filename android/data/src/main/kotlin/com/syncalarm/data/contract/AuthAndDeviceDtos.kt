package com.syncalarm.data.contract

import com.syncalarm.core.contract.AlarmDto
import kotlinx.serialization.Serializable

/** POST /v1/auth/google 요청. Android는 deviceType="android". Windows GoogleLoginRequest 미러. */
@Serializable
data class GoogleLoginRequest(
    val idToken: String,
    val deviceType: String = "android",
    val deviceName: String,
    val fcmToken: String? = null,
)

@Serializable
data class LoginResponse(
    val token: String = "",
    val expiresInSec: Int = 0,
    val user: UserDto = UserDto(),
    val device: DeviceDto = DeviceDto(),
)

@Serializable
data class UserDto(
    val id: String = "",
    val email: String = "",
)

@Serializable
data class DeviceDto(
    val id: String = "",
    val type: String = "",
    val name: String = "",
    val online: Boolean = false,
    val lastSeenAt: String = "",
)

/** GET /v1/devices 응답 래퍼. */
@Serializable
data class DevicesEnvelope(val devices: List<DeviceDto> = emptyList())

/** GET /v1/alarms 응답 래퍼. */
@Serializable
data class AlarmsEnvelope(val alarms: List<AlarmDto> = emptyList())

/** POST /v1/alarms/{id}/dismiss 본문. */
@Serializable
data class DismissBody(val firedAt: String)

/** PATCH /v1/devices/{id} 본문(FCM 토큰 갱신 등). null 필드는 생략(explicitNulls=false). */
@Serializable
data class UpdateDeviceBody(val name: String? = null, val fcmToken: String? = null)
