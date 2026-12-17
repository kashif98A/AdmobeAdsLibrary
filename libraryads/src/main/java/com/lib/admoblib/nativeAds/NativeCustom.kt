package com.lib.admoblib.nativeAds

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import com.facebook.shimmer.ShimmerFrameLayout
import com.lib.admoblib.databinding.CustomNativeLayoutBinding

/**
 * A compact, media-on-the-left native ad card (headline + body on the right and a
 * call-to-action underneath).
 *
 * Usage:
 *   binding.nativeCustom.loadNativeCustom(this, getString(R.string.NativeMain), true)
 *   // or, for an instant preloaded ad:
 *   binding.nativeCustom.showNativeAd(this, getString(R.string.NativeMain), true)
 */
class NativeCustom @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : BaseTemplateNative(context, attrs, defStyleAttr) {

    val binding: CustomNativeLayoutBinding = CustomNativeLayoutBinding.inflate(LayoutInflater.from(context), this, true)
    override val template: TemplateView get() = binding.myTemplate
    override val shimmer: ShimmerFrameLayout get() = binding.footer.shimmerContainerNative
    override val container: View get() = binding.Laynative

    fun loadNativeCustom(activity: Context, admobNativeIds: String, status: Boolean) {
        loadAd(activity, admobNativeIds, status)
    }

    /**
     * Show a native ad instantly from the preload pool ([NativeAdPreloader]), falling back to
     * a normal load; either way a fresh ad is preloaded for the next screen.
     */
    fun showNativeAd(activity: Context, admobNativeIds: String, status: Boolean) {
        showAd(activity, admobNativeIds, status)
    }
}
