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
 * A rewarded ad: the player chooses to watch, and earns [reward] after it has played for the unit's time. The
 * reward is confirmed by quearn.com before your listener runs, once per ad. Leaving early asks first, and gives
 * nothing.
 */
class QuearnRewarded private constructor(
    /** The ad unit this ad was loaded for. */
    val adUnitId: String,
    internal val ad: Ad,
) {
    private var used = false
    private var callback: QuearnFullScreenCallback? = null

    /** What this ad gives, from the ad unit's settings: show it on your "Watch to earn" button. */
    val reward: QuearnReward = QuearnReward(
        if (ad.rewardAmount > 0) ad.rewardAmount else 1,
        ad.rewardLabel.ifEmpty { "reward" },
    )

    /** A test ad (never earns, never charges; the reward listener still runs so you can test the flow). */
    val isTest: Boolean get() = ad.test

    fun setFullScreenCallback(callback: QuearnFullScreenCallback?) {
        this.callback = callback
    }

    /** Not shown yet and still fresh. */
    fun isReady(): Boolean = !used && !ad.expired()

    /** Shows the ad over [activity]; [listener] runs once when the reward is earned and confirmed. */
    fun show(activity: Activity, listener: QuearnRewardListener) {
        Net.onMain { showNow(activity, listener) }
    }

    private fun showNow(activity: Activity, listener: QuearnRewardListener) {
        val problem = when {
            used -> QuearnAdError.ALREADY_SHOWN
            ad.expired() -> QuearnAdError.EXPIRED
            else -> null
        }
        val session = Session(ad, rewarded = true, reward = reward, callback = callback, onReward = listener)
        val code = problem ?: FullScreen.show(activity, session)
        if (code == null) {
            used = true
            return
        }
        Sdk.report(code)
        session.failed(code)
    }

    companion object {
        /** Loads a rewarded ad for [adUnitId]; [callback] runs on the main thread. */
        @JvmStatic
        fun load(context: Context, adUnitId: String, callback: QuearnLoadCallback<QuearnRewarded>) {
            Loader.load(context, adUnitId, Loader.Kind.REWARDED) { ad, code ->
                if (ad != null) callback.onLoaded(QuearnRewarded(adUnitId.trim(), ad)) else callback.onFailed(code)
            }
        }
    }
}
