package com.lib.admoblib.nativeAds

import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.lib.admoblib.AdsCallBack
import com.lib.admoblib.isNetworkConnected
import com.lib.admoblib.utiliz.AdsGate

/**
 * A tiny in-memory pool that keeps native ads ready **before** a screen needs them,
 * so they can be shown instantly (no shimmer wait) on demand.
 *
 * Typical usage:
 *  1. Warm it up early (e.g. in Application.onCreate right after MobileAds.initialize,
 *     or on the previous screen):
 *        NativeAdPreloader.preload(context, adUnitId)
 *  2. When the screen appears, show the cached ad instantly:
 *        binding.nativeLarge.showNativeAd(this, adUnitId, true)
 *
 * The pool holds one ready ad per ad-unit id. Consuming an ad automatically frees the
 * slot; call [preload] again (the show* helpers do this for you) to keep it warm.
 */
object NativeAdPreloader {
    private const val TAG = "NativeAdPreloader"

    /** Native ads expire after about an hour; don't serve older ones. */
    private const val AD_EXPIRY_MS = 55 * 60 * 1000L

    private class Entry(val ad: NativeAd, val loadedAtMs: Long)

    private val cache = HashMap<String, Entry>()
    private val loading = HashSet<String>()

    /**
     * Ads are pooled per ad unit AND per AdChoices position, so a view that needs AdChoices
     * in a specific corner (e.g. the collapsible views, whose chevron sits top-right) never
     * receives an ad laid out for another corner.
     */
    private fun key(adUnitId: String, adChoicesPlacement: Int) = "$adUnitId#$adChoicesPlacement"

    /** Load a native ad ahead of time and keep it ready for [adUnitId]. */
    @JvmStatic
    @JvmOverloads
    fun preload(
        context: Context,
        adUnitId: String,
        status: Boolean = true,
        adChoicesPlacement: Int = NativeAdOptions.ADCHOICES_TOP_RIGHT,
        callback: AdsCallBack? = null
    ) {
        if (!status) return
        if (!context.isNetworkConnected() || !AdsGate.canRequestAds(context)) {
            callback?.onFailedToLoad(null)
            return
        }
        val key = key(adUnitId, adChoicesPlacement)
        if (isReady(adUnitId, adChoicesPlacement)) {
            callback?.onAdLoaded()
            return
        }
        if (loading.contains(key)) {
            Log.d(TAG, "preload skipped, already loading: $key")
            return
        }

        loading.add(key)
        val options = NativeAdOptions.Builder()
            .setAdChoicesPlacement(adChoicesPlacement)
            .build()
        // Use application context so a preloaded ad never leaks an Activity.
        val adLoader = AdLoader.Builder(context.applicationContext, adUnitId)
            .forNativeAd { nativeAd ->
                cache[key]?.ad?.destroy()
                cache[key] = Entry(nativeAd, System.currentTimeMillis())
                loading.remove(key)
                Log.d(TAG, "preloaded native ready: $key")
                callback?.onAdLoaded()
            }
            .withNativeAdOptions(options)
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    loading.remove(key)
                    Log.d(TAG, "preload failed: $key -> ${error.message}")
                    callback?.onFailedToLoad(error)
                }
            })
            .build()
        adLoader.loadAd(AdRequest.Builder().build())
    }

    /** True when a fresh preloaded ad is ready to be shown for [adUnitId]. */
    @JvmStatic
    @JvmOverloads
    fun isReady(
        adUnitId: String,
        adChoicesPlacement: Int = NativeAdOptions.ADCHOICES_TOP_RIGHT
    ): Boolean {
        val key = key(adUnitId, adChoicesPlacement)
        val entry = cache[key] ?: return false
        if (System.currentTimeMillis() - entry.loadedAtMs >= AD_EXPIRY_MS) {
            cache.remove(key)?.ad?.destroy()
            return false
        }
        return true
    }

    /**
     * Take (and remove) the ready ad for [adUnitId], or null if none is ready.
     * The caller becomes the owner and is responsible for destroying it.
     */
    @JvmStatic
    @JvmOverloads
    fun poll(
        adUnitId: String,
        adChoicesPlacement: Int = NativeAdOptions.ADCHOICES_TOP_RIGHT
    ): NativeAd? {
        if (!isReady(adUnitId, adChoicesPlacement)) return null
        return cache.remove(key(adUnitId, adChoicesPlacement))?.ad
    }

    /** Destroy and drop the ready ads for [adUnitId] (every AdChoices position). */
    @JvmStatic
    fun clear(adUnitId: String) {
        val prefix = "$adUnitId#"
        cache.keys.filter { it.startsWith(prefix) }.forEach { cache.remove(it)?.ad?.destroy() }
    }

    /** Destroy and drop every cached ad. */
    @JvmStatic
    fun clearAll() {
        cache.values.forEach { it.ad.destroy() }
        cache.clear()
    }
}
