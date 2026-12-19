package app.leviatan.ui.map

import app.leviatan.i18n.tr
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import app.leviatan.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.R
import app.leviatan.data.Stop
import app.leviatan.ui.components.LineBadge
import app.leviatan.ui.components.formatDistance
import app.leviatan.ui.lists.NextBuses
import app.leviatan.ui.lists.rememberLive
import app.leviatan.ui.lists.rememberNearby
import app.leviatan.ui.theme.LiveGreen
import kotlinx.coroutines.launch
import org.maplibre.android.maps.MapLibreMap

@Composable
fun MapScreen(dark: Boolean, onStopClick: (String) -> Unit, onLineClick: (String) -> Unit) {
    val app = LeviatanApp.instance
    val stops by app.repo.stops.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var hasLocation by remember { mutableStateOf(app.location.hasPermission()) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = selectedId?.let { app.repo.stop(it) }

    val nearby = rememberNearby(1)
    val closest = nearby.stops?.firstOrNull()
    val focus = selected ?: closest?.first
    val live = rememberLive(listOfNotNull(focus))
    val focusLive = focus?.let { live[it.id] }
    val liveOk = focus == null || focusLive != null || !live.containsKey(focus.id)

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        hasLocation = result.values.any { it }
        if (hasLocation) scope.launch { centerOnUser(map) }
    }

    Box(Modifier.fillMaxSize()) {
        TransitMap(
            locateButton = false,
            onBusClick = { l -> LeviatanApp.instance.repo.line(l)?.id?.let(onLineClick) },
            dark = dark,
            stops = stops,
            highlightStopId = selectedId,
            showUserLocation = hasLocation,
            onStopClick = { selectedId = it },
            onMapReady = { map = it },
            modifier = Modifier.fillMaxSize(),
        )

        Row(Modifier.fillMaxWidth().padding(12.dp).align(Alignment.TopCenter), verticalAlignment = Alignment.CenterVertically) {
            Pill {
                Image(painterResource(R.drawable.logo), null, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(8.dp))
                Text("Leviatan", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.weight(1f))
            Pill {
                Box(Modifier.size(9.dp).clip(CircleShape).background(if (liveOk) LiveGreen else Color.Gray))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (liveOk) "En directo" else "Sin conexión",
                    color = if (liveOk) LiveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.End) {
            SmallFloatingActionButton(
                onClick = {
                    if (app.location.hasPermission()) {
                        hasLocation = true
                        scope.launch { centerOnUser(map) }
                    } else {
                        permissionLauncher.launch(
                            arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION),
                        )
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
            ) { Icon(Icons.Filled.MyLocation, tr("Mi ubicación"), tint = MaterialTheme.colorScheme.primary) }

            if (focus != null) {
                Spacer(Modifier.height(10.dp))
                StopSheet(
                    stop = focus,
                    title = if (selected != null) "Parada ${focus.number}" else "Lo más cercano",
                    distance = if (selected == null) closest?.second else null,
                    live = focusLive,
                    liveLoaded = live.containsKey(focus.id),
                    onOpen = { onStopClick(focus.id) },
                    onLine = onLineClick,
                    onClose = if (selected != null) ({ selectedId = null }) else null,
                )
            }
        }
    }
}

/** Tarjeta flotante de una parada: líneas que pasan, próximos buses y botón para abrirla. */
@Composable
private fun StopSheet(
    stop: Stop,
    title: String,
    distance: Int?,
    live: List<app.leviatan.data.LiveArrival>?,
    liveLoaded: Boolean,
    onOpen: () -> Unit,
    onLine: (String) -> Unit,
    onClose: (() -> Unit)?,
) {
    val lines = LeviatanApp.instance.repo.linesAt(stop.id)
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.DirectionsBus, null, tint = MaterialTheme.colorScheme.onPrimary) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stop.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (distance != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(formatDistance(distance), fontWeight = FontWeight.Bold)
                        Text("${(distance / 80).coerceAtLeast(1)} min a pie", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (onClose != null) IconButton(onClick = onClose) { Icon(Icons.Filled.Close, tr("Cerrar")) }
            }
            if (lines.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    lines.forEach { l ->
                        Surface(onClick = { onLine(l.id) }, shape = RoundedCornerShape(8.dp), color = Color.Transparent) {
                            LineBadge(l.shortName, minWidth = 36.dp)
                        }
                    }
                }
            }
            NextBuses(live, liveLoaded)
            if (onClose != null) {
                FilledTonalButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { Text("Ver parada y horarios") }
            }
        }
    }
}

@Composable
private fun Pill(content: @Composable RowScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 4.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}
