package app.leviatan.ui.trip

import app.leviatan.i18n.tr
import app.leviatan.ui.theme.motifCorner
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.data.Weather
import app.leviatan.ui.components.appear
import app.leviatan.data.Guidance
import app.leviatan.data.GuidanceKind
import app.leviatan.trip.ActiveTrip
import app.leviatan.trip.TripTracker
import app.leviatan.ui.alerts.TrafficAlertCard
import app.leviatan.ui.alerts.TransitAlertCard
import app.leviatan.data.BusLeg
import app.leviatan.data.Journey
import app.leviatan.data.LiveArrival
import app.leviatan.data.RouteShape
import app.leviatan.data.SavedTrip
import app.leviatan.data.TimeMode
import app.leviatan.data.TransitRepository
import app.leviatan.data.TripPoint
import app.leviatan.data.WalkLeg
import app.leviatan.data.WalkPath
import app.leviatan.data.isMyLocation
import app.leviatan.ui.components.LineBadge
import app.leviatan.ui.components.PlacePickerDialog
import app.leviatan.ui.components.clock
import app.leviatan.ui.components.lineColor
import app.leviatan.ui.map.MapPlace
import app.leviatan.ui.map.TransitMap
import app.leviatan.ui.lists.rememberLive
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlinx.coroutines.async

private enum class SortBy(val label: String) { BEST("Mejores"), TRANSFERS("Menos trasbordos"), WALK("Andar menos") }

fun shortLine(routeId: String): String = LeviatanApp.instance.repo.lineOfRoute(routeId)?.shortName ?: routeId

private fun mins(sec: Int) = ((sec + 30) / 60).coerceAtLeast(1)

private fun durationText(sec: Int): String {
    val m = (sec + 30) / 60
    return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
}

private fun meters(m: Int) = if (m < 1000) "$m m" else "%.1f km".format(m / 1000.0).replace('.', ',')

