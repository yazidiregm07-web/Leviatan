package app.leviatan.data

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertsTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    @Test
    fun parsesTransportAlerts() {
        val list = Alerts.parseTransport(res("avisos_transporte.json"))
        assertEquals(3, list.size)
        val a = list.first { it.id == "4092" }
        assertEquals(listOf("C1", "N1", "N4"), a.lines)
        assertTrue(a.affectsLine("n1"))
        assertEquals(LocalDate.of(2026, 12, 25), a.to)
        // "PSA 4" -> "PSA4"
        assertTrue(list.any { "PSA4" in it.lines })
    }

    @Test
    fun parsesTrafficAlerts() {
        val list = Alerts.parseTraffic(res("avisos_trafico.geojson"))
        assertEquals(3, list.size)
        assertTrue(list.all { it.lat in 42.0..42.4 && it.lon in -8.9..-8.5 })
        assertEquals(LocalDate.of(2026, 9, 2), list[0].from)
    }

    @Test
    fun filtersActive() {
        val a = TransitAlert("1", "x", "", listOf("C1"), emptyList(), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 5))
        assertEquals(1, Alerts.activeTransport(listOf(a), LocalDate.of(2026, 1, 5)).size)
        assertEquals(0, Alerts.activeTransport(listOf(a), LocalDate.of(2026, 1, 6)).size)
    }

    @Test
    fun polylineDistance() {
        val p = Polyline(listOf(doubleArrayOf(42.0, -8.7), doubleArrayOf(42.0, -8.69)))
        assertTrue(p.distanceTo(42.0001, -8.695) in 9.0..13.0)
    }
}
