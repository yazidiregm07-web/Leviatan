package app.leviatan.widget

import app.leviatan.i18n.tr
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import app.leviatan.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.leviatan.LeviatanApp
import app.leviatan.data.Stop
import app.leviatan.ui.components.SectionHeader
import app.leviatan.ui.theme.LeviatanTheme
import app.leviatan.ui.theme.isDark

/** Elegir la parada (o el trayecto) que muestra un widget. */
class WidgetConfigActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider?.className
        val isRoute = provider == RouteWidget::class.java.name
        val app = application as LeviatanApp
        setContent {
            val mode by app.prefs.theme.collectAsStateWithLifecycle()
            val palette by app.prefs.palette.collectAsStateWithLifecycle()
            LeviatanTheme(palette = palette, dark = isDark(palette, mode)) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (isRoute) RoutePicker { name -> done { Widgets.setRoute(this, widgetId, name) } }
                    else StopPicker { stop -> done { Widgets.setStop(this, widgetId, stop.id) } }
                }
            }
        }
    }

    private fun done(save: () -> Unit) {
        save()
        Widgets.whenReady { Widgets.updateAll(this) }
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun StopPicker(onPick: (Stop) -> Unit) {
        val app = LeviatanApp.instance
        val all by app.repo.stops.collectAsStateWithLifecycle()
        val favorites by app.prefs.favorites.collectAsStateWithLifecycle()
        var query by remember { mutableStateOf("") }
        val favStops = remember(favorites, all) { favorites.mapNotNull { app.repo.stop(it) } }
        val near = remember(all) {
            app.location.lastKnown()?.let { l -> app.repo.nearby(l.latitude, l.longitude, 6).map { it.first } }.orEmpty()
        }
        val results = remember(query, all) { if (query.isBlank()) emptyList() else app.repo.search(query, 40) }
        Scaffold(topBar = {
            TopAppBar(
                title = { Text("Parada del widget") },
                navigationIcon = { IconButton(onClick = { finish() }) { Icon(Icons.Filled.Close, tr("Cancelar")) } },
            )
        }) { pad ->
            Column(Modifier.padding(pad)) {
                OutlinedTextField(
                    query, { query = it },
                    placeholder = { Text("Nombre o número de parada") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                LazyColumn(contentPadding = PaddingValues(16.dp)) {
                    if (query.isNotBlank()) {
                        items(results, key = { "r" + it.id }) { StopItem(it, onPick) }
                    } else {
                        if (favStops.isNotEmpty()) {
                            item { SectionHeader("Tus paradas") }
                            items(favStops, key = { "f" + it.id }) { StopItem(it, onPick) }
                        }
                        if (near.isNotEmpty()) {
                            item { SectionHeader("Cerca de ti") }
                            items(near, key = { "n" + it.id }) { StopItem(it, onPick) }
                        }
                        if (favStops.isEmpty() && near.isEmpty()) item {
                            Text("Escribe el nombre o el número de la parada.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun StopItem(s: Stop, onPick: (Stop) -> Unit) {
        Column(Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 12.dp)) {
            Text(s.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text("Parada ${s.number}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun RoutePicker(onPick: (String) -> Unit) {
        val trips by LeviatanApp.instance.prefs.trips.collectAsStateWithLifecycle()
        Scaffold(topBar = {
            TopAppBar(
                title = { Text("Trayecto del widget") },
                navigationIcon = { IconButton(onClick = { finish() }) { Icon(Icons.Filled.Close, tr("Cancelar")) } },
            )
        }) { pad ->
            LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp)) {
                if (trips.isEmpty()) item {
                    Text(
                        "Aún no tienes trayectos guardados. Busca una ruta en Leviatan y pulsa Guardar en el detalle; luego vuelve a añadir este widget.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(trips, key = { it.name }) { t ->
                    Column(Modifier.fillMaxWidth().clickable { onPick(t.name) }.padding(vertical = 12.dp)) {
                        Text(t.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text("Desde ${t.origin.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
