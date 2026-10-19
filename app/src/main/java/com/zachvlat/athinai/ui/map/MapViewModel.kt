package com.zachvlat.athinai.ui.map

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
import com.zachvlat.athinai.data.LatLon
import com.zachvlat.athinai.data.Line
import com.zachvlat.athinai.data.OasaRepository
import com.zachvlat.athinai.data.Route
import com.zachvlat.athinai.data.Stop
import com.zachvlat.athinai.ui.lines.NaturalLineOrdering
import com.zachvlat.athinai.ui.stops.ArrivalRow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint

/** Center of Athens — the default map position. */
const val ATHENS_LAT = 37.9838
const val ATHENS_LNG = 23.7232
const val INITIAL_ZOOM = 13.0

/** One route drawn on the map (geometry + its stops) for a tracked line. */
data class RouteShape(
    val routeCode: String,
    val lineCode: String,
    val routeDescr: String,
    val lineIndex: Int,
    val path: List<LatLon>,
    val stops: List<Stop>,
)

data class TrackedBus(
    val bus: BusLocation,
    val lineCode: String?,
    val line: Line?,
    val routeDescr: String?,
)

/** The lat/lng rectangle currently visible on the map. */
data class MapBounds(
    val minLat: Double,
    val maxLat: Double,
    val minLng: Double,
    val maxLng: Double,
) {
    fun contains(lat: Double, lng: Double): Boolean =
        lat in minLat..maxLat && lng in minLng..maxLng
}

data class MapUiState(
    val trackedLines: List<Line> = emptyList(),
    val shapes: List<RouteShape> = emptyList(),
    val buses: List<TrackedBus> = emptyList(),
    /** Stops inside the visible map area (thinned out when the area holds too many). */
    val visibleStops: List<Stop> = emptyList(),
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val lastUpdatedMs: Long? = null,
    val showStops: Boolean = true,
    val showRoutes: Boolean = true,
    /** Bumped whenever shapes are rebuilt; the screen fits the camera once per bump. */
    val fitSignal: Int = 0,
)

class MapViewModel(private val repository: OasaRepository) : ViewModel() {

    var uiState by mutableStateOf(MapUiState())
        private set

    var selectedBus by mutableStateOf<TrackedBus?>(null)
        private set

    var selectedStop by mutableStateOf<Stop?>(null)
        private set

    var stopArrivals by mutableStateOf<List<ArrivalRow>>(emptyList())
        private set

    var stopArrivalsLoading by mutableStateOf(false)
        private set

    /** Last camera position, restored when the map tab is reopened. */
    var camera by mutableStateOf(GeoPoint(ATHENS_LAT, ATHENS_LNG))
    var cameraZoom by mutableStateOf(INITIAL_ZOOM)

    val allLines: StateFlow<List<Line>?> = repository.lines

    private var pollJob: Job? = null
    private var geometryJob: Job? = null
    private var stopsJob: Job? = null

    /** All stops of the network, once loaded; filtered per viewport by [onViewportChanged]. */
    private var allStops: List<Stop> = emptyList()
    private var lastBounds: MapBounds? = null

    init {
        viewModelScope.launch { repository.ensureLines() }
        viewModelScope.launch {
            repository.favoriteLines.collect { favoriteCodes ->
                val tracked = repository.lines.value
                    .orEmpty()
                    .filter { it.lineCode in favoriteCodes }
                    .sortedWith(NaturalLineOrdering)
                uiState = uiState.copy(trackedLines = tracked)
                loadGeometry(tracked)
            }
        }
    }

    private fun loadGeometry(tracked: List<Line>) {
        geometryJob?.cancel()
        geometryJob = viewModelScope.launch {
            uiState = uiState.copy(loading = true, buses = emptyList())
            val shapes = mutableListOf<RouteShape>()
            val routesByCode = mutableMapOf<String, Route>()
            tracked.forEachIndexed { index, line ->
                val routes = repository.routes(line.lineCode).filter { it.active }
                routes.forEach { routesByCode[it.routeCode] = it }
                routes.forEach { route ->
                    val details = repository.routeDetails(route.routeCode) ?: return@forEach
                    if (details.path.isNotEmpty()) {
                        shapes.add(
                            RouteShape(
                                routeCode = route.routeCode,
                                lineCode = line.lineCode,
                                routeDescr = route.descr,
                                lineIndex = index,
                                path = details.path,
                                stops = details.stops,
                            )
                        )
                    }
                }
            }
            uiState = uiState.copy(
                loading = false,
                shapes = shapes,
                fitSignal = if (shapes.isNotEmpty()) uiState.fitSignal + 1 else uiState.fitSignal,
            )
            refreshBuses()
        }
    }

