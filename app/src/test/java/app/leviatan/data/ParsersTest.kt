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
               "properties":{"street":"Rúa do Pereiro","housenumber":"12","city":"Vigo","type":"house","osm_key":"place"}},
              {"type":"Feature","geometry":{"type":"Point","coordinates":[-8.7120,42.2370]},
               "properties":{"name":"Praza de España","city":"Vigo","district":"Vigo","type":"street","osm_key":"highway"}}
            ]}
        """.trimIndent()
        val places = Geocoder.parsePhoton(json).map(Geocoder::toPlace)
        assertEquals(2, places.size)
        assertEquals("Rúa do Pereiro 12", places[0].label)
        assertEquals("Vigo", places[0].subtitle)
        assertEquals(42.2301, places[0].lat, 1e-6)
        assertEquals(-8.7206, places[0].lon, 1e-6)
        assertEquals("Praza de España", places[1].label)
    }

    @Test
    fun parsesQueryWithNumber() {
        val q = Geocoder.parseQuery("rua Pereiro 66")
        assertEquals(listOf("pereiro"), q.words)
        assertEquals("66", q.number)
        assertEquals(false, q.hasCity)
        assertEquals("12b", Geocoder.parseQuery("Avda. de Castelao 12B, Vigo").number)
        assertEquals(true, Geocoder.parseQuery("Avda. de Castelao 12B, Vigo").hasCity)
    }

    @Test
    fun ranksRealAddressFirst() {
        val q = Geocoder.parseQuery("rua Pereiro 66")
        val person = GeoCandidate("", "", "María del Rosario Pereiro Moscoso", "Vigo", "", 42.23, -8.72, "poi", "photon")
        val parish = GeoCandidate("", "", "Pereiró", "Ourense", "", 42.3, -7.9, "place", "photon")
        val street = GeoCandidate("Rúa do Pereiro", "", "", "Vigo", "", 42.247, -8.696, "street", "photon")
        val house = GeoCandidate("Rúa Pereiro", "66", "", "Vigo", "", 42.2479, -8.6962, "house", "carto")
        val res = Geocoder.rank(q, listOf(person, parish, street, house), 8)
        assertEquals("Rúa Pereiro 66", res[0].label)
        assertEquals("Rúa do Pereiro", res[1].label)
        assertEquals(false, res.any { it.label.startsWith("Pereiró") })
    }

    @Test
    fun cartoCiudadCandidate() {
        val o = org.json.JSONObject(
            """{"id":"1","muni":"VIGO","type":"portal","address":"PEREIRO","tip_via":"RUA","lat":42.2479,"lng":-8.6962,"portalNumber":66}""",
        )
        val p = Geocoder.toPlace(Geocoder.cartoCandidate(o)!!)
        assertEquals("Rúa Pereiro 66", p.label)
        assertEquals("Vigo", p.subtitle)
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

    @Test
    fun parsesWalkingRoute() {
        val json = """{"code":"Ok","routes":[{"distance":120.4,"duration":96.3,
            "geometry":{"coordinates":[[-8.73,42.22],[-8.731,42.221]],"type":"LineString"},
            "legs":[{"steps":[
              {"distance":80,"name":"Rúa de Urzaiz","maneuver":{"type":"depart","modifier":"right","location":[-8.73,42.22]}},
              {"distance":40,"name":"","maneuver":{"type":"turn","modifier":"left","location":[-8.7305,42.2205]}},
              {"distance":0,"name":"","maneuver":{"type":"arrive","location":[-8.731,42.221]}}]}]}]}"""
        val w = Walking.parse(json)!!
        assertEquals(120, w.meters)
        assertEquals(2, w.points.size)
        assertEquals(42.22, w.points[0][0], 1e-9)
        assertEquals("Gira a la izquierda", w.steps[1].text)
        assertEquals("Has llegado", w.steps[2].text)
        assertEquals("Sal por Rúa de Urzaiz hacia la derecha", w.steps[0].text)
    }
}
