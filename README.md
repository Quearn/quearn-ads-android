<p align="center"><a href="https://quearn.com/advertise/publishers/"><img src="https://quearn.com/quearn-logo.png" width="180" alt="Quearn"></a></p>

<p align="center"><strong>Ads for your Android app or game, from the Quearn publisher network.</strong></p>

# Quearn Ads for Android (`com.quearn:ads:1.0.0`)

Banner, interstitial, rewarded and native ads for Android apps and games. Kotlin, usable from Java, minSdk 21, one
dependency (`androidx.browser`). Beta: built and compile-checked, not yet run on a device.

User guide: <https://quearn.com/advertise/publishers/integrations/android/> (also in the publisher portal under Integrations → Android).

## Install

```kotlin
// settings.gradle.kts
dependencyResolutionManagement { repositories { google(); mavenCentral(); maven { url = uri("https://quearn.com/net/maven/") } } }
// app/build.gradle.kts
dependencies { implementation("com.quearn:ads:1.0.0") }
```

Manifest: `<meta-data android:name="com.quearn.ads.PUBLISHER_ID" android:value="qpub-…" />`, then
`QuearnAds.initialize(this)`.

## Layout of the source

| Path | What |
|---|---|
| `src/main/java/com/quearn/ads/` | Public API: `QuearnAds`, `QuearnBannerView`, `QuearnInterstitial`, `QuearnRewarded`, `QuearnNativeLoader`, `QuearnNativeAd`, `QuearnNativeAdView`, `QuearnImage`, `QuearnAdActivity` (the full-screen player), callbacks, `QuearnAdError`, `QuearnConsent`, `QuearnAdSize` |
| `.../internal/` | Network (`Net`, `Wire`, `Loader`, `Events`), viewability (`Visibility`), clicks (`Clicks`), pictures (`Images`), views (`Widgets`, `BannerLayout`) and the full-screen session (`FullScreen`) |
| `src/test/` | Compile checks of the Kotlin and Java snippets the portal prints. Not shipped. |
| `consumer-rules.pro` | R8 rules applied to apps that use the kit |

## How it talks to Quearn (publisher network contract v1)

- `POST https://quearn.com/api/net/v1/serve/` with `platform: "android"`, `sdk: "android-1.0.0"`, the app's package name
  as `bundle`, and `test: true` in debuggable apps. Events (`impression`, `viewable`, `reward`, `click`) go to the
  `events` address of the ad.
- Every request carries the device's WebView user agent followed by ` QuearnSDK/1.0.0`.
- Impression when the ad is drawn and at least a pixel is on screen; viewable when the ad's share of its area has stayed
  on screen for its time (`Visibility`). Banner refresh at most every 60 s, only while visible; no new request for the
  same unit within 30 s of a `no_fill`; `slow_down` pauses requests.
- Clicks: the `click` event is sent from the app; its `url` opens in a Custom Tab (system browser if none). If that does
  not answer within 2.5 s, the ad's `click` link opens instead.
- Rewards: the `reward` event is sent after `reward.seconds` of play; the app's listener runs only when the answer says
  `rewarded: true`.
- "Ad" label and "Ads by Quearn" link (to the ad's `about` page) are on every ad. No cookies, no advertising ID. A random
  per-install `viewer` id is kept only when storage consent is not refused and the app is not child-directed.

## Build

```sh
./gradlew --no-daemon assembleRelease publishReleasePublicationToLocalRepository checkSnippets
```

Needs the Android SDK (`local.properties` with `sdk.dir=…`, or `ANDROID_HOME`). The Maven layout is written to
`build/repo/`; Quearn copies it to the website so it is served at `https://quearn.com/net/maven/`. Versions: AGP 9.2.1,
Kotlin 2.2.0, Gradle 9.4.1, compileSdk 36.

## Later: Maven Central

Create a Sonatype Central account, verify the `com.quearn` namespace (a DNS TXT record on quearn.com), add signing
and publish the same artifact there; apps then need no extra repository line. Until then the Quearn Maven URL is the
only source.

## Licence

MIT. See [LICENSE](LICENSE).
