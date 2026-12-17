package com.lib.admoblib.nativeAds

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RelativeLayout
import androidx.annotation.IdRes
import androidx.annotation.LayoutRes
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

import com.facebook.shimmer.ShimmerFrameLayout
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.lib.admoblib.R
import com.lib.admoblib.canLoadAds
import java.util.Locale


class AdmobNativeAdAdapter(private val param: Param) : RecyclerViewAdapterWrapper(param.adapter) {

    companion object {
        private const val TYPE_FB_NATIVE_ADS = 900
        private const val DEFAULT_AD_ITEM_INTERVAL = 4

        fun isValidPhoneNumber(target: CharSequence): Boolean {
            return target.length == 10 && android.util.Patterns.PHONE.matcher(target).matches()
        }
    }

//    private val context: Context = param.adapter.context

    init {
        assertConfig()
        setSpanAds()
    }

    private fun assertConfig() {
        param.gridLayoutManager?.let {
            val nCol = it.spanCount
            if (param.adItemInterval % nCol != 0) {
                throw IllegalArgumentException("The adItemInterval (${param.adItemInterval}) is not divisible by number of columns in GridLayoutManager ($nCol)")
            }
        }
    }

    private fun convertAdPosition2OrgPosition(position: Int): Int {
        return position - (position + 1) / (param.adItemInterval + 1)
    }

    override fun getItemCount(): Int {
        val realCount = super.getItemCount()
        return realCount + realCount / param.adItemInterval
    }

    override fun getItemViewType(position: Int): Int {
        return if (isAdPosition(position)) {
            TYPE_FB_NATIVE_ADS
        } else {
            super.getItemViewType(convertAdPosition2OrgPosition(position))
        }
    }

    override fun isWrappedHolder(holder: RecyclerView.ViewHolder): Boolean = holder !is AdViewHolder

    override fun getItemId(position: Int): Long {
        return if (isAdPosition(position)) RecyclerView.NO_ID
        else super.getItemId(convertAdPosition2OrgPosition(position))
    }

    private fun isAdPosition(position: Int): Boolean {
        return (position + 1) % (param.adItemInterval + 1) == 0
    }

    private fun onBindAdViewHolder(holder: RecyclerView.ViewHolder) {
        val adHolder = holder as AdViewHolder

        if (!adHolder.context.canLoadAds()) {
            adHolder.adContainer.visibility = View.GONE
            return
        }
        adHolder.adContainer.visibility = View.VISIBLE
        if (param.forceReloadAdOnBind || !adHolder.loaded) {
            // A recycled holder may still have an older request in flight; only the latest
            // request may bind into it.
            val request = ++adHolder.requestId
            adHolder.nativeShimmer.visibility = View.VISIBLE
            val adLoader = AdLoader.Builder(adHolder.context, param.admobNativeId)
                .forNativeAd { nativeAd ->
                    if (request != adHolder.requestId) {
                        nativeAd.destroy()
                        return@forNativeAd
                    }
                    val styles = NativeTemplateStyle.Builder()
                        .withPrimaryTextSize(11f)
                        .withSecondaryTextSize(10f)
                        .withTertiaryTextSize(6f)
                        .withCallToActionTextSize(11f)
                        .build()

                    // layout 0 = small, 1 = medium, 2 = large. Only small and medium
                    // templates exist, so medium/large both use the (larger) medium view.
                    val active: TemplateView
                    val inactive: TemplateView
                    if (param.layout == 0) {
                        active = adHolder.templateSmall
                        inactive = adHolder.templateMedium
                    } else {
                        active = adHolder.templateMedium
                        inactive = adHolder.templateSmall
                    }
                    inactive.visibility = View.GONE
                    active.setStyles(styles)
                    active.setNativeAd(nativeAd)
                    active.visibility = View.VISIBLE
                    adHolder.nativeShimmer.visibility = View.GONE

                    adHolder.loaded = true
                }
                .withAdListener(object : AdListener() {
                    override fun onAdFailedToLoad(errorCode: LoadAdError) {
                        Log.e("admobnative", "error: $errorCode")
                        if (request != adHolder.requestId) return
                        adHolder.adContainer.visibility = View.GONE
                    }
                })
                .withNativeAdOptions(NativeAdOptions.Builder().build())
                .build()
            adLoader.loadAd(AdRequest.Builder().build())
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is AdViewHolder) {
            // Release the ad; the next bind loads a fresh one.
            holder.requestId++
            holder.templateSmall.destroyNativeAd()
            holder.templateMedium.destroyNativeAd()
            holder.loaded = false
        }
        super.onViewRecycled(holder)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (getItemViewType(position) == TYPE_FB_NATIVE_ADS) {
            onBindAdViewHolder(holder)
        } else {
            super.onBindViewHolder(holder, convertAdPosition2OrgPosition(position))
        }
    }

