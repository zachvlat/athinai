package com.zachvlat.athinai.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * Single source of truth for OASA data: thin in-memory caches on top of [OasaApi],
 * plus favorite lines/stops persisted in [SharedPreferences].
 *
 * Caches are per app session and fail soft — a failed load simply returns null and
 * can be retried.
 */
class OasaRepository(private val context: Context) {

    private val api = OasaApi()
    private val prefs =
        context.getSharedPreferences("athinai_favorites", Context.MODE_PRIVATE)

    // ------------------------------------------------------------------- lines

    private val _lines = MutableStateFlow<List<Line>?>(null)
    val lines: StateFlow<List<Line>?> = _lines

    suspend fun ensureLines(): List<Line> {
        _lines.value?.let { return it }
        val fetched = api.lines().ifEmpty { return _lines.value.orEmpty() }
        _lines.value = fetched
        return fetched
    }

    fun lineByCode(lineCode: String): Line? =
        _lines.value?.firstOrNull { it.lineCode == lineCode }

    private val _lineMasterInfo = MutableStateFlow<Map<String, LineMasterInfo>>(emptyMap())

    /** Masterline code for a line (needed by `getSchedLines`), fetched lazily once. */
    suspend fun mlCodeFor(lineCode: String): String? {
        _lineMasterInfo.value[lineCode]?.let { return it.mlCode }
        if (_lineMasterInfo.value.isEmpty()) {
            _lineMasterInfo.value = api.lineMasterInfo()
        }
        return _lineMasterInfo.value[lineCode]?.mlCode
    }

    // ------------------------------------------------------------------ routes

    private val routesCache = MutableStateFlow<Map<String, List<Route>>>(emptyMap())

    suspend fun routes(lineCode: String): List<Route> {
        routesCache.value[lineCode]?.let { return it }
        val fetched = api.routesForLine(lineCode)
        routesCache.value = routesCache.value + (lineCode to fetched)
        return fetched
    }

    private val detailsCache = MutableStateFlow<Map<String, RouteDetails>>(emptyMap())

    suspend fun routeDetails(routeCode: String): RouteDetails? {
        detailsCache.value[routeCode]?.let { return it }
        val fetched = api.routeDetails(routeCode) ?: return null
        detailsCache.value = detailsCache.value + (routeCode to fetched)
        seedStops(fetched.stops)
        return fetched
    }

    // ------------------------------------------------------------------- stops

    private val stopsCache = MutableStateFlow<Map<String, Stop>>(emptyMap())

    private fun seedStops(stops: List<Stop>) {
        if (stops.isEmpty()) return
        val updates = stops.associateBy { it.stopCode }
        val merged = stopsCache.value.toMutableMap()
        // Never overwrite richer entries (from route details) with poorer ones.
        updates.forEach { (code, stop) ->
            val existing = merged[code]
            if (existing == null || (existing.street == null && stop.street != null)) {
                merged[code] = stop
            }
        }
        stopsCache.value = merged
    }

    fun cachedStop(stopCode: String): Stop? = stopsCache.value[stopCode]

    /** Stop metadata from cache, or via `getStopNameAndXY`. */
    suspend fun stopInfo(stopCode: String): Stop? {
        cachedStop(stopCode)?.let { return it }
        val fetched = api.stopNameAndXY(stopCode) ?: return null
        seedStops(listOf(fetched))
        return fetched
    }

    suspend fun closestStops(lat: Double, lon: Double): List<Stop> {
        val stops = api.closestStops(lat, lon)
        seedStops(stops)
        return stops
    }

    private val _allStops = MutableStateFlow<List<Stop>?>(null)

    /**
     * Every stop of the network (from `getAllStops`), fetched and parsed off the main
     * thread at most once per session. The result also seeds [stopsCache] so that any
     * of these stops can be opened without another request.
     */
    suspend fun allStops(): List<Stop> {
        _allStops.value?.let { return it }
        return withContext(Dispatchers.IO) {
            val fetched = api.allStops()
            if (fetched.isEmpty()) return@withContext emptyList()
            _allStops.value = fetched
            seedStops(fetched)
            fetched
        }
    }

    suspend fun routesForStop(stopCode: String): List<RouteOnStop> {
        routesForStopCache.value[stopCode]?.let { return it }
        val fetched = api.routesForStop(stopCode)
        routesForStopCache.value = routesForStopCache.value + (stopCode to fetched)
        return fetched
    }

    private val routesForStopCache = MutableStateFlow<Map<String, List<RouteOnStop>>>(emptyMap())

    suspend fun stopArrivals(stopCode: String): List<StopArrival> = api.stopArrivals(stopCode)

    // --------------------------------------------------------------- schedule

    private val scheduleDaysCache = MutableStateFlow<Map<String, List<ScheduleDay>>>(emptyMap())

    suspend fun scheduleDays(lineCode: String): List<ScheduleDay> {
        scheduleDaysCache.value[lineCode]?.let { return it }
        val fetched = api.scheduleDays(lineCode)
        scheduleDaysCache.value = scheduleDaysCache.value + (lineCode to fetched)
        return fetched
    }

    suspend fun todaySchedule(lineCode: String): Schedule? = api.dailySchedule(lineCode)

    suspend fun scheduleForDay(lineCode: String, sdcCode: String): Schedule? {
        val ml = mlCodeFor(lineCode) ?: return null
        return api.scheduleForDay(ml, sdcCode, lineCode)
    }

    // -------------------------------------------------------------------- bus

    /** Live positions for several routes, fetched in parallel. */
    suspend fun busLocations(routeCodes: List<String>): List<BusLocation> = coroutineScope {
        routeCodes
            .map { code -> async { api.busLocations(code) } }
            .awaitAll()
            .flatten()
    }

    // -------------------------------------------------------------- favorites

    private val _favoriteLines = MutableStateFlow(
        prefs.getStringSet(KEY_FAVORITE_LINES, emptySet()).orEmpty().toSet()
    )
    val favoriteLines: StateFlow<Set<String>> = _favoriteLines

    private val _favoriteStops = MutableStateFlow(
        prefs.getStringSet(KEY_FAVORITE_STOPS, emptySet()).orEmpty().toSet()
    )
    val favoriteStops: StateFlow<Set<String>> = _favoriteStops

    fun isFavoriteLine(lineCode: String): Boolean = lineCode in _favoriteLines.value
    fun isFavoriteStop(stopCode: String): Boolean = stopCode in _favoriteStops.value

    fun toggleFavoriteLine(lineCode: String): Boolean {
        val next = if (lineCode in _favoriteLines.value) {
            _favoriteLines.value - lineCode
        } else {
            _favoriteLines.value + lineCode
        }
        _favoriteLines.value = next
        prefs.edit().putStringSet(KEY_FAVORITE_LINES, next).apply()
        return lineCode in next
    }

    fun toggleFavoriteStop(stopCode: String): Boolean {
        val next = if (stopCode in _favoriteStops.value) {
            _favoriteStops.value - stopCode
        } else {
            _favoriteStops.value + stopCode
        }
        _favoriteStops.value = next
        prefs.edit().putStringSet(KEY_FAVORITE_STOPS, next).apply()
        return stopCode in next
    }

    suspend fun prewarm() = withContext(Dispatchers.IO) {
        ensureLines()
    }

    private companion object {
        const val KEY_FAVORITE_LINES = "favorite_lines"
        const val KEY_FAVORITE_STOPS = "favorite_stops"
    }
}
