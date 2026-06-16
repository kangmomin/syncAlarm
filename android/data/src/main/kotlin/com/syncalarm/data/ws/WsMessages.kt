package com.syncalarm.data.ws

import com.syncalarm.core.contract.AlarmDto
import com.syncalarm.core.contract.AlarmMapper
import com.syncalarm.core.contract.SyncJson
import com.syncalarm.core.model.Alarm
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** 서버→클라 WS Envelope. payload는 타입별 구조라 opaque JsonObject로 받는다. */
@Serializable
data class WsEnvelope(
    val type: String = "",
    val payload: JsonObject? = null,
)

data class DismissMessage(val alarmId: String, val firedAt: String, val byDeviceId: String)

data class SnoozeMessage(
    val alarmId: String,
    val firedAt: String,
    val byDeviceId: String,
    val snoozeUntil: String?,
    val snoozeCount: Int,
)

/** WS Envelope payload를 도메인 메시지로 해석한다(테스트 대상). Windows WsMessageParser 미러. */
object WsMessageParser {

    fun asDismiss(payload: JsonObject?): DismissMessage? {
        val p = payload ?: return null
        val alarmId = str(p, "alarmId")
        val firedAt = str(p, "firedAt")
        // 손상/변조된 페이로드(빈 키)는 거부 — 빈 (alarmId,firedAt)이 활성 회차와 오매칭/쓰레기 기록되는 것 방지.
        if (alarmId.isEmpty() || firedAt.isEmpty()) return null
        return DismissMessage(alarmId, firedAt, str(p, "byDeviceId"))
    }

    fun asSnooze(payload: JsonObject?): SnoozeMessage? {
        val p = payload ?: return null
        val alarmId = str(p, "alarmId")
        val firedAt = str(p, "firedAt")
        if (alarmId.isEmpty() || firedAt.isEmpty()) return null
        return SnoozeMessage(
            alarmId = alarmId,
            firedAt = firedAt,
            byDeviceId = str(p, "byDeviceId"),
            snoozeUntil = (p["snoozeUntil"] as? JsonPrimitive)?.contentOrNull,
            snoozeCount = (p["snoozeCount"] as? JsonPrimitive)?.intOrNull ?: 0,
        )
    }

    fun asAlarmUpdated(payload: JsonObject?): Alarm? {
        val alarmEl = payload?.get("alarm") ?: return null
        val dto = runCatching { SyncJson.decodeFromJsonElement<AlarmDto>(alarmEl) }.getOrNull() ?: return null
        return AlarmMapper.toDomain(dto)
    }

    private fun str(o: JsonObject, key: String): String = (o[key] as? JsonPrimitive)?.contentOrNull ?: ""
}
