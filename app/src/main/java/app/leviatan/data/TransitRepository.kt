package app.leviatan.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Todo lo que la app sabe de paradas, líneas y horarios. */
class TransitRepository(
    private val store: GtfsStore,
    private val live: LiveApi,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
    /** true si la conexión actual es de datos móviles (o de pago). */
    private val isMetered: () -> Boolean = { false },
) {

    private val _status = MutableStateFlow(DataStatus(loaded = store.isLoaded))
    val status: StateFlow<DataStatus> = _status.asStateFlow()

    private val _stops = MutableStateFlow<List<Stop>>(emptyList())
    val stops: StateFlow<List<Stop>> = _stops.asStateFlow()

    private val _lines = MutableStateFlow<List<LineInfo>>(emptyList())
    /** Líneas con viajes, ordenadas (C1, C3…, números, letras). */
    val lines: StateFlow<List<LineInfo>> = _lines.asStateFlow()

    private val liveCache = java.util.concurrent.ConcurrentHashMap<String, CachedLive>()

    @Volatile private var stopsById: Map<String, Stop> = emptyMap()
    @Volatile private var linesById: Map<String, Line> = emptyMap()
    @Volatile private var linesByShort: Map<String, Line> = emptyMap()
    @Volatile private var linesOfStop: Map<String, List<Line>> = emptyMap()
    @Volatile private var searchIndex: List<Pair<Stop, String>> = emptyList()

    private val updateMutex = Mutex()

    init {
        scope.launch(Dispatchers.IO) {
            loadMemory()
            // Prepara el planificador de hoy para que "¿A dónde vas?" responda al momento.
            launch(Dispatchers.Default) { runCatching { routerFor(today()) } }
            refreshIfNeeded(force = false)
        }
    }

    private fun loadMemory() {
        val all = store.allStops().sortedBy { it.number }
        val lines = store.allLines()
        linesById = lines.associateBy { it.id }
        linesByShort = lines.groupBy { it.shortName.uppercase() }.mapValues { (_, v) -> v.first() }
        linesOfStop = store.stopLines().mapValues { (_, ids) ->
            ids.mapNotNull { linesById[it] }.distinctBy { it.shortName }.sortedWith(lineOrder)
        }
        val heads = store.lineHeadsigns()
        _lines.value = lines.filter { heads.containsKey(it.id) }
            .distinctBy { it.shortName.uppercase() }
            .sortedWith(lineOrder)
            .map { LineInfo(it, heads[it.id].orEmpty()) }
        stopsById = all.associateBy { it.id }
        searchIndex = all.map { it to normalize(it.name) }
        _stops.value = all
        availableDates = store.serviceDates().mapNotNull { runCatching { LocalDate.parse(it.toString(), DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull() }.sorted()
        _status.update { it.copy(loaded = all.isNotEmpty(), validUntil = store.lastServiceDate()) }
    }

    // ------------------------------------------------------------ actualización

    /** Descarga el GTFS si hace falta. Con [force] lo comprueba siempre. */
    fun refresh(force: Boolean) {
        scope.launch(Dispatchers.IO) { refreshIfNeeded(force) }
    }

    private suspend fun refreshIfNeeded(force: Boolean) = updateMutex.withLock {
        val now = System.currentTimeMillis()
        val sinceCheck = now - prefs.gtfsLastCheck
        val validUntil = store.lastServiceDate()
        val tomorrow = today().plusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
        val needed = force || !store.isLoaded || !store.isCurrentSchema ||
            sinceCheck > 6 * HOUR ||
            (validUntil != null && validUntil < tomorrow && sinceCheck > HOUR)
        if (!needed) return@withLock
        // Con datos móviles solo descargamos si los horarios ya no cubren hoy.
        val todayInt = today().format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
        if (!force && store.isLoaded && store.isCurrentSchema && validUntil != null && validUntil >= todayInt && isMetered()) return@withLock

        _status.update { it.copy(updating = true, error = null) }
        try {
            val conn = (URL(GTFS_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 60000
                if (store.isLoaded && store.isCurrentSchema) prefs.gtfsLastModified?.let { setRequestProperty("If-Modified-Since", it) }
            }
            try {
                when (conn.responseCode) {
                    HttpURLConnection.HTTP_NOT_MODIFIED -> Unit
                    HttpURLConnection.HTTP_OK -> {
                        conn.inputStream.use { store.importZip(it) }
                        prefs.gtfsLastModified = conn.getHeaderField("Last-Modified")
                        loadMemory()
                        // Horario nuevo: el planificador se rehace con los viajes nuevos.
                        routerCache = null
                        scope.launch(Dispatchers.Default) { runCatching { routerFor(today()) } }
                    }
                    else -> error("El servidor respondió ${conn.responseCode}")
                }
            } finally {
                conn.disconnect()
            }
            prefs.gtfsLastCheck = now
            _status.update { it.copy(updating = false, error = null) }
        } catch (e: Exception) {
            _status.update {
                it.copy(updating = false, error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    // ------------------------------------------------------------ días con horario

    @Volatile private var availableDates: List<LocalDate> = emptyList()

    /**
     * Día del GTFS que se usa para [date]. Vitrasa a veces publica el horario empezando
     * mañana (sin el día de hoy): entonces se usa el día publicado más parecido
     * (mismo tipo: laborable, sábado o domingo; evitando Nochebuena, Nochevieja y Reyes).
     */
    fun effectiveDate(date: LocalDate): LocalDate {
        val av = availableDates
        if (av.isEmpty() || date in av) return date
        fun type(d: LocalDate) = when (d.dayOfWeek) {
            java.time.DayOfWeek.SATURDAY -> 1
            java.time.DayOfWeek.SUNDAY -> 2
            else -> 0
        }
        fun special(d: LocalDate) = (d.monthValue == 12 && (d.dayOfMonth == 24 || d.dayOfMonth == 31)) ||
            (d.monthValue == 1 && d.dayOfMonth == 5)
        fun dist(d: LocalDate) = kotlin.math.abs(d.toEpochDay() - date.toEpochDay())
        val sameType = av.filter { type(it) == type(date) }
        return sameType.filter { !special(it) || special(date) }.minByOrNull(::dist)
            ?: sameType.minByOrNull(::dist)
            ?: av.minBy(::dist)
    }

    /** true si para [date] se usa el horario de otro día (estimado). */
    fun isEstimatedDate(date: LocalDate): Boolean = availableDates.isNotEmpty() && date !in availableDates

    // ------------------------------------------------------------ consultas

    fun stop(id: String): Stop? = stopsById[id]

    fun stopByNumber(number: Int): Stop? = _stops.value.firstOrNull { it.number == number }

    fun linesAt(stopId: String): List<Line> = linesOfStop[stopId].orEmpty()

    /** Línea por su route_id del GTFS. */
    fun lineOfRoute(routeId: String): Line? = linesById[routeId]

    fun line(shortName: String): Line? = linesByShort[shortName.trim().uppercase()]

    suspend fun liveArrivals(stop: Stop): List<LiveArrival> =
        live.arrivals(stop.number).also { liveCache[stop.id] = CachedLive(it, System.currentTimeMillis()) }

    /** Último directo guardado de una parada (para enseñarlo al instante o sin cobertura). */
    fun cachedLive(stopId: String): CachedLive? = liveCache[stopId]

    fun lineById(routeId: String): LineInfo? = _lines.value.firstOrNull { it.line.id == routeId }

    suspend fun lineStops(routeId: String, direction: Int): List<Stop> = withContext(Dispatchers.IO) {
        store.lineStopIds(routeId, direction).mapNotNull { stopsById[it] }
    }

    suspend fun busiestStop(routeId: String, direction: Int): String? =
        withContext(Dispatchers.IO) { store.busiestStopId(routeId, direction) }

    /** Horas de paso (segundos desde medianoche) de una línea por una parada en [date]. */
    suspend fun lineTimes(routeId: String, direction: Int, stopId: String, date: LocalDate): List<Int> =
        withContext(Dispatchers.IO) { store.lineTimesAtStop(routeId, direction, stopId, effectiveDate(date).toInt()) }

    /** Días con horario cargado. */
    suspend fun serviceDates(): List<LocalDate> = withContext(Dispatchers.IO) {
        // Hoy siempre está (si falta en el GTFS se usa un día equivalente).
        val av = availableDates
        if (av.isEmpty()) av else (av + today()).distinct().sorted()
    }

    /** Todas las salidas de una parada en un día, de 00:00 a 23:59 (incluye las de madrugada del día anterior). */
    suspend fun stopDay(stop: Stop, date: LocalDate): List<ScheduledDeparture> = withContext(Dispatchers.IO) {
        store.departures(
            stopId = stop.id,
            date = effectiveDate(date).toInt(),
            yesterday = effectiveDate(date.minusDays(1)).toInt(),
            fromSec = 0,
            toSec = 86_399,
            limit = 5000,
        )
    }

    // ------------------------------------------------------------ recorridos y buses

    private val shapeCache = java.util.concurrent.ConcurrentHashMap<String, Polyline>()

    private fun polyline(shapeId: String): Polyline? =
        shapeCache[shapeId] ?: store.shape(shapeId).takeIf { it.size >= 2 }?.let { Polyline(it) }?.also { shapeCache[shapeId] = it }

    /** Recorrido principal de una línea y sentido. */
    suspend fun lineShape(routeId: String, direction: Int): RouteShape? = withContext(Dispatchers.IO) {
        val color = linesById[routeId]?.color ?: 0xFF5E717C
        store.mainShapeId(routeId, direction)?.let(::polyline)?.let { RouteShape(it.points, color) }
    }

    /**
     * Coloca sobre su recorrido los buses que llegan a [stop], retrocediendo desde la parada
     * los metros que da el directo. Devuelve los buses y los recorridos usados.
     */
    suspend fun approachingBuses(stop: Stop, arrivals: List<LiveArrival>): Pair<List<BusPosition>, List<RouteShape>> =
        withContext(Dispatchers.IO) {
            val buses = ArrayList<BusPosition>()
            val shapes = ArrayList<RouteShape>()
            for (a in arrivals.filter { it.meters >= 0 }) {
                val t = arrivalTrack(stop, a) ?: continue
                t.bus?.let { buses += it }
                if (t.approach.size >= 2) shapes += RouteShape(t.approach, t.color)
            }
            buses to shapes
        }

    @Volatile private var endpoints: Map<String, DoubleArray>? = null
    @Volatile private var shapeLines: Map<String, Set<String>>? = null

    /**
     * Sitúa en el mapa un bus del directo: retrocede por su recorrido los metros que faltan.
     * Si no caben (el bus aún hace el viaje anterior), sigue hacia atrás por el recorrido
     * de la misma línea que termina donde empieza este.
     */
    suspend fun arrivalTrack(stop: Stop, a: LiveArrival): ArrivalTrack? = withContext(Dispatchers.IO) {
        val candidates = store.shapesThroughStop(stop.id, a.line)
        val head = normalize(a.headsign)
        val pick = candidates.firstOrNull { (_, h, _) ->
            val n = normalize(h); n.isNotEmpty() && head.isNotEmpty() && (n.contains(head) || head.contains(n))
        } ?: candidates.firstOrNull() ?: return@withContext null
        val poly = polyline(pick.first) ?: return@withContext null
        val color = line(a.line)?.color ?: 0xFF5E717C
        val at = poly.locate(stop.lat, stop.lon)
        val ahead = buildList {
            add(poly.pointAt(at))
            for (i in poly.points.indices) if (poly.cumulative[i] > at) add(poly.points[i])
        }
        val next = store.shapeTripStops(pick.first).let { ids ->
            val i = ids.indexOf(stop.id)
            (if (i >= 0) ids.drop(i) else listOf(stop.id)).mapNotNull { stopsById[it] }
        }
        val meters = a.meters.coerceAtLeast(0).toDouble()
        var bus: BusPosition? = null
        val approach = ArrayList<DoubleArray>()
        if (at - meters >= -100) {
            val from = (at - meters).coerceAtLeast(0.0)
            val p = poly.pointAt(from)
            bus = BusPosition(
                p[0], p[1], a.line, a.headsign, a.minutes, from,
                track = poly, limit = at, speed = BusPredictor.etaSpeed(a.meters, a.minutes),
                key = "${a.line}|${a.headsign}|${a.minutes / 8}",
            )
            approach += p
            for (i in poly.points.indices) if (poly.cumulative[i] in from..at) approach += poly.points[i]
            approach += poly.pointAt(at)
        } else {
            val prev = previousShape(pick.first, a.line)
            val left = meters - at
            if (prev != null && left <= prev.length) {
                val from = prev.length - left
                val p = prev.pointAt(from)
                bus = BusPosition(p[0], p[1], a.line, a.headsign, a.minutes, -left)
                approach += p
                for (i in prev.points.indices) if (prev.cumulative[i] > from) approach += prev.points[i]
            }
            for (i in poly.points.indices) if (poly.cumulative[i] <= at) approach += poly.points[i]
            approach += poly.pointAt(at)
        }
        ArrivalTrack(bus, approach, ahead, color, next)
    }

    /** Recorrido de la misma línea (o de su pareja, C3i/C3d) que acaba donde empieza [shapeId]. */
    private fun previousShape(shapeId: String, lineShort: String): Polyline? {
        val ends = endpoints ?: store.shapeEndpoints().also { endpoints = it }
        val names = shapeLines ?: store.shapeLineNames().also { shapeLines = it }
        val start = ends[shapeId] ?: return null
        val wanted = lineShort.trim().uppercase()
        val family = wanted.takeWhile { it.isLetterOrDigit() }.trimEnd('I', 'D').ifEmpty { wanted }
        val near = ends.filter { (id, e) ->
            id != shapeId && distanceMeters(e[2], e[3], start[0], start[1]) < 400
        }.keys
        val best = near.firstOrNull { wanted in names[it].orEmpty() }
            ?: near.firstOrNull { id -> names[id].orEmpty().any { it.startsWith(family) } }
            ?: return null
        return polyline(best)
    }

    /**
     * Buses de una línea y sentido: pregunta el directo en varias paradas repartidas por el
     * recorrido y quita los que salen repetidos.
     */
    suspend fun lineBuses(routeId: String, direction: Int, stops: List<Stop>): List<BusPosition> = withContext(Dispatchers.IO) {
        val info = linesById[routeId] ?: return@withContext emptyList()
        val poly = store.mainShapeId(routeId, direction)?.let(::polyline) ?: return@withContext emptyList()
        if (stops.size < 2) return@withContext emptyList()
        val samples = (1..6).map { k -> stops[(stops.lastIndex * k / 6).coerceIn(1, stops.lastIndex)] }.distinctBy { it.id }
        val found = coroutineScope {
            samples.map { s ->
                async {
                    val arrivals = runCatching { live.arrivals(s.number) }.getOrDefault(emptyList())
                        .filter { it.line.equals(info.shortName, ignoreCase = true) && it.meters >= 0 }
                    val at = poly.locate(s.lat, s.lon)
                    arrivals.map { a ->
                        val d = at - a.meters
                        val p = poly.pointAt(d)
                        BusPosition(
                            p[0], p[1], a.line, a.headsign, a.minutes, d,
                            track = poly, limit = at, speed = BusPredictor.etaSpeed(a.meters, a.minutes),
                        )
                    }.filter { it.along >= -50 }
                }
            }.flatMap { it.await() }
        }
        // El mismo bus aparece en varias paradas: se queda uno por cada 350 m de recorrido.
        val out = ArrayList<BusPosition>()
        for (b in found.sortedBy { it.along }) {
            if (out.none { kotlin.math.abs(it.along - b.along) < 350 }) out += b
        }
        out.mapIndexed { i, b -> b.copy(key = "${b.line}|$i") }
    }

    private fun LocalDate.toInt(): Int = format(DateTimeFormatter.BASIC_ISO_DATE).toInt()

    // ------------------------------------------------------------ rutas (fase 3)

    private val routerMutex = Mutex()
    @Volatile private var routerCache: Pair<Int, Router>? = null

    /** Planificador con los viajes de [date] (y los de la víspera que pasan de medianoche). */
    private suspend fun routerFor(date: LocalDate): Router = routerMutex.withLock {
        val day = effectiveDate(date)
        val prev = effectiveDate(date.minusDays(1))
        val key = day.toInt() * 31 + prev.dayOfMonth
        routerCache?.takeIf { it.first == key }?.second ?: withContext(Dispatchers.Default) {
            val trips = store.tripsForDate(day.toInt()) +
                store.tripsForDate(prev.toInt(), offset = -86_400, minTime = 0)
            Router(_stops.value, trips)
        }.also { routerCache = key to it }
    }

    /** Rutas de [origin] a [destination] saliendo (o llegando antes de) [time] segundos del día [date]. */
    suspend fun planTrip(origin: TripPoint, destination: TripPoint, date: LocalDate, time: Int, arriveBy: Boolean): List<Journey> {
        val router = routerFor(date)
        return withContext(Dispatchers.Default) { router.plan(origin, destination, time, arriveBy) }
    }

    /**
     * Ajusta los tramos a pie con la distancia real por calles (OSRM): la salida de casa,
     * los trasbordos y la llegada. Si un trasbordo ya no da tiempo, lo marca.
     */
    suspend fun refineWalking(j: Journey, walking: Walking): Journey = coroutineScope {
        val paths = j.legs.map { leg ->
            async { (leg as? WalkLeg)?.let { walking.route(it.from.lat, it.from.lon, it.to.lat, it.to.lon) } }
        }.map { it.await() }
        var tight = false
        val legs = j.legs.toMutableList()
        for (i in legs.indices) {
            val w = legs[i] as? WalkLeg ?: continue
            val p = paths[i] ?: continue
            val secs = p.seconds.coerceAtLeast(30)
            legs[i] = when {
                // Primer tramo: sales justo a tiempo para el bus.
                i == 0 && legs.size > 1 -> w.copy(start = legs[1].start - secs - Router.BOARD_MARGIN, end = legs[1].start - Router.BOARD_MARGIN, meters = p.meters, path = p)
                // Último tramo: llegas cuando llegas andando.
                i == legs.lastIndex -> w.copy(end = w.start + secs, meters = p.meters, path = p)
                else -> {
                    val next = legs.getOrNull(i + 1)
                    if (next != null && w.start + secs > next.start) tight = true
                    w.copy(end = minOf(w.start + secs, next?.start ?: Int.MAX_VALUE), meters = p.meters, path = p)
                }
            }
        }
        if (legs.size == 1 && legs[0] is WalkLeg) {
            val w = legs[0] as WalkLeg
            paths[0]?.let { legs[0] = w.copy(end = w.start + it.seconds, meters = it.meters, path = it) }
        }
        Journey(legs, tight)
    }

    /** Trozo del recorrido de un bus entre dos paradas, para dibujarlo. */
    suspend fun legShape(leg: BusLeg): List<DoubleArray> = withContext(Dispatchers.IO) {
        val stopsOf = leg.stopIds.mapNotNull { stopsById[it] }
        val pl = leg.shapeId?.takeIf { it.isNotEmpty() }?.let(::polyline)
        if (pl == null || stopsOf.size < 2) return@withContext stopsOf.map { doubleArrayOf(it.lat, it.lon) }
        // Se avanza parada a parada para no confundirse en líneas que pasan dos veces por el mismo sitio.
        val a = pl.locate(stopsOf.first().lat, stopsOf.first().lon)
        var pos = a
        for (st in stopsOf.drop(1).dropLast(1)) pos = pl.locateAfter(st.lat, st.lon, pos)
        val b = pl.locateAfter(stopsOf.last().lat, stopsOf.last().lon, pos)
        if (b <= a) return@withContext stopsOf.map { doubleArrayOf(it.lat, it.lon) }
        buildList {
            add(pl.pointAt(a))
            for (i in pl.points.indices) if (pl.cumulative[i] > a && pl.cumulative[i] < b) add(pl.points[i])
            add(pl.pointAt(b))
        }
    }

    /** Salidas programadas desde ahora durante [minutes] minutos. */
    suspend fun scheduled(stop: Stop, minutes: Int = 90): List<ScheduledDeparture> = withContext(Dispatchers.IO) {
        val now = ZonedDateTime.now(ZONE)
        val date = now.toLocalDate()
        val sec = now.toLocalTime().toSecondOfDay()
        store.departures(
            stopId = stop.id,
            date = effectiveDate(date).toInt(),
            yesterday = effectiveDate(date.minusDays(1)).toInt(),
            fromSec = sec - 60,
            toSec = sec + minutes * 60,
        )
    }

    /** Busca por nombre (sin tildes) o por número de parada. */
    fun search(query: String, limit: Int = 60): List<Stop> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        q.toIntOrNull()?.let { n ->
            val exact = _stops.value.filter { it.number == n }
            val prefix = _stops.value.filter { it.number != n && it.number.toString().startsWith(q) }
            return (exact + prefix).take(limit)
        }
        val words = normalize(q).split(' ').filter { it.isNotEmpty() }
        return searchIndex.asSequence()
            .filter { (_, norm) -> words.all { norm.contains(it) } }
            .map { it.first }
            .sortedBy { normalize(it.name).indexOf(words.first()) }
            .take(limit)
            .toList()
    }

    /** Paradas más cercanas a un punto, con su distancia en metros. */
    fun nearby(lat: Double, lon: Double, limit: Int = 25): List<Pair<Stop, Int>> =
        _stops.value.asSequence()
            .map { it to distanceMeters(lat, lon, it.lat, it.lon).toInt() }
            .sortedBy { it.second }
            .take(limit)
            .toList()

    companion object {
        const val GTFS_URL = "https://datos.vigo.org/data/transporte/gtfs_vigo.zip"
        val ZONE: ZoneId = ZoneId.of("Europe/Madrid")
        private const val HOUR = 3_600_000L

        fun today(): LocalDate = LocalDate.now(ZONE)

        fun normalize(s: String): String =
            Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
                .replace(Regex("[^a-z0-9ñ ]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        /** Ordena líneas: C1, C3..., luego números, luego letras. */
        val lineOrder: Comparator<Line> = compareBy<Line>(
            { if (it.shortName.startsWith("C")) 0 else if (it.shortName.firstOrNull()?.isDigit() == true) 1 else 2 },
            { it.shortName.takeWhile(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE },
            { it.shortName },
        )

        fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            return 2 * r * asin(sqrt(a))
        }
    }
}
