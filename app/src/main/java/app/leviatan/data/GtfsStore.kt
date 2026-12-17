package app.leviatan.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Base de datos local con los horarios de Vitrasa.
 *
 * El GTFS del Concello solo cubre unos dos días y se regenera a diario, así que
 * la app lo descarga en el propio móvil y construye esta base de datos.
 * Se importa en un archivo temporal y luego se sustituye, para que la app siga
 * funcionando con los datos anteriores mientras tanto.
 */
class GtfsStore(context: Context) {

    private val dbFile: File = context.getDatabasePath("gtfs.db")
    private val tmpFile: File = context.getDatabasePath("gtfs_tmp.db")

    @Volatile
    private var db: SQLiteDatabase? = null

    init {
        dbFile.parentFile?.mkdirs()
        open()
    }

    val isLoaded: Boolean get() = db != null

    /** false si la base de datos es de una versión antigua sin recorridos: hay que reimportar. */
    val isCurrentSchema: Boolean
        get() = db?.let { d ->
            runCatching {
                d.rawQuery("SELECT COUNT(*) FROM shapes", null).use { it.moveToFirst() && it.getInt(0) > 0 }
            }.getOrDefault(false)
        } ?: false

    private fun open() {
        db = if (dbFile.exists()) {
            runCatching {
                SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY)
            }.getOrNull()?.takeIf { hasSchema(it) }
        } else null
    }

    private fun hasSchema(d: SQLiteDatabase): Boolean = runCatching {
        d.rawQuery("SELECT COUNT(*) FROM stops", null).use { it.moveToFirst() && it.getInt(0) > 0 }
    }.getOrDefault(false)

    // ---------------------------------------------------------------- import

    /** Importa un zip GTFS desde [input]. Lanza excepción si algo falla. */
    @Synchronized
    fun importZip(input: InputStream) {
        tmpFile.delete()
        File(tmpFile.path + "-journal").delete()
        val out = SQLiteDatabase.openOrCreateDatabase(tmpFile, null)
        try {
            out.execSQL("PRAGMA synchronous=OFF")
            // PRAGMA journal_mode devuelve una fila: en Android hay que usar rawQuery.
            out.rawQuery("PRAGMA journal_mode=OFF", null).use { it.moveToFirst() }
            createSchema(out)
            out.beginTransaction()
            try {
                ZipInputStream(input.buffered(64 * 1024)).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        val name = entry.name.substringAfterLast('/')
                        val reader = zip.bufferedReader(Charsets.UTF_8)
                        when (name) {
                            "stops.txt" -> importStops(out, CsvReader(reader))
                            "routes.txt" -> importRoutes(out, CsvReader(reader))
                            "trips.txt" -> importTrips(out, CsvReader(reader))
                            "stop_times.txt" -> importStopTimes(out, CsvReader(reader))
                            "calendar_dates.txt" -> importCalendarDates(out, CsvReader(reader))
                            "calendar.txt" -> importCalendar(out, CsvReader(reader))
                            "shapes.txt" -> importShapes(out, CsvReader(reader))
                        }
                    }
                }
                out.execSQL(
                    "INSERT INTO stop_lines(stop_id, route_id) " +
                        "SELECT DISTINCT st.stop_id, t.route_id FROM stop_times st " +
                        "JOIN trips t ON t.trip_id = st.trip_id"
                )
                out.execSQL("CREATE INDEX idx_st_stop ON stop_times(stop_id, dep)")
                out.execSQL("CREATE INDEX idx_st_trip ON stop_times(trip_id, seq)")
                out.execSQL("CREATE INDEX idx_sd_date ON service_dates(date)")
                out.execSQL("CREATE INDEX idx_sl_stop ON stop_lines(stop_id)")
                out.execSQL("CREATE INDEX idx_shapes ON shapes(shape_id, seq)")
                out.setTransactionSuccessful()
            } finally {
                out.endTransaction()
            }
            check(hasSchema(out)) { "El GTFS no trae paradas" }
        } finally {
            out.close()
        }
        // Sustituir la base de datos.
        db?.close()
        db = null
        dbFile.delete()
        if (!tmpFile.renameTo(dbFile)) {
            tmpFile.copyTo(dbFile, overwrite = true)
            tmpFile.delete()
        }
        open()
    }

    private fun createSchema(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE stops(stop_id TEXT PRIMARY KEY, number INTEGER, name TEXT, lat REAL, lon REAL)")
        d.execSQL("CREATE TABLE routes(route_id TEXT PRIMARY KEY, short_name TEXT, long_name TEXT, color INTEGER)")
        d.execSQL("CREATE TABLE trips(trip_id TEXT PRIMARY KEY, route_id TEXT, service_id TEXT, headsign TEXT, direction INTEGER, shape_id TEXT)")
        d.execSQL("CREATE TABLE stop_times(trip_id TEXT, stop_id TEXT, seq INTEGER, arr INTEGER, dep INTEGER)")
        d.execSQL("CREATE TABLE service_dates(service_id TEXT, date INTEGER)")
        d.execSQL("CREATE TABLE stop_lines(stop_id TEXT, route_id TEXT)")
        d.execSQL("CREATE TABLE shapes(shape_id TEXT, seq INTEGER, lat REAL, lon REAL)")
    }

    private fun importStops(d: SQLiteDatabase, csv: CsvReader) {
        val iId = csv.index("stop_id"); val iCode = csv.index("stop_code")
        val iName = csv.index("stop_name"); val iLat = csv.index("stop_lat"); val iLon = csv.index("stop_lon")
        val iType = csv.index("location_type")
        val st = d.compileStatement("INSERT OR REPLACE INTO stops VALUES(?,?,?,?,?)")
        csv.forEachRow { r ->
            if (iType >= 0 && r.getOrNull(iType)?.let { it.isNotEmpty() && it != "0" } == true) return@forEachRow
            val id = r.getOrNull(iId) ?: return@forEachRow
            st.bindString(1, id)
            st.bindLong(2, parseStopNumber(r.getOrNull(iCode).orEmpty(), id).toLong())
            st.bindString(3, cleanName(r.getOrNull(iName).orEmpty()))
            st.bindDouble(4, r.getOrNull(iLat)?.toDoubleOrNull() ?: return@forEachRow)
            st.bindDouble(5, r.getOrNull(iLon)?.toDoubleOrNull() ?: return@forEachRow)
            st.executeInsert()
        }
    }

    private fun importRoutes(d: SQLiteDatabase, csv: CsvReader) {
        val iId = csv.index("route_id"); val iShort = csv.index("route_short_name")
        val iLong = csv.index("route_long_name"); val iColor = csv.index("route_color")
        val st = d.compileStatement("INSERT OR REPLACE INTO routes VALUES(?,?,?,?)")
        csv.forEachRow { r ->
            st.bindString(1, r.getOrNull(iId) ?: return@forEachRow)
            st.bindString(2, r.getOrNull(iShort).orEmpty().trim())
            st.bindString(3, cleanName(r.getOrNull(iLong).orEmpty()))
            st.bindLong(4, parseColor(r.getOrNull(iColor).orEmpty()))
            st.executeInsert()
        }
    }

    private fun importTrips(d: SQLiteDatabase, csv: CsvReader) {
        val iRoute = csv.index("route_id"); val iService = csv.index("service_id")
        val iTrip = csv.index("trip_id"); val iHead = csv.index("trip_headsign")
        val iDir = csv.index("direction_id"); val iShape = csv.index("shape_id")
        val st = d.compileStatement("INSERT OR REPLACE INTO trips VALUES(?,?,?,?,?,?)")
        csv.forEachRow { r ->
            st.bindString(1, r.getOrNull(iTrip) ?: return@forEachRow)
            st.bindString(2, r.getOrNull(iRoute).orEmpty())
            st.bindString(3, r.getOrNull(iService).orEmpty())
            st.bindString(4, cleanName(r.getOrNull(iHead).orEmpty()))
            st.bindLong(5, r.getOrNull(iDir)?.toLongOrNull() ?: 0)
            st.bindString(6, r.getOrNull(iShape).orEmpty())
            st.executeInsert()
        }
    }

    private fun importStopTimes(d: SQLiteDatabase, csv: CsvReader) {
        val iTrip = csv.index("trip_id"); val iStop = csv.index("stop_id")
        val iSeq = csv.index("stop_sequence"); val iArr = csv.index("arrival_time")
        val iDep = csv.index("departure_time")
        val st = d.compileStatement("INSERT INTO stop_times VALUES(?,?,?,?,?)")
        csv.forEachRow { r ->
            val arr = parseGtfsTime(r.getOrNull(iArr).orEmpty())
            val dep = parseGtfsTime(r.getOrNull(iDep).orEmpty()).takeIf { it >= 0 } ?: arr
            if (dep < 0) return@forEachRow
            st.bindString(1, r.getOrNull(iTrip) ?: return@forEachRow)
            st.bindString(2, r.getOrNull(iStop) ?: return@forEachRow)
            st.bindLong(3, r.getOrNull(iSeq)?.toLongOrNull() ?: 0)
            st.bindLong(4, (if (arr >= 0) arr else dep).toLong())
            st.bindLong(5, dep.toLong())
            st.executeInsert()
        }
    }

    private fun importCalendarDates(d: SQLiteDatabase, csv: CsvReader) {
        val iService = csv.index("service_id"); val iDate = csv.index("date"); val iType = csv.index("exception_type")
        val add = d.compileStatement("INSERT INTO service_dates VALUES(?,?)")
        val del = d.compileStatement("DELETE FROM service_dates WHERE service_id=? AND date=?")
        csv.forEachRow { r ->
            val service = r.getOrNull(iService) ?: return@forEachRow
            val date = r.getOrNull(iDate)?.toLongOrNull() ?: return@forEachRow
            val stmt = if (r.getOrNull(iType) == "2") del else add
            stmt.bindString(1, service); stmt.bindLong(2, date); stmt.execute()
        }
    }

    private fun importShapes(d: SQLiteDatabase, csv: CsvReader) {
        val iId = csv.index("shape_id"); val iLat = csv.index("shape_pt_lat")
        val iLon = csv.index("shape_pt_lon"); val iSeq = csv.index("shape_pt_sequence")
        val st = d.compileStatement("INSERT INTO shapes VALUES(?,?,?,?)")
        csv.forEachRow { r ->
            st.bindString(1, r.getOrNull(iId) ?: return@forEachRow)
            st.bindLong(2, r.getOrNull(iSeq)?.toLongOrNull() ?: 0)
            st.bindDouble(3, r.getOrNull(iLat)?.toDoubleOrNull() ?: return@forEachRow)
            st.bindDouble(4, r.getOrNull(iLon)?.toDoubleOrNull() ?: return@forEachRow)
            st.executeInsert()
        }
    }

    /** calendar.txt: expande cada servicio a fechas concretas. */
    private fun importCalendar(d: SQLiteDatabase, csv: CsvReader) {
        val days = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday").map(csv::index)
        val iService = csv.index("service_id"); val iStart = csv.index("start_date"); val iEnd = csv.index("end_date")
        val add = d.compileStatement("INSERT INTO service_dates VALUES(?,?)")
        val fmt = java.time.format.DateTimeFormatter.BASIC_ISO_DATE
        csv.forEachRow { r ->
            val service = r.getOrNull(iService) ?: return@forEachRow
            val start = runCatching { java.time.LocalDate.parse(r[iStart], fmt) }.getOrNull() ?: return@forEachRow
            val end = runCatching { java.time.LocalDate.parse(r[iEnd], fmt) }.getOrNull() ?: return@forEachRow
            var day = start
            var guard = 0
            while (!day.isAfter(end) && guard++ < 400) {
                if (r.getOrNull(days[day.dayOfWeek.value - 1]) == "1") {
                    add.bindString(1, service); add.bindLong(2, day.format(fmt).toLong()); add.execute()
                }
                day = day.plusDays(1)
            }
        }
    }

    // ---------------------------------------------------------------- queries

    fun allStops(): List<Stop> {
        val d = db ?: return emptyList()
        val out = ArrayList<Stop>(1200)
        d.rawQuery("SELECT stop_id, number, name, lat, lon FROM stops", null).use { c ->
            while (c.moveToNext()) {
                out += Stop(c.getString(0), c.getInt(1), c.getString(2), c.getDouble(3), c.getDouble(4))
            }
        }
        return out
    }

    fun allLines(): List<Line> {
        val d = db ?: return emptyList()
        val out = ArrayList<Line>()
        d.rawQuery("SELECT route_id, short_name, long_name, color FROM routes", null).use { c ->
            while (c.moveToNext()) out += Line(c.getString(0), c.getString(1), c.getString(2), c.getLong(3))
        }
        return out
    }

    /** stop_id -> route_ids que pasan por ella. */
    fun stopLines(): Map<String, List<String>> {
        val d = db ?: return emptyMap()
        val out = HashMap<String, MutableList<String>>()
        d.rawQuery("SELECT stop_id, route_id FROM stop_lines", null).use { c ->
            while (c.moveToNext()) out.getOrPut(c.getString(0)) { ArrayList() } += c.getString(1)
        }
        return out
    }

    /** Último día con servicio, como yyyyMMdd. */
    fun lastServiceDate(): Int? {
        val d = db ?: return null
        return d.rawQuery("SELECT MAX(date) FROM service_dates", null).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getInt(0) else null
        }
    }

    /**
     * Salidas programadas de una parada entre [fromSec] y [toSec] (segundos desde la
     * medianoche de [date]). Incluye los viajes del día anterior que pasan de las 24:00.
     */
    fun departures(stopId: String, date: Int, yesterday: Int, fromSec: Int, toSec: Int, limit: Int = 40): List<ScheduledDeparture> {
        val d = db ?: return emptyList()
        val sql = """
            SELECT r.short_name, t.headsign, st.dep - ?, st.trip_id
            FROM stop_times st
            JOIN trips t ON t.trip_id = st.trip_id
            JOIN routes r ON r.route_id = t.route_id
            WHERE st.stop_id = ? AND st.dep BETWEEN ? AND ?
              AND t.service_id IN (SELECT service_id FROM service_dates WHERE date = ?)
              AND st.seq < (SELECT MAX(s2.seq) FROM stop_times s2 WHERE s2.trip_id = st.trip_id)
        """.trimIndent()
        val out = ArrayList<ScheduledDeparture>()
        fun run(offset: Int, day: Int) {
            d.rawQuery(
                sql,
                arrayOf(offset.toString(), stopId, (fromSec + offset).toString(), (toSec + offset).toString(), day.toString()),
            ).use { c ->
                while (c.moveToNext()) out += ScheduledDeparture(c.getString(0), c.getString(1), c.getInt(2), c.getString(3))
            }
        }
        run(0, date)
        run(86400, yesterday)
        return out.sortedBy { it.secondsOfDay }.take(limit)
    }

    /** Destinos de cada línea: route_id -> (sentido -> cabecera más habitual). */
    fun lineHeadsigns(): Map<String, Map<Int, String>> {
        val d = db ?: return emptyMap()
        val out = HashMap<String, MutableMap<Int, Pair<String, Int>>>()
        d.rawQuery(
            "SELECT route_id, direction, headsign, COUNT(*) FROM trips GROUP BY route_id, direction, headsign",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                val m = out.getOrPut(c.getString(0)) { HashMap() }
                val dir = c.getInt(1)
                val count = c.getInt(3)
                if ((m[dir]?.second ?: -1) < count) m[dir] = c.getString(2) to count
            }
        }
        return out.mapValues { (_, m) -> m.mapValues { it.value.first } }
    }

    /** Paradas en orden de una línea y sentido (las del viaje con más paradas). */
    fun lineStopIds(routeId: String, direction: Int): List<String> {
        val d = db ?: return emptyList()
        val trip = d.rawQuery(
            "SELECT t.trip_id FROM trips t JOIN stop_times st ON st.trip_id = t.trip_id " +
                "WHERE t.route_id = ? AND t.direction = ? GROUP BY t.trip_id ORDER BY COUNT(*) DESC LIMIT 1",
            arrayOf(routeId, direction.toString()),
        ).use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: return emptyList()
        val out = ArrayList<String>()
        d.rawQuery("SELECT stop_id FROM stop_times WHERE trip_id = ? ORDER BY seq", arrayOf(trip)).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    /** Todas las horas de paso (segundos) de una línea y sentido por una parada en [date]. */
    fun lineTimesAtStop(routeId: String, direction: Int, stopId: String, date: Int): List<Int> {
        val d = db ?: return emptyList()
        val out = ArrayList<Int>()
        d.rawQuery(
            "SELECT st.dep FROM stop_times st JOIN trips t ON t.trip_id = st.trip_id " +
                "WHERE st.stop_id = ? AND t.route_id = ? AND t.direction = ? " +
                "AND t.service_id IN (SELECT service_id FROM service_dates WHERE date = ?) ORDER BY st.dep",
            arrayOf(stopId, routeId, direction.toString(), date.toString()),
        ).use { c -> while (c.moveToNext()) out += c.getInt(0) }
        return out.distinct()
    }

    /** Parada de la línea y sentido por la que pasan más viajes (para el horario por defecto). */
    fun busiestStopId(routeId: String, direction: Int): String? {
        val d = db ?: return null
        return d.rawQuery(
            "SELECT st.stop_id FROM stop_times st JOIN trips t ON t.trip_id = st.trip_id " +
                "WHERE t.route_id = ? AND t.direction = ? GROUP BY st.stop_id ORDER BY COUNT(*) DESC, MIN(st.seq) LIMIT 1",
            arrayOf(routeId, direction.toString()),
        ).use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }

    /** Puntos (lat, lon) de un recorrido en orden. */
    fun shape(shapeId: String): List<DoubleArray> {
        val d = db ?: return emptyList()
        val out = ArrayList<DoubleArray>()
        d.rawQuery("SELECT lat, lon FROM shapes WHERE shape_id = ? ORDER BY seq", arrayOf(shapeId)).use { c ->
            while (c.moveToNext()) out += doubleArrayOf(c.getDouble(0), c.getDouble(1))
        }
        return out
    }

    /** Recorrido más usado de una línea y sentido. */
    fun mainShapeId(routeId: String, direction: Int): String? {
        val d = db ?: return null
        return d.rawQuery(
            "SELECT shape_id FROM trips WHERE route_id = ? AND direction = ? AND shape_id != '' " +
                "GROUP BY shape_id ORDER BY COUNT(*) DESC LIMIT 1",
            arrayOf(routeId, direction.toString()),
        ).use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }

    /**
     * Recorridos que pasan por una parada para una línea (por nombre corto), con su destino:
     * lista de (shape_id, headsign, nº de viajes), más usados primero.
     */
    fun shapesThroughStop(stopId: String, lineShort: String): List<Triple<String, String, Int>> {
        val d = db ?: return emptyList()
        val out = ArrayList<Triple<String, String, Int>>()
        d.rawQuery(
            "SELECT t.shape_id, t.headsign, COUNT(*) c FROM stop_times st JOIN trips t ON t.trip_id = st.trip_id " +
                "JOIN routes r ON r.route_id = t.route_id " +
                "WHERE st.stop_id = ? AND UPPER(TRIM(r.short_name)) = ? AND t.shape_id != '' " +
                "GROUP BY t.shape_id, t.headsign ORDER BY c DESC",
            arrayOf(stopId, lineShort.trim().uppercase()),
        ).use { c -> while (c.moveToNext()) out += Triple(c.getString(0), c.getString(1), c.getInt(2)) }
        return out
    }

    /** Primer y último punto de cada recorrido: shape_id -> [lat0, lon0, lat1, lon1]. */
    fun shapeEndpoints(): Map<String, DoubleArray> {
        val d = db ?: return emptyMap()
        val out = HashMap<String, DoubleArray>()
        d.rawQuery("SELECT shape_id, lat, lon FROM shapes ORDER BY shape_id, seq", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val e = out[id]
                if (e == null) out[id] = doubleArrayOf(c.getDouble(1), c.getDouble(2), c.getDouble(1), c.getDouble(2))
                else { e[2] = c.getDouble(1); e[3] = c.getDouble(2) }
            }
        }
        return out
    }

    /** Líneas que usan cada recorrido: shape_id -> números de línea. */
    fun shapeLineNames(): Map<String, Set<String>> {
        val d = db ?: return emptyMap()
        val out = HashMap<String, MutableSet<String>>()
        d.rawQuery(
            "SELECT DISTINCT t.shape_id, r.short_name FROM trips t JOIN routes r ON r.route_id = t.route_id WHERE t.shape_id != ''",
            null,
        ).use { c -> while (c.moveToNext()) out.getOrPut(c.getString(0)) { HashSet() } += c.getString(1).trim().uppercase() }
        return out
    }

    /** Paradas en orden del viaje más largo que usa un recorrido. */
    fun shapeTripStops(shapeId: String): List<String> {
        val d = db ?: return emptyList()
        val trip = d.rawQuery(
            "SELECT st.trip_id, COUNT(*) c FROM stop_times st JOIN trips t ON t.trip_id = st.trip_id " +
                "WHERE t.shape_id = ? GROUP BY st.trip_id ORDER BY c DESC LIMIT 1",
            arrayOf(shapeId),
        ).use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: return emptyList()
        val out = ArrayList<String>()
        d.rawQuery("SELECT stop_id FROM stop_times WHERE trip_id = ? ORDER BY seq", arrayOf(trip)).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    /** Días con horario cargado (yyyyMMdd). */
    /**
     * Todos los viajes de un día con sus paradas y horas, para el planificador de rutas.
     * [offset] se suma a las horas (p. ej. -86400 para los viajes de ayer que siguen pasada la medianoche).
     */
    fun tripsForDate(date: Int, offset: Int = 0, minTime: Int = Int.MIN_VALUE): List<RawTrip> {
        val d = db ?: return emptyList()
        val out = ArrayList<RawTrip>(2000)
        var cur: String? = null
        var route = ""; var head = ""; var shape: String? = null
        val stops = ArrayList<String>(60); val arr = ArrayList<Int>(60); val dep = ArrayList<Int>(60)
        fun flush() {
            val id = cur ?: return
            if (stops.size >= 2 && dep.last() + offset >= minTime) {
                out += RawTrip(id, route, head, shape, stops.toList(), IntArray(arr.size) { arr[it] + offset }, IntArray(dep.size) { dep[it] + offset })
            }
            stops.clear(); arr.clear(); dep.clear()
        }
        d.rawQuery(
            "SELECT t.trip_id, t.route_id, t.headsign, t.shape_id, st.stop_id, st.arr, st.dep " +
                "FROM service_dates sd JOIN trips t ON t.service_id = sd.service_id " +
                "JOIN stop_times st ON st.trip_id = t.trip_id WHERE sd.date = ? ORDER BY t.trip_id, st.seq",
            arrayOf(date.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                if (id != cur) {
                    flush()
                    cur = id; route = c.getString(1); head = c.getString(2).orEmpty(); shape = c.getString(3)
                }
                stops += c.getString(4); arr += c.getInt(5); dep += c.getInt(6)
            }
        }
        flush()
        return out
    }

    fun serviceDates(): List<Int> {
        val d = db ?: return emptyList()
        val out = ArrayList<Int>()
        d.rawQuery("SELECT DISTINCT date FROM service_dates ORDER BY date", null).use { c ->
            while (c.moveToNext()) out += c.getInt(0)
        }
        return out
    }

    companion object {
        /** Quita espacios dobles y tabuladores que trae el GTFS ("Praza de América  1"). */
        fun cleanName(s: String): String = s.replace(Regex("\\s+"), " ").trim()
    }
}
