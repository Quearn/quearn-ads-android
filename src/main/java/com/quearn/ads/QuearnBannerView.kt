package com.quearn.ads

import android.content.Context
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import com.quearn.ads.internal.Ad
import com.quearn.ads.internal.BannerLayout
import com.quearn.ads.internal.Clicks
import com.quearn.ads.internal.Events
import com.quearn.ads.internal.Images
import com.quearn.ads.internal.Loader
import com.quearn.ads.internal.Net
import com.quearn.ads.internal.Sdk
import com.quearn.ads.internal.Shimmer
import com.quearn.ads.internal.Ui
import com.quearn.ads.internal.Visibility
import com.quearn.ads.internal.dp
import com.quearn.ads.internal.dpf

/**
 * A banner. Add it to a layout (XML: `app:quearnAdUnitId`, `app:quearnAdSize`) or in code, set the unit and size, and
 * call [loadAd]. It refreshes itself every 60 seconds, only while it is on screen. Call [destroy] when its screen goes
 * away.
 */
class QuearnBannerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    private var unitId: String = ""
    private var size: QuearnAdSize = QuearnAdSize.SIZE_320_50
    private var listener: QuearnBannerListener? = null
    private var autoLoad = false
    private var wanted = false
    private var loading = false
    private var destroyed = false
    private var collapsed = false
    private var generation = 0
    private var current: Ad? = null
    private var tracker: Visibility? = null
    private var placeholder: View? = null
    private var content: View? = null
    private var loadedAt = 0L
    private var adaptiveW = 0
    private var adaptiveH = 0

    private val refresh = object : Runnable {
        override fun run() {
            if (destroyed || !wanted) return
            if (!loading && isOnScreen() && SystemClock.elapsedRealtime() - loadedAt >= 60_000L) {
                request(true)
            } else {
                Net.main.postDelayed(this, if (loading) 5_000L else 3_000L)
            }
        }
    }

    init {
        if (attrs != null) {
            val a = context.obtainStyledAttributes(attrs, R.styleable.QuearnBannerView, defStyleAttr, 0)
            try {
                a.getString(R.styleable.QuearnBannerView_quearnAdUnitId)?.let { unitId = it.trim() }
                size = QuearnAdSize.fromXml(a.getInt(R.styleable.QuearnBannerView_quearnAdSize, 0))
                autoLoad = a.getBoolean(R.styleable.QuearnBannerView_quearnAutoLoad, unitId.isNotEmpty())
            } finally {
                a.recycle()
            }
        }
    }

    /** The ad unit ID from your publisher account. */
    fun setAdUnitId(adUnitId: String) {
        unitId = adUnitId.trim()
    }

    fun getAdUnitId(): String = unitId

    fun setAdSize(adSize: QuearnAdSize) {
        if (size != adSize) {
            size = adSize
            requestLayout()
        }
    }

    fun getAdSize(): QuearnAdSize = size

    fun setListener(listener: QuearnBannerListener?) {
        this.listener = listener
    }

    /** Loads an ad. Call it once; the banner then refreshes itself while it is visible. */
    fun loadAd() {
        if (destroyed) return
        wanted = true
        if (size == QuearnAdSize.ADAPTIVE && width <= 0) return // loads as soon as the width is known
        request(false)
    }

    /** Stops refreshing and frees the ad. Call it in `onDestroy`. */
    fun destroy() {
        destroyed = true
        wanted = false
        generation++
        Net.main.removeCallbacks(refresh)
        tracker?.stop()
        tracker = null
        removeAllViews()
        content = null
        placeholder = null
        current = null
    }

    // ── Loading ──

    private fun request(isRefresh: Boolean) {
        if (loading || destroyed) return
        if (unitId.isEmpty()) {
            Sdk.report(QuearnAdError.INVALID_UNIT)
            fail(QuearnAdError.INVALID_UNIT, isRefresh)
            return
        }
        loading = true
        val mine = ++generation
        if (!isRefresh && content == null) showPlaceholder()
        var w = 0
        var h = 0
        var wire: String? = size.wire
        if (size == QuearnAdSize.ADAPTIVE) {
            w = (width / resources.displayMetrics.density).toInt().coerceAtLeast(120)
            h = adaptiveHeight(w)
            adaptiveW = w
            adaptiveH = h
            wire = null
        }
        Loader.load(context, unitId, Loader.Kind.BANNER, wire, w, h) { ad, code ->
            if (mine != generation || destroyed) {
                loading = false
                return@load
            }
            if (ad == null) {
                loading = false
                fail(code, isRefresh)
                return@load
            }
            val url = ad.imageUrl
            if (url == null) {
                show(ad, null)
            } else {
                val dm = resources.displayMetrics
                Images.load(url, (dm.widthPixels), dm.heightPixels) { drawable ->
                    if (mine != generation || destroyed) {
                        loading = false
                    } else {
                        show(ad, drawable)
                    }
                }
            }
        }
    }

    private fun adaptiveHeight(widthDp: Int): Int = if (widthDp >= 728) 90 else if (widthDp >= 468) 60 else 50

    private fun show(ad: Ad, picture: android.graphics.drawable.Drawable?) {
        loading = false
        val dpW = if (size == QuearnAdSize.ADAPTIVE) adaptiveW else size.width
        val dpH = if (size == QuearnAdSize.ADAPTIVE) adaptiveH else size.height
        val view = BannerLayout.build(context, ad, dpW, dpH, picture) {
            listener?.let { guard { it.onClicked() } }
            Clicks.open(context, ad) {}
        }
        tracker?.stop()
        removeAllViews()
        placeholder = null
        content = view
        collapsed = false
        addView(view, LayoutParams(-1, -1))
        requestLayout()
        current = ad
        loadedAt = SystemClock.elapsedRealtime()
        Loader.markShown(ad.id)
        tracker = Visibility(
            view, ad.viewArea, ad.viewMs,
            onImpression = {
                Events.impression(ad)
                listener?.let { guard { it.onImpression() } }
            },
            onViewable = { ms -> Events.viewable(ad, ms) },
        ).also { it.start() }
        listener?.let { guard { it.onLoaded() } }
        schedule()
    }

    private fun fail(code: String, isRefresh: Boolean) {
        if (!isRefresh || content == null) {
            removeAllViews()
            placeholder = null
            content = null
            collapsed = true
            requestLayout()
        }
        loadedAt = SystemClock.elapsedRealtime()
        listener?.let { guard { it.onFailed(code) } }
        // A banner that has shown an ad before keeps trying; a first load that fails waits for the app to call loadAd().
        if (isRefresh) schedule()
    }

    private fun showPlaceholder() {
        removeAllViews()
        collapsed = false
        val s = Shimmer(context, Ui.isNight(context), context.dpf(8f))
        placeholder = s
        addView(s, LayoutParams(-1, -1))
        requestLayout()
    }

    private fun schedule() {
        Net.main.removeCallbacks(refresh)
        if (wanted && !destroyed) Net.main.postDelayed(refresh, 60_000L)
    }

    private fun isOnScreen(): Boolean = Visibility.ratioOf(this) > 0f

    private fun guard(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            android.util.Log.w(Sdk.TAG, QuearnAdError.CALLBACK_ERROR + ": " + Sdk.hint(QuearnAdError.CALLBACK_ERROR), t)
        }
    }

    // ── View ──

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (collapsed) {
            super.onMeasure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY))
            return
        }
        if (size == QuearnAdSize.ADAPTIVE) {
            val w = MeasureSpec.getSize(widthMeasureSpec)
            val dpW = (w / resources.displayMetrics.density).toInt()
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(context.dp(adaptiveHeight(dpW)), MeasureSpec.EXACTLY),
            )
        } else {
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(context.dp(size.width), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(context.dp(size.height), MeasureSpec.EXACTLY),
            )
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // An adaptive banner asked to load before it had a width.
        if (wanted && size == QuearnAdSize.ADAPTIVE && oldw == 0 && w > 0 && current == null && !loading) request(false)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (destroyed) return
        if (autoLoad && !wanted && unitId.isNotEmpty()) loadAd() else if (wanted) schedule()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        Net.main.removeCallbacks(refresh)
    }
}
