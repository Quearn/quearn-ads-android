package com.quearn.ads.internal

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.quearn.ads.QuearnAdActivity
import com.quearn.ads.QuearnAdError
import com.quearn.ads.QuearnFullScreenCallback
import com.quearn.ads.QuearnReward
import com.quearn.ads.QuearnRewardListener

/** One full-screen showing: the ad, what the app asked to hear about, and whether it has ended. */
internal class Session(
    val ad: Ad,
    val rewarded: Boolean,
    val reward: QuearnReward?,
    private val callback: QuearnFullScreenCallback?,
    private val onReward: QuearnRewardListener?,
) {
    var id = 0
    var started = false
        private set
    private var ended = false

    fun begin() {
        if (started) return
        started = true
        guard { callback?.onShown() }
    }

    fun clicked() {
        guard { callback?.onClicked() }
    }

    fun earned() {
        val r = reward ?: return
        guard { onReward?.onUserEarnedReward(r) }
    }

    fun ended() {
        if (ended) return
        ended = true
        FullScreen.release(this)
        guard { callback?.onDismissed() }
    }

    fun failed(code: String) {
        guard { callback?.onFailedToShow(code) }
    }

    /** An exception in the app's callback is logged with its stack, not thrown through the ad screen. */
    private fun guard(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Log.w(Sdk.TAG, QuearnAdError.CALLBACK_ERROR + ": " + Sdk.hint(QuearnAdError.CALLBACK_ERROR), t)
        }
    }
}

/** Starts the full-screen player and keeps the gap between two full-screen ads (main thread only). */
internal object FullScreen {
    const val EXTRA = "com.quearn.ads.session"

    private val sessions = HashMap<Int, Session>()
    private var next = 1
    private var active: Session? = null
    private var lastEndedAt = 0L

    /** Seconds until the next interstitial may show: at least 60, and the unit's own gap (180 when unset). */
    fun gapLeftSec(minGapSec: Int): Int {
        if (lastEndedAt == 0L) return 0
        val need = maxOf(60, if (minGapSec > 0) minGapSec else 180)
        val passed = ((SystemClock.elapsedRealtime() - lastEndedAt) / 1000L).toInt()
        return maxOf(0, need - passed)
    }

    /** Opens the player; returns null when it started, or the reason it could not. */
    fun show(activity: Activity, s: Session): String? {
        if (active != null) return QuearnAdError.ALREADY_SHOWING
        if (activity.isFinishing || activity.isDestroyed) return QuearnAdError.ACTIVITY_FINISHING
        val id = next++
        s.id = id
        sessions[id] = s
        active = s
        try {
            activity.startActivity(Intent(activity, QuearnAdActivity::class.java).putExtra(EXTRA, id))
        } catch (t: Throwable) {
            sessions.remove(id)
            active = null
            Log.w(Sdk.TAG, "internal_error: the ad screen could not open (is the app's manifest merged?)", t)
            return QuearnAdError.INTERNAL_ERROR
        }
        // The screen never appeared (the app moved on before it could): free the slot so later ads can show.
        Net.main.postDelayed({
            if (!s.started && active === s) {
                sessions.remove(id)
                active = null
                s.failed(QuearnAdError.ACTIVITY_FINISHING)
            }
        }, 5000L)
        return null
    }

    fun find(id: Int): Session? = sessions[id]

    fun release(s: Session) {
        sessions.remove(s.id)
        if (active === s) active = null
        lastEndedAt = SystemClock.elapsedRealtime()
    }
}
