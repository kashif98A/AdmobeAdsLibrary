package com.lib.admoblib

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.cardview.widget.CardView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.lib.admoblib.appOpen.AppOpenAd


fun Context.isNetworkConnected(): Boolean {
    val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        connectivityManager.activeNetwork?.let { network ->
            val networkCapabilities = connectivityManager.getNetworkCapabilities(network)
            return networkCapabilities?.run {
                hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                        hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                        hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)
            } ?: false
        }
    } else {
        connectivityManager.activeNetworkInfo?.let { networkInfo ->
            return networkInfo.isConnected
        }
    }
    return false
}

/**
 * True if an ad request may be made now: there is a network connection and the user's
 * consent status allows ads (see [com.lib.admoblib.utiliz.AdsGate.canRequestAds]).
 */
fun Context.canLoadAds(): Boolean =
    isNetworkConnected() && com.lib.admoblib.utiliz.AdsGate.canRequestAds(this)

fun showBottomSheetDialog(context: Activity, bottomSheetDialog: BottomSheetDialog) {
    val exitBtn = bottomSheetDialog.findViewById<CardView>(R.id.exitCard)
    exitBtn?.setOnClickListener {
        bottomSheetDialog.dismiss()
        // Close every screen of the app. Don't kill the process (the old exitProcess(0)):
        // that can drop analytics/Crashlytics events and database writes not yet saved.
        context.finishAffinity()
    }
    bottomSheetDialog.show()
}



