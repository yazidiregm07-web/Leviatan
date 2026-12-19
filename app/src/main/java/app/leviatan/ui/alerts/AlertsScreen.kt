package app.leviatan.ui.alerts

import app.leviatan.i18n.tr
import app.leviatan.ui.theme.motifCorner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import app.leviatan.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.data.TrafficAlert
import app.leviatan.data.TransitAlert
import app.leviatan.ui.components.EmptyState
import app.leviatan.ui.components.appear
import app.leviatan.ui.components.LineBadge
import app.leviatan.ui.components.SectionHeader
import app.leviatan.ui.map.MapPlace
import app.leviatan.ui.map.TransitMap
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es"))

private fun range(from: LocalDate?, to: LocalDate?): String = when {
    from != null && to != null -> "Del ${SHORT.format(from)} al ${SHORT.format(to)}"
    to != null -> "Hasta el ${SHORT.format(to)}"
    from != null -> "Desde el ${SHORT.format(from)}"
    else -> ""
}

/** Banner de avisos (Ir a, línea, parada, ruta). No se muestra si no hay avisos. */
@Composable
fun AlertsBanner(count: Int, text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (count <= 0) return
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Campaign, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(10.dp))
            Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

fun alertsText(n: Int, what: String = ""): String =
    if (n == 1) "1 aviso de Vitrasa$what" else "$n avisos de Vitrasa$what"

/** Pantalla de avisos: los de Vitrasa (opcionalmente de una línea) y las calles cortadas. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AlertsScreen(line: String?, dark: Boolean, onBack: () -> Unit, onLineClick: (String) -> Unit) {
    val app = LeviatanApp.instance
    val state by app.alerts.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.alerts.refresh() }
    var tab by rememberSaveable { mutableStateOf(0) }
    val transport = if (line.isNullOrEmpty()) state.transport else state.transport.filter { it.affectsLine(line) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (line.isNullOrEmpty()) "Avisos" else "Avisos de la línea $line") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Volver")) } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(tab == 0, onClick = { tab = 0 }, label = { Text("Vitrasa (${transport.size})") })
                FilterChip(tab == 1, onClick = { tab = 1 }, label = { Text("Calles cortadas (${state.traffic.size})") })
            }
            if (tab == 0) {
                if (transport.isEmpty()) {
                    EmptyState("No hay avisos", if (state.error != null && state.loadedAt == 0L) "No se pudieron cargar los avisos. Revisa la conexión." else "Vitrasa no tiene avisos activos ahora mismo.")
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(transport, key = { "t" + it.id }) { TransitAlertCard(it, onLineClick) }
                        item { Source() }
                    }
                }
            } else {
                TrafficList(state.traffic, dark)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransitAlertCard(a: TransitAlert, onLineClick: (String) -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    Surface(
        onClick = { open = !open },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth().appear().motifCorner(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(a.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val r = range(a.from, a.to)
            if (r.isNotEmpty()) Text(r, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            if (a.lines.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    a.lines.forEach { l ->
                        val id = LeviatanApp.instance.repo.line(l)?.id
                        LineBadge(l, minWidth = 34.dp, fontSize = 13.sp, modifier = if (id != null) Modifier.clickable { onLineClick(id) } else Modifier)
                    }
                }
            }
            if (a.summary.isNotEmpty()) {
                Text(
                    a.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (open) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!open) Text("Leer más", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun TrafficList(list: List<TrafficAlert>, dark: Boolean) {
    if (list.isEmpty()) {
        EmptyState("No hay calles cortadas", "El Concello no tiene cortes de tráfico activos hoy.")
        return
    }
    val err = MaterialTheme.colorScheme.error.toArgb()
    var selected by remember { mutableStateOf<TrafficAlert?>(null) }
    Column {
        Box(Modifier.fillMaxWidth().height(240.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
            TransitMap(
                locateButton = true,
                dark = dark,
                stops = emptyList(),
                places = list.map { MapPlace(it.lat, it.lon, it.title, err) },
                fitTo = (selected?.let { listOf(it) } ?: list).map { doubleArrayOf(it.lat, it.lon) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { "r" + it.id + it.lat }) { a -> TrafficAlertCard(a) { selected = a } }
            item { Source() }
        }
    }
}

@Composable
fun TrafficAlertCard(a: TrafficAlert, onClick: () -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    Surface(
        onClick = { open = !open; onClick() },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp)) {
            Icon(Icons.Outlined.Block, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(a.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                val r = range(a.from, a.to)
                if (r.isNotEmpty()) Text(r, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (open && a.text.isNotEmpty()) Text(a.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Source() {
    Text(
        "Fuente: avisos de transporte y de tráfico del Concello de Vigo (datos.vigo.org).",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}
