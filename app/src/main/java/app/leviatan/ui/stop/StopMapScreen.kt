package app.leviatan.ui.stop

import app.leviatan.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.data.BusPosition
import app.leviatan.data.RouteShape
import app.leviatan.ui.components.LineBadge
import app.leviatan.ui.components.formatDistance
import app.leviatan.ui.map.TransitMap
import kotlinx.coroutines.delay

/** Mapa de una parada con los buses que se le acercan (posición estimada). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopMapScreen(stopId: String, dark: Boolean, onBack: () -> Unit) {
    val repo = LeviatanApp.instance.repo
    val stop = remember(stopId) { repo.stop(stopId) } ?: return
    var buses by remember { mutableStateOf<List<BusPosition>>(emptyList()) }
    var routes by remember { mutableStateOf<List<RouteShape>>(emptyList()) }
    var fit by remember { mutableStateOf<List<DoubleArray>?>(null) }
    var error by remember { mutableStateOf(false) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(stopId) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                runCatching { repo.liveArrivals(stop) }
                    .onSuccess { arrivals ->
                        val (b, r) = repo.approachingBuses(stop, arrivals)
                        buses = b; routes = r; error = false
                        if (fit == null) fit = (b.map { doubleArrayOf(it.lat, it.lon) } + listOf(doubleArrayOf(stop.lat, stop.lon)))
                    }
                    .onFailure { error = true; if (fit == null) fit = listOf(doubleArrayOf(stop.lat, stop.lon)) }
                delay(10_000)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stop.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        Text("Buses acercándose · posición estimada", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Volver")) } },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            TransitMap(
                dark = dark,
                stops = listOf(stop),
                routes = routes,
                buses = app.leviatan.ui.components.movingBuses(buses),
                highlightStopId = stop.id,
                fitTo = fit,
                showUserLocation = true,
                modifier = Modifier.fillMaxSize(),
            )
            val text = when {
                error -> "Sin conexión con el directo"
                buses.isEmpty() -> "No hay buses en camino ahora mismo"
                else -> null
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shadowElevation = 6.dp,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (text != null) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    buses.sortedBy { it.minutes }.take(4).forEach { b ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LineBadge(b.line, minWidth = 40.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(b.headsign, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (b.minutes == 0) "Llegando" else "${b.minutes} min",
                                fontWeight = FontWeight.Bold,
                                color = if (b.minutes <= 3) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}
