package app.leviatan.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Paletas de color. Blanco y Negro no tienen variante: son fijos. */
enum class Palette(val label: String) {
    VAPORWAVE("Vaporwave"),
    PINHEIRO("Pinheiro"),
    AZULES("Azules"),
    ROJOS("Rojos"),
    BLANCO("Blanco"),
    NEGRO("Negro"),
}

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
        const val KEY_FAVORITES = "favorites"
        const val KEY_RECENT = "recent"
        const val KEY_GTFS_LM = "gtfs_last_modified"
        const val KEY_GTFS_CHECK = "gtfs_last_check"
    }
}
