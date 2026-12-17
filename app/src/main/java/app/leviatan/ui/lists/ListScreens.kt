package app.leviatan.ui.lists

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.data.LiveArrival
import app.leviatan.data.Stop
import app.leviatan.ui.components.EmptyState
import app.leviatan.ui.components.LineBadge
import app.leviatan.ui.components.StopRow
import app.leviatan.ui.components.formatDistance
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ Cercanas

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NearbyScreen(onStopClick: (String) -> Unit) {
    val app = LeviatanApp.instance
    val stops by app.repo.stops.collectAsStateWithLifecycle()
    val favorites by app.prefs.favorites.collectAsStateWithLifecycle()
    var hasPermission by remember { mutableStateOf(app.location.hasPermission()) }
    var nearby by remember { mutableStateOf<List<Pair<Stop, Int>>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var trigger by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = it.values.any { granted -> granted }
    }

    LaunchedEffect(hasPermission, stops, trigger) {
        if (!hasPermission || stops.isEmpty()) return@LaunchedEffect
        loading = true
        val loc = app.location.current()
        nearby = loc?.let { app.repo.nearby(it.latitude, it.longitude) }
        loading = false
    }

    when {
        !hasPermission -> EmptyState(
            "Paradas cerca de ti",
            "Para ver las paradas cercanas necesito tu ubicación. No sale del móvil.",
        ) {
            Button(onClick = {
                launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }) { Text("Permitir ubicación") }
        }
        nearby == null && loading -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.padding(8.dp))
            Text("Buscando tu ubicación…")
        }
        nearby == null -> EmptyState("No encuentro tu ubicación", "Activa el GPS y vuelve a intentarlo.") {
            Button(onClick = { trigger++ }) { Text("Reintentar") }
        }
        else -> PullToRefreshBox(isRefreshing = loading, onRefresh = { scope.launch { trigger++ } }) {
            LazyColumn(Modifier.fillMaxSize()) {
                items(nearby!!, key = { it.first.id }) { (stop, dist) ->
                    StopRow(
                        stop,
                        onClick = { onStopClick(stop.id) },
                        trailing = formatDistance(dist),
                        isFavorite = stop.id in favorites,
                        onToggleFavorite = { app.prefs.toggleFavorite(stop.id) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Buscar

@Composable
fun SearchScreen(onStopClick: (String) -> Unit) {
    val app = LeviatanApp.instance
    val stops by app.repo.stops.collectAsStateWithLifecycle()
    val favorites by app.prefs.favorites.collectAsStateWithLifecycle()
    val recent by app.prefs.recent.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query, stops) { app.repo.search(query) }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            placeholder = { Text("Nombre o número de parada") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, "Borrar") }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            shape = MaterialTheme.shapes.extraLarge,
        )
        val list = if (query.isBlank()) recent.mapNotNull { app.repo.stop(it) } else results
        if (query.isBlank() && list.isNotEmpty()) {
            Text(
                "Recientes",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (query.isNotBlank() && list.isEmpty()) {
            EmptyState("Sin resultados", "Prueba con otra calle o con el número del poste.")
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.id }) { stop ->
                StopRow(
                    stop,
                    onClick = { onStopClick(stop.id) },
                    isFavorite = stop.id in favorites,
                    onToggleFavorite = { app.prefs.toggleFavorite(stop.id) },
                )
                HorizontalDivider()
            }
        }
    }
}

// ------------------------------------------------------------------ Favoritas

@Composable
fun FavoritesScreen(onStopClick: (String) -> Unit) {
    val app = LeviatanApp.instance
    val stops by app.repo.stops.collectAsStateWithLifecycle()
    val favorites by app.prefs.favorites.collectAsStateWithLifecycle()
    val favStops = remember(favorites, stops) { favorites.mapNotNull { app.repo.stop(it) } }
    val live = remember { mutableStateMapOf<String, List<LiveArrival>?>() }

    // Próximos buses de cada favorita, refrescados cada 30 s.
    LaunchedEffect(favStops) {
        while (true) {
            coroutineScope {
                favStops.map { s ->
                    async { live[s.id] = runCatching { app.repo.liveArrivals(s) }.getOrNull() }
                }.awaitAll()
            }
            delay(30_000)
        }
    }

    if (favStops.isEmpty()) {
        EmptyState(
            "Aún no tienes favoritas",
            "Toca la estrella de una parada para tenerla aquí con sus próximos buses.",
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(favStops, key = { it.id }) { stop ->
            StopRow(
                stop,
                onClick = { onStopClick(stop.id) },
                isFavorite = true,
                onToggleFavorite = { app.prefs.toggleFavorite(stop.id) },
                extra = { NextBuses(live[stop.id], loaded = live.containsKey(stop.id)) },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun NextBuses(arrivals: List<LiveArrival>?, loaded: Boolean) {
    when {
        !loaded -> Text("Cargando…", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        arrivals == null -> Text("Sin directo", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        arrivals.isEmpty() -> Text("No hay buses en camino", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            arrivals.take(3).forEach { a ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineBadge(a.line, minWidth = 28.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        if (a.minutes == 0) "ya" else "${a.minutes}′",
                        fontWeight = FontWeight.Bold,
                        color = if (a.minutes <= 3) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
