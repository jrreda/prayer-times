package local.prayertimes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.TypedValue
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.FONT_WEIGHT_BOLD
import androidx.wear.protolayout.LayoutElementBuilders.FONT_WEIGHT_NORMAL
import androidx.wear.protolayout.LayoutElementBuilders.FontStyle
import androidx.wear.protolayout.LayoutElementBuilders.Image
import androidx.wear.protolayout.LayoutElementBuilders.Layout
import androidx.wear.protolayout.LayoutElementBuilders.LayoutElement
import androidx.wear.protolayout.LayoutElementBuilders.Row
import androidx.wear.protolayout.LayoutElementBuilders.Spacer
import androidx.wear.protolayout.LayoutElementBuilders.TEXT_ALIGN_CENTER
import androidx.wear.protolayout.LayoutElementBuilders.Text
import androidx.wear.protolayout.LayoutElementBuilders.VERTICAL_ALIGN_BOTTOM
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ModifiersBuilders.Modifiers
import androidx.wear.protolayout.ModifiersBuilders.Semantics
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders.TimeInterval
import androidx.wear.protolayout.TimelineBuilders.Timeline
import androidx.wear.protolayout.TimelineBuilders.TimelineEntry
import androidx.wear.protolayout.TypeBuilders.StringLayoutConstraint
import androidx.wear.protolayout.TypeBuilders.StringProp
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInstant
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicInt32
import androidx.wear.protolayout.expression.DynamicBuilders.DynamicString
import androidx.wear.tiles.RequestBuilders.ResourcesRequest
import androidx.wear.tiles.RequestBuilders.TileRequest
import androidx.wear.tiles.TileBuilders.Tile
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import java.io.ByteArrayOutputStream
import java.time.Instant
import kotlin.math.ceil

/** The screen you swipe to from the watch face. */
class PrayerTileService : TileService() {
    override fun onTileRequest(requestParams: TileRequest): ListenableFuture<Tile> = future {
        val settings = Settings.load(this)
        val names = Names(settings.accent.on(this), settings.font)
        val now = Instant.now()
        val timeline = Timeline.Builder()
        moments(settings, now).zipWithNext { from, until ->
            timeline.addTimelineEntry(
                TimelineEntry.Builder()
                    .setValidity(
                        TimeInterval.Builder()
                            .setStartMillis(if (from == now) 0 else from.toEpochMilli())
                            .setEndMillis(until.toEpochMilli())
                            .build(),
                    )
                    .setLayout(Layout.Builder().setRoot(layout(settings, from, names)).build())
                    .build(),
            )
        }
        Tile.Builder()
            // The version carries the moment, so the images match the layout that uses them.
            .setResourcesVersion("${now.toEpochMilli()}")
            // Asks for a new tile often enough that the sun moves along its path.
            .setFreshnessIntervalMillis(REFRESH_MILLIS)
            .setTileTimeline(timeline.build())
            .build()
    }

    override fun onTileResourcesRequest(
        requestParams: ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> = future {
        val settings = Settings.load(this)
        val now = Instant.ofEpochMilli(requestParams.version.toLongOrNull() ?: System.currentTimeMillis())
        val density = resources.displayMetrics.density
        val builder = ResourceBuilders.Resources.Builder().setVersion(requestParams.version)
        val names = Names(settings.accent.on(this), settings.font)
        for (moment in moments(settings, now).dropLast(1)) {
            val width = (PATH_WIDTH * density).toInt()
            val height = (PATH_HEIGHT * density).toInt()
            builder.addIdToImageMapping(
                imageId(moment), image(SunPath.draw(settings, names.accent, moment, width, height, density)),
            )
            // Laying the moment out again collects the names it shows.
            layout(settings, moment, names)
        }
        for ((id, bitmap) in names.bitmaps) builder.addIdToImageMapping(id, image(bitmap))
        builder.build()
    }

    private fun image(bitmap: Bitmap): ResourceBuilders.ImageResource {
        val png = ByteArrayOutputStream().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            stream.toByteArray()
        }
        return ResourceBuilders.ImageResource.Builder()
            .setInlineResource(
                ResourceBuilders.InlineImageResource.Builder()
                    .setData(png).setWidthPx(bitmap.width).setHeightPx(bitmap.height).build(),
            )
            .build()
    }

