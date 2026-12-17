package app.leviatan.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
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

/** Resultado de un buscador antes de ordenarlo. */
data class GeoCandidate(
    val street: String,
    val number: String,
    val name: String,
    val city: String,
    val district: String,
    val lat: Double,
    val lon: Double,
    /** house, street, place, poi */
    val kind: String,
    val source: String,
)

/**
 * Buscador de direcciones pensado para Vigo:
 * - CartoCiudad (IGN), con los números de portal oficiales.
 * - Photon (OpenStreetMap), para calles, sitios y comercios.
 * Los resultados se mezclan y se ordenan por parecido con lo escrito, número y cercanía a Vigo.
 */
class Geocoder {

    private val cache = java.util.concurrent.ConcurrentHashMap<String, List<Place>>()

    suspend fun search(query: String, limit: Int = 8): List<Place> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 3) return@withContext emptyList()
        cache[q.lowercase()]?.let { return@withContext it }
        val parsed = parseQuery(q)
        val (carto, photon) = coroutineScope {
            val c = async { runCatching { cartoCiudad(q, parsed) }.getOrNull() }
            val p = async { runCatching { photon(q) }.getOrNull() }
            c.await() to p.await()
        }
        if (carto == null && photon == null) error("Sin conexión con el buscador")
        rank(parsed, carto.orEmpty() + photon.orEmpty(), limit).also { cache[q.lowercase()] = it }
    }

    /** Dirección de un punto (para "usar mi ubicación"). */
    suspend fun reverse(lat: Double, lon: Double): Place? = withContext(Dispatchers.IO) {
        val carto = runCatching {
            val o = JSONObject(get("$CARTO/reverseGeocode?lon=$lon&lat=$lat"))
            cartoCandidate(o)?.let { toPlace(it) }
        }.getOrNull()
        (carto ?: runCatching { parsePhoton(get("$PHOTON/reverse?lat=$lat&lon=$lon&limit=1")).firstOrNull()?.let(::toPlace) }.getOrNull())
            ?.copy(lat = lat, lon = lon)
    }

    // ------------------------------------------------------------ CartoCiudad

    private fun cartoCiudad(q: String, parsed: ParsedQuery): List<GeoCandidate> = coroutineScopeBlocking {
        val city = if (parsed.hasCity) "" else ", Vigo"
        // Con número se busca también la calle sola: el buscador a veces no encuentra el portal
        // por aproximación, pero sí la calle, y luego se le pide el portal exacto.
        val queries = listOfNotNull(
            q + city,
            parsed.number?.let { parsed.words.joinToString(" ") + city }?.takeIf { parsed.words.isNotEmpty() },
        )
        val out = ArrayList<GeoCandidate>()
        for (text in queries) {
            val arr = runCatching { JSONArray(get("$CARTO/candidates?q=${enc(text)}&limit=10&countrycodes=es")) }.getOrNull() ?: continue
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                var c = cartoCandidate(o) ?: continue
                if (c.lat == 0.0 || c.lon == 0.0 || (c.kind == "street" && parsed.number != null)) {
                    // Solo para calles que se parecen a lo escrito.
                    if (score(parsed.copy(number = null), c.copy(lat = VIGO_LAT, lon = VIGO_LON)) < 1.5) continue
                    val portal = parsed.number?.let { "&portal=${enc(it.filter(Char::isDigit))}" }.orEmpty()
                    c = runCatching {
                        cartoCandidate(JSONObject(get("$CARTO/find?id=${enc(o.optString("id"))}&type=${enc(o.optString("type"))}$portal")))
                    }.getOrNull()?.let { found ->
                        // Si no tiene ese portal, find devuelve la calle (sin número).
                        found.copy(street = found.street.ifEmpty { c.street })
                    } ?: continue
                }
                out += c
            }
        }
        out
    }

    private inline fun <T> coroutineScopeBlocking(block: () -> T): T = block()

    // ------------------------------------------------------------ Photon

    private fun photon(q: String): List<GeoCandidate> {
        val url = "$PHOTON/api/?q=${enc(q)}&limit=12&lat=$VIGO_LAT&lon=$VIGO_LON&zoom=13&location_bias_scale=0.4" +
            "&bbox=$BBOX&layer=house&layer=street&layer=other&layer=locality&layer=district"
        return parsePhoton(get(url))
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

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Lo que se escribió, separado en palabras de la calle, número y municipio. */
    data class ParsedQuery(val words: List<String>, val number: String?, val hasCity: Boolean)

    companion object {
        private const val PHOTON = "https://photon.komoot.io"
        private const val CARTO = "https://www.cartociudad.es/geocoder/api/geocoder"
        private const val VIGO_LAT = 42.2328
        private const val VIGO_LON = -8.7226
        /** Vigo y alrededores (minLon, minLat, maxLon, maxLat). */
        private const val BBOX = "-8.95,42.05,-8.50,42.40"

        /** Tipos de vía y palabras de enlace que no cuentan al comparar nombres. */
        private val STOP_WORDS = setOf(
            "rua", "r", "calle", "c", "cl", "avenida", "avda", "av", "avd", "praza", "pza", "plaza", "pz",
            "camino", "camiño", "cmno", "estrada", "travesia", "trav", "tv", "ronda", "paseo", "pso", "rolda",
            "lugar", "barrio", "carretera", "ctra", "subida", "baixada", "costa", "glorieta", "praciña", "vial",
            "do", "da", "dos", "das", "de", "del", "la", "el", "los", "las", "o", "a", "os", "as", "e", "y", "n", "no", "num", "numero",
        )
        private val CITIES = setOf(
            "vigo", "redondela", "mos", "porrino", "o porrino", "gondomar", "nigran", "baiona", "cangas", "moana",
            "soutomaior", "pontevedra", "ourense", "santiago", "coruna",
        )

        fun parseQuery(q: String): ParsedQuery {
            val norm = TransitRepository.normalize(q)
            val tokens = norm.split(' ').filter { it.isNotEmpty() }
            // Número de portal: la primera cifra (con letra opcional, 66b) que no esté al principio.
            val numIdx = tokens.indices.firstOrNull { i -> i > 0 && tokens[i].matches(Regex("\\d{1,4}[a-z]?")) }
            val number = numIdx?.let { tokens[it] }
            val hasCity = tokens.any { it in CITIES }
            val words = tokens.filterIndexed { i, t -> i != numIdx && t !in STOP_WORDS && t !in CITIES }
            return ParsedQuery(words, number, hasCity)
        }

        private fun nameWords(s: String): List<String> =
            TransitRepository.normalize(s).split(' ').filter { it.isNotEmpty() && it !in STOP_WORDS }

        /** Parecido entre lo escrito y un resultado (más alto, mejor). */
        fun score(q: ParsedQuery, c: GeoCandidate): Double {
            val target = nameWords(if (c.kind == "house" || c.kind == "street") c.street.ifEmpty { c.name } else c.name.ifEmpty { c.street })
            if (q.words.isEmpty() || target.isEmpty()) return -10.0
            val matched = q.words.count { w -> target.any { it == w || (w.length >= 3 && it.startsWith(w)) } }
            val coverage = matched.toDouble() / q.words.size
            if (coverage < (when { q.words.size >= 3 -> 0.6; q.words.size == 2 -> 0.75; else -> 0.5 })) return -10.0
            val extra = target.count { t -> q.words.none { w -> t == w || (w.length >= 3 && t.startsWith(w)) } }
            var s = coverage * 3 - extra * 0.6
            if (target.size == matched && matched == q.words.size) s += 1.0
            val num = c.number.lowercase().replace(" ", "")
            if (q.number != null) {
                when {
                    num == q.number -> s += 2.5
                    num.isNotEmpty() -> s -= 1.0
                    c.kind == "street" -> s += 0.3
                    else -> s -= 1.0
                }
            }
            val city = TransitRepository.normalize(c.city)
            if (city == "vigo") s += 1.0 else if (!q.hasCity) s -= 0.8
            if (c.kind == "house" || c.kind == "street") s += 0.4
            val km = TransitRepository.distanceMeters(VIGO_LAT, VIGO_LON, c.lat, c.lon) / 1000
            // Lejos del área de Vitrasa no sirve para ir en bus (salvo que se pida otro municipio).
            if (km > 30 && !q.hasCity) return -10.0
            s -= km / 15
            return s
        }

        fun rank(q: ParsedQuery, all: List<GeoCandidate>, limit: Int): List<Place> {
            // Si está el portal exacto, sobran los otros números de esa misma calle.
            val exactStreets = all.filter { q.number != null && it.number.lowercase() == q.number }
                .map { TransitRepository.normalize(it.street) }.toSet()
            return all.asSequence()
                .filter { it.lat != 0.0 && it.lon != 0.0 }
                .filter { c ->
                    c.number.isEmpty() || c.number.lowercase() == q.number ||
                        TransitRepository.normalize(c.street) !in exactStreets
                }
                .map { it to score(q, it) }
                .filter { it.second > -5 }
                .sortedByDescending { it.second }
                .map { toPlace(it.first) }
                // Mismo sitio de dos buscadores: se queda el primero.
                .fold(ArrayList<Place>()) { acc, p ->
                    val dup = acc.any {
                        TransitRepository.normalize(it.label) == TransitRepository.normalize(p.label) &&
                            TransitRepository.distanceMeters(it.lat, it.lon, p.lat, p.lon) < 120
                    }
                    if (!dup) acc += p
                    acc
                }
                .take(limit)
                .toList()
        }

        fun toPlace(c: GeoCandidate): Place {
            val streetLine = listOf(c.street, c.number).filter { it.isNotEmpty() }.joinToString(" ")
            val label = when {
                c.kind == "poi" && c.name.isNotEmpty() -> c.name
                streetLine.isNotEmpty() -> streetLine
                else -> c.name
            }
            val subtitle = listOf(if (label != streetLine) streetLine else "", c.district.takeIf { ',' !in it }.orEmpty(), c.city)
                .filter { it.isNotEmpty() && it != label }
                .distinct()
                .joinToString(", ")
            return Place(label, c.lat, c.lon, subtitle)
        }

        /** "RUA PEREIRO" -> "Rúa Pereiro" (CartoCiudad lo da todo en mayúsculas). */
        fun prettyCase(s: String): String {
            val lower = setOf("do", "da", "dos", "das", "de", "del", "la", "las", "los", "el", "o", "a", "os", "as", "e", "y")
            return s.lowercase().split(' ').filter { it.isNotEmpty() }.mapIndexed { i, w ->
                if (i > 0 && w in lower) w else w.replaceFirstChar { it.titlecase() }
            }.joinToString(" ")
        }

        private val VIA = mapOf(
            "RUA" to "Rúa", "CALLE" to "Calle", "AVENIDA" to "Avenida", "PRAZA" to "Praza", "PLAZA" to "Plaza",
            "CAMIÑO" to "Camiño", "CAMINO" to "Camino", "ESTRADA" to "Estrada", "TRAVESIA" to "Travesía",
            "RONDA" to "Ronda", "PASEO" to "Paseo", "LUGAR" to "Lugar", "BARRIO" to "Barrio", "CARRETERA" to "Carretera",
            "SUBIDA" to "Subida", "BAIXADA" to "Baixada", "ROLDA" to "Rolda", "GLORIETA" to "Glorieta",
        )

        fun cartoCandidate(o: JSONObject): GeoCandidate? {
            val type = o.optString("type")
            if (type !in CARTO_TYPES) return null
            val rawVia = o.optString("tip_via").takeIf { it != "null" }.orEmpty()
            // "RUA PEREIRO 66, A Telleira (Vigo)" -> "PEREIRO" (sin tipo de vía, número ni lugar).
            var address = o.optString("address").substringBefore(',').substringBefore('[').trim()
            if (address.isEmpty()) return null
            val isStreet = type == "portal" || type == "callejero" || type == "carretera"
            val portal = o.optInt("portalNumber", 0)
            val ext = o.optString("extension").takeIf { it != "null" }.orEmpty().trim()
            if (isStreet) {
                if (rawVia.isNotEmpty() && address.uppercase().startsWith(rawVia.uppercase() + " ")) {
                    address = address.substring(rawVia.length).trim()
                }
                address = address.replace(Regex("\\s+\\d+\\s*[A-Za-z]?$"), "").trim()
            }
            val via = VIA[rawVia.uppercase()] ?: prettyCase(rawVia)
            val street = if (isStreet) listOf(via, prettyCase(address)).filter { it.isNotEmpty() }.joinToString(" ") else ""
            val place = o.optString("poblacion").takeIf { it != "null" }.orEmpty()
            val muni = o.optString("muni").takeIf { it != "null" }.orEmpty()
            var lat = o.optDouble("lat", 0.0).takeIf { !it.isNaN() } ?: 0.0
            var lon = o.optDouble("lng", 0.0).takeIf { !it.isNaN() } ?: 0.0
            if (lat == 0.0) {
                // Algunas respuestas solo traen la geometría: se usa su primer punto.
                Regex("(-?\\d+\\.\\d+) (-?\\d+\\.\\d+)").find(o.optString("geom"))?.let {
                    lon = it.groupValues[1].toDouble(); lat = it.groupValues[2].toDouble()
                }
            }
            return GeoCandidate(
                street = street,
                number = if (isStreet && portal > 0) "$portal$ext" else "",
                name = if (isStreet) "" else if (address == address.uppercase()) prettyCase(address) else address,
                city = prettyCase(muni.ifEmpty { place }),
                district = if (!place.equals(muni, ignoreCase = true)) place else if (!isStreet) rawVia else "",
                lat = lat,
                lon = lon,
                kind = when {
                    type == "portal" && portal > 0 -> "house"
                    isStreet -> "street"
                    type == "poblacion" || type == "Municipio" || type == "municipio" -> "place"
                    else -> "poi"
                },
                source = "carto",
            )
        }

        private val CARTO_TYPES = setOf("portal", "callejero", "carretera", "toponimo", "poblacion", "Municipio", "municipio", "Codpost", "ngbe")

        fun parsePhoton(json: String): List<GeoCandidate> {
            val features = JSONObject(json).optJSONArray("features") ?: return emptyList()
            return (0 until features.length()).mapNotNull { i ->
                val f = features.optJSONObject(i) ?: return@mapNotNull null
                val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
                val p = f.optJSONObject("properties") ?: JSONObject()
                val type = p.optString("type")
                val key = p.optString("osm_key")
                val name = p.optString("name")
                val kind = when {
                    type == "house" && name.isEmpty() -> "house"
                    type == "street" || key == "highway" -> "street"
                    type in setOf("city", "district", "locality", "county") || key == "place" -> "place"
                    else -> "poi"
                }
                GeoCandidate(
                    street = if (kind == "street") name.ifEmpty { p.optString("street") } else p.optString("street"),
                    number = p.optString("housenumber"),
                    name = if (kind == "street") "" else name,
                    city = p.optString("city").ifEmpty { p.optString("locality") }.ifEmpty { p.optString("county") },
                    district = p.optString("district"),
                    lat = coords.optDouble(1),
                    lon = coords.optDouble(0),
                    kind = kind,
                    source = "photon",
                )
            }
        }
    }
}
