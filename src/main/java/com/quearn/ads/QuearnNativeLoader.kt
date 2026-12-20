package com.quearn.ads

import android.content.Context
import com.quearn.ads.internal.Loader

/**
 * Loads a native ad: the ad's parts (headline, text, button, picture, advertiser) for you to lay out in your own
 * design. Then call [QuearnNativeAd.registerView] so impressions and clicks are counted.
 */
class QuearnNativeLoader(context: Context, private val adUnitId: String) {
    private val context: Context = context.applicationContext ?: context

    /** Loads one ad; [listener] runs on the main thread. A failed load is logged and reported to [load] with a failure listener. */
    fun load(listener: QuearnNativeAdListener) {
        load(listener, null)
    }

    fun load(listener: QuearnNativeAdListener, failure: QuearnFailureListener?) {
        Loader.load(context, adUnitId, Loader.Kind.NATIVE) { ad, code ->
            if (ad != null) listener.onNativeAdLoaded(QuearnNativeAd(adUnitId.trim(), ad)) else failure?.onFailed(code)
        }
    }
}
