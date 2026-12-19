package app.leviatan.ui.lines

import app.leviatan.i18n.tr
import app.leviatan.ui.theme.motifCorner
import app.leviatan.ui.alerts.AlertsBanner
import app.leviatan.ui.alerts.AlertsScreen
import app.leviatan.ui.alerts.alertsText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import app.leviatan.i18n.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.ui.components.appear
import app.leviatan.data.LineInfo
import app.leviatan.data.Stop
import app.leviatan.data.TransitRepository
import app.leviatan.ui.components.EmptyState
import app.leviatan.ui.components.LineBadge
import app.leviatan.ui.components.TimetableGrid
import app.leviatan.ui.components.dayLabel
import java.time.LocalDate
import java.time.LocalTime

// ------------------------------------------------------------------ Lista de líneas

@Composable
fun LinesScreen(onLineClick: (String) -> Unit) {
    val lines by LeviatanApp.instance.repo.lines.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query, lines) {
        val q = TransitRepository.normalize(query)
        if (q.isEmpty()) lines else lines.filter { li ->
            li.line.shortName.lowercase().startsWith(q) ||
                TransitRepository.normalize(li.line.longName).contains(q) ||
                li.headsigns.values.any { TransitRepository.normalize(it).contains(q) }
        }
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("Número o nombre de la línea") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, tr("Borrar")) } },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
        )
        if (filtered.isEmpty()) EmptyState("Sin resultados", "Prueba con el número de la línea o un barrio.")
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(filtered, key = { it.line.id }) { li -> LineCard(li) { onLineClick(li.line.id) } }
        }
    }
}

