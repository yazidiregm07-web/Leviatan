package app.leviatan.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest {
    @Test
    fun parsesCurrent() {
        assertTrue(Weather.parse("""{"current":{"time":"2026-12-18T13:00","precipitation":0.6,"rain":0.6,"showers":0.0,"weather_code":61}}"""))
        assertFalse(Weather.parse("""{"current":{"time":"2026-12-18T13:00","precipitation":0.0,"rain":0.0,"showers":0.0,"weather_code":3}}"""))
        assertTrue(Weather.parse("""{"current":{"precipitation":0.0,"weather_code":81}}"""))
    }
}
