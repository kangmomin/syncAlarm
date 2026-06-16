package com.syncalarm.data.rest

import com.syncalarm.core.contract.AlarmDto
import com.syncalarm.core.contract.AlarmMapper
import com.syncalarm.core.contract.SyncJson
import com.syncalarm.core.model.Alarm
import com.syncalarm.data.contract.DeviceDto
import com.syncalarm.data.contract.DismissBody
import com.syncalarm.data.contract.GoogleLoginRequest
import com.syncalarm.data.contract.LoginResponse
import kotlinx.serialization.decodeFromString

enum class UpdateOutcome { UPDATED, CONFLICT }

/** UpdateAlarm 결과. CONFLICT면 alarm은 서버 최신본(LWW 채택 대상). Windows UpdateResult 미러. */
data class UpdateResult(val outcome: UpdateOutcome, val alarm: Alarm)

/**
 * 도메인 친화 REST 클라이언트. DTO↔도메인 변환과 LWW 409 처리를 담당한다.
 * Windows SyncAlarm.ApiClient/Rest/SyncApiClient.cs 미러.
 */
class SyncApiClient(private val api: SyncApi) {

    suspend fun loginGoogle(idToken: String, deviceName: String, fcmToken: String? = null): LoginResponse =
        api.loginGoogle(GoogleLoginRequest(idToken = idToken, deviceName = deviceName, fcmToken = fcmToken))

    suspend fun getAlarms(since: String? = null): List<Alarm> =
        api.getAlarms(since).alarms.map(AlarmMapper::toDomain)

    suspend fun createAlarm(alarm: Alarm): Alarm =
        AlarmMapper.toDomain(api.createAlarm(AlarmMapper.toDto(alarm)))

    suspend fun updateAlarm(alarm: Alarm, expectedUpdatedAt: String): UpdateResult {
        val resp = api.updateAlarm(alarm.id, AlarmMapper.toDto(alarm, expectedUpdatedAt))
        if (resp.code() == 409) {
            // LWW 충돌: 서버 최신본을 errorBody로 돌려받아 채택한다.
            val raw = resp.errorBody()?.string() ?: error("409 without server body")
            val server = SyncJson.decodeFromString<AlarmDto>(raw)
            return UpdateResult(UpdateOutcome.CONFLICT, AlarmMapper.toDomain(server))
        }
        val body = resp.body()
        if (!resp.isSuccessful || body == null) error("update failed: HTTP ${resp.code()}")
        return UpdateResult(UpdateOutcome.UPDATED, AlarmMapper.toDomain(body))
    }

    suspend fun deleteAlarm(id: String) {
        val resp = api.deleteAlarm(id)
        if (!resp.isSuccessful) error("delete failed: HTTP ${resp.code()}")
    }

    suspend fun dismiss(alarmId: String, firedAt: String) {
        val resp = api.dismiss(alarmId, DismissBody(firedAt))
        if (!resp.isSuccessful) error("dismiss failed: HTTP ${resp.code()}")
    }

    suspend fun getDevices(): List<DeviceDto> = api.getDevices().devices

    suspend fun updateDeviceFcmToken(deviceId: String, fcmToken: String) {
        val resp = api.updateDevice(deviceId, com.syncalarm.data.contract.UpdateDeviceBody(fcmToken = fcmToken))
        if (!resp.isSuccessful) error("update device failed: HTTP ${resp.code()}")
    }
}
