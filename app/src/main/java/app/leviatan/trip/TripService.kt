package app.leviatan.trip

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.leviatan.LeviatanApp
import app.leviatan.MainActivity
import app.leviatan.R
import app.leviatan.data.BusLeg
import app.leviatan.data.Guidance
import app.leviatan.data.GuidanceEngine
import app.leviatan.data.GuidanceKind
import app.leviatan.data.Journey
import app.leviatan.data.LiveArrival
import app.leviatan.data.TransitRepository
import app.leviatan.data.WalkLeg
import app.leviatan.data.WalkPath
import app.leviatan.widget.Widgets
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Viaje en curso, visible desde la app, la notificación y el widget. */
data class ActiveTrip(
    val journey: Journey,
    val walkPaths: Map<WalkLeg, WalkPath>,
    val guidance: Guidance = Guidance.LOCATING,
    /** Minutos en directo del próximo bus que tienes que coger (null si no hay dato). */
    val nextBusLive: Int? = null,
    val nextBusLine: String? = null,
    val lastLat: Double? = null,
    val lastLon: Double? = null,
)

/** Estado global del viaje en curso. */
object TripTracker {
    private val _active = MutableStateFlow<ActiveTrip?>(null)
    val active: StateFlow<ActiveTrip?> = _active.asStateFlow()

    internal fun set(t: ActiveTrip?) { _active.value = t }
    internal fun update(f: (ActiveTrip) -> ActiveTrip) { _active.value?.let { _active.value = f(it) } }

    fun start(context: Context, journey: Journey, walkPaths: Map<WalkLeg, WalkPath>) {
        _active.value = ActiveTrip(journey, walkPaths)
        ContextCompat.startForegroundService(context, Intent(context, TripService::class.java))
    }

    fun stop(context: Context) {
        _active.value = null
        context.stopService(Intent(context, TripService::class.java))
        Widgets.updateTrip(context)
    }
}

/**
 * Servicio en primer plano que sigue el viaje aunque la app esté cerrada o el móvil bloqueado:
 * notificación fija con el paso actual y avisos "Sal ya", "Tu bus llega en X min" y "Bájate en la próxima".
 */
