package app.leviatan.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Un sitio real: dirección, calle o lugar. */
data class Place(
    val label: String,
    val lat: Double,
    val lon: Double,
    val subtitle: String = "",
) {
    fun encode(): String = "$lat|$lon|${label.replace("|", " ")}|${subtitle.replace("|", " ")}"

    companion object {
        fun decode(s: String?): Place? {
            val p = s?.split('|') ?: return null
            if (p.size < 3) return null
            val lat = p[0].toDoubleOrNull() ?: return null
            val lon = p[1].toDoubleOrNull() ?: return null
            return Place(p[2], lat, lon, p.getOrElse(3) { "" })
        }
    }
}

/**
 * Búsqueda de direcciones con Photon (komoot), que usa datos de OpenStreetMap.
 * Se limita a la zona de Vigo y alrededores.
 */
class Geocoder {

    private val cache = java.util.concurrent.ConcurrentHashMap<String, List<Place>>()

    suspend fun search(query: String, limit: Int = 8): List<Place> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 3) return@withContext emptyList()
        cache[q.lowercase()]?.let { return@withContext it }
        val url = "$BASE/api/?q=${URLEncoder.encode(q, "UTF-8")}&limit=$limit" +
            "&lat=42.2328&lon=-8.7226&bbox=$BBOX"
        parse(get(url)).also { cache[q.lowercase()] = it }
    }

    /** Dirección de un punto (para "usar mi ubicación"). */
    suspend fun reverse(lat: Double, lon: Double): Place? = withContext(Dispatchers.IO) {
        runCatching { parse(get("$BASE/reverse?lat=$lat&lon=$lon&limit=1")).firstOrNull() }.getOrNull()
            ?.copy(lat = lat, lon = lon)
    }

    private fun get(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "Leviatan/1.0 (app personal de buses de Vigo)")
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode != 200) error("El buscador respondió ${conn.responseCode}")
            return conn.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val BASE = "https://photon.komoot.io"
        /** Vigo y alrededores (minLon, minLat, maxLon, maxLat). */
        private const val BBOX = "-8.95,42.05,-8.50,42.40"

        fun parse(json: String): List<Place> {
            val features = JSONObject(json).optJSONArray("features") ?: return emptyList()
            return (0 until features.length()).mapNotNull { i ->
                val f = features.optJSONObject(i) ?: return@mapNotNull null
                val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
                val p = f.optJSONObject("properties") ?: JSONObject()
                val name = p.optString("name")
                val street = p.optString("street")
                val number = p.optString("housenumber")
                val city = p.optString("city").ifEmpty { p.optString("locality") }.ifEmpty { p.optString("county") }
                val streetLine = listOf(street, number).filter { it.isNotEmpty() }.joinToString(" ")
                val label = when {
                    name.isNotEmpty() -> name
                    streetLine.isNotEmpty() -> streetLine
                    else -> return@mapNotNull null
                }
                val subtitle = listOf(if (name.isNotEmpty()) streetLine else "", p.optString("district"), city)
                    .filter { it.isNotEmpty() && it != label }
                    .distinct()
                    .joinToString(", ")
                Place(label, coords.optDouble(1), coords.optDouble(0), subtitle)
            }.distinctBy { it.label + it.subtitle }
        }
    }
}
