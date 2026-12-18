package app.leviatan.ui.lists

import app.leviatan.ui.theme.motifCorner
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.ui.components.appear
import app.leviatan.data.LiveArrival
import app.leviatan.data.Stop
import app.leviatan.ui.components.LineChips
import app.leviatan.ui.components.LineBadge
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/**
 * Directo de varias paradas, refrescado cada [periodMs] mientras la pantalla está visible.
 * Valor null = sin directo; ausente = cargando.
 */
@Composable
fun rememberLive(stops: List<Stop>, periodMs: Long = 15_000): SnapshotStateMap<String, List<LiveArrival>?> {
    val repo = LeviatanApp.instance.repo
    val map = remember {
        mutableStateMapOf<String, List<LiveArrival>?>().apply {
            // Lo guardado se descuenta con el tiempo que ha pasado, y si es viejo no se enseña.
            val now = System.currentTimeMillis()
            stops.forEach { s ->
                repo.cachedLive(s.id)?.takeIf { now - it.at < 3 * 60_000 }?.let { c ->
                    val gone = ((now - c.at) / 60_000).toInt()
                    put(s.id, c.arrivals.map { it.copy(minutes = (it.minutes - gone).coerceAtLeast(0)) })
                }
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(stops.map { it.id }) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                coroutineScope {
                    stops.map { s -> async { map[s.id] = runCatching { repo.liveArrivals(s) }.getOrNull() } }.awaitAll()
                }
                delay(periodMs)
            }
        }
    }
    return map
}

/** Tarjeta de parada: nombre, número, distancia, líneas y (opcional) próximos buses. */
@Composable
fun StopCard(
    stop: Stop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    distance: String? = null,
    showLive: Boolean = false,
    live: List<LiveArrival>? = null,
    liveLoaded: Boolean = false,
    isFavorite: Boolean? = null,
    onToggleFavorite: (() -> Unit)? = null,
    label: String? = null,
) {
    val lines = LeviatanApp.instance.repo.linesAt(stop.id)
    Surface(
        modifier = modifier.fillMaxWidth().appear().motifCorner(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        onClick = onClick,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    if (label != null) {
                        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(stop.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("Nº ${stop.number}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (distance != null) {
                    Text(distance, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (isFavorite != null && onToggleFavorite != null) {
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = if (isFavorite) "Quitar de favoritas" else "Añadir a favoritas",
                        tint = if (isFavorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp).clip(CircleShape).clickable(onClick = onToggleFavorite).padding(4.dp),
                    )
                }
            }
            if (showLive) NextBuses(live, liveLoaded) else if (lines.isNotEmpty()) LineChips(lines)
        }
    }
}

@Composable
fun NextBuses(arrivals: List<LiveArrival>?, loaded: Boolean) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when {
        !loaded -> Text("Buscando buses en directo…", style = MaterialTheme.typography.bodyMedium, color = muted)
        arrivals == null -> Text("Sin directo ahora mismo", style = MaterialTheme.typography.bodyMedium, color = muted)
        arrivals.isEmpty() -> Text("No hay buses en camino", style = MaterialTheme.typography.bodyMedium, color = muted)
        else -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            arrivals.take(3).forEach { a ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineBadge(a.line, minWidth = 34.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (a.minutes == 0) "ya" else "${a.minutes} min",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (a.minutes <= 3) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
