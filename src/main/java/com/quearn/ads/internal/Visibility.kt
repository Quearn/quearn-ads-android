package com.quearn.ads.internal

import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import kotlin.math.min

/**
 * Viewability, measured the way the network counts it: the share of the ad inside the visible rect of its window
 * and the screen (ViewTreeObserver scroll and layout callbacks, plus a light timer while it waits).
 *
 * - impression: the ad is drawn and at least one pixel of it is on screen;
 * - viewable: at least [area] of it (of the screen, for ads larger than the screen) stays on screen for [needMs]
 *   continuously, while its window is visible.
 *
 * Each fires once; the tracker unhooks itself after viewable.
 */
internal class Visibility(
    private val view: View,
    private val area: Float,
    private val needMs: Long,
    private val onImpression: () -> Unit,
    private val onViewable: (Long) -> Unit,
) : View.OnAttachStateChangeListener, ViewTreeObserver.OnScrollChangedListener, ViewTreeObserver.OnGlobalLayoutListener {

    private var observer: ViewTreeObserver? = null
    private var since = 0L
    private var impressed = false
    private var done = false
    private var stopped = false
    private var started = false
    private val tick = Runnable { check(); schedule() }

    fun start() {
        if (started || stopped) return
        started = true
        view.addOnAttachStateChangeListener(this)
        if (view.isAttachedToWindow) onViewAttachedToWindow(view)
    }

    fun stop() {
        if (stopped) return
        stopped = true
        Net.main.removeCallbacks(tick)
        unhook()
        view.removeOnAttachStateChangeListener(this)
    }

    override fun onViewAttachedToWindow(v: View) {
        if (stopped || done) return
        hook()
        check()
        schedule()
    }

    override fun onViewDetachedFromWindow(v: View) {
        since = 0L
        Net.main.removeCallbacks(tick)
        unhook()
    }

    override fun onScrollChanged() {
        check()
    }

    override fun onGlobalLayout() {
        check()
    }

    private fun hook() {
        unhook()
        val o = view.viewTreeObserver
        if (o.isAlive) {
            o.addOnScrollChangedListener(this)
            o.addOnGlobalLayoutListener(this)
            observer = o
        }
    }

    private fun unhook() {
        val o = observer ?: return
        observer = null
        if (o.isAlive) {
            o.removeOnScrollChangedListener(this)
            o.removeOnGlobalLayoutListener(this)
        }
        val current = view.viewTreeObserver
        if (current !== o && current.isAlive) {
            current.removeOnScrollChangedListener(this)
            current.removeOnGlobalLayoutListener(this)
        }
    }

    private fun schedule() {
        Net.main.removeCallbacks(tick)
        if (stopped || done || !view.isAttachedToWindow) return
        // Faster while the clock runs, so the viewable fires close to the moment it qualifies.
        Net.main.postDelayed(tick, if (since > 0L) 100L else 250L)
    }

    private fun check() {
        if (stopped || done) return
        val r = ratioOf(view)
        if (r > 0f && !impressed) {
            impressed = true
            onImpression()
        }
        val now = SystemClock.uptimeMillis()
        if (r >= area) {
            if (since == 0L) since = now
            val ms = now - since
            if (ms >= needMs) {
                done = true
                Net.main.removeCallbacks(tick)
                unhook()
                view.removeOnAttachStateChangeListener(this)
                onViewable(ms)
            }
        } else {
            since = 0L
        }
    }

    companion object {
        private val rect = Rect()

        /** 0 to 1: how much of [view] is on screen now (main thread only). */
        fun ratioOf(view: View): Float {
            if (!view.isAttachedToWindow || !view.isShown || view.windowVisibility != View.VISIBLE) return 0f
            if (view.width <= 0 || view.height <= 0 || view.alpha < 0.1f) return 0f
            if (!view.getGlobalVisibleRect(rect)) return 0f
            val dm = view.resources.displayMetrics
            if (!rect.intersect(0, 0, dm.widthPixels, dm.heightPixels)) return 0f
            val visible = rect.width().toFloat() * rect.height().toFloat()
            val total = view.width.toFloat() * view.height.toFloat()
            val screen = dm.widthPixels.toFloat() * dm.heightPixels.toFloat()
            val base = min(total, screen)
            return if (base <= 0f) 0f else min(1f, visible / base)
        }
    }
}
