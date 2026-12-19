package app.leviatan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.BuildConfig
import app.leviatan.LeviatanApp
import app.leviatan.data.Changelog
import app.leviatan.i18n.L10n
import app.leviatan.i18n.Lang

import app.leviatan.i18n.Text
import app.leviatan.i18n.tr
import app.leviatan.ui.components.LineBadge
import app.leviatan.ui.components.SectionHeader
import java.text.DateFormat
import java.util.Date

/** Notas del parche: la versión instalada y todas las anteriores. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatchNotesScreen(onBack: () -> Unit) {
    val lang = L10n.effective()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Notas del parche") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Volver")) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(Changelog.releases, key = { it.version }) { r ->
                val current = r.version == BuildConfig.VERSION_NAME
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Text("v${r.version}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                            Spacer(Modifier.width(10.dp))
                            androidx.compose.material3.Text(r.date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (current) {
                                Spacer(Modifier.weight(1f))
                                Text("Versión actual", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        val notes = when (lang) { Lang.EN -> r.en; Lang.PT -> r.pt; else -> r.es }
                        notes.forEach { n ->
                            androidx.compose.material3.Text("• $n", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

/** Historial y estadísticas de uso. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(onBack: () -> Unit, onStopClick: (String) -> Unit) {
    val app = LeviatanApp.instance
    val data by app.prefs.history.data.collectAsStateWithLifecycle()
    val st = app.prefs.history.stats(data)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Historial y estadísticas") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Volver")) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (data.trips.isEmpty() && data.stopViews.isEmpty()) {
                item { Text("Aún no hay datos: empieza un viaje con «Empezar» o abre alguna parada.", style = MaterialTheme.typography.bodyLarge) }
                return@LazyColumn
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Viajes empezados", "${st.started}", Modifier.weight(1f))
                    StatCard("Viajes completados", "${st.completed}", Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Tiempo esperando el bus", "${st.waitMin} min", Modifier.weight(1f))
                    StatCard("Tiempo en el bus", "${st.busMin} min", Modifier.weight(1f))
                }
            }
            if (st.topLines.isNotEmpty()) {
                item { SectionHeader("Líneas más usadas") }
                items(st.topLines, key = { "l" + it.first }) { (line, n) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "${tr("Línea $line")}: $n" }) {
                        LineBadge(line)
                        Spacer(Modifier.width(12.dp))
                        Text("$n veces", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            if (st.topStops.isNotEmpty()) {
                item { SectionHeader("Paradas más consultadas") }
                items(st.topStops, key = { "s" + it.first }) { (id, n) ->
                    val stop = app.repo.stop(id)
                    androidx.compose.material3.TextButton(onClick = { onStopClick(id) }, modifier = Modifier.fillMaxWidth()) {
                        androidx.compose.material3.Text(
                            "${stop?.name ?: id} · ${stop?.number ?: ""}",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text("$n veces", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (data.trips.isNotEmpty()) {
                item { SectionHeader("Últimos viajes") }
                items(data.trips.take(15), key = { "t" + it.at }) { t ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        androidx.compose.material3.Text("${t.origin} → ${t.destination}", style = MaterialTheme.typography.titleSmall)
                        androidx.compose.material3.Text(
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(t.at)) +
                                (if (t.lines.isNotEmpty()) " · " + t.lines.joinToString(", ") else "") + (if (t.completed) " ✓" else ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { app.prefs.history.clear() }) { Text("Borrar historial") }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp)) {
            androidx.compose.material3.Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
