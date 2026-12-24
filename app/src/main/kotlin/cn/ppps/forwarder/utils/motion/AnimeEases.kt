package cn.ppps.forwarder.utils.motion

import android.animation.TimeInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin easing curves inspired by Anime.js v4 (`eases`).
 *
 * Each curve implements [TimeInterpolator] for Android animators and also
 * exposes [eval] so unit tests can verify exact mathematical behavior on JVM.
 */
object AnimeEases {

    abstract class Curve : TimeInterpolator {
        abstract fun eval(t: Float): Float

        override fun getInterpolation(input: Float): Float {
            return eval(input.coerceIn(0f, 1f))
        }
    }

    /** Anime.js v4 `outExpo`: fast launch with a silky exponential settle. */
    val outExpo: Curve = object : Curve() {
        override fun eval(t: Float): Float {
            if (t <= 0f) return 0f
            if (t >= 1f) return 1f
            return 1f - 2.0.pow((-10.0 * t)).toFloat()
        }
    }

    /** Anime.js v4 `inOutExpo`: symmetric dramatic ease. */
    val inOutExpo: Curve = object : Curve() {
        override fun eval(t: Float): Float {
            if (t <= 0f) return 0f
            if (t >= 1f) return 1f
            return if (t < 0.5f) {
                (2.0.pow((20.0 * t - 10.0)) / 2.0).toFloat()
            } else {
                ((2.0 - 2.0.pow((-20.0 * t + 10.0))) / 2.0).toFloat()
            }
        }
    }

    /** Anime.js v4 `outCubic`. */
    val outCubic: Curve = object : Curve() {
        override fun eval(t: Float): Float {
            if (t <= 0f) return 0f
            if (t >= 1f) return 1f
            val inv = 1f - t
            return 1f - inv * inv * inv
        }
    }

    /** Anime.js v4 `inOutCubic`. */
    val inOutCubic: Curve = object : Curve() {
        override fun eval(t: Float): Float {
            if (t <= 0f) return 0f
            if (t >= 1f) return 1f
            return if (t < 0.5f) {
                4f * t * t * t
            } else {
                val p = -2f * t + 2f
                1f - (p * p * p) / 2f
            }
        }
    }

    /** Anime.js v4 `outQuart`. */
    val outQuart: Curve = object : Curve() {
        override fun eval(t: Float): Float {
            if (t <= 0f) return 0f
            if (t >= 1f) return 1f
            val inv = 1f - t
            return 1f - inv * inv * inv * inv
        }
    }

    /** Anime.js v4 `outBack(overshoot)`. */
    fun outBack(overshoot: Float = 1.70158f): Curve = object : Curve() {
        private val c1 = overshoot
        private val c3 = c1 + 1f

        override fun eval(t: Float): Float {
            if (t <= 0f) return 0f
            if (t >= 1f) return 1f
            val p = t - 1f
            return 1f + c3 * p * p * p + c1 * p * p
        }
    }
}

/**
 * Analytic damped harmonic oscillator solver modeled after Anime.js v4 `spring()`.
 *
 * Supports both perceived parameters (`bounce`, `durationMs` — following the
 * SwiftUI/Anime.js v4 conversion model) and direct physical parameters
 * (`mass`, `stiffness`, `damping`, `velocity`).
 */
