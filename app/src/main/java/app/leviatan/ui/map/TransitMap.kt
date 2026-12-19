package app.leviatan.ui.map

import app.leviatan.i18n.tr
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.util.DisplayMetrics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material.icons.filled.MyLocation
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.leviatan.LeviatanApp
import app.leviatan.R
import app.leviatan.data.BusPosition
import app.leviatan.data.RouteShape
import app.leviatan.data.Stop
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty"
private const val STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"

private const val SRC_STOPS = "stops"
private const val SRC_ROUTES = "routes"
private const val SRC_BUSES = "buses"
private const val SRC_PLACES = "places"
private const val LYR_ROUTES = "routes-line"
private const val LYR_ROUTES_CASING = "routes-casing"
private const val LYR_WALK = "routes-walk"
private const val LYR_STOPS = "stops-icons"
private const val LYR_STOP_DOTS = "stops-dots"
private const val LYR_STOP_LABELS = "stops-labels"
private const val LYR_BUSES = "buses-circle"
private const val LYR_BUS_LABELS = "buses-label"
private const val LYR_PLACES = "places-circle"
private const val IMG_PARROT = "parrot"

/** Centro de Vigo. */
val VIGO = LatLng(42.2328, -8.7226)

/** Un sitio marcado en el mapa (Casa, Trabajo, destino…). */
data class MapPlace(val lat: Double, val lon: Double, val label: String, val color: Int? = null)

/**
 * Mapa de MapLibre reutilizable: paradas con el loro del tema, recorridos de líneas,
 * buses estimados y sitios. [fitTo] encuadra la cámara la primera vez que hay puntos.
 */
