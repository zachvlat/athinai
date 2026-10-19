package com.zachvlat.athinai

import com.zachvlat.athinai.data.OasaParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parser tests against real OASA Telematics responses captured from the live API
 * (see `app/src/test/resources/oasa/`), plus the API's known failure shapes.
 */
class OasaParsersTest {

    private fun fixture(name: String): String =
        checkNotNull(javaClass.classLoader!!.getResourceAsStream("oasa/$name")) {
            "missing fixture oasa/$name"
        }.bufferedReader().readText()

    // ----------------------------------------------------------------- lines

    @Test
    fun `parses full webGetLines payload`() {
        val lines = OasaParsers.parseLines(fixture("act_webGetLines.json"))
        assertEquals(471, lines.size)
        val first = lines.first()
        assertEquals("1151", first.lineCode)
        assertEquals("021", first.lineId)
        assertTrue(first.descr.contains("ΚΑΝΙΓΓΟΣ"))
        assertEquals("PLATEIA KANIGKOS - GKIZI", first.descrEng)
        // Every line must have an id and a description — the UI keys off them.
        assertTrue(lines.all { it.lineCode.isNotBlank() && it.lineId.isNotBlank() && it.descr.isNotBlank() })
    }

    @Test
    fun `parses master line info keyed by lineCode`() {
        val info = OasaParsers.parseLineMasterInfo(fixture("act_webGetLinesWithMLInfo.json"))
        assertEquals(471, info.size)
        val entry = info["1151"]!!
        assertEquals("9", entry.mlCode)
        assertNotNull(entry.sdcCode)
        assertNull(info["nope"])
    }

    // ----------------------------------------------------------------- routes

    @Test
    fun `parses routes for a line`() {
        val routes = OasaParsers.parseRoutes(fixture("act_getRoutesForLine_p1_1354.json"))
        assertEquals(5, routes.size)
        val first = routes.first()
        assertEquals("3345", first.routeCode)
        assertEquals("01", first.routeId)
        assertTrue(first.active)
        assertTrue(first.descr.contains("ΠΕΙΡΑΙΑΣ"))
    }

    @Test
    fun `route details yield ordered path and stops`() {
        val details = OasaParsers.parseRouteDetails(
            fixture("act_webGetRoutesDetailsAndStops_p1_3345.json"),
            routeCode = "3345",
        )!!
        assertEquals("3345", details.routeCode)
        assertEquals(79, details.path.size)
        // routed_x is longitude, routed_y is latitude — Athens, not somewhere in the Indian Ocean.
        val p = details.path.first()
        assertTrue(p.lng in 23.0..24.5)
        assertTrue(p.lat in 37.5..38.5)
        assertEquals(46, details.stops.size)
        val stop = details.stops.first()
        assertEquals("10224", stop.stopCode)
        assertTrue(stop.descr.contains("ΠΕΙΡΑΙΑΣ"))
        assertEquals(186, stop.heading)
        assertEquals(1, stop.orderOnRoute)
        assertEquals(false, stop.amea)
    }

    // ------------------------------------------------------------------- bus

    @Test
    fun `parses bus location`() {
        val buses = OasaParsers.parseBusLocations(fixture("act_getBusLocation_p1_3345.json"))
        assertEquals(1, buses.size)
        val bus = buses.first()
        assertEquals("34484", bus.vehNo)
        assertEquals("3345", bus.routeCode)
        assertEquals(37.955909, bus.lat, 1e-6)
        assertEquals(23.649828, bus.lng, 1e-6)
        assertEquals(30, bus.heading)
        assertEquals("Oct 18 2026 12:09:02:000PM", bus.fixTime)
    }

    // -------------------------------------------------------------- schedule

    @Test
    fun `parses schedule day types`() {
        val days = OasaParsers.parseScheduleDays(fixture("act_getScheduleDaysMasterline_p1_1354.json"))
        assertEquals(3, days.size)
        assertEquals("54", days[0].sdcCode)
        assertEquals("WINTER DAILY", days[0].descrEng)
        assertTrue(days[0].descr.isNotBlank())
    }

    @Test
    fun `daily schedule uses sde_start1 for go and sde_start2 for come`() {
        val schedule = OasaParsers.parseSchedule(fixture("act_getDailySchedule_line_code_1354.json"))!!
        assertTrue(schedule.go.isNotEmpty())
        assertTrue(schedule.come.isNotEmpty())
        assertTrue(schedule.go.all { Regex("""\d{2}:\d{2}""").matches(it.time) })
        assertEquals("07:15", schedule.go.first().time)
        assertTrue(schedule.come.all { Regex("""\d{2}:\d{2}""").matches(it.time) })
        // Times are strictly increasing across the day.
        assertEquals(schedule.go.map { it.time }.sorted(), schedule.go.map { it.time })
    }

    @Test
    fun `sched lines payload parses with the same shape`() {
        val schedule = OasaParsers.parseSchedule(fixture("schedLines54.json"))!!
        assertTrue(schedule.go.isNotEmpty())
        assertTrue(schedule.come.isNotEmpty())
        assertEquals("05:45", schedule.go.first().time)
    }

