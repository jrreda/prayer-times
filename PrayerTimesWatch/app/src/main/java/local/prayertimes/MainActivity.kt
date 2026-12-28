package local.prayertimes

import android.Manifest
import android.content.Context
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.dynamicColorScheme
import java.time.Instant
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            App()
        }
    }
}

internal fun NameFont.family(context: Context) = FontFamily(typeface(context))

private fun colors(accent: Color) = ColorScheme(
    primary = accent,
    onPrimary = Color(0xFF2A1E00),
    primaryContainer = Color(0xFF24306B),
    onPrimaryContainer = Color.White,
    surfaceContainer = Color(0xFF1C2140),
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFC3C8DC),
)

private enum class Page { TIMES, QIBLA, CITY, METHOD, ASR, LANGUAGE, IQAMAH, FONT, COLOR }

@Composable
private fun App() {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(Settings.load(context)) }
    var page by remember { mutableStateOf(Page.TIMES) }
    fun change(new: Settings) {
        settings = new
        new.save(context)
        Alerts.schedule(context, new)
        refreshSurfaces(context)
    }

    // Swiping right goes back to the times, or closes the app from there.
    BackHandler(enabled = page != Page.TIMES) { page = Page.TIMES }
    val accent = Color(settings.accent.on(context))
    val scheme = (if (settings.accent == Accent.WATCH_FACE) dynamicColorScheme(context) else null) ?: colors(accent)
    MaterialTheme(colorScheme = scheme) {
        AppScaffold { Pages(settings, page, ::change) { page = it } }
    }
}

@Composable
private fun Pages(settings: Settings, page: Page, change: (Settings) -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    when (page) {
        Page.TIMES -> TimesPage(settings, change, open)
        Page.QIBLA -> QiblaPage(settings)
        Page.CITY -> ChoicePage("City", City.all, { it.english == settings.cityName }, { it.english }, { it.arabic }) {
            change(settings.copy(cityName = it.english)); open(Page.TIMES)
        }
        Page.METHOD -> ChoicePage("Method", CalculationMethod.entries, { it == settings.method }, { it.label }) {
            change(settings.copy(method = it)); open(Page.TIMES)
        }
        Page.ASR -> ChoicePage("Asr", AsrMethod.entries, { it == settings.asr }, { it.label }) {
            change(settings.copy(asr = it)); open(Page.TIMES)
        }
        Page.LANGUAGE -> ChoicePage("Language", Language.entries, { it == settings.language }, { it.label }) {
            change(settings.copy(language = it)); open(Page.TIMES)
        }
        Page.IQAMAH -> ChoicePage(
            "Wait for Iqamah", IqamahWait.entries, { it == settings.wait }, { it.label },
        ) {
            change(settings.copy(wait = it)); open(Page.TIMES)
        }
        Page.FONT -> ChoicePage(
            "Font", NameFont.entries, { it == settings.font }, { it.label }, { "الفجر  المغرب" }, font = { it.family(context) },
        ) {
            change(settings.copy(font = it)); open(Page.TIMES)
        }
        Page.COLOR -> ChoicePage(
            "Color", Accent.choices(context), { it == settings.accent.shown(context) }, { it.label }, color = { Color(it.on(context)) },
        ) {
            change(settings.copy(accent = it)); open(Page.TIMES)
        }
    }
}

@Composable
private fun TimesPage(settings: Settings, change: (Settings) -> Unit, open: (Page) -> Unit) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Instant.now()) }
    var allowed by remember { mutableStateOf(Alerts.canNotify(context)) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        change(settings)
    }
    LaunchedEffect(Unit) {
        Alerts.schedule(context, settings)
        if (settings.alerts && !allowed) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        while (true) {
            delay(1000)
            now = Instant.now()
        }
    }
    val shown = settings.shown(now)
    val state = rememberScalingLazyListState(initialCenterItemIndex = 1 + shown.prayer.ordinal)
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(state = state, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item { ListHeader { Text(settings.cityText, fontFamily = settings.font.family(context)) } }
            items(Prayer.entries) { prayer ->
                val direction = if (settings.language == Language.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    PrayerRow(settings, prayer, shown, now)
                }
            }
            item { Setting("Qibla", "Compass") { open(Page.QIBLA) } }
            item { ListHeader { Text("Settings") } }
            item { Setting("City", settings.cityText) { open(Page.CITY) } }
            item { Setting("Method", settings.method.label) { open(Page.METHOD) } }
            item { Setting("Asr", settings.asr.label) { open(Page.ASR) } }
            item { Setting("Language", settings.language.label) { open(Page.LANGUAGE) } }
            item { Setting("Wait for Iqamah", settings.wait.label) { open(Page.IQAMAH) } }
            item { Setting("Font", settings.font.label) { open(Page.FONT) } }
            item { Setting("Color", settings.accent.shown(context).label) { open(Page.COLOR) } }
            item {
                SwitchButton(
                    checked = settings.alerts && allowed,
                    onCheckedChange = {
                        change(settings.copy(alerts = it))
                        if (it && !allowed) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    secondaryLabel = { if (!allowed) Text("Needs notification access") },
                    label = { Text("Prayer alerts") },
                )
            }
        }
    }
}

