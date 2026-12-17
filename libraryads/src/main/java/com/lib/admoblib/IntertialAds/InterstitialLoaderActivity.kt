package com.lib.admoblib.IntertialAds

import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.lib.admoblib.AdsCallBack
import com.lib.admoblib.R
import com.lib.admoblib.utiliz.AdsConstant
import com.lib.admoblib.utiliz.AdsGate

/**
 * Shared "loading ad…" screen: loads an interstitial, shows it, then continues with
 * [goNext]. Subclasses only decide where "next" is.
 *
 * Safety rules:
 *  - The ad is shown only while this screen is in the foreground. If the user leaves
 *    mid-load, the ad waits and is shown when they come back to this screen.
 *  - Callbacks arriving after the screen was closed are ignored (no ad over another screen,
 *    no navigation from a dead activity).
 *  - [AdsConstant.isInterstitialAdShowing] is kept up to date so app-open ads never show on
 *    top of the interstitial.
 */
abstract class InterstitialLoaderActivity : AppCompatActivity() {

    /** Ad unit id to load; null/blank skips the ad and goes straight to [goNext]. */
    protected abstract val adUnitId: String?

    /** Continue the app flow (start the next screen, navigate, …). */
    protected abstract fun goNext()

    /** Optional listener for the interstitial's lifecycle events. */
    protected open val adsCallback: AdsCallBack? get() = null

    /** Release anything that must not outlive this screen (e.g. static callbacks). */
    protected open fun onReleased() {}

    private var interstitialAd: InterstitialAd? = null
    private var isInForeground = false
    private var showWhenResumed = false
    private var isAdShowing = false
    private var completed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.dialog_prepair_loading_ads)

        val id = adUnitId
        if (id.isNullOrBlank() || !AdsGate.canRequestAds(this)) {
            Log.d(TAG, "Skipping interstitial (no ad unit id or no consent)")
            completeAndGoNext()
            return
        }

        adsCallback?.onAdLoading()
        InterstitialAd.load(this, id, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    if (isClosed()) return
                    Log.i(TAG, "onAdLoaded")
                    interstitialAd = ad
                    adsCallback?.onAdLoaded()
                    if (isInForeground) showAd() else showWhenResumed = true
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    if (isClosed()) return
                    Log.d(TAG, "onAdFailedToLoad: $error")
                    adsCallback?.onFailedToLoad(error)
                    completeAndGoNext()
                }
            })
    }

    private fun showAd() {
        val ad = interstitialAd ?: return completeAndGoNext()
        interstitialAd = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                adsCallback?.onAdOpened()
            }

            override fun onAdImpression() {
                adsCallback?.onAdImpression()
            }

            override fun onAdClicked() {
                adsCallback?.onAdClicked()
            }

            override fun onAdDismissedFullScreenContent() {
                markAdHidden()
                adsCallback?.onAdClosed()
                completeAndGoNext()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.e(TAG, "onAdFailedToShow: ${error.message}")
                markAdHidden()
                adsCallback?.onFailedToLoad(error)
                completeAndGoNext()
            }
        }
        isAdShowing = true
        AdsConstant.isInterstitialAdShowing = true
        ad.show(this)
    }

    private fun markAdHidden() {
        isAdShowing = false
        AdsConstant.isInterstitialAdShowing = false
    }

    private fun isClosed() = completed || isFinishing || isDestroyed

    /** Runs [goNext] exactly once, then closes this screen. */
    private fun completeAndGoNext() {
        if (completed) return
        completed = true
        try {
            goNext()
        } catch (e: Exception) {
            Log.e(TAG, "Could not continue to next screen", e)
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onResume() {
        super.onResume()
        isInForeground = true
        if (showWhenResumed && !isClosed()) {
            showWhenResumed = false
            showAd()
        }
    }

    override fun onPause() {
        super.onPause()
        isInForeground = false
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Back while loading cancels the ad and stays on the current screen.
        if (isAdShowing) return
        completed = true
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onDestroy() {
        if (isAdShowing) markAdHidden()
        if (isFinishing) {
            completed = true
            onReleased()
        }
        super.onDestroy()
    }

    private companion object {
        const val TAG = "InterstitialLoader"
    }
}
