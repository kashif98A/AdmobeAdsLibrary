package com.lib.admoblib.nativeAds

import android.app.Activity
import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import com.facebook.shimmer.ShimmerFrameLayout
import com.lib.admoblib.databinding.SmellNativeLayoutBinding
import com.lib.admoblib.utiliz.Tools

class NativeMedium @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : BaseTemplateNative(context, attrs, defStyleAttr) {

    val binding: SmellNativeLayoutBinding = SmellNativeLayoutBinding.inflate(LayoutInflater.from(context), this, true)
    override val template: TemplateView get() = binding.myTemplate
    override val shimmer: ShimmerFrameLayout get() = binding.footer.shimmerContainerNative
    override val container: View get() = binding.Laynative

    fun loadNativeMedium(activity: Activity, admobNativeIds: String, status: Boolean) {
        if (status) Tools.hideNavigationBar(activity) else Tools.showNavigationBar(activity)
        loadAd(activity, admobNativeIds, status)
    }

    /**
     * Show a native ad instantly from the preload pool ([NativeAdPreloader]), falling back to
     * a normal load; either way a fresh ad is preloaded for the next screen.
     */
    fun showNativeAd(activity: Activity, admobNativeIds: String, status: Boolean) {
        if (status) Tools.hideNavigationBar(activity) else Tools.showNavigationBar(activity)
        showAd(activity, admobNativeIds, status)
    }

    fun destroyNative() {
        template.destroyNativeAd()
    }
}
