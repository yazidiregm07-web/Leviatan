package app.leviatan.ui.stop

import app.leviatan.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.data.ArrivalTrack
import app.leviatan.data.LiveArrival
import app.leviatan.data.RouteShape
import app.leviatan.ui.components.LineBadge
import app.leviatan.ui.components.formatDistance
import app.leviatan.ui.components.movingBuses
import app.leviatan.ui.components.lineColor
import app.leviatan.ui.map.TransitMap
import kotlinx.coroutines.delay

/**
 * Un bus concreto que viene a tu parada: por dónde viene (en el mapa), cuándo llega
 * y el recorrido que hace desde tu parada.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArrivalScreen(stopId: String, line: String, headsign: String, dark: Boolean, onBack: () -> Unit, onStopClick: (String) -> Unit) {
    val repo = LeviatanApp.instance.repo
    val stop = remember(stopId) { repo.stop(stopId) } ?: return
    var arrival by remember { mutableStateOf<LiveArrival?>(null) }
    var track by remember { mutableStateOf<ArrivalTrack?>(null) }
    var gone by remember { mutableStateOf(false) }
    var fit by remember { mutableStateOf<List<DoubleArray>?>(null) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(stopId, line, headsign) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val list = runCatching { repo.liveArrivals(stop) }.getOrNull()
                if (list != null) {
                    val a = list.firstOrNull { it.line.equals(line, true) && it.headsign == headsign }
                        ?: list.firstOrNull { it.line.equals(line, true) }
                    arrival = a
                    gone = a == null
                    if (a != null) {
                        val t = repo.arrivalTrack(stop, a)
                        track = t
                        if (fit == null && t != null) {
                            fit = (t.approach + listOfNotNull(t.bus?.let { doubleArrayOf(it.lat, it.lon) }) + listOf(doubleArrayOf(stop.lat, stop.lon)))
                                .ifEmpty { listOf(doubleArrayOf(stop.lat, stop.lon)) }
                        }
                    }
                }
                if (fit == null) fit = listOf(doubleArrayOf(stop.lat, stop.lon))
                delay(10_000)
            }
        }
    }

    val color = lineColor(line)
    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
    // Panel deslizable con barrita: abajo se ve el mapa, arriba el recorrido.
    androidx.compose.material3.BottomSheetScaffold(
        sheetPeekHeight = 170.dp,
        sheetContent = {
            val t = track
            LazyColumn(Modifier.fillMaxWidth().height(screenH * 0.8f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                item {
                    val a = arrival
                    Text(
                        when {
                            a == null && gone -> "Este bus ya no aparece en el directo"
                            a == null -> "Buscando el bus…"
                            a.minutes <= 0 -> "Llegando a tu parada"
                            else -> "Llega en ${a.minutes} min"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        buildString {
                            append("Hacia $headsign")
                            if (a != null && a.meters >= 0) append(" · a ${formatDistance(a.meters)}")
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (t != null && t.bus == null && a != null) {
                        Text(
                            "No sé por dónde va exactamente: puede estar terminando el viaje anterior.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("RECORRIDO DESDE TU PARADA", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
                val stops = t?.nextStops ?: listOf(stop)
                itemsIndexed(stops, key = { i, s -> "$i${s.id}" }) { i, s ->
                    StopLine(s.name, s.number, first = i == 0, last = i == stops.lastIndex, color = color) { onStopClick(s.id) }
                }
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LineBadge(line)
                        Spacer(Modifier.width(10.dp))
                        Text(headsign, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Volver")) } },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            val t = track
            TransitMap(
                dark = dark,
                stops = t?.nextStops ?: listOf(stop),
                routes = listOfNotNull(
                    t?.ahead?.takeIf { it.size >= 2 }?.let { RouteShape(it, t.color, dashed = true) },
                    t?.approach?.takeIf { it.size >= 2 }?.let { RouteShape(it, t.color) },
                ),
                buses = movingBuses(listOfNotNull(t?.bus)),
                highlightStopId = stop.id,
                fitTo = fit,
                showUserLocation = true,
                stopLabelsMinZoom = 14f,
                onStopClick = onStopClick,
                bottomInset = 170.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun StopLine(name: String, number: Int, first: Boolean, last: Boolean, color: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable(onClick = onClick)) {
        Box(Modifier.width(28.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(
                Modifier.width(6.dp).fillMaxHeight().padding(top = if (first) 14.dp else 0.dp, bottom = if (last) 30.dp else 0.dp)
                    .background(color),
            )
            Box(
                Modifier.padding(top = 10.dp).size(if (first) 18.dp else 12.dp).background(color, CircleShape)
                    .padding(3.dp).background(if (first) color else Color.White, CircleShape),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = if (first) FontWeight.Bold else FontWeight.Medium)
            Text(
                if (first) "Tu parada · nº $number" else "nº $number",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Suppress("unused")
private val pill = RoundedCornerShape(50)
