package com.lib.admoblib.utiliz

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdActivity
import com.google.android.ump.ConsentInformation
import com.google.android.ump.UserMessagingPlatform
import com.lib.admoblib.IntertialAds.InterstitialLoaderActivity

/**
 * Central checks shared by every ad format in the library:
 *  - [canRequestAds]: GDPR/UMP consent gate for ad requests.
 *  - [canShowFullScreenAd]: makes sure two full-screen ads (app-open, interstitial) never
 *    stack on top of each other.
 */
object AdsGate {

    /**
     * When false (default), ads are blocked only once UMP knows consent is required and was
     * not given. Apps that never run the consent flow keep working.
     *
     * Set to true if your app runs the consent flow ([AdmobeGdprKotlin.requestconsentfome] or
     * [GoogleMobileAdsConsentManager.gatherConsent]) before showing ads: then no ad is requested
     * until UMP has a consent answer, which is what Google requires for EEA/UK users.
     */
    @JvmStatic
    var requireConsent: Boolean = false

    /** True if an ad request is allowed under the user's consent status. */
    @JvmStatic
    fun canRequestAds(context: Context): Boolean {
        val info = UserMessagingPlatform.getConsentInformation(context.applicationContext)
        if (info.canRequestAds()) return true
        // Consent info was never requested in this install: only block in strict mode.
        return !requireConsent &&
                info.consentStatus == ConsentInformation.ConsentStatus.UNKNOWN
    }

    /** True while any full-screen ad (interstitial or app-open) is on screen. */
    @JvmStatic
    val isFullScreenAdShowing: Boolean
        get() = AdsConstant.isInterstitialAdShowing ||
                AdsConstant.isMainOpenShowingAd ||
                AdsConstant.isSplashOpenShowingAd

    /**
     * True if an app-open ad may be shown over [activity]: no other full-screen ad is showing,
     * and [activity] is not the SDK's own ad screen or the library's interstitial loading screen.
     */
    @JvmStatic
    fun canShowFullScreenAd(activity: Activity?): Boolean {
        if (activity == null || activity.isFinishing || activity.isDestroyed) return false
        if (isFullScreenAdShowing) return false
        if (activity is AdActivity || activity is InterstitialLoaderActivity) return false
        return true
    }
}
