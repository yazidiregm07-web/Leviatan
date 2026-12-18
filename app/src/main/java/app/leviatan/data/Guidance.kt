package app.leviatan.data

import kotlin.math.roundToInt

/** Qué está pasando en el viaje ahora mismo. */
enum class GuidanceKind { LOCATING, LEAVE_AT, WALK, WAIT, ON_BUS, ALIGHT_NEXT, ALIGHT_NOW, ARRIVED }

/**
 * Indicación del viaje en curso.
 * [legIndex] es el tramo actual, [progress] va de 0 (salida) a 1 (llegada).
 */
data class Guidance(
    val title: String,
    val detail: String,
    val kind: GuidanceKind,
    val legIndex: Int = 0,
    val progress: Float = 0f,
    /** Distancia del tramo a pie, o metros hasta tu parada. */
    val metersLeft: Int? = null,
    /** Lejos del camino a pie (para recalcular el tramo). */
    val offRoute: Boolean = false,
    /** true si [metersLeft] se midió por las calles (si no, es en línea recta). */
    val streetMeters: Boolean = false,
) {
    companion object {
        val LOCATING = Guidance("Buscando tu ubicación…", "", GuidanceKind.LOCATING)
    }
}

object GuidanceEngine {

    /**
     * Antes de subir al bus: si todavía sobra tiempo, en vez de "Espera" o "Camina" se dice
     * a qué hora salir. [busInSec] son los segundos hasta que pasa el bus (directo o programado).
     */
    /** Paso tranquilo con cuestas (Vigo): 1,2 m/s. En línea recta se cuenta un 35 % más por las calles. */
    fun walkSeconds(g: Guidance): Int {
        val m = (g.metersLeft ?: 0).toDouble()
        return ((if (g.streetMeters) m else m * 1.35) / 1.2).toInt()
    }

    fun leaveAt(g: Guidance, nowSec: Int, busInSec: Int, line: String, stopName: String, marginSec: Int = 90): Guidance {
        // Solo antes de echar a andar: si ya estás en la parada, toca esperar, no «salir».
        if (g.kind != GuidanceKind.WALK) return g
        val walkSec = walkSeconds(g)
        val slack = busInSec - walkSec - marginSec
        if (slack < 90) return g
        val walkMin = (walkSec + 59) / 60
        val busMin = busInSec / 60
        return g.copy(
            title = "Sal a las ${clock(nowSec + slack)}",
            detail = "El $line pasa en $busMin min" + if (walkMin > 0) " · $walkMin min andando hasta $stopName" else " por $stopName",
            kind = GuidanceKind.LEAVE_AT,
        )
    }

    fun clock(secondsOfDay: Int): String {
        val s = ((secondsOfDay % 86_400) + 86_400) % 86_400
        return "%02d:%02d".format(s / 3600, s / 60 % 60)
    }

    fun meters(m: Int) = if (m < 1000) "$m m" else "%.1f km".format(m / 1000.0).replace('.', ',')

