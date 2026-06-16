package com.syncalarm.data.rest

import com.syncalarm.core.contract.AlarmDto
import com.syncalarm.data.contract.AlarmsEnvelope
import com.syncalarm.data.contract.DevicesEnvelope
import com.syncalarm.data.contract.DismissBody
import com.syncalarm.data.contract.GoogleLoginRequest
import com.syncalarm.data.contract.LoginResponse
import com.syncalarm.data.contract.UpdateDeviceBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * 백엔드 REST 계약(Retrofit). 인증은 OkHttp AuthInterceptor가 Bearer 헤더로 부착한다.
 * update/delete/dismiss는 상태코드(409/204)를 직접 봐야 하므로 Response로 받는다.
 */
interface SyncApi {
    @POST("v1/auth/google")
    suspend fun loginGoogle(@Body body: GoogleLoginRequest): LoginResponse

    @GET("v1/alarms")
    suspend fun getAlarms(@Query("since") since: String?): AlarmsEnvelope

    @POST("v1/alarms")
    suspend fun createAlarm(@Body body: AlarmDto): AlarmDto

    @PUT("v1/alarms/{id}")
    suspend fun updateAlarm(@Path("id") id: String, @Body body: AlarmDto): Response<AlarmDto>

    @DELETE("v1/alarms/{id}")
    suspend fun deleteAlarm(@Path("id") id: String): Response<Unit>

    @POST("v1/alarms/{id}/dismiss")
    suspend fun dismiss(@Path("id") id: String, @Body body: DismissBody): Response<Unit>

    @GET("v1/devices")
    suspend fun getDevices(): DevicesEnvelope

    @PATCH("v1/devices/{id}")
    suspend fun updateDevice(@Path("id") id: String, @Body body: UpdateDeviceBody): Response<Unit>
}
