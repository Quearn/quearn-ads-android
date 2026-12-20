package com.quearn.ads

import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import com.quearn.ads.internal.Ad
import com.quearn.ads.internal.ChipDrawable
import com.quearn.ads.internal.Clicks
import com.quearn.ads.internal.Events
import com.quearn.ads.internal.Loader
import com.quearn.ads.internal.Visibility

/** A loaded native ad. Texts are never null (empty when the ad has none). Draw them as plain text: they are not markup. */
class QuearnNativeAd internal constructor(
    /** The ad unit this ad was loaded for. */
    val adUnitId: String,
    private val ad: Ad,
) {
    val headline: String get() = ad.headline
    val body: String get() = ad.body

    /** The button text, for example "Shop now". */
    val cta: String get() = ad.cta
    val advertiserName: String get() = ad.advertiserName

    /** The main picture (a video's poster for video ads), or null. */
    val image: QuearnImage? = ad.imageUrl?.let { QuearnImage(it, ad.mediaW, ad.mediaH) }

    /** The advertiser's logo, or null. */
    val logo: QuearnImage? = ad.advertiserLogo?.let { QuearnImage(it, 0, 0) }

    /** A test ad (never earns, never charges). */
    val isTest: Boolean get() = ad.test

    private var tracker: Visibility? = null
    private var registered: View? = null
    private var listener: QuearnBannerListener? = null
    private val chip = Rect()
    private var touchX = -1
    private var touchY = -1

    /** Hears about impressions and clicks (the same listener as banners, [QuearnBannerListener.onLoaded] is not used). */
    fun setListener(listener: QuearnBannerListener?) {
        this.listener = listener
    }

    /** True once the ad is too old to count; load another. */
    fun isExpired(): Boolean = ad.expired()

    /**
     * Tells the SDK where the ad is drawn. [view] is the container of your ad layout: its visibility is counted, and a
     * tap on any of [clickViews] (or anywhere on [view] when there are none) opens the advertiser's page. Wrap your
     * layout in [QuearnNativeAdView] to get the "Ad ⓘ" mark as a real, tappable view; other containers get it drawn on
     * top.
     */
    fun registerView(view: View, vararg clickViews: View) {
        unregister()
        registered = view
        Loader.markShown(ad.id)
        if (view is QuearnNativeAdView) {
            view.attach(ad.about)
        } else {
            val mark = ChipDrawable(view.context, view.context.getString(R.string.quearn_ads_ad) + " ⓘ")
            val place = {
                mark.place(view.width, view.layoutDirection == View.LAYOUT_DIRECTION_RTL)
                chip.set(mark.bounds)
            }
            view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
            if (view.width > 0) place()
            view.overlay.add(mark)
            view.setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    touchX = e.x.toInt()
                    touchY = e.y.toInt()
                }
                false
            }
        }
        val open = {
            listener?.onClicked()
            Clicks.open(view.context, ad) {}
        }
        if (clickViews.isEmpty()) {
            view.setOnClickListener {
                if (view !is QuearnNativeAdView && chip.contains(touchX, touchY)) Clicks.page(view.context, ad.about) else open()
            }
        } else {
            for (v in clickViews) v.setOnClickListener { open() }
            if (view !is QuearnNativeAdView) {
                view.setOnClickListener { if (chip.contains(touchX, touchY)) Clicks.page(view.context, ad.about) }
            }
        }
        tracker = Visibility(
            view, ad.viewArea, ad.viewMs,
            onImpression = {
                Events.impression(ad)
                listener?.onImpression()
            },
            onViewable = { ms -> Events.viewable(ad, ms) },
        ).also { it.start() }
    }

    /** Stops counting this ad (call it when its view is reused for another ad). */
    fun unregister() {
        tracker?.stop()
        tracker = null
        registered?.let { v ->
            if (v !is QuearnNativeAdView) v.overlay.clear()
            v.setOnClickListener(null)
        }
        registered = null
    }
}
