package com.zachvlat.athinai.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Minimal wrapper over the platform [LocationManager] — no Play Services needed.
 * All callbacks are delivered on the main thread.
 */
class LocationProvider(context: Context) {

    private val locationManager =
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val mainHandler = Handler(Looper.getMainLooper())

    fun hasPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun lastKnownLocation(): Location? {
        val candidates = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        return candidates
            .mapNotNull { provider ->
                runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
            }
            .maxByOrNull { it.time }
    }

    /** Requests a single fresh fix; [onResult] always runs on the main thread. */
    @SuppressLint("MissingPermission")
    fun requestSingleUpdate(onResult: (Location?) -> Unit) {
        lastKnownLocation()?.let { onResult(it) }

        val provider = when {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                LocationManager.GPS_PROVIDER
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                LocationManager.NETWORK_PROVIDER
            else -> {
                mainHandler.post { onResult(null) }
                return
            }
        }

        var delivered = false
        val deliver = fun (location: Location?) {
            if (delivered) return
            delivered = true
            mainHandler.post { onResult(location) }
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                deliver(location)
                runCatching { locationManager.removeUpdates(this) }
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) =
                Unit

            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationManager.getCurrentLocation(
                    provider,
                    CancellationSignal(),
                    contextExecutor,
                    { location -> deliver(location) }
                )
            } else {
                @Suppress("DEPRECATION")
                locationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }
        } catch (_: SecurityException) {
            deliver(null)
        }
    }

    private val contextExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    companion object {
        /** Athens city centre, used as a fallback when location is unavailable. */
        const val FALLBACK_LAT = 37.9838
        const val FALLBACK_LNG = 23.7232
    }
}
