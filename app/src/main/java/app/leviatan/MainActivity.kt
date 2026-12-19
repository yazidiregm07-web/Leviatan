package app.leviatan

import app.leviatan.ui.settings.PatchNotesScreen
import app.leviatan.ui.settings.StatsScreen
import app.leviatan.i18n.tr
import android.content.Intent
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import app.leviatan.ui.splash.LeviatanSplash
import app.leviatan.ui.splash.SplashState
import app.leviatan.data.TimeMode
import app.leviatan.data.myLocationPlace
import app.leviatan.trip.TripService
import app.leviatan.trip.TripTracker
import app.leviatan.ui.widgets.WidgetsScreen
import app.leviatan.widget.Widgets

import app.leviatan.ui.alerts.AlertsBanner
import app.leviatan.ui.alerts.AlertsScreen
import app.leviatan.ui.alerts.alertsText
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import app.leviatan.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import app.leviatan.ui.theme.screen
import app.leviatan.ui.theme.MotifIcon
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.leviatan.ui.home.HomeScreen
import app.leviatan.ui.home.PlaceScreen
import app.leviatan.ui.trip.RouteDetailScreen
import app.leviatan.ui.trip.RoutesScreen
import app.leviatan.ui.lines.LineScreen
import app.leviatan.ui.lines.LinesScreen
import app.leviatan.ui.lists.StopsScreen
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.IconButton
import app.leviatan.ui.map.MapScreen
import app.leviatan.ui.settings.SettingsScreen
import app.leviatan.ui.stop.StopScreen
import app.leviatan.ui.stop.StopMapScreen
import app.leviatan.ui.stop.ArrivalScreen
import app.leviatan.ui.theme.LeviatanTheme
import app.leviatan.ui.theme.isDark

