package app.leviatan.ui.home

import app.leviatan.i18n.tr
import app.leviatan.ui.theme.motifCorner
import app.leviatan.ui.alerts.AlertsBanner
import app.leviatan.ui.alerts.AlertsScreen
import app.leviatan.ui.alerts.alertsText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import app.leviatan.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.ui.components.appear
import androidx.compose.foundation.layout.height
import app.leviatan.trip.TripTracker
import app.leviatan.data.TransitRepository
import app.leviatan.data.SavedTrip
import app.leviatan.data.isMyLocation
import app.leviatan.ui.trip.TripSearchCard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.IconButton
import app.leviatan.ui.components.SectionHeader
import app.leviatan.ui.components.formatDistance
import app.leviatan.ui.components.longDate
import app.leviatan.ui.lists.StopCard
import app.leviatan.ui.lists.rememberLive
import app.leviatan.ui.lists.rememberNearby
import java.time.LocalTime

/** Pestaña Ir a: lo que más usas, de un vistazo. */
@Composable
fun HomeScreen(onStopClick: (String) -> Unit, onOpenStops: () -> Unit, onOpenPlace: (String) -> Unit, onSearch: () -> Unit, onOpenAlerts: () -> Unit = {}, onOpenTrip: () -> Unit = {}) {
    val app = LeviatanApp.instance
    val all by app.repo.stops.collectAsStateWithLifecycle()
    val favorites by app.prefs.favorites.collectAsStateWithLifecycle()
    val trips by app.prefs.trips.collectAsStateWithLifecycle()
    val alerts by app.alerts.state.collectAsStateWithLifecycle()
    val activeTrip by TripTracker.active.collectAsStateWithLifecycle()
    val favStops = remember(favorites, all) { favorites.mapNotNull { app.repo.stop(it) } }
    val nearby = rememberNearby(3)
    val closest = nearby.stops?.firstOrNull()
    val liveStops = remember(favStops, closest) { (favStops + listOfNotNull(closest?.first)).distinctBy { it.id } }
    val live = rememberLive(liveStops)

    val hour = LocalTime.now(TransitRepository.ZONE).hour
    val greeting = when (hour) {
        in 6..13 -> "Buenos días"
        in 14..20 -> "Buenas tardes"
        else -> "Buenas noches"
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                Text(greeting, fontSize = 40.sp, fontWeight = FontWeight.Black, lineHeight = 44.sp)
                Text(
                    longDate(TransitRepository.today()),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        activeTrip?.let { t ->
            item {
                Surface(
                    onClick = onOpenTrip,
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Tu viaje en curso", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(t.guidance.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        if (t.guidance.detail.isNotEmpty()) Text(t.guidance.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.material3.LinearProgressIndicator(progress = { t.guidance.progress }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        item { TripSearchCard(onSearch = onSearch, onOpenPlace = onOpenPlace, onNearby = onOpenStops) }
        if (alerts.transport.isNotEmpty() || alerts.traffic.isNotEmpty()) item {
            val n = alerts.transport.size
            AlertsBanner(
                n + alerts.traffic.size,
                if (n > 0) alertsText(n) + (if (alerts.traffic.isNotEmpty()) " · ${alerts.traffic.size} calles cortadas" else "")
                else "${alerts.traffic.size} calles cortadas hoy",
                onClick = onOpenAlerts,
            )
        }

        if (trips.isNotEmpty()) {
            item { SectionHeader("Mis trayectos") }
            items(trips, key = { "t" + it.name + it.destination.encode() }) { t ->
                TripRow(t, onClick = {
                    app.trip.update { it.copy(origin = t.origin, destination = t.destination) }
                    onSearch()
                }, onRemove = { app.prefs.removeTrip(t) })
            }
        }

        item { SectionHeader("Tus paradas") }
        if (favStops.isEmpty()) {
            item {
                Hint(Icons.Outlined.StarOutline, "Toca la estrella en cualquier parada para tenerla aquí con sus minutos en directo.")
            }
        } else {
            items(favStops, key = { "f" + it.id }) { s ->
                StopCard(
                    s, { onStopClick(s.id) },
                    showLive = true,
                    live = live[s.id],
                    liveLoaded = live.containsKey(s.id),
                )
            }
        }

        item { SectionHeader("A tu lado") }
        when {
            !nearby.hasPermission -> item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    FilledTonalButton(onClick = nearby.requestPermission) { Text("Usar mi ubicación") }
                }
            }
            closest == null && nearby.loading -> item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            closest == null -> item { Hint(Icons.Outlined.MyLocation, "No encuentro tu ubicación. Activa el GPS.") }
            else -> item {
                val (s, d) = closest
                StopCard(
                    s, { onStopClick(s.id) },
                    distance = formatDistance(d),
                    showLive = true,
                    live = live[s.id],
                    liveLoaded = live.containsKey(s.id),
                )
            }
        }
    }
}

@Composable
private fun TripRow(t: SavedTrip, onClick: () -> Unit, onRemove: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth().appear().motifCorner(),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Route, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    "Desde ${if (t.origin.isMyLocation()) "tu ubicación" else t.origin.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, tr("Quitar"), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun Hint(icon: ImageVector, text: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(14.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
