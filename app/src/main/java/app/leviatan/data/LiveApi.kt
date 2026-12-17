package app.leviatan.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Tiempos en directo de los datos abiertos del Concello de Vigo. */
class LiveApi {

    /** Estimaciones de llegada para la parada con número [stopNumber]. */
    suspend fun arrivals(stopNumber: Int): List<LiveArrival> = withContext(Dispatchers.IO) {
        val url = URL("$BASE?id=$stopNumber&ttl=5&tipo=TRANSPORTE-ESTIMACION-PARADA")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode != 200) throw LiveException("El servidor respondió ${conn.responseCode}")
            val bytes = conn.inputStream.use { it.readBytes() }
            parse(decode(bytes))
        } finally {
            conn.disconnect()
        }
    }

    class LiveException(message: String) : Exception(message)

    companion object {
        private const val BASE = "https://datos.vigo.org/vci_api_app/api2.jsp"

        /** El servidor responde en ISO-8859-1 aunque no lo declare; probamos UTF-8 primero. */
        fun decode(bytes: ByteArray): String = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1252"))
        }

        fun parse(json: String): List<LiveArrival> {
            val root = JSONObject(json)
            val arr = root.optJSONArray("estimaciones") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                LiveArrival(
                    line = o.optString("linea").trim(),
                    headsign = GtfsStore.cleanName(o.optString("ruta")),
                    minutes = o.optInt("minutos", -1),
                    meters = o.optInt("metros", -1),
                )
            }.filter { it.minutes >= 0 }.sortedBy { it.minutes }
        }
    }
}
