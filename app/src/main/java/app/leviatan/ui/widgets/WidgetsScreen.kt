package app.leviatan.ui.widgets

import app.leviatan.i18n.tr
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import app.leviatan.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.leviatan.ui.components.LineBadge
import app.leviatan.widget.FavoritesWidget
import app.leviatan.widget.NearWidget
import app.leviatan.widget.RouteWidget
import app.leviatan.widget.StopLargeWidget
import app.leviatan.widget.StopMediumWidget
import app.leviatan.widget.StopSmallWidget
import app.leviatan.widget.TripWidget

private val WidgetBg = Color(0xF01A0B33)
private val Pink = Color(0xFFFF7AC2)

private data class WidgetSpec(
    val title: String,
    val description: String,
    val cls: Class<*>,
    val preview: @Composable () -> Unit,
)

/** Pestaña Widgets: vista previa de cada widget y botón para añadirlo a la pantalla de inicio. */
@Composable
fun WidgetsScreen() {
    val context = LocalContext.current
    val specs = listOf(
        WidgetSpec("Parada · pequeño", "El próximo bus de una parada, con los minutos en directo.", StopSmallWidget::class.java) {
            BigPreview("Praza de América", "C1 · 3 min", "Hacia Guixar · En directo")
        },
        WidgetSpec("Parada · mediano", "Los 3 próximos buses de una parada.", StopMediumWidget::class.java) {
            RowsPreview("Praza de América · 14", listOf(Triple("C1", "Guixar", "3 min"), Triple("10", "Teis", "6 min"), Triple("4A", "Coia", "11 min")))
        },
        WidgetSpec("Parada · grande", "Todas las líneas de una parada con sus minutos.", StopLargeWidget::class.java) {
            RowsPreview(
                "Praza de América · 14",
                listOf(Triple("C1", "Guixar", "3 min"), Triple("10", "Teis", "6 min"), Triple("4A", "Coia", "11 min"), Triple("12B", "Hospital", "14 min"), Triple("C3d", "Encarnación", "17 min")),
            )
        },
        WidgetSpec("Cerca de ti", "La parada más cercana a donde estás, con sus próximos buses.", NearWidget::class.java) {
            RowsPreview("Cerca de ti · Urzaiz 52", listOf(Triple("10", "Teis", "2 min"), Triple("C3d", "Encarnación", "5 min"), Triple("15A", "Samil", "9 min")))
        },
        WidgetSpec("Tus paradas", "El próximo bus de cada una de tus paradas favoritas (hasta 4).", FavoritesWidget::class.java) {
            RowsPreview("Tus paradas", listOf(Triple("17", "Castrelos 121", "7 min"), Triple("C1", "Policarpo Sanz", "3 min"), Triple("10", "Urzaiz 52", "12 min")))
        },
        WidgetSpec("Tu viaje", "El paso del viaje en curso: camina, espera, quedan X paradas, bájate en la próxima.", TripWidget::class.java) {
            BigPreview("Tu viaje · llegas a las 19:42", "Quedan 3 paradas", "Bájate en Vialia hacia las 19:35", progress = 0.6f)
        },
        WidgetSpec("Trayecto", "El próximo bus de uno de tus trayectos guardados.", RouteWidget::class.java) {
            BigPreview("→ Casa", "10 · 4 min (directo)", "Desde Urzaiz · sal a las 18:03 y llegas a las 18:31")
        },
    )
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text(
                "Mantén pulsado un hueco de la pantalla de inicio y busca Leviatan, o pulsa Añadir. En los de parada y trayecto eliges cuál mostrar. Se actualizan solos cada media hora y al tocar ⟳.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        specs.forEach { spec ->
            item(key = spec.title) {
                Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(spec.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(spec.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        spec.preview()
                        FilledTonalButton(onClick = {
                            val mgr = AppWidgetManager.getInstance(context)
                            val ok = mgr.isRequestPinAppWidgetSupported &&
                                mgr.requestPinAppWidget(ComponentName(context, spec.cls), null, null)
                            if (!ok) Toast.makeText(context, tr("Tu móvil no deja añadirlo desde aquí: mantén pulsada la pantalla de inicio › Widgets › Leviatan"), Toast.LENGTH_LONG).show()
                        }) {
                            Icon(Icons.Filled.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Añadir a la pantalla de inicio")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BigPreview(title: String, big: String, sub: String, progress: Float? = null) {
    Column(
        Modifier.widthIn(max = 320.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(WidgetBg).padding(12.dp),
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(big, color = Pink, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1)
        Text(sub, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 2)
        if (progress != null) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Pink)
        }
    }
}

@Composable
private fun RowsPreview(title: String, rows: List<Triple<String, String, String>>) {
    Column(
        Modifier.widthIn(max = 320.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(WidgetBg).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text("En directo", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
        rows.forEach { (l, h, m) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                LineBadge(l, minWidth = 36.dp, fontSize = 12.sp)
                Box(Modifier.weight(1f).padding(horizontal = 8.dp)) { Text(h, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, maxLines = 1) }
                Text(m, color = Pink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}
