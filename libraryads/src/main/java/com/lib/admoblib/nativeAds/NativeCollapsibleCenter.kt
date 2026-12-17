package com.lib.admoblib.nativeAds

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.RelativeLayout
import androidx.constraintlayout.widget.ConstraintLayout
import com.facebook.shimmer.ShimmerFrameLayout
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.lib.admoblib.AdsCallBack
import com.lib.admoblib.R
import com.lib.admoblib.databinding.CollapsibleNativeCenterLayoutBinding
import com.lib.admoblib.canLoadAds

/**
 * A collapsible native ad card with the media in the middle:
 *  - Top: icon + headline + body + "Ad" badge + chevron.
 *  - Middle: large media area.
 *  - Bottom: full-width gradient "Install" call-to-action.
 *  Tapping the chevron hides/shows only the media; the heading and CTA stay visible,
 *  and the chevron stays so the media can be expanded again.
 *
 * Usage:
 *   binding.nativeCollapsibleCenter.loadNativeCollapsibleCenter(this, getString(R.string.NativeMain), true)
 *   // or instant, from the preload pool:
 *   binding.nativeCollapsibleCenter.showNativeAd(this, getString(R.string.NativeMain), true)
 */
class NativeCollapsibleCenter @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ConstraintLayout(context, attrs, defStyleAttr) {

    lateinit var binding: CollapsibleNativeCenterLayoutBinding
    private lateinit var nativeAdView: NativeAdView
    private lateinit var NativeShimmer: ShimmerFrameLayout
    private lateinit var Laynative: RelativeLayout
    private var nativeAd: NativeAd? = null
    private var mediaExpanded = true

    /** Incremented by every load and by [onDestroy]; late ads from older requests are dropped. */
    private var requestId = 0
    private var destroyed = false
    var adscallback: AdsCallBack? = null

    init {
        initAdmob()
    }

    private fun initAdmob() {
        val inflater = LayoutInflater.from(context)
        binding = CollapsibleNativeCenterLayoutBinding.inflate(inflater, this, true)
        nativeAdView = binding.nativeAdView
        NativeShimmer = binding.footer.shimmerContainerNative
        Laynative = binding.Laynative

        // While loading, show only the shimmer placeholder (sized like a medium native
        // ad). The real ad content stays hidden until onAdLoaded, so no placeholder
        // media/text flashes behind the shimmer.
        nativeAdView.visibility = View.GONE
        NativeShimmer.visibility = View.VISIBLE
        NativeShimmer.startShimmer()

        // Chevron toggles the media area (expand / collapse with animation).
        binding.btnCollapse.setOnClickListener { toggleMedia() }
    }

