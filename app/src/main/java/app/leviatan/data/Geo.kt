package app.leviatan.data

/** Recorrido con distancias acumuladas en metros, para colocar buses sobre él. */
class Polyline(val points: List<DoubleArray>) {

    /** cumulative[i] = metros desde el inicio hasta el punto i. */
    val cumulative: DoubleArray = DoubleArray(points.size).also { acc ->
        for (i in 1 until points.size) {
            acc[i] = acc[i - 1] + TransitRepository.distanceMeters(
                points[i - 1][0], points[i - 1][1], points[i][0], points[i][1],
            )
        }
    }

    val length: Double get() = cumulative.lastOrNull() ?: 0.0

    /**
     * Distancia a lo largo del recorrido del punto más cercano a (lat, lon), proyectando
     * sobre cada tramo (no solo los vértices), para cortar el trazado justo en la parada.
     */
    fun locate(lat: Double, lon: Double): Double = locateAfter(lat, lon, 0.0)

    /** Como [locate], pero solo mira a partir de [from] metros (para líneas circulares). */
    fun locateAfter(lat: Double, lon: Double, from: Double): Double {
        if (points.size < 2) return 0.0
        val kx = 111_320.0 * kotlin.math.cos(Math.toRadians(lat))
        val ky = 110_574.0
        var best = length
        var bestD = Double.MAX_VALUE
        for (i in 1 until points.size) {
            if (cumulative[i] < from) continue
            val ax = (points[i - 1][1] - lon) * kx; val ay = (points[i - 1][0] - lat) * ky
            val bx = (points[i][1] - lon) * kx; val by = (points[i][0] - lat) * ky
            val dx = bx - ax; val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
            val px = ax + t * dx; val py = ay + t * dy
            val d = px * px + py * py
            if (d < bestD) {
                bestD = d
                best = (cumulative[i - 1] + t * (cumulative[i] - cumulative[i - 1])).coerceAtLeast(from)
            }
        }
        return best
    }

    /** Distancia en metros desde (lat, lon) al punto más cercano del recorrido. */
    fun distanceTo(lat: Double, lon: Double): Double {
        if (points.isEmpty()) return Double.MAX_VALUE
        if (points.size == 1) return TransitRepository.distanceMeters(lat, lon, points[0][0], points[0][1])
        val kx = 111_320.0 * kotlin.math.cos(Math.toRadians(lat))
        val ky = 110_574.0
        var best = Double.MAX_VALUE
        for (i in 1 until points.size) {
            val ax = (points[i - 1][1] - lon) * kx; val ay = (points[i - 1][0] - lat) * ky
            val bx = (points[i][1] - lon) * kx; val by = (points[i][0] - lat) * ky
            val dx = bx - ax; val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
            val px = ax + t * dx; val py = ay + t * dy
            val d = px * px + py * py
            if (d < best) best = d
        }
        return kotlin.math.sqrt(best)
    }

    /** Punto (lat, lon) a [dist] metros del inicio. */
    fun pointAt(dist: Double): DoubleArray {
        if (points.isEmpty()) return doubleArrayOf(0.0, 0.0)
        val d = dist.coerceIn(0.0, length)
        var lo = 0
        var hi = cumulative.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (cumulative[mid] < d) lo = mid + 1 else hi = mid
        }
        if (lo == 0) return points[0]
        val a = points[lo - 1]; val b = points[lo]
        val seg = cumulative[lo] - cumulative[lo - 1]
        val t = if (seg <= 0) 0.0 else (d - cumulative[lo - 1]) / seg
        return doubleArrayOf(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)
    }
}

/** Bus colocado en el mapa (posición estimada a partir de los metros del directo). */
data class BusPosition(
    val lat: Double,
    val lon: Double,
    val line: String,
    val headsign: String,
    val minutes: Int,
    /** Metros a lo largo del recorrido (para ordenar y quitar duplicados). */
    val along: Double = 0.0,
    /** Recorrido por el que avanza (para moverlo entre lecturas del directo). */
    val track: Polyline? = null,
    /** Hasta dónde puede avanzar como mucho (la parada a la que llega). */
    val limit: Double = Double.MAX_VALUE,
    /** Velocidad prevista en m/s. */
    val speed: Double = 0.0,
    /** Momento de la lectura del directo. */
    val at: Long = System.currentTimeMillis(),
    /** Identifica el mismo bus entre lecturas. */
    val key: String = "",
)

/**
 * Predicción del movimiento de un bus entre lecturas del directo (que llegan cada 30–60 s
 * y en minutos enteros).
 */
object BusPredictor {
    /** Velocidad para cubrir [meters] en el tiempo que da el directo (mitad del minuto incluida). */
    fun etaSpeed(meters: Int, minutes: Int): Double {
        if (meters <= 0) return 0.0
        val sec = if (minutes <= 0) 30.0 else minutes * 60.0 + 30.0
        return (meters / sec).coerceIn(1.0, 12.0)
    }

    /**
     * Mezcla la velocidad del directo con la observada entre dos lecturas del mismo bus
     * (si es creíble), para que avance a su ritmo real.
     */
    fun blend(eta: Double, prevAlong: Double?, prevAt: Long?, along: Double, at: Long): Double {
        if (prevAlong == null || prevAt == null) return eta
        val dt = (at - prevAt) / 1000.0
        if (dt < 8 || dt > 180) return eta
        val obs = (along - prevAlong) / dt
        if (obs < 0.3 || obs > 16) return eta
        return 0.55 * eta + 0.45 * obs
    }

    /** Dónde debería ir el bus ahora, sin pasar de su parada. */
    fun predict(b: BusPosition, now: Long): Double {
        if (b.track == null || b.along < 0) return b.along
        val dt = ((now - b.at) / 1000.0).coerceIn(0.0, 90.0)
        return (b.along + b.speed * dt).coerceAtMost(b.limit)
    }

    /**
     * Posición a enseñar: va hacia la predicción sin saltos. Si la nueva lectura lo pone
     * un poco por detrás, se queda quieto en vez de retroceder.
     */
    fun smooth(shown: Double?, target: Double): Double = when {
        shown == null || kotlin.math.abs(target - shown) > 700 -> target
        target < shown && shown - target < 150 -> shown
        else -> shown + (target - shown) * 0.45
    }
}

/** Recorrido de una línea listo para dibujar. */
data class RouteShape(val points: List<DoubleArray>, val color: Long, val dashed: Boolean = false)

/** Por dónde viene un bus a tu parada: su posición, el camino que le queda y las paradas siguientes. */
data class ArrivalTrack(
    val bus: BusPosition?,
    /** Recorrido desde el bus hasta tu parada. */
    val approach: List<DoubleArray>,
    /** Recorrido desde tu parada hasta el final. */
    val ahead: List<DoubleArray>,
    val color: Long,
    /** Tu parada y las siguientes. */
    val nextStops: List<Stop>,
)
