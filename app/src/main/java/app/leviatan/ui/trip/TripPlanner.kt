package app.leviatan.ui.trip

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.data.Place
import app.leviatan.data.TimeMode
import app.leviatan.data.TransitRepository
import app.leviatan.data.TripRequest
import app.leviatan.data.isMyLocation
import app.leviatan.ui.components.PlacePickerDialog
import app.leviatan.ui.components.dayLabel
import java.time.LocalDate
import java.time.LocalTime

/** "¿A dónde vas esta tarde?" según la hora. */
fun whereToTitle(): String {
    val h = LocalTime.now(TransitRepository.ZONE).hour
    return when (h) {
        in 6..13 -> "¿A dónde vas esta mañana?"
        in 14..20 -> "¿A dónde vas esta tarde?"
        else -> "¿A dónde vas esta noche?"
    }
}

fun nowMinutes(): Int = LocalTime.now(TransitRepository.ZONE).let { it.hour * 60 + it.minute }

/** Texto del chip de hora: "Salir ahora", "Salir hoy, 20:45", "Llegar antes de mañana, 9:00". */
fun timeLabel(r: TripRequest): String {
    if (r.mode == TimeMode.NOW) return "Salir ahora"
    val today = TransitRepository.today()
    val day = (r.date ?: today).let { dayLabel(it, today).replaceFirstChar { c -> c.lowercase() } }
    val hm = "%d:%02d".format(r.minutes / 60, r.minutes % 60)
    return if (r.mode == TimeMode.DEPART) "Salir $day, $hm" else "Llegar antes de $day, $hm"
}

/**
 * Bloque de búsqueda de Inicio: barra "¿A dónde vas?", chips de origen, hora, Casa y Trabajo,
 * y el panel para elegir "Salir a las / Llegar antes de".
 */
@Composable
fun TripSearchCard(onSearch: () -> Unit, onOpenPlace: (String) -> Unit, onNearby: (() -> Unit)? = null) {
    val app = LeviatanApp.instance
    val req by app.trip.request.collectAsStateWithLifecycle()
    val home by app.prefs.home.collectAsStateWithLifecycle()
    val work by app.prefs.work.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<String?>(null) }
    var showTime by remember { mutableStateOf(false) }

    fun go(dest: Place) {
        app.trip.update { it.copy(destination = dest) }
        onSearch()
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            onClick = { picking = "dest" },
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(
                    whereToTitle(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chip(
                Icons.Outlined.MyLocation,
                if (req.origin.isMyLocation()) "Desde tu ubicación" else "Desde ${req.origin.label}",
                selected = !req.origin.isMyLocation(),
            ) { picking = "origin" }
            Chip(Icons.Outlined.Schedule, timeLabel(req), selected = showTime || req.mode != TimeMode.NOW) { showTime = !showTime }
            Chip(Icons.Outlined.Home, "Casa") { home?.let(::go) ?: onOpenPlace("home") }
            Chip(Icons.Outlined.Work, "Trabajo") { work?.let(::go) ?: onOpenPlace("work") }
            if (onNearby != null) Chip(Icons.Outlined.NearMe, "Paradas cerca") { onNearby() }
        }
        AnimatedVisibility(showTime) {
            TimePanel(req, onChange = { r -> app.trip.update { r } }, onDone = { showTime = false })
        }
    }

    when (picking) {
        "dest" -> PlacePickerDialog(
            whereToTitle(),
            onDismiss = { picking = null },
            onPick = { picking = null; go(it) },
            showSaved = true,
        )
        "origin" -> PlacePickerDialog(
            "¿Desde dónde sales?",
            onDismiss = { picking = null },
            onPick = { p -> app.trip.update { it.copy(origin = p) }; picking = null },
            allowMyLocation = true,
            showSaved = true,
        )
    }
}

@Composable
fun Chip(icon: ImageVector, label: String, selected: Boolean = false, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            iconColor = MaterialTheme.colorScheme.primary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected,
            borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
        ),
    )
}

/** Panel "Salir a las / Llegar antes de" con días y hora en grande (±15 min). */
@Composable
fun TimePanel(req: TripRequest, onChange: (TripRequest) -> Unit, onDone: () -> Unit) {
    val app = LeviatanApp.instance
    val today = TransitRepository.today()
    var dates by remember { mutableStateOf(listOf(today)) }
    LaunchedEffect(Unit) {
        dates = app.repo.serviceDates().filter { !it.isBefore(today) }.ifEmpty { listOf(today) }
    }
    // Al abrir el panel desde "Salir ahora" se parte de la hora actual.
    val mode = if (req.mode == TimeMode.NOW) TimeMode.DEPART else req.mode
    val minutes = if (req.mode == TimeMode.NOW) nowMinutes() else req.minutes
    val date = req.date ?: today

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TimeMode.DEPART to "Salir a las", TimeMode.ARRIVE to "Llegar antes de").forEachIndexed { i, (m, label) ->
                    SegmentedButton(
                        selected = req.mode == m || (req.mode == TimeMode.NOW && m == TimeMode.DEPART),
                        onClick = { onChange(req.copy(mode = m, minutes = minutes, date = date)) },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                    ) { Text(label) }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dates.forEach { d ->
                    FilterChip(
                        selected = d == date,
                        onClick = { onChange(req.copy(mode = mode, minutes = minutes, date = d)) },
                        label = { Text(dayLabel(d, today)) },
                        shape = RoundedCornerShape(50),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                FilledTonalIconButton(
                    onClick = { onChange(req.copy(mode = mode, date = date, minutes = (minutes - 15).coerceAtLeast(0))) },
                    modifier = Modifier.size(56.dp),
                ) { Text("−15", fontWeight = FontWeight.Bold) }
                Text(
                    "%d:%02d".format(minutes / 60, minutes % 60),
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary,
                )
                FilledTonalIconButton(
                    onClick = { onChange(req.copy(mode = mode, date = date, minutes = (minutes + 15).coerceAtMost(24 * 60 - 1))) },
                    modifier = Modifier.size(56.dp),
                ) { Text("+15", fontWeight = FontWeight.Bold) }
            }
            if (dates.size <= 2) {
                Text(
                    "Vitrasa publica los horarios de hoy y mañana, por eso no salen más días.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onChange(req.copy(mode = TimeMode.NOW, date = null)); onDone() }) { Text("Salir ahora") }
                TextButton(onClick = { onChange(req.copy(mode = mode, minutes = minutes, date = date)); onDone() }) { Text("Listo") }
            }
        }
    }
}

/** Fila de origen o destino en la cabecera de resultados. */
@Composable
fun EndpointRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

val PinIcon = Icons.Outlined.Place

@Composable
fun Dot(color: androidx.compose.ui.graphics.Color, size: Int = 10) {
    Box(Modifier.size(size.dp).padding(0.dp)) {
        Surface(shape = CircleShape, color = color, modifier = Modifier.size(size.dp)) {}
    }
}

@Composable
fun VSpace(h: Int) = Spacer(Modifier.height(h.dp))

@Suppress("unused")
private fun LocalDate.isToday() = this == TransitRepository.today()