@Composable
private fun LineCard(li: LineInfo, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().appear().motifCorner().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            LineBadge(li.line.shortName, minWidth = 56.dp, fontSize = 20.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    prettyName(li.line.longName),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val heads = li.headsigns.toSortedMap().values.map(::prettyName).distinct()
                if (heads.isNotEmpty()) {
                    Text(
                        heads.joinToString("  ⇄  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "PRAZA AMÉRICA" -> "Praza América" (deja siglas cortas como están). */
fun prettyName(s: String): String =
    if (s.any { it.isLowerCase() }) s
    else s.lowercase().split(' ').joinToString(" ") { w ->
        if (w.length <= 2 && w.none { it.isDigit() } && w in setOf("de", "da", "do", "a", "e", "y", "o")) w
        else w.replaceFirstChar { it.uppercase() }
    }.replaceFirstChar { it.uppercase() }

// ------------------------------------------------------------------ Detalle de línea

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineScreen(routeId: String, dark: Boolean, onBack: () -> Unit, onStopClick: (String) -> Unit, onOpenAlerts: (String) -> Unit = {}) {
    val repo = LeviatanApp.instance.repo
    val info = remember(routeId) { repo.lineById(routeId) }
    if (info == null) {
        EmptyState("Línea no encontrada"); return
    }
    val directions = remember(info) { info.headsigns.keys.sorted().ifEmpty { listOf(0) } }
    var dir by rememberSaveable { mutableIntStateOf(directions.first()) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var stops by remember { mutableStateOf<List<Stop>?>(null) }
    LaunchedEffect(routeId, dir) { stops = null; stops = repo.lineStops(routeId, dir) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LineBadge(info.line.shortName, minWidth = 48.dp, fontSize = 18.sp)
                        Spacer(Modifier.width(12.dp))
                        Text(prettyName(info.line.longName), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Volver")) } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Sentido
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Hacia", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        prettyName(info.headsigns[dir] ?: "—"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (directions.size > 1) {
                    IconButton(onClick = { dir = directions[(directions.indexOf(dir) + 1) % directions.size] }) {
                        Icon(Icons.Filled.SwapVert, tr("Cambiar sentido"), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            val lineAlerts by LeviatanApp.instance.alerts.state.collectAsStateWithLifecycle()
            val nAlerts = remember(lineAlerts, info) { lineAlerts.transport.count { it.affectsLine(info.line.shortName) } }
            AlertsBanner(
                nAlerts, alertsText(nAlerts, " afectan a esta línea"),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            ) { onOpenAlerts(info.line.shortName) }
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Paradas") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Mapa") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Horario") })
            }
            val list = stops
            when {
                list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                list.isEmpty() -> EmptyState("Sin paradas para este sentido")
                tab == 0 -> LineStopsList(list, Color(info.line.color), onStopClick)
                tab == 1 -> LineMap(info, dir, list, dark, onStopClick)
                else -> LineTimetable(info, dir, list)
            }
        }
    }
}

@Composable
private fun LineStopsList(stops: List<Stop>, color: Color, onStopClick: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
        itemsIndexed(stops, key = { i, s -> "$i-${s.id}" }) { i, stop ->
            Row(
                Modifier.fillMaxWidth().height(56.dp).clickable { onStopClick(stop.id) }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Diagrama de la línea
                Box(Modifier.width(24.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.width(4.dp).weight(1f).background(if (i == 0) Color.Transparent else color))
                        Box(Modifier.width(4.dp).weight(1f).background(if (i == stops.lastIndex) Color.Transparent else color))
                    }
                    val end = i == 0 || i == stops.lastIndex
                    Box(
                        Modifier.size(if (end) 16.dp else 12.dp).clip(CircleShape).background(color)
                            .padding(3.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    stop.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (i == 0 || i == stops.lastIndex) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("${stop.number}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LineTimetable(info: LineInfo, dir: Int, stops: List<Stop>) {
    val repo = LeviatanApp.instance.repo
    val today = remember { TransitRepository.today() }
    var dates by remember { mutableStateOf(listOf(today)) }
    LaunchedEffect(Unit) { dates = repo.serviceDates().filter { !it.isBefore(today) }.ifEmpty { listOf(today) } }
    var date by remember { mutableStateOf(today) }
    var stopIndex by remember(stops) { mutableIntStateOf(0) }
    LaunchedEffect(stops, dir) {
        val busiest = repo.busiestStop(info.line.id, dir)
        stops.indexOfFirst { it.id == busiest }.takeIf { it >= 0 }?.let { stopIndex = it }
    }
    val stop = stops.getOrNull(stopIndex) ?: stops.first()
    var times by remember { mutableStateOf<List<Int>?>(null) }
    LaunchedEffect(stop.id, date, dir) { times = null; times = repo.lineTimes(info.line.id, dir, stop.id, date) }
    var expanded by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Box {
                OutlinedTextField(
                    value = "${stop.number} · ${stop.name}",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Parada") },
                    trailingIcon = {
                        IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.ArrowDropDown, tr("Elegir parada")) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                // Capa transparente para abrir el menú tocando en cualquier parte del campo.
                Box(Modifier.matchParentSize().clickable { expanded = true })
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    stops.forEachIndexed { i, s ->
                        DropdownMenuItem(
                            text = { Text("${s.number} · ${s.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            onClick = { stopIndex = i; expanded = false },
                        )
                    }
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dates.forEach { d ->
                    FilterChip(selected = d == date, onClick = { date = d }, label = { Text(dayLabel(d, today)) })
                }
            }
        }
        item {
            val t = times
            if (t == null) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(
                            "${t.size} salidas",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                        val nowSec = if (date == today) LocalTime.now(TransitRepository.ZONE).toSecondOfDay() else null
                        TimetableGrid(t, nowSec)
                    }
                }
            }
        }
    }
}

/** Recorrido de la línea con sus paradas y los buses (posición estimada: directo cada 15 s y movimiento previsto entre medias). */
@Composable
private fun LineMap(info: LineInfo, dir: Int, stops: List<Stop>, dark: Boolean, onStopClick: (String) -> Unit) {
    val repo = LeviatanApp.instance.repo
    var shape by remember(dir) { mutableStateOf<app.leviatan.data.RouteShape?>(null) }
    var buses by remember(dir) { mutableStateOf<List<app.leviatan.data.BusPosition>>(emptyList()) }
    var loading by remember(dir) { mutableStateOf(true) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(info.line.id, dir) {
        shape = repo.lineShape(info.line.id, dir)
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                buses = repo.lineBuses(info.line.id, dir, stops)
                loading = false
                kotlinx.coroutines.delay(15_000)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        app.leviatan.ui.map.TransitMap(
                locateButton = true,
            dark = dark,
            stops = stops,
            routes = listOfNotNull(shape),
            buses = app.leviatan.ui.components.movingBuses(buses),
            fitTo = shape?.points ?: stops.map { doubleArrayOf(it.lat, it.lon) },
            showUserLocation = true,
            stopLabelsMinZoom = 14.5f,
            onStopClick = onStopClick,
            modifier = Modifier.fillMaxSize(),
        )
        androidx.compose.material3.Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
            shadowElevation = 4.dp,
            modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
        ) {
            Text(
                when {
                    loading -> "Buscando buses…"
                    buses.isEmpty() -> "Ningún bus de esta línea en camino"
                    buses.size == 1 -> "1 bus en ruta · posición estimada"
                    else -> "${buses.size} buses en ruta · posición estimada"
                },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
