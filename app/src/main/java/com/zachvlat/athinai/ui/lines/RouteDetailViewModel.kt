package com.zachvlat.athinai.ui.lines

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.zachvlat.athinai.AthinaiApp
import com.zachvlat.athinai.data.BusLocation
import com.zachvlat.athinai.data.Line
import com.zachvlat.athinai.data.OasaRepository
import com.zachvlat.athinai.data.Route
import com.zachvlat.athinai.data.RouteDetails
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class RouteDetailUiState(
    val loading: Boolean = true,
    val line: Line? = null,
    val route: Route? = null,
    val details: RouteDetails? = null,
    val buses: List<BusLocation> = emptyList(),
    val refreshing: Boolean = false,
    val lastUpdatedMs: Long? = null,
)

class RouteDetailViewModel(
    private val repository: OasaRepository,
    private val lineCode: String,
    private val routeCode: String,
) : ViewModel() {

    var uiState by mutableStateOf(RouteDetailUiState())
        private set

    private var pollJob: Job? = null

    init {
        viewModelScope.launch {
            val line = repository.lineByCode(lineCode)
                ?: repository.ensureLines().firstOrNull { it.lineCode == lineCode }
            val route = repository.routes(lineCode).firstOrNull { it.routeCode == routeCode }
            val details = repository.routeDetails(routeCode)
            uiState = uiState.copy(loading = false, line = line, route = route, details = details)
            refreshBuses()
        }
    }

    fun refreshBuses() {
        viewModelScope.launch {
            uiState = uiState.copy(refreshing = true)
            val buses = repository.busLocations(listOf(routeCode))
            uiState = uiState.copy(
                buses = buses,
                refreshing = false,
                lastUpdatedMs = System.currentTimeMillis(),
            )
        }
    }

    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (true) {
                refreshBuses()
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    override fun onCleared() {
        stopPolling()
        super.onCleared()
    }

    companion object {
        private const val POLL_INTERVAL_MS = 15_000L

        fun factory(lineCode: String, routeCode: String) = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as AthinaiApp
                RouteDetailViewModel(app.repository, lineCode, routeCode)
            }
        }
    }
}
