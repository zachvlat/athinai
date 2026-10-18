package com.zachvlat.athinai.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Small geo/time helpers. */
object GeoTime {

    /** Great-circle distance in meters. */
    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    private val fixFormat = SimpleDateFormat("MMM d yyyy hh:mm:ss a", Locale.ENGLISH).apply {
        timeZone = TimeZone.getTimeZone("Europe/Athens")
    }

    /**
     * Age in seconds of a `CS_DATE` value like "Oct 18 2026 12:09:02:000PM".
     * The API writes times in Athens local time regardless of the device time zone,
     * so they are parsed with the Europe/Athens zone explicitly.
     */
    fun busFixAgeSeconds(csDate: String?, nowMs: Long = System.currentTimeMillis()): Long? {
        if (csDate.isNullOrBlank()) return null
        val cleaned = csDate.trim()
            .replace(Regex("""(\d{2}:\d{2}:\d{2}):\d+"""), "$1 ")
        val date = try {
            fixFormat.parse(cleaned)
        } catch (_: Exception) {
            return null
        } ?: return null
        return ((nowMs - date.time) / 1000).coerceIn(0L, 7L * 24 * 3600)
    }
}
