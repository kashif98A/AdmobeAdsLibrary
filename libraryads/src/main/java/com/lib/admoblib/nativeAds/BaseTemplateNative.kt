package com.lib.admoblib.nativeAds

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.constraintlayout.widget.ConstraintLayout
import com.facebook.shimmer.ShimmerFrameLayout
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAd
import com.lib.admoblib.AdsCallBack
import com.lib.admoblib.canLoadAds

/**
 * Shared load/show/lifecycle logic for the [TemplateView]-based native views
 * ([NativeLarge], [NativeMedium], [NativeCustom], [NativeFullScreen]).
 *
 *  - Every load shows the shimmer again, so a view that failed once can load later.
 *  - An ad that arrives after [onDestroy] (or after a newer load was started) is destroyed
 *    instead of being bound to a dead view.
 *  - The previously shown ad is destroyed when a new one is bound.
 */
abstract class BaseTemplateNative @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ConstraintLayout(context, attrs, defStyleAttr) {

    protected abstract val template: TemplateView
    protected abstract val shimmer: ShimmerFrameLayout
    protected abstract val container: View

    var adscallback: AdsCallBack? = null

    /** Incremented by every load and by [onDestroy]; stale callbacks compare against it. */
    private var requestId = 0
    private var destroyed = false

    fun nativeAdsCallback(callback: AdsCallBack?) {
        adscallback = callback
    }

    protected fun loadAd(activity: Context, adUnitId: String, status: Boolean) {
        if (!status || !context.canLoadAds()) {
            hide()
            return
        }
        destroyed = false
        showLoading()
        val request = ++requestId
        val adLoader = AdLoader.Builder(activity, adUnitId)
            .forNativeAd { ad ->
                if (isStale(request)) {
                    ad.destroy()
                    return@forNativeAd
                }
                bind(ad)
                showContent()
            }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    if (isStale(request)) return
                    hide()
                    adscallback?.onFailedToLoad(error)
                }

                override fun onAdLoaded() {
                    if (isStale(request)) return
                    showContent()
                    adscallback?.onAdLoaded()
                }

                override fun onAdImpression() {
                    adscallback?.onAdImpression()
                }

                override fun onAdClicked() {
                    adscallback?.onAdClicked()
                }

                override fun onAdOpened() {
                    adscallback?.onAdOpened()
                }

                override fun onAdClosed() {
                    adscallback?.onAdClosed()
                }
            })
            .build()
        adscallback?.onAdLoading()
        adLoader.loadAd(AdRequest.Builder().build())
    }

    /**
     * Bind a preloaded ad instantly if one is ready, otherwise fall back to [loadAd]; then
     * keep the pool warm for the next screen.
     */
    protected fun showAd(activity: Context, adUnitId: String, status: Boolean) {
        if (!status || !context.canLoadAds()) {
            hide()
            return
        }
        val preloaded = NativeAdPreloader.poll(adUnitId)
        if (preloaded != null) {
            destroyed = false
            requestId++ // ignore any load still in flight
            bind(preloaded)
            showContent()
            adscallback?.onAdShownFromCache()
            adscallback?.onAdLoaded()
        } else {
            loadAd(activity, adUnitId, status)
        }
        NativeAdPreloader.preload(activity, adUnitId, true)
    }

    private fun isStale(request: Int) = destroyed || request != requestId

    private fun bind(ad: NativeAd) {
        template.setStyles(NativeTemplateStyle.Builder().build())
        template.setNativeAd(ad) // destroys the previously bound ad
    }

    private fun showLoading() {
        container.visibility = View.VISIBLE
        template.visibility = View.GONE
        shimmer.visibility = View.VISIBLE
        shimmer.startShimmer()
    }

    private fun showContent() {
        container.visibility = View.VISIBLE
        shimmer.stopShimmer()
        shimmer.visibility = View.GONE
        template.visibility = View.VISIBLE
    }

    private fun hide() {
        shimmer.stopShimmer()
        shimmer.visibility = View.GONE
        container.visibility = View.GONE
    }

    // Lifecycle management for the native ad view
    fun onResume() {
        if (shimmer.visibility == View.VISIBLE) shimmer.startShimmer()
    }

    fun onPause() {
        shimmer.stopShimmer()
    }

    fun onDestroy() {
        destroyed = true
        requestId++
        shimmer.stopShimmer()
        template.destroyNativeAd()
    }
}
