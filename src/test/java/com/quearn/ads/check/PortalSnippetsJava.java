package com.quearn.ads.check;

import android.app.Activity;
import android.widget.FrameLayout;
import com.quearn.ads.QuearnAdSize;
import com.quearn.ads.QuearnAds;
import com.quearn.ads.QuearnBannerView;
import com.quearn.ads.QuearnInterstitial;
import com.quearn.ads.QuearnLoadCallback;
import com.quearn.ads.QuearnNativeAdView;
import com.quearn.ads.QuearnNativeLoader;
import com.quearn.ads.QuearnRewarded;

// Compile check only (never shipped): the Java snippets the publisher portal prints (apps/web/src/lib/network/codes.ts).
public class PortalSnippetsJava extends Activity {
    QuearnNativeAdView nativeAdView;

    void banner() {
        QuearnAds.initialize(this);

        QuearnBannerView banner = new QuearnBannerView(this);
        banner.setAdUnitId("qpub-4821930475610283/1938475602");
        banner.setAdSize(QuearnAdSize.SIZE_320_50);
        ((FrameLayout) findViewById(1)).addView(banner);
        banner.loadAd();
    }

    void interstitial() {
        QuearnInterstitial.load(this, "qpub-4821930475610283/1938475602", new QuearnLoadCallback<QuearnInterstitial>() {
            @Override public void onLoaded(QuearnInterstitial ad) {
                ad.show(PortalSnippetsJava.this);
            }
            @Override public void onFailed(String reason) {}
        });
    }

    void rewarded() {
        QuearnRewarded.load(this, "qpub-4821930475610283/1938475602", new QuearnLoadCallback<QuearnRewarded>() {
            @Override public void onLoaded(QuearnRewarded ad) {
                ad.show(PortalSnippetsJava.this, reward -> {
                    System.out.println(reward.getAmount() + " " + reward.getLabel());
                });
            }
            @Override public void onFailed(String reason) {}
        });
    }

    void nativeAd() {
        new QuearnNativeLoader(this, "qpub-4821930475610283/1938475602").load(ad -> {
            System.out.println(ad.getHeadline() + ad.getBody() + ad.getCta() + ad.getAdvertiserName() + ad.getImage());
            ad.registerView(nativeAdView);
        });
    }
}
