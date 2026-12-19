package app.leviatan.ui.components

import app.leviatan.i18n.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import app.leviatan.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.data.Place
import app.leviatan.data.MY_LOCATION_LABEL
import app.leviatan.data.isMyLocation
import app.leviatan.data.myLocationPlace
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Buscador de sitios a pantalla completa: calle y número, sitio o parada.
 * Con "Tu ubicación", Casa/Trabajo y búsquedas recientes.
 */
@Composable
fun PlacePickerDialog(
    title: String,
    onDismiss: () -> Unit,
    onPick: (Place) -> Unit,
    onClear: (() -> Unit)? = null,
    /** Ofrece "Tu ubicación" como sitio (se resuelve al planificar). */
    allowMyLocation: Boolean = false,
    showSaved: Boolean = false,
) {
    val app = LeviatanApp.instance
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val recents by app.prefs.recentPlaces.collectAsStateWithLifecycle()
    val home by app.prefs.home.collectAsStateWithLifecycle()
    val work by app.prefs.work.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }

    val stopResults = remember(query) {
        if (query.trim().length < 2) emptyList() else app.repo.search(query, limit = 4)
    }

    LaunchedEffect(query) {
        error = null
        if (query.trim().length < 3) { results = emptyList(); loading = false; return@LaunchedEffect }
        delay(350) // espera a que dejes de escribir
        loading = true
        runCatching { app.geocoder.search(query) }
            .onSuccess { results = it }
            .onFailure { error = "No se pudo buscar la dirección. ¿Tienes conexión?" }
        loading = false
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    fun pick(p: Place, remember: Boolean = true) {
        if (remember && !p.isMyLocation()) app.prefs.addRecentPlace(p)
        onPick(p)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, fontSize = 30.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f), lineHeight = 34.sp)
                    TextButton(onClick = onDismiss) { Text("Cancelar", style = MaterialTheme.typography.titleMedium) }
                }
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Calle y número, sitio o parada") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = if (query.isNotEmpty()) ({
                        IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, tr("Borrar")) }
                    }) else null,
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).focusRequester(focus),
                )
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                }

                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (query.isBlank()) {
                        if (allowMyLocation) item {
                            PlaceRow(Icons.Filled.MyLocation, MY_LOCATION_LABEL, null, highlight = true) { pick(myLocationPlace(), remember = false) }
                        } else item {
                            PlaceRow(Icons.Filled.MyLocation, "Usar mi ubicación actual", null, highlight = true) {
                                scope.launch {
                                    loading = true
                                    val loc = app.location.current()
                                    loading = false
                                    if (loc == null) error = "No encuentro tu ubicación. Activa el GPS."
                                    else pick(app.geocoder.reverse(loc.latitude, loc.longitude) ?: Place("Mi ubicación", loc.latitude, loc.longitude))
                                }
                            }
                        }
                        if (showSaved) {
                            home?.let { h -> item { PlaceRow(Icons.Outlined.Home, "Casa", h.label) { pick(h, remember = false) } } }
                            work?.let { w -> item { PlaceRow(Icons.Outlined.Work, "Trabajo", w.label) { pick(w, remember = false) } } }
                        }
                        if (recents.isNotEmpty()) {
                            item {
                                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("RECIENTES", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { app.prefs.clearRecentPlaces() }) { Text("Borrar") }
                                }
                            }
                            items(recents, key = { "r" + it.encode() }) { p ->
                                PlaceRow(Icons.Outlined.History, p.label, p.subtitle, onRemove = { app.prefs.removeRecentPlace(p) }) { pick(p) }
                            }
                        }
                    } else {
                        items(results, key = { "g" + it.encode() }) { p ->
                            PlaceRow(Icons.Outlined.Place, p.label, p.subtitle) { pick(p) }
                        }
                        if (stopResults.isNotEmpty()) {
                            item { SectionLabel("PARADAS") }
                            items(stopResults, key = { "s" + it.id }) { s ->
                                PlaceRow(Icons.Outlined.DirectionsBus, s.name, "Parada ${s.number}") {
                                    pick(Place(s.name, s.lat, s.lon, "Parada ${s.number}"))
                                }
                            }
                        }
                        if (!loading && results.isEmpty() && stopResults.isEmpty() && error == null && query.trim().length >= 3) {
                            item {
                                Text(
                                    "No encuentro «${query.trim()}». Prueba con el nombre de la calle y el número, por ejemplo «Rúa do Pereiro 66».",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp),
                                )
                            }
                        }
                    }
                    if (onClear != null) item {
                        TextButton(onClick = onClear, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                            Text("Quitar esta dirección", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun PlaceRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    highlight: Boolean = false,
    onRemove: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
                    color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrEmpty()) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (onRemove != null) IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, tr("Quitar"), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        HorizontalDivider(Modifier.padding(start = 74.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
    }
}