    fun loadNativeCollapsibleCenter(
        activity: Context, admobNativeIds: String, status: Boolean
    ) {
        if (context.canLoadAds()) {
            when {
                status -> {
                    destroyed = false
                    val request = ++requestId
                    // Show the shimmer while the ad loads; reveal the ad only on success.
                    Laynative.visibility = View.VISIBLE
                    nativeAdView.visibility = View.GONE
                    NativeShimmer.visibility = View.VISIBLE
                    NativeShimmer.startShimmer()
                    // Keep AdChoices out of the top-right chevron.
                    val adOptions = NativeAdOptions.Builder()
                        .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_LEFT)
                        .build()
                    val adLoader = AdLoader.Builder(activity, admobNativeIds)
                        .forNativeAd { ad ->
                            if (destroyed || request != requestId) ad.destroy() else bindNativeAd(ad)
                        }
                        .withNativeAdOptions(adOptions)
                        .withAdListener(object : AdListener() {
                            override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                                if (destroyed || request != requestId) return
                                Laynative.visibility = View.GONE
                                NativeShimmer.visibility = View.GONE
                                NativeShimmer.stopShimmer()
                                super.onAdFailedToLoad(loadAdError)
                                adscallback?.onFailedToLoad(loadAdError)
                            }

                            override fun onAdLoaded() {
                                if (destroyed || request != requestId) return
                                Laynative.visibility = View.VISIBLE
                                NativeShimmer.visibility = View.GONE
                                NativeShimmer.stopShimmer()
                                nativeAdView.visibility = View.VISIBLE
                                super.onAdLoaded()
                                adscallback?.onAdLoaded()
                            }

                            override fun onAdImpression() {
                                super.onAdImpression()
                                adscallback?.onAdImpression()
                            }

                            override fun onAdClicked() {
                                super.onAdClicked()
                                adscallback?.onAdClicked()
                            }

                            override fun onAdOpened() {
                                super.onAdOpened()
                                adscallback?.onAdOpened()
                            }

                            override fun onAdClosed() {
                                super.onAdClosed()
                                adscallback?.onAdClosed()
                            }
                        })
                        .build()

                    adscallback?.onAdLoading()
                    adLoader.loadAd(AdRequest.Builder().build())
                }

                else -> {
                    Laynative.visibility = View.GONE
                }
            }
        } else {
            Laynative.visibility = View.GONE
        }
    }

    /**
     * Show a native ad instantly from the preload pool ([NativeAdPreloader]).
     * Falls back to a fresh load if nothing is preloaded, and warms the pool for next time.
     */
    fun showNativeAd(
        activity: Context, admobNativeIds: String, status: Boolean
    ) {
        if (!status || !context.canLoadAds()) {
            Laynative.visibility = View.GONE
            return
        }
        // Same AdChoices corner as a fresh load, so it never sits under the chevron.
        val preloaded = NativeAdPreloader.poll(admobNativeIds, NativeAdOptions.ADCHOICES_TOP_LEFT)
        if (preloaded != null) {
            destroyed = false
            requestId++ // ignore any load still in flight
            bindNativeAd(preloaded)
            NativeShimmer.visibility = View.GONE
            NativeShimmer.stopShimmer()
            nativeAdView.visibility = View.VISIBLE
            Laynative.visibility = View.VISIBLE
            adscallback?.onAdShownFromCache()
            adscallback?.onAdLoaded()
        } else {
            loadNativeCollapsibleCenter(activity, admobNativeIds, status)
        }
        NativeAdPreloader.preload(activity, admobNativeIds, true, NativeAdOptions.ADCHOICES_TOP_LEFT)
    }

    private fun bindNativeAd(ad: NativeAd) {
        // Release any previously bound ad.
        nativeAd?.takeIf { it !== ad }?.destroy()
        nativeAd = ad

        nativeAdView.mediaView = binding.mediaView
        nativeAdView.headlineView = binding.headline
        nativeAdView.bodyView = binding.body
        nativeAdView.iconView = binding.icon
        nativeAdView.callToActionView = binding.cta

        binding.headline.text = ad.headline
        val body = ad.body
        if (body.isNullOrEmpty()) {
            binding.body.visibility = View.GONE
        } else {
            binding.body.visibility = View.VISIBLE
            binding.body.text = body
        }
        ad.callToAction?.let { binding.cta.text = it }

        val icon = ad.icon
        if (icon != null) {
            binding.icon.setImageDrawable(icon.drawable)
            binding.icon.visibility = View.VISIBLE
        } else {
            binding.icon.visibility = View.GONE
        }

        nativeAdView.setNativeAd(ad)
    }

    private fun toggleMedia() {
        // Only the middle media area collapses; the chevron flips to point the other way.
        mediaExpanded = !mediaExpanded
        binding.mediaCard.visibility = if (mediaExpanded) View.VISIBLE else View.GONE
        binding.btnCollapse.animate().rotation(if (mediaExpanded) 0f else 180f).setDuration(150).start()
        binding.btnCollapse.contentDescription =
            context.getString(if (mediaExpanded) R.string.collapse_ad else R.string.expand_ad)
    }

    fun nativeAdsCallback(callback: AdsCallBack?) {
        adscallback = callback
    }

    // Lifecycle
    fun onResume() {
        NativeShimmer.startShimmer()
    }

    fun onPause() {
        NativeShimmer.stopShimmer()
    }

    fun onDestroy() {
        destroyed = true
        requestId++
        NativeShimmer.stopShimmer()
        nativeAd?.destroy()
        nativeAd = null
    }
}
