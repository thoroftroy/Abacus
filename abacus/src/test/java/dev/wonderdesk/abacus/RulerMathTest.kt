package dev.wonderdesk.abacus

import org.junit.Assert.*
import org.junit.Test

class RulerMathTest {
    private val h = 1.4f

    @Test fun steep_aim_is_accurate() {
        // 1 m away from 1.4 m up: aimed about 54 degrees down; error a few centimetres.
        val e = RulerMath.pointError(h, 1f)
        assertTrue("$e", e in 0.02f..0.06f)
        assertFalse(RulerMath.unreliable(1f, e))
    }

    @Test fun error_grows_fast_towards_the_horizon() {
        val near = RulerMath.pointError(h, 2f)
        val far = RulerMath.pointError(h, 8f)
        assertTrue("$near $far", far > near * 8)
        // 8 m away is under 10 degrees below level: one degree of tilt moves the point most of a metre.
        assertTrue("$far", far > 0.6f)
    }

    @Test fun lengths_get_combined_errors() {
        // A 1 m line from 1.5 m to 2.5 m away.
        val e = RulerMath.lengthError(h, 1f, listOf(1.5f, 2.5f))
        assertTrue("$e", e in 0.04f..0.2f)
        // The same line much further out is not reliable.
        val far = RulerMath.lengthError(h, 1f, listOf(7f, 8f))
        assertTrue(RulerMath.unreliable(1f, far))
    }

    @Test fun height_error_includes_the_typed_height() {
        val e = RulerMath.heightError(h, 2f, 0.3f)
        assertTrue("$e", e >= RulerMath.HEIGHT_ERR)
        assertTrue("$e", e < 0.3f)
    }
}
