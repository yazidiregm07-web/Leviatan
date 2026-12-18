package app.leviatan.trip

import android.content.Context
import app.leviatan.LeviatanApp
import app.leviatan.R
import app.leviatan.data.BusLeg
import app.leviatan.data.GuidanceEngine
import app.leviatan.data.GuidanceKind
import app.leviatan.data.TransitRepository

/** Pinta el viaje en curso (notificación y widget Tu viaje comparten el mismo diseño). */
object TripViews {
    /** Próximo bus que tienes que coger (el del tramo actual o el siguiente). */
    fun nextBus(t: ActiveTrip): BusLeg? {
        val idx = t.guidance.legIndex
        if (t.guidance.kind == GuidanceKind.ON_BUS || t.guidance.kind == GuidanceKind.ALIGHT_NEXT || t.guidance.kind == GuidanceKind.ALIGHT_NOW) {
            return t.journey.legs.drop(idx + 1).filterIsInstance<BusLeg>().firstOrNull()
        }
        return t.journey.legs.drop(idx).filterIsInstance<BusLeg>().firstOrNull()
    }

    /** Tramo de bus que manda en la notificación y en qué parada vas (índice). */
    fun busFocus(t: ActiveTrip): Pair<BusLeg, Int>? {
        val app = LeviatanApp.instance
        val g = t.guidance
        val onBus = g.kind in setOf(GuidanceKind.ON_BUS, GuidanceKind.ALIGHT_NEXT, GuidanceKind.ALIGHT_NOW)
        val leg = if (onBus) t.journey.legs.getOrNull(g.legIndex) as? BusLeg else nextBus(t)
        leg ?: return null
        if (!onBus) return leg to 0
        val lat = t.lastLat ?: return leg to 0
        val lon = t.lastLon ?: return leg to 0
        val stops = leg.stopIds.mapNotNull { app.repo.stop(it) }
        val i = stops.indices.minByOrNull { TransitRepository.distanceMeters(lat, lon, stops[it].lat, stops[it].lon) } ?: 0
        return leg to i
    }

    private fun stopLabel(p: app.leviatan.data.TripPoint): String {
        val n = p.stopId?.let { LeviatanApp.instance.repo.stop(it)?.number }
        return if (n != null) "${p.name} (nº $n)" else p.name
    }

    fun fill(ctx: Context, v: android.widget.RemoteViews, t: ActiveTrip, big: Boolean) {
        val packageName = ctx.packageName
        val app = LeviatanApp.instance
        val g = t.guidance
        val focus = busFocus(t)
        val leg = focus?.first
        val line = leg?.let { app.repo.lineOfRoute(it.routeId)?.shortName ?: it.routeId }
        val onBus = g.kind in setOf(GuidanceKind.ON_BUS, GuidanceKind.ALIGHT_NEXT, GuidanceKind.ALIGHT_NOW)

        // Chapa de la línea (o "A pie" si ya no quedan buses).
        if (line != null) {
            v.setTextViewText(R.id.badge, line)
            val c = app.repo.line(line)?.color?.toInt()
            if (c != null) {
                v.setInt(R.id.badge, "setBackgroundColor", c)
                val lum = (0.299 * (c shr 16 and 0xFF) + 0.587 * (c shr 8 and 0xFF) + 0.114 * (c and 0xFF)) / 255
                v.setTextColor(R.id.badge, if (lum > 0.55) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            }
        } else {
            v.setTextViewText(R.id.badge, "A pie")
        }

        // Título, detalle y número grande.
        when {
            onBus && leg != null -> {
                v.setTextViewText(R.id.title, g.title)
                v.setTextViewText(R.id.sub, "Bájate en ${stopLabel(leg.to)}")
                v.setTextViewText(R.id.big, GuidanceEngine.clock(leg.end))
                v.setTextViewText(R.id.bigLabel, "bajas")
            }
            leg != null -> {
                v.setTextViewText(R.id.title, if (g.kind == GuidanceKind.WAIT) "Pasa por ${stopLabel(leg.from)}" else g.title)
                v.setTextViewText(
                    R.id.sub,
                    if (g.kind == GuidanceKind.LEAVE_AT) g.detail else "${GuidanceEngine.clock(leg.start)} · dirección ${leg.headsign}",
                )
                val live = t.nextBusLive
                if (live != null) {
                    v.setTextViewText(R.id.big, if (live <= 0) "ya" else "$live min")
                    v.setTextViewText(R.id.bigLabel, "en directo")
                } else {
                    v.setTextViewText(R.id.big, GuidanceEngine.clock(leg.start))
                    v.setTextViewText(R.id.bigLabel, "programado")
                }
            }
            else -> {
                v.setTextViewText(R.id.title, g.title)
                v.setTextViewText(R.id.sub, g.detail)
                v.setTextViewText(R.id.big, GuidanceEngine.clock(t.journey.arrive))
                v.setTextViewText(R.id.bigLabel, "llegas")
            }
        }
        if (!big) return

        // Paradas del bus en puntos (las ya pasadas, rellenas).
        v.removeAllViews(R.id.dots)
        if (leg != null) {
            val n = leg.stopIds.size
            val current = focus.second
            val idx = if (n <= 10) (0 until n).toList()
            else ((0 until 10).map { it * (n - 1) / 9 } + current).distinct().sorted()
            idx.forEachIndexed { k, i ->
                val passed = onBus && i <= current
                val dot = android.widget.RemoteViews(packageName, if (k == 0) R.layout.notif_dot_first else R.layout.notif_dot)
                dot.setImageViewResource(
                    R.id.dot,
                    when {
                        i == n - 1 -> R.drawable.notif_dot_end
                        passed || (k == 0 && !onBus) -> R.drawable.notif_dot_full
                        else -> R.drawable.notif_dot_empty
                    },
                )
                if (k > 0) dot.setInt(R.id.seg, "setImageAlpha", if (passed) 255 else 120)
                v.addView(R.id.dots, dot)
            }
            v.setTextViewText(R.id.fromStop, leg.from.name)
            v.setTextViewText(R.id.toStop, leg.to.name)
        } else {
            v.setTextViewText(R.id.fromStop, "")
            v.setTextViewText(R.id.toStop, t.journey.legs.last().to.name)
        }
        v.setTextViewText(
            R.id.chip,
            when (g.kind) {
                GuidanceKind.LEAVE_AT -> "Aún no hace falta salir"
                GuidanceKind.LOCATING -> "Buscando tu ubicación"
                GuidanceKind.WALK -> if (leg != null) "Camina a la parada" else "Camina al destino"
                GuidanceKind.WAIT -> "Espera en la parada"
                GuidanceKind.ON_BUS -> "En el bus"
                GuidanceKind.ALIGHT_NEXT -> "Bájate en la próxima"
                GuidanceKind.ALIGHT_NOW -> "Bájate aquí"
                GuidanceKind.ARRIVED -> "Has llegado"
            },
        )
        v.setTextViewText(R.id.arrive, "llegas ${GuidanceEngine.clock(t.journey.arrive)}")
    }

}
