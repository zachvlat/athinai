package com.zachvlat.athinai.data

/**
 * Domain models for the OASA Telematics API (https://telematics.oasa.gr/api/).
 *
 * Field naming notes (from live probing, see doc/OASA_TELEMATIC_API_ANALYSIS.md):
 *  - `LineCode` is the API identifier used in `p1` of most calls.
 *  - `LineID` is the human-facing line number painted on the buses (e.g. "811", "B1").
 */

/** A bus line, from `webGetLines`. */
data class Line(
    val lineCode: String,
    val lineId: String,
    val descr: String,
    val descrEng: String?,
)

/** One direction (route) of a line, from `getRoutesForLine`. */
data class Route(
    val routeCode: String,
    val routeId: String,
    val descr: String,
    val descrEng: String?,
    val active: Boolean,
)

/** A stop along a route, from `webGetRoutesDetailsAndStops`. */
data class Stop(
    val stopCode: String,
    val stopId: String?,
    val descr: String,
    val descrEng: String?,
    val street: String?,
    val heading: Int?,
    val lat: Double,
    val lng: Double,
    val orderOnRoute: Int?,
    val amea: Boolean,
)

/** Route geometry plus stops, from `webGetRoutesDetailsAndStops`. */
data class RouteDetails(
    val routeCode: String,
    val path: List<LatLon>,
    val stops: List<Stop>,
)

data class LatLon(val lat: Double, val lng: Double)

/** A live vehicle position, from `getBusLocation`. */
data class BusLocation(
    val vehNo: String,
    val routeCode: String,
    val lat: Double,
    val lng: Double,
    val heading: Int?,
    val fixTime: String?,
)

/** A schedule day type, from `getScheduleDaysMasterline`. */
data class ScheduleDay(
    val sdcCode: String,
    val descr: String,
    val descrEng: String?,
)

/** One departure time in a timetable, e.g. "07:15" with an optional note. */
data class Departure(
    val time: String,
    val note: String?,
)

/**
 * Departures of a timetable: [go] are the outbound trips (`sde_start1`),
 * [come] are the inbound trips (`sde_start2`) — the same convention the official
 * OASA web app uses for both `getDailySchedule` and `getSchedLines`.
 */
data class Schedule(
    val go: List<Departure>,
    val come: List<Departure>,
)

/** A stop with its distance from the user, from `getClosestStops`. */
data class NearbyStop(
    val stop: Stop,
    val distanceMeters: Double,
)

/** An upcoming arrival at a stop, from `getStopArrivals`. */
data class StopArrival(
    val routeCode: String,
    val vehNo: String?,
    val minutes: String?,
)

/** A route serving a stop, from `webRoutesForStop`. */
data class RouteOnStop(
    val routeCode: String,
    val lineCode: String,
    val lineId: String,
    val descr: String,
    val descrEng: String?,
    val hidden: Boolean,
)

/** Extra line info from `webGetLinesWithMLInfo` (masterline code used by `getSchedLines`). */
data class LineMasterInfo(
    val lineCode: String,
    val mlCode: String,
    val sdcCode: String?,
)
