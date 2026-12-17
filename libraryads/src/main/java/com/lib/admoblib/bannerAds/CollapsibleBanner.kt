package com.lib.admoblib.bannerAds

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.AttributeSet
import android.util.DisplayMetrics
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.RelativeLayout
import androidx.constraintlayout.widget.ConstraintLayout
import com.facebook.shimmer.ShimmerFrameLayout
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.lib.admoblib.AdsCallBack
import com.lib.admoblib.databinding.AdmobBannerLayoutBinding
import com.lib.admoblib.canLoadAds
import com.lib.admoblib.utiliz.Tools

class CollapsibleBanner @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ConstraintLayout(context, attrs, defStyleAttr) {
    lateinit var binding: AdmobBannerLayoutBinding
    private var adContainerView: FrameLayout? = null
    private var footer: ShimmerFrameLayout? = null
    private var laybanner: RelativeLayout? = null
    var adscallback: AdsCallBack? = null

    // Keep reference to AdView
    private var adView: AdView? = null

    init {
        initAdmob()
    }

    private fun initAdmob() {
        val inflater = LayoutInflater.from(context)
        binding = AdmobBannerLayoutBinding.inflate(inflater, this, true)
        adContainerView = binding.adContainerView
        footer = binding.footer.shimmerContainerBanner
        laybanner = binding.laybanner
        // Keep the banner completely hidden until an ad has actually loaded, so we
        // never flash an empty container or a loading placeholder before the ad is ready.
        laybanner?.visibility = View.GONE
    }

    fun loadCollapsibleBanner(
        context: Activity,
        bannerId: String,
        status: Boolean
    ) {
        if (context.canLoadAds()) {
            if (status) {
                Tools.hideNavigationBar(context)
                adView?.destroy() // release the previous banner before replacing it
                adView = AdView(context)
                // Stay hidden while the ad is loading; the container is only revealed
                // once onAdLoaded fires. This avoids an empty/blank banner space.
                laybanner?.visibility = View.GONE
                adContainerView?.removeAllViews()

                val extras = Bundle()
                extras.putString("collapsible", "bottom")
                val adRequest = AdRequest.Builder()
                    .addNetworkExtrasBundle(AdMobAdapter::class.java, extras)
                    .build()

                adView?.adUnitId = bannerId
                adView?.setAdSize(getAdSize(context, adContainerView!!))

                adView?.adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        super.onAdLoaded()
                        // Ad loaded successfully — hide the shimmer and reveal the banner now.
                        footer?.stopShimmer()
                        footer?.visibility = View.GONE
                        adContainerView?.visibility = View.VISIBLE
                        laybanner?.visibility = View.VISIBLE
                        adscallback?.onAdLoaded()
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        super.onAdFailedToLoad(loadAdError)
                        // Load failed — keep the banner hidden, never show an empty container.
                        footer?.stopShimmer()
                        footer?.visibility = View.GONE
                        laybanner?.visibility = View.GONE
                        adscallback?.onFailedToLoad(loadAdError)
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
                }
                adscallback?.onAdLoading()
                adView?.loadAd(adRequest)

                val adContainerParams = RelativeLayout.LayoutParams(
                    RelativeLayout.LayoutParams.MATCH_PARENT,
                    RelativeLayout.LayoutParams.MATCH_PARENT
                )
                adContainerParams.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
                adContainerView?.addView(adView, adContainerParams)

            } else {
                Tools.showNavigationBar(context)
                laybanner?.visibility = View.GONE
            }
        } else {
            laybanner?.visibility = View.GONE
        }
    }

    private fun getAdSize(activity: Activity, adContainerView: FrameLayout): AdSize {
        val display = activity.windowManager.defaultDisplay
        val outMetrics = DisplayMetrics()
        display.getMetrics(outMetrics)
        val density = outMetrics.density
        var adWidthPixels = adContainerView.width.toFloat()
        if (adWidthPixels == 0f) {
            adWidthPixels = outMetrics.widthPixels.toFloat()
        }
        val adWidth = (adWidthPixels / density).toInt()
        return AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, adWidth)
    }

    fun resumeAdView() {
        adView?.resume()
    }

    fun pauseAdView() {
        adView?.pause()
    }

    fun destroyAdView() {
        adView?.destroy()
        adView = null
    }

    /**
     * Show a collapsible banner instantly from the preload pool ([BannerAdPreloader]).
     * If a preloaded banner is ready it is attached immediately (no shimmer wait);
     * otherwise it falls back to a normal fresh load. Either way a fresh banner is
     * preloaded for the next screen so it stays "on-demand fast".
     */
    fun showBanner(context: Activity, bannerId: String, status: Boolean) {
        if (!status || !context.canLoadAds()) {
            laybanner?.visibility = View.GONE
            Tools.showNavigationBar(context)
            return
        }
        val preloaded = BannerAdPreloader.poll(bannerId, collapsible = true)
        if (preloaded != null) {
            Tools.hideNavigationBar(context)
            adView?.destroy() // release the previous banner before replacing it
            adView = preloaded
            adContainerView?.removeAllViews()
            val adContainerParams = RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.MATCH_PARENT
            )
            adContainerParams.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
            adContainerView?.addView(preloaded, adContainerParams)
            footer?.stopShimmer()
            footer?.visibility = View.GONE
            // Preloaded ad is already loaded — reveal the banner immediately.
            adContainerView?.visibility = View.VISIBLE
            laybanner?.visibility = View.VISIBLE
            adscallback?.onAdShownFromCache()
            adscallback?.onAdLoaded()
        } else {
            loadCollapsibleBanner(context, bannerId, status)
        }
        // Keep the pool warm for the next screen.
        BannerAdPreloader.preload(context, bannerId, collapsible = true)
    }

    fun bannerAdsCallback(callback: AdsCallBack?) {
        adscallback = callback
    }

    /** Release the banner automatically when the hosting Activity goes away. */
    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        val host = findHostActivity()
        if (host == null || host.isFinishing || host.isDestroyed) destroyAdView()
    }

    private fun findHostActivity(): Activity? {
        var ctx: Context? = context
        while (ctx is android.content.ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }
}
