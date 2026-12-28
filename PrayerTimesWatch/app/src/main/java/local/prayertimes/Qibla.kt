package local.prayertimes

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

/** The direction of the Kaaba, along the shortest way over the globe. */
object Qibla {
    private const val LATITUDE = 21.4225
    private const val LONGITUDE = 39.8262

    /** Degrees clockwise from true north, from 0 up to 360. */
    fun bearing(latitude: Double, longitude: Double): Double {
        val from = latitude * PI / 180
        val to = LATITUDE * PI / 180
        val east = (LONGITUDE - longitude) * PI / 180
        val degrees = atan2(sin(east), cos(from) * tan(to) - sin(from) * cos(east)) * 180 / PI
        return (degrees + 360) % 360
    }

    /** So close that a direction from the middle of the city says nothing about where someone stands in it. */
    fun isNear(latitude: Double, longitude: Double): Boolean {
        val north = (latitude - LATITUDE) * 111
        val east = (longitude - LONGITUDE) * 111 * cos(latitude * PI / 180)
        return hypot(north, east) < 20
    }

    /** How far to turn from [heading] to [target], from -180 (left) to 180 (right). */
    fun turn(heading: Double, target: Double): Double = ((target - heading) % 360 + 540) % 360 - 180
}
