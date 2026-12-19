package app.leviatan.i18n

import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.material3.LocalTextStyle
import java.util.Locale

/** Idiomas de la app. La app está escrita en español; inglés y portugués se traducen al mostrar. */
enum class Lang(val code: String, val label: String) {
    SYSTEM("", "Como el móvil"),
    ES("es", "Español"),
    EN("en", "English"),
    PT("pt", "Português"),
}

/**
 * Traducción de los textos de la app (en español) al idioma elegido, al pintarlos.
 * Tablas en assets/i18n: frases exactas, plantillas con huecos y trozos sueltos.
 */
object L10n {
    @Volatile var lang: Lang = Lang.ES
        private set

    private var exact: Map<String, Array<String>> = emptyMap()
    private var exactLower: Map<String, Array<String>> = emptyMap()
    private var rules: List<Pair<Regex, Array<String>>> = emptyList()
    private var frags: List<Pair<String, Array<String>>> = emptyList()
    private val cache = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 800
    }

    fun init(ctx: Context) {
        fun read(name: String) = runCatching {
            ctx.assets.open("i18n/$name").bufferedReader().readLines()
                .filter { it.isNotBlank() }.map { it.split('\t') }.filter { it.size >= 3 }
        }.getOrDefault(emptyList())
        load(read("exact.tsv"), read("rules.tsv"), read("frag.tsv"))
    }

    /** Carga las tablas (separado para poder probarlo sin Android). */
    fun load(exactRows: List<List<String>>, ruleRows: List<List<String>>, fragRows: List<List<String>>) {
        exact = exactRows.associate { it[0] to arrayOf(it[1], it[2]) }
        exactLower = exactRows.associate { it[0].lowercase() to arrayOf(it[1], it[2]) }
        rules = ruleRows.mapNotNull { r -> runCatching { Regex(r[0]) to arrayOf(r[1], r[2]) }.getOrNull() }
        frags = fragRows.map { it[0] to arrayOf(it[1], it[2]) }.sortedByDescending { it.first.length }
        synchronized(cache) { cache.clear() }
    }

    fun setLanguage(l: Lang) {
        lang = l
        synchronized(cache) { cache.clear() }
    }

    /** Idioma efectivo (resuelve «Como el móvil»). */
    fun effective(): Lang = when (lang) {
        Lang.SYSTEM -> when (Locale.getDefault().language) {
            "en" -> Lang.EN
            "pt" -> Lang.PT
            else -> Lang.ES
        }
        else -> lang
    }

    fun t(s: String): String {
        val l = effective()
        if (l == Lang.ES || s.isBlank()) return s
        val i = if (l == Lang.EN) 0 else 1
        synchronized(cache) { cache[s] }?.let { return it }
        val out = translate(s, i)
        synchronized(cache) { cache[s] = out }
        return out
    }

    private fun translate(s: String, i: Int): String {
        exact[s]?.let { return it[i] }
        if (s == s.uppercase()) exactLower[s.lowercase()]?.let { return it[i].uppercase() }
        for ((re, tr) in rules) {
            val m = re.matchEntire(s) ?: continue
            // Los huecos también se traducen (por si llevan texto de la app).
            var out = tr[i]
            for (g in m.groupValues.size - 1 downTo 1) out = out.replace("$$g", inner(m.groupValues[g], i))
            return out
        }
        return fragments(s, i)
    }

    private fun inner(s: String, i: Int): String = exact[s]?.get(i) ?: fragments(s, i)

    private fun fragments(s: String, i: Int): String {
        var out = s
        for ((es, tr) in frags) if (out.contains(es)) out = out.replace(es, tr[i])
        return out
    }
}

/** Como el Text de Material, pero traducido al idioma elegido. */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) = androidx.compose.material3.Text(
    text = L10n.t(text), modifier = modifier, color = color, fontSize = fontSize, fontStyle = fontStyle,
    fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing,
    textDecoration = textDecoration, textAlign = textAlign, lineHeight = lineHeight, overflow = overflow,
    softWrap = softWrap, maxLines = maxLines, minLines = minLines, onTextLayout = onTextLayout, style = style,
)

/** Texto traducido en widgets y notificaciones. */
fun RemoteViews.setTextL(id: Int, s: CharSequence?) = setTextViewText(id, L10n.t(s?.toString() ?: ""))

fun tr(s: String): String = L10n.t(s)
