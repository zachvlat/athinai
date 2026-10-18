package com.zachvlat.athinai.ui.stops

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zachvlat.athinai.AthinaiApp
import com.zachvlat.athinai.data.OasaRepository
import com.zachvlat.athinai.data.RouteOnStop
import com.zachvlat.athinai.data.Stop
import com.zachvlat.athinai.data.StopArrival
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class ArrivalRow(
    val arrival: StopArrival,
    val route: RouteOnStop?,
)

data class StopDetailUiState(
    val loading: Boolean = true,
    val stop: Stop? = null,
    val routes: List<RouteOnStop> = emptyList(),
    val arrivals: List<ArrivalRow> = emptyList(),
    val arrivalsLoading: Boolean = false,
    val lastUpdatedMs: Long? = null,
)

class StopDetailViewModel(
    private val repository: OasaRepository,
    private val stopCode: String,
) : ViewModel() {

    var uiState by mutableStateOf(StopDetailUiState())
        private set

    val favoriteStops: StateFlow<Set<String>> = repository.favoriteStops

    private var pollJob: Job? = null

    init {
        viewModelScope.launch {
            val stop = repository.stopInfo(stopCode)
            val routes = repository.routesForStop(stopCode)
            uiState = uiState.copy(loading = false, stop = stop, routes = routes)
            refreshArrivals()
        }
    }

    fun refreshArrivals() {
        viewModelScope.launch {
            uiState = uiState.copy(arrivalsLoading = true)
            val arrivals = repository.stopArrivals(stopCode)
            val routesByCode = uiState.routes.associateBy { it.routeCode }
            uiState = uiState.copy(
                arrivals = arrivals.map { ArrivalRow(it, routesByCode[it.routeCode]) },
                arrivalsLoading = false,
                lastUpdatedMs = System.currentTimeMillis(),
            )
        }
    }

    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (true) {
                refreshArrivals()
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    fun toggleFavorite() {
        repository.toggleFavoriteStop(stopCode)
    }

    override fun onCleared() {
        stopPolling()
        super.onCleared()
    }

    companion object {
        private const val POLL_INTERVAL_MS = 15_000L

        fun factory(stopCode: String) = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as AthinaiApp
                StopDetailViewModel(app.repository, stopCode)
            }
        }
    }
}
