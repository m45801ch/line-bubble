package com.example.service

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

object BubbleSwipePhysics {
    // Tight, tense spring feel: compact displacement during drag and crisp bouncy snap-back on release
    const val MAX_PULL_DP = 11f
    const val PULL_INITIAL_SLOPE = 0.18f
    const val SPRING_DAMPING_RATIO = 0.45f
    const val SPRING_STIFFNESS = 2600f
    const val SPRING_DURATION_MS = 260L

    /**
     * Converts raw finger drag delta into a tightly resisted bubble displacement.
     * Hyperbolic resistance gives taut tension right away while keeping pull distance short.
     */
    fun computeTightPullOffsetPx(deltaPx: Float, density: Float): Float {
        if (deltaPx == 0f || density <= 0f) return 0f
        val maxPullPx = MAX_PULL_DP * density
        val linear = deltaPx * PULL_INITIAL_SLOPE
        return linear / (1f + abs(linear) / maxPullPx)
    }

    /**
     * Exact underdamped harmonic spring decay curve matching Compose's spring(dampingRatio, stiffness).
     * Starts at 1f (fraction=0f), overshoots past 0f for a firm bounce, and settles at 0f (fraction=1f).
     */
    fun underdampedSpringDecay(fraction: Float): Float {
        val u = fraction.coerceIn(0f, 1f)
        if (u >= 1f) return 0f
        val durationSec = SPRING_DURATION_MS / 1000f
        val t = u * durationSec
        val omegaN = sqrt(SPRING_STIFFNESS)
        val zeta = SPRING_DAMPING_RATIO
        val sqrtTerm = sqrt(1f - zeta * zeta)
        val omegaD = omegaN * sqrtTerm
        val envelope = exp((-zeta * omegaN * t).toDouble()).toFloat()
        val oscillation = (
            cos((omegaD * t).toDouble()) +
                (zeta / sqrtTerm) * sin((omegaD * t).toDouble())
            ).toFloat()
        val endTaper = if (u > 0.95f) (1f - u) / 0.05f else 1f
        return envelope * oscillation * endTaper
    }
}
