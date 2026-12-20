package com.quearn.ads.internal

import android.os.SystemClock
import com.quearn.ads.QuearnAdError
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL

/** One ad as the serve endpoint sent it, reduced to what the SDK draws and counts. */
internal class Ad(
    val id: String,
    val token: String,
    val format: String,
    val sizeW: Int,
    val sizeH: Int,
    val headline: String,
    val body: String,
    val cta: String,
    val advertiserName: String,
    val advertiserLogo: String?,
    val advertiserDomain: String,
    val mediaUrl: String?,
    val mediaMime: String,
    val mediaW: Int,
    val mediaH: Int,
    val durationMs: Long,
    val poster: String?,
    val click: String,
    val events: String,
    val expiresAt: Long,
    val viewArea: Float,
    val viewMs: Long,
    val hasReward: Boolean,
    val rewardSeconds: Int,
    val rewardLabel: String,
    val rewardAmount: Int,
    val minGapSec: Int,
    val about: String,
    val test: Boolean,
) {
    val isVideo: Boolean get() = mediaUrl != null && mediaMime.startsWith("video/")

    /** The still picture: the media itself, or a video's poster. */
    val imageUrl: String? get() = if (isVideo) poster else mediaUrl

    fun expired(): Boolean = SystemClock.elapsedRealtime() >= expiresAt
}

internal class Served(val ad: Ad?, val code: String, val retryAfter: Int)

/** The wire format of POST /api/net/v1/serve/ (publisher network contract v1). */
internal object Wire {
    const val DEFAULT_ABOUT = "https://quearn.com/advertise/"

    fun serveBody(unit: String, size: String?, widthDp: Int, heightDp: Int, exclude: List<String>): String {
        val o = JSONObject()
        o.put("unit", unit)
        o.put("platform", "android")
        o.put("sdk", Sdk.SDK)
        o.put("bundle", Sdk.bundle())
        if (size != null) {
            o.put("size", size)
        } else if (widthDp > 0 && heightDp > 0) {
            o.put("width", widthDp.coerceIn(50, 4000))
            o.put("height", heightDp.coerceIn(50, 4000))
        }
        Sdk.viewer()?.let { o.put("viewer", it) }
        Sdk.consentJson()?.let { o.put("consent", it) }
        if (exclude.isNotEmpty()) o.put("exclude", JSONArray(exclude.takeLast(12)))
        o.put("lang", Sdk.lang())
        if (Sdk.isTest()) o.put("test", true)
        return o.toString()
    }

    fun readServe(a: Net.Answer): Served {
        if (a.failure != null) return Served(null, a.failure, 0)
        val json = a.json()
        if (a.status == 429) {
            val wait = json?.optInt("retryAfter", 0) ?: 0
            return Served(null, QuearnAdError.SLOW_DOWN, if (wait > 0) wait else a.retryAfter)
        }
        if (a.status >= 500) return Served(null, QuearnAdError.SERVER_ERROR, 0)
        if (json == null) return Served(null, if (a.status >= 400) QuearnAdError.BAD_REQUEST else QuearnAdError.BAD_RESPONSE, 0)
        val adJson = json.optJSONObject("ad")
        if (adJson != null) {
            val ad = parseAd(adJson) ?: return Served(null, QuearnAdError.BAD_RESPONSE, 0)
            return Served(ad, "", 0)
        }
        val reason = json.str("reason").ifEmpty { if (a.status >= 400) QuearnAdError.BAD_REQUEST else QuearnAdError.NO_FILL }
        return Served(null, reason, json.optInt("retryAfter", 0))
    }

    private fun parseAd(o: JSONObject): Ad? {
        val token = o.str("token")
        val click = abs(o.str("click"))
        val events = abs(o.str("events"))
        if (token.isEmpty() || click == null || events == null) return null
        val size = o.optJSONObject("size")
        val adv = o.optJSONObject("advertiser")
        val media = o.optJSONObject("media")
        val view = o.optJSONObject("viewable")
        val reward = o.optJSONObject("reward")
        val mediaUrl = if (media != null) abs(media.str("url")) else null
        val mime = media?.str("mime") ?: ""
        val video = mediaUrl != null && mime.startsWith("video/")
        // Tokens count for 30 minutes: keep two minutes in hand so a late viewable still counts.
        val expiresIn = o.optLong("expiresIn", 1800L).coerceIn(180L, 1800L)
        val viewMsDefault = if (video) 2000L else 1000L
        return Ad(
            id = o.str("id"),
            token = token,
            format = o.str("format").ifEmpty { "native" },
            sizeW = size?.optInt("w", 0) ?: 0,
            sizeH = size?.optInt("h", 0) ?: 0,
            headline = o.str("headline"),
            body = o.str("body"),
            cta = o.str("cta"),
            advertiserName = adv?.str("name") ?: "",
            advertiserLogo = if (adv != null) abs(adv.str("logo")) else null,
            advertiserDomain = adv?.str("domain") ?: "",
            mediaUrl = mediaUrl,
            mediaMime = mime,
            mediaW = media?.optInt("w", 0) ?: 0,
            mediaH = media?.optInt("h", 0) ?: 0,
            durationMs = media?.optLong("durationMs", 0L) ?: 0L,
            poster = abs(o.str("poster")),
            click = click,
            events = events,
            expiresAt = SystemClock.elapsedRealtime() + (expiresIn - 120L) * 1000L,
            viewArea = (view?.optDouble("area", 0.5) ?: 0.5).toFloat().coerceIn(0.1f, 1f),
            viewMs = (view?.optLong("ms", viewMsDefault) ?: viewMsDefault).coerceIn(0L, 10_000L),
            hasReward = reward != null,
            rewardSeconds = reward?.optInt("seconds", 0) ?: 0,
            rewardLabel = reward?.str("label") ?: "",
            rewardAmount = reward?.optInt("amount", 0) ?: 0,
            minGapSec = o.optInt("minGapSec", 0),
            about = abs(o.str("about")) ?: DEFAULT_ABOUT,
            test = o.optBoolean("test", false),
        )
    }

    /** Absolute http(s) address; development servers send media paths relative to the site. */
    private fun abs(s: String): String? {
        if (s.isEmpty()) return null
        return try {
            val u = URL(URL(Sdk.base + "/"), s)
            if (u.protocol == "https" || u.protocol == "http") u.toString() else null
        } catch (e: Exception) {
            null
        }
    }

    /** A string field; JSON null and other types read as "" (Android's optString would answer "null"). */
    private fun JSONObject.str(name: String): String {
        if (isNull(name)) return ""
        val v = opt(name)
        return if (v is String) v.trim() else ""
    }
}
