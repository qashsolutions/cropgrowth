package app.cropgrowth.core.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** [mock] is true when a fake-GPS app supplied the reading. */
data class Fix(val lat: Double, val lng: Double, val accuracyM: Float, val mock: Boolean = false)

/** One GPS reading. The screen asks for the location permission first. */
object Locator {
    @SuppressLint("MissingPermission")
    suspend fun current(context: Context): Fix? = withTimeoutOrNull(30_000) {
        suspendCancellableCoroutine { cont ->
            val lm = context.getSystemService(LocationManager::class.java)
            val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            if (provider == null) { cont.resume(null); return@suspendCancellableCoroutine }
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            lm.getCurrentLocation(provider, signal, context.mainExecutor) { loc ->
                if (cont.isActive) cont.resume(loc?.let { Fix(it.latitude, it.longitude, it.accuracy, it.isMock) })
            }
        }
    }
}
