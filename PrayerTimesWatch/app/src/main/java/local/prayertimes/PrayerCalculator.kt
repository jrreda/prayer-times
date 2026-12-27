package local.prayertimes

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

enum class Prayer(val english: String, val arabic: String) {
    FAJR("Fajr", "الفجر"),
    SUNRISE("Sunrise", "الشروق"),
    DHUHR("Dhuhr", "الظهر"),
    ASR("Asr", "العصر"),
    MAGHRIB("Maghrib", "المغرب"),
    ISHA("Isha", "العشاء");

    /** Sunrise ends the time for Fajr, but it is not a prayer itself. */
    val isPrayer get() = this != SUNRISE
}

/** Isha is either an angle or a fixed number of minutes after Maghrib. */
data class MethodParameters(
    val fajrAngle: Double,
    val ishaAngle: Double = 0.0,
    val ishaMinutes: Double? = null,
    val ishaMinutesRamadan: Double? = null,
)

class PrayerDay(val date: LocalDate, private val times: Map<Prayer, Instant>) {
    operator fun get(prayer: Prayer): Instant = times.getValue(prayer)
}

/** [day] is the day whose timetable this prayer belongs to. */
class NextPrayer(val prayer: Prayer, val time: Instant, val day: PrayerDay)

/** Same calculation as the Mac widget (Shared/PrayerCalculator.swift). Works offline. */
class PrayerCalculator(
    private val latitude: Double,
    private val longitude: Double,
    val zone: ZoneId,
    private val method: MethodParameters,
    /** 1 for the standard Asr, 2 for Hanafi. */
    private val asrShadow: Double,
) {
    fun day(date: LocalDate): PrayerDay {
        // Work in hours after 00:00 UTC of the local calendar date.
        val start = date.atStartOfDay(ZoneOffset.UTC).toEpochSecond().toDouble()
        val horizon = 0.833 // Refraction plus the sun's radius.
        val noon = solve(start, 12.0) { transit(it) }!!
        // Polar day or night: fall back to 6 hours either side of noon.
        val rise = solve(start, 6.0) { crossing(horizon, true, it) } ?: (noon - 6)
        val set = solve(start, 18.0) { crossing(horizon, false, it) } ?: (noon + 6)
        val night = 24 - (set - rise)

        // At high latitudes twilight can last all night. Cap Fajr and Isha at a
        // share of the night proportional to the angle.
        val fajr = maxOf(
            solve(start, 5.0) { crossing(method.fajrAngle, true, it) } ?: Double.NEGATIVE_INFINITY,
            rise - night * method.fajrAngle / 60,
        )
        val isha = if (method.ishaMinutes != null) {
            val ramadan = HijrahDate.from(date).get(ChronoField.MONTH_OF_YEAR) == 9
            set + ((if (ramadan) method.ishaMinutesRamadan else null) ?: method.ishaMinutes) / 60
        } else {
            minOf(
                solve(start, 19.0) { crossing(method.ishaAngle, false, it) } ?: Double.POSITIVE_INFINITY,
                set + night * method.ishaAngle / 60,
            )
        }
        val asr = solve(start, 15.0) {
            val altitude = atan(1 / (asrShadow + tan(abs(latitude.rad - sun(it).declination))))
            crossing(-altitude.deg, false, it)
        } ?: ((noon + set) / 2)

        // Published timetables use whole minutes.
        fun instant(hours: Double) = Instant.ofEpochSecond(((start + hours * 3600) / 60).roundToLong() * 60)
        return PrayerDay(
            date,
            mapOf(
                Prayer.FAJR to instant(fajr), Prayer.SUNRISE to instant(rise), Prayer.DHUHR to instant(noon),
                Prayer.ASR to instant(asr), Prayer.MAGHRIB to instant(set), Prayer.ISHA to instant(isha),
            ),
        )
    }

    /**
     * The first prayer strictly after [instant]. Starts from yesterday, because in northern
     * summers Isha can fall after midnight.
     */
    fun next(instant: Instant): NextPrayer {
        val today = instant.atZone(zone).toLocalDate()
        for (offset in -1L..2L) {
            val day = day(today.plusDays(offset))
            val prayer = Prayer.entries.firstOrNull { it.isPrayer && day[it] > instant } ?: continue
            return NextPrayer(prayer, day[prayer], day)
        }
        error("No prayer found within two days")
    }

    /** Height of the sun in degrees. Negative is below the horizon. */
    fun sunAltitude(instant: Instant): Double {
        val seconds = instant.epochSecond.toDouble()
        val position = sun(seconds)
        val hourAngle = ((seconds % 86_400 / 3600 + longitude / 15 + position.equationOfTime - 12) * 15).rad
        return asin(
            sin(latitude.rad) * sin(position.declination) +
                cos(latitude.rad) * cos(position.declination) * cos(hourAngle),
        ).deg
    }

    private class SunPosition(val declination: Double, val equationOfTime: Double)

    /** Repeats the calculation at its own result, so the sun's position is right for that moment. */
    private fun solve(start: Double, guess: Double, step: (Double) -> Double?): Double? {
        var hours = guess - longitude / 15
        repeat(5) { hours = step(start + hours * 3600) ?: return null }
        return hours
    }

    /** Low-precision formulas from the Astronomical Almanac, good to about 0.01°. */
    private fun sun(epochSecond: Double): SunPosition {
        val d = (epochSecond - 946_728_000) / 86_400
        val anomaly = (357.529 + 0.98560028 * d).rad
        val meanLongitude = 280.459 + 0.98564736 * d
        val lambda = (meanLongitude + 1.915 * sin(anomaly) + 0.020 * sin(2 * anomaly)).rad
        val obliquity = (23.439 - 0.00000036 * d).rad
        val ascension = atan2(cos(obliquity) * sin(lambda), cos(lambda)).deg
        var difference = (meanLongitude - ascension) % 360
        if (difference > 180) difference -= 360
        if (difference < -180) difference += 360
        return SunPosition(asin(sin(obliquity) * sin(lambda)), difference / 15)
    }

    private fun transit(epochSecond: Double) = 12 - longitude / 15 - sun(epochSecond).equationOfTime

    /** When the sun is [depth] degrees below the horizon, or null if it never is. */
    private fun crossing(depth: Double, beforeNoon: Boolean, epochSecond: Double): Double? {
        val declination = sun(epochSecond).declination
        val phi = latitude.rad
        val cosine = (-sin(depth.rad) - sin(phi) * sin(declination)) / (cos(phi) * cos(declination))
        if (abs(cosine) > 1) return null
        val hours = acos(cosine).deg / 15
        return transit(epochSecond) + if (beforeNoon) -hours else hours
    }

    private val Double.rad get() = this * PI / 180
    private val Double.deg get() = this * 180 / PI
}