/** Gives a name the same height in every font. Some fonts ask for more than twice as much as others. */
internal fun Modifier.oneLine(size: TextUnit) = layout { measurable, constraints ->
    val text = measurable.measure(constraints)
    val above = size.roundToPx()
    layout(text.width, above + (size * 0.3f).roundToPx(), mapOf(FirstBaseline to above, LastBaseline to above)) {
        text.place(0, above - text[FirstBaseline])
    }
}

@Composable
private fun PrayerRow(settings: Settings, prayer: Prayer, shown: NextPrayer, now: Instant) {
    val context = LocalContext.current
    val isShown = prayer == shown.prayer
    val passed = shown.day[prayer] <= now
    val color = when {
        isShown -> MaterialTheme.colorScheme.primary
        passed || !prayer.isPrayer -> Color.White.copy(alpha = 0.7f)
        else -> Color.White
    }
    // Two names and a time only fit side by side on the 40 mm watch in smaller text, "4:53 PM" above all.
    val both = settings.language == Language.BOTH
    val tight = both && !DateFormat.is24HourFormat(context)
    val size = if (tight) 12.sp else TextUnit.Unspecified
    val nameSize = (if (tight) 13.sp else if (both) 15.sp else 17.sp) * settings.font.scale
    val family = remember(settings.font) { settings.font.family(context) }
    val weight = if (isShown) FontWeight.Bold else FontWeight.Medium
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = if (isShown) 0.16f else 0f), RoundedCornerShape(12.dp))
            .padding(horizontal = if (both) 13.dp else 18.dp, vertical = 6.dp),
    ) {
        Text(settings.name(prayer), Modifier.alignByBaseline().oneLine(nameSize), color, fontFamily = family, fontSize = nameSize, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (settings.language == Language.BOTH) {
            Text(prayer.arabic, Modifier.alignByBaseline().oneLine(nameSize), color, fontFamily = family, fontSize = nameSize, maxLines = 1)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            settings.time(context, shown.day[prayer]), Modifier.alignByBaseline(),
            fontSize = size, color = color, fontWeight = weight, maxLines = 1, textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun Setting(title: String, value: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.filledTonalButtonColors(),
        modifier = Modifier.fillMaxWidth(),
        secondaryLabel = { Text(value) },
        label = { Text(title) },
    )
}

@Composable
private fun <T : Any> ChoicePage(
    title: String,
    choices: List<T>,
    isSelected: (T) -> Boolean,
    label: (T) -> String,
    detail: ((T) -> String)? = null,
    color: ((T) -> Color)? = null,
    font: ((T) -> FontFamily)? = null,
    choose: (T) -> Unit,
) {
    val state = rememberScalingLazyListState(
        initialCenterItemIndex = 1 + choices.indexOfFirst(isSelected).coerceAtLeast(0),
    )
    ScreenScaffold(scrollState = state) { padding ->
        ScalingLazyColumn(state = state, contentPadding = padding, modifier = Modifier.fillMaxWidth()) {
            item { ListHeader { Text(title) } }
            items(choices) { choice ->
                RadioButton(
                    selected = isSelected(choice),
                    onSelect = { choose(choice) },
                    modifier = Modifier.fillMaxWidth(),
                    secondaryLabel = detail?.let { { Text(it(choice), fontFamily = font?.invoke(choice)) } },
                    label = { Text(label(choice), color = color?.invoke(choice) ?: Color.Unspecified, fontFamily = font?.invoke(choice)) },
                )
            }
        }
    }
}
