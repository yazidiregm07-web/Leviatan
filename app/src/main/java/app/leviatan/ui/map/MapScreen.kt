package app.leviatan.ui.map

import android.annotation.SuppressLint
import android.graphics.PointF
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.leviatan.ui.theme.LiveGreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.R
import app.leviatan.ui.components.formatDistance
import app.leviatan.ui.lists.NextBuses
import app.leviatan.ui.lists.rememberLive
import app.leviatan.ui.lists.rememberNearby
import app.leviatan.data.Stop
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty"
private const val STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"
private const val SOURCE = "stops"
private const val LAYER = "stops-circles"
private const val LAYER_LABELS = "stops-labels"

/** Centro de Vigo. */
private val VIGO = LatLng(42.2328, -8.7226)

@Composable
fun MapScreen(dark: Boolean, onStopClick: (String) -> Unit) {
    val context = LocalContext.current
    val app = LeviatanApp.instance
    val stops by app.repo.stops.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val currentOnClick by rememberUpdatedState(onStopClick)

    val primary = MaterialTheme.colorScheme.primary.toArgb()
    val surface = MaterialTheme.colorScheme.surface.toArgb()
    val onSurface = MaterialTheme.colorScheme.onSurface.toArgb()

    val mapView = remember { MapView(context).apply { onCreate(null) } }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var hasLocation by remember { mutableStateOf(app.location.hasPermission()) }
    var clickListenerAdded by remember { mutableStateOf(false) }

    // Ciclo de vida del MapView.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Mapa y estilo (se recarga al cambiar de tema).
    LaunchedEffect(dark) {
        style = null
        mapView.getMapAsync { m ->
            map = m
            m.uiSettings.isCompassEnabled = true
            m.uiSettings.isRotateGesturesEnabled = false
            if (m.cameraPosition.target == null || m.cameraPosition.zoom < 3) {
                m.cameraPosition = CameraPosition.Builder().target(VIGO).zoom(13.5).build()
            }
            loadStyle(m, if (dark) STYLE_DARK else STYLE_LIGHT, fallback = STYLE_LIGHT) { s ->
                addStopLayers(s, primary, surface, onSurface)
                style = s
            }
            if (clickListenerAdded) return@getMapAsync
            clickListenerAdded = true
            m.addOnMapClickListener { latLng ->
                val pt: PointF = m.projection.toScreenLocation(latLng)
                val hit = m.queryRenderedFeatures(pt, LAYER).firstOrNull()
                    ?: m.queryRenderedFeatures(
                        android.graphics.RectF(pt.x - 24, pt.y - 24, pt.x + 24, pt.y + 24), LAYER,
                    ).firstOrNull()
                val id = hit?.getStringProperty("id")
                if (id != null) {
                    currentOnClick(id); true
                } else false
            }
        }
    }

    // Paradas en el mapa.
    LaunchedEffect(style, stops) {
        val s = style ?: return@LaunchedEffect
        (s.getSource(SOURCE) as? GeoJsonSource)?.setGeoJson(stopsCollection(stops))
    }

    // Punto azul de ubicación.
    LaunchedEffect(style, hasLocation) {
        val s = style ?: return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        if (hasLocation) enableLocation(m, s, context)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        hasLocation = result.values.any { it }
        if (hasLocation) scope.launch { centerOnUser(map) }
    }

    val nearby = rememberNearby(1)
    val closest = nearby.stops?.firstOrNull()
    val live = rememberLive(listOfNotNull(closest?.first))
    val closestLive = closest?.let { live[it.first.id] }
    val liveOk = closest == null || closestLive != null || !live.containsKey(closest.first.id)

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        // Marca y estado del directo
        Row(
            Modifier.fillMaxWidth().padding(12.dp).align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pill {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(R.drawable.logo), null,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Leviatan", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.weight(1f))
            Pill {
                Box(Modifier.size(9.dp).clip(CircleShape).background(if (liveOk) LiveGreen else Color.Gray))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (liveOk) "En directo" else "Sin conexión",
                    color = if (liveOk) LiveGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.End) {
            SmallFloatingActionButton(
                onClick = {
                    if (app.location.hasPermission()) {
                        hasLocation = true
                        scope.launch { centerOnUser(map) }
                    } else {
                        permissionLauncher.launch(
                            arrayOf(
                                android.Manifest.permission.ACCESS_FINE_LOCATION,
                                android.Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = "Mi ubicación", tint = MaterialTheme.colorScheme.primary)
            }
            if (closest != null) {
                Spacer(Modifier.height(10.dp))
                val (stop, dist) = closest
                Surface(
                    onClick = { currentOnClick(stop.id) },
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Filled.DirectionsBus, null, tint = MaterialTheme.colorScheme.onPrimary) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Lo más cercano", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(stop.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(formatDistance(dist), fontWeight = FontWeight.Bold)
                                Text("${(dist / 80).coerceAtLeast(1)} min a pie", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        NextBuses(closestLive, live.containsKey(stop.id))
                    }
                }
            }
        }
    }
}

@Composable
private fun Pill(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 4.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

private fun loadStyle(map: MapLibreMap, url: String, fallback: String, onLoaded: (Style) -> Unit) {
    var done = false
    map.setStyle(Style.Builder().fromUri(url)) { s ->
        done = true
        onLoaded(s)
    }
    if (url != fallback) {
        // Si el estilo oscuro no carga, usamos el claro.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (!done && map.style?.isFullyLoaded != true) {
                map.setStyle(Style.Builder().fromUri(fallback)) { s -> onLoaded(s) }
            }
        }, 8000)
    }
}

private fun stopsCollection(stops: List<Stop>): FeatureCollection =
    FeatureCollection.fromFeatures(
        stops.map { s ->
            Feature.fromGeometry(Point.fromLngLat(s.lon, s.lat)).apply {
                addStringProperty("id", s.id)
                addStringProperty("label", "${s.number}")
            }
        },
    )

private fun addStopLayers(style: Style, primary: Int, surface: Int, onSurface: Int) {
    if (style.getSource(SOURCE) == null) {
        style.addSource(GeoJsonSource(SOURCE, FeatureCollection.fromFeatures(emptyList())))
    }
    if (style.getLayer(LAYER) == null) {
        style.addLayer(
            CircleLayer(LAYER, SOURCE).withProperties(
                PropertyFactory.circleColor(primary),
                PropertyFactory.circleStrokeColor(surface),
                PropertyFactory.circleStrokeWidth(2f),
                PropertyFactory.circleRadius(
                    Expression.interpolate(
                        Expression.linear(), Expression.zoom(),
                        Expression.stop(11, 2.5f),
                        Expression.stop(14, 5f),
                        Expression.stop(17, 9f),
                    ),
                ),
            ),
        )
    }
    if (style.getLayer(LAYER_LABELS) == null) {
        style.addLayer(
            SymbolLayer(LAYER_LABELS, SOURCE).withProperties(
                PropertyFactory.textField(Expression.get("label")),
                PropertyFactory.textSize(11f),
                PropertyFactory.textOffset(arrayOf(0f, 1.3f)),
                PropertyFactory.textColor(onSurface),
                PropertyFactory.textHaloColor(surface),
                PropertyFactory.textHaloWidth(1.5f),
                PropertyFactory.textAllowOverlap(false),
            ).apply { minZoom = 15.5f },
        )
    }
}

@SuppressLint("MissingPermission")
private fun enableLocation(map: MapLibreMap, style: Style, context: android.content.Context) {
    runCatching {
        val lc = map.locationComponent
        if (!lc.isLocationComponentActivated) {
            lc.activateLocationComponent(
                LocationComponentActivationOptions.builder(context, style)
                    .useDefaultLocationEngine(true)
                    .build(),
            )
        }
        lc.isLocationComponentEnabled = true
        lc.cameraMode = CameraMode.NONE
        lc.renderMode = RenderMode.COMPASS
    }
}

private suspend fun centerOnUser(map: MapLibreMap?) {
    val m = map ?: return
    val loc = LeviatanApp.instance.location.current() ?: return
    m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(loc.latitude, loc.longitude), 16.0), 600)
}