    /**
     * Calcula la indicación según tu posición. [lineName] traduce routeId a número de línea
     * y [stopOf] da las paradas (se pasan para poder probarlo sin Android).
     */
    fun compute(
        j: Journey,
        lat: Double,
        lon: Double,
        nowSec: Int,
        walkPaths: Map<WalkLeg, WalkPath> = emptyMap(),
        lineName: (String) -> String,
        stopOf: (String) -> Stop?,
        /** Velocidad del GPS en m/s (si se sabe): a más de 3,5 m/s vas en vehículo. */
        speedMps: Float? = null,
        /** Tramo de bus en el que ya te detectamos subido (para no perderlo en cada parada). */
        boardedLeg: Int? = null,
    ): Guidance {
        fun dist(p: TripPoint) = TransitRepository.distanceMeters(lat, lon, p.lat, p.lon).roundToInt()
        val total = (j.arrive - j.depart).coerceAtLeast(1)
        fun progressAt(sec: Int) = ((sec - j.depart).toFloat() / total).coerceIn(0f, 1f)

        // ¿Ya has llegado?
        val final = j.legs.last().to
        if (dist(final) < 40 && nowSec >= (j.buses.lastOrNull()?.start ?: j.depart) - 60) {
            return Guidance("Has llegado", final.name, GuidanceKind.ARRIVED, j.legs.lastIndex, 1f, 0)
        }
        // ¿Vas en un bus? Si estás cerca de su recorrido después de subir.
        for (leg in j.buses.asReversed()) {
            val stops = leg.stopIds.mapNotNull(stopOf)
            if (stops.size < 2) continue
            val nearest = stops.indices.minBy { TransitRepository.distanceMeters(lat, lon, stops[it].lat, stops[it].lon) }
            val d = TransitRepository.distanceMeters(lat, lon, stops[nearest].lat, stops[nearest].lon)
            // Ya bajado en la última parada y pasado un rato: toca andar.
            if (nearest == stops.lastIndex && nowSec > leg.end + 90) continue
            // Por horario (ya es la hora del bus) o porque te mueves en vehículo sobre su recorrido
            // (por ejemplo, si has cogido uno antes del previsto).
            val byTime = nowSec >= leg.start - 60 && d < 250
            val byMotion = (speedMps ?: 0f) >= 3.5f && d < 120 && nowSec >= leg.start - 45 * 60
            val byState = boardedLeg == j.legs.indexOf(leg) && d < 300
            if ((byTime || byMotion || byState) && nearest > 0) {
                val left = stops.size - 1 - nearest
                val line = lineName(leg.routeId)
                val idx = j.legs.indexOf(leg)
                val p = progressAt(leg.start + (leg.end - leg.start) * nearest / (stops.size - 1))
                return when {
                    left <= 0 -> Guidance("Bájate aquí: ${leg.to.name}", "Línea $line", GuidanceKind.ALIGHT_NOW, idx, p)
                    left == 1 -> Guidance("Bájate en la próxima", "${leg.to.name} · línea $line", GuidanceKind.ALIGHT_NEXT, idx, p)
                    else -> Guidance("Quedan $left paradas", "Bájate en ${leg.to.name} hacia las ${clock(leg.end)}", GuidanceKind.ON_BUS, idx, p)
                }
            }
        }
        // Si no, el siguiente paso pendiente.
        // Tramos a pie ya hechos (estás en su destino) se saltan.
        val next = j.legs.firstOrNull { it.end > nowSec - 60 && !(it is WalkLeg && it !== j.legs.last() && dist(it.to) < 40) }
            ?: j.legs.last()
        val idx = j.legs.indexOf(next)
        return when (next) {
            is WalkLeg -> {
                val d = dist(next.to)
                val path = next.path ?: walkPaths[next]
                var offRoute = false
                if (path != null && path.points.size >= 2) {
                    val line = Polyline(path.points)
                    offRoute = line.distanceTo(lat, lon) > 70 && d > 80
                    if (path.steps.size > 1 && d >= 30 && !offRoute) {
                        // Tu posición pegada al camino: se mide todo a lo largo de las calles.
                        val me = line.locate(lat, lon)
                        val left = (line.length - me).roundToInt()
                        val st = path.steps.drop(1).firstOrNull { line.locateAfter(it.lat, it.lon, 0.0) > me + 8 }
                        if (st != null) {
                            val toStep = (line.locate(st.lat, st.lon) - me).roundToInt().coerceAtLeast(0)
                            val title = if (toStep < 15) st.text else "En ${meters(toStep)}, ${st.text.replaceFirstChar { it.lowercase() }}"
                            val p = progressAt(next.start + ((next.end - next.start) * (me / line.length.coerceAtLeast(1.0))).toInt())
                            return Guidance(title, "Hasta ${next.to.name}: ${meters(left)}", GuidanceKind.WALK, idx, p, left, streetMeters = true)
                        }
                    }
                }
                if (next === j.legs.last()) {
                    if (d < 40) Guidance("Has llegado", next.to.name, GuidanceKind.ARRIVED, idx, 1f, 0)
                    else Guidance("Camina hasta ${next.to.name}", "${meters(d)} · llegas hacia las ${clock(next.end)}", GuidanceKind.WALK, idx, progressAt(nowSec), d, offRoute)
                } else {
                    val bus = j.legs.getOrNull(idx + 1) as? BusLeg
                    val wait = bus?.let { ((it.start - nowSec) / 60).coerceAtLeast(0) }
                    Guidance(
                        "Camina hasta ${next.to.name}",
                        meters(d) + (bus?.let { " · el ${lineName(it.routeId)} sale en $wait min" } ?: ""),
                        GuidanceKind.WALK, idx, progressAt(nowSec), d, offRoute,
                    )
                }
            }
            is BusLeg -> {
                val d = dist(next.from)
                val wait = ((next.start - nowSec) / 60).coerceAtLeast(0)
                if (d < 60) Guidance(
                    "Espera el ${lineName(next.routeId)}",
                    "Sale a las ${clock(next.start)} (en $wait min) · dirección ${next.headsign}",
                    GuidanceKind.WAIT, idx, progressAt(nowSec), d,
                )
                else Guidance(
                    "Ve a ${next.from.name}",
                    "${meters(d)} · el ${lineName(next.routeId)} sale a las ${clock(next.start)}",
                    GuidanceKind.WALK, idx, progressAt(nowSec), d,
                )
            }
        }
    }
}
