package com.lib.admoblib.IntertialAds

import android.content.Intent
import com.lib.admoblib.AdsCallBack

/** Loading screen used by [InterAds.startLoadAdActivity]: shows an interstitial, then starts the next activity. */
class LoadAdsActivity : InterstitialLoaderActivity() {

    override val adUnitId: String?
        get() = intent.getStringExtra(ConstantAds.interstitialid)

    override val adsCallback: AdsCallBack?
        get() = adsCallBack

    override fun goNext() {
        val nextClassName = intent.getStringExtra(ConstantAds.nextClassName) ?: return
        val next = Intent(this, Class.forName(nextClassName)).apply {
            putExtra(ConstantAds.position, intent.getIntExtra(ConstantAds.position, 0))
            putExtra(ConstantAds.KeyOne, intent.getStringExtra(ConstantAds.KeyOne))
            putExtra(ConstantAds.KeyTwo, intent.getIntExtra(ConstantAds.KeyTwo, 0))
        }
        startActivity(next)
    }

    override fun onReleased() {
        adsCallBack = null // release to avoid leaking a captured Activity
    }

    companion object {
        const val TAG = "LoadAdsActivity"

        /**
         * Optional lifecycle callback for the interstitial shown by this activity.
         * Set it (e.g. via [InterAds.startLoadAdActivity]) before launching the activity.
         */
        var adsCallBack: AdsCallBack? = null
    }
}
