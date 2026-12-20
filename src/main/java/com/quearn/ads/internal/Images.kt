package com.quearn.ads.internal

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import java.nio.ByteBuffer

/**
 * Ad pictures: downloaded once, decoded at the size they are shown (never larger), kept in a small memory cache.
 * Animated GIF and WebP pictures play on Android 9 and later; earlier versions show their first frame.
 */
internal object Images {
    private val cache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(cacheKb()) {
        override fun sizeOf(key: String, value: Bitmap): Int = maxOf(1, value.byteCount / 1024)
    }

    private fun cacheKb(): Int = (Runtime.getRuntime().maxMemory() / 1024L / 24L).toInt().coerceIn(2048, 24 * 1024)

    private fun res(): Resources = Sdk.app?.resources ?: Resources.getSystem()

    /** [done] runs on the main thread with the picture, or null when it could not be loaded. */
    fun load(url: String, maxW: Int, maxH: Int, done: (Drawable?) -> Unit) {
        val key = "$url@${maxW}x$maxH"
        val hit = cache.get(key)
        if (hit != null) {
            done(BitmapDrawable(res(), hit))
            return
        }
        Net.io {
            val bytes = Net.bytes(url, 12 * 1024 * 1024)
            val drawable = if (bytes == null) null else decode(bytes, maxW, maxH)
            if (drawable is BitmapDrawable) drawable.bitmap?.let { cache.put(key, it) }
            Net.ui { done(drawable) }
        }
    }

    /** The picture plus a tiny copy of it (about 40 px), which stretched and blurred makes an ambient backdrop. */
    fun loadWithBackdrop(url: String, maxW: Int, maxH: Int, done: (Drawable?, Bitmap?) -> Unit) {
        Net.io {
            val bytes = Net.bytes(url, 12 * 1024 * 1024)
            val drawable = if (bytes == null) null else decode(bytes, maxW, maxH)
            val tiny = if (bytes == null) null else bitmap(bytes, 40, 40)
            Net.ui { done(drawable, tiny) }
        }
    }

    private fun decode(bytes: ByteArray, maxW: Int, maxH: Int): Drawable? {
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                return ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                    decoder.setTargetSampleSize(sample(info.size.width, info.size.height, maxW, maxH))
                }
            } catch (t: Throwable) {
                // An unusual file: the classic decoder below may still read it.
            }
        }
        val bmp = bitmap(bytes, maxW, maxH) ?: return null
        return BitmapDrawable(res(), bmp)
    }

    private fun bitmap(bytes: ByteArray, maxW: Int, maxH: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            val opts = BitmapFactory.Options()
            opts.inSampleSize = sample(bounds.outWidth, bounds.outHeight, maxW, maxH)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }
    } catch (t: Throwable) {
        null
    }

    /** The largest power of two that keeps the picture at least as big as the space it fills. */
    private fun sample(w: Int, h: Int, maxW: Int, maxH: Int): Int {
        var s = 1
        val tw = maxOf(1, maxW)
        val th = maxOf(1, maxH)
        while (w / (s * 2) >= tw && h / (s * 2) >= th) s *= 2
        return s
    }
}