@Composable
fun TransitMap(
    dark: Boolean,
    stops: List<Stop>,
    modifier: Modifier = Modifier,
    routes: List<RouteShape> = emptyList(),
    buses: List<BusPosition> = emptyList(),
    places: List<MapPlace> = emptyList(),
    highlightStopId: String? = null,
    fitTo: List<DoubleArray>? = null,
    showUserLocation: Boolean = false,
    stopLabelsMinZoom: Float = 15.5f,
    /** Seguir tu ubicación con la cámara (guía del viaje). */
    followUser: Boolean = false,
    /** Chocobos más pequeños y apartados de la línea, con la pata en la parada (mapa de la ruta y guía). */
    compactStops: Boolean = false,
    onStopClick: (String) -> Unit = {},
    /** Tocar un bus del mapa: recibe el número de línea. */
    onBusClick: ((String) -> Unit)? = null,
    /** Botón de "mi ubicación" sobre el mapa (por defecto, si se muestra tu ubicación). */
    locateButton: Boolean = showUserLocation,
    locateAlignment: androidx.compose.ui.Alignment = androidx.compose.ui.Alignment.BottomStart,
    /** Espacio tapado abajo (p. ej. un panel deslizable), para encuadrar el recorrido en lo visible. */
    bottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    onMapReady: (MapLibreMap) -> Unit = {},
) {
    val context = LocalContext.current
    val currentOnClick by rememberUpdatedState(onStopClick)
    val currentOnBus by rememberUpdatedState(onBusClick)
    val currentOnReady by rememberUpdatedState(onMapReady)

    val primary = MaterialTheme.colorScheme.primary.toArgb()
    val secondary = MaterialTheme.colorScheme.secondary.toArgb()
    val surface = MaterialTheme.colorScheme.surface.toArgb()
    val onSurface = MaterialTheme.colorScheme.onSurface.toArgb()
    val tertiary = MaterialTheme.colorScheme.tertiary.toArgb()
    val themed by LeviatanApp.instance.prefs.mapThemed.collectAsStateWithLifecycle()

    val mapView = remember { MapView(context).apply { onCreate(null) } }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var clickListenerAdded by remember { mutableStateOf(false) }
    var fitted by remember { mutableStateOf(false) }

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
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Estilo (se recarga al cambiar de tema o de colores).
    LaunchedEffect(dark, primary, themed) {
        style = null
        mapView.getMapAsync { m ->
            map = m
            m.uiSettings.isCompassEnabled = true
            m.uiSettings.isRotateGesturesEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            if (m.cameraPosition.zoom < 3) {
                m.cameraPosition = CameraPosition.Builder().target(VIGO).zoom(13.5).build()
            }
            val url = if (themed) STYLE_LIGHT else if (dark) STYLE_DARK else STYLE_LIGHT
            loadStyle(m, url, STYLE_LIGHT) { s ->
                if (themed) runCatching { themeStyle(s, dark, primary, secondary, tertiary, surface, onSurface) }
                s.addImage(IMG_PARROT, parrotBitmap(context, primary, surface))
                addLayers(s, secondary, surface, onSurface, stopLabelsMinZoom, compactStops, primary)
                style = s
                currentOnReady(m)
            }
            if (!clickListenerAdded) {
                clickListenerAdded = true
                m.addOnMapClickListener { latLng ->
                    val pt = m.projection.toScreenLocation(latLng)
                    val box = RectF(pt.x - 28, pt.y - 28, pt.x + 28, pt.y + 28)
                    val bus = currentOnBus?.let { m.queryRenderedFeatures(box, LYR_BUSES, LYR_BUS_LABELS).firstOrNull()?.getStringProperty("line") }
                    if (bus != null) { currentOnBus?.invoke(bus); return@addOnMapClickListener true }
                    val id = m.queryRenderedFeatures(box, LYR_STOPS, LYR_STOP_DOTS).firstOrNull()?.getStringProperty("id")
                    if (id != null) { currentOnClick(id); true } else false
                }
            }
        }
    }

    LaunchedEffect(style, stops, highlightStopId) {
        val s = style ?: return@LaunchedEffect
        (s.getSource(SRC_STOPS) as? GeoJsonSource)?.setGeoJson(
            FeatureCollection.fromFeatures(
                stops.map { st ->
                    Feature.fromGeometry(Point.fromLngLat(st.lon, st.lat)).apply {
                        addStringProperty("id", st.id)
                        addStringProperty("label", "${st.number}")
                        addBooleanProperty("hl", st.id == highlightStopId)
                    }
                },
            ),
        )
    }
    LaunchedEffect(style, routes) {
        val s = style ?: return@LaunchedEffect
        (s.getSource(SRC_ROUTES) as? GeoJsonSource)?.setGeoJson(
            FeatureCollection.fromFeatures(
                routes.filter { it.points.size >= 2 }.map { r ->
                    Feature.fromGeometry(LineString.fromLngLats(r.points.map { Point.fromLngLat(it[1], it[0]) })).apply {
                        addStringProperty("color", hex(r.color))
                        addBooleanProperty("dash", r.dashed)
                    }
                },
            ),
        )
    }
    LaunchedEffect(style, buses) {
        val s = style ?: return@LaunchedEffect
        (s.getSource(SRC_BUSES) as? GeoJsonSource)?.setGeoJson(
            FeatureCollection.fromFeatures(
                buses.map { b ->
                    Feature.fromGeometry(Point.fromLngLat(b.lon, b.lat)).apply {
                        addStringProperty("line", b.line)
                        val c = LeviatanApp.instance.repo.line(b.line)?.color ?: 0xFF5E717C
                        addStringProperty("color", hex(c))
                        addStringProperty("text", if (readableDark(c)) "#111111" else "#FFFFFF")
                    }
                },
            ),
        )
    }
    LaunchedEffect(style, places) {
        val s = style ?: return@LaunchedEffect
        (s.getSource(SRC_PLACES) as? GeoJsonSource)?.setGeoJson(
            FeatureCollection.fromFeatures(
                places.map { p ->
                    Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).apply {
                        addStringProperty("label", p.label)
                        addStringProperty("color", hex((p.color ?: secondary).toLong()))
                    }
                },
            ),
        )
    }
    LaunchedEffect(style, fitTo) {
        val m = map ?: return@LaunchedEffect
        if (style == null || fitted) return@LaunchedEffect
        val pts = fitTo ?: return@LaunchedEffect
        if (pts.isEmpty()) return@LaunchedEffect
        fitted = true
        if (pts.size == 1) {
            m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(pts[0][0], pts[0][1]), 16.0))
        } else {
            val b = LatLngBounds.Builder().apply { pts.forEach { include(LatLng(it[0], it[1])) } }.build()
            val extra = (bottomInset.value * context.resources.displayMetrics.density).toInt()
            m.moveCamera(CameraUpdateFactory.newLatLngBounds(b, 80, 80, 80, 80 + extra))
        }
    }
    LaunchedEffect(style, showUserLocation) {
        val s = style ?: return@LaunchedEffect
        val m = map ?: return@LaunchedEffect
        if (showUserLocation && LeviatanApp.instance.location.hasPermission()) enableLocation(m, s, context)
    }

    LaunchedEffect(style, followUser) {
        val m = map ?: return@LaunchedEffect
        if (style == null || !LeviatanApp.instance.location.hasPermission()) return@LaunchedEffect
        runCatching {
            val lc = m.locationComponent
            if (!lc.isLocationComponentActivated) return@runCatching
            if (followUser) {
                lc.cameraMode = CameraMode.TRACKING_COMPASS
                lc.zoomWhileTracking(17.0)
            } else {
                lc.cameraMode = CameraMode.NONE
            }
        }
    }

    androidx.compose.foundation.layout.Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        if (locateButton) {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            androidx.compose.material3.SmallFloatingActionButton(
                onClick = {
                    val m = map ?: return@SmallFloatingActionButton
                    scope.launch {
                        val loc = LeviatanApp.instance.location.current(6000) ?: return@launch
                        m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(loc.latitude, loc.longitude), 16.0))
                    }
                },
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.align(locateAlignment).padding(12.dp),
            ) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.Filled.MyLocation, tr("Mi ubicación"),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun mix(a: Int, b: Int, t: Float): Int {
    fun ch(x: Int, shift: Int) = (x shr shift) and 0xFF
    fun m(shift: Int) = (ch(a, shift) * (1 - t) + ch(b, shift) * t).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (m(16) shl 16) or (m(8) shl 8) or m(0)
}

