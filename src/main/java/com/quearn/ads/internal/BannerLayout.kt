package com.quearn.ads.internal

import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.quearn.ads.R

/**
 * What a banner shows. A banner picture (the advertiser's own artwork at the unit's size) fills the banner; any other
 * ad is laid out as a bar (wide and short) or a card (taller) from its headline, text, picture and button. Always with
 * the "Ad ⓘ · Ads by Quearn" mark.
 */
internal object BannerLayout {
    /** [widthDp] x [heightDp] is the size of the banner. [picture] is the ad's picture when it has loaded. */
    fun build(context: Context, ad: Ad, widthDp: Int, heightDp: Int, picture: Drawable?, onClick: () -> Unit): View {
        val night = Ui.isNight(context)
        val radius = context.dpf(8f)
        val root = FrameLayout(context)
        val artwork = ad.format == "banner" && picture != null && !ad.isVideo
        if (artwork) {
            val img = ImageView(context)
            img.scaleType = ImageView.ScaleType.FIT_XY
            img.setImageDrawable(picture)
            img.contentDescription = ad.headline.ifEmpty { ad.advertiserName }
            root.addView(img, FrameLayout.LayoutParams(-1, -1))
        } else {
            root.background = Ui.outlined(if (night) Ui.SURFACE_DARK else Color.WHITE, radius, context.dp(1), if (night) Ui.LINE_DARK else Ui.LINE)
            val ink = if (night) Color.WHITE else Ui.INK
            val soft = if (night) Ui.INK_SOFT_DARK else Ui.INK_SOFT
            if (widthDp >= heightDp * 3 || heightDp < 200) bar(context, root, ad, heightDp, picture, ink, soft)
            else card(context, root, ad, heightDp, picture, ink, soft)
        }
        val chip = AdChip(context, widthDp >= 300 && heightDp >= 90, ad.about)
        val lp = FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.TOP)
        lp.setMargins(0, context.dp(2), context.dp(2), 0)
        if (artwork || heightDp >= 90) root.addView(chip, lp) else root.addView(chip, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.BOTTOM).apply { setMargins(0, 0, context.dp(2), context.dp(2)) })
        root.setOnClickListener { onClick() }
        root.isClickable = true
        root.contentDescription = listOf(ad.headline, ad.advertiserName).filter { it.isNotEmpty() }.joinToString(". ")
        root.clipToOutline = true
        root.outlineProvider = rounded(radius)
        return root
    }

    private fun bar(context: Context, root: FrameLayout, ad: Ad, h: Int, picture: Drawable?, ink: Int, soft: Int) {
        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val pad = context.dp(if (h < 60) 5 else 8)
        row.setPadding(pad, pad, pad, pad)
        if (picture != null) {
            val side = context.dp(h) - pad * 2
            val thumb = ImageView(context)
            thumb.scaleType = ImageView.ScaleType.CENTER_CROP
            thumb.setImageDrawable(picture)
            thumb.outlineProvider = rounded(context.dpf(6f))
            thumb.clipToOutline = true
            thumb.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            row.addView(thumb, LinearLayout.LayoutParams(side, side).apply { marginEnd = pad })
        }
        val texts = LinearLayout(context)
        texts.orientation = LinearLayout.VERTICAL
        texts.gravity = Gravity.CENTER_VERTICAL
        texts.addView(text(context, ad.headline.ifEmpty { ad.advertiserName }, if (h < 60) 13f else 15f, ink, true, 1))
        val second = if (h >= 60 && ad.body.isNotEmpty()) ad.body else ad.advertiserName
        if (second.isNotEmpty()) texts.addView(text(context, second, if (h < 60) 11f else 12f, soft, false, if (h >= 80) 2 else 1))
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        val cta = CtaButton(context, ad.cta.ifEmpty { context.getString(R.string.quearn_ads_learn_more) }, context.dpf(8f))
        cta.textSize = 12f
        cta.setPadding(context.dp(12), 0, context.dp(12), 0)
        cta.isClickable = false
        cta.isFocusable = false
        row.addView(cta, LinearLayout.LayoutParams(-2, context.dp(if (h < 60) 30 else 36)).apply { marginStart = pad })
        root.addView(row, FrameLayout.LayoutParams(-1, -1))
    }

    private fun card(context: Context, root: FrameLayout, ad: Ad, h: Int, picture: Drawable?, ink: Int, soft: Int) {
        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        if (picture != null) {
            val img = ImageView(context)
            img.scaleType = ImageView.ScaleType.CENTER_CROP
            img.setImageDrawable(picture)
            img.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            col.addView(img, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        val pad = context.dp(10)
        val info = LinearLayout(context)
        info.orientation = LinearLayout.VERTICAL
        info.setPadding(pad, pad, pad, pad)
        info.addView(text(context, ad.headline.ifEmpty { ad.advertiserName }, 15f, ink, true, 2))
        if (ad.body.isNotEmpty()) info.addView(text(context, ad.body, 12f, soft, false, 2))
        val cta = CtaButton(context, ad.cta.ifEmpty { context.getString(R.string.quearn_ads_learn_more) }, context.dpf(8f))
        cta.textSize = 13f
        cta.isClickable = false
        cta.isFocusable = false
        info.addView(cta, LinearLayout.LayoutParams(-1, context.dp(36)).apply { topMargin = context.dp(6) })
        col.addView(info, LinearLayout.LayoutParams(-1, -2))
        root.addView(col, FrameLayout.LayoutParams(-1, -1))
    }

    private fun text(context: Context, value: String, size: Float, color: Int, bold: Boolean, lines: Int): TextView {
        val t = TextView(context)
        t.text = value
        t.textSize = size
        t.setTextColor(color)
        t.typeface = if (bold) Ui.BOLD else Ui.MEDIUM
        t.includeFontPadding = false
        t.maxLines = lines
        t.ellipsize = TextUtils.TruncateAt.END
        t.setPadding(0, 0, 0, context.dp(2))
        return t
    }

    fun rounded(radius: Float): ViewOutlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radius)
        }
    }
}
