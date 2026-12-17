package app.leviatan.data

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Un viaje programado tal como sale del GTFS (horas en segundos desde la medianoche del día). */
class RawTrip(
    val tripId: String,
    val routeId: String,
    val headsign: String,
    val shapeId: String?,
    val stops: List<String>,
    val arr: IntArray,
    val dep: IntArray,
)

/** Un punto del viaje: una dirección, tu ubicación o una parada. */
data class TripPoint(val name: String, val lat: Double, val lon: Double, val stopId: String? = null)

sealed interface Leg {
    val from: TripPoint
    val to: TripPoint
    /** Segundos desde la medianoche del día del viaje. */
    val start: Int
    val end: Int
}

data class WalkLeg(
    override val from: TripPoint,
    override val to: TripPoint,
    override val start: Int,
    override val end: Int,
    val meters: Int,
    /** Camino real por calles (si ya se pidió al servidor). */
    val path: WalkPath? = null,
) : Leg

data class BusLeg(
    override val from: TripPoint,
    override val to: TripPoint,
    override val start: Int,
    override val end: Int,
    val routeId: String,
    val headsign: String,
    val tripId: String,
    val shapeId: String?,
    /** Paradas por las que pasa, de la de subida a la de bajada (ambas incluidas). */
    val stopIds: List<String>,
    val times: List<Int>,
) : Leg

data class Journey(
    val legs: List<Leg>,
    /** Algún trasbordo queda demasiado justo andando por calles reales. */
    val tightTransfer: Boolean = false,
) {
    val depart: Int get() = legs.first().start
    val arrive: Int get() = legs.last().end
    val duration: Int get() = arrive - depart
    val buses: List<BusLeg> get() = legs.filterIsInstance<BusLeg>()
    val transfers: Int get() = (buses.size - 1).coerceAtLeast(0)
    val walkMeters: Int get() = legs.filterIsInstance<WalkLeg>().sumOf { it.meters }
    /** Firma para quitar duplicados: mismos buses y mismas paradas. */
    val signature: String get() = legs.joinToString("|") {
        when (it) {
            is BusLeg -> "${it.tripId}:${it.from.stopId}>${it.to.stopId}"
            is WalkLeg -> "w"
        }
    }
}

/**
 * Calcula rutas en el propio móvil con el algoritmo RAPTOR (por rondas: cada ronda
 * permite un bus más) sobre los horarios GTFS de un día.
 */
class Router(stops: List<Stop>, trips: List<RawTrip>) {

    private val stopIds: Array<String>
    private val stopName: Array<String>
    private val lat: DoubleArray
    private val lon: DoubleArray
    private val index: Map<String, Int>

    /** Viajes agrupados por secuencia de paradas idéntica (un "patrón"). */
    private class Pattern(
        val routeId: String,
        val stops: IntArray,
        val trips: Array<RawTrip>,
        val dep: Array<IntArray>,
        val arr: Array<IntArray>,
    )

    private val patterns: List<Pattern>
    /** Por parada: pares (patrón, posición) que pasan por ella. */
    private val stopPatterns: Array<IntArray>
    private val stopPatternPos: Array<IntArray>
    /** Trasbordos andando entre paradas cercanas. */
    private val transfers: Array<IntArray>
    private val transferSecs: Array<IntArray>

    init {
        val used = stops.filter { it.id.isNotEmpty() }
        stopIds = Array(used.size) { used[it].id }
        stopName = Array(used.size) { used[it].name }
        lat = DoubleArray(used.size) { used[it].lat }
        lon = DoubleArray(used.size) { used[it].lon }
        index = stopIds.withIndex().associate { it.value to it.index }

        val groups = LinkedHashMap<String, MutableList<RawTrip>>()
        for (t in trips) {
            if (t.stops.size < 2 || t.stops.any { it !in index }) continue
            groups.getOrPut(t.routeId + "#" + t.stops.joinToString(",")) { ArrayList() } += t
        }
        patterns = groups.values.map { list ->
            val sorted = list.sortedBy { it.dep[0] }
            Pattern(
                sorted[0].routeId,
                IntArray(sorted[0].stops.size) { index.getValue(sorted[0].stops[it]) },
                sorted.toTypedArray(),
                Array(sorted.size) { sorted[it].dep },
                Array(sorted.size) { sorted[it].arr },
            )
        }
        val pIdx = Array(stopIds.size) { ArrayList<Int>() }
        val pPos = Array(stopIds.size) { ArrayList<Int>() }
        patterns.forEachIndexed { p, pat -> pat.stops.forEachIndexed { pos, s -> pIdx[s] += p; pPos[s] += pos } }
        stopPatterns = Array(stopIds.size) { pIdx[it].toIntArray() }
        stopPatternPos = Array(stopIds.size) { pPos[it].toIntArray() }

        // Trasbordos a pie entre paradas a menos de TRANSFER_RADIUS.
        val order = stopIds.indices.sortedBy { lat[it] }
        val tr = Array(stopIds.size) { ArrayList<Int>() }
        val ts = Array(stopIds.size) { ArrayList<Int>() }
        val dLat = TRANSFER_RADIUS / 111_000.0
        for (a in order.indices) {
            val i = order[a]
            var b = a + 1
            while (b < order.size && lat[order[b]] - lat[i] <= dLat) {
                val j = order[b]
                val m = walkMeters(lat[i], lon[i], lat[j], lon[j])
                if (m <= TRANSFER_RADIUS) {
                    val s = walkSecs(m)
                    tr[i] += j; ts[i] += s; tr[j] += i; ts[j] += s
                }
                b++
            }
        }
        transfers = Array(stopIds.size) { tr[it].toIntArray() }
        transferSecs = Array(stopIds.size) { ts[it].toIntArray() }
    }

