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

    /** Distancia a lo largo del recorrido del punto más cercano a (lat, lon). */
    fun locate(lat: Double, lon: Double): Double {
        var best = 0
        var bestD = Double.MAX_VALUE
        for (i in points.indices) {
            val d = TransitRepository.distanceMeters(lat, lon, points[i][0], points[i][1])
            if (d < bestD) { bestD = d; best = i }
        }
        return cumulative.getOrElse(best) { 0.0 }
    }

    /** Como [locate], pero solo mira a partir de [from] metros (para líneas circulares). */
    fun locateAfter(lat: Double, lon: Double, from: Double): Double {
        var best = -1
        var bestD = Double.MAX_VALUE
        for (i in points.indices) {
            if (cumulative[i] < from) continue
            val d = TransitRepository.distanceMeters(lat, lon, points[i][0], points[i][1])
            if (d < bestD) { bestD = d; best = i }
        }
        return if (best < 0) length else cumulative[best]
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
)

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
