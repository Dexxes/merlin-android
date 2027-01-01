package dev.merlin.android.stats

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Standort so genau wie möglich, allein über den [LocationManager] von Android – ohne Google
 * Play-Dienste (F-Droid). GPS hat Vorrang; liefert es nichts (drinnen), zählt das Netz, sonst ein
 * höchstens zwei Minuten alter Stand.
 */
@Singleton
class LocationSource @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun hasPermission(): Boolean = PERMISSIONS.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    /** Frische Messung; nur sinnvoll, solange die App sichtbar ist. */
    suspend fun current(): Location? {
        if (!hasPermission()) return null
        return coroutineScope {
            val gps = async { withTimeoutOrNull(GPS_TIMEOUT_MS) { request(LocationManager.GPS_PROVIDER) } }
            val network = async { withTimeoutOrNull(NETWORK_TIMEOUT_MS) { request(LocationManager.NETWORK_PROVIDER) } }
            gps.await() ?: network.await() ?: lastKnown()
        }
    }

    /** Sofort verfügbarer, höchstens [MAX_AGE_MS] alter Stand, der genaueste zuerst. */
    @SuppressLint("MissingPermission")
    fun lastKnown(): Location? {
        if (!hasPermission()) return null
        return manager.getProviders(true)
            .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .filter { (SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos) / 1_000_000 <= MAX_AGE_MS }
            .minByOrNull { if (it.hasAccuracy()) it.accuracy else Float.MAX_VALUE }
    }

    @SuppressLint("MissingPermission")
    private suspend fun request(provider: String): Location? {
        if (!runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)) return null
        return suspendCancellableCoroutine { continuation ->
            val cancel = CancellationSignal()
            continuation.invokeOnCancellation { cancel.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(context)) {
                    if (continuation.isActive) continuation.resume(it)
                }
            } catch (_: SecurityException) {
                // GPS verlangt den genauen Standort; mit nur ungefährem bleibt das Netz.
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

    companion object {
        val PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        private const val GPS_TIMEOUT_MS = 25_000L
        private const val NETWORK_TIMEOUT_MS = 20_000L
        private const val MAX_AGE_MS = 2 * 60_000L
    }
}
