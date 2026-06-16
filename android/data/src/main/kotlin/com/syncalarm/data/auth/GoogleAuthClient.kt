package com.syncalarm.data.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/**
 * Credential Manager(Sign in with Google)로 Google ID 토큰을 얻는다. Windows의 GoogleLoopbackAuth 대응.
 *
 * @param serverClientId 백엔드가 검증할 audience = Google Cloud OAuth "웹" 클라이언트 ID.
 *        서버 GOOGLE_CLIENT_IDS에 등록되어야 한다.
 */
class GoogleAuthClient(
    private val context: Context,
    private val serverClientId: String,
) {
    /**
     * @param activityContext UI 표시를 위해 Activity 컨텍스트를 넘긴다.
     * @return Google id_token (JWT). 백엔드 /v1/auth/google로 전달.
     */
    suspend fun getIdToken(activityContext: Context = context): String {
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(serverClientId)
            .setFilterByAuthorizedAccounts(false) // 신규/미인증 계정도 선택 허용
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        val credentialManager = CredentialManager.create(context.applicationContext)
        val response = credentialManager.getCredential(activityContext, request)

        val credential = response.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return GoogleIdTokenCredential.createFrom(credential.data).idToken
        }
        error("Unexpected credential type: ${credential.type}")
    }
}
