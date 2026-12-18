package app.leviatan.data

/** Lee el número de parada de un QR (URL o texto): prueba los números que aparecen, del más específico al menos. */
object QrStops {
    fun candidates(text: String): List<Int> {
        val out = ArrayList<Int>()
        // Parámetros típicos: ?parada=1350, id=1350, stop=..., P001350
        Regex("(?i)(?:parada|stop|id|codigo|cod)[=/:_-]*P?0*(\\d{1,5})").findAll(text).forEach { out += it.groupValues[1].toInt() }
        Regex("(?i)\\bP0*(\\d{1,5})\\b").findAll(text).forEach { out += it.groupValues[1].toInt() }
        Regex("\\d{1,6}").findAll(text).forEach { m -> m.value.trimStart('0').toIntOrNull()?.let { out += it } }
        return out.distinct()
    }

    fun find(text: String, byNumber: (Int) -> Stop?): Stop? = candidates(text).firstNotNullOfOrNull(byNumber)
}
