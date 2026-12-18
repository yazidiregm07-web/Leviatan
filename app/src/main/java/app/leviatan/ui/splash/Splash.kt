package app.leviatan.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.leviatan.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Night = Color(0xFF0E011B)
private val Pink = Color(0xFFF72585)
private val Purple = Color(0xFF7209B7)
private val Indigo = Color(0xFF3A0CA3)
private val Blush = Color(0xFFFFB3D1)

/** Se pone a true cuando la animación ya salió en este arranque de la app. */
object SplashState {
    @Volatile var shown = false
}

/**
 * Animación de arranque: el yin-yang de dragones entra girando, con ondas de luz,
 * chispas en órbita y el nombre apareciendo letra a letra. Solo transforma capas
 * (rotación, escala, opacidad), así que va fluida también en móviles modestos.
 * Tocar la pantalla la salta.
 */
@Composable
fun LeviatanSplash(onFinished: () -> Unit) {
    val logoT = remember { Animatable(0f) }      // 0 -> 1: entrada del logo
    val spin = remember { Animatable(-540f) }    // giro del yin-yang
    val waves = remember { Animatable(0f) }      // ondas de luz
    val orbit = remember { Animatable(0f) }      // chispas en órbita
    val title = remember { Animatable(0f) }      // letras del nombre (0..1 a lo largo de las letras)
    val exit = remember { Animatable(0f) }       // salida

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { logoT.animateTo(1f, tween(900, easing = CubicBezierEasing(0.2f, 0.9f, 0.2f, 1f))) }
            launch { spin.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessVeryLow)) }
            launch { waves.animateTo(1f, tween(1700, easing = LinearEasing)) }
            launch { orbit.animateTo(1f, tween(1800, easing = FastOutSlowInEasing)) }
            launch { delay(650); title.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
        }
        delay(250)
        exit.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        onFinished()
    }

    val e = exit.value
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - e; scaleX = 1f + e * 0.12f; scaleY = 1f + e * 0.12f }
            .background(Brush.radialGradient(listOf(Color(0xFF240640), Night), radius = 1400f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onFinished() },
        contentAlignment = Alignment.Center,
    ) {
        // Ondas de luz y chispas.
        Canvas(Modifier.size(420.dp)) {
            val c = center
            val base = size.minDimension / 2f
            for (i in 0 until 3) {
                val p = ((waves.value * 1.4f) - i * 0.22f).coerceIn(0f, 1f)
                if (p <= 0f || p >= 1f) continue
                val r = base * (0.3f + p * 0.7f)
                drawCircle(
                    color = (if (i % 2 == 0) Pink else Purple).copy(alpha = (1f - p) * 0.55f),
                    radius = r, center = c, style = Stroke(width = 6f * (1f - p) + 1.5f),
                )
            }
            // Halo suave detrás del logo.
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Purple.copy(alpha = 0.55f * logoT.value), Pink.copy(alpha = 0.18f * logoT.value), Color.Transparent),
                    center = c, radius = base * 0.75f,
                ),
                radius = base * 0.75f, center = c,
            )
            // Chispas en espiral que se recogen hacia el logo.
            val o = orbit.value
            for (k in 0 until 18) {
                val a = (k / 18f) * 2 * PI + o * 2.6 * PI
                val rr = base * (0.95f - 0.45f * o) * (0.85f + (k % 3) * 0.08f)
                val pos = Offset(c.x + (cos(a) * rr).toFloat(), c.y + (sin(a) * rr).toFloat())
                val alpha = (sin(o * PI).toFloat()).coerceIn(0f, 1f) * 0.9f
                drawCircle(if (k % 2 == 0) Blush.copy(alpha = alpha) else Pink.copy(alpha = alpha), radius = 3f + (k % 4), center = pos)
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val t = logoT.value
            Image(
                painterResource(R.drawable.logo), contentDescription = null,
                modifier = Modifier
                    .size(170.dp)
                    .graphicsLayer {
                        rotationZ = spin.value
                        scaleX = 0.25f + 0.75f * t; scaleY = 0.25f + 0.75f * t
                        alpha = t.coerceIn(0f, 1f)
                    },
            )
            Spacer(Modifier.height(28.dp))
            // LEVIATAN letra a letra.
            val word = "LEVIATAN"
            Row(horizontalArrangement = Arrangement.Center) {
                word.forEachIndexed { i, ch ->
                    val local = ((title.value * (word.length + 3)) - i).coerceIn(0f, 1f) / 1f
                    val p = (local / 3f * 3f).coerceIn(0f, 1f)
                    Text(
                        ch.toString(),
                        color = Color.White,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 6.sp,
                        modifier = Modifier.graphicsLayer {
                            alpha = p
                            translationY = (1f - p) * 40f
                            scaleX = 0.7f + 0.3f * p; scaleY = 0.7f + 0.3f * p
                        },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Buses de Vigo",
                color = Blush,
                fontSize = 14.sp,
                letterSpacing = 4.sp,
                modifier = Modifier.graphicsLayer {
                    val p = ((title.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
                    alpha = p; translationY = (1f - p) * 16f
                },
            )
        }
        // Barra de luz bajo el todo (sutil, indica carga).
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer { translationY = -120f; alpha = 0.8f * logoT.value }
                .size(width = (160 * waves.value).dp, height = 3.dp)
                .background(Brush.horizontalGradient(listOf(Indigo, Pink, Indigo))),
        )
    }
}
