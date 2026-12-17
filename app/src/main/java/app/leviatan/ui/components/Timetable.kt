package app.leviatan.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val ES = Locale.forLanguageTag("es-ES")

/** "hoy", "mañana" o "lun 21". */
fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Hoy"
    today.plusDays(1) -> "Mañana"
    else -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, ES).replaceFirstChar { it.uppercase() } + " " + date.dayOfMonth
}

fun clock(secondsOfDay: Int): String {
    val s = ((secondsOfDay % 86_400) + 86_400) % 86_400
    return "%02d:%02d".format(s / 3600, s / 60 % 60)
}

fun longDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", ES)).replaceFirstChar { it.uppercase() }

/**
 * Horario agrupado por horas: "07 │ 02 12 22 32 …".
 * Si [nowSec] no es null, las horas pasadas salen atenuadas y la siguiente resaltada.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimetableGrid(times: List<Int>, nowSec: Int?, modifier: Modifier = Modifier) {
    if (times.isEmpty()) {
        Text(
            "No hay salidas este día.",
            modifier = modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val next = nowSec?.let { n -> times.firstOrNull { it >= n } }
    val byHour = times.groupBy { it / 3600 }.toSortedMap()
    Column(modifier) {
        byHour.entries.forEachIndexed { i, (hour, list) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                Text(
                    "%02d".format(hour % 24),
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(36.dp).padding(top = 2.dp),
                )
                FlowRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    list.forEach { t ->
                        val past = nowSec != null && t < nowSec
                        val isNext = t == next
                        Text(
                            "%02d".format(t / 60 % 60),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isNext) FontWeight.Black else FontWeight.Medium,
                            color = when {
                                isNext -> MaterialTheme.colorScheme.onSecondary
                                past -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            modifier = if (isNext) {
                                Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.secondary).padding(horizontal = 4.dp)
                            } else Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.padding(4.dp))
    }
}