/** Resultados de "¿A dónde vas?". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutesScreen(onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val app = LeviatanApp.instance
    val req by app.trip.request.collectAsStateWithLifecycle()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf(app.trip.results) }
    var picking by remember { mutableStateOf<String?>(null) }
    var showTime by remember { mutableStateOf(false) }
    var sort by remember { mutableStateOf(SortBy.BEST) }
    // Si llueve, se priorizan las rutas con menos andar (se puede cambiar con los filtros).
    var raining by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (app.trip.request.value.mode == TimeMode.NOW && Weather.isRaining() == true) {
            raining = true
            if (sort == SortBy.BEST) sort = SortBy.WALK
        }
    }
    var estimatedFrom by remember { mutableStateOf<java.time.LocalDate?>(null) }

    LaunchedEffect(req) {
        val dest = req.destination ?: run { error = "Elige a dónde vas"; loading = false; return@LaunchedEffect }
        loading = true; error = null
        val needGps = req.origin.isMyLocation() || dest.isMyLocation()
        // Ubicación: la última conocida si es reciente, para no hacer esperar.
        val loc = if (!needGps) null else app.location.lastKnown()
            ?.takeIf { System.currentTimeMillis() - it.time < 10 * 60_000 } ?: app.location.current(6000)
        if (needGps && loc == null) {
            error = "No encuentro tu ubicación. Activa el GPS o elige otro sitio."
            loading = false
            return@LaunchedEffect
        }
        fun point(p: app.leviatan.data.Place) =
            if (p.isMyLocation()) TripPoint("Tu ubicación", loc!!.latitude, loc.longitude) else TripPoint(p.label, p.lat, p.lon)
        val origin = point(req.origin)
        val destination = point(dest)
        val today = TransitRepository.today()
        val date = if (req.mode == TimeMode.NOW) today else req.date ?: today
        val time = if (req.mode == TimeMode.NOW) LocalTime.now(TransitRepository.ZONE).toSecondOfDay() else req.minutes * 60
        estimatedFrom = if (app.repo.isEstimatedDate(date)) app.repo.effectiveDate(date) else null
        runCatching { app.repo.planTrip(origin, destination, date, time, req.mode == TimeMode.ARRIVE) }
            .onSuccess { raw ->
                results = raw
                app.trip.results = raw; app.trip.resultsDate = date
                app.trip.resultsOrigin = origin; app.trip.resultsDestination = destination
                if (raw.isEmpty()) error = "No encuentro buses para ese viaje a esa hora. Prueba con otra hora o con otro día."
                loading = false
                // «Llévame a casa / al trabajo»: abre directamente la mejor ruta.
                if (app.trip.autoOpenFirst) {
                    app.trip.autoOpenFirst = false
                    if (raw.isNotEmpty()) onOpen(0)
                }
                // Después, tiempos a pie por calles reales (sin hacer esperar).
                val refined = kotlinx.coroutines.withTimeoutOrNull(15_000) {
                    kotlinx.coroutines.coroutineScope {
                        raw.map { j -> async { runCatching { app.repo.refineWalking(j, app.walking) }.getOrDefault(j) } }.map { d -> d.await() }
                    }
                }
                if (refined != null) { results = refined; app.trip.results = refined }
            }
            .onFailure { error = "No se pudo calcular la ruta: ${it.message}" }
        loading = false
    }

    val sorted = remember(results, sort) {
        when (sort) {
            SortBy.BEST -> results
            SortBy.TRANSFERS -> results.sortedWith(compareBy<Journey> { if (it.buses.isEmpty()) 9 else it.transfers }.thenBy { it.arrive })
            SortBy.WALK -> results.sortedWith(compareBy<Journey> { it.walkMeters }.thenBy { it.arrive })
        }
    }
    val firstStops = remember(results) {
        results.mapNotNull { j -> j.buses.firstOrNull()?.from?.stopId }.distinct().take(6).mapNotNull { app.repo.stop(it) }
    }
    val live = if (req.mode == TimeMode.NOW) rememberLive(firstStops, 10_000) else null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rutas") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Volver")) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            EndpointRow(Icons.Outlined.MyLocation, if (req.origin.isMyLocation()) "Tu ubicación" else req.origin.label) { picking = "origin" }
                            HorizontalDivider(Modifier.padding(start = 38.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            EndpointRow(PinIcon, req.destination?.let { if (it.isMyLocation()) "Tu ubicación" else it.label } ?: "¿A dónde vas?") { picking = "dest" }
                        }
                        IconButton(onClick = {
                            val d = req.destination ?: return@IconButton
                            app.trip.update { it.copy(origin = d, destination = it.origin) }
                        }) { Icon(Icons.Filled.SwapVert, tr("Invertir")) }
                    }
                }
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(Icons.Outlined.Schedule, timeLabel(req), selected = showTime || req.mode != TimeMode.NOW) { showTime = !showTime }
                    SortBy.entries.forEach { s ->
                        FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(s.label) }, shape = RoundedCornerShape(50))
                    }
                }
            }
            item {
                AnimatedVisibility(showTime) {
                    TimePanel(req, onChange = { r -> app.trip.update { r } }, onDone = { showTime = false })
                }
            }
            if (raining) item {
                Text(
                    "🌧 Está lloviendo en Vigo: te enseño primero las rutas con menos andar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            estimatedFrom?.takeIf { !loading }?.let { d ->
                item {
                    Text(
                        "Vitrasa no ha publicado el horario de este día: uso el del ${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.forLanguageTag("es-ES"))} ${d.dayOfMonth}. Los minutos en directo sí son reales.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            if (loading) item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            error?.takeIf { !loading }?.let { msg ->
                item { Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp)) }
            }
            if (!loading) itemsIndexed(sorted, key = { _, j -> j.signature + j.depart }) { _, j ->
                JourneyCard(j, live) { onOpen(results.indexOf(j)) }
            }
        }
    }

    when (picking) {
        "dest" -> PlacePickerDialog(
            whereToTitle(), onDismiss = { picking = null },
            onPick = { p -> app.trip.update { it.copy(destination = p) }; picking = null }, allowMyLocation = true, showSaved = true,
        )
        "origin" -> PlacePickerDialog(
            "¿Desde dónde sales?", onDismiss = { picking = null },
            onPick = { p -> app.trip.update { it.copy(origin = p) }; picking = null }, allowMyLocation = true, showSaved = true,
        )
    }
}

/** Directo de la línea de [leg] en su parada de subida (minutos), si lo hay. */
private fun liveFor(leg: BusLeg, live: Map<String, List<LiveArrival>?>?): Int? {
    val list = live?.get(leg.from.stopId) ?: return null
    val line = shortLine(leg.routeId)
    return list.filter { it.line.equals(line, ignoreCase = true) }.minOfOrNull { it.minutes }
}

