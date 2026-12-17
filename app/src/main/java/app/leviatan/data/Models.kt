package app.leviatan.data

/** Una parada de Vitrasa tal como viene en el GTFS. */
data class Stop(
    /** stop_id del GTFS (interno). */
    val id: String,
    /** Número que aparece en el poste y que usa el directo (P006930 -> 6930). */
    val number: Int,
    val name: String,
    val lat: Double,
    val lon: Double,
)

/** Una línea (route del GTFS). */
data class Line(
    val id: String,
    val shortName: String,
    val longName: String,
    /** Color ARGB. */
    val color: Long,
)

/** Un bus que llega a una parada según el directo del Concello. */
data class LiveArrival(
    val line: String,
    val headsign: String,
    val minutes: Int,
    val meters: Int,
)

/** Una salida programada según el horario GTFS. */
data class ScheduledDeparture(
    val line: String,
    val headsign: String,
    /** Segundos desde la medianoche de hoy (puede ser negativo o > 86400). */
    val secondsOfDay: Int,
    val tripId: String,
)

data class DataStatus(
    val loaded: Boolean,
    val updating: Boolean = false,
    val error: String? = null,
    /** Último día (yyyyMMdd) con horarios. */
    val validUntil: Int? = null,
)

/** Línea con el destino de cada sentido (0 y 1). */
data class LineInfo(
    val line: Line,
    val headsigns: Map<Int, String>,
)

/** Último directo recibido de una parada. */
data class CachedLive(val arrivals: List<LiveArrival>, val at: Long)
