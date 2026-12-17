package app.leviatan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class RouterTest {

    private fun stop(id: String, lat: Double, lon: Double) = Stop(id, id.hashCode() and 0xFFFF, "Parada $id", lat, lon)

    private fun trip(id: String, route: String, stops: List<String>, start: Int, step: Int = 120) = RawTrip(
        id, route, "Destino $route", null, stops,
        IntArray(stops.size) { start + it * step }, IntArray(stops.size) { start + it * step },
    )

    // Paradas en línea, ~550 m entre cada una (0,005° de latitud).
    private val stops = (0..9).map { stop("S$it", 42.20 + it * 0.005, -8.70) } +
        listOf(stop("X1", 42.215, -8.66), stop("X2", 42.215, -8.62))

    @Test
    fun directBus() {
        val r = Router(stops, listOf(trip("t1", "A", (0..9).map { "S$it" }, 8 * 3600)))
        val o = TripPoint("Origen", 42.2001, -8.7001)
        val d = TripPoint("Destino", 42.2449, -8.7001)
        val res = r.plan(o, d, 8 * 3600 - 600)
        val bus = res.first { it.buses.isNotEmpty() }
        assertEquals(1, bus.buses.size)
        assertEquals("S0", bus.buses[0].from.stopId)
        assertEquals("S9", bus.buses[0].to.stopId)
    }

    @Test
    fun transferBetweenLines() {
        val a = trip("a1", "A", listOf("S0", "S1", "S2", "S3"), 8 * 3600)
        // La línea B sale de S3 hacia el este.
        val b = trip("b1", "B", listOf("S3", "X1", "X2"), 8 * 3600 + 900, step = 300)
        val r = Router(stops, listOf(a, b))
        val res = r.plan(TripPoint("O", 42.2, -8.7), TripPoint("D", 42.215, -8.62), 8 * 3600 - 300)
        val j = res.first { it.buses.size == 2 }
        assertEquals(listOf("A", "B"), j.buses.map { it.routeId })
        assertEquals(1, j.transfers)
        assertTrue(j.arrive >= 8 * 3600 + 900 + 600)
    }

    @Test
    fun arriveByPicksLatestDeparture() {
        val trips = (0..5).map { trip("t$it", "A", (0..9).map { s -> "S$s" }, 7 * 3600 + it * 900) }
        val r = Router(stops, trips)
        val deadline = 8 * 3600 + 1200
        val res = r.plan(TripPoint("O", 42.2, -8.7), TripPoint("D", 42.245, -8.7), deadline, arriveBy = true)
        val buses = res.filter { it.buses.isNotEmpty() }
        assertTrue(buses.isNotEmpty())
        assertTrue(buses.all { it.arrive <= deadline })
        // La última salida que llega a tiempo es la de las 8:00 (llega 8:18 + andar).
        assertEquals("t4", buses.maxBy { it.depart }.buses[0].tripId)
    }

    /** Prueba con el GTFS real si está descargado en /tmp/gtfs (no se ejecuta en CI). */
    @Test
    fun realGtfsSmoke() {
        val dir = File("/tmp/gtfs")
        assumeTrue(File(dir, "stop_times.txt").exists())
        fun csv(name: String) = CsvReader(File(dir, name).bufferedReader())
        val stopsCsv = csv("stops.txt")
        val sId = stopsCsv.index("stop_id"); val sName = stopsCsv.index("stop_name")
        val sLat = stopsCsv.index("stop_lat"); val sLon = stopsCsv.index("stop_lon")
        val all = ArrayList<Stop>()
        stopsCsv.forEachRow { all += Stop(it[sId], 0, it[sName], it[sLat].toDouble(), it[sLon].toDouble()) }
        val cal = csv("calendar_dates.txt")
        val dates = HashMap<String, MutableSet<String>>()
        cal.forEachRow { dates.getOrPut(it[1]) { HashSet() } += it[0] }
        val day = dates.keys.min()
        val services = dates.getValue(day)
        val tripsCsv = csv("trips.txt")
        val tr = HashMap<String, List<String>>()
        tripsCsv.forEachRow { if (it[1] in services) tr[it[2]] = listOf(it[0], it[3], it[6]) }
        val st = csv("stop_times.txt")
        val rows = HashMap<String, MutableList<Triple<Int, String, Int>>>()
        st.forEachRow {
            if (it[0] in tr) rows.getOrPut(it[0]) { ArrayList() } += Triple(it[4].toInt(), it[3], parseGtfsTime(it[2]))
        }
        val trips = rows.map { (id, list) ->
            val l = list.sortedBy { it.first }
            val info = tr.getValue(id)
            RawTrip(id, info[0], info[1], info[2], l.map { it.second }, IntArray(l.size) { l[it].third }, IntArray(l.size) { l[it].third })
        }
        val t0 = System.currentTimeMillis()
        val router = Router(all, trips)
        val built = System.currentTimeMillis() - t0
        // Praza de América -> Rúa do Pereiro (Teis) a las 9:00.
        val o = TripPoint("Praza de América", 42.2232, -8.7303)
        val d = TripPoint("Rúa do Pereiro 66", 42.2479, -8.6962)
        val t1 = System.currentTimeMillis()
        val res = router.plan(o, d, 9 * 3600)
        val took = System.currentTimeMillis() - t1
        println("día $day: ${trips.size} viajes, ${router.patternCount} patrones, construido en $built ms, ruta en $took ms")
        res.forEach { j ->
            println("  ${hm(j.depart)}→${hm(j.arrive)} (${j.duration / 60} min, ${j.transfers} trasb., ${j.walkMeters} m a pie)")
            j.legs.forEach { l ->
                when (l) {
                    is WalkLeg -> println("     a pie ${l.meters} m: ${l.from.name} → ${l.to.name} ${hm(l.start)}-${hm(l.end)}")
                    is BusLeg -> println("     bus ${l.routeId} (${l.headsign}) ${l.from.name} ${hm(l.start)} → ${l.to.name} ${hm(l.end)}, ${l.stopIds.size - 1} paradas")
                }
            }
        }
        val arrive = router.plan(o, d, 9 * 3600, arriveBy = true)
        println("llegar antes de las 9:00: " + arrive.joinToString { "${hm(it.depart)}→${hm(it.arrive)}" })
        assertTrue(res.any { it.buses.isNotEmpty() })
        assertTrue(arrive.all { it.arrive <= 9 * 3600 })
    }

    private fun hm(s: Int) = "%02d:%02d".format(s / 3600, s % 3600 / 60)
}

class GeocoderLiveTest {
    /** Solo con LEVIATAN_LIVE=1 (consulta los buscadores de verdad). */
    @Test
    fun liveSearch() {
        assumeTrue(System.getenv("LEVIATAN_LIVE") == "1")
        val g = Geocoder()
        for (q in listOf("rua Pereiro 66", "Avenida de Castelao 12", "praza america", "vialia", "Gran Via 100", "Hospital Alvaro Cunqueiro")) {
            val res = kotlinx.coroutines.runBlocking { runCatching { g.search(q) } }
            println("== $q")
            res.getOrNull()?.forEach { println("   ${it.label} · ${it.subtitle} (${"%.5f".format(it.lat)}, ${"%.5f".format(it.lon)})") }
                ?: println("   ERROR ${res.exceptionOrNull()}")
        }
    }
}
