package app.leviatan.data

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** ¿Llueve ahora en Vigo? Open-Meteo (gratis, sin clave). Se guarda 15 min. */
object Weather {
    private const val URL_NOW =
        "https://api.open-meteo.com/v1/forecast?latitude=42.2328&longitude=-8.7226&current=precipitation,rain,showers,weather_code&timezone=Europe%2FMadrid"
    @Volatile private var cached: Pair<Long, Boolean>? = null

    suspend fun isRaining(): Boolean? {
        cached?.let { (t, v) -> if (System.currentTimeMillis() - t < 15 * 60_000) return v }
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(URL_NOW).openConnection() as HttpURLConnection).apply { connectTimeout = 6000; readTimeout = 6000 }
                try { parse(conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }) } finally { conn.disconnect() }
            }.getOrNull()?.also { cached = System.currentTimeMillis() to it }
        }
    }

    /** Lluvia si hay precipitación o el código del tiempo es de lluvia/chubascos/tormenta. */
    fun parse(json: String): Boolean {
        val c = JSONObject(json).getJSONObject("current")
        val mm = c.optDouble("precipitation", 0.0).takeIf { !it.isNaN() } ?: 0.0
        val code = c.optInt("weather_code", 0)
        return mm >= 0.2 || code in 51..67 || code in 80..82 || code in 95..99
    }
}
