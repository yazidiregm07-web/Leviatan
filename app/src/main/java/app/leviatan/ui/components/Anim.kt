package app.leviatan.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity

/**
 * Entrada suave de una tarjeta: aparece con un fundido y sube un poco.
 * Solo toca la capa gráfica (sin recomponer), así que es barato.
 */
fun Modifier.appear(delayMillis: Int = 0): Modifier = composed {
    val p = remember { Animatable(0f) }
    val shift = with(LocalDensity.current) { 18f * density }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(280, delayMillis = delayMillis, easing = FastOutSlowInEasing)) }
    graphicsLayer {
        alpha = p.value
        translationY = (1f - p.value) * shift
    }
}
