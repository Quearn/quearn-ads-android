package com.quearn.ads

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.widget.FrameLayout
import com.quearn.ads.internal.AdChip
import com.quearn.ads.internal.dp

/**
 * An optional container for your native ad layout. Put your views inside it and pass it to
 * [QuearnNativeAd.registerView]: it adds the "Ad ⓘ" mark (a link to "Ads by Quearn") in its top corner.
 */
class QuearnNativeAdView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {
    private var chip: AdChip? = null

    internal fun attach(about: String) {
        chip?.let { removeView(it) }
        val c = AdChip(context, false, about)
        chip = c
        addView(c, LayoutParams(-2, -2, Gravity.END or Gravity.TOP).apply { setMargins(0, context.dp(4), context.dp(4), 0) })
    }

    override fun addView(child: android.view.View?, index: Int, params: android.view.ViewGroup.LayoutParams?) {
        super.addView(child, index, params)
        chip?.bringToFront()
    }
}
