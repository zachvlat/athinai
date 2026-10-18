package com.zachvlat.athinai.ui.stops

import android.location.Location
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zachvlat.athinai.AthinaiApp
import com.zachvlat.athinai.data.GeoTime
import com.zachvlat.athinai.data.LatLon
import com.zachvlat.athinai.data.LocationProvider
import com.zachvlat.athinai.data.NearbyStop
import com.zachvlat.athinai.data.OasaRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class StopsUiState(
    val loading: Boolean = false,
    val stops: List<NearbyStop> = emptyList(),
    val position: LatLon? = null,
    val usingFallback: Boolean = false,
    val error: Boolean = false,
    val lastUpdatedMs: Long? = null,
)

class StopsViewModel(
    private val repository: OasaRepository,
    private val locationProvider: LocationProvider,
) : ViewModel() {

    var uiState by mutableStateOf(StopsUiState())
        private set

    /** Requests a fresh fix and reloads the nearby stops. */
    fun refresh() {
        if (uiState.loading) return
        viewModelScope.launch {
            uiState = uiState.copy(loading = true, error = false)
            val location: Location? = suspendCancellableCoroutine { continuation ->
                locationProvider.requestSingleUpdate { fix ->
                    if (continuation.isActive) continuation.resume(fix)
                }
            }
            if (location != null) {
                loadNearby(location.latitude, location.longitude, fallback = false)
            } else if (uiState.stops.isEmpty()) {
                loadNearby(LocationProvider.FALLBACK_LAT, LocationProvider.FALLBACK_LNG, fallback = true)
            } else {
                uiState = uiState.copy(loading = false)
            }
        }
    }

    /** Shows stops around central Athens (used when location is unavailable). */
    fun loadFallback() {
        if (uiState.loading) return
        viewModelScope.launch {
            loadNearby(LocationProvider.FALLBACK_LAT, LocationProvider.FALLBACK_LNG, fallback = true)
        }
    }

    private suspend fun loadNearby(lat: Double, lng: Double, fallback: Boolean) {
        val stops = repository.closestStops(lat, lng)
        val nearby = stops
            .map { NearbyStop(it, GeoTime.haversineMeters(lat, lng, it.lat, it.lng)) }
            .sortedBy { it.distanceMeters }
        uiState = StopsUiState(
            loading = false,
            stops = nearby,
            position = LatLon(lat, lng),
            usingFallback = fallback,
            error = !fallback && nearby.isEmpty(),
            lastUpdatedMs = System.currentTimeMillis(),
        )
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as AthinaiApp
                StopsViewModel(app.repository, app.locationProvider)
            }
        }
    }
}
