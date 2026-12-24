package cn.ppps.forwarder.utils.motion

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin stagger delay calculator modeled after Anime.js v4 `stagger()`.
 */
object AnimeStagger {

    enum class StaggerFrom {
        FIRST,
        LAST,
        CENTER,
    }

    /**
     * Compute the start delay in milliseconds for item [index] among [count] items.
     *
     * Total delay span is capped by [maxTotalMs] so longer lists never feel sluggish.
     */
    fun delayMs(
        index: Int,
        count: Int,
        stepMs: Long = 36L,
        from: StaggerFrom = StaggerFrom.FIRST,
        maxTotalMs: Long = 260L,
        ease: ((Float) -> Float)? = null,
    ): Long {
        if (count <= 1 || stepMs <= 0L || maxTotalMs <= 0L) return 0L
        val safeIndex = index.coerceIn(0, count - 1)
        val rawDistance = when (from) {
            StaggerFrom.FIRST -> safeIndex.toFloat()
            StaggerFrom.LAST -> (count - 1 - safeIndex).toFloat()
            StaggerFrom.CENTER -> {
                val center = (count - 1) / 2f
                abs(safeIndex - center)
            }
        }
        val maxDistance = when (from) {
            StaggerFrom.FIRST, StaggerFrom.LAST -> (count - 1).toFloat()
            StaggerFrom.CENTER -> (count - 1) / 2f
        }.coerceAtLeast(1f)

        val naturalSpan = min(maxTotalMs.toFloat(), maxDistance * stepMs.toFloat())
        val normalized = (rawDistance / maxDistance).coerceIn(0f, 1f)
        val mapped = if (ease != null) ease(normalized).coerceIn(0f, 1f) else normalized
        return max(0L, (mapped * naturalSpan).toLong())
    }
}
