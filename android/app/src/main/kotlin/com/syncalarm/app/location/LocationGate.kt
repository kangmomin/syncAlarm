package com.syncalarm.app.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import com.google.android.gms.location.LocationServices
import com.syncalarm.core.geo.GeoUtils
import com.syncalarm.core.model.LocationConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * 발령 시점 1회 위치 평가(9a). geofence 안이면 발령, 밖이면 모바일은 스킵.
 * [Assumption] 상시 Geofencing API 대신 발령 시점 last-known 평가 — background-location 의존 최소화.
 * 권한 없음/위치 미확보는 안전하게 발령 허용(false-negative 회피, PRD F6.2).
 */
@Singleton
class LocationGate @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    /** @return true면 발령 허용. location 비활성/권한없음/위치미확보면 안전하게 true. */
    suspend fun shouldRing(location: LocationConfig?): Boolean {
        if (location == null || !location.enabled) return true
        if (!hasLocationPermission()) return true
        // GPS가 느리거나 멈출 수 있으므로 타임아웃(BroadcastReceiver goAsync 윈도우 보호). 미확보면 안전하게 발령.
        val last = withTimeoutOrNull(LOCATION_TIMEOUT_MS) { lastLocation() } ?: return true
        val distance = GeoUtils.distanceMeters(last.latitude, last.longitude, location.lat, location.lng)
        return distance <= location.radiusM
    }

    /** 알람 편집에서 "현재 위치로 지정"용. 권한/위치 미확보면 null. */
    suspend fun currentLatLng(): Pair<Double, Double>? {
        if (!hasLocationPermission()) return null
        val loc = withTimeoutOrNull(LOCATION_TIMEOUT_MS) { lastLocation() } ?: return null
        return loc.latitude to loc.longitude
    }

    private suspend fun lastLocation(): Location? = suspendCancellableCoroutine { cont ->
        try {
            client.lastLocation
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resume(null) }
        } catch (_: SecurityException) {
            cont.resume(null)
        }
    }

    private fun hasLocationPermission(): Boolean {
        fun granted(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        return granted(Manifest.permission.ACCESS_FINE_LOCATION) ||
            granted(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    private companion object {
        const val LOCATION_TIMEOUT_MS = 5_000L
    }
}