    /** Draws names in the chosen font. Tiles can only write text in the watch's own font, so these are images. */
    private inner class Names(val accent: Int, val font: NameFont) {
        val bitmaps = mutableMapOf<String, Bitmap>()

        /** Several names share one image, so they stand on the same line. */
        fun element(names: List<String>, size: Float, color: Int): LayoutElement {
            val id = "name-$size-$color-${names.joinToString("-")}"
            val bitmap = bitmaps.getOrPut(id) { draw(names, size, color) }
            val density = resources.displayMetrics.density
            return Image.Builder()
                .setResourceId(id)
                .setWidth(dp(bitmap.width / density))
                .setHeight(dp(bitmap.height / density))
                .build()
        }

        private fun draw(names: List<String>, size: Float, color: Int): Bitmap {
            val pixels = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size * font.scale, resources.displayMetrics)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = font.typeface(this@PrayerTileService)
                textSize = pixels
                this.color = color
            }
            // Some letters reach far beyond their line, so measure what is really drawn.
            val shapes = names.map { name -> Rect().also { paint.getTextBounds(name, 0, name.length, it) } }
            val above = maxOf(pixels * 0.8f, shapes.maxOf { -it.top } + 1f)
            val below = maxOf(pixels * 0.24f, shapes.maxOf { it.bottom } + 1f)
            val gap = pixels * 0.45f
            val width = shapes.sumOf { it.width() } + gap * (names.size - 1) + 2
            val bitmap = Bitmap.createBitmap(ceil(width).toInt(), ceil(above + below).toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            var left = 1f
            for ((name, shape) in names.zip(shapes)) {
                canvas.drawText(name, left - shape.left, above, paint)
                left += shape.width() + gap
            }
            return bitmap
        }
    }

    /** Now and the next eight changes: the tile stays right even if the watch refreshes it late. */
    private fun moments(settings: Settings, now: Instant): List<Instant> =
        generateSequence(now, settings::nextChange).take(9).toList()

    private fun imageId(moment: Instant) = "sun-${moment.toEpochMilli()}"

    private fun layout(settings: Settings, moment: Instant, names: Names): LayoutElement {
        val shown = settings.shown(moment)
        val began = shown.time <= moment
        val time = settings.time(this, shown.time)
        val name = if (settings.language == Language.BOTH) {
            listOf(shown.prayer.english, shown.prayer.arabic)
        } else {
            listOf(settings.name(shown.prayer))
        }
        val place = Row.Builder().setVerticalAlignment(VERTICAL_ALIGN_BOTTOM)
        val gap = Spacer.Builder().setWidth(dp(if (began) 5f else 8f)).build()
        val timeText = text(time, 15f, WHITE, bold = true)
        val details = if (began) {
            listOf(text(if (settings.language == Language.ARABIC) "منذ" else "Since", 15f, SOFT_WHITE), gap, timeText)
        } else {
            listOf(timeText, gap, names.element(listOf(settings.cityText), 15f, SOFT_WHITE))
        }
        // Arabic reads from right to left.
        for (part in if (settings.language == Language.ARABIC) details.reversed() else details) {
            place.addContent(part)
        }
        val open = Clickable.Builder()
            .setId("open")
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(packageName)
                            .setClassName(MainActivity::class.java.name)
                            .build(),
                    )
                    .build(),
            )
            .build()
        return Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                Modifiers.Builder()
                    .setClickable(open)
                    .setSemantics(
                        Semantics.Builder()
                            .setContentDescription(
                                "${shown.prayer.english} ${if (began) "began at" else "at"} $time, ${settings.city.english}",
                            )
                            .build(),
                    )
                    .build(),
            )
            .addContent(
                Column.Builder()
                    .addContent(names.element(name, 19f, names.accent))
                    .addContent(if (began) countUp(shown.time) else countdown(shown.time))
                    .addContent(place.build())
                    .addContent(Spacer.Builder().setHeight(dp(2f)).build())
                    .addContent(
                        Image.Builder()
                            .setResourceId(imageId(moment))
                            .setWidth(dp(PATH_WIDTH))
                            .setHeight(dp(PATH_HEIGHT))
                            .build(),
                    )
                    .build(),
            )
            .build()
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = Text.Builder()
        .setText(value)
        .setMaxLines(1)
        .setFontStyle(style(size, color, bold))
        .build()

    private fun style(size: Float, color: Int, bold: Boolean) = FontStyle.Builder()
        .setSize(sp(size))
        .setColor(argb(color))
        .setWeight(if (bold) FONT_WEIGHT_BOLD else FONT_WEIGHT_NORMAL)
        .build()

    /** The watch counts down by itself, every second, without waking this app. */
    private fun countdown(until: Instant): LayoutElement {
        val left = DynamicInstant.platformTimeWithSecondsPrecision()
            .durationUntil(DynamicInstant.withSecondsPrecision(until))
        val twoDigits = DynamicInt32.IntFormatter.Builder().setMinIntegerDigits(2).build()
        val colon = DynamicString.constant(":")
        val seconds = left.secondsPart.format(twoDigits)
        val hours = left.toIntHours()
        val value = DynamicString.onCondition(hours.gt(0))
            .use(hours.format().concat(colon).concat(left.minutesPart.format(twoDigits)).concat(colon).concat(seconds))
            .elseUse(left.minutesPart.format().concat(colon).concat(seconds))
        return clock(value)
    }

    /** Time since the call to prayer, like +4:05. */
    private fun countUp(from: Instant): LayoutElement {
        val passed = DynamicInstant.withSecondsPrecision(from)
            .durationUntil(DynamicInstant.platformTimeWithSecondsPrecision())
        val twoDigits = DynamicInt32.IntFormatter.Builder().setMinIntegerDigits(2).build()
        return clock(
            DynamicString.constant("+").concat(passed.toIntMinutes().format())
                .concat(DynamicString.constant(":")).concat(passed.secondsPart.format(twoDigits)),
        )
    }

    private fun clock(value: DynamicString): LayoutElement =
        Text.Builder()
            .setText(StringProp.Builder("--:--").setDynamicValue(value).build())
            .setLayoutConstraintsForDynamicText(
                StringLayoutConstraint.Builder("00:00:00").setAlignment(TEXT_ALIGN_CENTER).build(),
            )
            .setFontStyle(style(42f, WHITE, bold = true))
            .setMaxLines(1)
            .build()

    private fun <T : Any> future(make: () -> T): ListenableFuture<T> =
        CallbackToFutureAdapter.getFuture { completer ->
            runCatching(make).fold(completer::set, completer::setException)
            "PrayerTileService"
        }

    private companion object {
        const val PATH_WIDTH = 168f
        const val PATH_HEIGHT = 66f
        const val REFRESH_MILLIS = 10 * 60 * 1000L
        const val WHITE = 0xFFFFFFFF.toInt()
        const val SOFT_WHITE = 0xFFC4C7CC.toInt()
    }
}
