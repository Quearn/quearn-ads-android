package com.quearn.ads

import android.app.Activity
import android.content.Context
import com.quearn.ads.internal.Ad
import com.quearn.ads.internal.FullScreen
import com.quearn.ads.internal.Loader
import com.quearn.ads.internal.Net
import com.quearn.ads.internal.Sdk
import com.quearn.ads.internal.Session

/**
 * A full-screen ad for natural pauses (between levels, between two screens). The close button appears within
 * 5 seconds. Full-screen ads keep a gap between them: at least 60 seconds, or the unit's own gap when longer.
 */
class QuearnInterstitial private constructor(
    /** The ad unit this ad was loaded for. */
    val adUnitId: String,
    internal val ad: Ad,
) {
    private var used = false
    private var callback: QuearnFullScreenCallback? = null

    /** A test ad (never earns, never charges). */
    val isTest: Boolean get() = ad.test

    /** Pause and resume your game here: shown, clicked, dismissed, or why it could not show. */
    fun setFullScreenCallback(callback: QuearnFullScreenCallback?) {
        this.callback = callback
    }

    /** Not shown yet and still fresh. */
    fun isReady(): Boolean = !used && !ad.expired()

    /** Shows the ad over [activity]. Each loaded ad shows once. */
    fun show(activity: Activity) {
        Net.onMain { showNow(activity) }
    }

    private fun showNow(activity: Activity) {
        val gap = FullScreen.gapLeftSec(ad.minGapSec)
        val problem = when {
            used -> QuearnAdError.ALREADY_SHOWN
            ad.expired() -> QuearnAdError.EXPIRED
            gap > 0 -> QuearnAdError.CAPPED
            else -> null
        }
        val session = Session(ad, rewarded = false, reward = null, callback = callback, onReward = null)
        val code = problem ?: FullScreen.show(activity, session)
        if (code == null) {
            used = true
            return
        }
        if (code == QuearnAdError.CAPPED) Sdk.info("capped: the next full-screen ad can show in ${gap}s") else Sdk.report(code)
        session.failed(code)
    }

    companion object {
        /** Loads an interstitial for [adUnitId]; [callback] runs on the main thread. */
        @JvmStatic
        fun load(context: Context, adUnitId: String, callback: QuearnLoadCallback<QuearnInterstitial>) {
            Loader.load(context, adUnitId, Loader.Kind.INTERSTITIAL) { ad, code ->
                if (ad != null) callback.onLoaded(QuearnInterstitial(adUnitId.trim(), ad)) else callback.onFailed(code)
            }
        }
    }
}
