package app.leviatan

import android.app.Application
import app.leviatan.data.GtfsStore
import app.leviatan.data.LiveApi
import app.leviatan.data.LocationProvider
import app.leviatan.data.Prefs
import app.leviatan.data.TransitRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre

class LeviatanApp : Application() {

    lateinit var prefs: Prefs
        private set
    lateinit var repo: TransitRepository
        private set
    lateinit var location: LocationProvider
        private set
    val geocoder = app.leviatan.data.Geocoder()
    val trip = app.leviatan.data.TripState()
    val walking = app.leviatan.data.Walking()
    lateinit var alerts: app.leviatan.data.Alerts
        private set

    val appScope = CoroutineScope(SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        instance = this
        MapLibre.getInstance(this)
        app.leviatan.i18n.L10n.init(this)
        prefs = Prefs(this)
        app.leviatan.i18n.L10n.setLanguage(prefs.language.value)
        location = LocationProvider(this)
        alerts = app.leviatan.data.Alerts(cacheDir) { html ->
            androidx.core.text.HtmlCompat.fromHtml(html, androidx.core.text.HtmlCompat.FROM_HTML_MODE_COMPACT)
                .toString().replace(Regex("[ \\t\\u00A0]+"), " ").replace(Regex("\\s*\\n\\s*"), "\n").trim()
        }
        val connectivity = getSystemService(android.net.ConnectivityManager::class.java)
        // Conexión: para avisar de que se usan los horarios guardados en el móvil.
        runCatching {
            online.value = connectivity?.activeNetwork != null
            connectivity?.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) { online.value = true }
                override fun onLost(network: android.net.Network) { online.value = false }
            })
        }
        // El buscador de rutas recuerda el último origen y destino.
        prefs.lastTrip()?.let { (o, d) -> trip.update { it.copy(origin = o, destination = d) } }
        appScope.launch {
            trip.request.collect { r -> prefs.saveLastTrip(r.origin, r.destination) }
        }
        repo = TransitRepository(GtfsStore(this), LiveApi(), prefs, appScope) {
            connectivity?.isActiveNetworkMetered ?: false
        }
    }

    /** Hay conexión a internet. */
    val online = kotlinx.coroutines.flow.MutableStateFlow(true)

    companion object {
        lateinit var instance: LeviatanApp
            private set
    }
}
