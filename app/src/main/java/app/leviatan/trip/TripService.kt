package app.leviatan.trip

import app.leviatan.i18n.tr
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
        runCatching {
            val app = LeviatanApp.instance
            app.prefs.history.tripStarted(
                journey.legs.first().from.name, journey.legs.last().to.name,
                journey.buses.map { app.repo.lineOfRoute(it.routeId)?.shortName ?: it.routeId },
            )
        }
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
    private var waitingToLeave = false
    private var lastReroute = 0L
    private var lastWidget = 0L
    private var lastSpeed: Float? = null
    private var boardedLeg: Int? = null
    private var lastStat = 0L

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
        // Directo del próximo bus cada 10 s.
        scope.launch {
            while (isActive) {
                val t = TripTracker.active.value ?: break
                runCatching { refreshLive(t) }
                delay(10_000)
            }
        }
        // Sin moverse no llegan posiciones nuevas: se recalcula igual cada 10 s con la última,
        // para que «Sal a las…» no se quede viejo mientras el bus se acerca.
        scope.launch {
            while (isActive) {
                delay(10_000)
                val t = TripTracker.active.value ?: break
                val lat = t.lastLat ?: continue
                val lon = t.lastLon ?: continue
                recompute(lat, lon)
                checkAlerts(TripTracker.active.value ?: break)
                notifyTrip()
            }
        }
        app.location.updates(3000).collect { loc ->
            val t = TripTracker.active.value ?: return@collect
            lastSpeed = if (loc.hasSpeed()) loc.speed else null
            val g = recompute(loc.latitude, loc.longitude) ?: return@collect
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

    /** Calcula la indicación desde [lat]/[lon] con el directo más reciente y la guarda. */
    private fun recompute(lat: Double, lon: Double, speed: Float? = lastSpeed): Guidance? {
        val app = LeviatanApp.instance
        val t = TripTracker.active.value ?: return null
        val now = LocalTime.now(TransitRepository.ZONE).toSecondOfDay()
        var g = GuidanceEngine.compute(
            t.journey, lat, lon, now, t.walkPaths,
            lineName = { app.repo.lineOfRoute(it)?.shortName ?: it },
            stopOf = { app.repo.stop(it) },
            speedMps = speed,
            boardedLeg = boardedLeg,
        )
        if (g.kind == GuidanceKind.ON_BUS || g.kind == GuidanceKind.ALIGHT_NEXT || g.kind == GuidanceKind.ALIGHT_NOW) boardedLeg = g.legIndex
        // Estadísticas: tiempo esperando y dentro del bus.
        val ms = System.currentTimeMillis()
        val dt = if (lastStat == 0L) 0 else ((ms - lastStat) / 1000).toInt().coerceIn(0, 60)
        lastStat = ms
        when (g.kind) {
            GuidanceKind.WAIT -> app.prefs.history.addTime(waitSec = dt)
            GuidanceKind.ON_BUS, GuidanceKind.ALIGHT_NEXT, GuidanceKind.ALIGHT_NOW -> app.prefs.history.addTime(busSec = dt)
            else -> Unit
        }
        g = withLeaveTime(g, t, now)
        TripTracker.update { it.copy(guidance = g, lastLat = lat, lastLon = lon) }
        return g
    }

    /** Si aún sobra tiempo antes del primer bus que toca coger: "Sal a las HH:MM". */
    private fun withLeaveTime(g: Guidance, t: ActiveTrip, now: Int): Guidance {
        if (g.kind != GuidanceKind.WALK && g.kind != GuidanceKind.WAIT) return g
        val bus = t.journey.legs.drop(g.legIndex).filterIsInstance<BusLeg>().firstOrNull() ?: return g
        // Solo para el bus que viene justo después de este tramo (no a mitad de un trasbordo largo).
        val busIdx = t.journey.legs.indexOf(bus)
        if (busIdx > g.legIndex + 1) return g
        val line = LeviatanApp.instance.repo.lineOfRoute(bus.routeId)?.shortName ?: bus.routeId
        val busIn = t.nextBusLive?.takeIf { t.nextBusLine.equals(line, ignoreCase = true) }?.let { it * 60 } ?: (bus.start - now)
        return GuidanceEngine.leaveAt(g, now, busIn, line, bus.from.name)
    }

    private var lastLiveList: List<Int> = emptyList()

    private suspend fun refreshLive(t: ActiveTrip) {
        val app = LeviatanApp.instance
        val bus = TripViews.nextBus(t) ?: run { TripTracker.update { it.copy(nextBusLive = null, nextBusLine = null) }; return }
        val stop = bus.from.stopId?.let { app.repo.stop(it) } ?: return
        val line = app.repo.lineOfRoute(bus.routeId)?.shortName ?: return
        val live: List<LiveArrival> = app.repo.liveArrivals(stop)
        val mins = live.filter { it.line.equals(line, ignoreCase = true) }.map { it.minutes }.sorted()
        lastLiveList = mins
        // El bus de tu plan, no el primero que pase: el del directo más cercano a la hora prevista
        // (si ya vas en él o ya ha pasado la hora, el primero).
        val now = LocalTime.now(TransitRepository.ZONE).toSecondOfDay()
        val expected = (bus.start - now) / 60
        val pick = when {
            expected <= 1 -> mins.firstOrNull()
            else -> mins.filter { kotlin.math.abs(it - expected) <= 8 }.minByOrNull { kotlin.math.abs(it - expected) }
        }
        TripTracker.update { it.copy(nextBusLive = pick, nextBusLine = line) }
        TripTracker.active.value?.let { a -> if (a.lastLat != null && a.lastLon != null) recompute(a.lastLat, a.lastLon) }
        checkAlerts(TripTracker.active.value ?: return)
        notifyTrip()
    }

    private fun checkAlerts(t: ActiveTrip) {
        val app = LeviatanApp.instance
        val g = t.guidance
        val bus = TripViews.nextBus(t)
        val busKey = bus?.tripId ?: ""
        when (g.kind) {
            GuidanceKind.ALIGHT_NEXT -> once("alight:${g.legIndex}") {
                alert("Bájate en la próxima", g.detail)
            }
            GuidanceKind.ARRIVED -> once("arrived") {
                LeviatanApp.instance.prefs.history.tripCompleted()
                alert("Has llegado", g.detail, vibrate = false)
            }
            else -> Unit
        }
        // Era "Sal a las…" y ya ha llegado la hora.
        if (g.kind == GuidanceKind.LEAVE_AT) waitingToLeave = true
        else if (waitingToLeave && (g.kind == GuidanceKind.WALK || g.kind == GuidanceKind.WAIT) && bus != null) {
            waitingToLeave = false
            val l = app.repo.lineOfRoute(bus.routeId)?.shortName ?: bus.routeId
            once("leave:$busKey") {
                alert(loud = true, title = "¡Sal ya!", text = "El $l pasa por ${bus.from.name}" + (t.nextBusLive?.let { " en $it min" } ?: " a las ${GuidanceEngine.clock(bus.start)}"))
            }
        }
        val live = t.nextBusLive ?: return
        val line = t.nextBusLine ?: return
        // Antes de subir: ¿te da tiempo andando?
        if (g.kind == GuidanceKind.WALK && g.metersLeft != null && bus != null && t.journey.legs.indexOf(bus) == g.legIndex + 1) {
            val walkMin = (GuidanceEngine.walkSeconds(g) + 59) / 60 + 1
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
                    alert(loud = true, title = "¡Sal ya! El $line llega en $live min", text =  "Te quedan $walkMin min andando hasta ${bus.from.name}")
                }
            }
        }
        // Aviso de "tu bus está a X min" con el margen de Ajustes.
        val margin = app.prefs.alertMinutes.value
        if ((g.kind == GuidanceKind.WAIT || g.kind == GuidanceKind.WALK || g.kind == GuidanceKind.LEAVE_AT) && live <= margin) {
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
    private fun alert(title: String, text: String, vibrate: Boolean = true, loud: Boolean = false) {
        if (loud) ringAndVibrate()
        if (!canNotify()) return
        val n = NotificationCompat.Builder(this, if (loud) CH_LEAVE else CH_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_bus)
            .setContentTitle(tr(title))
            .setContentText(tr(text))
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

    /** "¡Sal ya!": suena y vibra aunque la notificación llegue en silencio. */
    private fun ringAndVibrate() {
        runCatching {
            val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
            android.media.RingtoneManager.getRingtone(this, uri)?.apply {
                audioAttributes = android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                play()
            }
        }
        runCatching {
            val pattern = longArrayOf(0, 500, 200, 500, 200, 800)
            val vib = if (Build.VERSION.SDK_INT >= 31) {
                getSystemService(android.os.VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION") getSystemService(android.os.Vibrator::class.java)
            }
            vib?.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun notifyTrip() {
        val t = TripTracker.active.value ?: return
        if (canNotify()) runCatching { NotificationManagerCompat.from(this).notify(NOTIF_TRIP, buildNotification(t)) }
        val now = System.currentTimeMillis()
        if (now - lastWidget > 5_000) { lastWidget = now; Widgets.updateTrip(this) }
    }

    /** Color del tema para la notificación (colorizada, como un panel del tema). */
    private fun themeColor(): Int = LeviatanApp.instance.prefs.palette.value.notif.toInt()

    private fun buildNotification(t: ActiveTrip): Notification {
        val small = android.widget.RemoteViews(packageName, R.layout.notif_trip_small).also { TripViews.fill(this, it, t, big = false) }
        val big = android.widget.RemoteViews(packageName, R.layout.notif_trip_big).also { TripViews.fill(this, it, t, big = true) }
        val dest = t.journey.legs.last().to.name
        return NotificationCompat.Builder(this, CH_TRIP)
            .setSmallIcon(R.drawable.ic_stat_bus)
            .setContentTitle(tr(t.guidance.title))
            .setContentText(tr(t.guidance.detail))
            .setSubText("Tu viaje · a $dest")
            .setCustomContentView(small)
            .setCustomBigContentView(big)
            .setCustomHeadsUpContentView(small)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setColor(themeColor())
            .setColorized(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent(this))
            .addAction(0, "Terminar viaje", PendingIntent.getService(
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
        private const val CH_LEAVE = "sal_ya"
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
                NotificationChannel(CH_LEAVE, "¡Sal ya!", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Cuando toca salir para no perder el bus: suena y vibra"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 800)
                    setSound(
                        android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION),
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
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
