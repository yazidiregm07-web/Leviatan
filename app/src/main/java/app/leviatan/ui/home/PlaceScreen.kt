package app.leviatan.ui.home

import app.leviatan.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import app.leviatan.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.ui.components.EmptyState
import app.leviatan.ui.components.PlacePickerDialog
import app.leviatan.ui.components.SectionHeader
import app.leviatan.ui.components.formatDistance
import app.leviatan.ui.lists.StopCard
import app.leviatan.ui.lists.rememberLive
import app.leviatan.ui.map.MapPlace
import app.leviatan.ui.map.TransitMap

/** Casa o Trabajo: la dirección en el mapa y sus paradas más cercanas con el directo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceScreen(which: String, dark: Boolean, onBack: () -> Unit, onStopClick: (String) -> Unit) {
    val app = LeviatanApp.instance
    val isHome = which == "home"
    val home by app.prefs.home.collectAsStateWithLifecycle()
    val work by app.prefs.work.collectAsStateWithLifecycle()
    val place = if (isHome) home else work
    val title = if (isHome) "Casa" else "Trabajo"
    var editing by remember { mutableStateOf(place == null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        place?.let {
                            Text(
                                listOf(it.label, it.subtitle).filter(String::isNotEmpty).joinToString(" · "),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Volver")) } },
                actions = { IconButton(onClick = { editing = true }) { Icon(Icons.Outlined.Edit, tr("Cambiar dirección")) } },
            )
        },
    ) { padding ->
        if (place == null) {
            Column(Modifier.padding(padding)) { EmptyState("Aún no has guardado $title", "Toca el lápiz para buscar la dirección.") }
        } else {
            val stops = remember(place) { app.repo.nearby(place.lat, place.lon, 6).filter { it.second <= 800 } }
            val live = rememberLive(stops.map { it.first })
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    TransitMap(
                locateButton = true,
                        dark = dark,
                        stops = stops.map { it.first },
                        places = listOf(MapPlace(place.lat, place.lon, title)),
                        fitTo = stops.map { doubleArrayOf(it.first.lat, it.first.lon) } + listOf(doubleArrayOf(place.lat, place.lon)),
                        stopLabelsMinZoom = 14f,
                        onStopClick = onStopClick,
                        modifier = Modifier.fillMaxWidth().height(240.dp)
                            .then(Modifier.padding(top = 8.dp)),
                    )
                }
                item {
                    Text(
                        "Las rutas en bus hasta aquí, con transbordos y hora de llegada, llegan en la fase 3.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item { SectionHeader("Paradas cerca de $title") }
                if (stops.isEmpty()) item { Text("No hay paradas a menos de 800 m.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(stops, key = { it.first.id }) { (s, d) ->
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

    if (editing) {
        PlacePickerDialog(
            if (isHome) "¿Dónde está tu casa?" else "¿Dónde trabajas?",
            onDismiss = { editing = false; if (place == null) onBack() },
            onPick = { if (isHome) app.prefs.setHome(it) else app.prefs.setWork(it); editing = false },
            onClear = if (place != null) ({ if (isHome) app.prefs.setHome(null) else app.prefs.setWork(null); editing = false }) else null,
        )
    }
}