    private fun onCreateAdViewHolder(parent: ViewGroup): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val adLayoutOutline = inflater.inflate(param.itemContainerLayoutRes, parent, false)
        val vg = adLayoutOutline.findViewById<ViewGroup>(param.itemContainerId)

        val adLayoutContent = inflater.inflate(R.layout.item_admob_native_ad, parent, false) as LinearLayout
        vg.addView(adLayoutContent)
        return AdViewHolder(adLayoutOutline)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == TYPE_FB_NATIVE_ADS) {
            onCreateAdViewHolder(parent)
        } else {
            super.onCreateViewHolder(parent, viewType)
        }
    }

    private fun setSpanAds() {
        param.gridLayoutManager?.let {
            val spl = it.spanSizeLookup
            it.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    // Ads take a full row; content rows keep the app's own span sizes.
                    return if (isAdPosition(position)) {
                        it.spanCount
                    } else {
                        spl.getSpanSize(convertAdPosition2OrgPosition(position))
                    }
                }
            }
        }
    }

    fun isNetworkConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return if (cm != null) {
            if (Build.VERSION.SDK_INT < 23) {
                val ni = cm.activeNetworkInfo
                ni?.isConnected == true && (ni.type == ConnectivityManager.TYPE_WIFI || ni.type == ConnectivityManager.TYPE_MOBILE)
            } else {
                val n = cm.activeNetwork
                val nc = cm.getNetworkCapabilities(n)
                nc?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true || nc?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true || nc?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true || nc?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true || nc?.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) == true
            }
        } else {
            false
        }
    }

    class Param {
        lateinit var admobNativeId: String
        lateinit var adapter: RecyclerView.Adapter<*>
        var adItemInterval: Int = DEFAULT_AD_ITEM_INTERVAL
        var forceReloadAdOnBind: Boolean = false
        var layout: Int = 0

        @LayoutRes
        var itemContainerLayoutRes: Int = R.layout.item_admob_native_ad_outline

        @IdRes
        var itemContainerId: Int = R.id.ad_container

        var gridLayoutManager: GridLayoutManager? = null
    }

    class Builder private constructor(private val param: Param) {
        companion object {
            fun with(placementId: String, wrapped: RecyclerView.Adapter<*>, layout: String): Builder {
                val param = Param()
                param.admobNativeId = placementId
                param.adapter = wrapped
                param.layout = when (layout.lowercase(Locale.getDefault())) {
                    "small" -> 0
                    "medium" -> 1
                    else -> 2
                }
                return Builder(param)
            }
        }

        fun adItemInterval(interval: Int) = apply { param.adItemInterval = interval }

        fun adLayout(@LayoutRes layoutContainerRes: Int, @IdRes itemContainerId: Int) = apply {
            param.itemContainerLayoutRes = layoutContainerRes
            param.itemContainerId = itemContainerId
        }

        fun build(): AdmobNativeAdAdapter = AdmobNativeAdAdapter(param)

        fun enableSpanRow(layoutManager: GridLayoutManager) = apply {
            param.gridLayoutManager = layoutManager
        }


        fun forceReloadAdOnBind(forced: Boolean) = apply {
            param.forceReloadAdOnBind = forced
        }
    }

    private class AdViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val templateMedium: TemplateView = view.findViewById(R.id.my_template)
        val templateSmall: TemplateView = view.findViewById(R.id.my_template_small)
        val nativeShimmer: ShimmerFrameLayout = view.findViewById(R.id.load_native)
        val layNative: RelativeLayout = view.findViewById(R.id.Laynative)
        var loaded = false
        var requestId = 0
        val adContainer: LinearLayout = view.findViewById(R.id.native_ad_container)

        val context: Context
            get() = adContainer.context
    }
}
