package local.prayertimes

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.text.format.DateFormat
import androidx.compose.ui.graphics.toArgb
import androidx.wear.compose.material3.dynamicColorScheme
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class CalculationMethod(val label: String, val parameters: MethodParameters) {
    EGYPTIAN("Egypt (official)", MethodParameters(19.5, 17.5)),
    MUSLIM_WORLD_LEAGUE("Muslim World League", MethodParameters(18.0, 17.0)),
    UMM_AL_QURA(
        "Saudi Arabia (Umm al-Qura)",
        MethodParameters(18.5, ishaMinutes = 90.0, ishaMinutesRamadan = 120.0),
    ),
    KARACHI("Pakistan (Karachi)", MethodParameters(18.0, 18.0)),
    NORTH_AMERICA("North America (ISNA)", MethodParameters(15.0, 15.0)),
    DUBAI("Dubai", MethodParameters(18.2, 18.2)),
    KUWAIT("Kuwait", MethodParameters(18.0, 17.5)),
    SINGAPORE("Singapore and Malaysia", MethodParameters(20.0, 18.0)),
}

enum class AsrMethod(val label: String, val shadow: Double) {
    STANDARD("Standard", 1.0),
    HANAFI("Hanafi (later)", 2.0),
}

enum class Language(val label: String) {
    BOTH("English and Arabic"),
    ENGLISH("English"),
    ARABIC("العربية"),
}

/** The color of the sun and of the prayer it is moving towards. Without a value it follows the watch face. */
enum class Accent(val label: String, val color: Int? = null) {
    WATCH_FACE("Same as watch face"),
    GOLD("Gold", 0xFFFFD173.toInt()),
    ORANGE("Orange", 0xFFFFB57A.toInt()),
    ROSE("Rose", 0xFFFFABBF.toInt()),
    PURPLE("Purple", 0xFFD4BDFF.toInt()),
    BLUE("Blue", 0xFFA6D1FF.toInt()),
    TEAL("Teal", 0xFF82E8E0.toInt()),
    GREEN("Green", 0xFFABE89E.toInt()),
    WHITE("White", 0xFFFFFFFF.toInt());

    fun on(context: Context): Int = color ?: dynamicColorScheme(context)?.primary?.toArgb() ?: GOLD.color!!

    /** What is really shown: gold where the watch does not share its watch face's colors, as on Samsung's. */
    fun shown(context: Context) = if (this in choices(context)) this else GOLD

    companion object {
        fun choices(context: Context) =
            if (dynamicColorScheme(context) != null) entries.toList() else entries - WATCH_FACE
    }
}

/** The font of prayer and city names. [scale] makes the fonts look equally large. */
enum class NameFont(
    val label: String,
    private val file: Int?,
    val scale: Float = 1f,
    private val variation: String? = null,
) {
    AREF_RUQAA("Aref Ruqaa", R.font.aref_ruqaa_bold),
    REEM_KUFI("Reem Kufi", R.font.reem_kufi, 0.93f, "'wght' 600"),
    RAKKAS("Rakkas", R.font.rakkas),
    AMIRI("Amiri", R.font.amiri_bold, 1.06f),
    GULZAR("Gulzar", R.font.gulzar, 1.02f),
    PLAIN("Plain", null, 0.93f);

    private var loaded: Typeface? = null

    fun typeface(context: Context): Typeface = loaded ?: load(context).also { loaded = it }

    private fun load(context: Context): Typeface {
        if (file == null) return Typeface.create(Typeface.DEFAULT, 600, false)
        val font = Font.Builder(context.resources, file).setFontVariationSettings(variation).build()
        return Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build()).build()
    }
}

/** How long a prayer stays on show after it begins, while people wait for Iqamah. */
enum class IqamahWait(val label: String, private val minutes: Long?) {
    BY_PRAYER("20 min (Fajr 25, Maghrib 15)", null),
    OFF("Off", 0),
    TEN("10 minutes", 10),
    FIFTEEN("15 minutes", 15),
    TWENTY("20 minutes", 20),
    TWENTY_FIVE("25 minutes", 25),
    THIRTY("30 minutes", 30);

