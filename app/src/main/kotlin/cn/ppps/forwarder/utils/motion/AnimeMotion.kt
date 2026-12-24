package cn.ppps.forwarder.utils.motion

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import cn.ppps.forwarder.R
import cn.ppps.forwarder.utils.motion.AnimeStagger.StaggerFrom
import kotlin.math.max

/**
 * Lightweight Android motion system inspired by Anime.js v4:
 * physics springs, exponential easings, stagger orchestration, and timelines.
 *
 * Uses only GPU-friendly view properties (`alpha`, `translationX`, `translationY`,
 * `scaleX`, `scaleY`) and respects system reduced-motion settings automatically.
 */
object AnimeMotion {

    /** Returns false when the user disables animations in system accessibility/developer settings. */
    fun isMotionEnabled(context: Context?): Boolean {
        if (context == null) return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled()) {
                return false
            }
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale > 0f
        } catch (t: Throwable) {
            true
        }
    }

    /** Cancel running property animations and restore neutral GPU transform state. */
    fun resetViewState(view: View) {
        view.animate().cancel()
        view.alpha = 1f
        view.scaleX = 1f
        view.scaleY = 1f
        view.translationX = 0f
        view.translationY = 0f
    }

    /** Attach a tactile spring press response without consuming click events. */
    @SuppressLint("ClickableViewAccessibility")
    fun attachSpringPress(view: View, pressedScale: Float = 0.96f) {
        if (view.getTag(R.id.tag_anime_press_attached) == true) return
        view.setTag(R.id.tag_anime_press_attached, true)
        view.setOnTouchListener { v, event ->
            if (!isMotionEnabled(v.context) || !v.isEnabled) return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(pressedScale)
                        .scaleY(pressedScale)
                        .setDuration(90L)
                        .setInterpolator(AnimeEases.outExpo)
                        .start()
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(AnimeSpring.SNAPPY.settlingDurationMs)
                        .setInterpolator(AnimeSpring.SNAPPY)
                        .start()
                }
            }
            false
        }
    }

    /** Spring-pop feedback when selecting a bottom navigation tab. */
    fun animateTabSelection(tabView: View) {
        if (!isMotionEnabled(tabView.context)) {
            resetViewState(tabView)
            return
        }
        val offsetY = dp(tabView.context, 4f)
        tabView.animate().cancel()
        tabView.scaleX = 0.88f
        tabView.scaleY = 0.88f
        tabView.translationY = offsetY
        tabView.animate()
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(AnimeSpring.SNAPPY.settlingDurationMs)
            .setInterpolator(AnimeSpring.SNAPPY)
            .start()
    }

    /** Directional slide + fade enter when switching between main tabs. */
    fun animatePageEnter(container: View, direction: Int) {
        if (!isMotionEnabled(container.context)) {
            resetViewState(container)
            return
        }
        val sign = if (direction >= 0) 1f else -1f
        container.animate().cancel()
        container.alpha = 0.15f
        container.translationX = dp(container.context, 18f) * sign
        container.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(240L)
            .setInterpolator(AnimeEases.outExpo)
            .start()
    }

    /** Staggered spring entrance across a collection of views (drawer, sheets, forms). */
    fun staggerEnter(
        views: List<View>,
        fromYDp: Float = 16f,
        fromXDp: Float = 0f,
        fromScale: Float = 0.97f,
        stepMs: Long = 36L,
        from: StaggerFrom = StaggerFrom.FIRST,
        maxTotalMs: Long = 260L,
        spring: AnimeSpring = AnimeSpring.SMOOTH,
    ) {
        if (views.isEmpty()) return
        val enabled = isMotionEnabled(views.first().context)
        val count = views.size
        views.forEachIndexed { index, view ->
            view.animate().cancel()
            if (!enabled) {
                resetViewState(view)
                return@forEachIndexed
            }
            val delay = AnimeStagger.delayMs(
                index = index,
                count = count,
                stepMs = stepMs,
                from = from,
                maxTotalMs = maxTotalMs,
                ease = { AnimeEases.outCubic.eval(it) }
            )
            view.alpha = 0f
            view.translationX = dp(view.context, fromXDp)
            view.translationY = dp(view.context, fromYDp)
            view.scaleX = fromScale
            view.scaleY = fromScale
            view.animate()
                .alpha(1f)
                .translationX(0f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(delay)
                .setDuration(spring.settlingDurationMs)
                .setInterpolator(spring)
                .start()
        }
    }

    /** Smoothly reveal or hide conditional form sections. */
    fun animateReveal(view: View, visible: Boolean) {
        val targetVis = if (visible) View.VISIBLE else View.GONE
        if (!isMotionEnabled(view.context)) {
            view.animate().cancel()
            view.visibility = targetVis
            resetViewState(view)
            return
        }
        if (visible) {
            if (view.visibility == View.VISIBLE && view.alpha >= 0.99f) return
            view.animate().cancel()
            view.visibility = View.VISIBLE
            view.alpha = 0f
            view.translationY = -dp(view.context, 10f)
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(AnimeSpring.GENTLE.settlingDurationMs)
                .setInterpolator(AnimeSpring.GENTLE)
                .setListener(null)
                .start()
        } else {
            if (view.visibility == View.GONE) return
            view.animate().cancel()
            view.animate()
                .alpha(0f)
                .translationY(-dp(view.context, 6f))
                .setDuration(150L)
                .setInterpolator(AnimeEases.outCubic)
                .setListener(object : AnimatorListenerAdapter() {
                    private var cancelled = false

                    override fun onAnimationCancel(animation: Animator) {
                        cancelled = true
                    }

                    override fun onAnimationEnd(animation: Animator) {
                        view.animate().setListener(null)
                        if (!cancelled) {
                            view.visibility = View.GONE
                            resetViewState(view)
                        }
                    }
                })
                .start()
        }
    }

    internal fun dp(context: Context, value: Float): Float {
        return value * context.resources.displayMetrics.density
    }

    /**
     * Minimal timeline orchestrator modeled after Anime.js v4 `createTimeline()`.
     * Supports relative overlap offsets (negative values start before the previous step ends).
     */
    class AnimeTimeline {
        private val entries = mutableListOf<Pair<Animator, Long>>()
        private var currentCursorMs = 0L
        private var runningSet: AnimatorSet? = null

        fun add(animator: Animator, offsetMs: Long = 0L): AnimeTimeline {
            val startAt = max(0L, currentCursorMs + offsetMs)
            animator.startDelay = startAt
            entries.add(animator to startAt)
            currentCursorMs = startAt + max(0L, animator.duration)
            return this
        }

        fun start() {
            cancel()
            if (entries.isEmpty()) return
            runningSet = AnimatorSet().apply {
                playTogether(entries.map { it.first })
                start()
            }
        }

        fun cancel() {
            runningSet?.cancel()
            runningSet = null
        }
    }

    /**
     * First-viewport stagger entrance controller for PagingDataAdapter / RecyclerView.
     * Prevents scroll-recycle flicker by animating each position at most once per [reset].
     */
    class ListStaggerController(
        private val maxAnimatedPosition: Int = 8,
        private val stepMs: Long = 32L,
        private val spring: AnimeSpring = AnimeSpring.SMOOTH,
    ) {
        private var lastAnimatedPosition = -1

        /** Re-arm the first-screen stagger sequence (call on tab change or pull-to-refresh). */
        fun reset() {
            lastAnimatedPosition = -1
        }

        fun onBind(itemView: View, position: Int) {
            if (position < 0 || position > maxAnimatedPosition || position <= lastAnimatedPosition) {
                resetViewState(itemView)
                return
            }
            if (!isMotionEnabled(itemView.context)) {
                resetViewState(itemView)
                lastAnimatedPosition = position
                return
            }
            lastAnimatedPosition = position
            val delay = AnimeStagger.delayMs(
                index = position,
                count = maxAnimatedPosition + 1,
                stepMs = stepMs,
                from = StaggerFrom.FIRST,
                maxTotalMs = 240L,
                ease = { AnimeEases.outCubic.eval(it) }
            )
            itemView.animate().cancel()
            itemView.alpha = 0f
            itemView.translationY = dp(itemView.context, 18f)
            itemView.scaleX = 0.98f
            itemView.scaleY = 0.98f
            itemView.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(delay)
                .setDuration(spring.settlingDurationMs)
                .setInterpolator(spring)
                .start()
        }

        /** Always clear pending transforms when a ViewHolder detaches for recycling. */
        fun clear(itemView: View) {
            resetViewState(itemView)
        }
    }
}
