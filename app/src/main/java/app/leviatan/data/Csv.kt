package app.leviatan.data

import java.io.BufferedReader

/**
 * Lector CSV mínimo para GTFS: comas, comillas dobles y "" escapadas.
 * Devuelve filas como mapas columna -> valor, con cabeceras y valores recortados.
 */
class CsvReader(private val reader: BufferedReader) {

    val header: List<String>

    init {
        val first = reader.readLine() ?: ""
        header = parseLine(first.removePrefix("\uFEFF")).map { it.trim() }
    }

    fun index(column: String): Int = header.indexOf(column)

    /** Recorre las filas; [block] recibe los valores en el orden de [header]. */
    inline fun forEachRow(block: (List<String>) -> Unit) {
        while (true) {
            val line = readRecord() ?: break
            if (line.isBlank()) continue
            block(parseLine(line))
        }
    }

    /** Lee un registro completo, uniendo líneas si hay un salto dentro de comillas. */
    fun readRecord(): String? {
        var line = reader.readLine() ?: return null
        while (line.count { it == '"' } % 2 == 1) {
            val next = reader.readLine() ?: break
            line += "\n" + next
        }
        return line
    }

    companion object {
        fun parseLine(line: String): List<String> {
            val out = ArrayList<String>(12)
            val sb = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                when {
                    inQuotes && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> {
                        sb.append('"'); i++
                    }
                    c == '"' -> inQuotes = !inQuotes
                    c == ',' && !inQuotes -> {
                        out.add(sb.toString().trim()); sb.setLength(0)
                    }
                    else -> sb.append(c)
                }
                i++
            }
            out.add(sb.toString().trim())
            return out
        }
    }
}

/** "07:32:00" -> segundos. Admite horas >= 24 (viajes que pasan de medianoche). */
fun parseGtfsTime(value: String): Int {
    val parts = value.trim().split(':')
    if (parts.size < 2) return -1
    val h = parts[0].toIntOrNull() ?: return -1
    val m = parts[1].toIntOrNull() ?: return -1
    val s = parts.getOrNull(2)?.toIntOrNull() ?: 0
    return h * 3600 + m * 60 + s
}

/** "P006930" -> 6930. */
fun parseStopNumber(code: String, fallbackId: String): Int =
    code.filter { it.isDigit() }.toIntOrNull()
        ?: fallbackId.filter { it.isDigit() }.toIntOrNull()
        ?: 0

/** "ED4713" -> 0xFFED4713. */
fun parseColor(hex: String, default: Long = 0xFF0B4F6C): Long {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return default
    return clean.toLongOrNull(16)?.let { 0xFF000000 or it } ?: default
}
