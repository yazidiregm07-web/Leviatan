package app.leviatan.ui.trip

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
import androidx.compose.material3.Text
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
    var estimatedFrom by remember { mutableStateOf<java.time.LocalDate?>(null) }

    LaunchedEffect(req) {
        val dest = req.destination ?: run { error = "Elige a dónde vas"; loading = false; return@LaunchedEffect }
        loading = true; error = null
        val needGps = req.origin.isMyLocation() || dest.isMyLocation()
        val loc = if (needGps) app.location.current() else null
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
            .onSuccess {
                results = it
                app.trip.results = it; app.trip.resultsDate = date
                app.trip.resultsOrigin = origin; app.trip.resultsDestination = destination
                if (it.isEmpty()) error = "No encuentro buses para ese viaje a esa hora. Prueba con otra hora o con otro día."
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
    val live = if (req.mode == TimeMode.NOW) rememberLive(firstStops, 30_000) else null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rutas") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } },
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
                        }) { Icon(Icons.Filled.SwapVert, "Invertir") }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JourneyCard(j: Journey, live: Map<String, List<LiveArrival>?>?, onClick: () -> Unit) {
    val first = j.buses.firstOrNull()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
        modifier = Modifier.fillMaxWidth(),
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
                val liveMin = liveFor(first, live)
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
    val journey = app.trip.results.getOrNull(index)
    val req by app.trip.request.collectAsStateWithLifecycle()
    if (journey == null) { LaunchedEffect(Unit) { onBack() }; return }

    val walkColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb().toLong() and 0xFFFFFFFFL
    var shapes by remember { mutableStateOf<List<RouteShape>>(emptyList()) }
    var walkPaths by remember { mutableStateOf<Map<WalkLeg, WalkPath>>(emptyMap()) }
    LaunchedEffect(journey) {
        suspend fun draw() = journey.legs.map { leg ->
            when (leg) {
                is WalkLeg -> RouteShape(
                    walkPaths[leg]?.points ?: listOf(doubleArrayOf(leg.from.lat, leg.from.lon), doubleArrayOf(leg.to.lat, leg.to.lon)),
                    walkColor, dashed = true,
                )
                is BusLeg -> RouteShape(app.repo.legShape(leg), app.repo.lineOfRoute(leg.routeId)?.color ?: 0xFF5E717C)
            }
        }
        shapes = draw()
        // Tramos a pie por calles reales (si el servidor responde).
        val paths = HashMap<WalkLeg, WalkPath>()
        journey.legs.filterIsInstance<WalkLeg>().forEach { w ->
            app.walking.route(w.from.lat, w.from.lon, w.to.lat, w.to.lon)?.let { paths[w] = it }
        }
        if (paths.isNotEmpty()) { walkPaths = paths; shapes = draw() }
    }
    val legStops = remember(journey) { journey.buses.flatMap { it.stopIds }.distinct().mapNotNull { app.repo.stop(it) } }
    val boardStops = remember(journey) { journey.buses.mapNotNull { b -> b.from.stopId?.let { app.repo.stop(it) } }.distinct() }
    val isToday = app.trip.resultsDate == TransitRepository.today()
    val live = if (isToday) rememberLive(boardStops, 30_000) else null
    var guiding by remember { mutableStateOf(false) }
    val origin = journey.legs.first().from
    val dest = journey.legs.last().to
    val fit = remember(journey) { journey.legs.flatMap { listOf(doubleArrayOf(it.from.lat, it.from.lon), doubleArrayOf(it.to.lat, it.to.lon)) } }
    val primary = MaterialTheme.colorScheme.primary.toArgb()
    val tertiary = MaterialTheme.colorScheme.tertiary.toArgb()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${clock(journey.depart)} → ${clock(journey.arrive)} · ${durationText(journey.duration)}") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.fillMaxWidth().weight(if (guiding) 0.55f else 0.4f)) {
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
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (guiding) GuidanceBanner(journey, walkPaths) { guiding = false }
            LazyColumn(
                Modifier.fillMaxWidth().weight(0.6f),
                contentPadding = PaddingValues(16.dp),
            ) {
                item {
                    Text(durationText(journey.duration), fontSize = 34.sp, fontWeight = FontWeight.Black)
                    Text(
                        "Sal a las ${clock(journey.depart)} y llegas a las ${clock(journey.arrive)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                        if (!guiding && isToday) Button(onClick = {
                            if (app.location.hasPermission()) guiding = true
                            else Toast.makeText(context, "Activa la ubicación para seguir el viaje", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Filled.Navigation, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Empezar")
                        }
                        OutlinedButton(onClick = {
                            val o = req.origin
                            val d = req.destination ?: return@OutlinedButton
                            app.prefs.saveTrip(SavedTrip(d.label, o, d))
                            Toast.makeText(context, "Guardado en Mis trayectos", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Outlined.BookmarkAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Guardar")
                        }
                    }
                    androidx.compose.material3.TextButton(onClick = {
                        openGoogleMaps(context, origin, dest, "transit")
                    }) { Text("Ver este viaje en Google Maps") }
                }
                item { StepEndpoint(clock(journey.depart), "Sal de ${origin.name}", MaterialTheme.colorScheme.tertiary) }
                journey.legs.forEach { leg ->
                    item {
                        when (leg) {
                            is WalkLeg -> WalkStepRow(leg, walkPaths[leg])
                            is BusLeg -> BusStep(leg, liveFor(leg, live), onStopClick)
                        }
                    }
                }
                item { StepEndpoint(clock(journey.arrive), "Llegas a ${dest.name}", MaterialTheme.colorScheme.primary) }
            }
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
    val context = LocalContext.current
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
                    Spacer(Modifier.width(16.dp))
                }
                Text(
                    "Google Maps",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { openGoogleMaps(context, leg.from, leg.to, "walking") }.padding(vertical = 4.dp),
                )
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

/** Abre Google Maps (app o web) con la ruta entre dos puntos. */
fun openGoogleMaps(context: android.content.Context, from: TripPoint, to: TripPoint, mode: String) {
    val uri = android.net.Uri.parse(
        "https://www.google.com/maps/dir/?api=1&origin=${from.lat},${from.lon}&destination=${to.lat},${to.lon}&travelmode=$mode",
    )
    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri)) }
}

