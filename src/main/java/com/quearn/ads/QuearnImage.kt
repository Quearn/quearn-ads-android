package com.quearn.ads

import android.graphics.drawable.Animatable
import android.widget.ImageView
import com.quearn.ads.internal.Images

/**
 * A picture that belongs to a native ad. Show it with [loadInto]: the SDK downloads it once, fits it to the view and
 * plays animated pictures. Safe in recycled lists: a view that has been given another picture meanwhile is left alone.
 */
class QuearnImage internal constructor(
    /** The address of the picture (https). */
    val url: String,
    /** Width and height in pixels when the ad says so, otherwise 0. */
    val width: Int,
    val height: Int,
) {
    /** Width divided by height, or 0 when unknown. */
    val aspectRatio: Float get() = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 0f

    /** Loads the picture into [view] on the main thread. [maxWidthPx] limits the size it is decoded at (0: the screen). */
    @JvmOverloads
    fun loadInto(view: ImageView, maxWidthPx: Int = 0) {
        val tag = R.id.quearn_ads_image_url
        view.setTag(tag, url)
        val dm = view.resources.displayMetrics
        val w = when {
            maxWidthPx > 0 -> maxWidthPx
            view.width > 0 -> view.width
            else -> dm.widthPixels
        }
        val h = if (view.height > 0) view.height else dm.heightPixels
        Images.load(url, w, h) { drawable ->
            if (drawable != null && view.getTag(tag) == url) {
                view.setImageDrawable(drawable)
                (drawable as? Animatable)?.start()
            }
        }
    }
}