class AnimeSpring private constructor(
    val mass: Double,
    val stiffness: Double,
    val damping: Double,
    val initialVelocity: Double,
    val settlingDurationMs: Long,
) : TimeInterpolator {

    val dampingRatio: Double = damping / (2.0 * sqrt(stiffness * mass))
    private val omega0: Double = sqrt(stiffness / mass)
    private val settlingDurationSec: Double = settlingDurationMs / 1000.0

    /**
     * Evaluate normalized displacement progress from 0 toward 1 at time [t] in [0, 1].
     * Guarantees exact endpoints `eval(0f) == 0f` and `eval(1f) == 1f`.
     */
    fun eval(t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val time = t.toDouble() * settlingDurationSec
        val value = evalAtSeconds(time)
        return if (value.isFinite()) value.toFloat() else 1f
    }

    override fun getInterpolation(input: Float): Float = eval(input)

    private fun evalAtSeconds(t: Double): Double {
        // Displacement x(t) relative to target 1.0, starting from x(0) = -1.0, v(0) = initialVelocity.
        val x0 = -1.0
        val v0 = initialVelocity
        val displacement = when {
            dampingRatio < 1.0 - 1e-6 -> {
                // Underdamped: natural overshoot & oscillation.
                val omegaD = omega0 * sqrt(1.0 - dampingRatio * dampingRatio)
                val decay = exp(-dampingRatio * omega0 * t)
                val a = x0
                val b = (v0 + dampingRatio * omega0 * x0) / omegaD
                decay * (a * cos(omegaD * t) + b * sin(omegaD * t))
            }

            dampingRatio <= 1.0 + 1e-6 -> {
                // Critically damped: fastest settle without overshoot.
                val decay = exp(-omega0 * t)
                val a = x0
                val b = v0 + omega0 * x0
                decay * (a + b * t)
            }

            else -> {
                // Overdamped: smooth monotonic decay without overshoot.
                val root = sqrt(dampingRatio * dampingRatio - 1.0)
                val r1 = -omega0 * (dampingRatio - root)
                val r2 = -omega0 * (dampingRatio + root)
                val c1 = (v0 - r2 * x0) / (r1 - r2)
                val c2 = x0 - c1
                c1 * exp(r1 * t) + c2 * exp(r2 * t)
            }
        }
        return 1.0 + displacement
    }

    companion object {
        private const val REST_THRESHOLD = 0.002
        private const val MIN_DURATION_MS = 120L
        private const val MAX_DURATION_MS = 1800L

        /** Quick tactile rebound for buttons, icons, and tab selection. */
        val SNAPPY: AnimeSpring by lazy { fromPerceived(bounce = 0.24f, durationMs = 300L) }

        /** Balanced spring for cards, drawers, and staggered reveals. */
        val SMOOTH: AnimeSpring by lazy { fromPerceived(bounce = 0.10f, durationMs = 360L) }

        /** Critically damped spring for form reveals without bounce. */
        val GENTLE: AnimeSpring by lazy { fromPerceived(bounce = 0f, durationMs = 320L) }

        /**
         * Build a spring using Anime.js v4 / SwiftUI perceived controls.
         * @param bounce clamped to `[-0.95f, 0.95f]`; positive values bounce, 0 is critical, negative is overdamped.
         * @param durationMs perceived duration clamped to `[50L, 5000L]`.
         */
        fun fromPerceived(
            bounce: Float = 0.22f,
            durationMs: Long = 350L,
            velocity: Float = 0f,
        ): AnimeSpring {
            val clampedBounce = bounce.coerceIn(-0.95f, 0.95f).toDouble()
            val perceptualSec = durationMs.coerceIn(50L, 5000L) / 1000.0
            val mass = 1.0
            val omega = (2.0 * PI) / perceptualSec
            val stiffness = omega * omega
            val dampingRatio = if (clampedBounce >= 0.0) {
                1.0 - clampedBounce
            } else {
                1.0 / (1.0 + clampedBounce)
            }
            val damping = 2.0 * dampingRatio * sqrt(stiffness * mass)
            return build(mass, stiffness, damping, velocity.toDouble())
        }

        /** Build a spring directly from mechanical parameters. */
        fun fromPhysics(
            mass: Float = 1f,
            stiffness: Float = 320f,
            damping: Float = 24f,
            velocity: Float = 0f,
        ): AnimeSpring {
            val safeMass = max(0.05f, mass).toDouble()
            val safeStiffness = max(1f, stiffness).toDouble()
            val safeDamping = max(0.1f, damping).toDouble()
            return build(safeMass, safeStiffness, safeDamping, velocity.toDouble())
        }

        private fun build(
            mass: Double,
            stiffness: Double,
            damping: Double,
            velocity: Double,
        ): AnimeSpring {
            val settlingMs = computeSettlingDurationMs(mass, stiffness, damping, velocity)
            return AnimeSpring(mass, stiffness, damping, velocity, settlingMs)
        }

        private fun computeSettlingDurationMs(
            mass: Double,
            stiffness: Double,
            damping: Double,
            velocity: Double,
        ): Long {
            val omega0 = sqrt(stiffness / mass)
            val zeta = damping / (2.0 * sqrt(stiffness * mass))
            val probe = AnimeSpring(mass, stiffness, damping, velocity, 2000L)
            val maxSec = 2.5
            val step = 0.005
            var lastActive = 0.0
            var t = 0.0
            while (t <= maxSec) {
                val dist = abs(probe.evalAtSeconds(t) - 1.0)
                if (dist > REST_THRESHOLD) {
                    lastActive = t
                }
                t += step
            }
            // Add a tiny envelope guard for lightly damped springs.
            val envelopeSec = if (zeta in 0.05..0.99) {
                min(maxSec, (6.2 / (zeta * omega0)))
            } else {
                lastActive
            }
            val chosenSec = max(lastActive, envelopeSec * 0.85)
            val ms = (chosenSec * 1000.0).toLong()
            return ms.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        }
    }
}
