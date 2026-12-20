package com.quearn.ads.internal

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import android.webkit.WebSettings
import com.quearn.ads.QuearnAdError
import com.quearn.ads.QuearnAds
import com.quearn.ads.QuearnConsent
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale

/** The SDK's shared state: settings from the app, the user agent, consent and the hints written to Logcat. */
internal object Sdk {
    const val TAG = "QuearnAds"
    const val SDK = "android-" + QuearnAds.VERSION

    private val PUBLISHER = Regex("^qpub-[0-9]{16}$")
    private val PROPERTY = Regex("^qpub-[0-9]{16}~[0-9]{10}$")
    private val UNIT = Regex("^qpub-[0-9]{16}/[0-9]{10}$")

    @Volatile var app: Context? = null
        private set
    @Volatile var base: String = "https://quearn.com"
        private set
    @Volatile var publisher: String? = null
        private set
    /** null: not set by the app, so debuggable builds get test ads and release builds real ones. */
    @Volatile var testMode: Boolean? = null
    @Volatile var consent: QuearnConsent? = null
    @Volatile var childDirected: Boolean = false
    @Volatile var reduceMotion: Boolean = false
    /** After a slow_down answer: no requests before this time (elapsedRealtime). */
    @Volatile var quietUntil: Long = 0L

    @Volatile private var debuggable = false
    @Volatile private var agent: String? = null
    private var warnedTest = false

    fun initialize(context: Context, id: String?) {
        val ctx = context.applicationContext ?: context
        app = ctx
        debuggable = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val meta = metaData(ctx)
        meta?.getString("com.quearn.ads.BASE_URL")?.trim()?.trimEnd('/')?.let {
            if (it.startsWith("https://") || it.startsWith("http://")) base = it
        }
        if (meta != null && meta.containsKey("com.quearn.ads.TEST_MODE") && testMode == null) {
            testMode = meta.getBoolean("com.quearn.ads.TEST_MODE", false)
        }
        val given: String = (id ?: meta?.getString("com.quearn.ads.PUBLISHER_ID"))?.trim().orEmpty()
        publisher = when {
            given.isEmpty() -> null
            PUBLISHER.matches(given) -> given
            PROPERTY.matches(given) -> given.substringBefore('~')
            else -> {
                report(QuearnAdError.INVALID_PUBLISHER, given)
                null
            }
        }
        if (isTest() && !warnedTest) {
            warnedTest = true
            Log.i(TAG, "test mode: test ads never earn and never charge" +
                if (testMode == null) " (on because this is a debuggable build; QuearnAds.setTestMode(false) turns it off)" else "")
        }
        // The user agent is read once, off the main thread: the first call can take a moment while WebView starts.
        Net.io { userAgent() }
    }

    /** Ad requests work without initialize(): the first one sets the SDK up from the manifest. */
    fun ensure(context: Context) {
        if (app == null) initialize(context, null)
    }

    fun isTest(): Boolean = testMode ?: debuggable

    fun isUnit(id: String): Boolean = UNIT.matches(id)

    /** A unit of another publisher than the manifest names: a copy-paste slip worth saying out loud. */
    fun checkPublisher(unit: String) {
        val p = publisher ?: return
        if (!unit.startsWith("$p/")) report(QuearnAdError.UNIT_MISMATCH, unit)
    }

    fun bundle(): String = app?.packageName ?: ""

    fun lang(): String = try {
        Locale.getDefault().toLanguageTag()
    } catch (t: Throwable) {
        "en"
    }

    /** The device's own WebView user agent followed by QuearnSDK/<version>, as the network requires. */
    fun userAgent(): String {
        agent?.let { return it }
        var ua: String? = null
        val ctx = app
        if (ctx != null) {
            try {
                ua = WebSettings.getDefaultUserAgent(ctx)
            } catch (t: Throwable) {
                // No WebView on this device, or it is updating: build the same shape from the system's details.
            }
        }
        if (ua.isNullOrBlank()) {
            ua = "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; ${Build.MODEL} Build/${Build.ID}) Mobile"
        }
        val full = "$ua QuearnSDK/${QuearnAds.VERSION}"
        agent = full
        return full
    }

    fun adsAllowed(): Boolean = consent?.allowAds != false

    // ── Consent ──

    private class Iab(val gdpr: Boolean?, val tcf: String?, val usp: String?, val storage: Boolean?)

    /** What a consent tool (IAB TCF v2 and US privacy strings) saved in the app's default preferences. */
    private fun iab(): Iab {
        val ctx = app ?: return Iab(null, null, null, null)
        return try {
            val prefs = ctx.getSharedPreferences(ctx.packageName + "_preferences", Context.MODE_PRIVATE)
            val all = prefs.all
            val gdpr = when (val v = all["IABTCF_gdprApplies"]) {
                is Int -> v == 1
                is Long -> v == 1L
                is Boolean -> v
                is String -> v == "1" || v.equals("true", ignoreCase = true)
                else -> null
            }
            val tcf = (all["IABTCF_TCString"] as? String)?.takeIf { it.isNotEmpty() }
            val usp = (all["IABUSPrivacy_String"] as? String)?.takeIf { it.isNotEmpty() }
            // TCF purpose 1 is "store and access information on a device".
            val purposes = all["IABTCF_PurposeConsents"] as? String
            val storage = if (gdpr == true && purposes != null) purposes.startsWith("1") else null
            Iab(gdpr, tcf, usp, storage)
        } catch (t: Throwable) {
            Iab(null, null, null, null)
        }
    }