    val patternCount: Int get() = patterns.size

    /** Paradas a menos de [radius] metros andando de un punto, con los segundos a pie. */
    fun stopsNear(p: TripPoint, radius: Int): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        for (i in stopIds.indices) {
            val m = walkMeters(p.lat, p.lon, lat[i], lon[i])
            if (m <= radius && stopPatterns[i].isNotEmpty()) out += i to m
        }
        return out
    }

    /**
     * Rutas saliendo a partir de [time] (o llegando antes de [time] si [arriveBy]).
     * Devuelve varias opciones ordenadas por hora de llegada.
     */
    fun plan(
        origin: TripPoint,
        destination: TripPoint,
        time: Int,
        arriveBy: Boolean = false,
        options: Int = 6,
    ): List<Journey> {
        var radius = ACCESS_RADIUS
        var access = stopsNear(origin, radius)
        var egress = stopsNear(destination, radius)
        while ((access.isEmpty() || egress.isEmpty()) && radius < MAX_ACCESS_RADIUS) {
            radius += 500
            access = stopsNear(origin, radius)
            egress = stopsNear(destination, radius)
        }
        val directMeters = walkMeters(origin.lat, origin.lon, destination.lat, destination.lon)
        val found = LinkedHashMap<String, Journey>()

        if (access.isNotEmpty() && egress.isNotEmpty()) {
            // Varias pasadas, cada una saliendo un poco después de la mejor anterior.
            var t = if (arriveBy) time - ARRIVE_BY_WINDOW else time
            val limit = if (arriveBy) time else time + DEPART_WINDOW
            var guard = 0
            while (t <= limit && guard++ < 30) {
                val res = raptor(origin, destination, access, egress, t)
                if (res.isEmpty()) break
                res.forEach { j -> found.putIfAbsent(j.signature, j) }
                val firstBus = res.minOf { j -> j.buses.firstOrNull()?.start ?: Int.MAX_VALUE }
                if (firstBus == Int.MAX_VALUE) break
                // Siguiente pasada: justo después de esa salida.
                val walkFirst = res.first().legs.first().let { if (it is WalkLeg) it.end - it.start else 0 }
                t = maxOf(t + 60, firstBus - walkFirst + 60)
                if (!arriveBy && found.size >= options * 2) break
            }
        }

        var list = found.values.toList()
        // Ajustar la salida: sal de casa justo a tiempo para el primer bus.
        list = list.map(::leaveJustInTime)
        if (arriveBy) list = list.filter { it.arrive <= time }
        // Quitar opciones claramente peores (sale antes, llega después y con más trasbordos).
        // Si otra sale casi a la vez (hasta 3 min antes) y llega antes con los mismos o menos
        // trasbordos, esta sobra.
        list = list.filter { a ->
            list.none { b ->
                b !== a && b.depart >= a.depart - 3 * 60 && b.arrive <= a.arrive && b.transfers <= a.transfers &&
                    b.walkMeters <= a.walkMeters + 300 &&
                    (b.depart > a.depart || b.arrive < a.arrive || b.transfers < a.transfers || b.walkMeters < a.walkMeters)
            }
        }
        list = if (arriveBy) list.sortedByDescending { it.depart }.take(options).sortedBy { it.arrive }
        else list.sortedWith(compareBy<Journey> { it.arrive }.thenBy { it.transfers }).take(options)

        // Ir andando si está cerca o si no hay bus que compense.
        if (directMeters <= MAX_DIRECT_WALK) {
            val secs = walkSecs(directMeters)
            val start = if (arriveBy) time - secs else time
            val walk = Journey(listOf(WalkLeg(origin, destination, start, start + secs, directMeters)))
            val best = list.minOfOrNull { it.arrive } ?: Int.MAX_VALUE
            if (walk.arrive <= best + 5 * 60 || list.isEmpty() || directMeters <= 900) list = list + walk
        }
        return list
    }

    private fun leaveJustInTime(j: Journey): Journey {
        val first = j.legs.first()
        val bus = j.legs.getOrNull(1) as? BusLeg
        if (first !is WalkLeg || bus == null) return j
        val len = first.end - first.start
        val legs = j.legs.toMutableList()
        legs[0] = first.copy(start = bus.start - len - BOARD_MARGIN, end = bus.start - BOARD_MARGIN)
        return Journey(legs)
    }

    private fun raptor(
        origin: TripPoint,
        destination: TripPoint,
        access: List<Pair<Int, Int>>,
        egress: List<Pair<Int, Int>>,
        t0: Int,
    ): List<Journey> {
        val n = stopIds.size
        val rounds = MAX_BUSES + 1
        val tau = Array(rounds) { IntArray(n) { INF } }
        val best = IntArray(n) { INF }
        // Cómo se llegó: tipo (0 nada, 1 acceso a pie, 2 bus, 3 trasbordo a pie) y datos.
        val kind = Array(rounds) { ByteArray(n) }
        val pPat = Array(rounds) { IntArray(n) }
        val pTrip = Array(rounds) { IntArray(n) }
        val pFrom = Array(rounds) { IntArray(n) }
        val pTo = Array(rounds) { IntArray(n) }
        val egressSecs = IntArray(n) { -1 }
        for ((s, m) in egress) egressSecs[s] = walkSecs(m)
        val accessMeters = IntArray(n) { -1 }

        var marked = BooleanArray(n)
        for ((s, m) in access) {
            val a = t0 + walkSecs(m)
            if (a < tau[0][s]) {
                tau[0][s] = a; best[s] = a; kind[0][s] = 1; accessMeters[s] = m; marked[s] = true
            }
        }
        var targetBest = INF
        val queuePos = IntArray(patterns.size) { -1 }

        for (k in 1 until rounds) {
            System.arraycopy(tau[k - 1], 0, tau[k], 0, n)
            java.util.Arrays.fill(queuePos, -1)
            var any = false
            for (s in 0 until n) if (marked[s]) {
                val ps = stopPatterns[s]; val pp = stopPatternPos[s]
                for (x in ps.indices) {
                    val p = ps[x]
                    if (queuePos[p] == -1 || pp[x] < queuePos[p]) queuePos[p] = pp[x]
                    any = true
                }
            }
            if (!any) break
            val newly = BooleanArray(n)
            for (p in patterns.indices) {
                val startPos = queuePos[p]
                if (startPos < 0) continue
                val pat = patterns[p]
                var trip = -1
                var boardPos = -1
                for (i in startPos until pat.stops.size) {
                    val s = pat.stops[i]
                    if (trip >= 0) {
                        val a = pat.arr[trip][i]
                        if (a < best[s] && a < targetBest) {
                            tau[k][s] = a; best[s] = a
                            kind[k][s] = 2; pPat[k][s] = p; pTrip[k][s] = trip; pFrom[k][s] = boardPos; pTo[k][s] = i
                            newly[s] = true
                        }
                    }
                    val prev = tau[k - 1][s]
                    if (prev < INF) {
                        val ready = prev + if (k > 1 && kind[k - 1][s] != 3.toByte()) MIN_CHANGE else 0
                        if (trip < 0 || ready <= pat.dep[trip][i]) {
                            val t = earliestTrip(pat, i, ready)
                            if (t >= 0 && (trip < 0 || pat.dep[t][i] < pat.dep[trip][i])) { trip = t; boardPos = i }
                        }
                    }
                }
            }
            // Trasbordos a pie desde las paradas a las que se llegó en bus.
            val next = newly.copyOf()
            for (s in 0 until n) if (newly[s]) {
                val tr = transfers[s]; val ts = transferSecs[s]
                for (x in tr.indices) {
                    val u = tr[x]
                    val a = tau[k][s] + ts[x]
                    if (a < best[u] && a < targetBest) {
                        tau[k][u] = a; best[u] = a
                        kind[k][u] = 3; pFrom[k][u] = s
                        next[u] = true
                    }
                }
            }
            for ((e, _) in egress) {
                if (tau[k][e] < INF) targetBest = minOf(targetBest, tau[k][e] + egressSecs[e])
            }
            marked = next
        }

        // Una opción por número de buses (si mejora a la de menos buses).
        val out = ArrayList<Journey>()
        var bestArrival = INF
        for (k in 1 until rounds) {
            var bestE = -1
            var bestA = INF
            for ((e, _) in egress) {
                if (tau[k][e] >= INF || kind[k][e] == 0.toByte()) continue
                val a = tau[k][e] + egressSecs[e]
                if (a < bestA) { bestA = a; bestE = e }
            }
            if (bestE < 0 || bestA >= bestArrival) continue
            val j = rebuild(k, bestE, kind, pPat, pTrip, pFrom, pTo, tau, origin, destination, accessMeters, egress) ?: continue
            bestArrival = bestA
            out += j
        }
        return out
    }

    /** Viaje del patrón con la salida más temprana desde la posición [pos] a partir de [time]. */
    private fun earliestTrip(pat: Pattern, pos: Int, time: Int): Int {
        var bestT = -1
        var bestD = INF
        for (t in pat.dep.indices) {
            val d = pat.dep[t][pos]
            if (d in time until bestD) { bestD = d; bestT = t }
        }
        return bestT
    }

    private fun rebuild(
        kEnd: Int, eStop: Int,
        kind: Array<ByteArray>, pPat: Array<IntArray>, pTrip: Array<IntArray>,
        pFrom: Array<IntArray>, pTo: Array<IntArray>, tau: Array<IntArray>,
        origin: TripPoint, destination: TripPoint, accessMeters: IntArray,
        egress: List<Pair<Int, Int>>,
    ): Journey? {
        val legs = ArrayList<Leg>()
        var k = kEnd
        var s = eStop
        var guard = 0
        while (guard++ < 20) {
            when (kind[k][s].toInt()) {
                1 -> {
                    val m = accessMeters[s]
                    legs += WalkLeg(origin, point(s), tau[0][s] - walkSecs(m), tau[0][s], m)
                    break
                }
                2 -> {
                    val pat = patterns[pPat[k][s]]
                    val trip = pat.trips[pTrip[k][s]]
                    val from = pFrom[k][s]; val to = pTo[k][s]
                    val ids = (from..to).map { stopIds[pat.stops[it]] }
                    val times = (from..to).map { if (it == from) pat.dep[pTrip[k][s]][it] else pat.arr[pTrip[k][s]][it] }
                    legs += BusLeg(
                        point(pat.stops[from]), point(s), pat.dep[pTrip[k][s]][from], pat.arr[pTrip[k][s]][to],
                        pat.routeId, trip.headsign, trip.tripId, trip.shapeId, ids, times,
                    )
                    s = pat.stops[from]
                    k -= 1
                }
                3 -> {
                    val f = pFrom[k][s]
                    val m = walkMeters(lat[f], lon[f], lat[s], lon[s])
                    legs += WalkLeg(point(f), point(s), tau[k][f], tau[k][s], m)
                    s = f
                }
                else -> {
                    // Se llegó a esta parada en una ronda anterior.
                    if (k == 0) return null
                    k -= 1
                }
            }
        }
        legs.reverse()
        if (legs.isEmpty()) return null
        val eMeters = egress.first { it.first == eStop }.second
        val arrStop = legs.last().end
        legs += WalkLeg(point(eStop), destination, arrStop, arrStop + walkSecs(eMeters), eMeters)
        // Quita tramos a pie de 0 metros (sales desde una parada).
        return Journey(legs.filter { !(it is WalkLeg && it.meters < 15) }.ifEmpty { return null })
    }

    private fun point(i: Int) = TripPoint(stopName[i], lat[i], lon[i], stopIds[i])

    companion object {
        const val INF = Int.MAX_VALUE / 2
        const val MAX_BUSES = 3
        /** Metros que estás dispuesto a andar hasta la primera parada. */
        const val ACCESS_RADIUS = 900
        const val MAX_ACCESS_RADIUS = 2400
        const val TRANSFER_RADIUS = 350
        const val MAX_DIRECT_WALK = 3000
        const val MIN_CHANGE = 60
        const val BOARD_MARGIN = 60
        const val DEPART_WINDOW = 2 * 3600
        const val ARRIVE_BY_WINDOW = 90 * 60
        /** 4,5 km/h. */
        const val WALK_SPEED = 1.25

        /** Distancia andando aproximada: en línea recta × 1,3 por las calles. */
        fun walkMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
            val x = (lon2 - lon1) * cos(Math.toRadians((lat1 + lat2) / 2)) * 111_320.0
            val y = (lat2 - lat1) * 110_574.0
            return (sqrt(x * x + y * y) * 1.3).roundToInt()
        }

        fun walkSecs(meters: Int): Int = (meters / WALK_SPEED).roundToInt()
    }
}
