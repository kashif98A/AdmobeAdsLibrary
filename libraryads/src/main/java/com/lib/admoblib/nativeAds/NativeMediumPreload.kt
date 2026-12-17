package com.lib.admoblib.nativeAds

import android.app.Activity
import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.RelativeLayout
import androidx.constraintlayout.widget.ConstraintLayout
import com.facebook.shimmer.ShimmerFrameLayout
import com.lib.admoblib.AdsCallBack
import com.lib.admoblib.databinding.SmellNativeLayoutBinding

/**
 * Medium native view with an explicit two-step flow: [preloadAd] warms an ad into
 * [NativeAdPreloader], then [showCachedAd] shows it. The view owns the ad it shows, so
 * another screen can't destroy it, and it is released in [onDestroy].
 */
class NativeMediumPreload @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ConstraintLayout(context, attrs, defStyleAttr) {

    val binding: SmellNativeLayoutBinding =
        SmellNativeLayoutBinding.inflate(LayoutInflater.from(context), this, true)
    private val nativetemplate: TemplateView get() = binding.myTemplate
    private val nativeShimmer: ShimmerFrameLayout get() = binding.footer.shimmerContainerNative
    private val layNative: RelativeLayout get() = binding.Laynative
    var adscallback: AdsCallBack? = null
    private var adUnitId: String? = null

    fun preloadAd(activity: Activity, admobNativeIds: String, status: Boolean) {
        if (!status) {
            nativeShimmer.visibility = View.GONE
            layNative.visibility = View.GONE
            return
        }
        adUnitId = admobNativeIds
        NativeAdPreloader.preload(activity, admobNativeIds, true, callback = adscallback)
    }

    fun showCachedAd() {
        val cachedAd = adUnitId?.let { NativeAdPreloader.poll(it) }
        if (cachedAd != null) {
            nativetemplate.setStyles(NativeTemplateStyle.Builder().build())
            nativetemplate.setNativeAd(cachedAd) // destroys the previously shown ad
            nativeShimmer.stopShimmer()
            nativeShimmer.visibility = View.GONE
            nativetemplate.visibility = View.VISIBLE
            layNative.visibility = View.VISIBLE
        } else {
            layNative.visibility = View.GONE
        }
    }

    fun nativeAdsCallback(callback: AdsCallBack?) {
        adscallback = callback
    }

    // Lifecycle management
    fun onResume() {
        if (nativeShimmer.visibility == View.VISIBLE) nativeShimmer.startShimmer()
    }

    fun onPause() {
        nativeShimmer.stopShimmer()
    }

    fun onDestroy() {
        nativeShimmer.stopShimmer()
        nativetemplate.destroyNativeAd() // only this view's ad, never another screen's
    }
}
