package com.syncalarm.core.sync

import com.syncalarm.core.model.Alarm
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Last-Write-Wins 머지. updatedAt(RFC3339Nano) 원문을 파싱해 최신을 채택한다.
 * Windows LwwMerger.cs 포팅 — 파싱 불가는 가장 오래된 것으로 취급, 동률은 서버 우선.
 */
object LwwMerger {
    /** a가 b보다 최신이면 >0, 동률 0, 더 오래되면 <0. */
    fun compareUpdatedAt(a: String?, b: String?): Int {
        val pa = tryParse(a)
        val pb = tryParse(b)
        if (pa == null && pb == null) return 0
        if (pa == null) return -1
        if (pb == null) return 1
        return pa.compareTo(pb)
    }

    /** 동률 포함 서버본 우선 채택(서버가 권위). */
    fun pickLatest(local: Alarm, server: Alarm): Alarm =
        if (compareUpdatedAt(server.updatedAt, local.updatedAt) >= 0) server else local

    private fun tryParse(s: String?): Instant? {
        if (s.isNullOrEmpty()) return null
        return runCatching { OffsetDateTime.parse(s).toInstant() }
            .recoverCatching { Instant.parse(s) }
            .getOrNull()
    }
}
