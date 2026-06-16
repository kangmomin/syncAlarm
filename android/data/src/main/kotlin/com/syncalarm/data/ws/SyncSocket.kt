package com.syncalarm.data.ws

import com.syncalarm.core.contract.SyncJson
import com.syncalarm.core.model.Alarm
import com.syncalarm.data.auth.AuthTokenProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/**
 * 백엔드 WebSocket 클라이언트(OkHttp). 자동 재연결(지수 백오프)·앱레벨 주기 ping(30s)·재연결 시 resync.
 * dismiss/snooze/alarm.updated 수신을 콜백으로 노출. Windows SyncSocket.cs 미러.
 * 서버 idle 90s → 30s ping으로 회피(+OkHttp pingInterval 20s 전송 keepalive).
 */
class SyncSocket(
    baseUrl: String,
    private val tokens: AuthTokenProvider,
) {
    private val wsUrl: String = baseUrl.trimEnd('/')
        .replaceFirst("https://", "wss://")
        .replaceFirst("http://", "ws://") + "/v1/ws"

    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var running = false
    private var pingJob: Job? = null
    private var loopJob: Job? = null

    // WS 수신 스레드와 설정 스레드 간 가시성 보장.
    @Volatile var onDismiss: ((DismissMessage) -> Unit)? = null
    @Volatile var onSnooze: ((SnoozeMessage) -> Unit)? = null
    @Volatile var onAlarmUpdated: ((Alarm) -> Unit)? = null
    @Volatile var onConnectionChanged: ((Boolean) -> Unit)? = null

    fun start() {
        if (running) return
        running = true
        loopJob = scope.launch { connectLoop() }
    }

    fun stop() {
        running = false
        pingJob?.cancel()
        webSocket?.close(NORMAL_CLOSURE, null)
        webSocket = null
        loopJob?.cancel()
    }

    /** @return 큐잉 성공 여부(미연결이면 false → 호출측 REST 폴백). */
    fun sendDismiss(alarmId: String, firedAt: String): Boolean = send(
        buildJsonObject {
            put("type", "dismiss")
            putJsonObject("payload") {
                put("alarmId", alarmId)
                put("firedAt", firedAt)
            }
        },
    )

    fun sendSnooze(alarmId: String, firedAt: String, snoozeUntil: String, snoozeCount: Int): Boolean = send(
        buildJsonObject {
            put("type", "snooze")
            putJsonObject("payload") {
                put("alarmId", alarmId)
                put("firedAt", firedAt)
                put("snoozeUntil", snoozeUntil)
                put("snoozeCount", snoozeCount)
            }
        },
    )

    private fun send(obj: JsonObject): Boolean = webSocket?.send(obj.toString()) ?: false

    private suspend fun connectLoop() {
        var backoffMs = 1000L
        while (running) {
            val closed = CompletableDeferred<Unit>()
            val token = tokens.token
            val request = Request.Builder().url(wsUrl)
                .apply { if (!token.isNullOrEmpty()) header("Authorization", "Bearer $token") }
                .build()

            val listener = object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    webSocket = ws
                    onConnectionChanged?.invoke(true)
                    ws.send("""{"type":"resync"}""") // 끊겨 있던 동안의 누락 이벤트 복구
                    pingJob?.cancel()
                    pingJob = scope.launch {
                        while (isActive) {
                            delay(30_000)
                            webSocket?.send("""{"type":"ping"}""")
                        }
                    }
                }

                override fun onMessage(ws: WebSocket, text: String) = dispatch(text)

                override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                    ws.close(NORMAL_CLOSURE, null)
                }

                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    if (!closed.isCompleted) closed.complete(Unit)
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    onConnectionChanged?.invoke(false)
                    if (!closed.isCompleted) closed.complete(Unit)
                }
            }

            webSocket = client.newWebSocket(request, listener)
            closed.await()
            pingJob?.cancel()
            webSocket = null
            if (!running) break

            delay(backoffMs)
            backoffMs = minOf(30_000L, backoffMs * 2)
        }
    }

    private fun dispatch(text: String) {
        val env = runCatching { SyncJson.decodeFromString<WsEnvelope>(text) }.getOrNull() ?: return
        when (env.type) {
            "dismiss" -> WsMessageParser.asDismiss(env.payload)?.let { onDismiss?.invoke(it) }
            "snooze" -> WsMessageParser.asSnooze(env.payload)?.let { onSnooze?.invoke(it) }
            "alarm.updated" -> WsMessageParser.asAlarmUpdated(env.payload)?.let { onAlarmUpdated?.invoke(it) }
            // hello / pong / error 무시
        }
    }

    private companion object {
        const val NORMAL_CLOSURE = 1000
    }
}
