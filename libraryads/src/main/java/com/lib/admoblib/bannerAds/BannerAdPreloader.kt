package com.lib.admoblib.bannerAds

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.lib.admoblib.canLoadAds

/**
 * Keeps adaptive banner [AdView]s loaded **before** a screen needs them, so the banner
 * can be attached and shown instantly (no shimmer wait) on demand.
 *
 * Typical usage:
 *  1. Warm it up on the previous screen (needs an Activity for adaptive sizing):
 *        BannerAdPreloader.preload(activity, adUnitId)                 // standard
 *        BannerAdPreloader.preload(activity, adUnitId, collapsible = true) // collapsible
 *  2. When the screen appears, show it instantly:
 *        binding.adaptiveBanner.showBanner(this, adUnitId, true)
 *
 * The pool holds one ready banner per ad-unit id. The AdView is created with the
 * application context so it never leaks the Activity it was preloaded from.
 */
object BannerAdPreloader {
    private const val TAG = "BannerAdPreloader"

    /** Don't serve a preloaded banner older than this. */
    private const val AD_EXPIRY_MS = 30 * 60 * 1000L

    private val cache = HashMap<String, AdView>()
    private val readyAt = HashMap<String, Long>()
    private val loading = HashSet<String>()

    /** Standard and collapsible banners are pooled separately so a view never gets the wrong kind. */
    private fun key(adUnitId: String, collapsible: Boolean) = "$adUnitId#${if (collapsible) "c" else "s"}"

    /** Load a banner ahead of time and keep it ready for [adUnitId]. */
    @JvmStatic
    @JvmOverloads
    fun preload(
        activity: Activity,
        adUnitId: String,
        collapsible: Boolean = false,
        status: Boolean = true
    ) {
        if (!status) return
        if (!activity.canLoadAds()) return
        val key = key(adUnitId, collapsible)
        if (isReady(adUnitId, collapsible) || loading.contains(key)) {
            Log.d(TAG, "preload skipped, already ready/loading: $key")
            return
        }

        loading.add(key)
        val adView = AdView(activity.applicationContext)
        adView.adUnitId = adUnitId
        adView.setAdSize(adaptiveSize(activity))
        adView.adListener = object : AdListener() {
            override fun onAdLoaded() {
                if (!loading.remove(key)) return // already polled/cleared, or a refresh
                readyAt[key] = System.currentTimeMillis()
                Log.d(TAG, "preloaded banner ready: $key")
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
                if (!loading.remove(key)) return
                cache.remove(key)?.destroy()
                Log.d(TAG, "preload failed: $key -> ${error.message}")
            }
        }
        cache[key]?.destroy()
        cache[key] = adView

        val request = if (collapsible) {
            val extras = Bundle().apply { putString("collapsible", "bottom") }
            AdRequest.Builder().addNetworkExtrasBundle(AdMobAdapter::class.java, extras).build()
        } else {
            AdRequest.Builder().build()
        }
        adView.loadAd(request)
    }

    /** True when a fresh, loaded banner is ready to be shown for [adUnitId]. */
    @JvmStatic
    @JvmOverloads
    fun isReady(adUnitId: String, collapsible: Boolean = false): Boolean {
        val key = key(adUnitId, collapsible)
        val at = readyAt[key] ?: return false
        if (System.currentTimeMillis() - at >= AD_EXPIRY_MS) {
            readyAt.remove(key)
            cache.remove(key)?.destroy()
            return false
        }
        return cache[key] != null
    }

    /**
     * Take (and remove) the ready banner for [adUnitId], detached from any parent,
     * or null if none is ready. The caller becomes the owner and must destroy it.
     */
    @JvmStatic
    @JvmOverloads
    fun poll(adUnitId: String, collapsible: Boolean = false): AdView? {
        if (!isReady(adUnitId, collapsible)) return null
        val key = key(adUnitId, collapsible)
        readyAt.remove(key)
        val view = cache.remove(key) ?: return null
        (view.parent as? ViewGroup)?.removeView(view)
        return view
    }

    /** Destroy and drop the ready banners for [adUnitId] (standard and collapsible). */
    @JvmStatic
    fun clear(adUnitId: String) {
        for (c in listOf(false, true)) {
            val key = key(adUnitId, c)
            cache.remove(key)?.destroy()
            readyAt.remove(key)
            loading.remove(key)
        }
    }

    /** Destroy and drop every cached banner. */
    @JvmStatic
    fun clearAll() {
        cache.values.forEach { it.destroy() }
        cache.clear()
        readyAt.clear()
        loading.clear()
    }

    private fun adaptiveSize(activity: Activity): AdSize {
        val metrics = activity.resources.displayMetrics
        val adWidth = (metrics.widthPixels / metrics.density).toInt()
        return AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, adWidth)
    }
}
