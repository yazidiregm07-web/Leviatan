package app.leviatan.ui.theme

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import app.leviatan.data.Motif
import app.leviatan.data.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Decoración de los temas temáticos. Todo está dibujado aquí con formas simples
 * (llaves, estrellas, corazones, triángulos, gemas, anillos…): homenaje con arte propio,
 * sin personajes ni logos de nadie.
 */

private val GOLD = Color(0xFFFFD23F)
private val EMERALD = Color(0xFF2ECC71)
private val SAPPHIRE = Color(0xFF3FA9F5)
private val RUBY = Color(0xFFE5322D)

/** Las tres gemas del héroe, con la del tema delante. */
private fun heroGems(p: Palette) = when (p) {
    Palette.ESMERALDA -> listOf(EMERALD, SAPPHIRE, RUBY)
    Palette.ZAFIRO -> listOf(SAPPHIRE, EMERALD, RUBY)
    Palette.RUBI -> listOf(RUBY, EMERALD, SAPPHIRE)
    else -> listOf(EMERALD, SAPPHIRE, RUBY)
}

/** Siete gemas de colores, para los temas de velocidad. */
private val SPEED_GEMS = listOf(
    Color(0xFF2ECC71), Color(0xFF3FA9F5), Color(0xFFE5322D), Color(0xFFFFD23F),
    Color(0xFFB0BEC5), Color(0xFF9C5CF5), Color(0xFF26C6DA),
)

// ---------- Formas ----------

fun DrawScope.sparkle(c: Offset, r: Float, color: Color) {
    val p = Path()
    for (i in 0 until 8) {
        val a = i * PI / 4 - PI / 2
        val rr = if (i % 2 == 0) r else r * 0.28f
        val x = c.x + (cos(a) * rr).toFloat()
        val y = c.y + (sin(a) * rr).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, color)
}

fun DrawScope.heart(c: Offset, r: Float, color: Color, filled: Boolean = false) {
    val p = Path().apply {
        moveTo(c.x, c.y + r * 0.85f)
        cubicTo(c.x - r * 1.25f, c.y - r * 0.05f, c.x - r * 0.75f, c.y - r * 1.05f, c.x, c.y - r * 0.4f)
        cubicTo(c.x + r * 0.75f, c.y - r * 1.05f, c.x + r * 1.25f, c.y - r * 0.05f, c.x, c.y + r * 0.85f)
        close()
    }
    if (filled) drawPath(p, color) else drawPath(p, color, style = Stroke(r * 0.18f))
}

/** Llave de leyenda: anillo con corona, tija y dientes. */
fun DrawScope.key(c: Offset, r: Float, color: Color, angle: Float = -35f) {
    rotate(angle, c) {
        val w = r * 0.14f
        // Tija
        drawLine(color, Offset(c.x - r * 0.55f, c.y), Offset(c.x + r * 0.95f, c.y), w, StrokeCap.Round)
        // Guarda (cruz) junto al mango
        drawLine(color, Offset(c.x - r * 0.45f, c.y - r * 0.3f), Offset(c.x - r * 0.45f, c.y + r * 0.3f), w, StrokeCap.Round)
        // Mango en anillo
        drawCircle(color, r * 0.28f, Offset(c.x - r * 0.85f, c.y), style = Stroke(w))
        // Dientes en forma de corona
        val t = Path().apply {
            moveTo(c.x + r * 0.55f, c.y)
            lineTo(c.x + r * 0.55f, c.y + r * 0.42f)
            lineTo(c.x + r * 0.7f, c.y + r * 0.26f)
            lineTo(c.x + r * 0.82f, c.y + r * 0.46f)
            lineTo(c.x + r * 0.95f, c.y + r * 0.26f)
            lineTo(c.x + r * 0.95f, c.y)
            close()
        }
        drawPath(t, color)
    }
}

fun DrawScope.crown(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x - r, c.y + r * 0.5f)
        lineTo(c.x - r, c.y - r * 0.2f)
        lineTo(c.x - r * 0.5f, c.y + r * 0.15f)
        lineTo(c.x, c.y - r * 0.7f)
        lineTo(c.x + r * 0.5f, c.y + r * 0.15f)
        lineTo(c.x + r, c.y - r * 0.2f)
        lineTo(c.x + r, c.y + r * 0.5f)
        close()
    }
    drawPath(p, color)
}

/** Dos ojos amarillos brillando en la oscuridad. */
fun DrawScope.shadowEyes(c: Offset, r: Float) {
    val eye = Color(0xFFFFE14D)
    drawCircle(eye.copy(alpha = 0.25f), r * 0.9f, c)
    drawOval(eye, Offset(c.x - r * 0.55f, c.y - r * 0.18f), Size(r * 0.42f, r * 0.34f))
    drawOval(eye, Offset(c.x + r * 0.13f, c.y - r * 0.18f), Size(r * 0.42f, r * 0.34f))
}

