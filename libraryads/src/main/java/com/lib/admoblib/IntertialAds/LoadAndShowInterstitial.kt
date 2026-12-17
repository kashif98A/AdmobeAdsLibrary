package com.lib.admoblib.IntertialAds

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.lib.admoblib.AdsCallBack
import com.lib.admoblib.isNetworkConnected
import com.lib.admoblib.utiliz.AdsConstant
import com.lib.admoblib.utiliz.AdsGate


class LoadAndShowInterstitial {
    companion object {
        private var mInterstitialAd: InterstitialAd? = null
        private var loadedAtMs = 0L
        private var isLoading = false
        private const val TAG = "InterstitialAds"

        /** Interstitials expire after one hour; showing an older one earns nothing. */
        private const val AD_EXPIRY_MS = 60 * 60 * 1000L

        /** True when an interstitial is loaded, not expired, and ready to show. */
        fun isInterstitialReady(): Boolean {
            if (mInterstitialAd != null && System.currentTimeMillis() - loadedAtMs >= AD_EXPIRY_MS) {
                mInterstitialAd = null
                ConstantAds.isInterstitialAvailble = false
            }
            return mInterstitialAd != null
        }

        private fun Activity.isGone() = isFinishing || isDestroyed

        /**
         * Load an interstitial ad. Fires the [callback] lifecycle events:
         * [AdsCallBack.onAdLoading] before the request, then [AdsCallBack.onAdLoaded]
         * or [AdsCallBack.onFailedToLoad].
         */
        @JvmStatic
        @JvmOverloads
        fun loadInterstitialAd(context: Context, id: String, callback: AdsCallBack? = null) {
            if (isInterstitialReady()) {
                callback?.onAdLoaded()
                return
            }
            if (isLoading) return
            if (!context.isNetworkConnected() || !AdsGate.canRequestAds(context)) {
                callback?.onFailedToLoad(null)
                return
            }
            isLoading = true
            callback?.onAdLoading()
            val adRequest = AdRequest.Builder().build()
            InterstitialAd.load(context, id, adRequest, object : InterstitialAdLoadCallback() {
                override fun onAdFailedToLoad(adError: LoadAdError) {
                    Log.d(TAG, "onFailedToLoad: ${adError.message}")
                    isLoading = false
                    mInterstitialAd = null
                    ConstantAds.isInterstitialAvailble = false
                    callback?.onFailedToLoad(adError)
                }

                override fun onAdLoaded(interstitialAd: InterstitialAd) {
                    Log.d(TAG, "onAdLoaded")
                    isLoading = false
                    ConstantAds.isInterstitialAvailble = true
                    mInterstitialAd = interstitialAd
                    loadedAtMs = System.currentTimeMillis()
                    callback?.onAdLoaded()
                }
            })
        }

        /**
         * Show the already-loaded interstitial and report every full-screen event through
         * [callback]: [AdsCallBack.onAdOpened] (shown), [AdsCallBack.onAdImpression],
         * [AdsCallBack.onAdClicked], [AdsCallBack.onAdClosed] (dismissed) and
         * [AdsCallBack.onFailedToLoad] (failed to show). [onDismissed] always runs when the
         * flow finishes (whether the ad showed, failed, or none was ready) — use it to
         * continue navigation.
         */
        @JvmStatic
        @JvmOverloads
        fun showInterstitial(
            activity: Activity,
            callback: AdsCallBack? = null,
            onDismissed: () -> Unit
        ) {
            val ad = if (isInterstitialReady()) mInterstitialAd else null
            if (ad != null && !activity.isGone() && !AdsGate.isFullScreenAdShowing) {
                // Consume the ad up front so a second tap can't show it twice.
                mInterstitialAd = null
                ConstantAds.isInterstitialAvailble = false
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdShowedFullScreenContent() {
                        Log.d(TAG, "onAdShowedFullScreenContent")
                        callback?.onAdOpened()
                    }

                    override fun onAdImpression() {
                        Log.d(TAG, "onAdImpression")
                        callback?.onAdImpression()
                    }

                    override fun onAdClicked() {
                        Log.d(TAG, "onAdClicked")
                        callback?.onAdClicked()
                    }

                    override fun onAdDismissedFullScreenContent() {
                        Log.d(TAG, "onAdDismissedFullScreenContent")
                        AdsConstant.isInterstitialAdShowing = false
                        callback?.onAdClosed()
                        onDismissed()
                    }

                    override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                        Log.d(TAG, "onAdFailedToShow: ${adError.message}")
                        AdsConstant.isInterstitialAdShowing = false
                        callback?.onFailedToLoad(adError)
                        onDismissed()
                    }
                }
                AdsConstant.isInterstitialAdShowing = true
                ad.show(activity)
            } else {
                // No ad available (or the screen is gone / another ad is up) -> just continue.
                onDismissed()
            }
        }

        /**
         * Convenience: load an interstitial and show it as soon as it is ready. Reports the
         * same [callback] events as [loadInterstitialAd] + [showInterstitial]. If loading
         * fails, [onDismissed] runs immediately so the app keeps flowing.
         */
        @JvmStatic
        @JvmOverloads
        fun loadAndShowInterstitial(
            activity: Activity,
            id: String,
            callback: AdsCallBack? = null,
            onDismissed: () -> Unit
        ) {
            if (isInterstitialReady()) {
                showInterstitial(activity, callback, onDismissed)
                return
            }
            if (!activity.isNetworkConnected() || !AdsGate.canRequestAds(activity)) {
                callback?.onFailedToLoad(null)
                onDismissed()
                return
            }
            callback?.onAdLoading()
            val adRequest = AdRequest.Builder().build()
            InterstitialAd.load(activity, id, adRequest, object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(interstitialAd: InterstitialAd) {
                    Log.d(TAG, "onAdLoaded")
                    callback?.onAdLoaded()
                    if (activity.isGone()) {
                        // The user already left: keep the ad for the next show instead of
                        // popping it up over another screen.
                        mInterstitialAd = interstitialAd
                        loadedAtMs = System.currentTimeMillis()
                        ConstantAds.isInterstitialAvailble = true
                        return
                    }
                    mInterstitialAd = interstitialAd
                    loadedAtMs = System.currentTimeMillis()
                    showInterstitial(activity, callback, onDismissed)
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    Log.d(TAG, "onFailedToLoad: ${adError.message}")
                    callback?.onFailedToLoad(adError)
                    if (!activity.isGone()) onDismissed()
                }
            })
        }
    }
}
