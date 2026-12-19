package app.leviatan.ui.lists

import app.leviatan.i18n.tr
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import app.leviatan.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.data.QrStops
import androidx.compose.material.icons.filled.QrCode2
import app.leviatan.data.Stop
import app.leviatan.ui.components.SectionHeader
import app.leviatan.ui.components.formatDistance

/** Estado de "paradas cerca de ti". */
class NearbyState(
    val hasPermission: Boolean,
    val loading: Boolean,
    val stops: List<Pair<Stop, Int>>?,
    val requestPermission: () -> Unit,
    val reload: () -> Unit,
)

@Composable
fun rememberNearby(limit: Int = 12): NearbyState {
    val app = LeviatanApp.instance
    val all by app.repo.stops.collectAsStateWithLifecycle()
    var hasPermission by remember { mutableStateOf(app.location.hasPermission()) }
    var loading by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf<List<Pair<Stop, Int>>?>(null) }
    var trigger by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = it.values.any { granted -> granted }
    }
    LaunchedEffect(hasPermission, all.size, trigger) {
        if (!hasPermission || all.isEmpty()) return@LaunchedEffect
        loading = true
        app.location.current()?.let { list = app.repo.nearby(it.latitude, it.longitude, limit) }
        loading = false
    }
    return NearbyState(
        hasPermission, loading, list,
        requestPermission = {
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        },
        reload = { trigger++ },
    )
}

@Composable
fun SearchField(query: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Clear, tr("Borrar")) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        shape = MaterialTheme.shapes.extraLarge,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    )
}

/** Pestaña Paradas: buscador, recientes y cercanas. */
@Composable
fun StopsScreen(onStopClick: (String) -> Unit) {
    val app = LeviatanApp.instance
    val all by app.repo.stops.collectAsStateWithLifecycle()
    val favorites by app.prefs.favorites.collectAsStateWithLifecycle()
    val recent by app.prefs.recent.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query, all) { app.repo.search(query) }
    val nearby = rememberNearby(15)
    val context = androidx.compose.ui.platform.LocalContext.current
    // Escanear el QR del poste de la parada: se busca en el texto un número de parada que exista.
    val scanner = androidx.activity.compose.rememberLauncherForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { r ->
        val text = r.contents ?: return@rememberLauncherForActivityResult
        val stop = QrStops.find(text) { n -> app.repo.stopByNumber(n) }
        if (stop != null) onStopClick(stop.id)
        else android.widget.Toast.makeText(context, tr("Ese QR no es de una parada de Vitrasa"), android.widget.Toast.LENGTH_LONG).show()
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { SearchField(query, { query = it }, "Calle, parada o número", Modifier.padding(top = 8.dp)) }
        if (query.isBlank()) item {
            androidx.compose.material3.FilledTonalButton(
                onClick = {
                    scanner.launch(
                        com.journeyapps.barcodescanner.ScanOptions()
                            .setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
                            .setPrompt("Apunta al QR del poste de la parada")
                            .setBeepEnabled(false)
                            .setOrientationLocked(true)
                            .setCaptureActivity(PortraitCaptureActivity::class.java),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.QrCode2, null)
                androidx.compose.foundation.layout.Spacer(Modifier.padding(4.dp))
                Text("Escanear QR de la parada")
            }
        }

        if (query.isNotBlank()) {
            if (results.isEmpty()) item {
                Text("Sin resultados. Prueba con otra calle o con el número del poste.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
            }
            items(results, key = { "r" + it.id }) { s ->
                StopCard(s, { onStopClick(s.id) }, isFavorite = s.id in favorites, onToggleFavorite = { app.prefs.toggleFavorite(s.id) })
            }
            return@LazyColumn
        }

        val recents = recent.take(4).mapNotNull { app.repo.stop(it) }
        if (recents.isNotEmpty()) {
            item { SectionHeader("Recientes") }
            items(recents, key = { "h" + it.id }) { s ->
                StopCard(s, { onStopClick(s.id) }, isFavorite = s.id in favorites, onToggleFavorite = { app.prefs.toggleFavorite(s.id) })
            }
        }

        item { SectionHeader("Paradas cerca de ti") }
        when {
            !nearby.hasPermission -> item {
                Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                    FilledTonalButton(onClick = nearby.requestPermission) { Text("Usar mi ubicación") }
                }
            }
            nearby.stops == null && nearby.loading -> item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            nearby.stops == null -> item {
                Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                    FilledTonalButton(onClick = nearby.reload) { Text("No encuentro tu ubicación · reintentar") }
                }
            }
            else -> items(nearby.stops, key = { "n" + it.first.id }) { (s, d) ->
                StopCard(
                    s, { onStopClick(s.id) },
                    distance = formatDistance(d),
                    isFavorite = s.id in favorites,
                    onToggleFavorite = { app.prefs.toggleFavorite(s.id) },
                )
            }
        }
    }
}
