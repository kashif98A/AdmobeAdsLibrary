package com.lib.ads.data.config

import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.lib.adsimp.domain.config.AdsConfigRepository
import com.lib.adsimp.domain.model.AdsConfig
import com.lib.adsimp.util.AdLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * [AdsConfigRepository] backed by Firebase Remote Config. This is the single place
 * ad unit ids and enable/disable switches are controlled from; everything else in
 * the ads layer reads the resulting [AdsConfig].
 */
@Singleton
class FirebaseAdsConfigRepository @Inject constructor(
    private val remoteConfig: FirebaseRemoteConfig,
) : AdsConfigRepository {

    // Seeded from Remote Config (falling back to AdsConfig.DEFAULT for any key whose
    // default isn't registered yet) so callers always have a usable value.
    private val _config = MutableStateFlow(AdsConfigMapper.fromRemoteConfig(remoteConfig))

    override fun observeConfig(): Flow<AdsConfig> = _config.asStateFlow()

    override fun currentConfig(): AdsConfig = _config.value

    /**
     * Fetch + activate, waiting at most [FETCH_TIMEOUT_MS]. On timeout or failure the last
     * activated/default values are kept, so ads are never held up by a slow network.
     */
    override suspend fun refresh(): AdsConfig =
        withTimeoutOrNull(FETCH_TIMEOUT_MS) { fetchAndActivate() } ?: run {
            AdLogger.w("Remote Config fetch timed out; using current values")
            currentConfig()
        }

    private suspend fun fetchAndActivate(): AdsConfig = suspendCancellableCoroutine { cont ->
        remoteConfig.fetchAndActivate().addOnCompleteListener { task ->
            if (!task.isSuccessful) {
                AdLogger.w("Remote Config fetch failed: ${task.exception?.message}")
            }
            // Re-map regardless: on failure the last activated/default values remain.
            val config = AdsConfigMapper.fromRemoteConfig(remoteConfig)
            _config.value = config
            AdLogger.d("Ads config updated: $config")
            if (cont.isActive) cont.resume(config)
        }
    }

    private companion object {
        const val FETCH_TIMEOUT_MS = 5_000L
    }
}