    @Test
    fun `duplicate departures are collapsed`() {
        val schedule = OasaParsers.parseSchedule(
            """{"go":[{"sde_start1":"1900-01-01 06:00:00"},{"sde_start1":"1900-01-01 06:00:00"}],
               "come":[{"sde_start2":"1900-01-01 07:00:00"}]}"""
        )!!
        assertEquals(1, schedule.go.size)
        assertEquals(1, schedule.come.size)
    }

    // ----------------------------------------------------------------- stops

    @Test
    fun `parses the full stop list from getAllStops`() {
        val stops = OasaParsers.parseAllStops(
            """[{"stop_code":"61125","stop_descr":"ΑΦΕΤΗΡΙΑ","stop_descr_eng":"AFETHRIA",
                 "stop_id":"061125","stop_lng":"23.7235927","stop_lat":"37.9841147","stop_heading":"-1"},
                {"stop_code":"-2","stop_descr":"ΓΡΑΜΜΑΤΙΚΟ","stop_descr_eng":"GRAMMATIKO",
                 "stop_id":"00061","stop_lng":"23.965918","stop_lat":"38.202772","stop_heading":null},
                {"stop_code":"999","stop_descr":"ΧΩΡΙΣ ΣΥΝΤΕΤΑΓΜΕΝΕΣ","stop_lat":null,"stop_lng":null}]"""
        )
        // The stop without coordinates is dropped.
        assertEquals(2, stops.size)
        val first = stops[0]
        assertEquals("61125", first.stopCode)
        assertEquals("061125", first.stopId)
        assertEquals("ΑΦΕΤΗΡΙΑ", first.descr)
        assertEquals("AFETHRIA", first.descrEng)
        assertEquals(37.9841147, first.lat, 1e-7)
        assertEquals(23.7235927, first.lng, 1e-7)
        assertEquals(-1, first.heading)
        assertNull(stops[1].heading)
        assertEquals(38.202772, stops[1].lat, 1e-7)
    }

    @Test
    fun `parses stop arrivals`() {
        val arrivals = OasaParsers.parseStopArrivals(
            """[{"route_code":"3345","veh_code":"34484","btime2":"4"},
               {"route_code":"3477","veh_code":null,"btime2":"12"}]"""
        )
        assertEquals(2, arrivals.size)
        assertEquals("3345", arrivals[0].routeCode)
        assertEquals("34484", arrivals[0].vehNo)
        assertEquals("4", arrivals[0].minutes)
        assertNull(arrivals[1].vehNo)
    }

    @Test
    fun `routes for stop are deduped by routeCode`() {
        val routes = OasaParsers.parseRoutesForStop(
            """[{"RouteCode":"3345","LineCode":"1354","LineID":"803","RouteDescr":"A - B"},
               {"RouteCode":"3345","LineCode":"1354","LineID":"803","RouteDescr":"A - B"}]"""
        )
        assertEquals(1, routes.size)
        assertEquals("803", routes[0].lineId)
    }

    // ------------------------------------------------------------- fail-soft

    @Test
    fun `api failure shapes parse to empty`() {
        val shapes = listOf(null, "", "   ", "null", """{"error":"nothing requested"}""")
        for (shape in shapes) {
            assertTrue(OasaParsers.parseLines(shape).isEmpty())
            assertTrue(OasaParsers.parseRoutes(shape).isEmpty())
            assertTrue(OasaParsers.parseBusLocations(shape).isEmpty())
            assertTrue(OasaParsers.parseClosestStops(shape).isEmpty())
            assertTrue(OasaParsers.parseAllStops(shape).isEmpty())
            assertTrue(OasaParsers.parseStopArrivals(shape).isEmpty())
            assertTrue(OasaParsers.parseRoutesForStop(shape).isEmpty())
            assertNull(OasaParsers.parseRouteDetails(shape, "1"))
            assertNull(OasaParsers.parseStopNameAndXY(shape))
            assertTrue(OasaParsers.parseLineMasterInfo(shape).isEmpty())
            // An {"error": ...} object parses to a schedule with no departures.
            OasaParsers.parseSchedule(shape)?.let {
                assertTrue(it.go.isEmpty() && it.come.isEmpty())
            }
        }
    }

    @Test
    fun `bus entries without coordinates are skipped`() {
        val buses = OasaParsers.parseBusLocations(
            """[{"VEH_NO":"1","ROUTE_CODE":"2","CS_LAT":null,"CS_LNG":"23.5"}]"""
        )
        assertTrue(buses.isEmpty())
    }

    // ----------------------------------------------------------------- utils

    @Test
    fun `timeOf extracts HH colon mm`() {
        assertEquals("06:30", OasaParsers.timeOf("1900-01-01 06:30:00"))
        assertEquals("11:05", OasaParsers.timeOf("Jan  1 1900 11:05:00:000PM"))
        assertNull(OasaParsers.timeOf(null))
        assertNull(OasaParsers.timeOf(""))
        assertNull(OasaParsers.timeOf("garbage"))
    }
}
