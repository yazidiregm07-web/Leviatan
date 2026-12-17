package app.leviatan.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvTest {

    @Test
    fun parsesQuotedFields() {
        assertEquals(listOf("a", "b, c", "d \"e\""), CsvReader.parseLine("a,\"b, c\",\"d \"\"e\"\"\""))
    }

    @Test
    fun trimsValues() {
        assertEquals(listOf("U1", "LANZADEIRA"), CsvReader.parseLine("U1 ,\tLANZADEIRA"))
    }

    @Test
    fun readsHeaderWithSpaces() {
        val csv = CsvReader("service_id, monday, tuesday\nX,1,0\n".reader().buffered())
        assertEquals(1, csv.index("monday"))
        val rows = mutableListOf<List<String>>()
        csv.forEachRow { rows += it }
        assertEquals(listOf(listOf("X", "1", "0")), rows)
    }

    @Test
    fun parsesTimesPastMidnight() {
        assertEquals(7 * 3600 + 32 * 60, parseGtfsTime("07:32:00"))
        assertEquals(25 * 3600 + 5 * 60 + 9, parseGtfsTime("25:05:09"))
        assertEquals(-1, parseGtfsTime("xx"))
    }

    @Test
    fun parsesStopNumbers() {
        assertEquals(6930, parseStopNumber("P006930", "3493"))
        assertEquals(3493, parseStopNumber("", "3493"))
    }

    @Test
    fun parsesColors() {
        assertEquals(0xFFED4713, parseColor("ED4713"))
        assertEquals(0xFF0B4F6C, parseColor(""))
    }
}
