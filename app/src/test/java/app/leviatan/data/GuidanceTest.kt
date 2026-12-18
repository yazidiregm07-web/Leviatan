package app.leviatan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidanceTest {
    // Cuatro paradas en línea recta hacia el este, separadas ~400 m.
    private val stops = (0..3).map { Stop("S$it", 100 + it, "Parada $it", 42.23, -8.72 + it * 0.005) }
    private fun stop(id: String) = stops.firstOrNull { it.id == id }
    private val origin = TripPoint("Casa", 42.235, -8.72)
    private val dest = TripPoint("Destino", 42.231, -8.705)
    private val p = { s: Stop -> TripPoint(s.name, s.lat, s.lon, s.id) }
    private val walk1 = WalkLeg(origin, p(stops[0]), 36_000, 36_400, 560)
    private val bus = BusLeg(p(stops[0]), p(stops[3]), 36_600, 37_200, "R1", "Final", "T1", null, stops.map { it.id }, listOf(36_600, 36_800, 37_000, 37_200))
    private val walk2 = WalkLeg(p(stops[3]), dest, 37_200, 37_300, 100)
    private val j = Journey(listOf(walk1, bus, walk2))

    private fun at(lat: Double, lon: Double, now: Int) =
        GuidanceEngine.compute(j, lat, lon, now, lineName = { "10" }, stopOf = ::stop)

    @Test
    fun earlierBusDetectedByMotion() {
        // 20 min antes del bus previsto, pero vas a 8 m/s encima de su recorrido, pasada la parada 1.
        val g = GuidanceEngine.compute(j, stops[1].lat, stops[1].lon + 0.0005, 36_600 - 1200, lineName = { "10" }, stopOf = ::stop, speedMps = 8f)
        assertEquals(GuidanceKind.ON_BUS, g.kind)
        // Parado en un semáforo: sigue en el bus porque ya te habíamos visto subir.
        val still = GuidanceEngine.compute(j, stops[1].lat, stops[1].lon + 0.0005, 36_600 - 1180, lineName = { "10" }, stopOf = ::stop, speedMps = 0f, boardedLeg = 1)
        assertEquals(GuidanceKind.ON_BUS, still.kind)
    }

    @Test
    fun walkingToFirstStop() {
        val g = at(origin.lat, origin.lon, 36_000)
        assertEquals(GuidanceKind.WALK, g.kind)
        assertTrue(g.title.contains("Parada 0"))
    }

    @Test
    fun waitingAtStop() {
        val g = at(stops[0].lat, stops[0].lon, 36_450)
        assertEquals(GuidanceKind.WAIT, g.kind)
        assertTrue(g.title.contains("10"))
    }

    @Test
    fun onBusThenAlightNext() {
        assertEquals(GuidanceKind.ON_BUS, at(stops[1].lat, stops[1].lon, 36_800).kind)
        val g = at(stops[2].lat, stops[2].lon, 37_000)
        assertEquals(GuidanceKind.ALIGHT_NEXT, g.kind)
        assertTrue(g.progress in 0.5f..1f)
    }

    @Test
    fun arrived() {
        assertEquals(GuidanceKind.ARRIVED, at(dest.lat, dest.lon, 37_300).kind)
    }
}

class LeaveAtTest {
    @Test
    fun saysWhenToLeave() {
        val g = Guidance("Camina a Castrelos", "", GuidanceKind.WALK, 0, 0f, 24)
        val r = GuidanceEngine.leaveAt(g, 13 * 3600 + 28 * 60, 10 * 60, "17", "Castrelos 121")
        assertEquals(GuidanceKind.LEAVE_AT, r.kind)
        // 10 min de bus - 20 s andando - 1 min de margen -> salir hacia las 13:36
        assertEquals("Sal a las 13:36", r.title)
        assertTrue(r.detail.contains("pasa en 10 min"))
    }

    @Test
    fun atTheStopJustWait() {
        val g = Guidance("Espera el 17", "", GuidanceKind.WAIT, 1, 0f, 0)
        assertEquals(GuidanceKind.WAIT, GuidanceEngine.leaveAt(g, 0, 10 * 60, "17", "X").kind)
    }

    @Test
    fun noLeaveTimeWhenTight() {
        val g = Guidance("Camina", "", GuidanceKind.WALK, 0, 0f, 600)
        assertEquals(GuidanceKind.WALK, GuidanceEngine.leaveAt(g, 0, 9 * 60, "10", "X").kind)
    }
}

class BusPredictorTest {
    private val track = Polyline(listOf(doubleArrayOf(42.23, -8.72), doubleArrayOf(42.24, -8.72)))

    @Test
    fun movesTowardsStopWithoutPassingIt() {
        val sp = BusPredictor.etaSpeed(600, 2) // 600 m en 2,5 min -> 4 m/s
        assertEquals(4.0, sp, 0.01)
        val b = BusPosition(0.0, 0.0, "10", "X", 2, along = 500.0, track = track, limit = 1100.0, speed = sp, at = 0)
        assertEquals(620.0, BusPredictor.predict(b, 30_000), 0.5)
        assertEquals(860.0, BusPredictor.predict(b, 10_000_000), 0.5) // como mucho 90 s sin lectura nueva
        assertEquals(600.0, BusPredictor.predict(b.copy(limit = 600.0), 60_000), 0.5)
    }

    @Test
    fun blendsObservedSpeedAndNeverJumpsBack() {
        assertEquals(0.55 * 4 + 0.45 * 6, BusPredictor.blend(4.0, 100.0, 0, 280.0, 30_000), 0.01)
        assertEquals(4.0, BusPredictor.blend(4.0, 100.0, 0, 90.0, 30_000), 0.01) // retroceso: se ignora
        assertEquals(500.0, BusPredictor.smooth(500.0, 420.0), 0.01)
    }
}