/** Minutos andando hasta la parada del primer bus, si la ruta empieza ya (salir ahora). */
private fun walkToFirstBus(j: Journey): Int? {
    val now = LocalTime.now().toSecondOfDay()
    if (j.depart > now + 180) return null
    val secs = j.legs.takeWhile { it is WalkLeg }.sumOf { it.end - it.start }
    return (secs + 59) / 60
}

/**
 * Directo del primer bus comparado con lo que tardas en llegar andando a la parada.
 * catchable: el primer bus de esa línea al que te da tiempo. missed: uno anterior que llega antes que tú.
 */
private data class LiveCatch(val catchable: Int?, val missed: Int?, val walk: Int)

private fun liveCatch(j: Journey, live: Map<String, List<LiveArrival>?>?): LiveCatch? {
    val first = j.buses.firstOrNull() ?: return null
    val list = live?.get(first.from.stopId) ?: return null
    val line = shortLine(first.routeId)
    val mins = list.filter { it.line.equals(line, ignoreCase = true) }.map { it.minutes }.sorted()
    if (mins.isEmpty()) return null
    val walk = walkToFirstBus(j) ?: return LiveCatch(mins.first(), null, 0)
    val ok = mins.firstOrNull { it >= walk }
    val missed = mins.lastOrNull { it < walk }
    return LiveCatch(ok, missed, walk)
}