    fun refreshBuses() {
        val shapes = uiState.shapes
        if (shapes.isEmpty()) {
            uiState = uiState.copy(buses = emptyList(), refreshing = false)
            return
        }
        viewModelScope.launch {
            uiState = uiState.copy(refreshing = true)
            val shapeByRoute = uiState.shapes.associateBy { it.routeCode }
            val locations = repository.busLocations(uiState.shapes.map { it.routeCode }.distinct())
            val buses = locations.map { location ->
                val shape = shapeByRoute[location.routeCode]
                val lineCode = shape?.lineCode
                TrackedBus(
                    bus = location,
                    lineCode = lineCode,
                    line = lineCode?.let { repository.lineByCode(it) },
                    routeDescr = shape?.routeDescr,
                )
            }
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

    fun toggleStopsLayer() {
        uiState = uiState.copy(showStops = !uiState.showStops)
    }

    fun toggleRoutesLayer() {
        uiState = uiState.copy(showRoutes = !uiState.showRoutes)
    }

    fun requestFit() {
        uiState = uiState.copy(fitSignal = uiState.fitSignal + 1)
    }

    /** Adds a line to the tracked set (i.e. favorites it). */
    fun trackLine(lineCode: String) {
        if (!repository.isFavoriteLine(lineCode)) {
            repository.toggleFavoriteLine(lineCode)
        }
    }

    fun untrackLine(lineCode: String) {
        if (repository.isFavoriteLine(lineCode)) {
            repository.toggleFavoriteLine(lineCode)
        }
    }

    fun selectBus(bus: TrackedBus) {
        selectedStop = null
        stopArrivals = emptyList()
        selectedBus = bus
    }

    /** Opens the stop info sheet: name, street and the live arrivals. */
    fun selectStop(stop: Stop) {
        selectedBus = null
        selectedStop = stop
        viewModelScope.launch {
            stopArrivalsLoading = true
            val arrivals = repository.stopArrivals(stop.stopCode)
            val routes = repository.routesForStop(stop.stopCode)
            val byRoute = routes.associateBy { it.routeCode }
            stopArrivals = arrivals.map { ArrivalRow(it, byRoute[it.routeCode]) }
            stopArrivalsLoading = false
        }
    }

    fun clearSelection() {
        selectedBus = null
        selectedStop = null
        stopArrivals = emptyList()
    }

    // ------------------------------------------------------------- stops layer

    /** Loads every stop once; the visible subset is then refreshed per viewport. */
    fun ensureStopsLoaded() {
        if (allStops.isNotEmpty() || stopsJob?.isActive == true) return
        stopsJob = viewModelScope.launch {
            val stops = repository.allStops()
            if (stops.isEmpty()) return@launch
            allStops = stops
            lastBounds?.let { onViewportChanged(it) }
        }
    }

    /** Recomputes which stop markers the map should show for the given visible area. */
    fun onViewportChanged(bounds: MapBounds) {
        lastBounds = bounds
        if (allStops.isEmpty()) return
        val inView = allStops.filter { bounds.contains(it.lat, it.lng) }
        uiState = uiState.copy(visibleStops = thinOut(inView))
    }

    /** Keeps marker counts workable when a wide area is on screen: a spread-out subset. */
    private fun thinOut(stops: List<Stop>): List<Stop> {
        if (stops.size <= MAX_VISIBLE_STOPS) return stops
        val step = (stops.size + MAX_VISIBLE_STOPS - 1) / MAX_VISIBLE_STOPS
        return stops
            .sortedWith(compareBy<Stop> { it.lat }.thenBy { it.lng })
            .filterIndexed { index, _ -> index % step == 0 }
            .take(MAX_VISIBLE_STOPS)
    }

    companion object {
        private const val POLL_INTERVAL_MS = 15_000L

        /** Upper bound on stop markers drawn at once; a wider view shows a subset. */
        private const val MAX_VISIBLE_STOPS = 500

        val Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as AthinaiApp
                MapViewModel(app.repository)
            }
        }
    }
}
