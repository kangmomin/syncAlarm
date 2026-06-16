package com.syncalarm.app.fcm

import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** FCM 등록 토큰 조회. Firebase 미설정(google-services.json 없음) 시 null을 반환해 로그인은 계속된다. */
object FcmTokens {
    suspend fun current(): String? = suspendCancellableCoroutine { cont ->
        try {
            FirebaseMessaging.getInstance().token
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resume(null) }
        } catch (_: Throwable) {
            cont.resume(null)
        }
    }
}
