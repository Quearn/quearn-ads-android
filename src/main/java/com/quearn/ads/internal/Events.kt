package com.quearn.ads.internal

import org.json.JSONObject

/**
 * Events after a serve (POST to the ad's `events` address): impression (drawn), viewable (what advertisers pay for),
 * reward (the answer says whether to grant) and click (the answer names the advertiser's page, which the SDK opens
 * in a Custom Tab; the event is sent from the app so it matches the app the ad was served to).
 */
internal object Events {
    fun impression(ad: Ad) {
        send(ad, "impression", 0L, retry = true, done = null)
    }

    fun viewable(ad: Ad, ms: Long) {
        send(ad, "viewable", ms, retry = true, done = null)
    }

    /** [done] gets true only when the answer says `rewarded: true`; anything else (including no answer) grants nothing. */
    fun reward(ad: Ad, playedMs: Long, done: (Boolean) -> Unit) {
        send(ad, "reward", playedMs, retry = false) { json -> done(json?.optBoolean("rewarded", false) == true) }
    }

    /** [done] gets the advertiser's page, or null when the server could not be asked. */
    fun click(ad: Ad, done: (String?) -> Unit) {
        send(ad, "click", 0L, retry = false) { json ->
            val url = json?.optString("url", "") ?: ""
            done(if (url.startsWith("https://") || url.startsWith("http://")) url else null)
        }
    }

    private fun send(ad: Ad, type: String, ms: Long, retry: Boolean, done: ((JSONObject?) -> Unit)?) {
        val body = JSONObject()
        body.put("token", ad.token)
        body.put("type", type)
        if (ms > 0L) body.put("ms", ms)
        val text = body.toString()
        Net.io {
            var answer = Net.post(ad.events, text)
            if (retry && answer.failure != null) {
                // One more try a little later: a phone moving between networks drops the odd request.
                try {
                    Thread.sleep(3000L)
                } catch (e: InterruptedException) {
                    // fall through to the second try
                }
                answer = Net.post(ad.events, text)
            }
            val json = if (answer.failure == null && answer.status in 200..299) answer.json() else null
            if (done != null) Net.ui { done(json) }
        }
    }
}
