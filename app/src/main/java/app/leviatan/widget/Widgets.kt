package app.leviatan.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import app.leviatan.LeviatanApp
import app.leviatan.MainActivity
import app.leviatan.R
import app.leviatan.data.BusLeg
import app.leviatan.data.GuidanceEngine
import app.leviatan.data.LiveArrival
import app.leviatan.data.SavedTrip
import app.leviatan.data.TransitRepository
import app.leviatan.data.TripPoint
import app.leviatan.data.isMyLocation
import app.leviatan.trip.TripService
import app.leviatan.trip.TripTracker
import app.leviatan.trip.TripViews
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first

/** Widgets de la pantalla de inicio: 3 de parada, Tu viaje y Trayecto. */
object Widgets {
    const val ACTION_REFRESH = "app.leviatan.WIDGET_REFRESH"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun prefs(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    /** Espera a que los datos de paradas estén en memoria (el widget puede arrancar la app en frío). */
    fun whenReady(block: () -> Unit) {
        scope.launch {
            withTimeoutOrNull(6000) { LeviatanApp.instance.repo.stops.first { it.isNotEmpty() } }
            block()
        }
    }

    fun setStop(c: Context, id: Int, stopId: String) = prefs(c).edit().putString("stop_$id", stopId).apply()
    fun stopOf(c: Context, id: Int): String? = prefs(c).getString("stop_$id", null)
    fun setRoute(c: Context, id: Int, name: String) = prefs(c).edit().putString("route_$id", name).apply()
    fun routeOf(c: Context, id: Int): String? = prefs(c).getString("route_$id", null)

    /** Clases de los widgets, en el orden de la pestaña Widgets. */
    val stopProviders = listOf(StopSmallWidget::class.java, StopMediumWidget::class.java, StopLargeWidget::class.java)

    fun rowsFor(cls: Class<*>): Int = when (cls) {
        StopSmallWidget::class.java -> 1
        StopMediumWidget::class.java -> 3
        else -> 6
    }

    fun ids(c: Context, cls: Class<*>): IntArray =
        AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, cls))

    fun updateAll(c: Context) {
        stopProviders.forEach { cls -> ids(c, cls).forEach { updateStop(c, cls, it) } }
        updateTrip(c)
        ids(c, RouteWidget::class.java).forEach { updateRoute(c, it) }
        ids(c, NearWidget::class.java).forEach { updateNear(c, it) }
        ids(c, FavoritesWidget::class.java).forEach { updateFavorites(c, it) }
    }

    private fun refreshIntent(c: Context, cls: Class<*>, id: Int): PendingIntent = PendingIntent.getBroadcast(
        c, id * 10 + cls.simpleName.length,
        Intent(c, cls).setAction(ACTION_REFRESH).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openApp(c: Context, extra: (Intent) -> Unit = {}, code: Int = 0): PendingIntent = PendingIntent.getActivity(
        c, 1000 + code,
        Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).also(extra),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun configIntent(c: Context, id: Int): PendingIntent = PendingIntent.getActivity(
        c, 2000 + id,
        Intent(c, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Fondo con el degradado del tema y color de acento para los números. */
    private fun bgRes(): Int = when (LeviatanApp.instance.prefs.palette.value) {
        app.leviatan.data.Palette.VAPORWAVE -> R.drawable.wbg_vaporwave
        app.leviatan.data.Palette.PINHEIRO -> R.drawable.wbg_pinheiro
        app.leviatan.data.Palette.AZULES -> R.drawable.wbg_azules
        app.leviatan.data.Palette.ROJOS -> R.drawable.wbg_rojos
        app.leviatan.data.Palette.BLANCO -> R.drawable.wbg_blanco
        app.leviatan.data.Palette.NEGRO -> R.drawable.wbg_negro
        app.leviatan.data.Palette.CORONA -> R.drawable.wbg_corona
        app.leviatan.data.Palette.CREPUSCULO -> R.drawable.wbg_crepusculo
        app.leviatan.data.Palette.VIENTO -> R.drawable.wbg_viento
        app.leviatan.data.Palette.HEROE -> R.drawable.wbg_heroe
        app.leviatan.data.Palette.ESMERALDA -> R.drawable.wbg_esmeralda
        app.leviatan.data.Palette.ZAFIRO -> R.drawable.wbg_zafiro
        app.leviatan.data.Palette.RUBI -> R.drawable.wbg_rubi
        app.leviatan.data.Palette.SUPERSONICO -> R.drawable.wbg_supersonico
        app.leviatan.data.Palette.SOMBRA -> R.drawable.wbg_sombra
        app.leviatan.data.Palette.ZORRO -> R.drawable.wbg_zorro
        app.leviatan.data.Palette.GUARDIAN -> R.drawable.wbg_guardian
        app.leviatan.data.Palette.METAL -> R.drawable.wbg_metal
    }

    private fun accent(): Int = LeviatanApp.instance.prefs.palette.value.accent.toInt()

    /** Aplica el estilo del tema (fondo, marca de agua del logo, acento) a un widget. */
    private fun RemoteViews.themed(hasBig: Boolean = false): RemoteViews {
        setImageViewResource(R.id.bg, bgRes())
        if (hasBig) setTextColor(R.id.big, accent())
        return this
    }

    private fun minutesText(m: Int) = if (m <= 0) "llegando" else "$m min"

    // ------------------------------------------------------------------ parada

    fun updateStop(c: Context, cls: Class<*>, id: Int, pending: (() -> Unit)? = null) {
        val app = LeviatanApp.instance
        val mgr = AppWidgetManager.getInstance(c)
        val stop = stopOf(c, id)?.let { app.repo.stop(it) }
        val rows = rowsFor(cls)
        if (stop == null) {
            mgr.updateAppWidget(id, simple(c, if (rows == 1) R.layout.widget_big else R.layout.widget_stop, "Elige una parada", "Toca aquí para elegirla", configIntent(c, id)))
            pending?.invoke(); return
        }
        // Primero lo guardado, luego el directo.
        app.repo.cachedLive(stop.id)?.let { mgr.updateAppWidget(id, stopViews(c, cls, id, stop.name, stop.number, it.arrivals, rows, "Actualizando…")) }
        scope.launch {
            try {
                val live = withTimeoutOrNull(9000) { runCatching { app.repo.liveArrivals(stop) }.getOrNull() }
                val now = LocalTime.now(TransitRepository.ZONE)
                val sub = if (live != null) "En directo · ${"%02d:%02d".format(now.hour, now.minute)}" else "Sin conexión"
                val list = live ?: app.repo.cachedLive(stop.id)?.arrivals.orEmpty()
                mgr.updateAppWidget(id, stopViews(c, cls, id, stop.name, stop.number, list, rows, sub))
            } finally {
                pending?.invoke()
            }
        }
    }

    private fun stopViews(c: Context, cls: Class<*>, id: Int, name: String, number: Int, list: List<LiveArrival>, rows: Int, sub: String): RemoteViews {
        val open = openApp(c, { it.putExtra(EXTRA_OPEN_STOP, LeviatanApp.instance.repo.stopByNumber(number)?.id) }, id)
        if (rows == 1) {
            val v = RemoteViews(c.packageName, R.layout.widget_big)
            val first = list.firstOrNull()
            v.setTextViewText(R.id.title, name)
            v.setTextViewText(R.id.big, first?.let { "${it.line} · ${minutesText(it.minutes)}" } ?: "Sin buses")
            v.setTextViewText(R.id.subtitle, first?.let { "${it.headsign} · $sub" } ?: sub)
            v.setOnClickPendingIntent(R.id.root, open)
            v.setOnClickPendingIntent(R.id.refresh, refreshIntent(c, cls, id))
            return v.themed(hasBig = true)
        }
        val v = RemoteViews(c.packageName, R.layout.widget_stop)
        v.setTextViewText(R.id.title, "$name · $number")
        v.setTextViewText(R.id.subtitle, sub)
        v.removeAllViews(R.id.rows)
        val shown = if (rows >= 6) list.distinctBy { it.line + it.headsign }.take(rows) else list.take(rows)
        shown.forEach { a ->
            val r = RemoteViews(c.packageName, R.layout.widget_row)
            r.setTextViewText(R.id.line, a.line)
            val color = LeviatanApp.instance.repo.line(a.line)?.color?.toInt()
            if (color != null) {
                r.setInt(R.id.line, "setBackgroundColor", color)
                r.setTextColor(R.id.line, if (luminance(color) > 0.55) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            }
            r.setTextViewText(R.id.head, a.headsign)
            r.setTextViewText(R.id.min, minutesText(a.minutes))
            r.setTextColor(R.id.min, accent())
            v.addView(R.id.rows, r)
        }
        v.setViewVisibility(R.id.empty, if (shown.isEmpty()) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.empty, "No hay buses en camino ahora")
        v.setOnClickPendingIntent(R.id.root, open)
        v.setOnClickPendingIntent(R.id.refresh, refreshIntent(c, cls, id))
        return v.themed()
    }

    private fun luminance(color: Int): Double {
        val r = (color shr 16 and 0xFF) / 255.0; val g = (color shr 8 and 0xFF) / 255.0; val b = (color and 0xFF) / 255.0
        return 0.299 * r + 0.587 * g + 0.114 * b
    }

    private fun simple(c: Context, layout: Int, title: String, sub: String, click: PendingIntent): RemoteViews {
        val v = RemoteViews(c.packageName, layout)
        v.setTextViewText(R.id.title, title)
        if (layout == R.layout.widget_big) v.setTextViewText(R.id.big, "")
        v.setTextViewText(R.id.subtitle, sub)
        v.setOnClickPendingIntent(R.id.root, click)
        return v.themed(hasBig = layout == R.layout.widget_big)
    }

    // ------------------------------------------------------------------ cerca de ti

    fun updateNear(c: Context, id: Int, pending: (() -> Unit)? = null) {
        val app = LeviatanApp.instance
        val mgr = AppWidgetManager.getInstance(c)
        val loc = app.location.lastKnown()
        val stop = loc?.let { app.repo.nearby(it.latitude, it.longitude, 1).firstOrNull() }
        if (stop == null) {
            mgr.updateAppWidget(id, simple(c, R.layout.widget_stop, "Cerca de ti", "Abre Leviatan con la ubicación activada", openApp(c, code = 9)))
            pending?.invoke(); return
        }
        val (s, d) = stop
        scope.launch {
            try {
                val live = withTimeoutOrNull(9000) { runCatching { app.repo.liveArrivals(s) }.getOrNull() }
                val list = live ?: app.repo.cachedLive(s.id)?.arrivals.orEmpty()
                val v = stopViews(c, NearWidget::class.java, id, s.name, s.number, list, 3, (if (live != null) "En directo" else "Sin conexión") + " · a $d m")
                v.setTextViewText(R.id.title, "Cerca de ti · ${s.name}")
                mgr.updateAppWidget(id, v)
            } finally {
                pending?.invoke()
            }
        }
    }

    // ------------------------------------------------------------------ favoritas

    fun updateFavorites(c: Context, id: Int, pending: (() -> Unit)? = null) {
        val app = LeviatanApp.instance
        val mgr = AppWidgetManager.getInstance(c)
        val favs = app.prefs.favorites.value.mapNotNull { app.repo.stop(it) }.take(4)
        if (favs.isEmpty()) {
            mgr.updateAppWidget(id, simple(c, R.layout.widget_stop, "Tus paradas", "Marca paradas con la estrella en Leviatan", openApp(c, code = 8)))
            pending?.invoke(); return
        }
        scope.launch {
            try {
                val lives = favs.map { s ->
                    s to (withTimeoutOrNull(8000) { runCatching { app.repo.liveArrivals(s) }.getOrNull() } ?: app.repo.cachedLive(s.id)?.arrivals.orEmpty())
                }
                val v = RemoteViews(c.packageName, R.layout.widget_stop)
                v.setTextViewText(R.id.title, "Tus paradas")
                val now = LocalTime.now(TransitRepository.ZONE)
                v.setTextViewText(R.id.subtitle, "En directo · ${"%02d:%02d".format(now.hour, now.minute)}")
                v.removeAllViews(R.id.rows)
                lives.forEach { (s, list) ->
                    val a = list.firstOrNull()
                    val r = RemoteViews(c.packageName, R.layout.widget_row)
                    r.setTextViewText(R.id.line, a?.line ?: "—")
                    val color = a?.let { app.repo.line(it.line)?.color?.toInt() }
                    if (color != null) {
                        r.setInt(R.id.line, "setBackgroundColor", color)
                        r.setTextColor(R.id.line, if (luminance(color) > 0.55) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
                    }
                    r.setTextViewText(R.id.head, s.name)
                    r.setTextViewText(R.id.min, a?.let { minutesText(it.minutes) } ?: "")
                    r.setTextColor(R.id.min, accent())
                    r.setOnClickPendingIntent(R.id.head, openApp(c, { it.putExtra(EXTRA_OPEN_STOP, s.id) }, 500 + s.number))
                    v.addView(R.id.rows, r)
                }
                v.setViewVisibility(R.id.empty, View.GONE)
                v.setOnClickPendingIntent(R.id.root, openApp(c, code = 8))
                v.setOnClickPendingIntent(R.id.refresh, refreshIntent(c, FavoritesWidget::class.java, id))
                mgr.updateAppWidget(id, v.themed())
            } finally {
                pending?.invoke()
            }
        }
    }

    // ------------------------------------------------------------------ tu viaje

    fun updateTrip(c: Context) {
        val ids = ids(c, TripWidget::class.java)
        if (ids.isEmpty()) return
        val mgr = AppWidgetManager.getInstance(c)
        val t = TripTracker.active.value
        val v: RemoteViews
        if (t == null) {
            v = RemoteViews(c.packageName, R.layout.widget_big)
            v.setTextViewText(R.id.title, "Tu viaje")
            v.setTextViewText(R.id.big, "Sin viaje en curso")
            v.setTextViewText(R.id.subtitle, "Busca una ruta y pulsa Empezar para seguirla aquí")
            v.setViewVisibility(R.id.progress, View.GONE)
            v.setViewVisibility(R.id.refresh, View.GONE)
            v.setOnClickPendingIntent(R.id.root, openApp(c, code = 7))
            v.themed(hasBig = true)
        } else {
            // Mismo diseño que la notificación: línea, minutos, paradas en puntos y llegada.
            v = RemoteViews(c.packageName, R.layout.widget_trip_live)
            v.setTextViewText(R.id.header, "Tu viaje · a ${t.journey.legs.last().to.name}")
            TripViews.fill(c, v, t, big = true)
            v.setTextColor(R.id.big, accent())
            v.setOnClickPendingIntent(R.id.root, TripService.openIntent(c))
            v.themed()
        }
        ids.forEach { mgr.updateAppWidget(it, v) }
    }

    // ------------------------------------------------------------------ trayecto

    fun updateRoute(c: Context, id: Int, pending: (() -> Unit)? = null) {
        val app = LeviatanApp.instance
        val mgr = AppWidgetManager.getInstance(c)
        val name = routeOf(c, id)
        val trip = app.prefs.trips.value.firstOrNull { it.name == name }
        if (trip == null) {
            mgr.updateAppWidget(id, simple(c, R.layout.widget_big, "Trayecto", "Toca para elegir uno de Mis trayectos", configIntent(c, id)))
            pending?.invoke(); return
        }
        val v0 = RemoteViews(c.packageName, R.layout.widget_big)
        v0.setTextViewText(R.id.title, "→ ${trip.name}")
        v0.setTextViewText(R.id.big, "Calculando…")
        v0.setOnClickPendingIntent(R.id.root, openApp(c, { it.putExtra(EXTRA_OPEN_ROUTE, trip.name) }, 100 + id))
        v0.setOnClickPendingIntent(R.id.refresh, refreshIntent(c, RouteWidget::class.java, id))
        mgr.updateAppWidget(id, v0.themed(hasBig = true))
        scope.launch {
            try {
                val v = RemoteViews(c.packageName, R.layout.widget_big)
                v.setTextViewText(R.id.title, "→ ${trip.name}")
                v.setOnClickPendingIntent(R.id.root, openApp(c, { it.putExtra(EXTRA_OPEN_ROUTE, trip.name) }, 100 + id))
                v.setOnClickPendingIntent(R.id.refresh, refreshIntent(c, RouteWidget::class.java, id))
                val best = withTimeoutOrNull(9000) { nextJourney(trip) }
                val bus = best?.buses?.firstOrNull()
                if (best == null) {
                    v.setTextViewText(R.id.big, "Sin ruta ahora")
                    v.setTextViewText(R.id.subtitle, "No encuentro buses para este trayecto")
                } else if (bus == null) {
                    v.setTextViewText(R.id.big, "Mejor andando")
                    v.setTextViewText(R.id.subtitle, "Llegas a las ${GuidanceEngine.clock(best.arrive)}")
                } else {
                    val line = app.repo.lineOfRoute(bus.routeId)?.shortName ?: bus.routeId
                    val stop = bus.from.stopId?.let { app.repo.stop(it) }
                    val live = stop?.let { s ->
                        runCatching { app.repo.liveArrivals(s) }.getOrNull()
                            ?.filter { it.line.equals(line, true) }?.minOfOrNull { it.minutes }
                    }
                    v.setTextViewText(R.id.big, "$line · " + (live?.let { minutesText(it) + " (directo)" } ?: "sale ${GuidanceEngine.clock(bus.start)}"))
                    v.setTextViewText(
                        R.id.subtitle,
                        "Desde ${bus.from.name} · sal a las ${GuidanceEngine.clock(best.depart)} y llegas a las ${GuidanceEngine.clock(best.arrive)}",
                    )
                }
                mgr.updateAppWidget(id, v.themed(hasBig = true))
            } finally {
                pending?.invoke()
            }
        }
    }

    private suspend fun nextJourney(t: SavedTrip): app.leviatan.data.Journey? {
        val app = LeviatanApp.instance
        fun pt(p: app.leviatan.data.Place): TripPoint? = if (p.isMyLocation()) {
            app.location.lastKnown()?.let { TripPoint("Tu ubicación", it.latitude, it.longitude) }
        } else TripPoint(p.label, p.lat, p.lon)
        val o = pt(t.origin) ?: return null
        val d = pt(t.destination) ?: return null
        val now = LocalTime.now(TransitRepository.ZONE).toSecondOfDay()
        val list = app.repo.planTrip(o, d, TransitRepository.today(), now, arriveBy = false)
        return list.minByOrNull { it.arrive }
    }

    const val EXTRA_OPEN_STOP = "open_stop"
    const val EXTRA_OPEN_ROUTE = "open_route"
}

abstract class BaseWidget : AppWidgetProvider() {
    abstract fun update(c: Context, id: Int, done: (() -> Unit)?)

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        var left = ids.size
        if (left == 0) { pending.finish(); return }
        Widgets.whenReady {
            ids.forEach { id -> update(context, id) { synchronized(this) { left--; if (left == 0) pending.finish() } } }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Widgets.ACTION_REFRESH) {
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
            if (id != -1) {
                val pending = goAsync()
                Widgets.whenReady { update(context, id) { pending.finish() } }
            }
            return
        }
        super.onReceive(context, intent)
    }
}

open class StopWidgetBase : BaseWidget() {
    override fun update(c: Context, id: Int, done: (() -> Unit)?) = Widgets.updateStop(c, javaClass, id, done)
}

class StopSmallWidget : StopWidgetBase()
class StopMediumWidget : StopWidgetBase()
class StopLargeWidget : StopWidgetBase()

class TripWidget : BaseWidget() {
    override fun update(c: Context, id: Int, done: (() -> Unit)?) { Widgets.updateTrip(c); done?.invoke() }
}

class RouteWidget : BaseWidget() {
    override fun update(c: Context, id: Int, done: (() -> Unit)?) = Widgets.updateRoute(c, id, done)
}

class NearWidget : BaseWidget() {
    override fun update(c: Context, id: Int, done: (() -> Unit)?) = Widgets.updateNear(c, id, done)
}

class FavoritesWidget : BaseWidget() {
    override fun update(c: Context, id: Int, done: (() -> Unit)?) = Widgets.updateFavorites(c, id, done)
}