/** Lo que hay que abrir al llegar desde la notificación, un widget o un acceso directo. */
internal val pendingOpen = kotlinx.coroutines.flow.MutableStateFlow<Intent?>(null)

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingOpen.value = intent
    }

    override fun onStop() {
        super.onStop()
        // Al salir de la app, los widgets se ponen al día con lo último.
        Widgets.updateAll(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) pendingOpen.value = intent
        TripService.ensureChannels(this)
        val app = application as LeviatanApp
        setContent {
            val mode by app.prefs.theme.collectAsStateWithLifecycle()
            val palette by app.prefs.palette.collectAsStateWithLifecycle()
            val dark = isDark(palette, mode)
            enableEdgeToEdge(
                statusBarStyle = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0),
                navigationBarStyle = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0),
            )
            val lang by app.prefs.language.collectAsStateWithLifecycle()
            val large by app.prefs.largeText.collectAsStateWithLifecycle()
            val baseDensity = androidx.compose.ui.platform.LocalDensity.current
            LeviatanTheme(palette = palette, dark = dark) {
              // Texto grande: se suma al tamaño de letra del móvil. Cambiar de idioma repinta todo.
              androidx.compose.runtime.CompositionLocalProvider(
                  androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                      baseDensity.density, baseDensity.fontScale * if (large) 1.2f else 1f,
                  ),
              ) {
              androidx.compose.runtime.key(lang) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // Animación de arranque: cada vez que la app se abre desde cero (no al volver del segundo plano).
                    var showSplash by remember { mutableStateOf(!SplashState.shown) }
                    Box(Modifier.fillMaxSize()) {
                        LeviatanRoot(dark)
                        if (showSplash) LeviatanSplash { SplashState.shown = true; showSplash = false }
                    }
                }
              }
              }
            }
        }
    }
}

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Ir a", Icons.AutoMirrored.Filled.DirectionsWalk),
    MAP("map", "Mapa", Icons.Filled.Map),
    STOPS("stops", "Paradas", Icons.Filled.Search),
    LINES("lines", "Líneas", Icons.Filled.DirectionsBus),
    WIDGETS("widgets", "Widgets", Icons.Filled.Widgets),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeviatanRoot(dark: Boolean) {
    val app = LeviatanApp.instance
    val status by app.repo.status.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination
    val currentTab = Tab.entries.firstOrNull { t -> current?.hierarchy?.any { it.route == t.route } == true }

    if (!status.loaded) {
        FirstRun(updating = status.updating, error = status.error, onRetry = { app.repo.refresh(force = true) })
        return
    }

    val openStop: (String) -> Unit = { id -> nav.navigate("stop/$id") }
    // Notificación del viaje, widgets y accesos directos.
    val toOpen by pendingOpen.collectAsStateWithLifecycle()
    LaunchedEffect(toOpen) {
        val i = toOpen ?: return@LaunchedEffect
        pendingOpen.value = null
        handleOpen(i, nav)
    }
    // Avisos de Vitrasa y cortes de tráfico: se refrescan al abrir la app (como mucho cada 20 min).
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) { app.alerts.refresh() }
    }
    val openLine: (String) -> Unit = { id -> nav.navigate("line/$id") }

    Scaffold(
        topBar = {
            if (currentTab != null && currentTab != Tab.MAP) {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(R.drawable.logo), null, Modifier.size(34.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                if (currentTab == Tab.HOME) "Leviatan" else currentTab.label,
                                fontWeight = FontWeight.Black,
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            Spacer(Modifier.width(8.dp))
                            MotifIcon(20.dp, index = currentTab.ordinal)
                        }
                    },
                    actions = {
                        IconButton(onClick = { nav.navigate("settings") }) { Icon(Icons.Outlined.Settings, tr("Ajustes")) }
                    },
                )
            }
        },
        bottomBar = {
            if (currentTab != null) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = tab == currentTab,
                            onClick = { nav.switchTab(tab.route) },
                            icon = { Icon(tab.icon, null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            AnimatedVisibility(status.updating) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            // Sin conexión: la app sigue con los horarios guardados en el móvil.
            val online by app.online.collectAsStateWithLifecycle()
            AnimatedVisibility(!online) {
                Text(
                    "Sin conexión: horarios guardados en el móvil",
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 16.dp, vertical = 6.dp),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            NavHost(
                nav, startDestination = Tab.HOME.route, modifier = Modifier.weight(1f),
                // Transiciones cortas y limpias: deslizar un poco + fundido.
                enterTransition = {
                    if (isTabSwitch()) fadeIn(tween(220, delayMillis = 60))
                    else slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 6 } + fadeIn(tween(220))
                },
                exitTransition = {
                    if (isTabSwitch()) fadeOut(tween(120))
                    else slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 10 } + fadeOut(tween(200))
                },
                popEnterTransition = {
                    slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 10 } + fadeIn(tween(220))
                },
                popExitTransition = {
                    slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 6 } + fadeOut(tween(180))
                },
            ) {
                screen(Tab.HOME.route) { HomeScreen(openStop, onOpenStops = { nav.switchTab(Tab.STOPS.route) }, onOpenPlace = { nav.navigate("place/$it") }, onSearch = { nav.navigate("routes") }, onOpenAlerts = { nav.navigate("alerts?line=") }, onOpenTrip = { nav.navigate("route/-1") }) }
                screen(Tab.MAP.route) { MapScreen(dark = dark, onStopClick = openStop, onLineClick = openLine) }
                screen(Tab.STOPS.route) { StopsScreen(openStop) }
                screen(Tab.LINES.route) { LinesScreen(openLine) }
                screen(Tab.WIDGETS.route) { WidgetsScreen() }
                screen("routes") { RoutesScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate("route/$it") }) }
                screen("route/{i}") { entry ->
                    RouteDetailScreen(entry.arguments?.getString("i")?.toIntOrNull() ?: 0, dark = dark, onBack = { nav.popBackStack() }, onStopClick = openStop)
                }
                screen("arrival/{id}/{line}/{head}") { entry ->
                    val args = entry.arguments
                    ArrivalScreen(
                        args?.getString("id").orEmpty(), args?.getString("line").orEmpty(), args?.getString("head").orEmpty(),
                        dark = dark, onBack = { nav.popBackStack() }, onStopClick = openStop,
                    )
                }
                screen("alerts?line={line}") { entry ->
                    AlertsScreen(entry.arguments?.getString("line"), dark = dark, onBack = { nav.popBackStack() }, onLineClick = openLine)
                }
                screen("settings") { SettingsScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(it) }) }
                screen("patchnotes") { PatchNotesScreen(onBack = { nav.popBackStack() }) }
                screen("stats") { StatsScreen(onBack = { nav.popBackStack() }, onStopClick = openStop) }
                screen("stop/{id}") { entry ->
                    val id = entry.arguments?.getString("id").orEmpty()
                    StopScreen(
                        id, onBack = { nav.popBackStack() }, onOpenMap = { nav.navigate("stopmap/$id") },
                        onOpenArrival = { a -> nav.navigate("arrival/$id/${android.net.Uri.encode(a.line)}/${android.net.Uri.encode(a.headsign)}") },
                        onOpenAlerts = { nav.navigate("alerts?line=") },
                    )
                }
                screen("place/{which}") { entry ->
                    PlaceScreen(entry.arguments?.getString("which").orEmpty(), dark = dark, onBack = { nav.popBackStack() }, onStopClick = openStop)
                }
                screen("stopmap/{id}") { entry ->
                    StopMapScreen(entry.arguments?.getString("id").orEmpty(), dark = dark, onBack = { nav.popBackStack() })
                }
                screen("line/{id}") { entry ->
                    LineScreen(
                        entry.arguments?.getString("id").orEmpty(), dark = dark, onBack = { nav.popBackStack() }, onStopClick = openStop,
                        onOpenAlerts = { l -> nav.navigate("alerts?line=${android.net.Uri.encode(l)}") },
                    )
                }
            }
        }
    }
}