    fun after(prayer: Prayer): Duration = Duration.ofMinutes(
        minutes ?: when (prayer) {
            Prayer.FAJR -> 25
            Prayer.MAGHRIB -> 15
            else -> 20
        },
    )

    companion object {
        val LONGEST: Duration = Duration.ofMinutes(30)
    }
}

data class Settings(
    val cityName: String = "Cairo",
    val method: CalculationMethod = CalculationMethod.EGYPTIAN,
    val asr: AsrMethod = AsrMethod.STANDARD,
    val language: Language = Language.BOTH,
    val alerts: Boolean = true,
    val wait: IqamahWait = IqamahWait.BY_PRAYER,
    val font: NameFont = NameFont.AREF_RUQAA,
    val accent: Accent = Accent.WATCH_FACE,
) {
    val city get() = City.named(cityName)
    val calculator
        get() = PrayerCalculator(city.latitude, city.longitude, city.zone, method.parameters, asr.shadow)
    val cityText get() = if (language == Language.ARABIC) city.arabic else city.english

    /** What to show: the prayer that has just begun, or else the next one. Between Fajr and Dhuhr, sunrise comes first. */
    fun shown(instant: Instant): NextPrayer {
        val calculator = calculator
        val next = calculator.next(instant)
        val began = generateSequence(calculator.next(instant - IqamahWait.LONGEST)) { calculator.next(it.time) }
            .takeWhile { it.time <= instant }
            .lastOrNull()
            ?.takeIf { it.time + wait.after(it.prayer) > instant }
        if (began != null) return began
        val sunrise = next.day[Prayer.SUNRISE]
        return if (next.prayer == Prayer.DHUHR && sunrise > instant) {
            NextPrayer(Prayer.SUNRISE, sunrise, next.day)
        } else {
            next
        }
    }

    /** When [shown] will next give a different answer. */
    fun nextChange(instant: Instant): Instant {
        val shown = shown(instant)
        if (shown.time > instant) return shown.time
        return minOf(shown.time + wait.after(shown.prayer), calculator.next(instant).time)
    }

    /** The name in the chosen language. With both languages, English comes first. */
    fun name(prayer: Prayer) = if (language == Language.ARABIC) prayer.arabic else prayer.english

    fun time(context: Context, instant: Instant): String {
        val locale = if (language == Language.ARABIC) Locale.forLanguageTag("ar") else Locale.ENGLISH
        val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        return DateTimeFormatter.ofPattern(pattern, locale).withZone(city.zone).format(instant)
    }

    fun save(context: Context) {
        preferences(context).edit()
            .putString("city", cityName)
            .putString("method", method.name)
            .putString("asr", asr.name)
            .putString("language", language.name)
            .putBoolean("alerts", alerts)
            .putString("wait", wait.name)
            .putString("font", font.name)
            .putString("accent", accent.name)
            .apply()
    }

    companion object {
        private fun preferences(context: Context) =
            context.getSharedPreferences("settings", Context.MODE_PRIVATE)

        fun load(context: Context): Settings {
            val saved = preferences(context)
            val standard = Settings()
            return Settings(
                cityName = saved.getString("city", null) ?: standard.cityName,
                method = CalculationMethod.entries.firstOrNull { it.name == saved.getString("method", null) }
                    ?: standard.method,
                asr = AsrMethod.entries.firstOrNull { it.name == saved.getString("asr", null) } ?: standard.asr,
                language = Language.entries.firstOrNull { it.name == saved.getString("language", null) }
                    ?: standard.language,
                alerts = saved.getBoolean("alerts", standard.alerts),
                wait = IqamahWait.entries.firstOrNull { it.name == saved.getString("wait", null) } ?: standard.wait,
                font = NameFont.entries.firstOrNull { it.name == saved.getString("font", null) } ?: standard.font,
                accent = Accent.entries.firstOrNull { it.name == saved.getString("accent", null) } ?: standard.accent,
            )
        }
    }
}
