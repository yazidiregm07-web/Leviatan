package app.leviatan.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/** Una indicación a pie: "Gira a la derecha por Rúa X". */
data class WalkStep(val text: String, val meters: Int, val lat: Double, val lon: Double)

/** Camino a pie por calles reales. */
data class WalkPath(val points: List<DoubleArray>, val meters: Int, val seconds: Int, val steps: List<WalkStep>)

/**
 * Rutas a pie por calles con el servidor OSRM de FOSSGIS (OpenStreetMap, perfil peatonal).
 * Gratis y sin clave; si no responde se usa la línea recta estimada.
 */
class Walking {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, WalkPath>()

    suspend fun route(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): WalkPath? = withContext(Dispatchers.IO) {
        val key = "%.5f,%.5f;%.5f,%.5f".format(fromLon, fromLat, toLon, toLat)
        cache[key]?.let { return@withContext it }
        runCatching {
            val conn = (URL("$BASE/$key?overview=full&geometries=geojson&steps=true").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 10000
                setRequestProperty("User-Agent", "Leviatan/1.0 (app personal de buses de Vigo)")
            }
            try {
                if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
                parse(conn.inputStream.use { it.readBytes().decodeToString() })
            } finally { conn.disconnect() }
        }.getOrNull()?.also { cache[key] = it }
    }

    companion object {
        private const val BASE = "https://routing.openstreetmap.de/routed-foot/route/v1/foot"

        fun parse(json: String): WalkPath? {
            val o = JSONObject(json)
            if (o.optString("code") != "Ok") return null
            val r = o.optJSONArray("routes")?.optJSONObject(0) ?: return null
            val coords = r.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return null
            val pts = (0 until coords.length()).map { i -> coords.getJSONArray(i).let { doubleArrayOf(it.getDouble(1), it.getDouble(0)) } }
            val steps = ArrayList<WalkStep>()
            val legs = r.optJSONArray("legs")
            for (l in 0 until (legs?.length() ?: 0)) {
                val arr = legs!!.getJSONObject(l).optJSONArray("steps") ?: continue
                for (i in 0 until arr.length()) {
                    val s = arr.getJSONObject(i)
                    val m = s.optJSONObject("maneuver") ?: continue
                    val loc = m.optJSONArray("location") ?: continue
                    steps += WalkStep(
                        instruction(m.optString("type"), m.optString("modifier"), s.optString("name")),
                        s.optDouble("distance", 0.0).roundToInt(),
                        loc.getDouble(1), loc.getDouble(0),
                    )
                }
            }
            return WalkPath(pts, r.optDouble("distance", 0.0).roundToInt(), r.optDouble("duration", 0.0).roundToInt(), steps)
        }

        fun instruction(type: String, modifier: String, name: String): String {
            val by = if (name.isNotBlank()) " por $name" else ""
            val dir = when (modifier) {
                "left" -> "a la izquierda"
                "right" -> "a la derecha"
                "slight left" -> "ligeramente a la izquierda"
                "slight right" -> "ligeramente a la derecha"
                "sharp left" -> "fuerte a la izquierda"
                "sharp right" -> "fuerte a la derecha"
                "uturn" -> "media vuelta"
                else -> ""
            }
            return when (type) {
                "depart" -> "Sal" + (if (name.isNotBlank()) " por $name" else "") + if (dir.isNotEmpty() && modifier != "straight") " hacia $dir".replace("hacia a ", "hacia ") else ""
                "arrive" -> "Has llegado"
                "turn", "end of road", "fork", "on ramp", "off ramp" ->
                    if (modifier == "straight" || dir.isEmpty()) "Sigue recto$by" else if (modifier == "uturn") "Da media vuelta$by" else "Gira $dir$by"
                "roundabout", "rotary", "roundabout turn" -> "En la rotonda, sigue$by"
                "continue", "new name", "notification" -> if (dir.isEmpty() || modifier == "straight") "Sigue recto$by" else "Sigue $dir$by"
                else -> if (dir.isEmpty()) "Sigue$by" else "Gira $dir$by"
            }
        }
    }
}
