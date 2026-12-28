package local.prayertimes

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.TimeInterval
import androidx.wear.watchface.complications.datasource.TimelineEntry
import java.time.Instant

/** The next prayer or sunrise and its time, for a slot on the watch face. A prayer that has just begun stays a while. */
class PrayerComplicationService : ComplicationDataSourceService() {
    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        data(type, Settings(), NextPrayer(Prayer.MAGHRIB, PREVIEW_TIME, Settings().calculator.next(PREVIEW_TIME).day))

    override fun onComplicationRequest(request: ComplicationRequest, listener: ComplicationRequestListener) {
        val timeline = timeline(request)
        if (timeline == null) listener.onComplicationData(null) else listener.onComplicationDataTimeline(timeline)
    }

    private fun timeline(request: ComplicationRequest): ComplicationDataTimeline? {
        val settings = Settings.load(this)
        val now = Instant.now()
        val current = data(request.complicationType, settings, settings.shown(now)) ?: return null
        // The following changes too, so the watch face changes on time without asking again.
        val changes = generateSequence(settings.nextChange(now), settings::nextChange).take(9).toList()
        val later = changes.zipWithNext { from, until ->
            TimelineEntry(TimeInterval(from, until), data(request.complicationType, settings, settings.shown(from))!!)
        }
        return ComplicationDataTimeline(current, later)
    }

    private fun data(type: ComplicationType, settings: Settings, next: NextPrayer): ComplicationData? {
        val time = PlainComplicationText.Builder(settings.time(this, next.time)).build()
        val name = PlainComplicationText.Builder(settings.name(next.prayer)).build()
        val both = if (settings.language == Language.BOTH) {
            "${next.prayer.english} ${next.prayer.arabic}"
        } else {
            settings.name(next.prayer)
        }
        val description = PlainComplicationText.Builder(
            "${next.prayer.english} at ${settings.time(this, next.time)}",
        ).build()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return when (type) {
            ComplicationType.SHORT_TEXT ->
                ShortTextComplicationData.Builder(time, description).setTitle(name).setTapAction(open).build()
            ComplicationType.LONG_TEXT ->
                LongTextComplicationData.Builder(time, description)
                    .setTitle(PlainComplicationText.Builder(both).build()).setTapAction(open).build()
            else -> null
        }
    }

    private companion object {
        val PREVIEW_TIME: Instant = Instant.parse("2026-12-23T15:00:00Z")
    }
}