/** Tres triángulos dorados. */
fun DrawScope.triangles(c: Offset, r: Float, color: Color) {
    val h = r * 0.866f
    fun tri(x: Float, y: Float) {
        val p = Path().apply {
            moveTo(x, y - h / 2); lineTo(x + r / 2, y + h / 2); lineTo(x - r / 2, y + h / 2); close()
        }
        drawPath(p, color)
    }
    tri(c.x, c.y - h / 2)
    tri(c.x - r / 2, c.y + h / 2)
    tri(c.x + r / 2, c.y + h / 2)
}

/** Gema tallada. */
fun DrawScope.gem(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x - r * 0.6f, c.y - r * 0.45f)
        lineTo(c.x + r * 0.6f, c.y - r * 0.45f)
        lineTo(c.x + r, c.y - r * 0.05f)
        lineTo(c.x, c.y + r)
        lineTo(c.x - r, c.y - r * 0.05f)
        close()
    }
    drawPath(p, color)
    drawLine(Color.White.copy(alpha = 0.55f), Offset(c.x - r * 0.35f, c.y - r * 0.3f), Offset(c.x - r * 0.1f, c.y + r * 0.3f), r * 0.1f)
}

fun DrawScope.leaf(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y - r)
        quadraticTo(c.x + r * 0.9f, c.y, c.x, c.y + r)
        quadraticTo(c.x - r * 0.9f, c.y, c.x, c.y - r)
        close()
    }
    drawPath(p, color)
    drawLine(Color.Black.copy(alpha = 0.25f), Offset(c.x, c.y - r * 0.8f), Offset(c.x, c.y + r * 0.8f), r * 0.08f)
}

fun DrawScope.drop(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y - r)
        cubicTo(c.x + r * 0.2f, c.y - r * 0.4f, c.x + r * 0.75f, c.y, c.x + r * 0.7f, c.y + r * 0.35f)
        cubicTo(c.x + r * 0.6f, c.y + r * 0.95f, c.x - r * 0.6f, c.y + r * 0.95f, c.x - r * 0.7f, c.y + r * 0.35f)
        cubicTo(c.x - r * 0.75f, c.y, c.x - r * 0.2f, c.y - r * 0.4f, c.x, c.y - r)
        close()
    }
    drawPath(p, color)
}

fun DrawScope.flame(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y - r)
        cubicTo(c.x + r * 0.9f, c.y - r * 0.1f, c.x + r * 0.7f, c.y + r, c.x, c.y + r)
        cubicTo(c.x - r * 0.7f, c.y + r, c.x - r * 0.8f, c.y + r * 0.1f, c.x - r * 0.2f, c.y - r * 0.3f)
        cubicTo(c.x - r * 0.1f, c.y, c.x + r * 0.1f, c.y - r * 0.4f, c.x, c.y - r)
        close()
    }
    drawPath(p, color)
}

/** Anillo dorado con brillo. */
fun DrawScope.ring(c: Offset, r: Float, color: Color = GOLD) {
    drawCircle(color, r * 0.78f, c, style = Stroke(r * 0.26f))
    drawArc(Color.White.copy(alpha = 0.7f), 200f, 70f, false, Offset(c.x - r * 0.78f, c.y - r * 0.78f), Size(r * 1.56f, r * 1.56f), style = Stroke(r * 0.1f, cap = StrokeCap.Round))
}

/** Líneas de velocidad. */
fun DrawScope.speedLines(c: Offset, r: Float, color: Color) {
    for (i in 0..2) {
        val y = c.y + (i - 1) * r * 0.45f
        val len = r * (1.8f - i * 0.4f)
        drawLine(color, Offset(c.x - len / 2, y), Offset(c.x + len / 2, y), r * 0.16f, StrokeCap.Round)
    }
}

/** Ojo rojo de robot dentro de un tornillo hexagonal. */
fun DrawScope.robotEye(c: Offset, r: Float, steel: Color) {
    val p = Path()
    for (i in 0 until 6) {
        val a = i * PI / 3
        val x = c.x + (cos(a) * r).toFloat()
        val y = c.y + (sin(a) * r).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, steel, style = Stroke(r * 0.16f))
    drawCircle(Color(0xFFFF2A2A).copy(alpha = 0.3f), r * 0.6f, c)
    drawCircle(Color(0xFFFF2A2A), r * 0.28f, c)
}

// ---------- Uso en la app ----------

