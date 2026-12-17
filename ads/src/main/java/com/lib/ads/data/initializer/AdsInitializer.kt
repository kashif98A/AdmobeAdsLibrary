package com.lib.ads.data.initializer

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.lib.ads.BuildConfig
import com.lib.adsimp.domain.config.AdsConfigRepository
import com.lib.adsimp.domain.model.AdsConfig
import com.lib.adsimp.util.AdLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Initializes the GMA Next-Gen SDK exactly once, on a background thread (required by
 * the SDK to avoid ANRs), and only when the user's consent allows ad requests.
 *
 * Typical setup:
 * ```
 * // Application.onCreate
 * adsInitializer.initialize()
 * // First Activity.onCreate (shows the GDPR form when required, then initializes)
 * adsInitializer.gatherConsent(this)
 * ```
 * Ad loaders call [awaitInitialized], which returns false (never hangs) when ads are
 * blocked by consent or initialization failed.
 */
@Singleton
class AdsInitializer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val configRepository: AdsConfigRepository,
) {
    enum class State { NOT_STARTED, RUNNING, READY, BLOCKED }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val started = AtomicBoolean(false)

    private val _state = MutableStateFlow(State.NOT_STARTED)
    val state: StateFlow<State> = _state.asStateFlow()

    /** True once the SDK is initialized and ads may be requested. */
    val initialized: StateFlow<Boolean> = _state
        .map { it == State.READY }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /**
     * When false (default), the SDK is blocked only once UMP knows consent is required and
     * was not given, so apps that never run [gatherConsent] keep working. Set to true when
     * the app always runs [gatherConsent] first: then nothing initializes until UMP has an
     * answer, which is what Google requires for EEA/UK users.
     */
    var requireConsent: Boolean = false

    private val consentInformation: ConsentInformation
        get() = UserMessagingPlatform.getConsentInformation(context)

    /** True if an ad request is allowed under the user's consent status. */
    fun canRequestAds(): Boolean {
        val info = consentInformation
        if (info.canRequestAds()) return true
        return !requireConsent && info.consentStatus == ConsentInformation.ConsentStatus.UNKNOWN
    }

    /** Idempotent. Safe to call from Application.onCreate; retried after a blocked attempt. */
    fun initialize() {
        if (_state.value == State.READY) return
        if (!started.compareAndSet(false, true)) return
        _state.value = State.RUNNING
        scope.launch {
            if (!canRequestAds()) {
                AdLogger.d("Ads blocked until the user gives consent")
                block()
                return@launch
            }
            // Pull the freshest config first (bounded by a timeout inside refresh()).
            val config = runCatching { configRepository.refresh() }
                .getOrDefault(configRepository.currentConfig())
            warnIfTestIdsInRelease(config)

            runCatching {
                MobileAds.initialize(
                    context,
                    InitializationConfig.Builder(config.applicationId).build(),
                ) {
                    _state.value = State.READY
                    AdLogger.d("GMA Next-Gen SDK initialized (appId=${config.applicationId})")
                }
            }.onFailure {
                AdLogger.e("GMA Next-Gen SDK failed to initialize", it)
                block()
            }
        }
    }

    private fun block() {
        _state.value = State.BLOCKED
        started.set(false) // allow a later retry, e.g. after consent is given
    }

    /**
     * Request consent info, show the UMP form if required, then [initialize] if ads are
     * allowed. [onComplete] receives whether ads may be requested. Call it on every app
     * launch from your first Activity.
     */
    @JvmOverloads
    fun gatherConsent(activity: Activity, onComplete: ((canRequestAds: Boolean) -> Unit)? = null) {
        val params = ConsentRequestParameters.Builder().build()
        consentInformation.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                    formError?.let { AdLogger.w("Consent form error: ${it.message}") }
                    finishConsent(onComplete)
                }
            },
            { requestError ->
                AdLogger.w("Consent info update failed: ${requestError.message}")
                finishConsent(onComplete)
            },
        )
    }

    private fun finishConsent(onComplete: ((Boolean) -> Unit)?) {
        val allowed = canRequestAds()
        if (allowed) initialize()
        onComplete?.invoke(allowed)
    }

    /**
     * Suspends until the SDK is ready (true) or blocked (false), kicking off initialization
     * if needed. Never suspends forever.
     */
    suspend fun awaitInitialized(): Boolean {
        if (_state.value == State.READY) return true
        initialize()
        return _state.first { it == State.READY || it == State.BLOCKED } == State.READY
    }

    private fun warnIfTestIdsInRelease(config: AdsConfig) {
        if (!BuildConfig.DEBUG && !config.testMode &&
            config.applicationId == AdsConfig.TEST_APP_ID
        ) {
            // Not via AdLogger: this must be visible in release builds.
            Log.w(
                "AdsModule",
                "Using Google's TEST AdMob app id in a release build: no revenue will be earned. " +
                    "Set ads_application_id and the unit ids in Remote Config.",
            )
        }
    }
}