/**
 * Pinta el mapa base con los colores del tema: tierra, agua, parques, edificios y calles
 * con más contraste que el estilo original, para que se lea bien en claro y en oscuro.
 */
private fun themeStyle(style: Style, dark: Boolean, primary: Int, secondary: Int, tertiary: Int, surface: Int, onSurface: Int) {
    val white = 0xFFFFFFFF.toInt()
    val green = 0xFF3FAF7F.toInt()
    val land = if (dark) mix(surface, primary, 0.06f) else mix(white, primary, 0.04f)
    val water = if (dark) mix(surface, primary, 0.45f) else mix(white, primary, 0.30f)
    val park = if (dark) mix(land, green, 0.22f) else mix(land, green, 0.22f)
    val building = if (dark) mix(land, onSurface, 0.14f) else mix(land, onSurface, 0.10f)
    val minor = if (dark) mix(land, onSurface, 0.30f) else white
    val major = if (dark) mix(land, secondary, 0.60f) else mix(white, secondary, 0.35f)
    val motorway = if (dark) mix(land, tertiary, 0.60f) else mix(white, tertiary, 0.45f)
    val casing = if (dark) mix(land, onSurface, 0.08f) else mix(land, onSurface, 0.22f)
    val label = if (dark) mix(onSurface, land, 0.10f) else mix(onSurface, land, 0.15f)
    val halo = land

    for (layer in style.layers) {
        val id = layer.id
        if (id in OWN_LAYERS) continue
        val src = when (layer) {
            is org.maplibre.android.style.layers.FillLayer -> layer.sourceLayer
            is LineLayer -> layer.sourceLayer
            is SymbolLayer -> layer.sourceLayer
            is org.maplibre.android.style.layers.FillExtrusionLayer -> layer.sourceLayer
            else -> ""
        }
        when (layer) {
            is org.maplibre.android.style.layers.BackgroundLayer -> layer.setProperties(PropertyFactory.backgroundColor(land))
            is org.maplibre.android.style.layers.FillLayer -> when {
                src == "water" -> layer.setProperties(PropertyFactory.fillColor(water), PropertyFactory.fillOpacity(1f))
                src == "park" || id.contains("park") || id.contains("wood") || id.contains("grass") || id.contains("forest") ->
                    layer.setProperties(PropertyFactory.fillColor(park), PropertyFactory.fillOpacity(0.9f))
                src == "building" -> layer.setProperties(PropertyFactory.fillColor(building), PropertyFactory.fillOpacity(1f))
                src == "landcover" || src == "landuse" ->
                    layer.setProperties(PropertyFactory.fillColor(mix(land, onSurface, if (dark) 0.04f else 0.03f)), PropertyFactory.fillOpacity(0.6f))
                src == "aeroway" || src == "transportation" -> layer.setProperties(PropertyFactory.fillColor(minor))
            }
            is org.maplibre.android.style.layers.FillExtrusionLayer ->
                layer.setProperties(PropertyFactory.fillExtrusionColor(building), PropertyFactory.fillExtrusionOpacity(0.7f))
            is LineLayer -> when {
                src == "waterway" -> layer.setProperties(PropertyFactory.lineColor(water))
                src == "boundary" -> layer.setProperties(PropertyFactory.lineColor(mix(land, onSurface, 0.25f)))
                src == "transportation" -> when {
                    id.contains("casing") -> layer.setProperties(PropertyFactory.lineColor(casing))
                    id.contains("rail") || id.contains("transit") -> layer.setProperties(PropertyFactory.lineColor(mix(land, onSurface, 0.35f)))
                    id.contains("path") || id.contains("pedestrian") || id.contains("track") ->
                        layer.setProperties(PropertyFactory.lineColor(mix(land, onSurface, if (dark) 0.25f else 0.30f)))
                    id.contains("motorway") || id.contains("trunk") -> layer.setProperties(PropertyFactory.lineColor(motorway))
                    id.contains("primary") || id.contains("secondary") || id.contains("tertiary") ->
                        layer.setProperties(PropertyFactory.lineColor(major))
                    else -> layer.setProperties(PropertyFactory.lineColor(minor))
                }
            }
            is SymbolLayer -> {
                layer.setProperties(
                    PropertyFactory.textColor(if (src == "water_name") mix(water, onSurface, 0.6f) else label),
                    PropertyFactory.textHaloColor(halo),
                    PropertyFactory.textHaloWidth(1.4f),
                )
                // Los iconos de comercios (POI) del estilo base distraen de las paradas.
                if (src == "poi") layer.setProperties(PropertyFactory.iconOpacity(0.55f), PropertyFactory.textOpacity(0.8f))
            }
        }
    }
}

