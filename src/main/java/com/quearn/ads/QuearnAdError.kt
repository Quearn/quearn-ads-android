package com.quearn.ads

import com.quearn.ads.internal.Sdk

/**
 * Reason codes passed to `onFailed` and `onFailedToShow`. The serve endpoint's own reasons come through unchanged
 * (for example `unknown_unit`, `unit_paused`, `property_pending`, `property_off`, `publisher_off`, `wrong_app`,
 * `capped`, `blocked`, `network_off`); the constants below are the ones apps most often check.
 */
object QuearnAdError {
    /** Nothing to show right now. Normal: try again later (the SDK waits 30 seconds before asking again). */
    const val NO_FILL = "no_fill"
    /** The ad unit ID is not `qpub-` + 16 digits + `/` + 10 digits. */
    const val INVALID_UNIT = "invalid_unit"
    /** The publisher ID in the manifest is not `qpub-` + 16 digits. */
    const val INVALID_PUBLISHER = "invalid_publisher"
    /** The ad unit belongs to another publisher ID than the manifest's (a warning; the request still goes). */
    const val UNIT_MISMATCH = "unit_mismatch"
    /** The unit's format does not match the call (for example a banner unit loaded as an interstitial). */
    const val WRONG_FORMAT = "wrong_format"
    /** Consent said no ads ([QuearnConsent.allowAds] false). */
    const val CONSENT_DECLINED = "consent_declined"
    /** Too many requests from this address: ads pause for a while. */
    const val SLOW_DOWN = "slow_down"
    const val BAD_REQUEST = "bad_request"
    const val BAD_RESPONSE = "bad_response"
    const val SERVER_ERROR = "server_error"
    /** quearn.com could not be reached (offline, or the connection dropped). */
    const val NETWORK_ERROR = "network_error"
    const val TIMEOUT = "timeout"
    /** Full-screen ads keep a gap between them (at least 60 seconds, the unit's own setting when longer). */
    const val CAPPED = "capped"
    /** The ad was loaded too long ago to show; load a new one. */
    const val EXPIRED = "expired"
    /** This ad object was shown already; each loaded ad shows once. */
    const val ALREADY_SHOWN = "already_shown"
    /** Another full-screen ad is on screen. */
    const val ALREADY_SHOWING = "already_showing"
    /** show() was given an Activity that is finishing or gone. */
    const val ACTIVITY_FINISHING = "activity_finishing"
    /** The ad's video could not play (the ad falls back to its picture). */
    const val MEDIA_ERROR = "media_error"
    /** Your callback threw; the SDK caught it so the app keeps running. */
    const val CALLBACK_ERROR = "callback_error"
    const val INTERNAL_ERROR = "internal_error"

    /** A plain-English explanation of a reason code, for logs and support. */
    @JvmStatic
    fun describe(code: String): String = Sdk.hint(code) ?: code
}
