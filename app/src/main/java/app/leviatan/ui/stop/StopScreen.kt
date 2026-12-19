package app.leviatan.ui.stop

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.leviatan.i18n.tr
import app.leviatan.ui.alerts.AlertsBanner
import app.leviatan.ui.alerts.AlertsScreen
import app.leviatan.ui.alerts.alertsText
import androidx.compose.foundation.clickable

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import app.leviatan.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.leviatan.LeviatanApp
import androidx.compose.animation.togetherWith
import app.leviatan.data.TransitRepository
import app.leviatan.ui.components.TimetableGrid
import app.leviatan.ui.components.dayLabel
import app.leviatan.ui.lines.prettyName
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import app.leviatan.data.LiveArrival
import app.leviatan.data.ScheduledDeparture
import app.leviatan.ui.components.LineBadge
import app.leviatan.ui.components.formatDistance
import app.leviatan.ui.components.lineColor
import app.leviatan.ui.theme.LiveGreen
import app.leviatan.ui.theme.readableOn
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** El Concello recalcula las estimaciones más o menos cada 30–60 s: se consulta cada 10 s para pillarlas al momento. */
private const val REFRESH_MS = 10_000L

private fun lineRank(short: String): String {
    val first = if (short.startsWith("C")) 0 else if (short.firstOrNull()?.isDigit() == true) 1 else 2
    val num = short.takeWhile(Char::isDigit).toIntOrNull() ?: 0
    return "%d%04d%s".format(first, num, short)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopScreen(stopId: String, onBack: () -> Unit, onOpenMap: () -> Unit, onOpenArrival: (LiveArrival) -> Unit = {}, onOpenAlerts: () -> Unit = {}) {
    val vm: StopViewModel = viewModel(key = stopId) { StopViewModel(stopId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val favorites by LeviatanApp.instance.prefs.favorites.collectAsStateWithLifecycle()
    val isFav = stopId in favorites
    val style by LeviatanApp.instance.prefs.stopStyle.collectAsStateWithLifecycle()

    // Refresco automático mientras la pantalla está visible.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(stopId) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                vm.refresh()
                delay(REFRESH_MS)
            }
        }
    }
    // Reloj para la cuenta atrás.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis(); delay(1000)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            state.stop?.name ?: "Parada",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        state.stop?.let {
                            // Vitrasa marca sus paradas como accesibles en silla de ruedas (wheelchair_boarding=1 en el GTFS).
                            Text("Parada ${it.number} · ♿ accesible", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Volver")) }
                },
                actions = {
                    IconButton(onClick = onOpenMap) { Icon(Icons.Filled.Map, tr("Ver buses en el mapa")) }
                    IconButton(onClick = { vm.refresh() }) { Icon(Icons.Filled.Refresh, tr("Actualizar")) }
                    IconButton(onClick = { LeviatanApp.instance.prefs.toggleFavorite(stopId) }) {
                        Icon(
                            if (isFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            if (isFav) "Quitar de favoritas" else "Añadir a favoritas",
                            tint = if (isFav) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (state.stop == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Parada no encontrada")
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.loading && state.live.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }

            if (state.liveError != null) {
                item { OfflineBanner(state.liveError!!) }
            }
            state.stop?.let { st ->
                val stopAlerts = LeviatanApp.instance.alerts.forStop(st, LeviatanApp.instance.repo.linesAt(st.id))
                if (stopAlerts.isNotEmpty()) item {
                    AlertsBanner(stopAlerts.size, alertsText(stopAlerts.size, " en las líneas de esta parada"), onClick = onOpenAlerts)
                }
            }

            val minimal = style == app.leviatan.data.StopStyle.MINIMALISTA
            val first = state.live.firstOrNull()
            if (first != null && state.liveAt != null && !minimal) {
                item { Box(Modifier.clickable { onOpenArrival(first) }) { HeroArrival(first, state.liveAt!!, now) } }
            } else if (!state.loading && state.liveError == null) {
                item {
                    Text(
                        "Ahora mismo no hay buses en camino según el directo.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }

            val rest = if (minimal) state.live else state.live.drop(1)
            if (rest.isNotEmpty()) {
                item { SectionTitle(if (minimal) "En camino · en directo" else "Después") }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        rest.forEachIndexed { i, a ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 72.dp))
                            Box(Modifier.clickable { onOpenArrival(a) }) { ArrivalRow(a, state.liveAt ?: now, now) }
                        }
                    }
                }
            }

            if (state.live.any { it.meters >= 0 }) {
                item {
                    androidx.compose.material3.FilledTonalButton(onClick = onOpenMap, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Map, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Ver los buses acercándose en el mapa")
                    }
                }
            }

            state.liveAt?.let { at ->
                item {
                    val secs = ((now - at) / 1000).coerceAtLeast(0)
                    val ago = if (secs < 90) "${secs} s" else "${secs / 60} min"
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (state.liveError == null) LiveGreen else Color.Gray))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (state.liveError == null) "En directo · actualizado hace $ago" else "Último directo recibido hace $ago",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (state.scheduled.isNotEmpty()) {
                item { SectionTitle("Próximas salidas · programado") }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        state.scheduled.take(15).forEachIndexed { i, d ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 72.dp))
                            ScheduledRow(d)
                        }
                    }
                }
            }

            // Horario completo del día, agrupado por línea y destino.
            item { SectionTitle("Horario completo") }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val today = TransitRepository.today()
                    state.dates.forEach { d ->
                        FilterChip(selected = d == state.day, onClick = { vm.selectDay(d) }, label = { Text(dayLabel(d, today)) })
                    }
                }
            }
            val day = state.dayDepartures
            if (day == null) {
                item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            } else if (day.isEmpty()) {
                item { Text("No hay salidas este día.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                val groups = day.groupBy { it.line to it.headsign }.entries
                    .sortedWith(compareBy({ lineRank(it.key.first) }, { it.key.second }))
                val nowSec = if (state.day == TransitRepository.today()) LocalTime.now(TransitRepository.ZONE).toSecondOfDay() else null
                items(groups.toList(), key = { "${it.key.first}|${it.key.second}" }) { (key, deps) ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LineBadge(key.first, minWidth = 44.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "→ ${prettyName(key.second)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text("${deps.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(8.dp))
                            TimetableGrid(deps.map { it.secondsOfDay }.distinct().sorted(), nowSec)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun OfflineBanner(message: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CloudOff, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        Spacer(Modifier.width(10.dp))
        Text(
            "$message. Te enseño el horario programado.",
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** Segundos estimados hasta que llega el bus, contando desde que llegó el dato. */
private fun secondsLeft(a: LiveArrival, fetchedAt: Long, now: Long): Long {
    // El directo da minutos enteros: usamos la mitad del minuto como estimación.
    val etaMs = fetchedAt + a.minutes * 60_000L + if (a.minutes > 0) 30_000L else 0L
    return ((etaMs - now) / 1000).coerceAtLeast(0)
}

/** Bus principal: cuenta atrás gigante y barra de aproximación. */
@Composable
private fun HeroArrival(a: LiveArrival, fetchedAt: Long, now: Long) {
    val color = lineColor(a.line)
    val left = secondsLeft(a, fetchedAt, now)
    // TalkBack lee la tarjeta entera de una vez: línea, destino y cuándo llega.
    val spoken = listOf(
        tr("Línea ${a.line}"), a.headsign,
        if (a.minutes <= 0 || left == 0L) tr("Llegando") else tr("Llega en ${(left + 59) / 60} min"),
    ).joinToString(", ")
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = spoken },
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LineBadge(a.line, minWidth = 56.dp, fontSize = 22.sp)
                Spacer(Modifier.width(12.dp))
                Text(
                    a.headsign,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            LiveTag()
            Row(verticalAlignment = Alignment.Bottom) {
                // El número cambia deslizando hacia arriba (como un marcador).
                androidx.compose.animation.AnimatedContent(
                    targetState = when {
                        a.minutes == 0 || left == 0L -> "Llegando"
                        left < 60 -> "$left"
                        else -> "${left / 60}"
                    },
                    transitionSpec = {
                        (androidx.compose.animation.slideInVertically { it / 2 } + androidx.compose.animation.fadeIn()) togetherWith
                            (androidx.compose.animation.slideOutVertically { -it / 2 } + androidx.compose.animation.fadeOut())
                    },
                    label = "minutos",
                ) { txt ->
                    Text(
                        txt,
                        fontSize = if (txt == "Llegando") 56.sp else 84.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        lineHeight = 84.sp,
                    )
                }
                if (a.minutes > 0 && left > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (left < 60) "s" else "min %02d s".format(left % 60),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                }
            }
            if (a.meters >= 0) {
                Text(
                    "a ${formatDistance(a.meters)}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
                Spacer(Modifier.height(16.dp))
                ApproachBar(a.meters, color)
            }
        }
    }
}

/** Barra con el bus acercándose a la parada (escala de 3 km). */
@Composable
fun ApproachBar(meters: Int, color: Color, maxMeters: Int = 3000) {
    val fraction = 1f - (meters.coerceIn(0, maxMeters).toFloat() / maxMeters)
    BoxWithConstraints(Modifier.fillMaxWidth().height(36.dp)) {
        val iconSize = 30.dp
        val track = maxWidth - iconSize
        // Pista
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = iconSize / 2)
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)),
        )
        // Recorrido hecho
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = iconSize / 2)
                .width(track * fraction)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
        // Parada
        Icon(
            Icons.Filled.Place,
            null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.align(Alignment.CenterEnd).size(iconSize),
        )
        // Bus
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset(x = track * fraction)
                .size(iconSize)
                .clip(CircleShape)
                .background(color),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.DirectionsBus, null, tint = readableOn(color), modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ArrivalRow(a: LiveArrival, fetchedAt: Long, now: Long) {
    val spoken = listOf(tr("Línea ${a.line}"), a.headsign, if (a.minutes <= 0) tr("Llegando") else tr("Llega en ${a.minutes} min")).joinToString(", ")
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineBadge(a.line, minWidth = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(a.headsign, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (a.meters >= 0) {
                Text(formatDistance(a.meters), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val left = secondsLeft(a, fetchedAt, now)
        Text(
            if (a.minutes == 0) "Llegando" else "${(left + 59) / 60} min",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = if (a.minutes <= 3) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private val HHMM = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun ScheduledRow(d: ScheduledDeparture) {
    val nowSec = LocalTime.now(app.leviatan.data.TransitRepository.ZONE).toSecondOfDay()
    val inMin = (d.secondsOfDay - nowSec) / 60
    val clock = LocalTime.ofSecondOfDay(((d.secondsOfDay % 86400) + 86400).toLong() % 86400).format(HHMM)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineBadge(d.line, minWidth = 44.dp)
        Spacer(Modifier.width(12.dp))
        Text(d.headsign, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Column(horizontalAlignment = Alignment.End) {
            Text(clock, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                if (inMin <= 0) "ahora" else "en $inMin min",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LiveTag() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(LiveGreen))
        Spacer(Modifier.width(6.dp))
        Text(
            "EN DIRECTO",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
        )
    }
}
