package app.leviatan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.BuildConfig
import app.leviatan.LeviatanApp
import app.leviatan.data.Palette
import app.leviatan.data.ThemeMode
import app.leviatan.ui.theme.swatches
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen() {
    val app = LeviatanApp.instance
    val theme by app.prefs.theme.collectAsStateWithLifecycle()
    val palette by app.prefs.palette.collectAsStateWithLifecycle()
    val status by app.repo.status.collectAsStateWithLifecycle()
    val stops by app.repo.stops.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Tema", style = MaterialTheme.typography.titleMedium)
        Palette.entries.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { p ->
                    PaletteCard(p, selected = p == palette, modifier = Modifier.weight(1f)) { app.prefs.setPalette(p) }
                }
            }
        }

        val fixed = palette == Palette.BLANCO || palette == Palette.NEGRO
        Text("Modo", style = MaterialTheme.typography.titleMedium)
        val options = listOf(ThemeMode.SYSTEM to "Automático", ThemeMode.LIGHT to "Claro", ThemeMode.DARK to "Oscuro")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (mode, label) ->
                SegmentedButton(
                    selected = !fixed && theme == mode,
                    onClick = { app.prefs.setTheme(mode) },
                    enabled = !fixed,
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(label) }
            }
        }
        if (fixed) {
            Text(
                "${palette.label} siempre es ${if (palette == Palette.BLANCO) "claro" else "oscuro"}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text("Horarios", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${stops.size} paradas de Vitrasa")
                val until = status.validUntil?.let {
                    runCatching {
                        LocalDate.parse(it.toString(), DateTimeFormatter.BASIC_ISO_DATE)
                            .format(DateTimeFormatter.ofPattern("d/M/yyyy"))
                    }.getOrNull()
                }
                Text(if (until != null) "Horarios cargados hasta el $until" else "Sin horarios cargados")
                Text(
                    "El Concello publica solo los próximos días, así que la app los renueva sola cuando abre.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                status.error?.let {
                    Text("Último error: $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { app.repo.refresh(force = true) }, enabled = !status.updating) {
                        Text(if (status.updating) "Actualizando…" else "Actualizar ahora")
                    }
                }
            }
        }

        Text("Fuentes", style = MaterialTheme.typography.titleMedium)
        Text(
            "Tiempos en directo y horarios: datos abiertos del Concello de Vigo (datos.vigo.org).\n" +
                "Mapa: © colaboradores de OpenStreetMap, teselas de OpenFreeMap.\n" +
                "Leviatan es una app personal y no está relacionada con Vitrasa.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("Versión ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PaletteCard(p: Palette, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
            p.swatches().forEach { color ->
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(color)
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