/** Un adorno del tema, elegido por [i] (para variar). */
fun DrawScope.motifGlyph(p: Palette, i: Int, c: Offset, r: Float, primary: Color) {
    when (p.motif) {
        Motif.NONE -> sparkle(c, r, primary)
        Motif.KEYS -> when (i % 5) {
            0 -> key(c, r, primary, angle = -35f + (i % 3) * 25f)
            1 -> sparkle(c, r * 0.7f, GOLD)
            2 -> heart(c, r * 0.7f, primary)
            3 -> crown(c, r * 0.6f, GOLD)
            else -> shadowEyes(c, r * 0.8f)
        }
        Motif.HERO -> when (i % 5) {
            0 -> triangles(c, r, Color(0xFFE8C547))
            1 -> gem(c, r * 0.6f, heroGems(p)[i % 3])
            2 -> leaf(c, r * 0.6f, EMERALD)
            3 -> if (p == Palette.RUBI) flame(c, r * 0.6f, RUBY) else drop(c, r * 0.6f, SAPPHIRE)
            else -> gem(c, r * 0.5f, heroGems(p)[0])
        }
        Motif.SPEED -> when (i % 5) {
            0 -> ring(c, r * 0.7f)
            1 -> speedLines(c, r * 0.8f, primary)
            2 -> gem(c, r * 0.55f, SPEED_GEMS[i % SPEED_GEMS.size])
            3 -> if (p == Palette.METAL) robotEye(c, r * 0.6f, Color(0xFFB9C4D2)) else sparkle(c, r * 0.6f, GOLD)
            else -> ring(c, r * 0.5f)
        }
    }
}

/** Acceso a los adornos desde fuera del paquete. */
object MotifDraw {
    fun DrawScope.glyph(p: Palette, i: Int, c: Offset, r: Float, primary: Color) = motifGlyph(p, i, c, r, primary)
}

/** Fondo con adornos repartidos, muy suaves para no molestar al leer. Se dibuja una vez. */
@Composable
fun MotifBackdrop(modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    if (p.motif == Motif.NONE) return
    val primary = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxSize().graphicsLayer { alpha = 0.11f }) {
        val cell = 96.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        var i = 0
        for (row in 0..rows) for (col in 0..cols) {
            i++
            // Reparto pseudoaleatorio fijo: unos huecos sí y otros no.
            val h = (row * 73 + col * 151 + 17) % 11
            if (h > 4) continue
            val jx = ((row * 37 + col * 61) % 40 - 20).dp.toPx()
            val jy = ((row * 53 + col * 29) % 40 - 20).dp.toPx()
            val c = Offset(col * cell + cell / 2 + jx, row * cell + cell / 2 + jy)
            val r = (10 + (h * 3)).dp.toPx()
            motifGlyph(p, i + h, c, r, primary)
        }
    }
}

/** Adorno pequeño (cabecera, títulos). */
@Composable
fun MotifIcon(size: Dp = 18.dp, index: Int = 0) {
    val p = LocalPalette.current
    if (p.motif == Motif.NONE) return
    val primary = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(size)) { motifGlyph(p, index, center, this.size.minDimension / 2.2f, primary) }
}

/** Adorno discreto en la esquina de una tarjeta. */
@Composable
fun Modifier.motifCorner(index: Int = 0): Modifier {
    val p = LocalPalette.current
    if (p.motif == Motif.NONE) return this
    val primary = MaterialTheme.colorScheme.primary
    return drawWithContent {
        drawContent()
        val r = 9.dp.toPx()
        val c = Offset(size.width - r * 1.8f, r * 1.8f)
        drawContext.canvas.saveLayer(
            androidx.compose.ui.geometry.Rect(c.x - r * 1.6f, c.y - r * 1.6f, c.x + r * 1.6f, c.y + r * 1.6f),
            androidx.compose.ui.graphics.Paint().apply { alpha = 0.45f },
        )
        motifGlyph(p, index, c, r, primary)
        drawContext.canvas.restore()
    }
}

/**
 * Pantalla con el fondo del tema: pinta el color de fondo y los adornos, y deja el
 * Scaffold de dentro transparente para que se vean. Así cada pantalla se anima entera.
 */
@Composable
fun ThemedScreen(content: @Composable () -> Unit) {
    val p = LocalPalette.current
    if (p.motif == Motif.NONE) { content(); return }
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(cs.background)) {
        MotifBackdrop()
        MaterialTheme(colorScheme = cs.copy(background = Color.Transparent)) { content() }
    }
}

/** Como composable(), pero con el fondo del tema. */
fun NavGraphBuilder.screen(route: String, content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit) {
    composable(route) { entry -> ThemedScreen { content(entry) } }
}