private val OWN_LAYERS = setOf(LYR_STOP_DOTS, LYR_WALK, LYR_ROUTES, LYR_ROUTES_CASING, LYR_STOPS, LYR_STOP_LABELS, LYR_BUSES, LYR_BUS_LABELS, LYR_PLACES)

private fun hex(argb: Long): String = "#%06X".format(argb and 0xFFFFFF)

private fun readableDark(argb: Long): Boolean {
    val r = (argb shr 16 and 0xFF) / 255.0
    val g = (argb shr 8 and 0xFF) / 255.0
    val b = (argb and 0xFF) / 255.0
    return 0.2126 * r + 0.7152 * g + 0.0722 * b > 0.6
}

/** Loro del logo coloreado con el color principal del tema y contorno claro. */
private fun parrotBitmap(context: Context, color: Int, outline: Int): Bitmap {
    val opts = BitmapFactory.Options().apply { inScaled = false }
    val mask = BitmapFactory.decodeResource(context.resources, R.drawable.marker_parrot, opts)
    val edge = BitmapFactory.decodeResource(context.resources, R.drawable.marker_parrot_outline, opts)
    val out = Bitmap.createBitmap(mask.width, mask.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawBitmap(edge, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = PorterDuffColorFilter(outline, PorterDuff.Mode.SRC_IN) })
    canvas.drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN) })
    out.density = DisplayMetrics.DENSITY_XXHIGH
    return out
}

private fun loadStyle(map: MapLibreMap, url: String, fallback: String, onLoaded: (Style) -> Unit) {
    var done = false
    map.setStyle(Style.Builder().fromUri(url)) { s -> done = true; onLoaded(s) }
    if (url != fallback) {
        // Si el estilo oscuro no carga, usamos el claro.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (!done && map.style?.isFullyLoaded != true) {
                map.setStyle(Style.Builder().fromUri(fallback)) { s -> onLoaded(s) }
            }
        }, 8000)
    }
}

