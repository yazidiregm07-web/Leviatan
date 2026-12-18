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
 * Animación de arranque: el yin-yang de dragones aparece y gira sin parar mientras
 * dos estelas de luz (una clara y una oscura, como el yin y el yang) lo rodean en
 * sentidos contrarios. Luego sale el nombre letra a letra. Los colores y los adornos
 * siguen el tema elegido. Solo transforma capas, así que va fluida en móviles modestos.
 * Tocar la pantalla la salta.
 */
@Composable
fun LeviatanSplash(onFinished: () -> Unit) {
    val palette = app.leviatan.ui.theme.LocalPalette.current
    val deep = if (palette.motif == app.leviatan.data.Motif.NONE) Purple else Color(palette.notif)
    val bright = if (palette.motif == app.leviatan.data.Motif.NONE) Pink else Color(palette.accent)
    val soft = if (palette.motif == app.leviatan.data.Motif.NONE) Blush else Color.White

    val logoT = remember { Animatable(0f) }      // 0 -> 1: entrada del logo
    val spin = remember { Animatable(0f) }       // giro continuo del yin-yang (grados)
    val trails = remember { Animatable(0f) }     // estelas que orbitan
    val waves = remember { Animatable(0f) }      // ondas de luz
    val title = remember { Animatable(0f) }      // letras del nombre
    val exit = remember { Animatable(0f) }       // salida

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { logoT.animateTo(1f, tween(800, easing = CubicBezierEasing(0.2f, 0.9f, 0.2f, 1f))) }
            // Arranca rápido y se queda girando suave hasta el final.
            launch { spin.animateTo(900f, tween(2700, easing = CubicBezierEasing(0.15f, 0.55f, 0.35f, 1f))) }
            launch { trails.animateTo(1f, tween(2700, easing = LinearEasing)) }
            launch { waves.animateTo(1f, tween(1800, easing = LinearEasing)) }
            launch { delay(900); title.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
        }
        exit.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        onFinished()
    }

    val e = exit.value
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - e; scaleX = 1f + e * 0.12f; scaleY = 1f + e * 0.12f }
            .background(Brush.radialGradient(listOf(lerp(deep, Night, 0.55f), Night), radius = 1400f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onFinished() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(420.dp).graphicsLayer { translationY = -60.dp.toPx() }) {
            val c = center
            val base = size.minDimension / 2f
            // Ondas de luz al aparecer.
            for (i in 0 until 3) {
                val p = ((waves.value * 1.4f) - i * 0.22f).coerceIn(0f, 1f)
                if (p <= 0f || p >= 1f) continue
                drawCircle(
                    color = (if (i % 2 == 0) bright else deep).copy(alpha = (1f - p) * 0.5f),
                    radius = base * (0.3f + p * 0.7f), center = c, style = Stroke(width = 6f * (1f - p) + 1.5f),
                )
            }
            // Halo que late.
            val pulse = 0.85f + 0.15f * sin(trails.value * 6 * PI).toFloat()
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(deep.copy(alpha = 0.6f * logoT.value), bright.copy(alpha = 0.2f * logoT.value), Color.Transparent),
                    center = c, radius = base * 0.8f * pulse,
                ),
                radius = base * 0.8f * pulse, center = c,
            )
            // Dos estelas (yin y yang) dando vueltas en sentidos contrarios.
            val r = base * 0.62f
            val a1 = trails.value * 720f
            for (k in 0 until 14) {
                val f = k / 14f
                val alpha = (1f - f) * 0.85f * logoT.value
                val w = (14f - k) * 0.9f + 2f
                val angL = Math.toRadians((a1 - k * 7f).toDouble())
                drawCircle(soft.copy(alpha = alpha), w, Offset(c.x + (cos(angL) * r).toFloat(), c.y + (sin(angL) * r).toFloat()))
                val angD = Math.toRadians((180f - a1 + k * 7f).toDouble())
                drawCircle(bright.copy(alpha = alpha), w, Offset(c.x + (cos(angD) * r * 1.08f).toFloat(), c.y + (sin(angD) * r * 1.08f).toFloat()))
            }
            // Adornos del tema en órbita lenta (llaves, gemas, anillos…), o chispas.
            val count = 8
            for (k in 0 until count) {
                val ang = Math.toRadians((k * 360.0 / count) + trails.value * 90.0)
                val rr = base * 0.92f
                val pos = Offset(c.x + (cos(ang) * rr).toFloat(), c.y + (sin(ang) * rr).toFloat())
                val al = ((trails.value - 0.15f) / 0.3f).coerceIn(0f, 1f) * 0.9f
                if (palette.motif == app.leviatan.data.Motif.NONE) {
                    drawCircle((if (k % 2 == 0) soft else bright).copy(alpha = al), 3f + (k % 3) * 2f, pos)
                } else {
                    drawContext.canvas.saveLayer(
                        androidx.compose.ui.geometry.Rect(pos.x - 40f, pos.y - 40f, pos.x + 40f, pos.y + 40f),
                        androidx.compose.ui.graphics.Paint().apply { alpha = al },
                    )
                    with(app.leviatan.ui.theme.MotifDraw) { glyph(palette, k, pos, 14.dp.toPx(), bright) }
                    drawContext.canvas.restore()
                }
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
                        scaleX = 0.3f + 0.7f * t; scaleY = 0.3f + 0.7f * t
                        alpha = t.coerceIn(0f, 1f)
                    },
            )
            Spacer(Modifier.height(28.dp))
            val word = "LEVIATAN"
            Row(horizontalArrangement = Arrangement.Center) {
                word.forEachIndexed { i, ch ->
                    val p = ((title.value * (word.length + 3)) - i).coerceIn(0f, 1f)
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
                color = soft,
                fontSize = 14.sp,
                letterSpacing = 4.sp,
                modifier = Modifier.graphicsLayer {
                    val p = ((title.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
                    alpha = p; translationY = (1f - p) * 16f
                },
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer { translationY = -120f; alpha = 0.8f * logoT.value }
                .size(width = (160 * trails.value).dp, height = 3.dp)
                .background(Brush.horizontalGradient(listOf(deep, bright, deep))),
        )
    }
}

private fun lerp(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)
