package com.lib.admoblib.IntertialAds

import android.os.Bundle
import androidx.lifecycle.MutableLiveData

/**
 * Loading screen used by [InterAdsReplaceFragment]: shows an interstitial, then posts the
 * fragment tag/name to [mutableLiveData] for the host to replace.
 */
class LoadAdsReplaceFragment : InterstitialLoaderActivity() {

    override val adUnitId: String?
        get() = ConstantAds.interstitialid

    override fun goNext() {
        val actionId = intent.getStringExtra("actionid") ?: return
        val bundle = intent.getBundleExtra("mBundle") ?: Bundle()
        mutableLiveData.postValue(MyData2(actionId, 0, bundle))
    }

    companion object {
        val TAG: String = LoadAdsReplaceFragment::class.java.name
        var mutableLiveData: MutableLiveData<MyData2> = SingleLiveEvent()
    }
}
