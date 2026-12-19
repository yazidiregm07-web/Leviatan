package app.leviatan.data

import app.leviatan.i18n.Lang
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Cómo se ve la pantalla de parada. */
enum class StopStyle(val label: String) { COMPLETO("Completo"), MINIMALISTA("Minimalista") }

/** Paletas de color. Blanco y Negro no tienen variante: son fijos. */
/** Decoración dibujada de los temas temáticos. */
enum class Motif { NONE, KEYS, HERO, SPEED }

/**
 * Temas. [family] agrupa los temas en Ajustes; [notif] es el color de la notificación
 * y [accent] el de los números de los widgets.
 */
enum class Palette(val label: String, val family: String, val motif: Motif, val notif: Long, val accent: Long) {
    VAPORWAVE("Vaporwave", "Colores", Motif.NONE, 0xFF7209B7, 0xFFFFB3D1),
    PINHEIRO("Pinheiro", "Colores", Motif.NONE, 0xFF15574A, 0xFFB7E7CE),
    AZULES("Azules", "Colores", Motif.NONE, 0xFF1B2CC1, 0xFFABD2FA),
    ROJOS("Rojos", "Colores", Motif.NONE, 0xFF892325, 0xFFFFCAD0),
    BLANCO("Blanco", "Colores", Motif.NONE, 0xFF424242, 0xFFFFFFFF),
    NEGRO("Negro", "Colores", Motif.NONE, 0xFF1C1C1C, 0xFFFFFFFF),

    // Llaves y corazones: corona, crepúsculo y viento.
    CORONA("Corona", "Llaves y corazones", Motif.KEYS, 0xFFB3122E, 0xFFFFD23F),
    CREPUSCULO("Crepúsculo", "Llaves y corazones", Motif.KEYS, 0xFF26262B, 0xFFECECEC),
    VIENTO("Viento", "Llaves y corazones", Motif.KEYS, 0xFF1F5E3E, 0xFF7FE0A8),

    // Héroe del tiempo: héroe, esmeralda del bosque, zafiro del agua y rubí del volcán.
    HEROE("Héroe", "Héroe del tiempo", Motif.HERO, 0xFF2F6B1F, 0xFFE8C547),
    ESMERALDA("Esmeralda", "Héroe del tiempo", Motif.HERO, 0xFF0E6B40, 0xFF3DDC84),
    ZAFIRO("Zafiro", "Héroe del tiempo", Motif.HERO, 0xFF1E5AA8, 0xFF6FD3F2),
    RUBI("Rubí", "Héroe del tiempo", Motif.HERO, 0xFF9E1B22, 0xFFFF6B4A),

    // Velocidad: azul supersónico, sombra, zorro, guardián y metal.
    SUPERSONICO("Supersónico", "Velocidad", Motif.SPEED, 0xFF1A4FD6, 0xFFFFD000),
    SOMBRA("Sombra", "Velocidad", Motif.SPEED, 0xFF6B0A0A, 0xFFFF3030),
    ZORRO("Zorro", "Velocidad", Motif.SPEED, 0xFF8A4F05, 0xFFFFB13B),
    GUARDIAN("Guardián", "Velocidad", Motif.SPEED, 0xFF8E0F1C, 0xFF3EE08A),
    METAL("Metal", "Velocidad", Motif.SPEED, 0xFF24395E, 0xFFFF3344),
}

/** Un trayecto guardado (Mis trayectos). */
data class SavedTrip(val name: String, val origin: Place, val destination: Place)

