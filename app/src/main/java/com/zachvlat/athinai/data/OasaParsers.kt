package com.zachvlat.athinai.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure JSON parsing for the OASA Telematics API responses.
 *
 * The API is quirky: endpoints may return `""`, `null` or `{"error": "..."}` instead
 * of an array, fields come and go, and one field even has an empty name (the day-type
 * feed). Everything here fails soft to empty values.
 */
object OasaParsers {

    // ---------------------------------------------------------------- helpers

    fun parseArray(body: String?): JSONArray? {
        if (body.isNullOrBlank()) return null
        return try {
            val trimmed = body.trim()
            if (trimmed == "null" || !trimmed.startsWith("[")) null else JSONArray(trimmed)
        } catch (_: Exception) {
            null
        }
    }

    fun parseObject(body: String?): JSONObject? {
        if (body.isNullOrBlank()) return null
        return try {
            val trimmed = body.trim()
            if (trimmed == "null" || !trimmed.startsWith("{")) null else JSONObject(trimmed)
        } catch (_: Exception) {
            null
        }
    }

    /** Returns each object of the array that [transform] accepts; skips the rest. */
    private inline fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T?): List<T> {
        val out = ArrayList<T>(length())
        for (i in 0 until length()) {
            val o = optJSONObject(i) ?: continue
            transform(o)?.let { out.add(it) }
        }
        return out
    }

    private fun JSONObject.string(key: String): String? {
        if (isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() }
    }

    private fun JSONObject.intOrNull(key: String): Int? =
        string(key)?.toIntOrNull() ?: optInt(key).takeIf { isNull(key).not() && opt(key) is Number }

    private fun JSONObject.doubleOrNull(key: String): Double? =
        string(key)?.toDoubleOrNull() ?: (opt(key) as? Number)?.toDouble()

    /** Extracts "HH:mm" from the API's "1900-01-01 06:30:00" (or its variants). */
    fun timeOf(value: String?): String? {
        if (value.isNullOrBlank()) return null
        // Find the first whitespace-separated token that carries an HH:mm prefix;
        // this covers both "1900-01-01 06:30:00" and "Jan  1 1900 07:15:00:000AM".
        val token = value.split(' ').firstOrNull { it.contains(':') } ?: return null
        val hms = token.split(':')
        if (hms.size < 2) return null
        val h = hms[0].toIntOrNull() ?: return null
        val m = hms[1].toIntOrNull() ?: return null
        return "%02d:%02d".format(h, m)
    }

    // ------------------------------------------------------------------ lines

    fun parseLines(body: String?): List<Line> =
        parseArray(body)?.mapObjects { o ->
            Line(
                lineCode = o.string("LineCode") ?: return@mapObjects null,
                lineId = o.string("LineID") ?: o.string("LineCode")!!,
                descr = o.string("LineDescr") ?: o.string("LineDescrEng").orEmpty(),
                descrEng = o.string("LineDescrEng"),
            )
        }.orEmpty()

    fun parseLineMasterInfo(body: String?): Map<String, LineMasterInfo> =
        parseArray(body)
            ?.mapObjects { o ->
                val code = o.string("line_code") ?: return@mapObjects null
                LineMasterInfo(
                    lineCode = code,
                    mlCode = o.string("ml_code") ?: return@mapObjects null,
                    sdcCode = o.string("sdc_code"),
                )
            }
            ?.associateBy { it.lineCode }
            .orEmpty()

    // ----------------------------------------------------------------- routes

    fun parseRoutes(body: String?): List<Route> =
        parseArray(body)?.mapObjects { o ->
            Route(
                routeCode = o.string("route_code") ?: return@mapObjects null,
                routeId = o.string("route_id").orEmpty(),
                descr = o.string("route_descr") ?: o.string("route_descr_eng").orEmpty(),
                descrEng = o.string("route_descr_eng"),
                active = o.string("route_active") == "1",
            )
        }.orEmpty()

    fun parseRouteDetails(body: String?, routeCode: String): RouteDetails? {
        val root = parseObject(body) ?: return null
        // An {"error": ...} or otherwise malformed object has no geometry sections.
        if (!root.has("details") && !root.has("stops")) return null
        val details = root.optJSONArray("details")
        val path = ArrayList<LatLon>()
        if (details != null) {
            val points = ArrayList<Pair<Int, LatLon>>(details.length())
            for (i in 0 until details.length()) {
                val o = details.optJSONObject(i) ?: continue
                val lat = o.doubleOrNull("routed_y") ?: continue
                val lng = o.doubleOrNull("routed_x") ?: continue
                points.add((o.intOrNull("routed_order") ?: i) to LatLon(lat, lng))
            }
            points.sortBy { it.first }
            points.forEach { path.add(it.second) }
        }
        val stops = root.optJSONArray("stops")?.mapObjects { o -> parseStop(o) }.orEmpty()
        return RouteDetails(routeCode, path, stops)
    }

    private fun parseStop(o: JSONObject): Stop? {
        val code = o.string("StopCode") ?: return null
        return Stop(
            stopCode = code,
            stopId = o.string("StopID"),
            descr = o.string("StopDescr") ?: o.string("StopDescrEng").orEmpty(),
            descrEng = o.string("StopDescrEng"),
            street = o.string("StopStreet"),
            heading = o.intOrNull("StopHeading"),
            lat = o.doubleOrNull("StopLat") ?: return null,
            lng = o.doubleOrNull("StopLng") ?: return null,
            orderOnRoute = o.intOrNull("RouteStopOrder"),
            amea = o.string("StopAmea") == "1",
        )
    }

    // ------------------------------------------------------------------- bus

    fun parseBusLocations(body: String?): List<BusLocation> =
        parseArray(body)?.mapObjects { o ->
            BusLocation(
                vehNo = o.string("VEH_NO").orEmpty(),
                routeCode = o.string("ROUTE_CODE").orEmpty(),
                lat = o.doubleOrNull("CS_LAT") ?: return@mapObjects null,
                lng = o.doubleOrNull("CS_LNG") ?: return@mapObjects null,
                heading = o.intOrNull("VEH_HEADING"),
                fixTime = o.string("CS_DATE"),
            )
        }.orEmpty()

    // -------------------------------------------------------------- schedule

    fun parseScheduleDays(body: String?): List<ScheduleDay> =
        parseArray(body)?.mapObjects { o ->
            ScheduleDay(
                sdcCode = o.string("sdc_code") ?: return@mapObjects null,
                descr = o.string("sdc_descr") ?: o.string("sdc_descr_eng").orEmpty(),
                descrEng = o.string("sdc_descr_eng"),
            )
        }.orEmpty()

    /**
     * Shared parser for `getDailySchedule` and `getSchedLines`.
     *
     * Mirrors the official OASA web app: the "go" (outbound) departures are the
     * `sde_start1` times of the `go` array, the "come" (inbound) departures are the
     * `sde_start2` times of the `come` array. Rows without the relevant time are skipped.
     */
    fun parseSchedule(body: String?): Schedule? {
        val root = parseObject(body) ?: return null
        val go = ArrayList<Departure>()
        root.optJSONArray("go")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val time = timeOf(o.string("sde_start1")) ?: continue
                go.add(Departure(time, o.string("sde_descr1")))
            }
        }
        val come = ArrayList<Departure>()
        root.optJSONArray("come")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val time = timeOf(o.string("sde_start2")) ?: continue
                come.add(Departure(time, o.string("sde_descr2")))
            }
        }
        return Schedule(go.distinct(), come.distinct())
    }

    // ----------------------------------------------------------------- stops

    fun parseClosestStops(body: String?): List<Stop> =
        parseArray(body)?.mapObjects { o -> parseStop(o) }.orEmpty()

    /** Every stop of the network, from `getAllStops` (different key spelling than the rest). */
    fun parseAllStops(body: String?): List<Stop> =
        parseArray(body)?.mapObjects { o ->
            Stop(
                stopCode = o.string("stop_code") ?: return@mapObjects null,
                stopId = o.string("stop_id"),
                descr = o.string("stop_descr") ?: o.string("stop_descr_eng").orEmpty(),
                descrEng = o.string("stop_descr_eng"),
                street = null,
                heading = o.intOrNull("stop_heading"),
                lat = o.doubleOrNull("stop_lat") ?: return@mapObjects null,
                lng = o.doubleOrNull("stop_lng") ?: return@mapObjects null,
                orderOnRoute = null,
                amea = false,
            )
        }.orEmpty()

    fun parseStopNameAndXY(body: String?): Stop? {
        val arr = parseArray(body) ?: return null
        if (arr.length() == 0) return null
        val o = arr.optJSONObject(0) ?: return null
        val code = o.string("stop_id") ?: return null
        val lat = o.doubleOrNull("stop_lat") ?: return null
        val lng = o.doubleOrNull("stop_lng") ?: return null
        return Stop(
            stopCode = code,
            stopId = code,
            descr = o.string("stop_descr") ?: o.string("stop_descr_matrix_eng").orEmpty(),
            descrEng = o.string("stop_descr_matrix_eng"),
            street = null,
            heading = o.intOrNull("stop_heading"),
            lat = lat,
            lng = lng,
            orderOnRoute = null,
            amea = false,
        )
    }

    fun parseStopArrivals(body: String?): List<StopArrival> =
        parseArray(body)?.mapObjects { o ->
            StopArrival(
                routeCode = o.string("route_code") ?: return@mapObjects null,
                vehNo = o.string("veh_code"),
                minutes = o.string("btime2"),
            )
        }.orEmpty()

    fun parseRoutesForStop(body: String?): List<RouteOnStop> {
        val list = parseArray(body)?.mapObjects { o ->
            RouteOnStop(
                routeCode = o.string("RouteCode") ?: return@mapObjects null,
                lineCode = o.string("LineCode") ?: return@mapObjects null,
                lineId = o.string("LineID") ?: o.string("LineCode")!!,
                descr = o.string("RouteDescr") ?: o.string("LineDescr").orEmpty(),
                descrEng = o.string("RouteDescrEng") ?: o.string("LineDescrEng"),
                hidden = o.string("hidden") == "1",
            )
        }.orEmpty()
        return list.distinctBy { it.routeCode }
    }
}
