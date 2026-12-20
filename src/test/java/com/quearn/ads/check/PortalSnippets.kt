package com.quearn.ads.check

import android.app.Activity
import android.widget.FrameLayout
import com.quearn.ads.QuearnAdSize
import com.quearn.ads.QuearnAds
import com.quearn.ads.QuearnBannerView
import com.quearn.ads.QuearnInterstitial
import com.quearn.ads.QuearnLoadCallback
import com.quearn.ads.QuearnNativeAdView
import com.quearn.ads.QuearnNativeLoader
import com.quearn.ads.QuearnRewarded

// Compile check only (never shipped): the Kotlin snippets the publisher portal prints (apps/web/src/lib/network/codes.ts).
class MainActivity : Activity() {
    private lateinit var nativeAdView: QuearnNativeAdView

    fun banner() {
        QuearnAds.initialize(this)

        val banner = QuearnBannerView(this).apply {
            setAdUnitId("qpub-4821930475610283/1938475602")
            setAdSize(QuearnAdSize.SIZE_320_50)
        }
        findViewById<FrameLayout>(1).addView(banner)
        banner.loadAd()
    }

    fun interstitial() {
        QuearnAds.initialize(this)

        QuearnInterstitial.load(this, "qpub-4821930475610283/1938475602", object : QuearnLoadCallback<QuearnInterstitial> {
            override fun onLoaded(ad: QuearnInterstitial) {
                ad.show(this@MainActivity)
            }
            override fun onFailed(reason: String) {}
        })
    }

    fun rewarded() {
        QuearnAds.initialize(this)

        QuearnRewarded.load(this, "qpub-4821930475610283/1938475602", object : QuearnLoadCallback<QuearnRewarded> {
            override fun onLoaded(ad: QuearnRewarded) {
                ad.show(this@MainActivity) { reward ->
                    println("${reward.amount} ${reward.label}")
                }
            }
            override fun onFailed(reason: String) {}
        })
    }

    fun nativeAd() {
        QuearnAds.initialize(this)

        QuearnNativeLoader(this, "qpub-4821930475610283/1938475602").load { ad ->
            println(listOf(ad.headline, ad.body, ad.cta, ad.advertiserName, ad.image))
            ad.registerView(nativeAdView)
        }
    }
}
