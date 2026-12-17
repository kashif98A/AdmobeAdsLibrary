package com.lib.admoblib

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.OnLifecycleEvent
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.appopen.AppOpenAd
import com.lib.admoblib.utiliz.AdsConstant
import com.lib.admoblib.utiliz.AdsGate

class AppOpenManager(private val application: Application, private val adId: String) :
    LifecycleObserver,
    Application.ActivityLifecycleCallbacks {
    private val TAG = "AppOpenManager"
    var appOpenAd: AppOpenAd? = null
    private val adRequest: AdRequest by lazy { AdRequest.Builder().build() }

    private var currentActivity: Activity? = null
    private var loadTimeMs = 0L
    private var isLoading = false
    private var isFirstStart = true

    init {
        application.registerActivityLifecycleCallbacks(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        loadAd()
    }

    /** App-open ads expire 4 hours after loading; drop older ones. */
    private fun hasFreshAd(): Boolean {
        if (appOpenAd != null && System.currentTimeMillis() - loadTimeMs >= AD_EXPIRY_MS) {
            appOpenAd = null
        }
        return appOpenAd != null
    }

    private fun loadAd() {
        if (hasFreshAd()) {
            Log.d(TAG, "Ad is already loaded")
            return
        }
        if (isLoading || !AdsGate.canRequestAds(application)) return
        isLoading = true

        val loadCallback = object : AppOpenAd.AppOpenAdLoadCallback() {
            override fun onAdLoaded(ad: AppOpenAd) {
                Log.d(TAG, "Ad Loaded")
                isLoading = false
                appOpenAd = ad
                loadTimeMs = System.currentTimeMillis()
            }

            override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                isLoading = false
                appOpenAd = null
                Log.d(TAG, "failed to load " + loadAdError.message)
            }
        }

        AppOpenAd.load(
            application,
            adId,
            adRequest,
            loadCallback
        )
    }

    private fun showAdIfAvailable() {
        val activity = currentActivity
        // Never over (or right after) an interstitial / another full-screen ad.
        if (!AdsGate.canShowFullScreenAd(activity)) return
        if (hasFreshAd()) {
            appOpenAd?.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    Log.d(TAG, "onAdDismissedFullScreenContent: ")
                    AdsConstant.isMainOpenShowingAd = false
                    appOpenAd = null
                    loadAd()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    AdsConstant.isMainOpenShowingAd = false
                    appOpenAd = null
                    loadAd()
                    Log.d(TAG, "onAdFailedToShowFullScreenContent: " + adError.message)
                }

                override fun onAdShowedFullScreenContent() {
                    Log.d(TAG, "onAdShowedFullScreenContent: ")
                }
            }
            AdsConstant.isMainOpenShowingAd = true
            activity?.let { appOpenAd?.show(it) }
        } else {
            Log.d(TAG, "Can not show ad.")
            loadAd()
        }
    }

    @OnLifecycleEvent(Lifecycle.Event.ON_START)
    fun onStart() {
        // Skip the cold start (splash) - only show when the user comes BACK to the app.
        if (isFirstStart) {
            isFirstStart = false
            return
        }
        showAdIfAvailable()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {
        currentActivity = activity
    }

    override fun onActivityResumed(activity: Activity) {
        currentActivity = activity
    }

    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {
        if (currentActivity == activity) currentActivity = null
    }

    private companion object {
        const val AD_EXPIRY_MS = 4 * 60 * 60 * 1000L
    }
}