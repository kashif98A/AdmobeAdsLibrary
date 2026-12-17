package com.lib.admoblib.IntertialAds

import android.os.Bundle
import androidx.lifecycle.MutableLiveData

/**
 * Loading screen used by [InterAdsFragment.startLoadAdFagment]: shows an interstitial, then
 * posts the navigation action id to [mutableLiveData] for the host to navigate.
 */
class LoadAdsFragment : InterstitialLoaderActivity() {

    override val adUnitId: String?
        get() = ConstantAds.interstitialid

    override fun goNext() {
        val actionId = intent.getIntExtra("actionid", 0)
        val bundle = intent.getBundleExtra("mBundle") ?: Bundle()
        mutableLiveData.postValue(MyData(actionId, 0, bundle))
    }

    companion object {
        val TAG: String = LoadAdsFragment::class.java.name
        var mutableLiveData: MutableLiveData<MyData> = SingleLiveEvent()
    }
}
