package org.echno.feature.attendance.device

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.echno.feature.attendance.domain.DeviceLocation
import timber.log.Timber

/** Why the device's position couldn't be read. */
enum class LocationProblem {
    /** The user hasn't allowed the app to use location. */
    NoPermission,

    /** Location is switched off on the device, or no fix came in time. */
    Unavailable,

    /** The device has no Google Play services, which the location service runs on. */
    NoPlayServices
}

/** The outcome of reading the position: where the device is, or why that isn't known. */
sealed interface LocationFix {
    data class Found(val location: DeviceLocation) : LocationFix

    data class Failed(val problem: LocationProblem) : LocationFix
}

/** Reads where the device is, for a punch, and names the place for the person marking. */
interface LocationReader {
    /** A fresh, high-accuracy position. Call only once location permission is granted. */
    suspend fun current(): LocationFix

    /** "Kakkanad, Kerala" for a position, or null when the device can't name it (offline, no geocoder). */
    suspend fun placeName(latitude: Double, longitude: Double): String?
}

/** The fused location provider of Google Play services, and the platform geocoder for place names. */
class FusedLocationReader @Inject constructor(@ApplicationContext private val context: Context) : LocationReader {
    // The caller checks the permission first; without it the provider fails and that is reported as such.
    @SuppressLint("MissingPermission")
    override suspend fun current(): LocationFix {
        val availability = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        if (availability != ConnectionResult.SUCCESS) return LocationFix.Failed(LocationProblem.NoPlayServices)
        val client = LocationServices.getFusedLocationProviderClient(context)
        val request =
            CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                // A position older than this is too stale to say where someone checked in.
                .setMaxUpdateAgeMillis(MAX_AGE_MS)
                .setDurationMillis(TIMEOUT_MS)
                .build()
        val cancellation = CancellationTokenSource()
        return try {
            val location = withTimeoutOrNull(TIMEOUT_MS + GRACE_MS) { client.getCurrentLocation(request, cancellation.token).await() }
            if (location == null) {
                LocationFix.Failed(LocationProblem.Unavailable)
            } else {
                LocationFix.Found(
                    DeviceLocation(
                        latitude = location.latitude,
                        longitude = location.longitude,
                        accuracyMeters = if (location.hasAccuracy()) location.accuracy.toDouble() else null,
                        altitude = if (location.hasAltitude()) location.altitude else null
                    )
                )
            }
        } catch (e: SecurityException) {
            LocationFix.Failed(LocationProblem.NoPermission)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Timber.w(e, "Couldn't read the location")
            LocationFix.Failed(LocationProblem.Unavailable)
        } finally {
            cancellation.cancel()
        }
    }

    override suspend fun placeName(latitude: Double, longitude: Double): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        val address =
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    withTimeoutOrNull(TIMEOUT_MS) {
                        suspendCancellableCoroutine<Address?> { continuation ->
                            geocoder.getFromLocation(
                                latitude,
                                longitude,
                                1,
                                object : Geocoder.GeocodeListener {
                                    override fun onGeocode(addresses: MutableList<Address>) {
                                        continuation.resume(addresses.firstOrNull())
                                    }

                                    override fun onError(errorMessage: String?) {
                                        continuation.resume(null)
                                    }
                                }
                            )
                        }
                    }
                } else {
                    withContext(Dispatchers.IO) {
                        @Suppress("DEPRECATION")
                        geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                    }
                }
            } catch (e: IOException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        return address?.let { listOfNotNull(it.subLocality ?: it.locality, it.adminArea).distinct().joinToString(", ").ifEmpty { null } }
    }

    private companion object {
        const val MAX_AGE_MS = 30_000L
        const val TIMEOUT_MS = 15_000L
        const val GRACE_MS = 2_000L
    }
}
