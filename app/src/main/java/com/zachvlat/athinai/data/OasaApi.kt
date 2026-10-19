package com.zachvlat.athinai.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Thin typed client for the public OASA Telematics API.
 *
 * Base URL: https://telematics.oasa.gr/api/?act=<action>&p1=...&p2=...
 * Every method fails soft and returns null/empty on network or parse errors.
 */
class OasaApi(
    private val client: OkHttpClient = defaultClient(),
) {

    private suspend fun get(params: String): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$BASE_URL?$params")
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                response.body?.string()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun lines(): List<Line> = OasaParsers.parseLines(get("act=webGetLines"))

    suspend fun lineMasterInfo(): Map<String, LineMasterInfo> =
        OasaParsers.parseLineMasterInfo(get("act=webGetLinesWithMLInfo"))

    suspend fun routesForLine(lineCode: String): List<Route> =
        OasaParsers.parseRoutes(get("act=getRoutesForLine&p1=$lineCode"))

    suspend fun routeDetails(routeCode: String): RouteDetails? =
        OasaParsers.parseRouteDetails(get("act=webGetRoutesDetailsAndStops&p1=$routeCode"), routeCode)

    suspend fun busLocations(routeCode: String): List<BusLocation> =
        OasaParsers.parseBusLocations(get("act=getBusLocation&p1=$routeCode"))

    suspend fun scheduleDays(lineCode: String): List<ScheduleDay> =
        OasaParsers.parseScheduleDays(get("act=getScheduleDaysMasterline&p1=$lineCode"))

    /** Today's timetable (the API resolves the day type itself). */
    suspend fun dailySchedule(lineCode: String): Schedule? =
        OasaParsers.parseSchedule(get("act=getDailySchedule&line_code=$lineCode"))

    /** Timetable for a specific day type (masterline code + day type code). */
    suspend fun scheduleForDay(mlCode: String, sdcCode: String, lineCode: String): Schedule? =
        OasaParsers.parseSchedule(get("act=getSchedLines&p1=$mlCode&p2=$sdcCode&p3=$lineCode"))

    /** Note: despite the docs, p1 is latitude and p2 is longitude. */
    suspend fun closestStops(lat: Double, lon: Double): List<Stop> =
        OasaParsers.parseClosestStops(get("act=getClosestStops&p1=$lat&p2=$lon"))

    /** Every stop of the network (~9.4k entries, ~2 MB); heavy, call once and cache. */
    suspend fun allStops(): List<Stop> =
        OasaParsers.parseAllStops(get("act=getAllStops"))

    suspend fun stopNameAndXY(stopCode: String): Stop? =
        OasaParsers.parseStopNameAndXY(get("act=getStopNameAndXY&p1=$stopCode"))

    suspend fun stopArrivals(stopCode: String): List<StopArrival> =
        OasaParsers.parseStopArrivals(get("act=getStopArrivals&p1=$stopCode"))

    suspend fun routesForStop(stopCode: String): List<RouteOnStop> =
        OasaParsers.parseRoutesForStop(get("act=webRoutesForStop&p1=$stopCode"))

    companion object {
        private const val BASE_URL = "https://telematics.oasa.gr/api/"
        // HTTP headers must be ASCII-only (the "í" in the app's name is not).
        const val USER_AGENT = "Athinai/1.0 (com.zachvlat.athinai; OpenStreetMap/osmdroid)"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
