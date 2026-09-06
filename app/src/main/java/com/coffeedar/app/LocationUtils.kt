package com.coffeedar.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class Place(val lat: Double, val lng: Double, val address: String)

object LocationUtils {

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Pega a posicao atual (ou a ultima conhecida) e tenta descobrir o endereco. */
    @SuppressLint("MissingPermission")
    suspend fun currentPlace(context: Context): Place? {
        if (!hasPermission(context)) return null
        val manager = ContextCompat.getSystemService(context, LocationManager::class.java) ?: return null

        val location = withTimeoutOrNull(12_000L) { requestLocation(manager) }
            ?: lastKnown(manager)
            ?: return null

        val address = withContext(Dispatchers.IO) { addressFor(context, location.latitude, location.longitude) }
        return Place(location.latitude, location.longitude, address)
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(manager: LocationManager): Location? = runCatching {
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
    }.getOrNull()

    @SuppressLint("MissingPermission")
    private suspend fun requestLocation(manager: LocationManager): Location? =
        suspendCancellableCoroutine { cont ->
            val provider = when {
                runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                    LocationManager.GPS_PROVIDER
                runCatching { manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                    LocationManager.NETWORK_PROVIDER
                else -> null
            }
            if (provider == null) {
                cont.resume(null)
                return@suspendCancellableCoroutine
            }

            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    runCatching { manager.removeUpdates(this) }
                    if (cont.isActive) cont.resume(location)
                }

                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

                override fun onProviderEnabled(provider: String) = Unit

                override fun onProviderDisabled(provider: String) {
                    runCatching { manager.removeUpdates(this) }
                    if (cont.isActive) cont.resume(null)
                }
            }

            cont.invokeOnCancellation { runCatching { manager.removeUpdates(listener) } }

            runCatching {
                manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }

    @Suppress("DEPRECATION")
    private fun addressFor(context: Context, lat: Double, lng: Double): String {
        if (!Geocoder.isPresent()) return ""
        return runCatching {
            val geocoder = Geocoder(context, java.util.Locale("pt", "BR"))
            val result = geocoder.getFromLocation(lat, lng, 1)?.firstOrNull() ?: return ""
            listOfNotNull(
                result.thoroughfare?.let { street ->
                    result.subThoroughfare?.let { "$street, $it" } ?: street
                },
                result.subLocality,
                result.locality ?: result.subAdminArea,
                result.adminArea,
            ).distinct().joinToString(" - ")
        }.getOrDefault("")
    }

    /** Abre o ponto no app de mapas do celular. */
    fun openInMaps(context: Context, visit: Visit) {
        val label = Uri.encode(visit.placeName.ifBlank { "Local" })
        val uri = when {
            visit.hasLocation -> Uri.parse("geo:${visit.lat},${visit.lng}?q=${visit.lat},${visit.lng}($label)")
            visit.address.isNotBlank() -> Uri.parse("geo:0,0?q=${Uri.encode(visit.address)}")
            else -> Uri.parse("geo:0,0?q=$label")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    val supportsRuntimePermission: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
}
