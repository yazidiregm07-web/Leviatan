package app.leviatan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParsersTest {

    @Test
    fun parsesPhotonAddress() {
        val json = """
            {"type":"FeatureCollection","features":[
              {"type":"Feature","geometry":{"type":"Point","coordinates":[-8.7206,42.2301]},
               "properties":{"street":"Rúa do Pereiro","housenumber":"12","city":"Vigo","osm_key":"place"}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[-8.7120,42.2370]},
               "properties":{"name":"Praza de España","city":"Vigo","district":"Vigo"}}
            ]}
        """.trimIndent()
        val places = Geocoder.parse(json)
        assertEquals(2, places.size)
        assertEquals("Rúa do Pereiro 12", places[0].label)
        assertEquals("Vigo", places[0].subtitle)
        assertEquals(42.2301, places[0].lat, 1e-6)
        assertEquals(-8.7206, places[0].lon, 1e-6)
        assertEquals("Praza de España", places[1].label)
    }

    @Test
    fun placeRoundTrip() {
        val p = Place("Rúa do Pereiro 12", 42.23, -8.72, "Vigo")
        assertEquals(p, Place.decode(p.encode()))
        assertNull(Place.decode("3493"))
    }

    @Test
    fun parsesLiveArrivals() {
        val json = """{"parada":[{"stop_vitrasa":6930}],"estimaciones":[
            {"minutos":15,"ruta":"PRAZA AMÉRICA","linea":"C1","metros":1294},
            {"minutos":5,"ruta":"PRAZA  AMÉRICA","linea":"C1 ","metros":252}]}"""
        val list = LiveApi.parse(json)
        assertEquals(listOf(5, 15), list.map { it.minutes })
        assertEquals("C1", list[0].line)
        assertEquals("PRAZA AMÉRICA", list[0].headsign)
    }

    @Test
    fun decodesLatin1() {
        val bytes = "Praza de América".toByteArray(Charsets.ISO_8859_1)
        assertEquals("Praza de América", LiveApi.decode(bytes))
    }

    @Test
    fun polylinePointAt() {
        val line = Polyline(listOf(doubleArrayOf(42.0, -8.0), doubleArrayOf(42.01, -8.0)))
        val mid = line.pointAt(line.length / 2)
        assertEquals(42.005, mid[0], 1e-6)
        assertEquals(line.length, line.locate(42.01, -8.0), 1e-6)
    }
}