private fun addLayers(style: Style, accent: Int, surface: Int, onSurface: Int, labelsMinZoom: Float, compact: Boolean = false, stopColor: Int = accent) {
    val empty = FeatureCollection.fromFeatures(emptyList())
    listOf(SRC_ROUTES, SRC_STOPS, SRC_BUSES, SRC_PLACES).forEach { if (style.getSource(it) == null) style.addSource(GeoJsonSource(it, empty)) }

    val notDashed = Expression.neq(Expression.get("dash"), Expression.literal(true))
    style.addLayer(
        LineLayer(LYR_WALK, SRC_ROUTES).withProperties(
            PropertyFactory.lineColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(11, 2.5f), Expression.stop(16, 5f))),
            PropertyFactory.lineDasharray(arrayOf(0.1f, 1.8f)),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        ).apply { setFilter(Expression.eq(Expression.get("dash"), Expression.literal(true))) },
    )
    style.addLayer(
        LineLayer(LYR_ROUTES_CASING, SRC_ROUTES).withProperties(
            PropertyFactory.lineColor(surface),
            PropertyFactory.lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(11, 5f), Expression.stop(16, 10f))),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ).apply { setFilter(notDashed) },
    )
    style.addLayer(
        LineLayer(LYR_ROUTES, SRC_ROUTES).withProperties(
            PropertyFactory.lineColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(11, 3f), Expression.stop(16, 6f))),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ).apply { setFilter(notDashed) },
    )
    if (compact) {
        // Punto exacto de la parada, para que el chocobo pueda ir a un lado sin perder precisión.
        style.addLayer(
            CircleLayer(LYR_STOP_DOTS, SRC_STOPS).withProperties(
                PropertyFactory.circleColor(surface),
                PropertyFactory.circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(11, 2.5f), Expression.stop(16, 4.5f))),
                PropertyFactory.circleStrokeColor(stopColor),
                PropertyFactory.circleStrokeWidth(2f),
            ),
        )
    }
    val sizes = if (compact) {
        arrayOf(Expression.stop(11, 0.2f), Expression.stop(14, 0.34f), Expression.stop(17, 0.6f))
    } else {
        arrayOf(Expression.stop(11, 0.35f), Expression.stop(14, 0.6f), Expression.stop(17, 0.95f))
    }
    style.addLayer(
        SymbolLayer(LYR_STOPS, SRC_STOPS).withProperties(
            PropertyFactory.iconImage(IMG_PARROT),
            PropertyFactory.iconAllowOverlap(true),
            PropertyFactory.iconIgnorePlacement(true),
            PropertyFactory.iconSize(
                Expression.product(
                    Expression.switchCase(Expression.get("hl"), Expression.literal(1.6f), Expression.literal(1f)),
                    Expression.interpolate(Expression.linear(), Expression.zoom(), *sizes),
                ),
            ),
        ).apply {
            if (compact) {
                // Con el mapa alejado solo se ven los puntos (y las paradas destacadas); los chocobos
                // aparecen al acercar, para no tapar el recorrido.
                setProperties(
                    PropertyFactory.iconOpacity(
                        Expression.step(
                            Expression.zoom(),
                            Expression.switchCase(Expression.get("hl"), Expression.literal(1f), Expression.literal(0f)),
                            Expression.stop(15, 1f),
                        ),
                    ),
                )
                // La pata (abajo a la izquierda del dibujo) toca la parada y el cuerpo queda arriba a la derecha.
                setProperties(
                    PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM_LEFT),
                    PropertyFactory.iconOffset(arrayOf(-8f, 10f)),
                )
            }
        },
    )
    style.addLayer(
        SymbolLayer(LYR_STOP_LABELS, SRC_STOPS).withProperties(
            PropertyFactory.textField(Expression.get("label")),
            PropertyFactory.textSize(11f),
            PropertyFactory.textOffset(arrayOf(0f, 1.6f)),
            PropertyFactory.textColor(onSurface),
            PropertyFactory.textHaloColor(surface),
            PropertyFactory.textHaloWidth(1.5f),
            PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
        ).apply { minZoom = labelsMinZoom },
    )
    style.addLayer(
        CircleLayer(LYR_PLACES, SRC_PLACES).withProperties(
            PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.circleRadius(9f),
            PropertyFactory.circleStrokeColor(surface),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )
    style.addLayer(
        CircleLayer(LYR_BUSES, SRC_BUSES).withProperties(
            PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.circleRadius(14f),
            PropertyFactory.circleStrokeColor(surface),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )
    style.addLayer(
        SymbolLayer(LYR_BUS_LABELS, SRC_BUSES).withProperties(
            PropertyFactory.textField(Expression.get("line")),
            PropertyFactory.textSize(11f),
            PropertyFactory.textColor(Expression.toColor(Expression.get("text"))),
            PropertyFactory.textAllowOverlap(true),
            PropertyFactory.textIgnorePlacement(true),
            PropertyFactory.textFont(arrayOf("Noto Sans Bold")),
        ),
    )
}

@SuppressLint("MissingPermission")
private fun enableLocation(map: MapLibreMap, style: Style, context: Context) {
    runCatching {
        val lc = map.locationComponent
        lc.activateLocationComponent(
            LocationComponentActivationOptions.builder(context, style).useDefaultLocationEngine(true).build(),
        )
        lc.isLocationComponentEnabled = true
        lc.cameraMode = CameraMode.NONE
        lc.renderMode = RenderMode.COMPASS
    }
}

suspend fun centerOnUser(map: MapLibreMap?) {
    val m = map ?: return
    val loc = LeviatanApp.instance.location.current() ?: return
    m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(loc.latitude, loc.longitude), 16.0), 600)
}
