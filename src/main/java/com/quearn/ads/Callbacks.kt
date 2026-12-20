package com.quearn.ads

/** The result of loading an ad. Both methods run on the main thread. */
interface QuearnLoadCallback<T> {
    fun onLoaded(ad: T)

    /** [reason] is a code from [QuearnAdError] or the serve endpoint, for example `no_fill`. */
    fun onFailed(reason: String)
}

/**
 * What happens to a full-screen ad. Pause your game in [onShown] (and mute its sound) and carry on in [onDismissed].
 * Override only what you need.
 */
abstract class QuearnFullScreenCallback {
    open fun onShown() {}
    open fun onClicked() {}
    open fun onDismissed() {}
    open fun onFailedToShow(reason: String) {}
}

/** What a rewarded ad gives: [amount] of [label], as set on the ad unit (for example 50 "coins"). */
class QuearnReward(val amount: Int, val label: String) {
    override fun toString(): String = "$amount $label"
}

/** Called once, on the main thread, when the player has earned the reward and the server has confirmed it. */
fun interface QuearnRewardListener {
    fun onUserEarnedReward(reward: QuearnReward)
}

/** Called on the main thread when a native ad has loaded. */
fun interface QuearnNativeAdListener {
    fun onNativeAdLoaded(ad: QuearnNativeAd)
}

/** What happens to a banner. Override only what you need; all run on the main thread. */
abstract class QuearnBannerListener {
    open fun onLoaded() {}
    open fun onFailed(reason: String) {}
    open fun onImpression() {}
    open fun onClicked() {}
}

/** Called on the main thread when a load fails; [reason] is a code from [QuearnAdError] or the serve endpoint. */
fun interface QuearnFailureListener {
    fun onFailed(reason: String)
}
