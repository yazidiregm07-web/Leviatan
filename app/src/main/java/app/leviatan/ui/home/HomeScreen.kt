package app.leviatan.ui.home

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
import androidx.compose.material3.Text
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
import app.leviatan.data.TransitRepository
import app.leviatan.ui.components.SectionHeader
import app.leviatan.ui.components.StopPickerDialog
import app.leviatan.ui.components.formatDistance
import app.leviatan.ui.components.longDate
import app.leviatan.ui.lists.StopCard
import app.leviatan.ui.lists.rememberLive
import app.leviatan.ui.lists.rememberNearby
import java.time.LocalTime

/** Pestaña Ir a: lo que más usas, de un vistazo. */
@Composable
fun HomeScreen(onStopClick: (String) -> Unit, onOpenStops: () -> Unit) {
    val app = LeviatanApp.instance
    val all by app.repo.stops.collectAsStateWithLifecycle()
    val favorites by app.prefs.favorites.collectAsStateWithLifecycle()
    val home by app.prefs.home.collectAsStateWithLifecycle()
    val work by app.prefs.work.collectAsStateWithLifecycle()
    val favStops = remember(favorites, all) { favorites.mapNotNull { app.repo.stop(it) } }
    val nearby = rememberNearby(3)
    val closest = nearby.stops?.firstOrNull()
    val liveStops = remember(favStops, closest) { (favStops + listOfNotNull(closest?.first)).distinctBy { it.id } }
    val live = rememberLive(liveStops)
    var picking by remember { mutableStateOf<String?>(null) }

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

        // Atajos
        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Shortcut(Icons.Outlined.MyLocation, "Cerca de ti", onOpenStops)
                Shortcut(Icons.Outlined.Home, if (home == null) "Guardar Casa" else "Casa") {
                    home?.let(onStopClick) ?: run { picking = "home" }
                }
                Shortcut(Icons.Outlined.Work, if (work == null) "Guardar Trabajo" else "Trabajo") {
                    work?.let(onStopClick) ?: run { picking = "work" }
                }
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
                    label = when (s.id) { home -> "Casa"; work -> "Trabajo"; else -> null },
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

    when (picking) {
        "home" -> StopPickerDialog("Parada de Casa", { picking = null }, { app.prefs.setHome(it.id); picking = null })
        "work" -> StopPickerDialog("Parada de Trabajo", { picking = null }, { app.prefs.setWork(it.id); picking = null })
    }
}

@Composable
private fun Shortcut(icon: ImageVector, label: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.titleSmall) },
        leadingIcon = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        shape = RoundedCornerShape(50),
        colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
    )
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
