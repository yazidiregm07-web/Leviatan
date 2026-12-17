package app.leviatan

import android.app.Application
import app.leviatan.data.GtfsStore
import app.leviatan.data.LiveApi
import app.leviatan.data.LocationProvider
import app.leviatan.data.Prefs
import app.leviatan.data.TransitRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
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

    val appScope = CoroutineScope(SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        instance = this
        MapLibre.getInstance(this)
        prefs = Prefs(this)
        location = LocationProvider(this)
        val connectivity = getSystemService(android.net.ConnectivityManager::class.java)
        repo = TransitRepository(GtfsStore(this), LiveApi(), prefs, appScope) {
            connectivity?.isActiveNetworkMetered ?: false
        }
    }

    companion object {
        lateinit var instance: LeviatanApp
            private set
    }
}
