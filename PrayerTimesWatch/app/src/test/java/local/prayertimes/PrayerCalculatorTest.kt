package local.prayertimes

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerCalculatorTest {
    private val cairo = Settings().calculator

    @Test
    fun matchesPublishedCairoTimetables() {
        val rows = javaClass.getResource("/cairo-published.csv")!!.readText().trim().lines().drop(1)
        assertEquals(65, rows.size)
        val counts = sortedMapOf<Int, Int>()
        for (row in rows.map { it.split(",") }) {
            val day = cairo.day(LocalDate.parse(row[0]))
            for (prayer in Prayer.entries) {
                val ours = day[prayer].atZone(cairo.zone).toLocalTime()
                val published = LocalTime.parse(row[prayer.ordinal + 1])
                val minutes = Duration.between(published, ours).toMinutes().toInt()
                counts.merge(minutes, 1, Int::plus)
                assertTrue("${row[0]} $prayer is $ours, published $published", abs(minutes) <= 1)
            }
        }
        println("Minutes from published times: $counts")
    }

    @Test
    fun everyCityMethodAndAsrStaysInOrderAllYear() {
        for (city in City.all) for (method in CalculationMethod.entries) for (asr in AsrMethod.entries) {
            val calculator = Settings(city.english, method, asr).calculator
            for (offset in 0L until 365 step 5) {
                val day = calculator.day(LocalDate.of(2026, 1, 1).plusDays(offset))
                val times = Prayer.entries.map { day[it] }
                assertEquals("${city.english} $method $asr ${day.date}", times.distinct().sorted(), times)
                assertEquals(Prayer.FAJR, calculator.next(day[Prayer.ISHA]).prayer)
                assertEquals(Prayer.DHUHR, calculator.next(day[Prayer.FAJR]).prayer)
            }
        }
    }

    @Test
    fun ishaAfterMidnightIsNotSkipped() {
        val amsterdam = Settings("Amsterdam", CalculationMethod.MUSLIM_WORLD_LEAGUE).calculator
        val isha = amsterdam.day(LocalDate.of(2026, 6, 21))[Prayer.ISHA]
        assertEquals(22, isha.atZone(amsterdam.zone).dayOfMonth)
        assertEquals(isha, amsterdam.next(isha.minusSeconds(60)).time)
    }

    @Test
    fun qiblaPointsToMakkah() {
        val expected = mapOf(
            "Cairo" to 136.1, "London" to 119.0, "New York" to 58.5, "Jakarta" to 295.2, "Istanbul" to 151.6, "Sydney" to 277.5,
        )
        for ((name, degrees) in expected) {
            val city = City.named(name)
            assertEquals(name, degrees, Qibla.bearing(city.latitude, city.longitude), 0.5)
        }
        // Independent check: stepping along that bearing always ends at the Kaaba.
        for (city in City.all) {
            var latitude = city.latitude
            var longitude = city.longitude
            var steps = 0
            while (!Qibla.isNear(latitude, longitude) && steps < 3000) {
                val bearing = Math.toRadians(Qibla.bearing(latitude, longitude))
                latitude += 10 * Math.cos(bearing) / 111
                longitude += 10 * Math.sin(bearing) / (111 * Math.cos(Math.toRadians(latitude)))
                if (longitude > 180) longitude -= 360 else if (longitude < -180) longitude += 360
                steps++
            }
            assertTrue("${city.english} never reaches Makkah", steps < 3000)
        }
        assertEquals(listOf("Makkah"), City.all.filter { Qibla.isNear(it.latitude, it.longitude) }.map { it.english })
        assertEquals(20.0, Qibla.turn(350.0, 10.0), 1e-9)
        assertEquals(-20.0, Qibla.turn(10.0, 350.0), 1e-9)
        assertEquals(-20.0, Qibla.turn(730.0, 350.0), 1e-9)
    }

    @Test
    fun prayerStaysOnShowUntilIqamah() {
        val standard = mapOf(Prayer.FAJR to 25L, Prayer.DHUHR to 20L, Prayer.ASR to 20L, Prayer.MAGHRIB to 15L, Prayer.ISHA to 20L)
        for ((prayer, minutes) in standard) assertEquals(minutes, Settings().wait.after(prayer).toMinutes())
        val day = cairo.day(LocalDate.of(2026, 12, 27))
        for (wait in IqamahWait.entries) {
            val settings = Settings(wait = wait)
            for (prayer in Prayer.entries.filter { it.isPrayer }) {
                val time = day[prayer]
                val end = time + wait.after(prayer)
                val following = if (prayer == Prayer.FAJR) day[Prayer.SUNRISE] else cairo.next(time).time
                assertEquals(prayer, settings.shown(time.minusSeconds(1)).prayer)
                assertEquals(time, settings.nextChange(time.minusSeconds(1)))
                if (wait != IqamahWait.OFF) {
                    for (moment in listOf(time, end.minusSeconds(1))) {
                        assertEquals(time, settings.shown(moment).time)
                        assertEquals(day.date, settings.shown(moment).day.date)
                        assertEquals(end, settings.nextChange(moment))
                    }
                }
                assertEquals(following, settings.shown(end).time)
                assertEquals(following, settings.nextChange(end))
            }
            val sunrise = day[Prayer.SUNRISE]
            assertEquals(Prayer.SUNRISE, settings.shown(sunrise.minusSeconds(1)).prayer)
            assertEquals(Prayer.DHUHR, settings.shown(sunrise).prayer)
            assertEquals(day[Prayer.DHUHR], settings.nextChange(sunrise))
        }
    }
}
