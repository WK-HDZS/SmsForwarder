package cn.ppps.forwarder.utils.motion

import cn.ppps.forwarder.utils.motion.AnimeStagger.StaggerFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeMotionMathTest {

    @Test
    fun `perceived spring has exact endpoints and finite values`() {
        val spring = AnimeSpring.fromPerceived(bounce = 0.25f, durationMs = 320L)
        assertEquals(0f, spring.eval(0f), 1e-5f)
        assertEquals(1f, spring.eval(1f), 1e-5f)
        for (i in 0..50) {
            val v = spring.eval(i / 50f)
            assertTrue("Expected finite value at step $i, got $v", v.isFinite())
        }
        assertTrue(spring.settlingDurationMs in 120L..1800L)
    }

    @Test
    fun `underdamped spring overshoots above 1`() {
        val spring = AnimeSpring.fromPerceived(bounce = 0.45f, durationMs = 360L)
        val maxVal = (0..200).maxOf { spring.eval(it / 200f) }
        assertTrue("Expected underdamped overshoot > 1.0, got $maxVal", maxVal > 1.02f)
    }

    @Test
    fun `overdamped and critical springs do not overshoot`() {
        val critical = AnimeSpring.fromPerceived(bounce = 0f, durationMs = 320L)
        val overdamped = AnimeSpring.fromPerceived(bounce = -0.5f, durationMs = 320L)

        var prevCrit = -1f
        var prevOver = -1f
        for (i in 0..200) {
            val t = i / 200f
            val vc = critical.eval(t)
            val vo = overdamped.eval(t)
            assertTrue("Critical spring overshot at t=$t: $vc", vc <= 1.001f)
            assertTrue("Overdamped spring overshot at t=$t: $vo", vo <= 1.001f)
            assertTrue("Critical spring not monotonic at t=$t: $prevCrit -> $vc", vc + 1e-4f >= prevCrit)
            assertTrue("Overdamped spring not monotonic at t=$t: $prevOver -> $vo", vo + 1e-4f >= prevOver)
            prevCrit = vc
            prevOver = vo
        }
    }

    @Test
    fun `physics spring respects parameters and clamps extremes`() {
        val normal = AnimeSpring.fromPhysics(mass = 1f, stiffness = 300f, damping = 18f)
        assertEquals(0f, normal.eval(0f), 1e-5f)
        assertEquals(1f, normal.eval(1f), 1e-5f)
        assertTrue(normal.dampingRatio < 1.0)

        val extreme = AnimeSpring.fromPhysics(mass = 0f, stiffness = -10f, damping = 0f)
        assertTrue(extreme.eval(0.5f).isFinite())
        assertTrue(extreme.settlingDurationMs in 120L..1800L)

        val extremePerceived = AnimeSpring.fromPerceived(bounce = 99f, durationMs = -50L)
        assertTrue(extremePerceived.eval(0.5f).isFinite())
        assertEquals(1f, extremePerceived.eval(1f), 1e-5f)
    }

    @Test
    fun `eases satisfy endpoints and outBack overshoots`() {
        val curves = listOf(
            AnimeEases.outExpo,
            AnimeEases.inOutExpo,
            AnimeEases.outCubic,
            AnimeEases.inOutCubic,
            AnimeEases.outQuart,
            AnimeEases.outBack(),
        )
        curves.forEach { curve ->
            assertEquals(0f, curve.eval(0f), 1e-4f)
            assertEquals(1f, curve.eval(1f), 1e-4f)
            assertTrue(curve.eval(0.5f).isFinite())
        }
        assertTrue(AnimeEases.outExpo.eval(0.5f) > 0.9f)
        val backPeak = (0..100).maxOf { AnimeEases.outBack().eval(it / 100f) }
        assertTrue("Expected outBack peak > 1.0, got $backPeak", backPeak > 1.05f)
    }

    @Test
    fun `stagger handles FIRST LAST and CENTER`() {
        val first = (0..4).map { AnimeStagger.delayMs(it, 5, stepMs = 40L, from = StaggerFrom.FIRST, maxTotalMs = 500L) }
        assertEquals(listOf(0L, 40L, 80L, 120L, 160L), first)

        val last = (0..4).map { AnimeStagger.delayMs(it, 5, stepMs = 40L, from = StaggerFrom.LAST, maxTotalMs = 500L) }
        assertEquals(listOf(160L, 120L, 80L, 40L, 0L), last)

        val center = (0..4).map { AnimeStagger.delayMs(it, 5, stepMs = 40L, from = StaggerFrom.CENTER, maxTotalMs = 500L) }
        assertEquals(listOf(80L, 40L, 0L, 40L, 80L), center)
    }

    @Test
    fun `stagger caps total duration and supports easing`() {
        val maxDelay = (0..29).maxOf {
            AnimeStagger.delayMs(it, 30, stepMs = 50L, from = StaggerFrom.FIRST, maxTotalMs = 240L)
        }
        assertTrue("Expected max delay <= 240ms, got $maxDelay", maxDelay <= 240L)

        val eased = AnimeStagger.delayMs(
            index = 2,
            count = 5,
            stepMs = 40L,
            from = StaggerFrom.FIRST,
            maxTotalMs = 500L,
            ease = { AnimeEases.outCubic.eval(it) }
        )
        // outCubic(0.5) = 0.875 > 0.5 -> delay should exceed linear 80ms
        assertTrue("Expected eased delay > 80ms, got $eased", eased > 80L)
    }

    @Test
    fun `stagger returns zero for single or non-positive inputs`() {
        assertEquals(0L, AnimeStagger.delayMs(0, 1, stepMs = 50L))
        assertEquals(0L, AnimeStagger.delayMs(3, 5, stepMs = 0L))
        assertEquals(0L, AnimeStagger.delayMs(3, 5, stepMs = 40L, maxTotalMs = 0L))
    }
}