@Composable
private fun BusStep(leg: BusLeg, liveMin: Int?, onStopClick: (String) -> Unit) {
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
 * Guía paso a paso con el GPS (mientras la pantalla está abierta):
 * qué toca ahora, cuánto falta andando y cuántas paradas quedan para bajarte.
 */
@Composable
private fun GuidanceBanner(journey: Journey, walkPaths: Map<WalkLeg, WalkPath>, onStop: () -> Unit) {
    val app = LeviatanApp.instance
    var text by remember { mutableStateOf("Buscando tu ubicación…") }
    var sub by remember { mutableStateOf("") }
    LaunchedEffect(journey) {
        app.location.updates().collect { loc ->
            val g = guidanceFor(journey, loc.latitude, loc.longitude, LocalTime.now(TransitRepository.ZONE).toSecondOfDay(), walkPaths)
            text = g.first; sub = g.second
        }
    }
    Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Navigation, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            androidx.compose.material3.TextButton(onClick = onStop) { Text("Parar") }
        }
    }
}

/** Qué toca hacer ahora según dónde estás. Devuelve (título, detalle). */
fun guidanceFor(j: Journey, lat: Double, lon: Double, nowSec: Int, walkPaths: Map<WalkLeg, WalkPath> = emptyMap()): Pair<String, String> {
    fun dist(p: TripPoint) = TransitRepository.distanceMeters(lat, lon, p.lat, p.lon).roundToInt()
    // ¿Vas en un bus? Si estás cerca de su recorrido después de subir.
    for (leg in j.buses.asReversed()) {
        val stops = leg.stopIds.mapNotNull { LeviatanApp.instance.repo.stop(it) }
        if (stops.size < 2) continue
        val nearest = stops.indices.minBy { TransitRepository.distanceMeters(lat, lon, stops[it].lat, stops[it].lon) }
        val d = TransitRepository.distanceMeters(lat, lon, stops[nearest].lat, stops[nearest].lon)
        if (nowSec >= leg.start - 60 && d < 250 && nearest > 0) {
            val left = stops.size - 1 - nearest
            val line = shortLine(leg.routeId)
            return when {
                left <= 0 -> "Bájate aquí: ${leg.to.name}" to "Línea $line"
                left == 1 -> "Bájate en la próxima" to "${leg.to.name} · línea $line"
                else -> "Quedan $left paradas" to "Bájate en ${leg.to.name} hacia las ${clock(leg.end)}"
            }
        }
    }
    // Si no, el siguiente paso pendiente.
    val next = j.legs.firstOrNull { it.end > nowSec - 60 } ?: j.legs.last()
    return when (next) {
        is WalkLeg -> {
            val d = dist(next.to)
            // Indicación de calle: la siguiente maniobra por delante de ti.
            val path = walkPaths[next]
            if (path != null && path.steps.size > 1 && d >= 40) {
                val idx = path.steps.indices.minBy {
                    TransitRepository.distanceMeters(lat, lon, path.steps[it].lat, path.steps[it].lon)
                }
                val atStep = TransitRepository.distanceMeters(lat, lon, path.steps[idx].lat, path.steps[idx].lon)
                val nextIdx = if (atStep < 20) idx + 1 else idx
                path.steps.getOrNull(nextIdx)?.let { st ->
                    val toStep = TransitRepository.distanceMeters(lat, lon, st.lat, st.lon).roundToInt()
                    return (if (toStep < 15) st.text else "En ${meters(toStep)}, ${st.text.replaceFirstChar { it.lowercase() }}") to
                        "Hasta ${next.to.name}: ${meters(d)}"
                }
            }
            if (next === j.legs.last()) (if (d < 40) "Has llegado" to next.to.name else "Camina hasta ${next.to.name}" to "${meters(d)} · llegas hacia las ${clock(next.end)}")
            else {
                val bus = j.legs.getOrNull(j.legs.indexOf(next) + 1) as? BusLeg
                val wait = bus?.let { ((it.start - nowSec) / 60).coerceAtLeast(0) }
                "Camina hasta ${next.to.name}" to "${meters(d)}" + (bus?.let { " · el ${shortLine(it.routeId)} sale en $wait min" } ?: "")
            }
        }
        is BusLeg -> {
            val d = dist(next.from)
            val wait = ((next.start - nowSec) / 60).coerceAtLeast(0)
            if (d < 60) "Espera el ${shortLine(next.routeId)}" to "Sale a las ${clock(next.start)} (en $wait min) · dirección ${next.headsign}"
            else "Ve a ${next.from.name}" to "${meters(d)} · el ${shortLine(next.routeId)} sale a las ${clock(next.start)}"
        }
    }
}
