package com.quearn.ads.internal

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.browser.customtabs.CustomTabsIntent

/** Opens what an ad links to in a Custom Tab (the system browser when there is none). */
internal object Clicks {
    private var lastAt = 0L

    /**
     * A click on an ad: the click event is sent from the app (the network checks it against the app the ad was served
     * to), and its answer, the advertiser's page, opens in a Custom Tab. When the answer is slow or missing, the ad's
     * own click link opens instead, so a tap never goes nowhere. [done] runs once, on the main thread.
     */
    fun open(context: Context, ad: Ad, done: () -> Unit) {
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < 1000L) {
            done()
            return
        }
        lastAt = now
        var settled = false
        val fallback = Runnable {
            if (!settled) {
                settled = true
                launch(context, ad.click)
                done()
            }
        }
        Net.main.postDelayed(fallback, 2500L)
        Events.click(ad) { url ->
            if (!settled) {
                settled = true
                Net.main.removeCallbacks(fallback)
                launch(context, url ?: ad.click)
                done()
            }
        }
    }

    /** "Ads by Quearn" and other plain pages. */
    fun page(context: Context, url: String) {
        launch(context, url)
    }

    private fun launch(context: Context, url: String) {
        val uri = try {
            Uri.parse(url)
        } catch (e: Exception) {
            return
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") return
        val host: Context = activityOf(context) ?: context
        val outside = host !is Activity
        try {
            val tab = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setUrlBarHidingEnabled(true)
                .build()
            if (outside) tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            tab.launchUrl(host, uri)
        } catch (e: Exception) {
            try {
                val view = Intent(Intent.ACTION_VIEW, uri)
                if (outside) view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                host.startActivity(view)
            } catch (e2: Exception) {
                Sdk.info("no app on this device can open web links")
            }
        }
    }

    fun activityOf(context: Context): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }
}