class TripService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private val fired = HashSet<String>()
    private var lastReroute = 0L
    private var lastWidget = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            TripTracker.stop(this)
            stopSelf()
            return START_NOT_STICKY
        }
        val trip = TripTracker.active.value
        if (trip == null) { stopSelf(); return START_NOT_STICKY }
        ensureChannels(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        runCatching { ServiceCompat.startForeground(this, NOTIF_TRIP, buildNotification(trip), type) }
            .onFailure { stopSelf(); return START_NOT_STICKY }
        if (job == null) job = scope.launch { run() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun run() {
        val app = LeviatanApp.instance
        // Directo del próximo bus cada 30 s.
        scope.launch {
            while (isActive) {
                val t = TripTracker.active.value ?: break
                runCatching { refreshLive(t) }
                delay(30_000)
            }
        }
        app.location.updates(3000).collect { loc ->
            val t = TripTracker.active.value ?: return@collect
            val now = LocalTime.now(TransitRepository.ZONE).toSecondOfDay()
            var g = GuidanceEngine.compute(
                t.journey, loc.latitude, loc.longitude, now, t.walkPaths,
                lineName = { app.repo.lineOfRoute(it)?.shortName ?: it },
                stopOf = { app.repo.stop(it) },
            )
            TripTracker.update { it.copy(guidance = g, lastLat = loc.latitude, lastLon = loc.longitude) }
            // Te has salido del camino a pie: se recalcula ese tramo desde donde estás.
            if (g.offRoute && System.currentTimeMillis() - lastReroute > 45_000) {
                lastReroute = System.currentTimeMillis()
                val leg = t.journey.legs.getOrNull(g.legIndex) as? WalkLeg
                if (leg != null) scope.launch {
                    app.walking.route(loc.latitude, loc.longitude, leg.to.lat, leg.to.lon)?.let { p ->
                        TripTracker.update { it.copy(walkPaths = it.walkPaths + (leg to p)) }
                    }
                }
            }
            checkAlerts(TripTracker.active.value ?: return@collect)
            notifyTrip()
            if (g.kind == GuidanceKind.ARRIVED) {
                delay(90_000)
                TripTracker.stop(this@TripService)
                stopSelf()
            }
        }
    }

    /** Próximo bus que tienes que coger (el del tramo actual o el siguiente). */
    private fun nextBus(t: ActiveTrip): BusLeg? {
        val idx = t.guidance.legIndex
        if (t.guidance.kind == GuidanceKind.ON_BUS || t.guidance.kind == GuidanceKind.ALIGHT_NEXT || t.guidance.kind == GuidanceKind.ALIGHT_NOW) {
            return t.journey.legs.drop(idx + 1).filterIsInstance<BusLeg>().firstOrNull()
        }
        return t.journey.legs.drop(idx).filterIsInstance<BusLeg>().firstOrNull()
    }

    private var lastLiveList: List<Int> = emptyList()

    private suspend fun refreshLive(t: ActiveTrip) {
        val app = LeviatanApp.instance
        val bus = nextBus(t) ?: run { TripTracker.update { it.copy(nextBusLive = null, nextBusLine = null) }; return }
        val stop = bus.from.stopId?.let { app.repo.stop(it) } ?: return
        val line = app.repo.lineOfRoute(bus.routeId)?.shortName ?: return
        val live: List<LiveArrival> = app.repo.liveArrivals(stop)
        val mins = live.filter { it.line.equals(line, ignoreCase = true) }.map { it.minutes }.sorted()
        lastLiveList = mins
        TripTracker.update { it.copy(nextBusLive = mins.firstOrNull(), nextBusLine = line) }
        checkAlerts(TripTracker.active.value ?: return)
        notifyTrip()
    }

    private fun checkAlerts(t: ActiveTrip) {
        val app = LeviatanApp.instance
        val g = t.guidance
        val bus = nextBus(t)
        val busKey = bus?.tripId ?: ""
        when (g.kind) {
            GuidanceKind.ALIGHT_NEXT -> once("alight:${g.legIndex}") {
                alert("Bájate en la próxima", g.detail)
            }
            GuidanceKind.ARRIVED -> once("arrived") { alert("Has llegado", g.detail, vibrate = false) }
            else -> Unit
        }
        val live = t.nextBusLive ?: return
        val line = t.nextBusLine ?: return
        // Antes de subir: ¿te da tiempo andando?
        if (g.kind == GuidanceKind.WALK && g.metersLeft != null && bus != null && t.journey.legs.indexOf(bus) == g.legIndex + 1) {
            val walkMin = (g.metersLeft / 1.25 / 60).toInt() + 1
            when {
                live < walkMin - 1 -> once("miss:$busKey:$live") {
                    val nextOne = lastLiveList.firstOrNull { it >= walkMin }
                    alert(
                        "No llegas al $line de ahora",
                        "Pasa en $live min y te quedan $walkMin min andando." +
                            (nextOne?.let { " El siguiente $line pasa en $it min." } ?: " Busca otra ruta en Leviatan."),
                    )
                }
                live <= walkMin + 1 -> once("go:$busKey") {
                    alert("¡Sal ya! El $line llega en $live min", "Te quedan $walkMin min andando hasta ${bus.from.name}")
                }
            }
        }
        // Aviso de "tu bus está a X min" con el margen de Ajustes.
        val margin = app.prefs.alertMinutes.value
        if ((g.kind == GuidanceKind.WAIT || g.kind == GuidanceKind.WALK) && live <= margin) {
            once("near:$busKey") {
                alert(if (live <= 0) "Tu $line está llegando" else "Tu $line llega en $live min", bus?.let { "Parada ${it.from.name} · dirección ${it.headsign}" } ?: "")
            }
        }
    }

    private inline fun once(key: String, block: () -> Unit) {
        if (fired.add(key)) block()
    }

    private fun canNotify() = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @android.annotation.SuppressLint("MissingPermission") // se comprueba en canNotify()
    private fun alert(title: String, text: String, vibrate: Boolean = true) {
        if (!canNotify()) return
        val n = NotificationCompat.Builder(this, CH_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_bus)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openIntent(this))
            .apply { if (vibrate) setVibrate(longArrayOf(0, 400, 200, 400)) }
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(NOTIF_ALERT, n) }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun notifyTrip() {
        val t = TripTracker.active.value ?: return
        if (canNotify()) runCatching { NotificationManagerCompat.from(this).notify(NOTIF_TRIP, buildNotification(t)) }
        val now = System.currentTimeMillis()
        if (now - lastWidget > 15_000) { lastWidget = now; Widgets.updateTrip(this) }
    }

    private fun buildNotification(t: ActiveTrip): Notification {
        val g = t.guidance
        val extra = if (t.nextBusLive != null && t.nextBusLine != null && g.kind in setOf(GuidanceKind.WALK, GuidanceKind.WAIT)) {
            " · ${t.nextBusLine} en directo: ${if (t.nextBusLive <= 0) "llegando" else "${t.nextBusLive} min"}"
        } else ""
        val arrive = "Llegas a las ${GuidanceEngine.clock(t.journey.arrive)}"
        return NotificationCompat.Builder(this, CH_TRIP)
            .setSmallIcon(R.drawable.ic_stat_bus)
            .setContentTitle(g.title)
            .setContentText((g.detail + extra).ifEmpty { arrive })
            .setSubText(arrive)
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(g.detail + extra, arrive).filter { it.isNotEmpty() }.joinToString("\n")))
            .setProgress(100, (g.progress * 100).toInt(), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent(this))
            .addAction(0, "Terminar", PendingIntent.getService(
                this, 1, Intent(this, TripService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ))
            .build()
    }

    companion object {
        const val ACTION_STOP = "app.leviatan.STOP_TRIP"
        const val EXTRA_OPEN_TRIP = "open_trip"
        private const val CH_TRIP = "viaje"
        private const val CH_ALERTS = "avisos_viaje"
        private const val NOTIF_TRIP = 41
        private const val NOTIF_ALERT = 42

        fun openIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_TRIP, true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CH_TRIP, "Tu viaje", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Paso actual del viaje en curso (también en la pantalla de bloqueo)"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setShowBadge(false)
                },
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_ALERTS, "Avisos del viaje", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Sal ya, tu bus llega y bájate en la próxima"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 400, 200, 400)
                },
            )
        }
    }
}