@Composable
private fun CatchWarning(c: LiveCatch?) {
    if (c?.missed == null) return
    Text(
        buildString {
            append("⚠ El que pasa en ${c.missed} min no te da tiempo (${c.walk} min andando).")
            if (c.catchable != null) append(" Coges el siguiente, en ${c.catchable} min.")
            else append(" Mira otra opción.")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JourneyCard(j: Journey, live: Map<String, List<LiveArrival>?>?, onClick: () -> Unit) {
    val first = j.buses.firstOrNull()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
        modifier = Modifier.fillMaxWidth().appear().motifCorner(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${clock(j.depart)} → ${clock(j.arrive)}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.weight(1f),
                )
                Text(durationText(j.duration), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                j.legs.forEachIndexed { i, leg ->
                    if (i > 0) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp).align(Alignment.CenterVertically))
                    when (leg) {
                        is WalkLeg -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.CenterVertically)) {
                            Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${mins(leg.end - leg.start)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        is BusLeg -> LineBadge(shortLine(leg.routeId), minWidth = 34.dp, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterVertically))
                    }
                }
            }
            if (first != null) {
                val c = liveCatch(j, live)
                val liveMin = if (c != null) c.catchable else liveFor(first, live)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Sale de ${first.from.name} a las ${clock(first.start)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (liveMin != null) LiveTag(liveMin)
                }
                CatchWarning(c)
                val alerted = j.buses.map { shortLine(it.routeId) }.distinct().filter { LeviatanApp.instance.alerts.forLine(it).isNotEmpty() }
                if (alerted.isNotEmpty()) Text(
                    "⚠ Aviso de Vitrasa en ${if (alerted.size == 1) "la línea " else "las líneas "}${alerted.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                if (j.tightTransfer) Text("⚠ Trasbordo muy justo andando", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                Text(
                    buildString {
                        append(if (j.transfers == 0) "Sin trasbordos" else if (j.transfers == 1) "1 trasbordo" else "${j.transfers} trasbordos")
                        append(" · ${meters(j.walkMeters)} a pie")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("Andando todo el camino · ${meters(j.walkMeters)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LiveTag(minutes: Int) {
    Surface(shape = RoundedCornerShape(50), color = app.leviatan.ui.theme.LiveGreen.copy(alpha = 0.16f)) {
        Text(
            if (minutes <= 0) "● llegando" else "● en $minutes min",
            color = app.leviatan.ui.theme.LiveGreen,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** Detalle de una ruta: mapa con el recorrido, pasos y guía con el GPS. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteDetailScreen(index: Int, dark: Boolean, onBack: () -> Unit, onStopClick: (String) -> Unit) {
    val app = LeviatanApp.instance
    val context = LocalContext.current
    val active by TripTracker.active.collectAsStateWithLifecycle()
    // index < 0: el viaje en curso (desde la notificación o el widget).
    val journey = remember(index) { if (index < 0) TripTracker.active.value?.journey else app.trip.results.getOrNull(index) }
    val req by app.trip.request.collectAsStateWithLifecycle()
    if (journey == null) { LaunchedEffect(Unit) { onBack() }; return }

    val walkColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb().toLong() and 0xFFFFFFFFL
    var shapes by remember { mutableStateOf<List<RouteShape>>(emptyList()) }
    var walkPaths by remember { mutableStateOf<Map<WalkLeg, WalkPath>>(emptyMap()) }
    LaunchedEffect(journey) {
        suspend fun draw() = journey.legs.map { leg ->
            when (leg) {
                is WalkLeg -> RouteShape(
                    (leg.path ?: walkPaths[leg])?.points ?: listOf(doubleArrayOf(leg.from.lat, leg.from.lon), doubleArrayOf(leg.to.lat, leg.to.lon)),
                    walkColor, dashed = true,
                )
                is BusLeg -> RouteShape(app.repo.legShape(leg), app.repo.lineOfRoute(leg.routeId)?.color ?: 0xFF5E717C)
            }
        }
        shapes = draw()
        // Tramos a pie por calles reales (si el servidor responde).
        val paths = HashMap<WalkLeg, WalkPath>()
        journey.legs.filterIsInstance<WalkLeg>().forEach { w ->
            (w.path ?: app.walking.route(w.from.lat, w.from.lon, w.to.lat, w.to.lon))?.let { paths[w] = it }
        }
        if (paths.isNotEmpty()) { walkPaths = paths; shapes = draw() }
    }
    val alertsState by app.alerts.state.collectAsStateWithLifecycle()
    val lineAlerts = remember(journey, alertsState) {
        journey.buses.map { shortLine(it.routeId) }.distinct().flatMap { app.alerts.forLine(it) }.distinctBy { it.id }
    }
    val trafficOnRoute = remember(shapes, alertsState) {
        shapes.filter { !it.dashed }.flatMap { app.alerts.trafficNear(it.points) }.distinctBy { it.id + it.lat }
    }
    val legStops = remember(journey) { journey.buses.flatMap { it.stopIds }.distinct().mapNotNull { app.repo.stop(it) } }
    val boardStops = remember(journey) { journey.buses.mapNotNull { b -> b.from.stopId?.let { app.repo.stop(it) } }.distinct() }
    val isToday = app.trip.resultsDate == TransitRepository.today()
    val live = if (isToday) rememberLive(boardStops, 10_000) else null
    val guiding = active?.journey == journey
    LaunchedEffect(active?.walkPaths) { active?.walkPaths?.let { if (guiding && it.isNotEmpty()) walkPaths = walkPaths + it } }
    val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (app.location.hasPermission()) TripTracker.start(context, journey, walkPaths)
        else Toast.makeText(context, tr("Activa la ubicación para seguir el viaje"), Toast.LENGTH_SHORT).show()
    }
    val firstBus = journey.buses.firstOrNull()
    val catch = liveCatch(journey, live)
    // Panel deslizable: arrástralo hacia abajo para ver más mapa, hacia arriba para ver los pasos.
    val sheetState = androidx.compose.material3.rememberBottomSheetScaffoldState()
    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
    val origin = journey.legs.first().from
    val dest = journey.legs.last().to
    val fit = remember(journey) { journey.legs.flatMap { listOf(doubleArrayOf(it.from.lat, it.from.lon), doubleArrayOf(it.to.lat, it.to.lon)) } }
    val primary = MaterialTheme.colorScheme.primary.toArgb()
    val tertiary = MaterialTheme.colorScheme.tertiary.toArgb()

    androidx.compose.material3.BottomSheetScaffold(
        scaffoldState = sheetState,
        // Recogido deja ver casi todo el mapa; se sube con la barrita para ver los pasos.
        sheetPeekHeight = if (guiding) 230.dp else 150.dp,
        sheetShadowElevation = 8.dp,
        topBar = {
            TopAppBar(
                title = { Text("${clock(journey.depart)} → ${clock(journey.arrive)} · ${durationText(journey.duration)}") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Volver")) } },
            )
        },
        sheetContent = {
          Column(Modifier.fillMaxWidth().height(screenH * 0.82f)) {
            androidx.compose.animation.AnimatedVisibility(guiding) { GuidanceBanner(active) { TripTracker.stop(context) } }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            ) {
                item {
                    Text(durationText(journey.duration), fontSize = 34.sp, fontWeight = FontWeight.Black)
                    Text(
                        if (guiding) "Plan: salida ${clock(journey.depart)} · llegada ${clock(journey.arrive)}"
                        else "Sal a las ${clock(journey.depart)} y llegas a las ${clock(journey.arrive)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                        if (!guiding && isToday) Button(onClick = {
                            val perms = buildList {
                                add(android.Manifest.permission.ACCESS_FINE_LOCATION)
                                add(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                                if (android.os.Build.VERSION.SDK_INT >= 33) add(android.Manifest.permission.POST_NOTIFICATIONS)
                            }
                            permLauncher.launch(perms.toTypedArray())
                        }) {
                            Icon(Icons.Filled.Navigation, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Empezar")
                        }
                        OutlinedButton(onClick = {
                            val o = req.origin
                            val d = req.destination ?: return@OutlinedButton
                            app.prefs.saveTrip(SavedTrip(d.label, o, d))
                            Toast.makeText(context, tr("Guardado en Mis trayectos"), Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Outlined.BookmarkAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Guardar")
                        }
                        // Compartir tu llegada (WhatsApp o cualquier app).
                        IconButton(onClick = {
                            val buses = journey.buses.joinToString(" y ") { "el ${shortLine(it.routeId)}" }
                            val text = buildString {
                                append("Voy a ${dest.name}")
                                if (buses.isNotEmpty()) append(" en $buses")
                                append(". Llego hacia las ${clock(active?.journey?.arrive ?: journey.arrive)}.")
                            }
                            context.startActivity(
                                android.content.Intent.createChooser(
                                    android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                        .putExtra(android.content.Intent.EXTRA_TEXT, text),
                                    "Compartir llegada",
                                ),
                            )
                        }) { Icon(Icons.Filled.Share, tr("Compartir llegada"), tint = MaterialTheme.colorScheme.primary) }
                    }
                }
                if (lineAlerts.isNotEmpty() || trafficOnRoute.isNotEmpty()) {
                    item {
                        Text(
                            "Avisos en tu ruta",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    lineAlerts.forEach { a -> item { Box(Modifier.padding(bottom = 8.dp)) { TransitAlertCard(a) } } }
                    trafficOnRoute.forEach { a -> item { Box(Modifier.padding(bottom = 8.dp)) { TrafficAlertCard(a) } } }
                }
                item { StepEndpoint(clock(journey.depart), "Sal de ${origin.name}", MaterialTheme.colorScheme.tertiary) }
                journey.legs.forEach { leg ->
                    item {
                        when (leg) {
                            is WalkLeg -> WalkStepRow(leg, walkPaths[leg])
                            is BusLeg -> if (leg === firstBus && catch != null) BusStep(leg, catch.catchable, onStopClick, catch)
                            else BusStep(leg, liveFor(leg, live), onStopClick)
                        }
                    }
                }
                item { StepEndpoint(clock(journey.arrive), "Llegas a ${dest.name}", MaterialTheme.colorScheme.primary) }
            }
          }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            TransitMap(
                dark = dark,
                stops = legStops,
                routes = shapes,
                places = listOf(MapPlace(origin.lat, origin.lon, origin.name, tertiary), MapPlace(dest.lat, dest.lon, dest.name, primary)) +
                    journey.buses.map { b ->
                        MapPlace(b.from.lat, b.from.lon, b.from.name, (app.repo.lineOfRoute(b.routeId)?.color ?: 0xFF5E717C).toInt())
                    },
                fitTo = fit,
                showUserLocation = true,
                stopLabelsMinZoom = 14f,
                onStopClick = onStopClick,
                followUser = guiding,
                compactStops = true,
                locateButton = true,
                locateAlignment = Alignment.TopEnd,
                bottomInset = if (guiding) 230.dp else 150.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun StepEndpoint(time: String, text: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(time, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp))
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { Dot(color, 16) }
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** Línea vertical de la izquierda (punteada para andar, de color para el bus). */
@Composable
private fun Rail(color: Color, dashed: Boolean) {
    Box(Modifier.width(28.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
        if (dashed) {
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally) {
                repeat(6) { Box(Modifier.size(4.dp).background(color, RoundedCornerShape(50))) }
            }
        } else {
            Box(Modifier.width(6.dp).fillMaxHeight().background(color, RoundedCornerShape(3.dp)))
        }
    }
}

@Composable
private fun WalkStepRow(leg: WalkLeg, path: WalkPath?) {
    var expanded by remember { mutableStateOf(false) }
    val m = path?.meters ?: leg.meters
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Spacer(Modifier.width(56.dp))
        Rail(MaterialTheme.colorScheme.onSurfaceVariant, dashed = true)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.DirectionsWalk, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text(
                    "Camina ${durationText(path?.seconds ?: (leg.end - leg.start))} (${meters(m)})" +
                        if (leg.to.stopId != null) " hasta ${leg.to.name}" else "",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row {
                if (path != null && path.steps.size > 1) {
                    Text(
                        if (expanded) "Ocultar indicaciones ▲" else "Ver indicaciones ▼",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 4.dp),
                    )
                }
            }
            if (expanded && path != null) {
                path.steps.forEach { st ->
                    Text(
                        st.text + if (st.meters > 0) " · ${meters(st.meters)}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun BusStep(leg: BusLeg, liveMin: Int?, onStopClick: (String) -> Unit, catch: LiveCatch? = null) {
    val app = LeviatanApp.instance
    val line = shortLine(leg.routeId)
    val color = lineColor(line)
    var expanded by remember { mutableStateOf(false) }
    val boardNumber = leg.from.stopId?.let { app.repo.stop(it)?.number }
    val alightNumber = leg.to.stopId?.let { app.repo.stop(it)?.number }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(56.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Text(clock(leg.start), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Text(clock(leg.end), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
        }
        Rail(color, dashed = false)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                leg.from.name + (boardNumber?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { leg.from.stopId?.let(onStopClick) },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                LineBadge(line)
                Spacer(Modifier.width(8.dp))
                Text("dirección ${leg.headsign}", style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
            if (liveMin != null) LiveTag(liveMin)
            CatchWarning(catch)
            Text(
                "${leg.stopIds.size - 1} paradas · ${durationText(leg.end - leg.start)}" + if (expanded) "  ▲" else "  ▼",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 4.dp),
            )
            if (expanded) {
                leg.stopIds.zip(leg.times).drop(1).dropLast(1).forEach { (id, t) ->
                    val s = app.repo.stop(id)
                    Text(
                        "${clock(t)}  ${s?.name ?: id}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clickable { onStopClick(id) },
                    )
                }
            }
            Text(
                "Bájate en ${leg.to.name}" + (alightNumber?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { leg.to.stopId?.let(onStopClick) },
            )
        }
    }
}

/**
 * Guía del viaje en curso (la calcula el servicio en segundo plano, también con la app cerrada):
 * qué toca ahora, cuánto falta andando, el bus en directo y cuántas paradas quedan para bajarte.
 */
@Composable
private fun GuidanceBanner(active: ActiveTrip?, onStop: () -> Unit) {
    val g = active?.guidance ?: Guidance.LOCATING
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Navigation, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(g.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    if (g.detail.isNotEmpty()) Text(g.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    if (active?.nextBusLive != null && active.nextBusLine != null && g.kind in setOf(GuidanceKind.LEAVE_AT, GuidanceKind.WALK, GuidanceKind.WAIT)) {
                        Spacer(Modifier.height(4.dp))
                        LiveTag(active.nextBusLive)
                    }
                }
                androidx.compose.material3.TextButton(onClick = onStop) { Text("Terminar") }
            }
            androidx.compose.material3.LinearProgressIndicator(
                progress = { g.progress },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
