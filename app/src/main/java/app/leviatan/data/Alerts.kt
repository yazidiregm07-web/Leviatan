package app.leviatan.data

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Aviso de Vitrasa / Concello (desvíos, paradas anuladas, servicios especiales). */
data class TransitAlert(
    val id: String,
    val title: String,
    val summary: String,
    val lines: List<String>,
    val stops: List<String>,
    val from: LocalDate?,
    val to: LocalDate?,
) {
    fun affectsLine(shortName: String) = lines.any { it.equals(shortName, ignoreCase = true) }
}

/** Corte o restricción de tráfico en una calle (avisos diarios de tráfico del Concello). */
data class TrafficAlert(
    val id: String,
    val title: String,
    val text: String,
    val lat: Double,
    val lon: Double,
    val from: LocalDate?,
    val to: LocalDate?,
)

data class AlertsState(
    val transport: List<TransitAlert> = emptyList(),
    val traffic: List<TrafficAlert> = emptyList(),
    val loadedAt: Long = 0,
    val error: String? = null,
)

/**
 * Avisos oficiales de datos.vigo.org. Se guardan en disco para verlos sin conexión
 * y se refrescan como mucho cada 20 minutos.
 */
class Alerts(private val cacheDir: File, private val clean: (String) -> String) {
    private val _state = MutableStateFlow(AlertsState())
    val state: StateFlow<AlertsState> = _state
    private val mutex = Mutex()

    init {
        runCatching {
            val t = File(cacheDir, TRANSPORT_FILE).takeIf { it.exists() }?.readText()
            val r = File(cacheDir, TRAFFIC_FILE).takeIf { it.exists() }?.readText()
            if (t != null || r != null) {
                _state.value = AlertsState(
                    transport = t?.let { activeTransport(parseTransport(it, clean)) }.orEmpty(),
                    traffic = r?.let { activeTraffic(parseTraffic(it, clean)) }.orEmpty(),
                    loadedAt = File(cacheDir, TRANSPORT_FILE).lastModified(),
                )
            }
        }
    }

    suspend fun refresh(force: Boolean = false) = mutex.withLock {
        if (!force && System.currentTimeMillis() - _state.value.loadedAt < 20 * 60_000L && _state.value.error == null) return@withLock
        withContext(Dispatchers.IO) {
            try {
                val t = get(TRANSPORT_URL)
                val r = runCatching { get(TRAFFIC_URL) }.getOrNull()
                val transport = activeTransport(parseTransport(t, clean))
                val traffic = r?.let { activeTraffic(parseTraffic(it, clean)) } ?: _state.value.traffic
                File(cacheDir, TRANSPORT_FILE).writeText(t)
                r?.let { File(cacheDir, TRAFFIC_FILE).writeText(it) }
                _state.value = AlertsState(transport, traffic, System.currentTimeMillis())
            } catch (e: Exception) {
                _state.value = _state.value.copy(error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun forLine(shortName: String): List<TransitAlert> = _state.value.transport.filter { it.affectsLine(shortName) }

    fun forStop(stop: Stop, lines: List<Line>): List<TransitAlert> {
        val num = stop.number.toString()
        return _state.value.transport.filter { a ->
            a.stops.any { it == num || it == stop.id } || lines.any { a.affectsLine(it.shortName) }
        }
    }

    /** Cortes de tráfico a menos de [meters] de un recorrido. */
    fun trafficNear(points: List<DoubleArray>, meters: Double = 60.0): List<TrafficAlert> {
        if (points.isEmpty()) return emptyList()
        val line = Polyline(points)
        return _state.value.traffic.filter { line.distanceTo(it.lat, it.lon) <= meters }
    }

    private fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 15000
        }
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            return conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val TRANSPORT_URL = "https://datos.vigo.org/data/avisos/avisos_transporte_es.json"
        const val TRAFFIC_URL = "https://datos.vigo.org/data/trafico/avisos-trafico-es.geojson"
        private const val TRANSPORT_FILE = "avisos_transporte.json"
        private const val TRAFFIC_FILE = "avisos_trafico.geojson"
        private val DMY = DateTimeFormatter.ofPattern("dd-MM-yyyy")

        private fun JSONObject.str(key: String): String? =
            if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }

        private fun splitList(s: String?): List<String> =
            s?.split(',', ';')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

        private fun isoDate(s: String?) = s?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        private fun dmyDate(s: String?) = s?.let { runCatching { LocalDate.parse(it.take(10), DMY) }.getOrNull() }

        fun parseTransport(json: String, clean: (String) -> String = { it }): List<TransitAlert> {
            val arr = JSONArray(json)
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TransitAlert(
                    id = o.opt("id")?.toString().orEmpty(),
                    title = clean(o.str("titulo").orEmpty()),
                    summary = clean(o.str("resumen").orEmpty()),
                    lines = splitList(o.str("lineas_afectadas")).map { it.replace(" ", "") },
                    stops = splitList(o.str("paradas_afectadas")),
                    from = isoDate(o.str("fecha_inicio")),
                    to = isoDate(o.str("fecha_fin")),
                )
            }
        }

        fun parseTraffic(json: String, clean: (String) -> String = { it }): List<TrafficAlert> {
            val features = JSONObject(json).optJSONArray("features") ?: return emptyList()
            return (0 until features.length()).mapNotNull { i ->
                val f = features.getJSONObject(i)
                val p = f.optJSONObject("properties") ?: return@mapNotNull null
                val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates")
                val lat = coords?.optDouble(1) ?: p.optDouble("lat")
                val lon = coords?.optDouble(0) ?: p.optDouble("lon")
                if (lat.isNaN() || lon.isNaN()) return@mapNotNull null
                TrafficAlert(
                    id = p.opt("nexp")?.toString() ?: i.toString(),
                    title = clean(p.str("titulo").orEmpty()),
                    text = clean(p.str("texto").orEmpty()),
                    lat = lat, lon = lon,
                    from = dmyDate(p.str("data_inicio")),
                    to = dmyDate(p.str("data_fin")) ?: isoDate(p.str("ovp_data_fin")),
                )
            }
        }

        fun activeTransport(list: List<TransitAlert>, today: LocalDate = LocalDate.now()) =
            list.filter { (it.from == null || !it.from.isAfter(today.plusDays(1))) && (it.to == null || !it.to.isBefore(today)) }

        fun activeTraffic(list: List<TrafficAlert>, today: LocalDate = LocalDate.now()) =
            list.filter { (it.from == null || !it.from.isAfter(today)) && (it.to == null || !it.to.isBefore(today)) }
    }
}
