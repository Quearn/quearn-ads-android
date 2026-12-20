package com.quearn.ads

import android.content.Context
import com.quearn.ads.internal.Sdk

/**
 * Quearn Ads for Android apps and games.
 *
 * Call [initialize] once, early (for example in `Application.onCreate` or your first Activity), then load ads with
 * [QuearnBannerView], [QuearnInterstitial], [QuearnRewarded] and [QuearnNativeLoader]. Every callback runs on the
 * main thread. The SDK never throws into your app: problems come back as reason codes ([QuearnAdError]) and as one
 * line in Logcat (tag `QuearnAds`).
 */
object QuearnAds {
    /** The SDK version, sent with every ad request. */
    const val VERSION: String = "1.0.0"

    /** Sets the SDK up with the publisher ID from the manifest (`com.quearn.ads.PUBLISHER_ID`). */
    @JvmStatic
    fun initialize(context: Context) {
        Sdk.initialize(context, null)
    }

    /** Sets the SDK up with this publisher ID (`qpub-` and 16 digits) or app ID (`qpub-…~` and 10 digits). */
    @JvmStatic
    fun initialize(context: Context, publisherId: String) {
        Sdk.initialize(context, publisherId)
    }

    /**
     * Test ads: they look like real ones and count like real ones, but never earn and never charge, and they work
     * before your app is approved. On by default in debuggable builds; call `setTestMode(false)` to see live ads there.
     */
    @JvmStatic
    fun setTestMode(enabled: Boolean) {
        Sdk.testMode = enabled
    }

    @JvmStatic
    fun isTestMode(): Boolean = Sdk.isTest()

    /** What your consent tool decided. Without it, the SDK reads the IAB TCF v2 and US privacy strings, if any. */
    @JvmStatic
    fun setConsent(consent: QuearnConsent?) {
        Sdk.consent = consent
    }

    /** Your app is for children: the SDK keeps no id on the device. Set it before the first ad request. */
    @JvmStatic
    fun setChildDirected(childDirected: Boolean) {
        Sdk.childDirected = childDirected
    }

    /** Calmer ads: no sheen, no confetti, no slide-ins (for an in-app "Reduce motion" setting). */
    @JvmStatic
    fun setReduceMotion(reduce: Boolean) {
        Sdk.reduceMotion = reduce
    }
}