    /** May the SDK keep its own random id? Asked from the app's consent first, then the consent tool's answer. */
    private fun storageAllowed(iab: Iab): Boolean {
        consent?.allowStorage?.let { return it }
        iab.storage?.let { return it }
        // Consent law applies and nobody has said yes: keep nothing.
        return !(consent?.gdprApplies == true || iab.gdpr == true)
    }

    fun consentJson(): JSONObject? {
        val c = consent
        val iab = iab()
        val gdpr = c?.gdprApplies ?: iab.gdpr
        val tcf = c?.tcString ?: iab.tcf
        val usp = c?.usPrivacy ?: iab.usp
        val storage: Boolean? = c?.allowStorage ?: iab.storage ?: if (gdpr == true) false else null
        if (gdpr == null && tcf == null && usp == null && storage == null) return null
        val o = JSONObject()
        if (gdpr != null) o.put("gdpr", gdpr)
        if (tcf != null && tcf.length <= 2000) o.put("tcf", tcf)
        if (usp != null && usp.length <= 64) o.put("usp", usp)
        if (storage != null) o.put("storage", storage)
        return o
    }

    /**
     * The SDK's own random id for this app, for frequency caps: never an account, email or advertising id. Only with
     * storage consent and never in apps for children; it is deleted when consent goes away.
     */
    fun viewer(): String? {
        val ctx = app ?: return null
        return try {
            val prefs: SharedPreferences = ctx.getSharedPreferences("quearn_ads", Context.MODE_PRIVATE)
            if (childDirected || !storageAllowed(iab())) {
                if (prefs.contains("viewer")) prefs.edit().remove("viewer").apply()
                return null
            }
            prefs.getString("viewer", null)?.let { return it }
            val bytes = ByteArray(12)
            SecureRandom().nextBytes(bytes)
            val id = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            prefs.edit().putString("viewer", id).apply()
            id
        } catch (t: Throwable) {
            null
        }
    }

    // ── Logcat ──

    /** Codes that are part of normal life (nothing to fix), so they stay out of the log. */
    private val QUIET = setOf(
        QuearnAdError.NO_FILL, "blocked", "network_off", QuearnAdError.CONSENT_DECLINED
    )

    private val HINTS = mapOf(
        QuearnAdError.INVALID_UNIT to "the ad unit ID must look like qpub-<16 digits>/<10 digits>; copy it again from your publisher account",
        QuearnAdError.INVALID_PUBLISHER to "com.quearn.ads.PUBLISHER_ID must look like qpub-<16 digits>",
        QuearnAdError.UNIT_MISMATCH to "this ad unit belongs to another publisher ID than the one in your manifest",
        "unknown_unit" to "no ad unit has this ID; copy it again from your publisher account",
        "unit_paused" to "this ad unit is paused or archived in your publisher account",
        "property_pending" to "this app is not verified or is still in review; until then only test ads show (QuearnAds.setTestMode(true))",
        "property_off" to "this app is paused, rejected or switched off in your publisher account",
        "publisher_off" to "your publisher account is not active",
        "wrong_app" to "this ad unit belongs to another app: its package name is not this app's",
        QuearnAdError.WRONG_FORMAT to "this ad unit's format does not match how it was loaded (for example a banner unit loaded as an interstitial)",
        "capped" to "this device has seen enough ads from this unit for now",
        QuearnAdError.SLOW_DOWN to "too many requests from this address; ads pause for a while",
        QuearnAdError.BAD_REQUEST to "the ad request was not understood",
        QuearnAdError.BAD_RESPONSE to "the answer from quearn.com could not be read",
        QuearnAdError.SERVER_ERROR to "quearn.com could not answer right now",
        QuearnAdError.NETWORK_ERROR to "quearn.com could not be reached",
        QuearnAdError.TIMEOUT to "quearn.com did not answer in time",
        QuearnAdError.EXPIRED to "this ad was loaded too long ago; load a new one",
        QuearnAdError.ALREADY_SHOWN to "each loaded ad shows once; load a new one for the next pause",
        QuearnAdError.ALREADY_SHOWING to "another full-screen ad is on screen",
        QuearnAdError.ACTIVITY_FINISHING to "show() needs an Activity that is on screen",
        QuearnAdError.MEDIA_ERROR to "the ad's video could not be played",
        QuearnAdError.CALLBACK_ERROR to "your callback threw an exception (caught so the app keeps running)",
        QuearnAdError.INTERNAL_ERROR to "something went wrong inside the SDK",
    )

    fun hint(code: String): String? = HINTS[code]

    /** One line in Logcat for codes a developer can act on; normal outcomes stay quiet. */
    fun report(code: String, detail: String? = null) {
        if (code in QUIET) return
        val hint = HINTS[code]
        val text = buildString {
            append(code)
            if (hint != null) append(": ").append(hint)
            if (!detail.isNullOrEmpty()) append(" (").append(detail).append(')')
        }
        Log.w(TAG, text)
    }

    fun info(text: String) {
        Log.i(TAG, text)
    }

    fun slowDown(retryAfterSec: Int) {
        quietUntil = SystemClock.elapsedRealtime() + maxOf(30, retryAfterSec) * 1000L
    }

    @Suppress("DEPRECATION")
    private fun metaData(ctx: Context): Bundle? = try {
        if (Build.VERSION.SDK_INT >= 33) {
            ctx.packageManager.getApplicationInfo(
                ctx.packageName,
                PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
            ).metaData
        } else {
            ctx.packageManager.getApplicationInfo(ctx.packageName, PackageManager.GET_META_DATA).metaData
        }
    } catch (t: Throwable) {
        null
    }
}
