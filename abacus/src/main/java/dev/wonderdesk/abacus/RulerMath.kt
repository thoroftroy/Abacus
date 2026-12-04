package dev.wonderdesk.abacus

import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How sure the camera ruler can be. A floor point is found from the phone's height h and how far below level it aims (angle a):
 * distance d = h / tan(a). Two things are never exact: the phone's tilt (the motion sensor is good to about a degree) and the
 * height you typed (a few centimetres). Near the horizon a one degree slip moves the point a long way, so the error grows fast.
 */
object RulerMath {
    /** Typical tilt error of the phone's motion sensor, in radians (about 1 degree). */
    const val ANGLE_ERR = 0.01745f
    /** Typical error in the height the phone is held at, in metres. */
    const val HEIGHT_ERR = 0.03f
    /** Beyond this relative error a result is not shown as a number. */
    const val MAX_REL = 0.25f

    /** Angle below level of a floor point [d] metres away for a phone [h] metres up. */
    fun depression(h: Float, d: Float): Float = atan(h / d.coerceAtLeast(1e-4f))

    /** Error (one standard deviation, metres) in the distance to a floor point [d] metres away. */
    fun pointError(h: Float, d: Float): Float {
        val a = depression(h, d)
        val fromAngle = h * ANGLE_ERR / (sin(a) * sin(a))   // d(h/tan a)/da = -h/sin²a
        val fromHeight = d * HEIGHT_ERR / h                  // d scales with h
        return hypot(fromAngle, fromHeight)
    }

    /**
     * Error in a length that runs along floor points at distances [ds] from the phone (each segment end counts once).
     * The height error scales every length the same way; the angle errors of the points are independent.
     */
    fun lengthError(h: Float, length: Float, ds: List<Float>): Float {
        val heightPart = length * HEIGHT_ERR / h
        var angle2 = 0f
        for (d in ds) { val a = depression(h, d); val e = h * ANGLE_ERR / (sin(a) * sin(a)); angle2 += e * e }
        // A point lies in at most two segments, and only its error along each segment counts: about half of it on average.
        return sqrt(heightPart * heightPart + angle2 / 2f)
    }

    /** Error in the height of something whose base is [d] metres away, measured by aiming at its top [elev] radians above (or below) level. */
    fun heightError(h: Float, d: Float, elev: Float): Float {
        val c = cos(elev)
        val t = kotlin.math.tan(elev)
        val fromDistance = t * pointError(h, d)
        val fromTopAngle = d * ANGLE_ERR / (c * c)
        return sqrt(fromDistance * fromDistance + fromTopAngle * fromTopAngle + HEIGHT_ERR * HEIGHT_ERR)
    }

    /** True when the error is too big next to the value for the number to mean anything. */
    fun unreliable(value: Float, err: Float) = value <= 0f || err / value > MAX_REL
}
