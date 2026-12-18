package app.leviatan.data

import org.junit.Assert.assertEquals
import org.junit.Test

class QrStopsTest {
    @Test
    fun readsStopFromUrl() {
        assertEquals(1350, QrStops.candidates("https://example.org/parada?id=1350&x=2").first())
        assertEquals(6930, QrStops.candidates("P006930").first())
        val s = Stop("S", 1350, "Castrelos", 0.0, 0.0)
        assertEquals(s, QrStops.find("vitrasa 2026 parada 1350") { if (it == 1350) s else null })
    }
}
