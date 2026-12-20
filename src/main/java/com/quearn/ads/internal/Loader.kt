package com.quearn.ads.internal

import android.content.Context
import android.os.SystemClock
import com.quearn.ads.QuearnAdError
import kotlin.math.roundToInt

/** Asks the serve endpoint for an ad, with the network's manners: no retry of a no_fill within 30 seconds, and a pause after slow_down. */
internal object Loader {
    enum class Kind { BANNER, NATIVE, INTERSTITIAL, REWARDED }

    private val noFillAt = HashMap<String, Long>()
    private val shown = ArrayList<String>()

    /** Remembers an ad as shown, so the next requests ask for others (at most 12 are sent). */
    fun markShown(id: String) {
        if (id.isEmpty()) return
        synchronized(shown) {
            shown.remove(id)
            shown.add(id)
            while (shown.size > 12) shown.removeAt(0)
        }
    }

    private fun recent(): List<String> = synchronized(shown) { ArrayList(shown) }

    /**
     * Loads one ad. [done] always runs on the main thread, with the ad or with a reason code from [QuearnAdError] or
     * the serve endpoint. Banners pass their size as a "WxH" string, or [widthDp] x [heightDp] when adaptive.
     */
    fun load(
        context: Context,
        unitId: String,
        kind: Kind,
        size: String? = null,
        widthDp: Int = 0,
        heightDp: Int = 0,
        done: (Ad?, String) -> Unit,
    ) {
        val app = context.applicationContext ?: context
        Sdk.ensure(app)
        val unit = unitId.trim()
        val fail = { code: String ->
            Sdk.report(code, if (code == QuearnAdError.INVALID_UNIT) unit else null)
            Net.ui { done(null, code) }
        }
        if (!Sdk.isUnit(unit)) return fail(QuearnAdError.INVALID_UNIT)
        Sdk.checkPublisher(unit)
        if (!Sdk.adsAllowed()) return fail(QuearnAdError.CONSENT_DECLINED)
        val now = SystemClock.elapsedRealtime()
        if (now < Sdk.quietUntil) return fail(QuearnAdError.SLOW_DOWN)
        val key = unit + "|" + kind.name
        synchronized(noFillAt) {
            val at = noFillAt[key]
            if (at != null && now - at < 30_000L) return fail(QuearnAdError.NO_FILL)
        }
        var w = widthDp
        var h = heightDp
        if (kind == Kind.INTERSTITIAL || kind == Kind.REWARDED) {
            val dm = app.resources.displayMetrics
            w = (dm.widthPixels / dm.density).roundToInt()
            h = (dm.heightPixels / dm.density).roundToInt()
        }
        val exclude = recent()
        Net.io {
            val body = Wire.serveBody(unit, size, w, h, exclude)
            val served = Wire.readServe(Net.post(Sdk.base + "/api/net/v1/serve/", body))
            var ad = served.ad
            var code = served.code
            if (code == QuearnAdError.SLOW_DOWN) Sdk.slowDown(served.retryAfter)
            if (code == QuearnAdError.NO_FILL) synchronized(noFillAt) { noFillAt[key] = SystemClock.elapsedRealtime() }
            if (ad != null && !fits(ad, kind)) {
                ad = null
                code = QuearnAdError.WRONG_FORMAT
            }
            if (ad == null) Sdk.report(code)
            val result = ad
            val reason = code
            Net.ui { done(result, reason) }
        }
    }

    /** The ad suits the way it was loaded (a unit ID pasted into the wrong kind of call shows up here). */
    private fun fits(ad: Ad, kind: Kind): Boolean = when (kind) {
        Kind.REWARDED -> ad.hasReward || ad.format == "rewarded"
        Kind.INTERSTITIAL -> ad.format != "banner" && ad.format != "anchor" && ad.format != "rewarded"
        Kind.BANNER, Kind.NATIVE -> ad.format != "interstitial" && ad.format != "rewarded"
    }
}
