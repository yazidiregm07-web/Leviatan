package app.leviatan.i18n

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class L10nTest {
    private fun rows(name: String) = File("src/main/assets/i18n/$name").readLines()
        .filter { it.isNotBlank() }.map { it.split('\t') }.filter { it.size >= 3 }

    @Before
    fun load() {
        L10n.load(rows("exact.tsv"), rows("rules.tsv"), rows("frag.tsv"))
    }

    @Test
    fun spanishIsUntouched() {
        L10n.setLanguage(Lang.ES)
        assertEquals("Llega en 5 min", L10n.t("Llega en 5 min"))
    }

    @Test
    fun englishAndPortuguese() {
        L10n.setLanguage(Lang.EN)
        assertEquals("Settings", L10n.t("Ajustes"))
        assertEquals("Arrives in 5 min", L10n.t("Llega en 5 min"))
        assertEquals("Get off at Praza de América", L10n.t("Bájate en Praza de América"))
        assertEquals("ROUTE FROM YOUR STOP", L10n.t("RECORRIDO DESDE TU PARADA"))
        assertEquals("YOUR DATA", L10n.t("TUS DATOS"))
        assertEquals("Leave at 13:36", L10n.t("Sal a las 13:36"))
        L10n.setLanguage(Lang.PT)
        assertEquals("Definições", L10n.t("Ajustes"))
        assertEquals("Faltam 3 paragens", L10n.t("Quedan 3 paradas"))
        assertEquals("Stop 1350 · ♿ accessible".replace("Stop", "Paragem").replace("accessible", "acessível"), L10n.t("Parada 1350 · ♿ accesible"))
        L10n.setLanguage(Lang.ES)
    }

    @Test
    fun allRulesCompile() {
        rows("rules.tsv").forEach { Regex(it[0]) }
    }
}
