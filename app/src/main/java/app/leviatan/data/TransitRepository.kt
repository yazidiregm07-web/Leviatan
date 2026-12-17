package app.leviatan.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
        val needed = force || !store.isLoaded ||
            sinceCheck > 6 * HOUR ||
            (validUntil != null && validUntil < tomorrow && sinceCheck > HOUR)
        if (!needed) return@withLock
        // Con datos móviles solo descargamos si los horarios ya no cubren hoy.
        val todayInt = today().format(DateTimeFormatter.BASIC_ISO_DATE).toInt()
        if (!force && store.isLoaded && validUntil != null && validUntil >= todayInt && isMetered()) return@withLock

        _status.update { it.copy(updating = true, error = null) }
        try {
            val conn = (URL(GTFS_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 60000
                if (store.isLoaded) prefs.gtfsLastModified?.let { setRequestProperty("If-Modified-Since", it) }
            }
            try {
                when (conn.responseCode) {
                    HttpURLConnection.HTTP_NOT_MODIFIED -> Unit
                    HttpURLConnection.HTTP_OK -> {
                        conn.inputStream.use { store.importZip(it) }
                        prefs.gtfsLastModified = conn.getHeaderField("Last-Modified")
                        loadMemory()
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

    // ------------------------------------------------------------ consultas

    fun stop(id: String): Stop? = stopsById[id]

    fun stopByNumber(number: Int): Stop? = _stops.value.firstOrNull { it.number == number }

    fun linesAt(stopId: String): List<Line> = linesOfStop[stopId].orEmpty()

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
        withContext(Dispatchers.IO) { store.lineTimesAtStop(routeId, direction, stopId, date.toInt()) }

    /** Días con horario cargado. */
    suspend fun serviceDates(): List<LocalDate> = withContext(Dispatchers.IO) {
        store.serviceDates().mapNotNull { runCatching { LocalDate.parse(it.toString(), DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull() }
    }

    /** Todas las salidas de una parada en un día, de 00:00 a 23:59 (incluye las de madrugada del día anterior). */
    suspend fun stopDay(stop: Stop, date: LocalDate): List<ScheduledDeparture> = withContext(Dispatchers.IO) {
        store.departures(
            stopId = stop.id,
            date = date.toInt(),
            yesterday = date.minusDays(1).toInt(),
            fromSec = 0,
            toSec = 86_399,
            limit = 5000,
        )
    }

    private fun LocalDate.toInt(): Int = format(DateTimeFormatter.BASIC_ISO_DATE).toInt()

    /** Salidas programadas desde ahora durante [minutes] minutos. */
    suspend fun scheduled(stop: Stop, minutes: Int = 90): List<ScheduledDeparture> = withContext(Dispatchers.IO) {
        val now = ZonedDateTime.now(ZONE)
        val date = now.toLocalDate()
        val sec = now.toLocalTime().toSecondOfDay()
        store.departures(
            stopId = stop.id,
            date = date.format(DateTimeFormatter.BASIC_ISO_DATE).toInt(),
            yesterday = date.minusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE).toInt(),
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
