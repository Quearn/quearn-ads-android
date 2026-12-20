package com.quearn.ads.internal

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import kotlin.math.roundToInt

/** Quearn's colours and the small drawing helpers the ad views share. */
internal object Ui {
    val BRAND: Int = 0xFF1B6CB3.toInt()
    val SKY: Int = 0xFF2397CE.toInt()
    val TEAL: Int = 0xFF4FB3A4.toInt()
    val LIME: Int = 0xFF9DB53C.toInt()
    val GOLD: Int = 0xFFF5B83D.toInt()
    val GOLD_LIGHT: Int = 0xFFFFD978.toInt()
    val GOLD_INK: Int = 0xFF3D2A00.toInt()
    val SURFACE_DARK: Int = 0xFF101A29.toInt()
    val INK: Int = 0xFF0F172A.toInt()
    val INK_SOFT: Int = 0xFF64748B.toInt()
    val INK_SOFT_DARK: Int = 0xFF94A3B8.toInt()
    val LINE: Int = 0xFFE2E8F0.toInt()
    val LINE_DARK: Int = 0xFF1F2B3D.toInt()

    val MEDIUM: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val BOLD: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    fun round(color: Int, radius: Float): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.setCornerRadius(radius)
        return d
    }

    fun outlined(color: Int, radius: Float, strokePx: Int, strokeColor: Int): GradientDrawable {
        val d = round(color, radius)
        d.setStroke(strokePx, strokeColor)
        return d
    }

    fun gradient(colors: IntArray, radius: Float, orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.LEFT_RIGHT): GradientDrawable {
        val d = GradientDrawable(orientation, colors)
        d.setCornerRadius(radius)
        return d
    }

    /** Rounded top corners only (sheets that rise from the bottom). */
    fun topRounded(color: Int, radius: Float): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(color)
        d.setCornerRadii(floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f))
        return d
    }

    fun brandButton(radius: Float): GradientDrawable = gradient(intArrayOf(BRAND, SKY), radius)

    fun goldButton(radius: Float): GradientDrawable = gradient(intArrayOf(GOLD, GOLD_LIGHT), radius)

    fun isNight(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}

internal fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

internal fun Context.dpf(value: Float): Float = value * resources.displayMetrics.density