private suspend fun handleOpen(i: Intent, nav: NavHostController) {
    val app = LeviatanApp.instance
    when {
        i.getBooleanExtra(TripService.EXTRA_OPEN_TRIP, false) -> {
            if (TripTracker.active.value != null) nav.navigate("route/-1")
        }
        i.getStringExtra(Widgets.EXTRA_OPEN_STOP) != null ->
            nav.navigate("stop/${i.getStringExtra(Widgets.EXTRA_OPEN_STOP)}")
        i.getStringExtra(Widgets.EXTRA_OPEN_ROUTE) != null -> {
            val t = app.prefs.trips.value.firstOrNull { it.name == i.getStringExtra(Widgets.EXTRA_OPEN_ROUTE) }
            if (t != null) {
                app.trip.update { it.copy(origin = t.origin, destination = t.destination, mode = TimeMode.NOW) }
                nav.navigate("routes")
            }
        }
        i.data?.scheme == "leviatan" -> when (i.data?.host) {
            "casa", "trabajo" -> {
                val place = if (i.data?.host == "casa") app.prefs.home.value else app.prefs.work.value
                if (place == null) nav.navigate("place/${if (i.data?.host == "casa") "home" else "work"}")
                else {
                    app.trip.update { it.copy(origin = myLocationPlace(), destination = place, mode = TimeMode.NOW) }
                    app.trip.autoOpenFirst = true
                    nav.navigate("routes")
                }
            }
            "cercana" -> {
                val loc = app.location.current(6000)
                val near = loc?.let { app.repo.nearby(it.latitude, it.longitude, 1).firstOrNull()?.first }
                if (near != null) nav.navigate("stop/${near.id}") else nav.switchTab("stops")
            }
        }
    }
}

private val TAB_ROUTES = setOf("home", "map", "stops", "lines", "widgets")

private fun androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.isTabSwitch(): Boolean =
    initialState.destination.route in TAB_ROUTES && targetState.destination.route in TAB_ROUTES

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun FirstRun(updating: Boolean, error: String?, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(R.drawable.logo),
                contentDescription = null,
                modifier = Modifier.size(120.dp),
            )
            Spacer(Modifier.size(16.dp))
            Text("Leviatan", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(24.dp))
            if (error != null && !updating) {
                Text(
                    "No pude descargar los horarios de Vitrasa.\n$error",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(16.dp))
                Button(onClick = onRetry) { Text("Reintentar") }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Descargando paradas y horarios…")
                }
                Spacer(Modifier.size(8.dp))
                Text(
                    "Son unos 20 MB. Después se renuevan solos, con wifi siempre que se pueda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
