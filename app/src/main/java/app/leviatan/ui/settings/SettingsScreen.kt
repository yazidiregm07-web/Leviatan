package app.leviatan.ui.settings

import app.leviatan.i18n.tr
import app.leviatan.i18n.Lang
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import app.leviatan.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.BuildConfig
import app.leviatan.LeviatanApp
import app.leviatan.data.Palette
import app.leviatan.data.Motif
import app.leviatan.ui.theme.LocalPalette
import app.leviatan.ui.theme.MotifIcon
import app.leviatan.data.StopStyle
import app.leviatan.data.ThemeMode
import app.leviatan.ui.components.Group
import app.leviatan.ui.components.GroupDivider
import app.leviatan.ui.components.SectionHeader
import app.leviatan.ui.components.SettingRow
import app.leviatan.ui.components.PlacePickerDialog
import app.leviatan.ui.components.longDate
import app.leviatan.ui.theme.swatches
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onOpen: (String) -> Unit = {}) {
    val app = LeviatanApp.instance
    val context = LocalContext.current
    val theme by app.prefs.theme.collectAsStateWithLifecycle()
    val palette by app.prefs.palette.collectAsStateWithLifecycle()
    val style by app.prefs.stopStyle.collectAsStateWithLifecycle()
    val alert by app.prefs.alertMinutes.collectAsStateWithLifecycle()
    val favorites by app.prefs.favorites.collectAsStateWithLifecycle()
    val home by app.prefs.home.collectAsStateWithLifecycle()
    val work by app.prefs.work.collectAsStateWithLifecycle()
    val status by app.repo.status.collectAsStateWithLifecycle()
    val stops by app.repo.stops.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            val json = app.prefs.exportJson { id -> app.repo.stop(id)?.number }
            context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
        }.onSuccess { Toast.makeText(context, tr("Copia guardada"), Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(context, tr("No se pudo guardar: ${it.message}"), Toast.LENGTH_LONG).show() }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val json = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }.orEmpty()
            app.prefs.importJson(json) { n -> app.repo.stopByNumber(n)?.id }
        }.onSuccess { Toast.makeText(context, tr("Copia restaurada ($it favoritas)"), Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(context, tr("No se pudo leer: ${it.message}"), Toast.LENGTH_LONG).show() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajustes") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Volver")) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            SectionHeader("Idioma")
            val lang by app.prefs.language.collectAsStateWithLifecycle()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(
                    options = listOf(Lang.ES to "Español", Lang.EN to "English", Lang.PT to "Português"),
                    selected = lang.takeIf { it != Lang.SYSTEM },
                    onSelect = app.prefs::setLanguage,
                )
            }

            SectionHeader("Tema")
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Palette.entries.groupBy { it.family }.forEach { (family, list) ->
                if (family != "Colores") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(family, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        androidx.compose.runtime.CompositionLocalProvider(LocalPalette provides list.first()) {
                            MotifIcon(18.dp)
                        }
                    }
                }
                list.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { p ->
                            PaletteCard(p, selected = p == palette, modifier = Modifier.weight(1f)) { app.prefs.setPalette(p) }
                        }
                    }
                }
                }
            }

            SectionHeader("Apariencia")
            val fixed = palette == Palette.BLANCO || palette == Palette.NEGRO
            Choice(
                options = listOf(ThemeMode.DARK to "Oscuro", ThemeMode.LIGHT to "Claro", ThemeMode.SYSTEM to "Como el móvil"),
                selected = if (fixed) null else theme,
                enabled = !fixed,
                onSelect = app.prefs::setTheme,
            )
            if (fixed) Hint("${palette.label} siempre es ${if (palette == Palette.BLANCO) "claro" else "oscuro"}.")
            else if (palette.motif != Motif.NONE) Hint("Los temas temáticos traen adornos dibujados en el fondo y en las tarjetas, en claro y en oscuro.")

            SectionHeader("Mapa")
            val mapThemed by app.prefs.mapThemed.collectAsStateWithLifecycle()
            Choice(
                options = listOf(true to "Colores del tema", false to "Clásico"),
                selected = mapThemed,
                onSelect = app.prefs::setMapThemed,
            )
            Hint(
                if (mapThemed) "El fondo del mapa usa los colores de tu tema, con calles y agua bien marcadas."
                else "Mapa estándar de OpenStreetMap.",
            )

            SectionHeader("Estilo de las paradas")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StopStyle.entries.forEach { s ->
                    StyleCard(s, selected = s == style, modifier = Modifier.weight(1f)) { app.prefs.setStopStyle(s) }
                }
            }
            Hint(
                if (style == StopStyle.COMPLETO) "Completo: minutos en grande y el bus acercándose."
                else "Minimalista: solo la lista de buses, más compacta.",
            )

            SectionHeader("Aviso de tu bus")
            Choice(
                options = listOf(2 to "2 min", 5 to "5 min", 10 to "10 min"),
                selected = alert,
                onSelect = app.prefs::setAlertMinutes,
            )
            Hint("Durante Tu viaje te avisamos cuando tu bus esté a este margen, con «¡Sal ya!» si vas justo andando y con «Bájate en la próxima».")
            Group {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                SettingRow(
                    Icons.Outlined.Notifications, "Notificaciones del viaje",
                    "Tu viaje en la pantalla de bloqueo y avisos con vibración",
                    onClick = {
                        ctx.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName),
                        )
                    },
                )
                GroupDivider()
                SettingRow(
                    Icons.Outlined.BatteryChargingFull, "Ahorro de batería",
                    "Si tu móvil corta el viaje en segundo plano, quita a Leviatan de la optimización de batería",
                    onClick = {
                        runCatching {
                            ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    },
                )
            }

            SectionHeader("Accesibilidad")
            Group {
                val large by app.prefs.largeText.collectAsStateWithLifecycle()
                SettingRow(
                    Icons.Outlined.TextFields, "Texto grande",
                    "Letras más grandes en toda la app, además del tamaño del móvil.",
                    onClick = { app.prefs.setLargeText(!large) },
                    trailing = { androidx.compose.material3.Switch(checked = large, onCheckedChange = app.prefs::setLargeText) },
                )
            }

            SectionHeader("Tus datos")
            Group {
                SettingRow(
                    Icons.Outlined.BarChart, "Historial y estadísticas",
                    "Tus viajes, líneas más usadas y tiempo esperando",
                    onClick = { onOpen("stats") },
                )
                GroupDivider()
                SettingRow(Icons.Outlined.StarOutline, "Paradas favoritas", "${favorites.size}")
                GroupDivider()
                SettingRow(
                    Icons.Outlined.Home, "Casa",
                    home?.let { listOf(it.label, it.subtitle).filter(String::isNotEmpty).joinToString(", ") } ?: "Sin guardar",
                    onClick = { picking = "home" },
                )
                GroupDivider()
                SettingRow(
                    Icons.Outlined.Work, "Trabajo",
                    work?.let { listOf(it.label, it.subtitle).filter(String::isNotEmpty).joinToString(", ") } ?: "Sin guardar",
                    onClick = { picking = "work" },
                )
                GroupDivider()
                SettingRow(
                    Icons.Outlined.Upload, "Exportar copia de seguridad",
                    "Favoritas, Casa, Trabajo y tema en un archivo",
                    onClick = { exportLauncher.launch("leviatan-copia-${LocalDate.now()}.json") },
                )
                GroupDivider()
                SettingRow(
                    Icons.Outlined.Download, "Importar copia de seguridad",
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                )
            }

            SectionHeader("Ubicación")
            Group {
                val granted = app.location.hasPermission()
                SettingRow(
                    Icons.Outlined.LocationOn,
                    if (granted) "Ubicación activada" else "Ubicación desactivada",
                    if (granted) "Solo mientras usas la app" else "Toca para dar permiso en los ajustes del móvil",
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    },
                )
            }

            SectionHeader("Horarios")
            Group {
                val until = status.validUntil?.let {
                    runCatching { longDate(LocalDate.parse(it.toString(), DateTimeFormatter.BASIC_ISO_DATE)) }.getOrNull()
                }
                SettingRow(
                    Icons.Outlined.Schedule,
                    "Horarios cargados",
                    (if (until != null) "Hasta el ${until.replaceFirstChar { it.lowercase() }}" else "Sin horarios") +
                        " · ${stops.size} paradas · se renuevan solos",
                )
                GroupDivider()
                SettingRow(
                    Icons.Outlined.Refresh,
                    if (status.updating) "Buscando horarios nuevos…" else "Buscar horarios nuevos",
                    status.error?.let { "Último error: $it" },
                    onClick = if (status.updating) null else ({ app.repo.refresh(force = true) }),
                )
            }

            SectionHeader("Notas del parche")
            Group {
                SettingRow(
                    Icons.Outlined.NewReleases, "Notas del parche",
                    "Leviatan ${BuildConfig.VERSION_NAME} · Novedades de cada versión de Leviatan",
                    onClick = { onOpen("patchnotes") },
                )
            }

            SectionHeader("Fuentes de datos")
            Group {
                Source("Horarios, paradas y líneas", "Concello de Vigo · datos abiertos · ODC-BY")
                GroupDivider()
                Source("Tiempos de llegada en directo", "Concello de Vigo (datos.vigo.org)")
                GroupDivider()
                Source("Avisos de transporte y cortes de tráfico", "Concello de Vigo (datos.vigo.org)")
                GroupDivider()
                Source("Direcciones y portales", "CartoCiudad (IGN) y Photon · OpenStreetMap")
                GroupDivider()
                Source("Rutas a pie", "OSRM · routing.openstreetmap.de")
                GroupDivider()
                Source("Mapa y calles", "© colaboradores de OpenStreetMap · ODbL · teselas de OpenFreeMap")
            }

            Spacer(Modifier.height(24.dp))
            Text(
                "Leviatan ${BuildConfig.VERSION_NAME}\nApp personal: no es una app oficial de Vitrasa ni del Concello de Vigo.\n" +
                    "Los tiempos y posiciones de los autobuses son estimaciones.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(32.dp))
        }
    }

    when (picking) {
        "home" -> PlacePickerDialog(
            "¿Dónde está tu casa?",
            onDismiss = { picking = null },
            onPick = { app.prefs.setHome(it); picking = null },
            onClear = if (home != null) ({ app.prefs.setHome(null); picking = null }) else null,
        )
        "work" -> PlacePickerDialog(
            "¿Dónde trabajas?",
            onDismiss = { picking = null },
            onPick = { app.prefs.setWork(it); picking = null },
            onClear = if (work != null) ({ app.prefs.setWork(null); picking = null }) else null,
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
    )
}

@Composable
private fun <T> Choice(options: List<Pair<T, String>>, selected: T?, enabled: Boolean = true, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                icon = {},
            ) { Text(label, maxLines = 1) }
        }
    }
}

@Composable
private fun Source(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SelectableCard(selected: Boolean, modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) { content() }
}

@Composable
private fun PaletteCard(p: Palette, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    SelectableCard(selected, modifier, onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
            p.swatches().forEach { color ->
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(color)
                        .border(1.dp, Color.Gray.copy(alpha = 0.3f), CircleShape),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            p.label + if (p == Palette.VAPORWAVE) " · por defecto" else "",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** Miniatura del estilo de parada. */
@Composable
private fun StyleCard(s: StopStyle, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    SelectableCard(selected, modifier, onClick) {
        Column(
            Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.background).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val bar = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
            if (s == StopStyle.COMPLETO) {
                Box(Modifier.width(56.dp).height(18.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primary))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.secondary))
                Box(Modifier.fillMaxWidth(0.8f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(bar))
            } else {
                repeat(4) { Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(bar)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(s.label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}
