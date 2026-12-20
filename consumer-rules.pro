# Quearn Ads: rules applied to apps that shrink their code. Android creates these classes by name (the banner from
# layout XML, the full-screen player from the manifest), so they keep their names and constructors.
-keep public class com.quearn.ads.QuearnBannerView {
    public <init>(...);
}
-keep public class com.quearn.ads.QuearnNativeAdView {
    public <init>(...);
}
-keep class com.quearn.ads.QuearnAdActivity
