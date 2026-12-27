package local.prayertimes

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import java.time.Duration
import java.time.Instant

/** Vibrates at each prayer. Only the next alarm is ever set; it sets the one after it. */
object Alerts {
    private const val CHANNEL = "prayer"
    private const val EXTRA_PRAYER = "prayer"
    private const val EXTRA_TIME = "time"

    fun canNotify(context: Context) =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun schedule(context: Context, settings: Settings = Settings.load(context), after: Instant = Instant.now()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val next = settings.calculator.next(after)
        val intent = Intent(context, AlertReceiver::class.java)
            .setAction(AlertReceiver.ACTION_ALERT)
            .putExtra(EXTRA_PRAYER, next.prayer.name)
            .putExtra(EXTRA_TIME, next.time.toEpochMilli())
        val pending = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (settings.alerts) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.time.toEpochMilli(), pending)
        } else {
            alarms.cancel(pending)
        }
    }

    fun show(context: Context, intent: Intent) {
        val settings = Settings.load(context)
        val prayer = Prayer.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_PRAYER) } ?: return
        val time = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_TIME, 0))
        // If the watch was off or its clock jumped, a late alert would be wrong.
        if (!settings.alerts || !canNotify(context) || Duration.between(time, Instant.now()).abs() > LATE) return

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Prayer times", NotificationManager.IMPORTANCE_HIGH).apply {
                // Watches often mute a notification's own vibration, so vibrate() does it instead.
                enableVibration(false)
                setSound(null, null)
            },
        )
        val title = when (settings.language) {
            Language.BOTH -> "${prayer.english} ${prayer.arabic}"
            else -> settings.name(prayer)
        }
        manager.notify(
            0,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_moon)
                .setColor(settings.accent.on(context))
                .setContentTitle(title)
                .setContentText("${settings.time(context, time)}, ${settings.cityText}")
                .setCategory(Notification.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setTimeoutAfter(Duration.ofMinutes(30).toMillis())
                .setContentIntent(
                    PendingIntent.getActivity(
                        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
                .build(),
        )
        vibrate(context, manager)
    }

    private fun vibrate(context: Context, manager: NotificationManager) {
        // Stay quiet in Do Not Disturb, theater and sleep modes.
        if (manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) return
        context.getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 600), -1),
            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
        )
    }

    private val LATE = Duration.ofMinutes(5)
}

/** Redraws the tile and the watch face item. */
fun refreshSurfaces(from: Context) {
    // This binds to a service, which Android forbids with the context a broadcast receiver gets.
    val context = from.applicationContext
    TileService.getUpdater(context).requestUpdate(PrayerTileService::class.java)
    ComplicationDataSourceUpdateRequester
        .create(context, ComponentName(context, PrayerComplicationService::class.java))
        .requestUpdateAll()
}

/** Runs at each prayer, and whenever the watch restarts, updates the app or changes its clock. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_ALERT) {
            // Keeps the watch awake long enough to finish vibrating.
            context.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "prayertimes:alert").acquire(4000)
            Alerts.show(context, intent)
        }
        Alerts.schedule(context)
        refreshSurfaces(context)
    }

    companion object {
        const val ACTION_ALERT = "local.prayertimes.ALERT"
    }
}
