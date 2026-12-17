package com.lib.ads.data.interstitial

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.google.android.libraries.ads.mobile.sdk.common.AdRequest
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback
import com.google.android.libraries.ads.mobile.sdk.common.FullScreenContentError
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAd
import com.google.android.libraries.ads.mobile.sdk.interstitial.InterstitialAdEventCallback
import com.lib.ads.data.mapper.toAdError
import com.lib.adsimp.domain.model.AdEvent
import com.lib.adsimp.domain.model.AdLoadState
import com.lib.adsimp.domain.model.AdPlacement
import com.lib.adsimp.util.AdLogger
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InterstitialAdsRepositoryImpl @Inject constructor() : InterstitialAdsRepository {

    // Next-Gen SDK callbacks arrive on a background thread, so shared state is guarded by
    // [lock] and anything that touches the UI is posted to the main thread.
    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var interstitialAd: InterstitialAd? = null
    @Volatile private var loadedAtMs: Long = 0L
    @Volatile private var lastShownAtMs: Long = 0L

    private val _loadState = MutableStateFlow<AdLoadState<Unit>>(AdLoadState.Idle)
    override val loadState: StateFlow<AdLoadState<Unit>> = _loadState.asStateFlow()

    private val _events = MutableSharedFlow<AdEvent>(extraBufferCapacity = 8)
    override val events: SharedFlow<AdEvent> = _events.asSharedFlow()

    override fun isReady(): Boolean = synchronized(lock) {
        if (interstitialAd == null) return false
        if (SystemClock.elapsedRealtime() - loadedAtMs >= AD_EXPIRY_MS) {
            // Interstitials expire after an hour; drop it so a fresh one can load.
            interstitialAd = null
            _loadState.value = AdLoadState.Idle
            return false
        }
        true
    }

    override fun load(adUnitId: String) {
        synchronized(lock) {
            if (isReady() || _loadState.value is AdLoadState.Loading) {
                AdLogger.d("Interstitial already ready/loading; skipping load")
                return
            }
            _loadState.value = AdLoadState.Loading
        }
        _events.tryEmit(AdEvent.Loading)
        AdLogger.d("Loading interstitial: $adUnitId")

        InterstitialAd.load(
            AdRequest.Builder(adUnitId).build(),
            object : AdLoadCallback<InterstitialAd> {
                override fun onAdLoaded(ad: InterstitialAd) {
                    synchronized(lock) {
                        interstitialAd = ad
                        loadedAtMs = SystemClock.elapsedRealtime()
                        _loadState.value = AdLoadState.Success(Unit)
                    }
                    _events.tryEmit(AdEvent.Loaded)
                    AdLogger.d("Interstitial loaded")
                }

                override fun onAdFailedToLoad(adError: LoadAdError) {
                    val mapped = adError.toAdError()
                    synchronized(lock) {
                        interstitialAd = null
                        _loadState.value = AdLoadState.Failed(mapped)
                    }
                    _events.tryEmit(AdEvent.FailedToLoad(mapped))
                    AdLogger.w("Interstitial failed to load: ${mapped.message}")
                }
            },
        )
    }

    override fun show(
        activity: Activity,
        minIntervalSeconds: Long,
        placement: AdPlacement,
        onDismiss: () -> Unit,
    ): Boolean {
        // Take the ad atomically: a second show() (e.g. a double tap) finds nothing and just
        // continues, instead of re-showing it and overwriting the first caller's callback.
        val ad: InterstitialAd
        synchronized(lock) {
            if (!isReady()) {
                AdLogger.d("Interstitial not ready for '${placement.key}', continuing")
                onDismiss()
                return false
            }
            val now = SystemClock.elapsedRealtime()
            val withinCap = lastShownAtMs != 0L && now - lastShownAtMs < minIntervalSeconds * 1000
            if (withinCap) {
                AdLogger.d("Interstitial throttled for '${placement.key}', continuing")
                onDismiss()
                return false
            }
            ad = interstitialAd!!
            interstitialAd = null
            _loadState.value = AdLoadState.Idle
        }

        // onDismiss usually navigates; always run it once, on the main thread.
        val finished = java.util.concurrent.atomic.AtomicBoolean(false)
        fun finish() {
            if (finished.compareAndSet(false, true)) mainHandler.post(onDismiss)
        }

        ad.adEventCallback = object : InterstitialAdEventCallback {
            override fun onAdShowedFullScreenContent() {
                lastShownAtMs = SystemClock.elapsedRealtime()
                _events.tryEmit(AdEvent.Opened)
            }

            override fun onAdDismissedFullScreenContent() {
                _events.tryEmit(AdEvent.Dismissed)
                finish()
            }

            override fun onAdFailedToShowFullScreenContent(fullScreenContentError: FullScreenContentError) {
                _events.tryEmit(AdEvent.FailedToLoad(fullScreenContentError.toAdError()))
                AdLogger.w("Interstitial failed to show: ${fullScreenContentError.message}")
                finish()
            }

            override fun onAdImpression() {
                _events.tryEmit(AdEvent.Impression)
            }

            override fun onAdClicked() {
                _events.tryEmit(AdEvent.Clicked)
            }
        }

        ad.show(activity)
        return true
    }

    override fun clear() {
        synchronized(lock) {
            interstitialAd = null
            _loadState.value = AdLoadState.Idle
        }
    }

    private companion object {
        const val AD_EXPIRY_MS = 60 * 60 * 1000L
    }
}
