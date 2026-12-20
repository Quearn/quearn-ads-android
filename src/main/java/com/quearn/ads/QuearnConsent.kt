package com.quearn.ads

/**
 * Consent for ads, as your consent tool decided it. Leave a value null when you do not know it.
 *
 * @property gdprApplies consent law (GDPR) applies to this user.
 * @property tcString the IAB TCF v2 consent string.
 * @property usPrivacy the US privacy string (for example "1YNN").
 * @property allowStorage may the SDK keep its own random id on the device (for frequency caps). Quearn ads are
 *   contextual: with false they still show, and no id is kept.
 * @property allowAds false stops all ad requests from this device.
 */
class QuearnConsent @JvmOverloads constructor(
    val gdprApplies: Boolean? = null,
    val tcString: String? = null,
    val usPrivacy: String? = null,
    val allowStorage: Boolean? = null,
    val allowAds: Boolean = true,
)
