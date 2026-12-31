package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val address: String,
    val provider: String,
    val mockSuspected: Boolean
)

sealed interface LocationFetchResult {
    data class Success(val fix: GpsFix) : LocationFetchResult
    data class Failure(val reason: String) : LocationFetchResult
}

object LocationHelper {

    fun isLocationEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchRealGpsLocation(context: Context): LocationFetchResult {
        if (!isLocationEnabled(context)) {
            return LocationFetchResult.Failure("GPS tidak aktif. Aktifkan layanan lokasi perangkat lalu coba kembali.")
        }
        val client = LocationServices.getFusedLocationProviderClient(context)
        val location: Location? = try {
            val cts = CancellationTokenSource()
            withTimeoutOrNull(12_000L) {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
            } ?: run {
                cts.cancel()
                client.lastLocation.await()
            }
        } catch (_: SecurityException) {
            return LocationFetchResult.Failure("Izin lokasi ditolak. Berikan izin GPS untuk melakukan absensi.")
        } catch (e: Exception) {
            return LocationFetchResult.Failure("Gagal mengambil lokasi GPS: ${e.localizedMessage ?: "Sinyal tidak ditemukan"}. Silakan coba kembali.")
        }

        if (location == null) {
            return LocationFetchResult.Failure("Lokasi GPS belum berhasil diperoleh. Pastikan Anda berada di area terbuka atau sinyal aktif lalu coba kembali.")
        }

        val mockSuspected = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }

        val address = reverseGeocode(context, location.latitude, location.longitude)
        return LocationFetchResult.Success(
            GpsFix(
                latitude = location.latitude,
                longitude = location.longitude,
                accuracyMeters = location.accuracy.toDouble().coerceAtLeast(0.0),
                address = address,
                provider = location.provider ?: "fused",
                mockSuspected = mockSuspected
            )
        )
    }

    private suspend fun reverseGeocode(context: Context, lat: Double, lng: Double): String =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) {
                return@withContext String.format(Locale.US, "Koordinat %.5f, %.5f", lat, lng)
            }
            try {
                val geocoder = Geocoder(context, Locale.forLanguageTag("id-ID"))
                @Suppress("DEPRECATION")
                val list = geocoder.getFromLocation(lat, lng, 1)
                val first = list?.firstOrNull()
                if (first != null) {
                    val parts = listOfNotNull(
                        first.thoroughfare,
                        first.subLocality,
                        first.locality,
                        first.subAdminArea,
                        first.adminArea
                    ).distinct().filter { it.isNotBlank() }
                    if (parts.isNotEmpty()) return@withContext parts.joinToString(", ").take(280)
                    first.getAddressLine(0)?.take(280)?.let { return@withContext it }
                }
                String.format(Locale.US, "Koordinat %.5f, %.5f", lat, lng)
            } catch (_: Exception) {
                String.format(Locale.US, "Koordinat %.5f, %.5f", lat, lng)
            }
        }
}
