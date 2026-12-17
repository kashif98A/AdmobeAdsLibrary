package com.lib.admoblib.nativeAds

import android.widget.ImageView
import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import com.facebook.shimmer.ShimmerFrameLayout
import com.lib.admoblib.databinding.FullNativeLayoutBinding

/**
 * A full-screen native ad view. Drop it into any layout with
 * width/height = match_parent (typically as the only child of an Activity)
 * and call [loadNativeFullScreen] to fill the whole screen with a native ad.
 *
 * A close button is provided out of the box - use [setOnCloseClickListener]
 * to react to it (e.g. finish the hosting Activity).
 */
class NativeFullScreen @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : BaseTemplateNative(context, attrs, defStyleAttr) {

    val binding: FullNativeLayoutBinding = FullNativeLayoutBinding.inflate(LayoutInflater.from(context), this, true)
    override val template: TemplateView get() = binding.myTemplate
    override val shimmer: ShimmerFrameLayout get() = binding.footer.shimmerContainerNative
    override val container: View get() = binding.Laynative

    private val closeButton: ImageView get() = binding.btnClose

    fun loadNativeFullScreen(activity: Context, admobNativeIds: String, status: Boolean) {
        loadAd(activity, admobNativeIds, status)
    }

    /**
     * Show the full-screen native ad instantly from the preload pool ([NativeAdPreloader]),
     * falling back to a normal load; either way a fresh ad is preloaded for next time.
     */
    fun showNativeAd(activity: Context, admobNativeIds: String, status: Boolean) {
        showAd(activity, admobNativeIds, status)
    }

    /** React to the built-in close button (e.g. finish the hosting Activity). */
    fun setOnCloseClickListener(listener: OnClickListener?) {
        closeButton.setOnClickListener(listener)
    }

    /** Show or hide the built-in close button. */
    fun setCloseButtonVisible(visible: Boolean) {
        closeButton.visibility = if (visible) View.VISIBLE else View.GONE
    }
}
