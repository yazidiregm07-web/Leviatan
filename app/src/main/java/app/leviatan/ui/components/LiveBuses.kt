package app.leviatan.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import app.leviatan.data.BusPosition
import app.leviatan.data.BusPredictor
import kotlinx.coroutines.delay

/**
 * Buses que se mueven solos por su recorrido entre lecturas del directo: avanzan a la
 * velocidad prevista y se corrigen poco a poco cuando llega una lectura nueva.
 */
@Composable
fun movingBuses(buses: List<BusPosition>): List<BusPosition> {
    val latest by rememberUpdatedState(buses)
    val out = remember { mutableStateOf(buses) }
    LaunchedEffect(Unit) {
        val shown = HashMap<String, Double>()
        val anchors = HashMap<String, Pair<Double, Long>>() // última lectura de cada bus
        var seen: List<BusPosition>? = null
        var adjusted: List<BusPosition> = emptyList()
        while (true) {
            val now = System.currentTimeMillis()
            if (latest !== seen) {
                // Lectura nueva: afina la velocidad con lo que se ha movido de verdad.
                adjusted = latest.map { b ->
                    if (b.key.isEmpty() || b.track == null) return@map b
                    val prev = anchors[b.key]
                    val sp = BusPredictor.blend(b.speed, prev?.first, prev?.second, b.along, b.at)
                    anchors[b.key] = b.along to b.at
                    b.copy(speed = sp)
                }
                seen = latest
            }
            out.value = adjusted.map { b ->
                val track = b.track
                if (track == null || b.along < 0) return@map b
                val k = b.key.ifEmpty { "${b.line}|${b.headsign}" }
                val pos = BusPredictor.smooth(shown[k], BusPredictor.predict(b, now))
                shown[k] = pos
                val p = track.pointAt(pos)
                b.copy(lat = p[0], lon = p[1])
            }
            delay(700)
        }
    }
    return out.value
}
