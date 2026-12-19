package app.leviatan.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Un viaje hecho con «Empezar». */
data class TripRecord(
    val at: Long,
    val origin: String,
    val destination: String,
    val lines: List<String>,
    val completed: Boolean = false,
    /** Segundos esperando en la parada y dentro del bus (medidos con la guía). */
    val waitSec: Int = 0,
    val busSec: Int = 0,
)

data class HistoryData(
    val trips: List<TripRecord> = emptyList(),
    /** Veces que has abierto cada parada (id -> veces). */
    val stopViews: Map<String, Int> = emptyMap(),
)

/** Historial y estadísticas de uso. Todo se queda en el móvil. */
class History(private val sp: SharedPreferences) {
    private val _data = MutableStateFlow(load())
    val data: StateFlow<HistoryData> = _data.asStateFlow()

    fun tripStarted(origin: String, destination: String, lines: List<String>) = update { d ->
        d.copy(trips = (listOf(TripRecord(System.currentTimeMillis(), origin, destination, lines)) + d.trips).take(200))
    }

    /** Suma tiempo de espera o de bus al último viaje (desde la guía). */
    fun addTime(waitSec: Int = 0, busSec: Int = 0) = update { d ->
        val first = d.trips.firstOrNull() ?: return@update d
        d.copy(trips = listOf(first.copy(waitSec = first.waitSec + waitSec, busSec = first.busSec + busSec)) + d.trips.drop(1))
    }

    fun tripCompleted() = update { d ->
        val first = d.trips.firstOrNull() ?: return@update d
        d.copy(trips = listOf(first.copy(completed = true)) + d.trips.drop(1))
    }

    fun stopViewed(stopId: String) = update { d ->
        d.copy(stopViews = d.stopViews + (stopId to (d.stopViews[stopId] ?: 0) + 1))
    }

    fun clear() = update { HistoryData() }

    private fun update(f: (HistoryData) -> HistoryData) {
        val n = f(_data.value)
        _data.value = n
        sp.edit().putString(KEY, encode(n)).apply()
    }

    private fun load(): HistoryData = runCatching { decode(sp.getString(KEY, null) ?: return HistoryData()) }.getOrDefault(HistoryData())

    companion object {
        private const val KEY = "history"

        fun encode(d: HistoryData): String = JSONObject().apply {
            put("trips", JSONArray().apply {
                d.trips.forEach { t ->
                    put(JSONObject().apply {
                        put("at", t.at); put("o", t.origin); put("d", t.destination)
                        put("l", JSONArray(t.lines)); put("c", t.completed); put("w", t.waitSec); put("b", t.busSec)
                    })
                }
            })
            put("stops", JSONObject().apply { d.stopViews.forEach { (k, v) -> put(k, v) } })
        }.toString()

        fun decode(s: String): HistoryData {
            val o = JSONObject(s)
            val trips = o.optJSONArray("trips")?.let { a ->
                (0 until a.length()).map { i ->
                    val t = a.getJSONObject(i)
                    val l = t.optJSONArray("l")
                    TripRecord(
                        t.optLong("at"), t.optString("o"), t.optString("d"),
                        (0 until (l?.length() ?: 0)).map { l!!.getString(it) },
                        t.optBoolean("c"), t.optInt("w"), t.optInt("b"),
                    )
                }
            } ?: emptyList()
            val stops = o.optJSONObject("stops")?.let { so -> so.keys().asSequence().associateWith { so.optInt(it) } } ?: emptyMap()
            return HistoryData(trips, stops)
        }
    }

    /** Resumen para la pantalla de estadísticas. */
    data class Stats(
        val started: Int, val completed: Int, val waitMin: Int, val busMin: Int,
        val topLines: List<Pair<String, Int>>, val topStops: List<Pair<String, Int>>,
    )

    fun stats(d: HistoryData = data.value) = Stats(
        started = d.trips.size,
        completed = d.trips.count { it.completed },
        waitMin = d.trips.sumOf { it.waitSec } / 60,
        busMin = d.trips.sumOf { it.busSec } / 60,
        topLines = d.trips.flatMap { it.lines }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
        topStops = d.stopViews.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
    )
}
