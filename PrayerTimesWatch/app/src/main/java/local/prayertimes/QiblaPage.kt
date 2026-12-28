package local.prayertimes

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import java.time.Instant
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/** [heading] is where the top of the screen points, in degrees from true north. */
private data class Compass(val heading: Double, val flat: Boolean, val reliable: Boolean)

/** Points from the chosen city to the Kaaba, so the app never needs to know where the watch is. */
@Composable
fun QiblaPage(settings: Settings) {
    val city = settings.city
    val arabic = settings.language == Language.ARABIC
    fun say(english: String, inArabic: String) = if (arabic) inArabic else english

    if (Qibla.isNear(city.latitude, city.longitude)) {
        ScreenScaffold {
            Message(say("You are in Makkah.\nFace the Kaaba itself.", "أنت في مكة.\nاستقبل الكعبة نفسها."))
        }
        return
    }

    val context = LocalContext.current
    val hasCompass = remember { sensor(context) != null }
    val compass = if (hasCompass) rememberCompass(city) else null
    val target = remember(city) { Qibla.bearing(city.latitude, city.longitude) }
    val turn = compass?.takeIf { it.flat }?.let { Qibla.turn(it.heading, target) }

    // Leaving takes a little more than arriving, so it does not flicker at the edge.
    var facing by remember { mutableStateOf(false) }
    val nowFacing = turn != null && abs(turn) <= if (facing) 8 else 4
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(nowFacing) {
        if (nowFacing) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        facing = nowFacing
    }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val accent = MaterialTheme.colorScheme.primary
    val hint = when {
        !hasCompass -> say("from north", "من الشمال")
        compass == null -> say("Finding north", "جارٍ تحديد الشمال")
        turn == null -> say("Hold it flat", "اجعل الساعة أفقية")
        nowFacing -> say("Facing Qibla", "أنت باتجاه القبلة")
        turn > 0 -> say("Turn right", "استدر يمينًا")
        else -> say("Turn left", "استدر يسارًا")
    }
    // timeText is left out: the top of the dial belongs to the direction you face.
    ScreenScaffold(timeText = {}) {
        Dial(if (hasCompass) compass?.takeIf { it.flat }?.heading else 0.0, target, turn, nowFacing, accent, say("N", "ش"))
        Column(
            Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val family = remember(settings.font) { settings.font.family(context) }
            val size = 15.sp * settings.font.scale
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                for (name in if (settings.language == Language.BOTH) listOf("Qibla", "القبلة") else listOf(say("Qibla", "القبلة"))) {
                    Text(name, Modifier.alignByBaseline().oneLine(size), accent, fontFamily = family, fontSize = size, maxLines = 1)
                }
            }
            val degrees = if (hasCompass) turn?.let { abs(it).roundToInt() } else target.roundToInt()
            Text(degrees?.let { "$it°" } ?: "–", fontSize = 38.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(hint, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (nowFacing) accent else Color.White)
            val small = 13.sp * settings.font.scale
            if (compass?.reliable == false) {
                Text(say("Move it in a figure 8", "حرّكها على شكل 8"), fontSize = 12.sp, color = SOFT)
            } else {
                Text(settings.cityText, Modifier.oneLine(small), SOFT, fontFamily = family, fontSize = small, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Message(text: String) = Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
    Text(text, fontSize = 16.sp, textAlign = TextAlign.Center)
}

/** The dial turns with the world. The mark at the top stays where you face. */
@Composable
private fun Dial(heading: Double?, target: Double, turn: Double?, facing: Boolean, accent: Color, north: String) {
    val measurer = rememberTextMeasurer()
    val letter = remember(north) { measurer.measure(north, TextStyle(Color.White, 14.sp, FontWeight.Bold)) }
    Canvas(Modifier.fillMaxSize()) {
        val rim = size.minDimension / 2 - 5.dp.toPx()
        val line = 4.dp.toPx()
        val box = Offset(center.x - rim, center.y - rim)
        val ring = Size(rim * 2, rim * 2)
        drawCircle(if (facing) accent else Color.White.copy(alpha = 0.18f), rim, style = Stroke(line))
        if (turn != null && !facing) {
            // The way to turn. It shrinks to nothing as you do.
            drawArc(accent, -90f, turn.toFloat(), false, box, ring, style = Stroke(line, cap = StrokeCap.Round))
        }
        if (heading != null) {
            val middle = center.y - rim + 18.dp.toPx()
            for (degrees in 0 until 360 step 15) {
                // The Kaaba and the N each need room.
                if (degrees == 0 || abs(Qibla.turn(degrees.toDouble(), target)) < 12) continue
                val long = degrees % 90 == 0
                rotate((degrees - heading).toFloat()) {
                    val half = (if (long) 5 else 3).dp.toPx()
                    drawLine(
                        Color.White.copy(alpha = if (long) 0.8f else 0.4f), Offset(center.x, middle - half),
                        Offset(center.x, middle + half), 1.5.dp.toPx(), StrokeCap.Round,
                    )
                }
            }
            if (abs(Qibla.turn(0.0, target)) >= 14) {
                rotate(-heading.toFloat()) {
                    drawText(letter, topLeft = Offset(center.x - letter.size.width / 2f, middle - letter.size.height / 2f))
                }
            }
            rotate((target - heading).toFloat()) { kaaba(Offset(center.x, middle), 21.dp.toPx(), accent) }
        }
        val tip = center.y - rim + 7.dp.toPx()
        val top = center.y - rim - 5.dp.toPx()
        val half = 7.dp.toPx()
        drawPath(
            Path().apply { moveTo(center.x - half, top); lineTo(center.x + half, top); lineTo(center.x, tip); close() },
            if (facing) accent else Color.White,
        )
    }
}

private fun DrawScope.kaaba(middle: Offset, side: Float, accent: Color) {
    val corner = Offset(middle.x - side / 2, middle.y - side / 2)
    val round = CornerRadius(side * 0.14f)
    drawRoundRect(Color(0xFF15151A), corner, Size(side, side), round)
    drawRect(accent, Offset(corner.x, corner.y + side * 0.24f), Size(side, side * 0.15f))
    drawRoundRect(accent, corner, Size(side, side), round, style = Stroke(1.5.dp.toPx()))
}

private fun sensor(context: Context): Sensor? =
    context.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

/** The compass while this is on screen, or null until its first reading. */
@Composable
private fun rememberCompass(city: City): Compass? {
    val context = LocalContext.current
    val view = LocalView.current
    var compass by remember { mutableStateOf<Compass?>(null) }
    DisposableEffect(city) {
        val manager = context.getSystemService(SensorManager::class.java)
        // Compasses point to magnetic north, which is a few degrees off true north.
        val declination = GeomagneticField(
            city.latitude.toFloat(), city.longitude.toFloat(), 0f, Instant.now().toEpochMilli(),
        ).declination
        val rotation = FloatArray(9)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // Some watches send more values than this accepts.
                SensorManager.getRotationMatrixFromVector(rotation, event.values.copyOf(4))
                val east = rotation[1].toDouble()
                val north = rotation[4].toDouble()
                // The screen is upside down when the watch is worn with its buttons on the other side.
                val screen = (view.display?.rotation ?: 0) * 90
                val heading = Math.toDegrees(atan2(east, north)) + declination + screen
                val last = compass?.heading ?: heading
                compass = Compass(
                    heading = last + Qibla.turn(last, heading) * 0.3, // Calms a trembling hand.
                    // With the top of the screen pointing up or down, it has no direction.
                    flat = hypot(east, north) > 0.5,
                    reliable = event.accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM,
                )
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor(context), SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
    return compass
}

private val SOFT = Color(0xFFC4C7CC)
