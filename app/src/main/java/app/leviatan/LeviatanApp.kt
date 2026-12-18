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
        prefs = Prefs(this)
        location = LocationProvider(this)
        alerts = app.leviatan.data.Alerts(cacheDir) { html ->
            androidx.core.text.HtmlCompat.fromHtml(html, androidx.core.text.HtmlCompat.FROM_HTML_MODE_COMPACT)
                .toString().replace(Regex("[ \\t\\u00A0]+"), " ").replace(Regex("\\s*\\n\\s*"), "\n").trim()
        }
        val connectivity = getSystemService(android.net.ConnectivityManager::class.java)
        // El buscador de rutas recuerda el último origen y destino.
        prefs.lastTrip()?.let { (o, d) -> trip.update { it.copy(origin = o, destination = d) } }
        appScope.launch {
            trip.request.collect { r -> prefs.saveLastTrip(r.origin, r.destination) }
        }
        repo = TransitRepository(GtfsStore(this), LiveApi(), prefs, appScope) {
            connectivity?.isActiveNetworkMetered ?: false
        }
    }

    companion object {
        lateinit var instance: LeviatanApp
            private set
    }
}