/** Preferencias y datos personales. Todo se queda en el móvil. */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("leviatan", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(
        runCatching { ThemeMode.valueOf(sp.getString(KEY_THEME, null) ?: "") }.getOrDefault(ThemeMode.SYSTEM)
    )
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    fun setTheme(mode: ThemeMode) {
        sp.edit().putString(KEY_THEME, mode.name).apply()
        _theme.value = mode
    }

    private val _palette = MutableStateFlow(
        runCatching { Palette.valueOf(sp.getString(KEY_PALETTE, null) ?: "") }.getOrDefault(Palette.VAPORWAVE)
    )
    val palette: StateFlow<Palette> = _palette.asStateFlow()

    fun setPalette(p: Palette) {
        sp.edit().putString(KEY_PALETTE, p.name).apply()
        _palette.value = p
    }

    private val _language = MutableStateFlow(
        runCatching { Lang.valueOf(sp.getString("language", null) ?: "") }.getOrDefault(Lang.ES)
    )
    val language: StateFlow<Lang> = _language.asStateFlow()

    fun setLanguage(l: Lang) {
        sp.edit().putString("language", l.name).apply()
        app.leviatan.i18n.L10n.setLanguage(l)
        _language.value = l
    }

    private val _largeText = MutableStateFlow(sp.getBoolean("large_text", false))
    val largeText: StateFlow<Boolean> = _largeText.asStateFlow()

    fun setLargeText(v: Boolean) {
        sp.edit().putBoolean("large_text", v).apply()
        _largeText.value = v
    }

    /** Historial de uso (solo en el móvil). */
    val history = History(sp)

    private val _stopStyle = MutableStateFlow(
        runCatching { StopStyle.valueOf(sp.getString(KEY_STYLE, null) ?: "") }.getOrDefault(StopStyle.COMPLETO)
    )
    val stopStyle: StateFlow<StopStyle> = _stopStyle.asStateFlow()

    fun setStopStyle(v: StopStyle) {
        sp.edit().putString(KEY_STYLE, v.name).apply(); _stopStyle.value = v
    }

    private val _alertMinutes = MutableStateFlow(sp.getInt(KEY_ALERT, 5))
    /** Margen del aviso de tu bus, en minutos (se usa en la fase 4). */
    val alertMinutes: StateFlow<Int> = _alertMinutes.asStateFlow()

    fun setAlertMinutes(v: Int) {
        sp.edit().putInt(KEY_ALERT, v).apply(); _alertMinutes.value = v
    }

    private val _mapThemed = MutableStateFlow(sp.getBoolean(KEY_MAP_THEMED, true))
    /** true: el mapa se pinta con los colores del tema; false: estilo clásico de OpenStreetMap. */
    val mapThemed: StateFlow<Boolean> = _mapThemed.asStateFlow()

    fun setMapThemed(v: Boolean) {
        sp.edit().putBoolean(KEY_MAP_THEMED, v).apply(); _mapThemed.value = v
    }

    private val _favorites = MutableStateFlow(readList(KEY_FAVORITES))
    /** stop_ids favoritos, en el orden en que se añadieron. */
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    fun toggleFavorite(stopId: String) {
        val list = _favorites.value.toMutableList()
        if (!list.remove(stopId)) list += stopId
        writeList(KEY_FAVORITES, list)
        _favorites.value = list
    }

    private val _recent = MutableStateFlow(readList(KEY_RECENT))
    /** Últimas paradas abiertas, la más reciente primero. */
    val recent: StateFlow<List<String>> = _recent.asStateFlow()

    fun addRecent(stopId: String) {
        val list = (listOf(stopId) + _recent.value.filter { it != stopId }).take(10)
        writeList(KEY_RECENT, list)
        _recent.value = list
    }

    private val _home = MutableStateFlow(Place.decode(sp.getString(KEY_HOME, null)))
    /** Dirección de Casa. */
    val home: StateFlow<Place?> = _home.asStateFlow()

    private val _work = MutableStateFlow(Place.decode(sp.getString(KEY_WORK, null)))
    /** Dirección del Trabajo. */
    val work: StateFlow<Place?> = _work.asStateFlow()

    fun setHome(place: Place?) {
        sp.edit().putString(KEY_HOME, place?.encode()).apply(); _home.value = place
    }

    fun setWork(place: Place?) {
        sp.edit().putString(KEY_WORK, place?.encode()).apply(); _work.value = place
    }

    private fun readPlaces(key: String): List<Place> =
        sp.getString(key, "").orEmpty().split('\n').mapNotNull { Place.decode(it) }

    private fun writePlaces(key: String, list: List<Place>) {
        sp.edit().putString(key, list.joinToString("\n") { it.encode() }).apply()
    }

    private val _recentPlaces = MutableStateFlow(readPlaces(KEY_RECENT_PLACES))
    /** Últimas direcciones buscadas, la más reciente primero. */
    val recentPlaces: StateFlow<List<Place>> = _recentPlaces.asStateFlow()

    fun addRecentPlace(p: Place) {
        val list = (listOf(p) + _recentPlaces.value.filter { it.label != p.label || it.subtitle != p.subtitle }).take(12)
        writePlaces(KEY_RECENT_PLACES, list); _recentPlaces.value = list
    }

    fun removeRecentPlace(p: Place) {
        val list = _recentPlaces.value.filter { it != p }
        writePlaces(KEY_RECENT_PLACES, list); _recentPlaces.value = list
    }

    fun clearRecentPlaces() {
        writePlaces(KEY_RECENT_PLACES, emptyList()); _recentPlaces.value = emptyList()
    }

    private fun readTrips(): List<SavedTrip> =
        sp.getString(KEY_TRIPS, "").orEmpty().split('\n').mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 3) null else {
                val o = Place.decode(parts[1]); val d = Place.decode(parts[2])
                if (o == null || d == null) null else SavedTrip(parts[0], o, d)
            }
        }

    private val _trips = MutableStateFlow(readTrips())
    /** Mis trayectos: rutas guardadas (origen y destino). */
    val trips: StateFlow<List<SavedTrip>> = _trips.asStateFlow()

    private fun writeTrips(list: List<SavedTrip>) {
        sp.edit().putString(KEY_TRIPS, list.joinToString("\n") { "${it.name.replace('\t', ' ')}\t${it.origin.encode()}\t${it.destination.encode()}" }).apply()
        _trips.value = list
    }

    /** Último origen y destino del buscador de rutas. */
    fun lastTrip(): Pair<Place, Place?>? {
        val o = sp.getString("last_origin", null)?.let { Place.decode(it) } ?: return null
        val d = sp.getString("last_dest", null)?.let { Place.decode(it) }
        return o to d
    }

    fun saveLastTrip(origin: Place, destination: Place?) {
        sp.edit().putString("last_origin", origin.encode()).putString("last_dest", destination?.encode()).apply()
    }

    fun saveTrip(t: SavedTrip) = writeTrips(_trips.value.filter { it.name != t.name } + t)

    fun removeTrip(t: SavedTrip) = writeTrips(_trips.value.filter { it != t })

    private fun Place.toJson() = org.json.JSONObject().put("nombre", label).put("detalle", subtitle).put("lat", lat).put("lon", lon)

    private fun placeFrom(o: org.json.JSONObject?): Place? = o?.let {
        if (!it.has("lat")) null else Place(it.optString("nombre"), it.optDouble("lat"), it.optDouble("lon"), it.optString("detalle"))
    }

    /** Copia de seguridad en JSON. Las paradas se guardan por su número de poste. */
    fun exportJson(numberOf: (String) -> Int?): String {
        val o = org.json.JSONObject()
        o.put("app", "leviatan")
        o.put("version", 1)
        o.put("favoritas", org.json.JSONArray(_favorites.value.mapNotNull(numberOf)))
        _home.value?.let { o.put("casa", it.toJson()) }
        _work.value?.let { o.put("trabajo", it.toJson()) }
        o.put("trayectos", org.json.JSONArray(_trips.value.map {
            org.json.JSONObject().put("nombre", it.name).put("desde", it.origin.toJson()).put("hasta", it.destination.toJson())
        }))
        o.put("tema", _palette.value.name)
        o.put("modo", _theme.value.name)
        return o.toString(2)
    }

    /** Restaura una copia. Devuelve cuántas favoritas se importaron. */
    fun importJson(json: String, idOf: (Int) -> String?): Int {
        val o = org.json.JSONObject(json)
        require(o.optString("app") == "leviatan") { "No es una copia de Leviatan" }
        val favs = o.optJSONArray("favoritas")?.let { a -> (0 until a.length()).mapNotNull { idOf(a.optInt(it)) } }.orEmpty()
        val merged = (_favorites.value + favs).distinct()
        writeList(KEY_FAVORITES, merged); _favorites.value = merged
        placeFrom(o.optJSONObject("casa"))?.let(::setHome)
        placeFrom(o.optJSONObject("trabajo"))?.let(::setWork)
        o.optJSONArray("trayectos")?.let { a ->
            for (i in 0 until a.length()) {
                val t = a.optJSONObject(i) ?: continue
                val from = placeFrom(t.optJSONObject("desde")) ?: continue
                val to = placeFrom(t.optJSONObject("hasta")) ?: continue
                saveTrip(SavedTrip(t.optString("nombre"), from, to))
            }
        }
        runCatching { setPalette(Palette.valueOf(o.optString("tema"))) }
        runCatching { setTheme(ThemeMode.valueOf(o.optString("modo"))) }
        return favs.size
    }

    var gtfsLastModified: String?
        get() = sp.getString(KEY_GTFS_LM, null)
        set(v) = sp.edit().putString(KEY_GTFS_LM, v).apply()

    var gtfsLastCheck: Long
        get() = sp.getLong(KEY_GTFS_CHECK, 0)
        set(v) = sp.edit().putLong(KEY_GTFS_CHECK, v).apply()

    private fun readList(key: String): List<String> =
        sp.getString(key, "").orEmpty().split('|').filter { it.isNotEmpty() }

    private fun writeList(key: String, list: List<String>) {
        sp.edit().putString(key, list.joinToString("|")).apply()
    }

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_PALETTE = "palette"
        const val KEY_HOME = "home"
        const val KEY_STYLE = "stop_style"
        const val KEY_ALERT = "alert_minutes"
        const val KEY_WORK = "work"
        const val KEY_FAVORITES = "favorites"
        const val KEY_MAP_THEMED = "map_themed"
        const val KEY_RECENT_PLACES = "recent_places"
        const val KEY_TRIPS = "trips"
        const val KEY_RECENT = "recent"
        const val KEY_GTFS_LM = "gtfs_last_modified"
        const val KEY_GTFS_CHECK = "gtfs_last_check"
    }
}
